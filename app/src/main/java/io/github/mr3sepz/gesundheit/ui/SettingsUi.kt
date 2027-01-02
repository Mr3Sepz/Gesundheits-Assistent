package io.github.mr3sepz.gesundheit.ui

import kotlinx.coroutines.launch
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.mr3sepz.gesundheit.BuildConfig
import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import java.time.LocalDate

@Composable
fun SettingsPage(s: AppState) {
    val nav = LocalNav.current; val c = s.config; val ctx = LocalContext.current; fun set(f: (Config) -> Config) = Store.config(f)
    Page("Einstellungen", nav::back) {
        Panel("Aussehen") {
            Choice("Thema", Look.entries.map { it to it.title }, c.look, { x -> set { it.copy(look = x) } })
            if (c.look == Look.MATERIAL) { Choice("Helligkeit", listOf(0 to "Wie das System", 1 to "Hell", 2 to "Dunkel"), c.dark, { x -> set { it.copy(dark = x) } }); if (Build.VERSION.SDK_INT >= 31) Toggle("Farben vom Hintergrundbild", c.dynamic) { x -> set { it.copy(dynamic = x) } } } }
        OverviewSettings(c)
        Panel("Blutdruck-Durchschnitte") {
            Text("Voreinstellung für fehlende Schlafzeiten. Bereits gespeicherte Zeiträume bleiben erhalten.")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { TimeField("Tag beginnt", c.rules.dayStart, { x -> if (x != c.rules.nightStart) set { it.copy(rules = it.rules.copy(dayStart = x)) } }, Modifier.weight(1f)); TimeField("Nacht beginnt", c.rules.nightStart, { x -> if (x != c.rules.dayStart) set { it.copy(rules = it.rules.copy(nightStart = x)) } }, Modifier.weight(1f)) }
            Small("Oxymeter · Korrekturen auch für gespeicherte Aufzeichnungen. Manuelle Zeiten bleiben erhalten.")
            val minutes=(0..120).map { it to "$it min" }
            Choice("Einschlafzeit nach Anlegen",minutes,c.rules.delay,{ v -> set { it.copy(rules=it.rules.copy(delay=v)) } })
            Choice("Wachzeit vor Ablegen",minutes,c.rules.early,{ v -> set { it.copy(rules=it.rules.copy(early=v)) } })
            Toggle("Messungen mit Gerätehinweis auslassen", c.rules.skipFlagged, "Zum Beispiel, wenn die Uhr „bewegt, möglicherweise ungenau“ meldet. Die Messung selbst bleibt im Tagebuch.") { x -> set { it.copy(rules = it.rules.copy(skipFlagged = x)) } }
            Toggle("24-Stunden-Wert nach Zeit gewichten", c.rules.weighted24h, "Sinnvoll, wenn tagsüber viel öfter gemessen wird als nachts. Aus: einfacher Durchschnitt aller Messungen.") { x -> set { it.copy(rules = it.rules.copy(weighted24h = x)) } }
            Small("Änderungen berechnen alle vorhandenen Durchschnitte neu.") }
        Panel("Oxymeter") {
            val scope=rememberCoroutineScope()
            var status by remember { mutableStateOf("") }
            var busy by remember { mutableStateOf(false) }
            Small("Die Neubewertung übernimmt Schlafzeit und manuelle Bewertungen. Für HBₒₓᵢ bei früheren Nächten bitte vollständige CSV-Dateien erneut importieren.")
            Btn("O₂-Ereignisse neu bewerten",{
                busy=true
                scope.launch {
                    try { status="Neu bewertet · "+Store.reassessWear()+" Nächte mit Messabschnitten" }
                    catch(e:Exception) { status="Neubewertung fehlgeschlagen · "+e.message }
                    finally { busy=false }
                }
            },enabled=!busy)
            if(status.isNotBlank()) Small(status)
        }
        Panel("Medikamente") {
            Small("Uhrzeiten für das Einnahmeschema")
            Med.periods.forEachIndexed { i, label ->
                TimeField(label, c.hours[i], { t ->
                    if (t !in c.hours) set { cfg -> cfg.copy(hours = cfg.hours.toMutableList().apply { this[i] = t }) }
                }, Modifier.fillMaxWidth())
            }
            Small("Bitte vier unterschiedliche Uhrzeiten wählen.")
            Toggle("An Einnahmen erinnern", c.remind) { x -> set { it.copy(remind = x) } }
            if (c.remind) { Choice("Nachfragen, wenn nicht bestätigt", listOf(0 to "Nie", 10 to "Nach 10 Minuten", 30 to "Nach 30 Minuten", 60 to "Nach 1 Stunde", 120 to "Nach 2 Stunden"), c.recheckMin, { x -> set { it.copy(recheckMin = x) } }); if (c.recheckMin > 0) Choice("Danach wiederholen", listOf(0 to "Nicht wiederholen", 30 to "Alle 30 Minuten", 60 to "Jede Stunde", 180 to "Alle 3 Stunden"), c.repeatMin, { x -> set { it.copy(repeatMin = x) } }) }
            Choice("Verpasste Einnahmen nachtragen", listOf(0 to "Nur heute", 1 to "Seit gestern", 3 to "Letzte 3 Tage", 7 to "Letzte 7 Tage"), c.daysBack, { x -> set { it.copy(daysBack = x) } })
            Btn("Ton und Vibration einstellen", { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) }) }
        Panel("Impfungen") { Toggle("An Impftermine erinnern", c.remindVac, "14 Tage vorher und am vorgemerkten Tag") { x -> set { it.copy(remindVac = x) } } }
        Panel("Einheiten") { Catalog.all.filter { it.units.size > 1 }.forEach { m -> Choice(m.name, m.units.mapIndexed { i, u -> i to u.label }, c.unit(m.id), { x -> set { it.copy(units = it.units + (m.id to x)) } }) } }
        Panel("Weitere Einträge") { Toggle("Stuhlgang und Wasserlassen anbieten", c.stool) { x -> set { it.copy(stool = x) } } }
    }
}

