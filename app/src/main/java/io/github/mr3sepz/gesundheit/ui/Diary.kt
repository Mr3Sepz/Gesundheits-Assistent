@file:OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
package io.github.mr3sepz.gesundheit.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import java.time.*

data class DiaryFilter(val types: Set<String> = emptySet(), val days: Int = 0, val from: LocalDate? = null, val to: LocalDate? = null, val text: String = "", val future: Boolean = false, val table: Boolean = false, val wear:WearO2.Filter=WearO2.Filter.ALL) {
    val groups = B12Overview.filters(types)
    fun apply(l: List<Entry>, now: LocalDateTime): List<Entry> { val (a, b) = range(now.toLocalDate()); return l.filter { e -> (wear==WearO2.Filter.ALL || e.type!=T.WEAR || ((e.source==Oxi.SOURCE || wear==WearO2.Filter.COUNTED || wear==WearO2.Filter.OUT) && (WearO2.select(e,wear).v1 ?: 0.0)>0)) && (types.isEmpty() || B12Overview.filterId(e.type) in groups) && (future || e.at <= now || e.calculated && e.at.toLocalDate() <= now.toLocalDate()) && (a == null || e.at.toLocalDate() >= a) && (b == null || e.at.toLocalDate() <= b) &&
        (text.isBlank() || listOf(if (B12Overview.filterId(e.type)==T.VIT_B12) Catalog.get(e.type)?.short.orEmpty() else "", e.note, e.attrs["name"].orEmpty(), e.source, e.attrs["act"].orEmpty(), e.attrs["flag"].orEmpty(), e.attrs["product"].orEmpty(), e.attrs["batch"].orEmpty(), e.attrs["by"].orEmpty(), if (e.type == T.VACCINE) Vaccines.names(e) else "").any { it.contains(text.trim(), true) }) } }
    fun range(today: LocalDate): Pair<LocalDate?, LocalDate?> = if (days == -1) from to to else if (days == 0) null to null else today.minusDays(days - 1L) to null
    val active get() = wear!=WearO2.Filter.ALL || types.isNotEmpty() || days != 0 || text.isNotBlank() || future
}
val periods = listOf(0 to "Alles", 1 to "Heute", 7 to "7 Tage", 14 to "14 Tage", 21 to "21 Tage", 30 to "30 Tage", 61 to "2 Monate", 91 to "3 Monate", 182 to "6 Monate", 365 to "1 Jahr", -1 to "Eigener Zeitraum")

@Composable
fun DiaryTab(s: AppState, now: LocalDateTime) {
    val nav = LocalNav.current; val ctx = LocalContext.current; val f = nav.filter; var filter by remember { mutableStateOf(false) }; var del by remember { mutableStateOf<Entry?>(null) }
    val list = remember(s.entries, f, now) { f.apply(s.entries, now).map { WearO2.select(it,f.wear) } }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable { filter = true }.padding(8.dp)) { Text(if (f.active) "Gefiltert: ${list.size} Einträge" else "${list.size} Einträge", fontWeight = FontWeight.SemiBold); Small(if (f.active) listOfNotNull(f.wear.label.takeIf { f.wear!=WearO2.Filter.ALL },f.groups.takeIf { it.isNotEmpty() }?.joinToString(", ") { Catalog.get(it)?.short ?: it }, periods.first { it.first == f.days }.second.takeIf { f.days != 0 }, f.text.takeIf { it.isNotBlank() }?.let { "„$it“" }).joinToString(" · ").ifEmpty { "mit geplanten Einträgen" } else "Tippen zum Filtern") }
            if (list.any { B12Overview.filterId(it.type)==T.VIT_B12 }) B12Info()
            IconButton({ filter = true }) { Icon(if (f.active) Icons.Default.FilterAlt else Icons.Default.FilterList, "Filter") }
            IconButton({ nav.filter = f.copy(table = !f.table) }) { Icon(if (f.table) Icons.Default.ViewAgenda else Icons.Default.TableChart, if (f.table) "Als Liste zeigen" else "Als Tabelle zeigen") }
            IconButton({ Backup.share(ctx, "tagebuch-${LocalDate.now()}.csv", "text/csv", Exporter.csv(list) { s.config.unit(it) }.toByteArray()) }, enabled = list.isNotEmpty()) { Icon(Icons.Default.Share, "Als CSV-Tabelle teilen") }
        }
        if (list.isEmpty()) Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { Text(if (f.active) "Kein Eintrag passt zum Filter." else "Dein Tagebuch ist noch leer."); if (f.active) Btn("Filter zurücksetzen", { nav.filter = DiaryFilter(table = f.table) }) else Btn("Werte aus einer Datei importieren", { nav.go(Screen.Import) }) }
        else if (f.table) DataTable(listOf("Datum", "Art", "Wert", "Einheit", "Details", "Notiz"), listOf(120.dp, 170.dp, 100.dp, 80.dp, 220.dp, 200.dp), list.size, { i -> val e = list[i]; val m = Catalog.get(e.type); val u = s.config.unit(e.type)
            listOf(if (e.calculated) "Ø " + e.at.format(dDate) else if (e.type == T.VACCINE) e.at.format(dDate) else e.at.format(dShort), m?.short ?: e.type, Exporter.valueText(e, u, false), m?.unit(u)?.label.orEmpty(), (e.v3?.takeIf { it > 0 && m?.kind == Kind.PRESSURE }?.let { "Puls ${fmt(it)}; " } ?: "") + listOf(Exporter.attrText(e), Labs.label(e,u)).filter { it.isNotBlank() }.joinToString(" · "), e.note) }, { nav.edit(list[it]) }, PaddingValues(bottom = 88.dp), b12Cell = { r, col -> if(col==2) list[r] else null })
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
            val groups = list.groupBy { it.at.toLocalDate() }
            groups.forEach { (d, l) ->
                stickyHeader(key = "d$d") { Text(dayName(d, now.toLocalDate()), Modifier.fillMaxWidth().background(if (LocalLook.current == Look.ORIGINAL) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background).padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = if (LocalLook.current == Look.CLASSIC) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary) }
                itemsIndexed(l, key = { _, e -> e.id }) { i, e -> EntryRow(e, s.config, now, i, { nav.edit(e) }, { del = e }) } }
        }
    }
    if (filter) FilterDialog(s, f, { filter = false }) { nav.filter = it; filter = false }
    del?.let { e -> Confirm("Eintrag löschen?", "${Catalog.name(e.type)} vom ${e.at.format(Exporter.dt)} wird endgültig gelöscht." + if (e.calculated) " Berechnete Durchschnitte entstehen neu, sobald sich Messungen dieses Tages ändern." else "", "Löschen", { del = null }) { Store.delete(setOf(e.id)); del = null } }
}
fun dayName(d: LocalDate, t: LocalDate) = when (d) { t -> "Heute, "; t.minusDays(1) -> "Gestern, "; t.plusDays(1) -> "Morgen, "; else -> d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.GERMANY) + ", " } + d.format(dDate)

