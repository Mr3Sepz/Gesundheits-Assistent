@file:OptIn(ExperimentalLayoutApi::class)
package io.github.mr3sepz.gesundheit.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.dp
import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import java.time.*

@Composable
fun NewEntry(s: AppState) {
    val nav = LocalNav.current
    @Composable fun row(t: String, sub: String?, i: androidx.compose.ui.graphics.vector.ImageVector, x: Screen) = NavRow(t, sub, i) { nav.back(); nav.go(x) }
    @Composable fun metric(id: String, i: androidx.compose.ui.graphics.vector.ImageVector) { val m = Catalog.get(id)!!; row(m.name, m.hint.ifEmpty { null }, i, Screen.Edit(id)) }
    Page("Neuer Eintrag", nav::back) {
        Panel("Blutdruck") { metric(T.PRESS, Icons.Default.Favorite); metric(T.PRESS_DAY, Icons.Default.LightMode); metric(T.PRESS_NIGHT, Icons.Default.DarkMode); metric(T.PRESS_24H, Icons.Default.Schedule) }
        Panel("Blutwerte") { row("Galle / Leber", "Leberenzyme, Bilirubin, Antikörper und weitere", Icons.Default.Science, Screen.Panel(Cat.LIVER)); row("Blutfette (Lipide)", "LDL, HDL, Triglyceride, Gesamtcholesterin, Lp(a), ApoB, hs-CRP", Icons.Default.WaterDrop, Screen.Panel(Cat.LIPID)); row("Vitamine", "Vitamin D, B12 und weitere", Icons.Default.Science, Screen.Panel(Cat.VITAMIN)); metric(T.GLUC, Icons.Default.Bloodtype); metric(T.GLUC2H, Icons.Default.Bloodtype); listOf(T.A1C,T.EGFR,T.UACR).forEach { metric(it,Icons.Default.Science) } }
        Panel("Medikamente") { row("Medikament genommen", "Einzelne Einnahme eintragen", Icons.Default.Medication, Screen.Edit(T.MED)); row("Medikamentenplan", "Einnahmezeiträume und optionale Erinnerungen", Icons.Default.Alarm, Screen.Plans) }
        Panel("Impfungen") { row("Impfung eintragen", "Impfstoff, Charge und nächster Termin", Icons.Default.Vaccines, Screen.Shot()); row("Impfübersicht", "Schutz, Termine und STIKO-Empfehlungen", Icons.Default.VerifiedUser, Screen.Vaccines) }
        Panel("Körper") { metric(T.CAC, Icons.Default.Favorite); metric(T.WEIGHT, Icons.Default.MonitorWeight); metric(T.WAIST, Icons.Default.Straighten); metric(T.HEIGHT, Icons.Default.Height); metric(T.TEMP, Icons.Default.Thermostat); metric(T.FAT, Icons.Default.Percent); metric(T.WATER, Icons.Default.Percent) }
        Panel("Alltag") { metric(T.SLEEP,Icons.Default.DarkMode); metric(T.ALCOHOL, Icons.Default.LocalBar); metric(T.PHYSACT, Icons.Default.DirectionsRun2); metric(T.SMOK, Icons.Default.SmokingRooms); if (s.config.stool) { metric(T.STOOL, Icons.Default.Wc); metric(T.URINE, Icons.Default.Wc) }; metric(T.NOTE, Icons.Default.EditNote) }
        Panel("Eigene Felder") { Catalog.custom.forEach { metric(it.id, Icons.Default.Tune) }; NavRow("Eigenes Feld anlegen", "Beliebiger Wert mit eigener Einheit", Icons.Default.Add) { nav.back(); nav.go(Screen.Customs) } }
    }
}
private val Icons.Filled.DirectionsRun2 get() = Icons.Default.FitnessCenter

private fun num(v: Double?, dec: Int): String = v?.let { String.format(java.util.Locale.GERMANY, "%.${dec}f", it) } ?: ""

/** Prüft die Eingabe in der gewählten Einheit und liefert den Grundwert oder einen Fehlertext. */
private fun check(m: Metric, u: MUnit, t: String): Pair<Double?, String?> { val v = parseNumber(t) ?: return null to "Bitte eine Zahl eingeben"; val b = u.toBase(v)
    return if (b < m.min || b > m.max) null to "Möglich sind ${u.format(m.min)} bis ${u.format(m.max)}" else b to null }