@Composable
fun PersonPage(s: AppState) {
    val nav = LocalNav.current; val p = s.config.person; fun set(f: (Person) -> Person) = Store.config { it.copy(person = f(it.person)) }
    @Composable fun q(t: String, v: Boolean, h: String? = null, f: (Person, Boolean) -> Person) = Toggle(t, v, h) { x -> set { f(it, x) } }
    Page("Basisdaten zur Person", nav::back) {
        Small("Alle Angaben sind freiwillig. Sie bleiben auf dem Gerät und werden nur für Grenzwerte und Risikorechner gebraucht.")
        Panel("Allgemein") { if (p.birth == null) Btn("Geburtsdatum angeben", { set { it.copy(birth = LocalDate.of(1990, 1, 1)) } }) else { DateField("Geburtsdatum", p.birth, { d -> if (d <= LocalDate.now()) set { it.copy(birth = d) } }, Modifier.fillMaxWidth()); TextButton({ set { it.copy(birth = null) } }) { Text("Geburtsdatum entfernen") } }
            Choice("Geschlecht für Grenzwerte", listOf(true to "Mann", false to "Frau"), p.male, { x -> set { it.copy(male = x) } })
            Choice("Grenzwerte für Taille und BMI", listOf(false to "Europa, Naher Osten, Afrika", true to "Asien, Süd- und Mittelamerika"), p.lowerLimits, { x -> set { it.copy(lowerLimits = x) } }) }
        Panel("Erkrankungen und Behandlung") { q("Diabetes Typ 1", p.diabetes1) { a, b -> a.copy(diabetes1 = b) }; q("Diabetes Typ 2", p.diabetes2) { a, b -> a.copy(diabetes2 = b) }; q("Schon einmal erhöhter Blutzucker", p.everHighGlucose) { a, b -> a.copy(everHighGlucose = b) }; q("Herz-Kreislauf-Erkrankung", p.cardio) { a, b -> a.copy(cardio = b) }
            q("Nierenerkrankung", p.kidney, "Ernsthaft, nicht Nierensteine oder behandelbare Infekte") { a, b -> a.copy(kidney = b) }; q("Festgestellter Organschaden", p.organ, "An Arterien, Gehirn, Augen, Herz oder Nieren") { a, b -> a.copy(organ = b) }; q("Blutdruckmedikamente, jetzt oder früher", p.bpTreatment) { a, b -> a.copy(bpTreatment = b) }; q("Behandlung der Blutfette", p.lipidTreatment) { a, b -> a.copy(lipidTreatment = b) }
            q("Bekannte dauerhafte Herzrhythmusstörung", p.arrhythmia) { a, b -> a.copy(arrhythmia = b) }; q("Bekanntes dauerhaftes Vorhofflimmern", p.atrialFib) { a, b -> a.copy(atrialFib = b) } }
        Panel("Familie") { q("Herz-Kreislauf-Erkrankung in jungen Jahren", p.famCardio, "Vater vor 55 oder Mutter vor 65") { a, b -> a.copy(famCardio = b) }; q("Diabetes: Eltern, Geschwister oder Kinder", p.famDiabClose) { a, b -> a.copy(famDiabClose = b) }; q("Diabetes: Großeltern, Onkel, Tante, Cousin oder Cousine", p.famDiabFar) { a, b -> a.copy(famDiabFar = b) } }
        Panel("Lebensstil") { q("Täglich Gemüse, Obst oder Beeren", p.vegetables) { a, b -> a.copy(vegetables = b) }; q("Körperlich aktive Arbeit", p.activeWork, "Mindestens 30 Minuten täglich mit erhöhtem Puls") { a, b -> a.copy(activeWork = b) } }
    }
}