@Composable
private fun EntryRow(e: Entry, c: Config, now: LocalDateTime, i: Int, onClick: () -> Unit, onLong: () -> Unit) {
    val m = Catalog.get(e.type); val x = LocalExtra.current
    Row(Modifier.fillMaxWidth().background(if (i % 2 == 0) x.rowA else x.rowB).combinedClickable(onLongClickLabel = "Löschen", onLongClick = onLong, onClickLabel = "Bearbeiten", onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (e.calculated) "Ø" else if (e.type == T.VACCINE) "" else e.at.format(dTime), Modifier.width(52.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(if (m?.kind == Kind.PRESSURE || m?.kind == Kind.VALUE || m?.kind == Kind.DURATION) m.short else m?.name ?: e.type)
            val sub = listOfNotNull(Exporter.attrText(e).ifEmpty { null }, e.note.ifEmpty { null }).joinToString(" · ")
            if (sub.isNotEmpty()) Small(sub)
            if(e.type==T.LDL && LocalRisk.current.range!=null) Small("Ziel "+LocalRisk.current.range!!.label(m!!.unit(c.unit(e.type))))
            else if (Labs.numeric(m)) Small(Labs.label(e,c.unit(e.type)))
            if (e.pending) Small(if (e.at > now) "Geplant" else if (e.at < now.minusMinutes(30)) "Überfällig – tippen zum Bestätigen" else "Jetzt fällig", levelColor(if (e.at > now) 0 else 3)) }
        val g = when { B12Overview.filterId(e.type)==T.VIT_B12 -> null; e.type==T.LDL && LocalRisk.current.range!=null -> if(LocalRisk.current.range!!.flag(e.v1 ?: 0.0)=="✓") 0 else 3; e.type == T.PRESS -> Pressure.grade(e.v1 ?: 0.0, e.v2 ?: 0.0).takeIf { it > 0 }; Labs.numeric(m) -> LabRange.decode(e.attrs["ref"])?.takeIf { it.valid }?.let { if (it.flag(e.v1 ?: 0.0) == "✓") 0 else 3 }; else -> null }
        Text(Exporter.valueText(e, c.unit(e.type)), Modifier.widthIn(max = 200.dp).padding(start = 12.dp), fontWeight = FontWeight.SemiBold, color = b12Color(e) ?: if (g != null) levelColor(g) else MaterialTheme.colorScheme.onSurface) }
    if (LocalLook.current == Look.MATERIAL) HorizontalDivider(Modifier.padding(start = 68.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
}

@Composable
private fun b12Color(e: Entry?): Color? {
    if (e==null || B12Overview.filterId(e.type)!=T.VIT_B12) return null
    val x = LocalExtra.current
    return when (Labs.b12Flag(e)) {
        "↑" -> x.series[4]
        "↓" -> x.bad
        "✓" -> x.good
        "?" -> x.warn
        else -> null
    }
}

@Composable
fun B12Info() {
    var open by remember { mutableStateOf(false) }
    val x = LocalExtra.current
    IconButton({ open=true }) { Icon(Icons.Default.Info,"Vitamin B12 – Farben erklären",Modifier.size(19.dp)) }
    if (open) AlertDialog(onDismissRequest={open=false}, title={Text("Vitamin B12")}, text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Tagebuch und Tabelle",fontWeight=FontWeight.Bold)
            Text("↓ Rot · unter der Untergrenze",color=x.bad)
            Text("? Gelb · Grenzbereich bei HoloTC",color=x.warn)
            Text("✓ Grün · im Referenzbereich",color=x.good)
            Text("↑ Lila · über der Obergrenze",color=x.series[4])
            Text("HoloTC · persönliche Vorgabe in pmol/l\nRot unter 35 · Gelb 35 bis 50 · Grün über 50 bis einschließlich 151 · Lila über 151")
            Text("Die Farbe bezieht sich auf den jeweiligen Originalwert. Eine Überschreitung allein sagt nichts über die Ursache aus. Individuelle Laborgrenzen haben Vorrang.")
            Text("Diagramm",fontWeight=FontWeight.Bold)
            Text("Rot steht für gemessenes Gesamt-B12, Blau für die grobe Schätzung aus HoloTC × 4. Das grüne Band zeigt den Referenzbereich für Gesamt-B12. Die Schätzung wird nicht medizinisch bewertet.")
        }
    },confirmButton={TextButton({open=false}) { Text("Schließen") }})
}

@Composable
fun FilterDialog(s: AppState, f0: DiaryFilter, onClose: () -> Unit, onApply: (DiaryFilter) -> Unit) {
    var f by remember { mutableStateOf(f0) }; val used = remember(s.entries) { s.entries.mapTo(HashSet()) { B12Overview.filterId(it.type) } }
    AlertDialog(onClose, { TextButton({ onApply(f) }) { Text("Anwenden") } }, dismissButton = { TextButton({ onApply(DiaryFilter(table = f.table)) }) { Text("Zurücksetzen") } }, title = { Text("Tagebuch filtern") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Choice("Zeitraum", periods, f.days, { f = f.copy(days = it, from = f.from ?: LocalDate.now().minusMonths(1), to = f.to ?: LocalDate.now()) })
            if (f.days == -1) { DateField("Von", f.from ?: LocalDate.now(), { f = f.copy(from = it) }, Modifier.fillMaxWidth()); DateField("Bis", f.to ?: LocalDate.now(), { f = f.copy(to = it) }, Modifier.fillMaxWidth()) }
            if(T.WEAR in used && (f.groups.isEmpty() || T.WEAR in f.groups)) {
                WearChoice(f.wear,true) { f=f.copy(wear=it,types=if(f.types.isEmpty()) setOf(T.WEAR) else f.types) }
            }
            Field("Text in Notiz, Medikament oder Impfung", f.text, { f = f.copy(text = it) })
            Toggle("Geplante Einträge zeigen", f.future) { f = f.copy(future = it) }
            Text("Arten (leer = alle)", style = MaterialTheme.typography.labelLarge)
            Chips(Catalog.all.filter { it.id in used }.map { it.id to it.short }, f.groups) { t -> f = f.copy(types = if (t in f.groups) f.groups - t else f.groups + t,wear=if(t==T.WEAR && t in f.groups) WearO2.Filter.ALL else f.wear) }
        } })
}

