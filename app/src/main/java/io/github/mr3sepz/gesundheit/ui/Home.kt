@file:OptIn(ExperimentalLayoutApi::class)
package io.github.mr3sepz.gesundheit.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import java.time.LocalDateTime

@Composable
private fun Fact(label: String, value: String?, note: String? = null, level: Int? = null, modifier: Modifier = Modifier.fillMaxWidth()) = Row(modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text(label); if (note != null) Small(note, if (level != null && level > 0) levelColor(level) else MaterialTheme.colorScheme.onSurfaceVariant) }
    Text(value ?: "keine Daten", style = if (value == null) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.titleMedium, fontWeight = if (value == null) null else FontWeight.SemiBold, color = if (value == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface) }

fun Mean.text() = "${fmt(sys)}/${fmt(dia)}"

@Composable
fun HomeTab(s: AppState, x: Snapshot, warnings: Int) {
    val nav = LocalNav.current; val c = s.config; var info by remember { mutableStateOf<Pair<String, String>?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).padding(bottom = 72.dp).widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (s.config.backupError != null) Panel("Sicherung prüfen", onClick = { nav.go(Screen.Data) }) { Text(s.config.backupError, color = MaterialTheme.colorScheme.error) }
        if (warnings > 0) Panel(onClick = { nav.tab = 3 }) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Default.Notifications, null, tint = levelColor(1)); Text(if (warnings == 1) "1 Hinweis zu deinen Werten" else "$warnings Hinweise zu deinen Werten", Modifier.weight(1f).padding(horizontal = 12.dp)); Icon(Icons.Default.ChevronRight, null) } }
        val due = s.entries.filter { it.pending && it.at <= x.now.plusHours(12) }.sortedBy { it.at }
        if (due.isNotEmpty()) Panel("Medikamente") { due.take(6).forEach { e -> MedDue(e, x.now) } }

        val vac = remember(s.entries) { Vaccines.next(s.entries).firstOrNull() }
        if (vac != null && vac.date <= x.now.toLocalDate().plusDays(90)) Panel("Impfung", onClick = { nav.go(Screen.Vaccines) }) { Fact(vac.label, vac.date.format(dDate), if (vac.date < x.now.toLocalDate()) "überfällig" else "vorgemerkt", if (vac.date < x.now.toLocalDate()) 1 else null) }
        Panel("Blutdruck") {
            val last = x.last(T.PRESS)
            Fact("Letzte Messung", last?.let { Exporter.valueText(it, 0, false) }, last?.let { it.at.format(Exporter.dt) + (it.v3?.takeIf { p -> p > 0 }?.let { p -> " · Puls ${fmt(p)}" } ?: "") })
            Fact("Aktueller Durchschnitt", x.bp?.text(), x.bp?.let { Pressure.gradeNames[Pressure.grade(it.sys, it.dia)] + " · letzte 6 Messtage" }, x.bp?.let { Pressure.grade(it.sys, it.dia) })
            Fact("Letzter Monat", x.bpMonth?.text(), x.bpMonth?.let { "${it.n} Messungen" + (it.pulse?.let { p -> " · Puls ${fmt(p)}" } ?: "") })
            val day = s.entries.filter { it.type == T.PRESS_DAY || it.type == T.PRESS_NIGHT || it.type == T.PRESS_24H }.maxOfOrNull { Pressure.avgDay(it) }
            if (day != null) { HorizontalDivider(Modifier.padding(vertical = 4.dp)); Text("Langzeitprofil vom ${day.format(dDate)}", style = MaterialTheme.typography.labelLarge)
                fun g(t: String) = s.entries.firstOrNull { it.type == t && Pressure.avgDay(it) == day }
                listOf(Triple("Tagesdurchschnitt", g(T.PRESS_DAY), 135 to 85), Triple("Nachtdurchschnitt", g(T.PRESS_NIGHT), 120 to 70), Triple("24-Stunden-Durchschnitt", g(T.PRESS_24H), 130 to 80)).forEach { (n, e, lim) ->
                    val high = e != null && ((e.v1 ?: 0.0) >= lim.first || (e.v2 ?: 0.0) >= lim.second)
                    if (e != null) Fact(n, Exporter.valueText(e, 0, false), (if (high) "ab ${lim.first}/${lim.second} gilt als erhöht · " else "") + (e.attrs["n"]?.let { "$it Messungen" } ?: "eingetragen") + if (e.attrs["full"] == "0") " · wenig Daten" else "", if (high) 1 else null) }
                val d = g(T.PRESS_DAY)?.v1; val n = g(T.PRESS_NIGHT)?.v1
                if (d != null && n != null) Pressure.dip(d, n).let { Fact("Nächtliche Absenkung", "${fmt(it)} %", if (it < 0) "Nachts höher als am Tag" else if (it < 10) "Üblich sind 10 bis 20 %" else if (it <= 20) "Im üblichen Bereich" else "Stärker als üblich") } }
        }
        Panel("Gesundheitsindex", onClick = { info = "Gesundheitsindex" to ("Der Index startet bei 100 und zieht Punkte für ungünstige Werte ab. Es ist eine eigene, einfache Formel und kein medizinischer Test. Er taugt nur zum Vergleich mit dir selbst.\n\n" + x.indexParts.joinToString("\n") { "${it.name}: −${fmt(it.minus, 1)} von höchstens ${fmt(it.max)}" }.ifEmpty { "Noch keine Werte." }) }) {
            val i = x.index; if (i == null) Small("Trag Blutdruck, Gewicht oder Laborwerte ein, um den Index zu sehen.") else { Row(verticalAlignment = Alignment.CenterVertically) { Text(fmt(i), style = MaterialTheme.typography.displaySmall); Small("von 100 · ${x.indexParts.size} von 7 Bereichen", modifier = Modifier.padding(start = 12.dp)) }; LinearProgressIndicator({ (i / 100).toFloat() }, Modifier.fillMaxWidth().height(8.dp)) } }
        LiverHome(s,x.now)
        Panel("Körper und Bewegung") {
            Fact("BMI", x.bmi?.let { fmt(it, 1) }, x.bmiText())
            Fact("Bewegung, letzte Woche", x.activity(7)?.let { "${fmt(it)} min/Tag" }); Fact("Bewegung, letzter Monat", x.activity(30)?.let { "${fmt(it)} min/Tag" }) }
        Panel("Risikorechner") {
            fun miss(vararg p: Pair<Boolean, String>) = p.filter { it.first }.joinToString(", ") { it.second }.let { if (it.isEmpty()) null else "Es fehlt: $it" }
            val w = x.value(T.WAIST) == null; val a = x.age == null
            Fact("Diabetes in 10 Jahren (FINDRISC)", x.findrisc?.let { "${it.points} Punkte" }, x.findrisc?.text ?: if (c.person.diabetes) "Bei bekanntem Diabetes nicht anwendbar" else miss(a to "Geburtsdatum", (x.bmi == null) to "Größe und Gewicht", w to "Taillenumfang"), x.findrisc?.level)
            val r = LocalRisk.current
            Fact("Herz-Kreislauf-Risiko",r.summary,r.method?.title?.let { if(r.historical) "Ausgangsrisiko · $it" else it })
            r.range?.let { Fact("LDL-Ziel", it.label(Catalog.get(T.LDL)!!.unit(c.unit(T.LDL)))) }
            TextButton({ nav.go(Screen.Risk) }) { Text("Risiko und LDL-Ziel prüfen") }
            Fact("Metabolisches Syndrom", x.metabolic?.let { if (it) "Kriterien erfüllt" else "nicht erfüllt" }, if (x.metabolic == null) miss(a to "Geburtsdatum", w to "Taillenumfang") else "Kriterien der IDF", if (x.metabolic == true) 1 else null)
            TextButton({ nav.go(Screen.PersonData) }) { Text("Basisdaten bearbeiten") } }
        Panel("Ziele", onClick = { nav.go(Screen.Targets) }) {
            if (c.targets.isEmpty()) Small("Noch kein Ziel. Tippen, um eins festzulegen.")
            c.targets.forEach { t -> val p = remember(s.entries, t, x.now.toLocalDate()) { t.progress(s.entries, x.now, c.person) }; val m = Catalog.get(t.metric); val u = m?.unit(c.unit(t.metric)) ?: MUnit("Punkte")
                if (p == null) Fact(m?.short ?: "Gesundheitsindex", null) else Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Fact(m?.short ?: "Gesundheitsindex", "${u.format(p.now)} → ${u.format(t.goal)} ${u.label}", if (p.done >= 1) "Erreicht" else "noch ${p.daysLeft} von ${p.days} Tagen")
                    LinearProgressIndicator({ p.done.toFloat() }, Modifier.fillMaxWidth().height(8.dp)); LinearProgressIndicator({ p.time.toFloat() }, Modifier.fillMaxWidth().height(3.dp), color = MaterialTheme.colorScheme.outline); Small("Oben: Weg zum Ziel ${fmt(p.done * 100)} %, unten: vergangene Zeit ${fmt(p.time * 100)} %") } } }
    }
    info?.let { AlertDialog({ info = null }, { TextButton({ info = null }) { Text("OK") } }, title = { Text(it.first) }, text = { Text(it.second) }) }
}