@Composable
fun TargetsPage(s: AppState) {
    val nav = LocalNav.current; var edit by remember { mutableStateOf<Goal?>(null) }; var orig by remember { mutableStateOf<Goal?>(null) }
    fun name(id: String) = Catalog.get(id)?.short ?: "Gesundheitsindex"
    Page("Ziele", nav::back, bottom = { Btn("Neues Ziel", { orig = null; edit = Goal(T.WEIGHT, Double.NaN, LocalDate.now(), LocalDate.now().plusMonths(3)) }, primary = true, icon = Icons.Default.Add) }) {
        PressureTargets(s)
        if (s.config.targets.isEmpty()) Text("Leg zum Beispiel ein Ziel für Gewicht, Taille oder Rauchen fest.")
        s.config.targets.forEach { t -> val u = Catalog.get(t.metric)?.unit(s.config.unit(t.metric)) ?: MUnit("Punkte"); Panel(name(t.metric), onClick = { orig = t; edit = t }) { Text("Ziel: ${u.format(t.goal)} ${u.label}"); Small("${t.from.format(dDate)} bis ${t.to.format(dDate)}") } } }
    edit?.let { t -> val m = Catalog.get(t.metric); val u = m?.unit(s.config.unit(t.metric)) ?: MUnit("Punkte"); var v by remember(t.metric) { mutableStateOf(if (t.goal.isNaN()) "" else u.format(t.goal)) }; val n = parseNumber(v)?.let { u.toBase(it) }?.takeIf { if (m != null) it in m.min..m.max else it in 0.0..100.0 }
        AlertDialog({ edit = null }, { TextButton({ val r = t.copy(goal = n!!); Store.config { c -> c.copy(targets = c.targets.filter { it != orig && it.metric != r.metric } + r) }; edit = null }, enabled = n != null && t.from < t.to) { Text("Speichern") } }, dismissButton = { Row { if (orig != null) TextButton({ Store.config { c -> c.copy(targets = c.targets - orig!!) }; edit = null }) { Text("Löschen") }; TextButton({ edit = null }) { Text("Abbrechen") } } }, title = { Text(if (orig == null) "Neues Ziel" else "Ziel bearbeiten") }, text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Choice("Wert", (listOf(T.WEIGHT, T.WAIST, T.SMOK) + listOfNotNull(orig?.metric?.takeIf { it==Goal.INDEX }) + Catalog.all.filter { it.kind == Kind.VALUE && it.id !in setOf(T.WEIGHT, T.WAIST, T.SMOK, T.HEIGHT, T.TEMP) }.map { it.id }).map { it to name(it) }, t.metric, { edit = t.copy(metric = it, goal = Double.NaN) })
            Field("Zielwert", v, { v = it }, number = true, suffix = u.label); DateField("Von", t.from, { edit = t.copy(from = it, goal = n ?: Double.NaN) }, Modifier.fillMaxWidth()); DateField("Bis", t.to, { edit = t.copy(to = it, goal = n ?: Double.NaN) }, Modifier.fillMaxWidth())
            if (t.metric == T.WEIGHT) s.entries.firstOrNull { it.type == T.HEIGHT }?.v1?.let { h -> n?.let { Small("Entspricht einem BMI von ${fmt(it / (h / 100 * h / 100), 1)}") } } } }) }
}

