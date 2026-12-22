@file:OptIn(ExperimentalLayoutApi::class)
package io.github.mr3sepz.gesundheit.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import java.time.LocalDate

@Composable
fun VaccinesPage(s: AppState) {
    val nav = LocalNav.current; val ctx = LocalContext.current; val today = LocalDate.now(); val birth = s.config.person.birth
    val shots = remember(s.entries) { Vaccines.shots(s.entries) }; val next = remember(s.entries) { Vaccines.next(s.entries) }; val check = remember(s.entries, birth, today) { birth?.let { Vaccines.checklist(s.entries, it, today) } }
    Page("Impfungen", nav::back, actions = { IconButton({ Backup.share(ctx, "impfungen-$today.csv", "text/csv", Vaccines.csv(s.entries).toByteArray()) }, enabled = shots.isNotEmpty()) { Icon(Icons.Default.Share, "Impfliste als Tabelle teilen") } },
        bottom = { Btn("Impfung eintragen", { nav.go(Screen.Shot()) }, primary = true, icon = Icons.Default.Add) }) {
        if (shots.isEmpty()) Text("Übertrag hier die Impfungen aus deinem Impfausweis. Dann siehst du, was wann wieder ansteht.")
        if (next.isNotEmpty()) Panel("Nächste Termine") { next.forEach { n -> val late = n.date < today; Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(n.label, fontWeight = FontWeight.SemiBold); if (late) Small("überfällig", levelColor(1)) }; Text(n.date.format(dDate)) } }
            if (!s.config.remindVac) Small("Erinnerungen sind in den Einstellungen ausgeschaltet.") }
        if (shots.isNotEmpty()) Panel("Schutz nach Krankheit") { Vaccines.protection(s.entries).forEach { p -> Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) { Text(p.name); Small((if (p.count == 1) "1 Impfung am " else "${p.count} Impfungen, zuletzt am ") + p.last.format(dDate) + (p.next?.let { " · nächste ${it.format(dDate)}" } ?: "")) } } }
        Panel("Vergleich mit STIKO-Empfehlungen") {
            if (check == null) { Text("Dafür braucht die App dein Geburtsdatum."); Btn("Geburtsdatum angeben", { nav.go(Screen.PersonData) }) }
            else if (check.isEmpty()) Text("Für unter 18-Jährige gilt der eigene Impfkalender der STIKO. Er ist hier nicht enthalten.")
            else { check.forEach { c -> Row(Modifier.padding(vertical = 4.dp)) { Icon(if (c.ok) Icons.Default.CheckCircle else Icons.AutoMirroredHelp, null, tint = if (c.ok) LocalExtra.current.good else MaterialTheme.colorScheme.onSurfaceVariant); Column(Modifier.padding(start = 12.dp)) { Text(c.title); Small(if (c.ok) c.detail else "Kein passender Eintrag. ${c.detail}") } } }
                Small("Stand: ${Vaccines.STAND}, allgemeine Empfehlungen für gesunde Erwachsene in Deutschland. Bei Vorerkrankungen, Schwangerschaft, bestimmten Berufen und Reisen gelten weitere. Ein fehlender Eintrag heißt nicht, dass die Impfung fehlt. Entscheide gemeinsam mit deiner Praxis.") } }
        if (shots.isNotEmpty()) Panel("Alle Impfungen") { shots.forEach { e -> Column(Modifier.fillMaxWidth().clickable { nav.go(Screen.Shot(e)) }.padding(vertical = 8.dp)) { Row { Text(Vaccines.names(e), Modifier.weight(1f), fontWeight = FontWeight.SemiBold); Text(e.at.format(dDate)) }
            val d = listOfNotNull(e.attrs["product"], e.attrs["batch"]?.let { "Charge $it" }, e.attrs["by"]).joinToString(" · "); if (d.isNotEmpty()) Small(d) } } }
        Small("Diese Übersicht ersetzt nicht den Impfausweis. Als Nachweis gilt nur die ärztliche Dokumentation.")
    }
}
private val Icons.AutoMirroredHelp get() = Icons.Default.RadioButtonUnchecked