@Composable
fun EntryForm(s: AppState, type: String, e: Entry?) {
    if(type==T.SLEEP) { SleepForm(s,e); return }
    if(type==T.WEAR && e!=null) { WearNight(s.entries.firstOrNull { it.id==e.id } ?: e, LocalNav.current.filter.wear); return }
    val nav = LocalNav.current; val m = Catalog.get(type) ?: run { UnknownEntry(e); return }; var tried by remember { mutableStateOf(false) }; var del by remember { mutableStateOf(false) }
    val refs = remember { mutableStateMapOf<String,LabRange>() }
    val now = remember { LocalDateTime.now().withSecond(0).withNano(0) }; val avg = m.kind == Kind.PRESSURE && type != T.PRESS
    var at by remember { mutableStateOf(e?.at ?: now) }; var note by remember { mutableStateOf(e?.note ?: "") }; var unit by remember { mutableIntStateOf(s.config.unit(type)) }
    val u = m.unit(unit); val dec = if (e?.calculated == true) 1 else u.decimals
    var a by remember { mutableStateOf(if (m.kind == Kind.PRESSURE) num(e?.v1, if (e?.calculated == true) 1 else 0) else num(e?.v1?.let { u.fromBase(it) }, dec)) }
    var b by remember { mutableStateOf(num(e?.v2, if (e?.calculated == true) 1 else 0)) }; var c by remember { mutableStateOf(num(e?.v3, 0)) }
    val attrs = remember { mutableStateMapOf<String, String>().apply { putAll(e?.attrs ?: emptyMap()); if (type == T.PRESS && e == null) { put("cond", "RECOMMENDED"); put("arm", s.entries.firstOrNull { it.type == T.PRESS && it.attrs["arm"] != null }?.attrs?.get("arm") ?: "L"); put("rhythm", "0") }; if (type == T.MED && e == null) { put("status", Med.TAKEN); put("unit", "mg") } } }
    var i1 by remember { mutableIntStateOf(e?.v1?.toInt() ?: if (m.kind == Kind.NOTE) 1 else 0) }; var i2 by remember { mutableIntStateOf(e?.v2?.toInt() ?: 0) }
    val base = check(m, u, a); val dia = check(m, u, b); val pulse = if (c.isBlank()) null to null else parseNumber(c).let { p -> if (p == null || p !in 20.0..300.0) null to "20 bis 300" else p to null }
    val h = a.toIntOrNull()
    var hh by remember { mutableStateOf(e?.v1?.let { "${it.toInt() / 60}" } ?: "0") }; var mm by remember { mutableStateOf(e?.v1?.let { "${Math.round(it).toInt() % 60}" } ?: "30") }
    val dur = (parseNumber(hh.ifBlank { "0" }) ?: -1.0) * 60 + (parseNumber(mm.ifBlank { "0" }) ?: -10000.0)
    var dose by remember { mutableStateOf(e?.v1?.takeIf { it > 0 && type == T.MED }?.let { fmtShort(it) } ?: "") }; var amount by remember { mutableStateOf(e?.v2?.let { fmtShort(it) } ?: "1") }
    val future = (if(type==T.ALCOHOL) at.toLocalDate()>now.toLocalDate() else at > LocalDateTime.now().plusMinutes(5)) && !(avg && at.toLocalDate() <= now.toLocalDate()) && !(type == T.MED && attrs["status"] == Med.SCHEDULED)
    val duplicate = type == T.ALCOHOL && s.entries.any { it.type == type && it.at.toLocalDate()==at.toLocalDate() && it.id != e?.id }
    val ok = !duplicate && !future && when (m.kind) { Kind.PRESSURE -> base.first != null && dia.first != null && base.first!! > dia.first!! && pulse.second == null; Kind.VALUE -> base.first != null; Kind.DURATION -> dur in 1.0..1440.0
        Kind.MEDICATION -> !attrs["name"].isNullOrBlank() && Med.fraction(amount) != null && (dose.isBlank() || parseNumber(dose) != null); Kind.NOTE -> note.isNotBlank(); else -> true }
    fun build(): Entry { val x = (e ?: Entry(type = type, at = at)).copy(at = if (avg) Pressure.stamp(type, at.toLocalDate()) else if(type==T.ALCOHOL) AlcoholDay.start(at.toLocalDate()) else at, note = note.trim(), attrs = attrs.filterValues { it.isNotEmpty() }.let { if (avg) it - "calc" - "n" - "full" else it }.toMap(), source = if (avg) "" else e?.source ?: "")
        return when (m.kind) { Kind.PRESSURE -> x.copy(v1 = base.first, v2 = dia.first, v3 = pulse.first); Kind.VALUE -> x.copy(v1 = base.first); Kind.DURATION -> x.copy(v1 = dur); Kind.MEDICATION -> x.copy(v1 = parseNumber(dose) ?: 0.0, v2 = Med.fraction(amount)); Kind.STOOL -> x.copy(v1 = i1.toDouble(), v2 = i2.toDouble()); else -> x.copy(v1 = i1.toDouble()) } }
    val drugName=attrs["name"].orEmpty()
    var tags by remember(drugName.medKey()) { mutableStateOf(s.config.assigned[drugName.medKey()].orEmpty()) }
    fun save() { tried = true; if (!ok) return; if (unit != s.config.unit(type)) Store.config { it.copy(units = it.units + (type to unit)) }; val item = build()
        rememberDefaults(refs)
        if(type==T.MED) assignLabels(drugName,tags)
        Store.save(item.withRange(refs)); nav.back() }
    Page(m.name, nav::back, actions = { if (e != null) IconButton({ del = true }) { Icon(Icons.Default.Delete, "Löschen") } }, bottom = { Btn("Abbrechen", nav::back); Btn("Speichern", ::save, primary = true) }) {
        if(type==T.MED && e==null) DoseSwitch(true)
        if (e?.calculated == true) Panel { Text("Dieser Durchschnitt wurde aus ${e.attrs["n"]} Messungen berechnet. Speicherst du ihn hier, gilt er als von Hand eingetragen und wird nicht mehr automatisch aktualisiert.") }
        else if (m.hint.isNotEmpty()) Small(m.hint)
        if (avg || type==T.ALCOHOL) DateField("Tag", at.toLocalDate(), { at = if(type==T.ALCOHOL) AlcoholDay.start(it) else it.atTime(12, 0) }, Modifier.fillMaxWidth()) else DateTimeRow(at) { at = it }
        if (type == T.ALCOHOL) Small("Zeitraum: 12 Uhr dieses Tages bis 12 Uhr am Folgetag.")
        if (type == T.PRESS_NIGHT) Small("Gemeint ist das Aufwachdatum, auch bei Schlafbeginn nach Mitternacht.")
        if (duplicate) {
            val existing=s.entries.first { it.type==type && it.at.toLocalDate()==at.toLocalDate() && it.id!=e?.id }
            TextButton({ nav.back(); nav.edit(existing) }) { Text("Tageswert ${fmtShort(existing.v1 ?: 0.0)} g bearbeiten") }
        }
        if (future) Text("Das Datum liegt in der Zukunft.", color = MaterialTheme.colorScheme.error)
        when (m.kind) {
            Kind.PRESSURE -> {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Field("Systolisch", a, { a = it }, Modifier.weight(1f), true, "mmHg", if (tried) base.second else null); Field("Diastolisch", b, { b = it }, Modifier.weight(1f), true, "mmHg", if (tried) dia.second else null) }
                if (base.first != null && dia.first != null && base.first!! <= dia.first!!) Text("Der systolische Wert muss größer sein als der diastolische.", color = MaterialTheme.colorScheme.error)
                Field("Puls (freiwillig)", c, { c = it }, number = true, suffix = "pro Minute", error = pulse.second)
                if (type == T.PRESS) { Choice("Arm", listOf("" to "Keine Angabe") + Catalog.arms, attrs["arm"] ?: "", { attrs["arm"] = it }); Choice("Umstände", Catalog.conditions, attrs["cond"] ?: "RECOMMENDED", { attrs["cond"] = it }); Choice("Herzrhythmus", listOf("" to "Keine Angabe") + Catalog.rhythms, attrs["rhythm"] ?: "", { attrs["rhythm"] = it })
                    attrs["flag"]?.let { Small("Hinweis des Geräts: $it") }; attrs["act"]?.let { Small("Vor der Messung: $it") } } }
            Kind.VALUE -> { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Field(if(type==T.ALCOHOL && a.isBlank()) "Tageswert –" else "Wert", a, { a = it }, Modifier.weight(1.4f), true, if (m.units.size == 1) u.label else null, if (tried) base.second else null)
                if (m.units.size > 1) Choice("Einheit", m.units.mapIndexed { i, x -> i to x.label }, unit, { n -> parseNumber(a)?.let { v -> a = num(m.unit(n).fromBase(u.toBase(v)), m.unit(n).decimals) }; unit = n }, Modifier.weight(1f)) } }
            Kind.DURATION -> { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Field("Stunden", hh, { hh = it }, Modifier.weight(1f), true); Field("Minuten", mm, { mm = it }, Modifier.weight(1f), true) }; if (tried && dur !in 1.0..1440.0) Text("Bitte zwischen 1 Minute und 24 Stunden.", color = MaterialTheme.colorScheme.error); Small("Gemeint ist Bewegung, die dich leicht außer Atem bringt.") }
            Kind.STOOL -> { Choice("Beschaffenheit", Catalog.stool.mapIndexed { i, t -> i to t }, i1, { i1 = it }); Choice("Menge", Catalog.amount.mapIndexed { i, t -> i to t }, i2, { i2 = it }) }
            Kind.URINE -> Choice("Befund", Catalog.urine.mapIndexed { i, t -> i to t }, i1, { i1 = it })
            Kind.NOTE -> Choice("Wichtigkeit", Catalog.importance.mapIndexed { i, t -> i to t }, i1, { i1 = it })
            Kind.RESULT, Kind.VACCINE -> {}
            Kind.MEDICATION -> { MedName(s, attrs["name"] ?: "", tried) { n, p -> attrs["name"] = n; p?.let { dose = if (it.first > 0) fmtShort(it.first) else ""; attrs["unit"] = it.second } }
                LabelEditor(s.config,drugName,tags) { tags=it }
                DoseRow(dose, { dose = it }, attrs["unit"] ?: "mg", { attrs["unit"] = it }); Field("Anzahl", amount, { amount = it }, error = if (Med.fraction(amount) == null) "Zahl oder Bruch, z. B. 1/2" else null, hint = "Auch Brüche wie 1/2 oder 1 1/2")
                Choice("Status", listOf(Med.TAKEN to "Genommen", Med.SKIPPED to "Ausgelassen") + if (e?.pending == true) listOf(Med.SCHEDULED to "Noch offen") else emptyList(), attrs["status"] ?: Med.TAKEN, { attrs["status"] = it }) }
        }
        if (Labs.numeric(m)) RangeButton(s.config,m,u,at,e,refs)
        Field(if (m.kind == Kind.NOTE) "Text" else "Notiz", note, { note = it }, lines = if (m.kind == Kind.NOTE) 4 else 2, error = if (tried && m.kind == Kind.NOTE && note.isBlank()) "Bitte Text eingeben" else null)
    }
    if (del && e != null) Confirm("Eintrag löschen?", "Der Eintrag vom ${e.at.format(Exporter.dt)} wird endgültig gelöscht.", "Löschen", { del = false }) { Store.delete(setOf(e.id)); nav.back() }
}
@Composable private fun UnknownEntry(e: Entry?) { val nav = LocalNav.current; Page("Unbekannter Eintrag", nav::back) { Text("Das zugehörige eigene Feld gibt es nicht mehr."); if (e != null) Btn("Eintrag löschen", { Store.delete(setOf(e.id)); nav.back() }) } }