@Composable
fun CustomsPage(s: AppState) {
    val nav = LocalNav.current; var edit by remember { mutableStateOf<Metric?>(null) }; var del by remember { mutableStateOf<Metric?>(null) }
    Page("Eigene Felder", nav::back, bottom = { Btn("Neues Feld", { edit = Catalog.custom("C" + System.currentTimeMillis(), "", "", 1) }, primary = true, icon = Icons.Default.Add) }) {
        Text("Eigene Felder erscheinen bei „Neuer Eintrag“, im Import, in Diagrammen und Tabellen.")
        s.config.customs.forEach { m -> Panel(m.name, onClick = { edit = m }) { Small("${m.units[0].label.ifEmpty { "ohne Einheit" }} · ${s.entries.count { it.type == m.id }} Werte") } } }
    edit?.let { m -> val old = s.config.customs.any { it.id == m.id }; var n by remember { mutableStateOf(m.name) }; var u by remember { mutableStateOf(m.units[0].label) }; var d by remember { mutableIntStateOf(m.units[0].decimals) }
        AlertDialog({ edit = null }, { TextButton({ val x = Catalog.custom(m.id, n.trim(), u.trim(), d); Store.config { c -> c.copy(customs = if (old) c.customs.map { if (it.id == x.id) x else it } else c.customs + x) }; edit = null }, enabled = n.isNotBlank() && Catalog.all.none { it.id != m.id && it.name.equals(n.trim(), true) }) { Text("Speichern") } }, dismissButton = { Row { if (old) TextButton({ del = m; edit = null }) { Text("Löschen") }; TextButton({ edit = null }) { Text("Abbrechen") } } },
            title = { Text(if (old) "Feld bearbeiten" else "Neues Feld") }, text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { Field("Name", n, { n = it }, hint = "z. B. Ferritin"); Field("Einheit", u, { u = it }, hint = "z. B. µg/l"); Choice("Nachkommastellen", (0..3).map { it to "$it" }, d, { d = it }) } }) }
    del?.let { m -> val c = s.entries.filter { it.type == m.id }; Confirm("„${m.name}“ löschen?", "Das Feld und ${c.size} eingetragene Werte werden endgültig gelöscht.", "Löschen", { del = null }) { Store.delete(c.mapTo(HashSet()) { it.id }); Store.config { x -> x.copy(customs = x.customs.filter { it.id != m.id }, targets = x.targets.filter { it.metric != m.id }) }; del = null } }
}