@Composable
fun ShotForm(s: AppState, e: Entry?) {
    val nav = LocalNav.current; val today = LocalDate.now(); var tried by remember { mutableStateOf(false) }; var del by remember { mutableStateOf(false) }; var more by remember { mutableStateOf(false) }
    var on by remember { mutableStateOf(e?.at?.toLocalDate() ?: today) }; var ids by remember { mutableStateOf(e?.let { Vaccines.ids(it).toSet() } ?: emptySet()) }; val a = e?.attrs.orEmpty()
    var other by remember { mutableStateOf(a["other"].orEmpty()) }; var product by remember { mutableStateOf(a["product"].orEmpty()) }; var batch by remember { mutableStateOf(a["batch"].orEmpty()) }; var by by remember { mutableStateOf(a["by"] ?: if (e == null) Vaccines.shots(s.entries).firstOrNull()?.attrs?.get("by").orEmpty() else "") }
    var stage by remember { mutableStateOf(a["stage"].orEmpty()) }; var react by remember { mutableStateOf(a["react"].orEmpty()) }; var note by remember { mutableStateOf(e?.note.orEmpty()) }
    // Solange der Nutzer den Termin nicht selbst anfasst, folgt er dem Vorschlag.
    var own by remember { mutableStateOf(e != null) }; var manual by remember { mutableStateOf(e?.let { Vaccines.due(it) }) }; val sug = Vaccines.suggest(ids, stage, on, s.config.person.birth, product); val due = if (own) manual else sug?.date
    val ok = (ids.isNotEmpty() || other.isNotBlank()) && on <= today && (due == null || due > on)
    fun save() { tried = true; if (!ok) return
        val at = mapOf("dis" to Vaccines.diseases.map { it.id }.filter { it in ids }.joinToString(","), "other" to other.trim(), "product" to product.trim(), "batch" to batch.trim(), "by" to by.trim(), "stage" to stage, "react" to react.trim(), "due" to due?.toString().orEmpty()).filterValues { it.isNotEmpty() }
        Store.save((e ?: Entry(type = T.VACCINE, at = on.atTime(12, 0))).copy(at = on.atTime(12, 0), attrs = at, note = note.trim())); nav.back() }
    Page(if (e == null) "Impfung eintragen" else "Impfung bearbeiten", nav::back, actions = { if (e != null) IconButton({ del = true }) { Icon(Icons.Default.Delete, "Löschen") } }, bottom = { Btn("Abbrechen", nav::back); Btn("Speichern", ::save, primary = true) }) {
        DateField("Datum der Impfung", on, { on = it }, Modifier.fillMaxWidth()); if (on > today) Text("Das Datum liegt in der Zukunft. Merk einen Termin stattdessen bei der letzten Impfung unter „Nächste Impfung“ vor.", color = MaterialTheme.colorScheme.error)
        Panel("Geimpft gegen") { Small("Kombinationen wählen gleich alles Passende aus:"); Chips(Vaccines.combos.map { it.first to it.first }, Vaccines.combos.filter { it.second.toSet() == ids }.map { it.first }.toSet()) { k -> val c = Vaccines.combos.first { it.first == k }.second.toSet(); ids = if (c == ids) emptySet() else c }
            HorizontalDivider(); Chips(Vaccines.diseases.filterIndexed { i, d -> more || i < 16 || d.id in ids }.map { it.id to it.name }, ids) { ids = if (it in ids) ids - it else ids + it }
            TextButton({ more = !more }) { Text(if (more) "Weniger zeigen" else "Weitere, z. B. Reiseimpfungen") }; if (more || other.isNotEmpty()) Field("Andere Krankheit", other, { other = it })
            if (tried && ids.isEmpty() && other.isBlank()) Text("Bitte mindestens eine Krankheit wählen.", color = MaterialTheme.colorScheme.error) }
        Choice("Art der Impfung", Vaccines.stages, stage, { stage = it })
        Field("Impfstoff", product, { product = it }, hint = "Handelsname, steht auf dem Aufkleber"); Field("Chargennummer", batch, { batch = it }, hint = "Auch Ch.-B. oder Lot. Wichtig bei Rückfragen und Rückrufen"); Field("Praxis oder Impfstelle", by, { by = it })
        Panel("Nächste Impfung") {
            if (due != null) { DateField("Vorgemerkt für", due, { own = true; manual = it }, Modifier.fillMaxWidth()); if (due <= on) Text("Der Termin muss nach der Impfung liegen.", color = MaterialTheme.colorScheme.error) } else Text("Kein Termin vorgemerkt.")
            if (sug != null) Small("Vorschlag: ${sug.why} (${sug.date.format(dDate)})") else if (stage == Vaccines.PRIMARY) Small("Den Abstand zur nächsten Dosis nennt dir die Praxis.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (due != null) TextButton({ own = true; manual = null }) { Text("Keinen Termin") } else TextButton({ own = true; manual = sug?.date ?: maxOf(on, today).plusMonths(1) }) { Text("Termin vormerken") }; if (own && sug != null && sug.date != due) TextButton({ own = false }) { Text("Vorschlag übernehmen") } } }
        Field("Reaktion auf die Impfung", react, { react = it }, hint = "Freiwillig, z. B. Fieber am nächsten Tag"); Field("Notiz", note, { note = it }, lines = 2)
    }
    if (del && e != null) Confirm("Impfung löschen?", "Der Eintrag vom ${e.at.format(dDate)} wird endgültig gelöscht.", "Löschen", { del = false }) { Store.delete(setOf(e.id)); nav.back() }
}