@Composable
private fun MedDue(e: Entry, now: LocalDateTime) = Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
    val late = e.at < now.minusMinutes(30)
    Text("${e.attrs["name"]} ${e.v1?.takeIf { it > 0 }?.let { fmtShort(it) + " " + e.attrs["unit"] } ?: ""} × ${fmtShort(e.v2 ?: 1.0)}", fontWeight = FontWeight.SemiBold)
    Small((if (e.at.toLocalDate() == now.toLocalDate()) "Heute " + e.at.format(dTime) else e.at.format(Exporter.dt)) + if (late) " · überfällig" else "", if (late) levelColor(3) else MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Btn("Genommen", { Store.save(e.copy(attrs = e.attrs + ("status" to Med.TAKEN))) }, primary = true); Btn("Ausgelassen", { Store.save(e.copy(attrs = e.attrs + ("status" to Med.SKIPPED))) }) }
}

@Composable
fun MessagesTab(s: AppState, all: List<Msg>, now: LocalDateTime) {
    var showAll by remember { mutableStateOf(false) }; val nav = LocalNav.current; val list = if (showAll) all else all.filter { visible(it, s.config, now) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Toggle("Auch zurückgestellte und erledigte zeigen", showAll) { showAll = it } }
        if (list.isEmpty()) item { Text("Keine Meldungen.") }
        items(list, key = { it.code }) { m -> Panel(onClick = { nav.go(Screen.Message(m)) }) { Row { Icon(icon(m.level), null, tint = levelColor(m.level)); Column(Modifier.padding(start = 12.dp)) { Text(m.title, fontWeight = FontWeight.SemiBold); Small(listOf("Information", "Hinweis", "Bitte beachten", "Dringend")[m.level], levelColor(m.level)); Text(m.text, style = MaterialTheme.typography.bodyMedium) } } } }
        item { Small("Automatische Einordnung nach allgemeinen Grenzwerten. Sie ersetzt keine ärztliche Beurteilung.") }
    }
}
private fun icon(l: Int) = when (l) { 0 -> Icons.Default.Info; 1 -> Icons.Default.Lightbulb; 2 -> Icons.Default.Warning; else -> Icons.Default.Error }

