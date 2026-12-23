package io.github.mr3sepz.gesundheit.data

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import io.github.mr3sepz.gesundheit.BuildConfig
import io.github.mr3sepz.gesundheit.core.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.*
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.w3c.dom.Element

object Backup {
    private const val AUTO = "gesundheit-backup-auto-"
    fun fileName() = "gesundheit-backup-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")) + ".zip"

    fun create(s: AppState): ByteArray {
        val json = Json.write(mapOf("format" to 1, "app" to BuildConfig.VERSION_NAME, "created" to LocalDateTime.now().withNano(0).toString(),
            "entries" to s.entries.map { e -> mapOf("type" to e.type, "at" to e.at.toString(), "v1" to e.v1, "v2" to e.v2, "v3" to e.v3, "note" to e.note.ifEmpty { null }, "attrs" to e.attrs.ifEmpty { null }, "source" to e.source.ifEmpty { null }) },
            "plans" to s.plans.map { it.toJson() }, "config" to s.config.toJson()))
        val o = ByteArrayOutputStream()
        ZipOutputStream(o).use { z ->
            z.putNextEntry(ZipEntry("backup.json")); z.write(json.toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("eintraege.csv")); z.write(Exporter.csv(s.entries) { s.config.unit(it) }.toByteArray()); z.closeEntry()
        }
        return o.toByteArray()
    }

    class Content(val entries: List<Entry>, val plans: List<MedPlan>, val config: Config, val created: String)

    @Suppress("UNCHECKED_CAST")
    fun parse(b: ByteArray): Content {
        val text = files(b)["backup.json"] ?: throw IllegalArgumentException("Das ist keine Sicherung dieser App. Daten der alten App übernimmst du unter „Alte App übernehmen“.")
        val j = Json.obj(String(text)); require((j["format"] as? Double ?: 0.0) <= 1.0) { "Die Sicherung stammt aus einer neueren App-Version. Bitte zuerst die App aktualisieren." }
        val e = (j["entries"] as List<Map<String, Any?>>).map { Entry(0, it["type"] as String, LocalDateTime.parse(it["at"] as String), it["v1"] as? Double, it["v2"] as? Double, it["v3"] as? Double, it["note"] as? String ?: "",
            (it["attrs"] as? Map<String, Any?>).orEmpty().mapValues { a -> a.value.toString() }, it["source"] as? String ?: "") }
        return Content(e, (j["plans"] as List<Map<String, Any?>>).map { MedPlan.fromJson(it) }, Config.fromJson(j["config"] as Map<String, Any?>), j["created"] as? String ?: "")
    }

    private fun files(b: ByteArray): Map<String, ByteArray> { val m = LinkedHashMap<String, ByteArray>(); var total = 0L
        ZipInputStream(b.inputStream()).use { z -> while (true) { val e = z.nextEntry ?: break; if (e.isDirectory) continue
            val o = ByteArrayOutputStream(); val buf = ByteArray(65536)
            while (true) { val n = z.read(buf); if (n < 0) break; total += n; require(total < 500_000_000) { "Die Datei ist zu groß." }; o.write(buf, 0, n) }
            m[e.name] = o.toByteArray() } }
        return m }

    fun read(c: Context, u: Uri): ByteArray = c.contentResolver.openInputStream(u)?.use { i ->
        val o = ByteArrayOutputStream(); val buf = ByteArray(65536)
        while (true) { val n = i.read(buf); if (n < 0) break; require(o.size() + n < 200_000_000) { "Die Datei ist zu groß." }; o.write(buf, 0, n) }; o.toByteArray() } ?: throw IllegalStateException("Die Datei lässt sich nicht öffnen.")
    /** Schreibt und liest zur Kontrolle zurück: Eine stille, kaputte Sicherung wäre schlimmer als keine. */
    fun write(c: Context, u: Uri, b: ByteArray) {
        c.contentResolver.openOutputStream(u, "wt")?.use { it.write(b) } ?: throw IllegalStateException("Die Datei lässt sich nicht schreiben.")
        check(read(c, u).contentEquals(b)) { "Die Datei wurde nicht vollständig geschrieben." }
    }

    fun share(c: Context, name: String, mime: String, b: ByteArray) {
        val dir = File(c.cacheDir, "share").apply { deleteRecursively(); mkdirs() }; val f = File(dir, name); f.writeBytes(b)
        val u = FileProvider.getUriForFile(c, c.packageName + ".files", f)
        c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = android.content.ClipData.newRawUri(name, u) }, "Teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    suspend fun auto(c: Context, force: Boolean = false): Unit = withContext(Dispatchers.IO) {
        val s = Store.ready(); val folder = s.config.backupFolder ?: return@withContext
        if (s.error != null || s.entries.isEmpty()) return@withContext // nie gute Sicherungen durch leere verdrängen
        if (!force && s.config.lastBackup?.let { LocalDate.parse(it).plusDays(s.config.backupEvery.toLong()) > LocalDate.now() } == true) return@withContext
        try {
            val tree = Uri.parse(folder); val dir = DocumentsContract.getTreeDocumentId(tree); val r = c.contentResolver
            val u = DocumentsContract.createDocument(r, DocumentsContract.buildDocumentUriUsingTree(tree, dir), "application/zip", AUTO + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")) + ".zip") ?: error("Ordner nicht beschreibbar")
            write(c, u, create(s))
            val old = ArrayList<Pair<String, String>>()
            r.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, dir), arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { q -> while (q.moveToNext()) if (q.getString(1).orEmpty().startsWith(AUTO)) old += q.getString(1) to q.getString(0) }
            old.sortedByDescending { it.first }.drop(10).forEach { runCatching { DocumentsContract.deleteDocument(r, DocumentsContract.buildDocumentUriUsingTree(tree, it.second)) } }
            Store.configNow { it.copy(lastBackup = LocalDate.now().toString(), backupError = null) }
        } catch (x: Exception) { Store.configNow { it.copy(backupError = "Automatische Sicherung fehlgeschlagen: ${x.message}") } }
    }

    data class LegacyInfo(val added: Int, val duplicates: Int, val plans: Int, val skipped: Int, val omittedPending: Int, val person: Boolean)

    /** Übernimmt eine Sicherung (.exp/.zip) oder die Datenbank hass.db der alten App. Vorhandene Einträge bleiben. */
    suspend fun importLegacy(c: Context, b: ByteArray, includePending: Boolean): LegacyInfo = withContext(Dispatchers.IO) {
        val s = Store.ready(); val f = File(c.cacheDir, "legacy").apply { deleteRecursively(); mkdirs() }; var prefs: ByteArray? = null
        try {
            if (String(b, 0, minOf(15, b.size)) == "SQLite format 3") File(f, "hass.db").writeBytes(b)
            else { val m = files(b); m.forEach { (n, x) -> val short = n.substringAfterLast('/'); if (short in setOf("hass.db", "hass.db-wal", "hass.db-journal")) File(f, short).writeBytes(x); if (short == "com.wsmrs.hassi_preferences.xml") prefs = x } }
            val file = File(f, "hass.db"); require(file.exists()) { "In der Datei steckt keine Datenbank der alten App." }
            val rows = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { rows(it) }
            val r = Legacy.convert(rows, LocalDateTime.now(), includePending)
            fun key(e: Entry) = listOf(e.type, e.at, e.v1, e.v2, e.v3, e.attrs["name"], e.note)
            val have = s.entries.mapTo(HashSet()) { key(it) }; val fresh = r.entries.filter { key(it) !in have }
            val newPlans = r.plans.filter { p -> s.plans.none { it.name == p.name && it.start == p.start } }; val ids = Store.addPlans(newPlans)
            Store.importAll(fresh.map { e -> e.attrs["plan"]?.toLongOrNull()?.let { ids[it] }?.let { e.copy(attrs = e.attrs + ("plan" to it.toString())) } ?: e.copy(attrs = e.attrs - "plan" - "slot") })
            Store.daily(); Reminders.schedule(c)
            val p = prefs?.let { person(it) }; val take = p != null && s.config.person == Person(); if (take) Store.configNow { it.copy(person = p!!) }
            LegacyInfo(fresh.size, r.entries.size - fresh.size, newPlans.size, r.skipped, r.omittedPending, take)
        } finally { f.deleteRecursively() }
    }

    private fun rows(d: SQLiteDatabase): List<LegacyRow> {
        val times = HashMap<Long, ArrayList<Pair<String, Double>>>()
        runCatching { d.rawQuery("SELECT HHIST_ID,TIME_C,UNITS_N FROM DAILY_MED", null).use { while (it.moveToNext()) times.getOrPut(it.getLong(0)) { ArrayList() } += it.getString(1) to it.getDouble(2) } }
        return d.rawQuery("SELECT * FROM HHIST", null).use { q -> val o = ArrayList<LegacyRow>()
            fun i(n: String) = q.getColumnIndex(n)
            fun s(n: String) = i(n).let { if (it < 0 || q.isNull(it)) null else q.getString(it) }
            fun n(n: String) = parseNumber(s(n))
            while (q.moveToNext()) { val id = n("ID")?.toLong() ?: 0; o += LegacyRow(id, s("SINCEAT_DT").orEmpty(), s("EV_C").orEmpty(), s("EV_DESC_C"), listOf(n("VAL_N"), n("VAL_2_N"), n("VAL_3_N"), n("VAL_4_N"), n("VAL_5_N"), n("VAL_6_N")),
                s("ENVIR_COND_C"), s("NOTE_C"), n("IMPORTANCE_I")?.toInt(), s("STAT_1_C"), s("STAT_2_C"), times[id].orEmpty()) }
            o }
    }
    private fun person(x: ByteArray): Person? = runCatching {
        val l = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(x.inputStream()).documentElement.childNodes; val m = HashMap<String, String>()
        for (i in 0 until l.length) (l.item(i) as? Element)?.let { m[it.getAttribute("name")] = if (it.tagName == "string") it.textContent else it.getAttribute("value") }
        fun b(k: String) = m[k] == "true"
        Person(m["basBirthDay"]?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }, (m["basKM"] ?: "0") == "0", m["basEthGr"]?.toIntOrNull() in setOf(1, 2, 3, 4), b("pref_iv_diab_me_type1"), b("pref_iv_diab_me_type2"), b("pref_iv_gluc"), b("pref_iv_cardio_me"), b("pref_iv_kidney_me"),
            b("pref_iv_org_dam_me"), b("pref_iv_hypertension_treatment"), b("pref_iv_chol_treat"), b("pref_iv_pers_aryt_me"), b("pref_iv_pers_atr_me"), b("pref_iv_cardio_fm"), b("pref_iv_diab_close"), b("pref_iv_diab_cous"), b("pref_iv_diet_vegetable"), b("pref_iv_phys_work"))
    }.getOrNull()
}
