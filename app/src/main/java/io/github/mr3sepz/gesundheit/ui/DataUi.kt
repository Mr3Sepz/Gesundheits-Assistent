package io.github.mr3sepz.gesundheit.ui

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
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
import java.time.*
import kotlinx.coroutines.*

@Composable
fun DataPage(s: AppState) {
    val nav = LocalNav.current; val ctx = LocalContext.current; val scope = rememberCoroutineScope(); var msg by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }; var restore by remember { mutableStateOf<Backup.Content?>(null) }
    fun work(f: suspend () -> String?) { busy = true; scope.launch { msg = try { withContext(Dispatchers.IO) { f() } } catch (x: Exception) { "Das hat nicht geklappt: ${x.message ?: "unbekannter Fehler"}" }; busy = false } }
    val saveZip = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u -> if (u != null) work { Backup.write(ctx, u, Backup.create(s)); Store.configNow { it.copy(lastBackup = LocalDate.now().toString(), backupError = null) }; "Sicherung mit ${s.entries.size} Einträgen gespeichert und geprüft." } }
    val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { u -> if (u != null) work { Backup.write(ctx, u, Exporter.csv(s.entries) { s.config.unit(it) }.toByteArray()); "Tabelle mit ${s.entries.size} Zeilen gespeichert." } }
    val openZip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) work { restore = Backup.parse(Backup.read(ctx, u)); null } }
    var oldFile by remember { mutableStateOf<Uri?>(null) }
    val openOld = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { oldFile = it }
    oldFile?.let { uri ->
        fun startImport(includePending: Boolean) {
            oldFile = null
            work {
                val r = Backup.importLegacy(ctx, Backup.read(ctx, uri), includePending)
                buildString {
                    append("${r.added} Einträge und ${r.plans} ${if (r.plans == 1) "Medikamentenplan" else "Medikamentenpläne"} übernommen.")
                    if (r.omittedPending > 0) append(" Offene Einnahmen übersprungen: ${r.omittedPending}.")
                    if (r.duplicates > 0) append(" ${r.duplicates} waren schon vorhanden.")
                    if (r.skipped > 0) append(" ${r.skipped} waren nicht lesbar und wurden ausgelassen.")
                    if (r.person) append(" Basisdaten zur Person sind ebenfalls da.")
                }
            }
        }
        AlertDialog(
            onDismissRequest = { oldFile = null },
            title = { Text("Offene Einnahmen übernehmen?") },
            text = { Text("Die App fasst bisherige Einnahmen zu bearbeitbaren Zeiträumen zusammen. Lücken und ausgelassene Termine unterbrechen den Zeitraum nicht. Ohne Plan zählt die erste bis letzte bestätigte Einnahme. Offene Termine kannst du zusätzlich einzeln ins Tagebuch übernehmen. Erinnerungen sind zunächst aus.") },
            confirmButton = {
                Column(Modifier.fillMaxWidth()) {
                    Btn("Offene Einnahmen überspringen", { startImport(false) }, Modifier.fillMaxWidth(), primary = true)
                    Btn("Offene zusätzlich übernehmen", { startImport(true) }, Modifier.fillMaxWidth())
                    TextButton({ oldFile = null }) { Text("Abbrechen") }
                }
            }
        )
    }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u -> if (u != null) work { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION); Store.configNow { it.copy(backupFolder = u.toString()) }; Backup.auto(ctx, true); Store.state.value.config.backupError ?: if (s.entries.isEmpty()) "Ordner gemerkt. Gesichert wird, sobald es Einträge gibt." else "Erste Sicherung liegt im gewählten Ordner." } }
    Page("Daten", nav::back) {
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Panel("Sicherung") {
            Text("Enthält alle Einträge, Medikamentenpläne und Einstellungen sowie eine lesbare Tabelle."); Small(s.config.lastBackup?.let { "Letzte Sicherung: ${LocalDate.parse(it).format(dDate)}" } ?: "Noch keine Sicherung", if (s.config.lastBackup == null) levelColor(1) else MaterialTheme.colorScheme.onSurfaceVariant)
            Btn("Sicherung speichern", { saveZip.launch(Backup.fileName()) }, Modifier.fillMaxWidth(), primary = true, enabled = !busy, icon = Icons.Default.Save)
            Btn("Sicherung teilen", { work { Backup.share(ctx, Backup.fileName(), "application/zip", Backup.create(s)); null } }, Modifier.fillMaxWidth(), enabled = !busy, icon = Icons.Default.Share)
            Btn("Sicherung wiederherstellen", { openZip.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = !busy, icon = Icons.Default.Restore); Small("Die Datei ist nicht verschlüsselt. Bewahr sie so auf, wie du auch einen Arztbrief aufbewahrst.") }
        Panel("Automatische Sicherung") {
            Text(s.config.backupFolder?.let { "Ordner: " + Uri.decode(it).substringAfterLast(':').ifEmpty { "Hauptverzeichnis" } } ?: "Aus"); s.config.backupError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (s.config.backupFolder != null) Choice("Häufigkeit", listOf(1 to "Täglich", 7 to "Wöchentlich", 30 to "Monatlich"), s.config.backupEvery, { d -> Store.config { it.copy(backupEvery = d) } })
            Btn(if (s.config.backupFolder == null) "Ordner wählen" else "Anderen Ordner wählen", { folder.launch(null) }, enabled = !busy); if (s.config.backupFolder != null) TextButton({ Store.config { it.copy(backupFolder = null, backupError = null) } }) { Text("Ausschalten") }; Small("Die letzten 10 automatischen Sicherungen bleiben erhalten.") }
        Panel("Export als Tabelle") { Text("Alle Einträge als CSV für Excel, LibreOffice oder die Arztpraxis. Eine Auswahl exportierst du im Tagebuch über den Filter und das Teilen-Symbol."); Btn("CSV speichern", { saveCsv.launch("gesundheit-${LocalDate.now()}.csv") }, Modifier.fillMaxWidth(), enabled = !busy, icon = Icons.Default.TableChart) }
        Panel("Import von Geräten") { Text("Liest Tabellen (CSV, TSV, XLSX), z. B. aus WearO2 oder Huawei Health. Tages-, Nacht- und 24-Stunden-Durchschnitt berechnet die App dabei selbst."); Btn("Tabelle importieren", { nav.go(Screen.Import) }, Modifier.fillMaxWidth(), primary = true, icon = Icons.Default.FileOpen) }
        Panel("Alte App übernehmen") { Text("Wähle eine Sicherung aus „Health Assistant“ (.exp oder .zip). Vorhandene Einträge bleiben erhalten."); Btn("Sicherung der alten App wählen", { openOld.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth(), enabled = !busy) }
    }
    msg?.let { AlertDialog({ msg = null }, { TextButton({ msg = null }) { Text("OK") } }, text = { Text(it) }) }
    restore?.let { r -> Confirm("Sicherung wiederherstellen?", "Die Sicherung vom ${r.created.replace('T', ' ')} enthält ${r.entries.size} Einträge. Sie ersetzt alle ${s.entries.size} Einträge, die jetzt in der App sind.", "Ersetzen", { restore = null }) { restore = null
        work { Store.replaceAll(r.entries, r.plans, r.config.copy(backupFolder = s.config.backupFolder, backupEvery = s.config.backupEvery, lastBackup = s.config.lastBackup, backupError = null, welcomed = true)); "${r.entries.size} Einträge wiederhergestellt." } } }
}

@Composable
fun ImportPage(s: AppState) {
    val nav = LocalNav.current; val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var bytes by remember { mutableStateOf<ByteArray?>(null) }; var file by remember { mutableStateOf("") }; var table by remember { mutableStateOf<Table?>(null) }; var p by remember { mutableStateOf(ImportProfile("", "")) }; var known by remember { mutableStateOf(false) }; var err by remember { mutableStateOf<String?>(null) }; var done by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }; var edit by remember { mutableStateOf(false) }; var remember_ by remember { mutableStateOf(true) }
    fun load(b: ByteArray, d: Char? = null) { try { val t = TableReader.read(b, d); val hit = s.config.profiles.firstOrNull { Importer.matches(it, t) }; table = t; known = hit != null; p = (hit ?: Importer.suggest(t, file.substringBeforeLast('.').take(40).ifEmpty { "Neues Profil" })).copy(delimiter = d?.toString() ?: hit?.delimiter ?: ""); edit = p.maps.isEmpty(); err = null } catch (x: Exception) { table = null; err = x.message ?: "Die Datei lässt sich nicht lesen." } }
    var nights by remember { mutableStateOf<List<Entry>?>(null) }
    var alarm by remember(nights) { mutableStateOf(s.config.lastAlarm) }
    var overrideAlarm by remember(nights) { mutableStateOf(false) }
    var replaceWear by remember { mutableStateOf(false) }
    var bounds by remember { mutableStateOf<Map<LocalDate,Pair<LocalDateTime,LocalDateTime>>>(emptyMap()) }
    var report by remember { mutableStateOf<String?>(null) }
    var overwrite by remember { mutableStateOf(false) }
    fun pick(u: Uri) {
        report=null; overwrite=false
        busy=true
        bytes=null
        table=null
        nights=null
        replaceWear=false
        err=null
        scope.launch {
            try {
                val (b,wear)=withContext(Dispatchers.IO) {
                    val raw=Backup.read(ctx,u)
                    val header=String(raw,0,minOf(raw.size,256),Charsets.UTF_8).substringBefore('\n')
                    if(header.contains("Sauerstoff Stufe") && header.contains("Pulsfrequenz")) {
                        val t=TableReader.read(raw)
                        null to WearO2.scan(t)
                    } else raw to null
                }
                if(wear!=null) { bounds=wear.second; nights=wear.first }
                if(b!=null) {
                    file = ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Tabelle"; bytes = b; load(b) } } catch (x: Exception) { err = x.message ?: "Die Datei lässt sich nicht öffnen." }; busy = false } }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) pick(u) }
    val directory=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if(uri!=null) {
            busy=true; bytes=null; table=null; nights=null; replaceWear=false
            done=null; err=null; report=null; overwrite=false
            scope.launch {
                try {
                    val (summary,scan)=withContext(Dispatchers.IO) { wearFolder(ctx,uri) }
                    report=summary
                    bounds=scan.second
                    nights=scan.first.takeIf { it.isNotEmpty() }
                } catch(e:Exception) { err="Ordnerimport fehlgeschlagen · ${e.message}" }
                finally { busy=false }
            }
        }
    }
    LaunchedEffect(Shared.uri) { Shared.uri?.let { Shared.uri = null; done = null; pick(it) } }
    val profileFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) scope.launch { try { val n = withContext(Dispatchers.IO) { ImportProfile.fromJson(Json.obj(String(Backup.read(ctx, u)))) }; Store.config { c -> c.copy(profiles = c.profiles.filter { it.name != n.name } + n) }; done = "Profil „${n.name}“ hinzugefügt." } catch (x: Exception) { err = "Das ist kein Importprofil." } } }
    val t = table; val res = remember(t, p, s.entries) { if (t == null || p.maps.isEmpty()) null else runCatching { Importer.run(t, p, s.entries) } }; val r = res?.getOrNull()
    val missing=remember(r,s.entries,s.config.rules) { Sleep.missing(r?.entries.orEmpty(),s.entries,s.config.rules) }
    var ask by remember(r) { mutableStateOf(false) }
    var individual by remember(r) { mutableStateOf(false) }
    val edits=remember(missing,r) { mutableStateMapOf<LocalDate,Pair<LocalTime,LocalTime>>() }
    val windows=missing.map { item ->
        val day=item.at.toLocalDate()
        val pair=edits[day]
        if(pair==null || pair.first==pair.second || pair== (s.config.rules.nightStart to s.config.rules.dayStart)) item
        else Sleep.make(day,pair.first,pair.second,Sleep.MANUAL)
    }
    val calc=remember(r,s.entries,missing,s.config.rules) {
        if(r==null || r.entries.none { it.type in T.PRESSURES }) emptyList() else {
            val days=r.entries.filter { it.type in T.PRESSURES }.map { it.at.toLocalDate() }.toSet()
            val previous=s.entries.filter { it.calculated && it.type in T.PRESSURES }.associateBy { it.type to it.at }
            Pressure.averages(s.entries+r.entries+missing,s.config.rules,days+days.map { it.plusDays(1) }+days.map { it.minusDays(1) })
                .filter { avg -> previous[avg.type to avg.at]?.copy(id=0L)!=avg }
        }
    }
    fun accept(extra:List<Entry>) {
        if(r==null || busy) return
        ask=false; busy=true
        scope.launch {
            try {
                if(remember_) Store.configNow { c -> c.copy(profiles=c.profiles.filter { it.name!=p.name } + p) }
                Store.importAll(r.entries+extra)
                done="${r.entries.size} Werte importiert." +
                    (if(extra.isEmpty()) "" else " ${extra.size} Schlafzeiten ergänzt.") +
                    (if(r.duplicates>0) " ${r.duplicates} waren schon vorhanden." else "")
                table=null
            } catch(x:Exception) { err="Import fehlgeschlagen: ${x.message}" }
            finally { busy=false }
        }
    }
    if(ask) AlertDialog(onDismissRequest={ask=false},title={Text("Fehlende Schlafzeiten")},text={
        Column {
            Text("Für ${missing.size} Nächte fehlen Schlafzeiten. Voreinstellung ${s.config.rules.nightStart}–${s.config.rules.dayStart} Uhr übernehmen?")
            if(!individual) TextButton({individual=true}) { Text("Schlafzeiten individuell eingeben") }
            else androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max=360.dp)) {
                items(missing.size) { i ->
                    val day=missing[i].at.toLocalDate()
                    val pair=edits[day] ?: (s.config.rules.nightStart to s.config.rules.dayStart)
                    Text("Aufwachen · "+day.format(dDate))
                    SleepFields(day,pair.first,pair.second) { a,b -> edits[day]=a to b }
                    HorizontalDivider()
                }
            }
        }
    },confirmButton={TextButton({accept(if(individual) windows else missing)},enabled=!individual || edits.values.none { it.first==it.second }) {
        Text(if(individual) "Übernehmen" else "Für alle übernehmen")
    }},dismissButton={TextButton({ask=false;individual=false;edits.clear()}){ Text("Abbrechen") }})
    Page("Tabelle importieren", nav::back, bottom = if (r != null) { { Btn(if (r.entries.isEmpty()) "Nichts zu importieren" else "${r.entries.size} Werte importieren", {
        if(missing.isEmpty()) accept(emptyList()) else ask=true
    },primary=true,enabled=r.entries.isNotEmpty() && !busy) } } else null) {
        Text("Wichtig: Zuerst Oxymeterdaten importieren!",fontWeight=FontWeight.Bold)
        Small("Die Schlafzeiten bestimmen die Tages- und Nachtmittelwerte des Blutdrucks. Fehlende Zeiten kannst du ergänzen.")
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Btn("Datei auswählen",{ open.launch(arrayOf("*/*")) },Modifier.weight(1f),primary=true,enabled=!busy)
            Btn("Ordner auswählen",{ directory.launch(null) },Modifier.weight(1f),enabled=!busy)
        }
        Small("Ordnerimport für WearO2 · CSV-Dateien direkt im Ordner, ohne Unterordner.")
        report?.let { Small(it) }
        err?.let { Text(it, color = MaterialTheme.colorScheme.error) }; done?.let { Panel("Fertig") { Text(it); Btn("Zum Tagebuch", { nav.stack.clear(); nav.tab = 1 }) } }
        nights?.let { items ->
            val existing=s.entries.filter { it.type==T.WEAR }.associateBy { it.at }
            val overlaps=items.any { it.at in existing }
            val selectedNights=if(report==null || overwrite) items else items.filterNot { it.at in existing }
            val known=Sleep.index(s.entries)
            Panel("WearO2 · Vorschau") {
                Text("⚠ Achtung – mögliche Fehlalarme! Bei Fingersensor an der linken Hand kann die Blutdruckmessung am selben Arm die Durchblutung kurz beeinträchtigen. Fehlalarme im Tagebuch manuell kennzeichnen.",color=MaterialTheme.colorScheme.error)
                AlarmChoice(alarm) { alarm=it }
                if(overlaps) Toggle("Gespeicherte Alarmschwellen ersetzen",overrideAlarm,"Sonst bleibt die Einstellung jeder vorhandenen Nacht erhalten.") { overrideAlarm=it }
                if(report!=null) Small("Die Auswahl gilt für alle neuen Nächte im Ordner.")
                if(report!=null) {
                    val previous=items.count { it.at in existing }
                    Small("${items.size-previous} neue · $previous vorhandene Nächte")
                    if(overlaps) Toggle("Vorhandene Nächte überschreiben",overwrite) { if(!busy) overwrite=it }
                }
                var expanded by remember(items) { mutableStateOf(false) }
                if(items.size>5) TextButton({expanded=!expanded}) { Text(if(expanded) "Weniger anzeigen" else "Alle Nächte anzeigen") }
                (if(expanded) items else items.take(5)).forEach { item ->
                    val old=existing[item.at]
                    val day=item.at.toLocalDate()
                    val (first,last)=bounds.getValue(day)
                    val window=Sleep.recorded(first,last,s.config.rules,known[day])?.takeIf { it.at.toLocalDate()==day }
                    val result=remember(item,window,old,known[day],s.config.rules) {
                        WearO2.prepare(item,window ?: known[day] ?: Sleep.preset(day,s.config.rules),old)
                    }
                    if(window!=null) Small(Sleep.detail(window))
                    else Small("Aufzeichnung zu kurz oder ohne passendes Aufwachdatum. Vorhandene Schlafzeit oder Voreinstellung wird verwendet.")
                    Small(item.at.format(dDate)+" · "+(old?.let { fmt(it.v1 ?: 0.0)+" → " } ?: "")+
                        fmt(result.v1 ?: 0.0)+" gewertet · "+(result.attrs.size-result.v1!!.toInt())+" nicht gewertet")
                    Oxi.burden(result)?.let { Small("HBₒₓᵢ · "+fmt(it,2)+" %·min/h") }
                    Oxygen.compute(item,window ?: known[day] ?: Sleep.preset(day,s.config.rules))?.let { Small("ODI3 · "+fmt(it.odi,2)+" /h  ·  T90 · "+fmt(it.t90,3)+" %") }
                }
                Small("Gespeichert werden Schlafzeit, Aufzeichnungsgrenzen, Nachtstatistik und Ereignisdetails. Keine vollständigen Messreihen.")
                fun saveWear() {
                    if(busy) return
                    replaceWear=false; busy=true
                    scope.launch {
                        try {
                            val count=Store.importWear(selectedNights,bounds,overlaps && (report==null || overwrite),alarm,overrideAlarm)
                            done="WearO2 · $count Nacht/Nächte gespeichert"
                            nights=null
                        } catch(x:Exception) { err="WearO2-Import fehlgeschlagen: ${x.message}" }
                        finally { busy=false }
                    }
                }
                Btn("Ins Tagebuch übernehmen",{ if(overlaps && (report==null || overwrite)) replaceWear=true else saveWear() },primary=true,enabled=!busy && selectedNights.isNotEmpty())
                if(replaceWear) Confirm("Messnacht bereits vorhanden","Wirklich importieren? Vorhandene Nächte werden vollständig überschrieben. Gelöschte Ereignisse aus der Datei werden wiederhergestellt. Manuelle Schlafzeiten bleiben erhalten. Frühere Kategorien werden neu bestimmt. Manuelle Ausschlüsse mit gleichem Beginn bleiben erhalten.","Überschreiben",{replaceWear=false}) { saveWear() }
            }
            return@Page
        }
        if (t == null) { Small("WearO2-CSV aus Android und iOS wird automatisch erkannt. Schlafzeiten werden aus dem ersten und letzten Zeitstempel geschätzt.")
            Text("Die App erkennt Spalten wie Datum, Systolisch oder Vitamin D selbst. Passt etwas nicht, ordnest du es von Hand zu. Das Ergebnis merkt sie sich als Profil für die nächste Datei.")
            if (s.config.profiles.isNotEmpty()) Panel("Gespeicherte Profile") { s.config.profiles.forEach { x -> Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(x.name); Small(x.maps.joinToString(", ") { Importer.targetName(it.target) }) }; IconButton({ Backup.share(ctx, "importprofil-${x.name.replace(Regex("[^A-Za-z0-9äöüÄÖÜß]+"), "-")}.json", "application/json", Json.write(x.toJson()).toByteArray()) }) { Icon(Icons.Default.Share, "Profil teilen") }; IconButton({ Store.config { c -> c.copy(profiles = c.profiles - x) } }) { Icon(Icons.Default.Delete, "Profil löschen") } } } }
            TextButton({ profileFile.launch(arrayOf("*/*")) }) { Text("Profil aus Datei laden") }; return@Page }
        Text("$file · ${t.rows.size} Zeilen", fontWeight = FontWeight.SemiBold)
        Panel(if (known) "Bekanntes Format: ${p.name}" else "Zuordnung") {
            if (!edit) { Text("Datum: ${p.dateColumn}" + (p.timeColumn?.let { " und $it" } ?: "")); p.maps.forEach { Small("${it.column} → ${Importer.targetName(it.target)}" + (Catalog.get(Importer.split(it.target).first)?.takeIf { m -> m.units.size > 1 }?.let { m -> " (${m.unit(it.unit).label})" } ?: "")) }; Btn("Zuordnung anpassen", { edit = true }) }
            else { val cols = t.headers.map { it to it }
                Choice("Trennzeichen", listOf("" to "Automatisch", ";" to "Semikolon", "," to "Komma", "\t" to "Tabulator", "|" to "Senkrechter Strich"), p.delimiter, { d -> bytes?.let { load(it, d.firstOrNull()); edit = true } })
                Choice("Datumsspalte", cols, p.dateColumn, { p = p.copy(dateColumn = it) }); Choice("Eigene Zeitspalte", listOf<Pair<String?, String>>(null to "Steht beim Datum") + cols, p.timeColumn, { p = p.copy(timeColumn = it) }); Choice("Schreibweise des Datums", DateGuess.orders, p.order, { p = p.copy(order = it) })
                val targets = listOf("" to "Nicht importieren") + Importer.targets().map { it to Importer.targetName(it) }
                t.headers.filter { it != p.dateColumn && it != p.timeColumn }.forEach { h -> val m = p.maps.firstOrNull { it.column == h }; val i = t.headers.indexOf(h)
                    HorizontalDivider(); Text(h, fontWeight = FontWeight.SemiBold); Small("Beispiel: " + t.rows.mapNotNull { it.getOrNull(i)?.ifEmpty { null } }.distinct().take(3).joinToString(" | ") { it.take(30) })
                    fun set(x: ColMap?) { p = p.copy(maps = p.maps.filter { it.column != h && (x == null || it.target != x.target) } + listOfNotNull(x)) }
                    Choice("Bedeutung", targets, m?.target ?: "", { set(if (it.isEmpty()) null else ColMap(h, it)) }); val mt = m?.let { Catalog.get(Importer.split(it.target).first) }
                    if (mt != null && mt.units.size > 1) Choice("Einheit in der Datei", mt.units.mapIndexed { k, u -> k to u.label }, m.unit, { set(m.copy(unit = it)) }) }
                Btn("Fertig", { edit = false }) } }
        Toggle("Zuordnung als Profil merken", remember_) { remember_ = it }; if (remember_) Field("Name des Profils", p.name, { p = p.copy(name = it) })
        res?.exceptionOrNull()?.let { Text(it.message ?: "Fehler", color = MaterialTheme.colorScheme.error) }
        if (r != null) Panel("Vorschau") { Text("${r.entries.size} neue Werte" + (if (r.duplicates > 0) ", ${r.duplicates} schon vorhanden" else "") + if (r.errors.isNotEmpty()) ", ${r.errors.size} Probleme" else ""); r.entries.take(5).forEach { Small("${it.at.format(Exporter.dt)}: ${Catalog.get(it.type)?.short} ${Exporter.valueText(it, s.config.unit(it.type))}") }; if (r.entries.size > 5) Small("… und ${r.entries.size - 5} weitere")
            if (calc.isNotEmpty()) { HorizontalDivider(); Text("Daraus berechnet", fontWeight = FontWeight.SemiBold); calc.takeLast(6).forEach { Small("${it.at.format(dDate)}: ${Catalog.get(it.type)?.short} ${Exporter.valueText(it, 0, false)} aus ${it.attrs["n"]} Messungen") }; Small("Vorschau mit gespeicherten Schlafzeiten, sonst mit Voreinstellung.") }
            if (r.errors.isNotEmpty()) { HorizontalDivider(); r.errors.take(8).forEach { Small(it, MaterialTheme.colorScheme.error) }; if (r.errors.size > 8) Small("… und ${r.errors.size - 8} weitere") } }
    }
}