@Composable
fun HelpPage() { val nav = LocalNav.current
    Page("Anleitung", nav::back) { listOf(
        "Werte eintragen" to "Tippe auf „Neuer Eintrag“ und wähle die Art. Laborwerte eines Befunds trägst du gemeinsam auf einer Seite ein.",
        "Ändern und löschen" to "Im Tagebuch öffnet Antippen den Eintrag. Langes Drücken löscht ihn nach einer Rückfrage.",
        "Durchschnitte beim Blutdruck" to "Aus den Einzelmessungen berechnet die App je Tag einen Tages-, Nacht- und 24-Stunden-Durchschnitt, sobald es mindestens zwei Messungen am Tag und in der Nacht gibt. Die Nacht zählt zu dem Tag, an dessen Abend sie beginnt. Für ein aussagekräftiges Profil gelten 20 Werte am Tag und 7 in der Nacht; darunter steht „wenig Daten“. Von Hand eingetragene Durchschnitte haben Vorrang.",
        "Daten vom Messgerät holen" to "Exportiere die Tabelle in der App des Geräts. Teile sie direkt mit dieser App oder öffne sie hier unter Daten → Tabelle importieren. Schon vorhandene Messungen werden erkannt und nicht doppelt angelegt.",
        "Diagramme" to "Unter „Auswertung“ wählst du Bereich, Werte und Zeitraum. Ziehe zwei Finger waagerecht oder senkrecht auseinander und verschiebe den Ausschnitt mit zwei Fingern. Doppeltippen setzt zurück. Unter „Medikament einblenden“ kannst du die geplante Tagesdosis vergleichen. Beide Diagramme teilen die Zeitachse. Ihre Höhe lässt sich getrennt zoomen. Antippen zeigt Details. Beim Teilen ist der Medikamentenname im Bild enthalten.",
        "Medikamente" to "Ein Plan dokumentiert den Einnahmezeitraum. Erinnerung und Einzelprotokoll sind je Medikament optional. Bei einer Änderung kannst du korrigieren oder einen neuen Zeitraum beginnen. Beim Schema zeigt die Liste die Gesamtmenge am Einnahmetag. Tippe auf die Spaltenköpfe zum Sortieren. Mit + suchst du mehrere Namen gleichzeitig.",
        "Impfungen" to "Übertrag die Angaben aus deinem Impfausweis. Bei Kombinationsimpfungen wählst du alle Krankheiten auf einmal. Wo es eine allgemeine Regel gibt, schlägt die App den nächsten Termin vor; du kannst ihn ändern. Der Vergleich mit den STIKO-Empfehlungen zeigt nur, wozu ein Eintrag fehlt.",
        "Sichern" to "Unter „Daten“ speicherst du alles in eine Datei oder wählst einen Ordner für automatische Sicherungen. Ohne Sicherung sind die Werte weg, wenn das Handy verloren geht.",
        "Alte App" to "Erstell in „Health Assistant“ eine Sicherung und wähle sie unter Daten → Alte App übernehmen.").forEach { (t, x) -> Panel(t) { Text(x) } } } }

@Composable
fun AboutPage() { val nav = LocalNav.current
    Page("Über die App", nav::back) {
        Text("Gesundheits-Assistent ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleLarge)
        Panel("Datenschutz") { Text("Die App besitzt keine Internetberechtigung. Alle Daten liegen im geschützten Speicher dieses Geräts und sind von Cloud-Sicherungen ausgenommen. Sie verlassen das Gerät nur, wenn du selbst etwas speicherst oder teilst. Es gibt keine Werbung und keine Auswertung.") }
        Panel("Kein Medizinprodukt") { Text("Einordnungen, Index und Risikorechner beruhen auf allgemeinen Grenzwerten und können im Einzelfall falsch liegen. Triff Entscheidungen zu Behandlung und Medikamenten mit deiner Ärztin oder deinem Arzt.") }
        Panel("Grundlagen der Grenzwerte") { listOf("Blutdruck: Praxis ab 140/90, Tag ab 135/85, Nacht ab 120/70, 24 Stunden ab 130/80 mmHg (ESC/ESH)", "Lipoprotein(a): Einstufung nach EAS-Konsens 2022, getrennt für nmol/l und mg/dl", "Vitamin D: 25-OH-Vitamin D, Mangel unter 12 ng/ml (30 nmol/l)", "FINDRISC: Lindström und Tuomilehto, 2003", "Herz-Kreislauf-Einordnung: ESC/EAS 2025, ESC Diabetes 2023, LIFE-CVD2 2024", "Impfungen: STIKO-Empfehlungen 2026 (Epidemiologisches Bulletin 4/2026 und 28/2026), FSME-Abstände nach BZgA/BIÖG", "Referenzbereiche unterscheiden sich je nach Labor. Es gilt der Bereich auf deinem Befund.").forEach { Small("• $it") } }
        Panel("Neu in 1.1.0") { Text("Impfungen mit Übersicht, Terminen, Erinnerung und Vergleich mit den STIKO-Empfehlungen. Behoben: Die App stürzte ab, wenn man ein Diagramm mit zwei Fingern zoomte.") }
        Panel("Neu in 1.0.0") { Text("Erste Fassung: Blutdruck mit Tages-, Nacht- und 24-Stunden-Durchschnitt, erweiterte Blutfette, Vitamine, eigene Felder, anpassbarer Tabellenimport, neue Diagramme und Tabellen, drei Themen, Sicherung und Übernahme aus der alten App.") }
    } }