@Composable
fun MedName(s: AppState, v: String, tried: Boolean, onChange: (String, Pair<Double, String>?) -> Unit) {
    val known = remember(s.entries, s.plans) { (s.plans.map { it.name to (it.dose to it.unit) } + s.entries.filter { it.type == T.MED }.map { (it.attrs["name"] ?: "") to ((it.v1 ?: 0.0) to (it.attrs["unit"] ?: "")) }).filter { it.first.isNotBlank() }.distinct().take(200) }
    Field("Name des Medikaments", v, { onChange(it, null) }, error = if (tried && v.isBlank()) "Bitte Namen eingeben" else null)
    val hits = known.filter { it.first.contains(v.trim(), true) && !(it.first == v) }.take(5)
    if (hits.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { hits.forEach { (n, d) -> AssistChip({ onChange(n, d) }, { Text(n + if (d.first > 0) " ${fmtShort(d.first)} ${d.second}" else "") }) } }
}
@Composable
fun DoseRow(dose: String, onDose: (String) -> Unit, unit: String, onUnit: (String) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Field("Stärke pro Stück", dose, onDose, Modifier.weight(1.3f), true, error = if (dose.isNotBlank() && parseNumber(dose) == null) "Keine Zahl" else null, hint = "leer = keine Angabe"); Choice("Einheit", (Med.units + unit).filter { it.isNotEmpty() }.distinct().map { it to it }, unit, onUnit, Modifier.weight(1f)) }

/** Alle Werte eines Laborbefunds auf einmal. Beim Bearbeiten werden alle Werte desselben Zeitpunkts geladen. */
@Composable
fun PanelForm(s: AppState, cat: Cat, at0: LocalDateTime?) {
    val nav = LocalNav.current; val old = remember { s.entries.filter { at0 != null && it.at == at0 && Catalog.get(it.type)?.cat == cat }.associateBy { it.type } }
    var at by remember { mutableStateOf(at0 ?: LocalDateTime.now().withSecond(0).withNano(0)) }; var note by remember { mutableStateOf(old.values.firstOrNull { it.note.isNotEmpty() }?.note ?: "") }
    val refs = remember { mutableStateMapOf<String,LabRange>() }
    val ms = Catalog.of(cat).filter { it.id != T.LPA_MG }; var more by remember { mutableStateOf(old.keys.any { it !in Catalog.primaryVitamins }) }; var lpaMg by remember { mutableStateOf(T.LPA_MG in old || T.LPA_NMOL !in old && s.entries.firstOrNull { it.type == T.LPA_MG || it.type == T.LPA_NMOL }?.type == T.LPA_MG) }
    val units = remember { mutableStateMapOf<String, Int>().apply { ms.forEach { put(it.id, s.config.unit(it.id)) } } }
    val text = remember { mutableStateMapOf<String, String>().apply { Catalog.of(cat).forEach { m -> old[m.id]?.attrs?.get("result")?.let { put(m.id,it) }; old[m.id]?.v1?.let { put(m.id, m.unit(s.config.unit(m.id)).format(it)) } } } }; var tried by remember { mutableStateOf(false) }; var del by remember { mutableStateOf(false) }
    fun active() = ms.map { if (it.id == T.LPA_NMOL && lpaMg) Catalog.get(T.LPA_MG)!! else it }
    fun err(m: Metric): String? = if (m.kind == Kind.RESULT) null else text[m.id]?.takeIf { it.isNotBlank() }?.let { check(m, m.unit(units[m.id] ?: 0), it).second }
    fun save() { tried = true; val filled = active().filter { !text[it.id].isNullOrBlank() }; if (filled.isEmpty() || filled.any { err(it) != null } || at > LocalDateTime.now().plusMinutes(5)) return
        val list = filled.map { m ->
            if (m.kind == Kind.RESULT) {
                val e = old[m.id] ?: Entry(type=m.id,at=at)
                return@map e.copy(at=at, note=note.trim(), attrs=e.attrs + ("result" to text.getValue(m.id).trim()))
            }
            val v = check(m, m.unit(units[m.id] ?: 0), text[m.id]!!).first!!; val o = old[m.id]
            // Unveränderte Anzeige behält den exakt gespeicherten Wert, damit durch Runden nichts driftet.
            val same = o?.v1 != null && m.unit(units[m.id] ?: 0).format(o.v1) == text[m.id]; (o ?: Entry(type = m.id, at = at)).copy(at = at, v1 = if (same) o!!.v1 else v, note = note.trim()).withRange(refs) }
        rememberDefaults(refs.filterKeys { id -> filled.any { it.id==id } })
        val changed = units.filter { (k, v) -> v != s.config.unit(k) }; if (changed.isNotEmpty()) Store.config { it.copy(units = it.units + changed) }
        Store.save(*list.toTypedArray(), delete = old.values.filter { o -> list.none { it.id == o.id } }.mapTo(HashSet()) { it.id }); nav.back() }
    Page(cat.title, nav::back, actions = { if (old.isNotEmpty()) IconButton({ del = true }) { Icon(Icons.Default.Delete, "Löschen") } }, bottom = { Btn("Abbrechen", nav::back); Btn("Speichern", ::save, primary = true) }) {
        Small("Trag nur ein, was auf deinem Befund steht. Leere Felder werden nicht gespeichert. Achte auf die Einheit."); DateTimeRow(at) { at = it }
        if (at > LocalDateTime.now().plusMinutes(5)) Text("Das Datum liegt in der Zukunft.", color = MaterialTheme.colorScheme.error)
        if (tried && active().all { text[it.id].isNullOrBlank() }) Text("Bitte mindestens einen Wert eingeben.", color = MaterialTheme.colorScheme.error)
        active().filter { cat != Cat.VITAMIN || more || it.id in Catalog.primaryVitamins }.forEach { m ->
            if (m.kind == Kind.RESULT) {
                Field(m.name, text[m.id].orEmpty(), { text[m.id]=it }, hint=if(m.id in listOf("SMA","ANA","AMA")) "Befund oder Titer, z. B. <1:80" else "Befund oder ergänzender Text")
                FlowRow { listOf("Negativ","Positiv","Grenzwertig","Unklar").forEach { label ->
                    TextButton({ text[m.id]=label }) { Text(label) }
                } }
                return@forEach
            }
            val lpa = m.id == T.LPA_MG || m.id == T.LPA_NMOL; val un = units[m.id] ?: 0
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Field(if (lpa) "Lipoprotein(a) – Lp(a)" else m.name, text[m.id] ?: "", { text[m.id] = it }, Modifier.weight(1.6f), true, if (!lpa && m.units.size == 1) m.units[0].label else null, err(m), m.hint.ifEmpty { null })
                if (lpa) Choice("Einheit", listOf(false to "nmol/l", true to "mg/dl"), lpaMg, { lpaMg = it }, Modifier.weight(1f))
                else if (m.units.size > 1) Choice("Einheit", m.units.mapIndexed { i, x -> i to x.label }, un, { n ->
                    parseNumber(text[m.id])?.let { v -> text[m.id] = m.unit(n).format(m.unit(un).toBase(v)) }
                    units[m.id] = n
                }, Modifier.weight(1f)) }
            if (m.id==T.LDL) {
                val target = LocalRisk.current.range
                val value = parseNumber(text[m.id])?.let { m.unit(un).toBase(it) }
                TextButton({ nav.go(Screen.Risk) }) {
                    Text("LDL-Ziel · "+(target?.label(m.unit(un)) ?: "Festlegen"),
                        color=if(target!=null && value!=null) levelColor(if(target.flag(value)=="✓") 0 else 3) else MaterialTheme.colorScheme.primary)
                }
            }
            if (!text[m.id].isNullOrBlank() && (m.id!=T.LDL || LocalRisk.current.range==null)) RangeButton(s.config,m,m.unit(un),at,old[m.id],refs)
        }
        if (cat == Cat.VITAMIN) TextButton({ more = !more }) { Text(if (more) "Weniger Vitamine zeigen" else "Weitere Vitamine zeigen") }
        val tc = parseNumber(text[T.TC]); val hdl = parseNumber(text[T.HDL]); if (cat == Cat.LIPID && tc != null && hdl != null && units[T.TC] == units[T.HDL] && tc > hdl) Catalog.get(T.TC)!!.unit(units[T.TC] ?: 0).let { Small("Daraus berechnet: Non-HDL-Cholesterin ${fmt(tc - hdl, it.decimals)} ${it.label}") }
        Field("Notiz", note, { note = it }, lines = 2) }
    if (del) Confirm("Werte löschen?", "Alle ${old.size} Werte dieses Befunds werden endgültig gelöscht.", "Löschen", { del = false }) { Store.delete(old.values.mapTo(HashSet()) { it.id }); nav.back() }
}