/** Tabelle mit fester Kopfzeile, die seitlich scrollt. */
@Composable
fun DataTable(head: List<String>, widths: List<Dp>, count: Int, row: (Int) -> List<String>, onClick: (Int) -> Unit, pad: PaddingValues = PaddingValues(0.dp), modifier: Modifier = Modifier.fillMaxSize(), b12Cell: ((Int,Int) -> Entry?)? = null) {
    val x = LocalExtra.current; val look = LocalLook.current; val total = widths.fold(0.dp) { a, b -> a + b }
    Box(modifier.horizontalScroll(rememberScrollState())) { Column(Modifier.width(total + 16.dp)) {
        Row(Modifier.fillMaxWidth().background(if (look == Look.MATERIAL) MaterialTheme.colorScheme.surfaceContainerHigh else if (look == Look.ORIGINAL) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background).then(if (look == Look.CLASSIC) Modifier.bevel() else Modifier).padding(horizontal = 8.dp, vertical = 10.dp)) { head.forEachIndexed { i, h -> Text(h, Modifier.width(widths[i]).padding(end = 8.dp), style = MaterialTheme.typography.labelLarge, maxLines = 2) } }
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = pad) { items(count) { r -> Row(Modifier.fillMaxWidth().background(if (r % 2 == 0) x.rowA else x.rowB).clickable { onClick(r) }.padding(horizontal = 8.dp, vertical = 12.dp)) { row(r).forEachIndexed { i, t -> val cell = b12Cell?.invoke(r,i); Text(t, Modifier.width(widths[i]).padding(end = 8.dp), color = b12Color(cell) ?: LocalContentColor.current, style = MaterialTheme.typography.bodyMedium, maxLines = if(cell?.let { B12Overview.filterId(it.type)==T.VIT_B12 }==true) 6 else 3, overflow = TextOverflow.Ellipsis) } }; HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) } }
    } }
}