@Composable
fun MessagePage(m: Msg) {
    val nav = LocalNav.current; val ctx = LocalContext.current; var days by remember { mutableStateOf("7") }
    fun hide(d: Long) { Store.config { it.copy(hiddenMsgs = it.hiddenMsgs + (m.code to LocalDateTime.now().plusDays(d).withNano(0).toString())) }; nav.back() }
    Page(m.title, nav::back) {
        Row(verticalAlignment = Alignment.CenterVertically) { Icon(icon(m.level), null, tint = levelColor(m.level)); Text(listOf("Information", "Hinweis", "Bitte beachten", "Dringend")[m.level], Modifier.padding(start = 8.dp), color = levelColor(m.level)) }
        Text(m.text, style = MaterialTheme.typography.bodyLarge)
        if(m.code.startsWith("RISK_")) Btn("Risiko und LDL-Ziel prüfen", { nav.back(); nav.go(Screen.Risk) }, primary=true)
        if(!m.code.startsWith("RISK_MODEL")) Btn("Ist erledigt", { Store.config { it.copy(doneMsgs = it.doneMsgs + m.code) }; nav.back() }, Modifier.fillMaxWidth(), primary = true)
        Small("Die Meldung kommt wieder, falls der Grund wegfällt und später erneut auftritt.")
        Panel("Zurückstellen") { Field("Tage", days, { days = it }, number = true, error = if ((days.toLongOrNull() ?: 0) !in 1..365) "1 bis 365" else null); Btn("Zurückstellen", { days.toLongOrNull()?.takeIf { it in 1..365 }?.let { hide(it) } }) }
        Btn("Text teilen, z. B. mit der Praxis", { ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, m.title + "\n\n" + m.text), "Teilen")) }, icon = Icons.Default.Share)
    }
}