@Composable
fun PlansPage(s: AppState) {
    val nav = LocalNav.current
    val now = LocalDateTime.now()
    val singles=s.entries.filter { it.singleDose() }.associateBy { -it.id }
    val ended=singles.map { (id,e) ->
        MedPlan(id,e.attrs.getValue("name"),(e.v1 ?: 0.0)*(e.v2 ?: 1.0),e.attrs["unit"].orEmpty(),start=e.at,end=e.at)
    }
    val future=s.plans.filter { it.start>now }.sortedBy { it.start }
    val (on,off)=s.plans.filter { it.start<=now }.partition { Med.active(it,now) }
    Page("Medikamentenplan",nav::back,bottom={ Btn("Medikament",{nav.go(Screen.Plan(null))},primary=true,icon=Icons.Default.Add) }) {
        if(on.isNotEmpty()) {
            PlanRows(on,true,s.config.activeSort,s.config,emptyMap())
            if (on.any { it.scheme.isNotEmpty() }) Small("Schema: morgens – mittags – abends – nachts")
            if (!s.config.remind && on.any { it.alert }) Small("Erinnerungen sind in den Einstellungen ausgeschaltet.")
        }
        if (future.isNotEmpty()) Text("Geplant", style = MaterialTheme.typography.titleMedium)
        future.forEach { p -> Panel(p.label(), onClick = { nav.go(Screen.Plan(p)) }) { Small("Ab ${p.start.format(dDate)} · ${Med.compact(p)}") } }
        if (off.isNotEmpty() || ended.isNotEmpty()) PlanRows(off+ended,false,s.config.planSort,s.config,singles)
        if(s.plans.isEmpty() && ended.isEmpty()) Text("Noch keine Medikamente.")
    }
}

