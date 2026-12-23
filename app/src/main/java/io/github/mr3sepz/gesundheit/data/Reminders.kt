package io.github.mr3sepz.gesundheit.data

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import io.github.mr3sepz.gesundheit.MainActivity
import io.github.mr3sepz.gesundheit.R
import io.github.mr3sepz.gesundheit.core.*
import java.time.*
import kotlinx.coroutines.launch

/** Ein einziger Wecker: Er steht immer auf dem nächsten Ereignis (Einnahme, Nachfrage oder Mitternacht). */
object Reminders {
    const val DUE = "due"; const val LATE = "late"; const val VAC = "vaccine"
    private const val PREF = "remind"

    fun channels(c: Context) = c.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(
        NotificationChannel(DUE, "Medikamente jetzt fällig", NotificationManager.IMPORTANCE_HIGH), NotificationChannel(LATE, "Vergessene Medikamente", NotificationManager.IMPORTANCE_HIGH),
        NotificationChannel(VAC, "Anstehende Impfungen", NotificationManager.IMPORTANCE_DEFAULT)))

    private fun flags() = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    fun schedule(c: Context) {
        val s = Store.state.value; val now = LocalDateTime.now(); val cfg = s.config
        var next = now.toLocalDate().plusDays(1).atTime(0, 5)
        if (cfg.remind) for (e in Med.notices(s.plans, s.entries, now)) {
            if (e.at > now) next = minOf(next, e.at)
            else if (e.pending && cfg.recheckMin > 0 && e.at > now.minusDays(1)) { var t = e.at.plusMinutes(cfg.recheckMin.toLong()); if (cfg.repeatMin > 0) while (t <= now) t = t.plusMinutes(cfg.repeatMin.toLong()); if (t > now) next = minOf(next, t) } }
        if (cfg.remindVac) Vaccines.notices(s.entries).forEach { (t, _) -> if (t > now) next = minOf(next, t) }
        val am = c.getSystemService(AlarmManager::class.java); val at = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val pi = PendingIntent.getBroadcast(c, 1, Intent(c, AlarmReceiver::class.java), flags())
        try { if (Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
        catch (x: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
    }

    /** Meldet alles, was seit dem letzten Lauf fällig geworden oder erneut offen ist. */
    fun notifyDue(c: Context) {
        val s = Store.state.value
        val now = LocalDateTime.now(); val p = c.getSharedPreferences(PREF, 0); val last = LocalDateTime.parse(p.getString("last", null) ?: now.minusMinutes(2).toString())
        p.edit().putString("last", now.toString()).apply()
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        if (s.config.remindVac) Vaccines.notices(s.entries).filter { it.first > last && it.first <= now }.distinctBy { it.second }.forEach { (_, n) -> postVaccine(c, n) }
        if (!s.config.remind) return
        val open = Med.notices(s.plans, s.entries, now).filter { it.at <= now && it.at > now.minusDays(1) }
        open.filter { it.at > last }.forEach { post(c, it, DUE, "Zeit für dein Medikament") }
        if (s.config.recheckMin > 0) open.filter { it.pending && it.at <= last && askAgain(it.at, last, now, s.config) }.forEach { post(c, it, LATE, "Noch nicht bestätigt") }
    }
    private fun postVaccine(c: Context, v: Vaccines.Next) {
        val pub = Notification.Builder(c, VAC).setSmallIcon(R.drawable.ic_notify).setContentTitle("Erinnerung").build()
        val n = Notification.Builder(c, VAC).setSmallIcon(R.drawable.ic_notify).setContentTitle("Impfung steht an").setContentText("${v.label} – vorgemerkt für den ${v.date.format(Exporter.d)}").setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(pub)
            .setContentIntent(PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), flags())).build()
        c.getSystemService(NotificationManager::class.java).notify("vaccine", v.ids.hashCode(), n)
    }
    /** Liegt einer der Nachfragezeitpunkte zwischen dem letzten Lauf und jetzt? */
    private fun askAgain(at: LocalDateTime, last: LocalDateTime, now: LocalDateTime, c: Config): Boolean {
        var t = at.plusMinutes(c.recheckMin.toLong()); if (c.repeatMin > 0) while (t <= last && t <= now) t = t.plusMinutes(c.repeatMin.toLong()); return t > last && t <= now }
    private fun post(c: Context, e: Entry, ch: String, title: String) {
        fun act(st: String, n: Int) = PendingIntent.getBroadcast(c, (e.id * 4 + n).toInt(), Intent(c, AlarmReceiver::class.java).setAction(st).putExtra("id", e.id), flags())
        val text = "${e.attrs["name"]} ${e.v1?.takeIf { it > 0 }?.let { fmtShort(it) + " " + e.attrs["unit"] } ?: ""} × ${fmtShort(e.v2 ?: 1.0)} (${e.at.toLocalTime()})"
        val pub = Notification.Builder(c, ch).setSmallIcon(R.drawable.ic_notify).setContentTitle("Erinnerung").build()
        val n = Notification.Builder(c, ch).setSmallIcon(R.drawable.ic_notify).setContentTitle(title).setContentText(text).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(pub)
            .setContentIntent(PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), flags()))
            .apply { if (e.pending) addAction(Notification.Action.Builder(null, "Genommen", act(Med.TAKEN, 1)).build()).addAction(Notification.Action.Builder(null, "Ausgelassen", act(Med.SKIPPED, 2)).build()) }.build()
        c.getSystemService(NotificationManager::class.java).notify(e.id.toInt(), n)
    }
}

private fun BroadcastReceiver.work(f: suspend () -> Unit) { val r = goAsync(); Store.scope.launch { try { f() } catch (_: Exception) {} finally { r.finish() } } }

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = work {
        Store.ready()
        if (i.action == Med.TAKEN || i.action == Med.SKIPPED) { val id = i.getLongExtra("id", 0); Store.setStatus(id, i.action!!); c.getSystemService(NotificationManager::class.java).cancel(id.toInt()) }
        else { Store.daily(); Reminders.notifyDue(c); Backup.auto(c) }
        Reminders.schedule(c)
    }
}
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = work { Store.ready(); Store.daily(); Reminders.notifyDue(c); Reminders.schedule(c) }
}