private val compactDate = java.time.format.DateTimeFormatter.ofPattern("dd.MM.yy")

@Composable
private fun PlanRows(all: List<MedPlan>, active: Boolean, sort: Int,c:Config,singles:Map<Long,Entry>) {
    val nav = LocalNav.current
    val labels = if (active) listOf("Medikament","Dosis","Einnahme","seit") else listOf("Medikament","Dosis","von","bis")
    val weights = if (active) listOf(34f,19f,27f,20f) else listOf(34f,19f,24f,23f)
    val open=if(active) nav.planSearch else nav.pastSearch
    val query=if(!open) "" else if(active) nav.planQuery else nav.pastQuery
    val plans=all.filter { PlanView.matches(it.name+" "+c.assigned[it.name.medKey()].orEmpty().joinToString(" "),query) }
    val title=if(active) "Aktiv" else "Beendet"
    Row(verticalAlignment=Alignment.CenterVertically) {
        Text("$title (${plans.size})",style=MaterialTheme.typography.titleLarge)
        IconButton({if(active) nav.planSearch=!open else nav.pastSearch=!open}) {
            Icon(if(open) Icons.Default.Close else Icons.Default.Search,"$title durchsuchen")
        }
    }
    if(open) {
        OutlinedTextField(query,{if(active) nav.planQuery=it else nav.pastQuery=it},Modifier.fillMaxWidth(),singleLine=true,
            label={Text("Name oder Label")},trailingIcon={IconButton({if(active) nav.planQuery="" else nav.pastQuery=""}) { Icon(Icons.Default.Clear,"Suchtext löschen") }})
        Small("Mehrfachsuche mit +, z. B. Neb + Vitamin D. Ein Treffer genügt. Leerzeichen um + sind optional.")
        if(plans.isEmpty()) Small("Keine Treffer")
    }
    Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically) {
            labels.forEachIndexed { i,label ->
                val col = listOf(0,-1,1,2)[i]
                val selected = sort>=0 && sort/2==col
                val click = if (col<0) Modifier else Modifier.clickable {
                    Store.config { c -> if (active) c.copy(activeSort=PlanView.nextSort(c.activeSort,col))
                        else c.copy(planSort=PlanView.nextSort(c.planSort,col)) }
                }
                Row(Modifier.weight(weights[i]).then(click).heightIn(min=44.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(label,Modifier.weight(1f,fill=false),style=MaterialTheme.typography.labelSmall)
                    if (col>=0) Text(if (!selected) "↕" else if (sort%2==0) "↑" else "↓",
                        color=if(selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        PlanView.sorted(plans,active,sort).forEach { p ->
            Surface(onClick={singles[p.id]?.let { nav.edit(it) } ?: nav.go(Screen.Plan(p))},shape=MaterialTheme.shapes.medium,
                color=if(active) Color(0xFFB9E89D) else Color(0xFF101012),
                contentColor=if(active) Color(0xFF103B1D) else Color.White) {
                Row(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(horizontal=8.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                    val start = p.start.format(compactDate)
                    val cells = listOf(p.name,PlanView.label(p)) + if (active) listOf(Med.compact(p),start)
                        else listOf(start,Med.finish(p)?.format(compactDate) ?: "–")
                    cells.forEachIndexed { i,t ->
                        val date = i==3 || (!active && i==2)
                        Row(Modifier.weight(weights[i]),verticalAlignment=Alignment.CenterVertically) {
                            Text(t,Modifier.weight(1f).padding(end=2.dp),
                                style=if(date) MaterialTheme.typography.bodySmall else MaterialTheme.typography.labelLarge,
                                fontStyle=if(date) androidx.compose.ui.text.font.FontStyle.Italic else null,
                                fontWeight=if(date) FontWeight.Normal else FontWeight.Bold)
                            if (!active && i==2) Text("– ",style=MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
    Small("Dosis beim Schema = Gesamtmenge am Einnahmetag. Sonst Stärke pro Stück.")
}

@Composable
fun PlanForm(s: AppState, p0: MedPlan?) {
    val nav = LocalNav.current; val now = remember { LocalDateTime.now().withSecond(0).withNano(0) }; var p by remember { mutableStateOf(p0 ?: MedPlan(name = "", start = now, track = false, alert = false)) }; var tried by remember { mutableStateOf(false) }; var ask by remember { mutableStateOf<String?>(null) }
    var dose by remember { mutableStateOf(if (p.dose > 0) fmtShort(p.dose) else "") }; var hours by remember { mutableStateOf("${p.everyHours}") }; var amount by remember { mutableStateOf(fmtShort(p.amount)) }; val times = remember { mutableStateListOf<Pair<LocalTime, String>>().apply { addAll(p.times.map { it.first to fmtShort(it.second) }) } }
    var useScheme by remember { mutableStateOf(p.scheme.isNotEmpty()) }
    var changeAt by remember { mutableStateOf(now) }
    val portions = remember { mutableStateListOf<String>().apply { addAll(p.scheme.ifEmpty { listOf(1.0,0.0,0.0,0.0) }.map { fmtShort(it) }) } }
    var limit by remember { mutableIntStateOf(if (p.limitDays != null) 1 else if (p.limitDoses != null) 2 else 0) }; var lim by remember { mutableStateOf(p.limitDays?.toString() ?: p.limitDoses?.let { fmtShort(it) } ?: "") }
    fun build(): MedPlan? { val d = if (dose.isBlank()) 0.0 else parseNumber(dose) ?: return null; val h = hours.toIntOrNull()?.takeIf { it in 1..168 } ?: 8; if (p.name.isBlank()) return null
        val am = Med.fraction(amount); if (p.end?.let { it < p.start } == true || d < 0) return null
        val scheme = if (useScheme && p.mode != Med.EVERY_HOURS) portions.map { if (parseNumber(it)==0.0) 0.0 else Med.fraction(it) ?: return null } else emptyList()
        if (scheme.isNotEmpty() && scheme.none { it>0 }) return null
        val ts = if (scheme.isNotEmpty()) s.config.hours.zip(scheme).filter { it.second>0 } else times.map { it.first to (Med.fraction(it.second) ?: return null) }; if (p.mode == Med.EVERY_HOURS) { if (am == null || hours.toIntOrNull() !in 1..168) return null } else if (ts.isEmpty() && (p.alert || p.track)) return null
        val l = if (limit == 0) null else parseNumber(lim)?.takeIf { it >= 1 } ?: return null
        return p.copy(scheme = scheme, name = p.name.trim(), dose = d, everyHours = h, amount = am ?: 1.0, times = if (ts.isEmpty()) p.times else ts, limitDays = if (limit == 1) l!!.toInt() else null, limitDoses = if (limit == 2) l else null) }
    val schedule = p0 != null && build()?.let {
        it.dose != p0.dose || it.unit != p0.unit || it.times != p0.times || it.mode != p0.mode ||
            it.everyHours != p0.everyHours || it.amount != p0.amount || it.scheme != p0.scheme
    } == true
    var tags by remember(p.name.medKey()) { mutableStateOf(s.config.assigned[p.name.medKey()].orEmpty()) }
    fun save(split: Boolean?) { tried = true; val n = build() ?: return
        if (p0 != null && schedule && split == null && p0.start < now && Med.active(p0,now)) { ask = "change"; return }
        assignLabels(n.name,tags)
        if (split == true) { Store.savePlan(n.copy(id = 0, start = changeAt), p0!!.copy(end = changeAt.minusMinutes(1))) } else Store.savePlan(n); nav.back() }
    Page(if (p0 == null) "Neues Medikament" else "Medikament bearbeiten", nav::back, actions = { if (p0 != null) IconButton({ ask = "delete" }) { Icon(Icons.Default.Delete, "Löschen") } }, bottom = { Btn("Abbrechen", nav::back); Btn("Speichern", { save(null) }, primary = true) }) {
        if(p0==null) DoseSwitch(false)
        MedName(s, p.name, tried) { n, d -> p = p.copy(name = n, unit = d?.second ?: p.unit); d?.let { dose = if (it.first > 0) fmtShort(it.first) else "" } }
        LabelEditor(s.config,p.name,tags) { tags=it }
        DoseRow(dose, { dose = it }, p.unit, { p = p.copy(unit = it) })
        Text("Beginn", style = MaterialTheme.typography.labelLarge); DateTimeRow(p.start) { p = p.copy(start = it) }
        Toggle("Ende festlegen", p.end != null) { on -> p = p.copy(end = if (on) maxOf(now,p.start) else null) }
        p.end?.let { end -> DateTimeRow(end) { p = p.copy(end=it) }; if (end < p.start) Small("Ende liegt vor Beginn.") }
        Toggle("An Einnahme erinnern", p.alert) { p = p.copy(alert=it) }
        if (p.alert && !s.config.remind) Small("Bitte Erinnerungen auch in den Einstellungen aktivieren.")
        Toggle("Einzelne Einnahmen im Tagebuch bestätigen", p.track) { p = p.copy(track=it) }
        Choice("Einnahme", Med.modes.mapIndexed { i, t -> i to t }, p.mode, { p = p.copy(mode = it) })
        if (p.mode != Med.EVERY_HOURS) Choice("Eingabe", listOf(false to "Uhrzeiten", true to "Einnahmeschema"), useScheme, { useScheme=it })
        if (p.mode == Med.EVERY_HOURS) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { Field("Stunden", hours, { hours = it }, Modifier.weight(1f), true, error = if (hours.toIntOrNull() !in 1..168) "1 bis 168" else null); Field("Anzahl", amount, { amount = it }, Modifier.weight(1f), error = if (Med.fraction(amount) == null) "Zahl oder Bruch" else null) }
        else if (useScheme) {
            Small("Morgens – mittags – abends – nachts · z. B. 0,5 oder 1/4")
            for (row in 0..1) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in row*2..row*2+1) Field("${Med.periods[i]} · ${s.config.hours[i]}", portions[i], { portions[i]=it }, Modifier.weight(1f))
            }
            build()?.let { Text(Med.compact(it)) }
        }
        else { times.forEachIndexed { i, (t, n) -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { TimeField("Uhrzeit", t, { times[i] = it to n }, Modifier.weight(1.2f)); Field("Anzahl", n, { times[i] = t to it }, Modifier.weight(1f), error = if (Med.fraction(n) == null) "z. B. 1/2" else null); IconButton({ times.removeAt(i) }, enabled = times.size > 1) { Icon(Icons.Default.Close, "Uhrzeit entfernen") } } }
            TextButton({ times.add((times.lastOrNull()?.first?.plusHours(4) ?: LocalTime.of(8, 0)) to "1") }) { Text("Uhrzeit hinzufügen") } }
        Choice("Dauer", listOf(0 to "Bis auf Weiteres", 1 to "Bestimmte Anzahl Tage", 2 to "Bestimmte Stückzahl"), limit, { limit = it }); if (limit > 0) Field(if (limit == 1) "Tage" else "Stück insgesamt", lim, { lim = it }, number = true, error = if (tried && (parseNumber(lim) ?: 0.0) < 1) "Mindestens 1" else null)
        Field("Notiz", p.note, { p = p.copy(note = it) }, lines = 2)
        if (tried && build() == null) Text("Bitte prüf die markierten Felder.", color = MaterialTheme.colorScheme.error)
        if (p0 != null && Med.active(p0, now)) Btn("Einnahme beenden", { ask = "stop" }) }
    when (ask) {
        "delete" -> Confirm("Plan löschen?", "Offene geplante Einnahmen verschwinden. Bereits bestätigte bleiben im Tagebuch.", "Löschen", { ask = null }) { Store.deletePlan(p0!!.id); nav.back() }
        "stop" -> Confirm("Einnahme beenden?", "Ab jetzt wird nicht mehr erinnert. Der Plan bleibt unter „Beendet“ sichtbar.", "Beenden", { ask = null }) { Store.savePlan(p0!!.copy(end = LocalDateTime.now().withSecond(0).withNano(0))); nav.back() }
        "change" -> AlertDialog(onDismissRequest = { ask=null }, title = { Text("Dosierung ändern ab …") },
            text = { Column {
                DateTimeRow(changeAt) { changeAt=it }
                Small("Eine Änderung beendet den vorherigen Zeitraum. Eine Korrektur berichtigt den gesamten Eintrag.")
            } },
            confirmButton = { TextButton({ ask=null; save(true) }, enabled = changeAt > p0!!.start && (p.end?.let { changeAt <= it } ?: true)) { Text("Neuer Zeitraum") } },
            dismissButton = { TextButton({ ask=null; save(false) }) { Text("Eintrag korrigieren") } })
    }
}

private fun Entry.withRange(edits: Map<String,LabRange>) =
    edits[type]?.let { copy(attrs=attrs + ("ref" to it.encode())) } ?: this

private fun rememberDefaults(edits: Map<String,LabRange>) {
    if (edits.isEmpty()) return
    Store.config { c -> c.copy(labDefaults = (c.labDefaults - edits.keys) +
        edits.filterValues { it.source=="Indiv" }.mapValues { it.value.encode() }) }
}

@Composable
private fun RangeButton(c: Config, m: Metric, u: MUnit, at: LocalDateTime, old: Entry?,
                        edits: MutableMap<String,LabRange>) {
    val auto = Labs.auto(m.id,c.person,at.toLocalDate())
    val current = edits[m.id] ?: if (old != null) LabRange.decode(old.attrs["ref"]) ?: LabRange("–")
        else LabRange.decode(c.labDefaults[m.id]) ?: auto
    var show by remember(m.id) { mutableStateOf(false) }
    TextButton({ show=true }) {
        Text(current.label(u) + " · Anpassen",color=when(current.source) {
            "Indiv" -> Color(0xFF9961D1)
            "Auto" -> Color(0xFF3888CE)
            else -> MaterialTheme.colorScheme.primary
        })
    }
    if (!show) return
    fun initial(v: Double?) = v?.let { fmt(u.fromBase(it),6).trimEnd('0').trimEnd(',') }.orEmpty()
    var low by remember { mutableStateOf(initial(current.low)) }
    var high by remember { mutableStateOf(initial(current.high)) }
    var sl by remember { mutableStateOf(current.strictLow) }
    var sh by remember { mutableStateOf(current.strictHigh) }
    val custom = LabRange("Indiv",parseNumber(low)?.let(u::toBase),parseNumber(high)?.let(u::toBase),sl,sh)
    val ok = custom.valid && (low.isBlank() || custom.low!=null) && (high.isBlank() || custom.high!=null)
    AlertDialog(onDismissRequest={show=false}, title={Text(m.short)}, text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Small("Auto ist eine Orientierung für Erwachsene. Maßgeblich ist der Laborbefund. Die Auswahl gilt für diese und künftige Messungen.")
            if (m.id==T.HOLO_TC && auto.valid) Small("HoloTC · 35–50 pmol/l ist der gelbe Grenzbereich. Über 151 pmol/l erscheint der Wert lila.")
            Btn("Auto · " + auto.label(u).removePrefix("Auto "), { edits[m.id]=auto; show=false })
            Small("Indiv · Nicht benötigte Grenze leer lassen.")
            Row { Choice("Von",listOf(false to "≥",true to ">"),sl,{sl=it},Modifier.weight(1f))
                Field("Untergrenze",low,{low=it},Modifier.weight(2f),true,u.label) }
            Row { Choice("Bis",listOf(false to "≤",true to "<"),sh,{sh=it},Modifier.weight(1f))
                Field("Obergrenze",high,{high=it},Modifier.weight(2f),true,u.label) }
            if (!ok) Small("Mindestens eine gültige Grenze angeben. Untergrenze muss kleiner sein.")
        }
    },confirmButton={TextButton({edits[m.id]=custom;show=false},enabled=ok){Text("Indiv übernehmen")}},
      dismissButton={TextButton({show=false}){Text("Abbrechen")}})
}

@Composable
internal fun WearNight(e:Entry,initial:WearO2.Filter=WearO2.Filter.ALL) {
    var filter by remember(e.id) { mutableStateOf(initial) }
    var info by remember { mutableStateOf(false) }
    val nav=LocalNav.current
    var deleting by remember { mutableStateOf(false) }
    var remove by remember { mutableStateOf<String?>(null) }
    remove?.let { key ->
        Confirm("Ereignis löschen?", "O₂-Ereignis vom "+LocalDateTime.parse(key).format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss"))+" wirklich löschen?", "Löschen", {remove=null}) {
            Store.removeEvent(e.id,key); remove=null
        }
    }
    Page("WearO2 · "+e.at.format(dDate),nav::back) {
        AlarmChoice(e.v3?.toInt()) { value -> Store.setAlarm(e.id,value) }
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text("O₂-Ereignisse · "+(e.v1 ?: 0.0).toInt(),Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
            IconButton({info=!info}) { Icon(Icons.Default.Info,"WearO2-Regel anzeigen") }
        }
        if(info) WearExplanation()
        Oxi.burden(e)?.let { Small("HBₒₓᵢ · "+fmt(it,2)+" %·min/h") }
        if(e.source!=Oxi.SOURCE) Small("Frühere Filterregel · Für eine neue Bewertung bitte die Originaldatei erneut importieren.")
        WearChoice(filter,true) { filter=it }
        val visible=if(e.source!=Oxi.SOURCE && filter in listOf(WearO2.Filter.HIGH,WearO2.Filter.NORMAL)) e.copy(attrs=emptyMap()) else WearO2.select(e,filter)
        if(visible.attrs.isEmpty()) Small("Keine passenden Messabschnitte.")
        visible.attrs.toSortedMap().forEach { (key,value) ->
            val g=WearO2.grade(value)
            val detail=WearO2.detail(value)
            Panel(if(WearO2.modern(value)) LocalDateTime.parse(key).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")) else "Früherer Eintrag") {
                Text(if(e.source!=Oxi.SOURCE && g!=WearO2.Grade.OUT) "Frühere Filterregel" else g.label,color=wearColor(g),fontWeight=FontWeight.Bold)
                Text(detail)
                if(value.startsWith("F2|")) {
                    val options=listOf("" to "Automatisch")+WearO2.Grade.entries.filter { it!=WearO2.Grade.OLD && it!=WearO2.Grade.UNKNOWN }.map {
                        it.name to if(it==WearO2.Grade.OUT) "Fehlalarm" else it.label
                    }
                    Choice("Bewertung",options,WearO2.manual(value)?.name.orEmpty(),{ v ->
                        Store.rateEvent(e.id,key,v.takeIf { it.isNotBlank() }?.let { WearO2.Grade.valueOf(it) })
                    })
                }
                IconButton({remove=key}) { Icon(Icons.Default.Delete,"Ereignis löschen · $key") }
            }
        }
        TextButton({deleting=true}) { Text("Nacht löschen") }
    }
    if(deleting) Confirm("Nacht löschen?","Die Nacht und alle zugehörigen Ereignisdetails werden gelöscht.","Löschen",{ deleting=false }) {
        Store.delete(setOf(e.id)); nav.back()
    }
}

@Composable
internal fun SleepFields(day:LocalDate,a:LocalTime,b:LocalTime,change:(LocalTime,LocalTime)->Unit) {
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        TimeField("Beginn",a,{change(it,b)},Modifier.weight(1f))
        TimeField("Ende",b,{change(a,it)},Modifier.weight(1f))
    }
    if(a==b) Text("Beginn und Ende müssen verschieden sein.",color=MaterialTheme.colorScheme.error)
    else {
        val item=Sleep.make(day,a,b,Sleep.MANUAL)
        Small("Beginn am "+Sleep.begin(item).format(dDate)+" · "+fmt(item.v1!!,2)+" h")
    }
}

@Composable
private fun SleepForm(s:AppState,e:Entry?) {
    val nav=LocalNav.current
    var day by remember { mutableStateOf(e?.at?.toLocalDate() ?: LocalDate.now()) }
    val old=s.entries.firstOrNull { it.type==T.SLEEP && it.at.toLocalDate()==day }
    var a by remember(day) { mutableStateOf(old?.let { Sleep.begin(it).toLocalTime() } ?: s.config.rules.nightStart) }
    var b by remember(day) { mutableStateOf(old?.let { Sleep.end(it).toLocalTime() } ?: s.config.rules.dayStart) }
    Page("Schlafzeit",nav::back) {
        if(e==null) DateField("Aufwachdatum",day,{day=it})
        else Text("Aufwachdatum · "+day.format(dDate))
        if(old!=null) Small("Bisher · "+Sleep.detail(old))
        SleepFields(day,a,b) { start,end -> a=start;b=end }
        Small("Speichern übernimmt die Zeiten als manuelle Eingabe und aktualisiert Blutdruckmittelwerte und O₂-Bewertungen.")
        Btn(if(old==null) "Speichern" else "Schlafzeit aktualisieren",{
            Store.save(Sleep.make(day,a,b,Sleep.MANUAL,old)); nav.back()
        },primary=true,enabled=a!=b && day<=LocalDate.now())
    }
}

@Composable
internal fun AlarmChoice(value:Int?,change:(Int?)->Unit) {
    Choice("Alarmschwelle SpO₂", (listOf<Int?>(null,0)+(100 downTo 1)).map { it to alarmText(it) },value,change)
}

@Composable
private fun LabelEditor(config:Config,name:String,selected:List<String>,set:(List<String>)->Unit) {
    var edit by remember { mutableStateOf(false) }
    var old by remember { mutableStateOf("") }
    var input by remember { mutableStateOf("") }
    Text("Labels · für alle Einträge mit diesem Namen")
    Chips(config.labels.map { it to it },selected.toSet()) {
        set(if(it in selected) selected-it else selected+it)
    }
    TextButton({ edit=true;old="";input="" }) { Text("＋ Label erstellen oder verwalten") }
    if(edit) {
        val n=input.trim()
        fun update(next:String?) {
            val previous=old
            Store.config { c ->
                val labels=(c.labels-previous)+listOfNotNull(next)
                c.copy(labels=labels,assigned=c.assigned.mapValues { (_,items) ->
                    items.mapNotNull { if(it==previous) next else it }
                })
            }
            set((selected-previous)+listOfNotNull(next?.takeIf { previous.isEmpty() || previous in selected }))
            edit=false
        }
        AlertDialog({edit=false},title={Text("Labels verwalten")},text={ Column {
            Choice("Label",listOf("" to "Neues Label")+config.labels.map { it to it },old,{old=it;input=it})
            Field("Bezeichnung",input,{input=it})
            if(old!="") Text("Änderungen gelten auch für frühere Einträge. Medikamente bleiben erhalten.")
        } },confirmButton={TextButton({update(n)},enabled=n.isNotEmpty() && config.labels.none { it!=old && it.equals(n,true) }) {Text("Speichern")} },
        dismissButton={ Row {
            if(old!="") TextButton({update(null)}) {Text("Label löschen")}
            TextButton({edit=false}) {Text("Abbrechen")}
        } })
    }
}
private fun assignLabels(name:String,labels:List<String>) {
    Store.config { c -> c.copy(assigned=c.assigned+(name.medKey() to labels.filter { it in c.labels })) }
}
@Composable
private fun DoseSwitch(single:Boolean) {
    val nav=LocalNav.current
    Choice("Art der Einnahme",listOf(true to "Einmalige Einnahme",false to "Regelmäßige Einnahme"),single,{
        if(it!=single) {nav.back();nav.go(if(it) Screen.Edit(T.MED) else Screen.Plan(null))}
    })
}
