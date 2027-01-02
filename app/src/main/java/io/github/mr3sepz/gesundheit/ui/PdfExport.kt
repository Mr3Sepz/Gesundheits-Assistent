package io.github.mr3sepz.gesundheit.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.AppState
import io.github.mr3sepz.gesundheit.data.Backup
import java.time.LocalDate
import kotlinx.coroutines.*

internal data class PrintChart(
    val title:String,val series:List<Series>,val unit:String,val refs:List<Ref>,val bands:List<Band>,
    val track:DoseTrack?,val view:Viewport,val upper:Viewport,val lower:Viewport,val trend:Boolean,val join:Boolean,val days:ChartDays?=null,val extras:List<DoseTrack> = emptyList(),val alarms:Map<java.time.LocalDateTime,Int> = emptyMap(),val scales:Map<Int,Viewport> = emptyMap()
)

internal val LocalCharts=staticCompositionLocalOf<MutableMap<Any,PrintChart>?> { null }
internal val LocalAnalysis=staticCompositionLocalOf<AppState?> { null }

// Nur aktuell dargestellte Diagramme mit ihrem jeweiligen Zoom übernehmen.
@Composable
internal fun RegisterChart(chart:PrintChart) {
    val registry=LocalCharts.current ?: return
    val token=remember { Any() }
    DisposableEffect(registry,token) { onDispose { registry.remove(token) } }
    SideEffect { registry[token]=chart }
}

@Composable
internal fun PdfButton(charts:Map<Any,PrintChart>,entries:List<Entry>,from:LocalDate,to:LocalDate,nights:List<NightResult> = emptyList(),compact:Boolean=false,alcohol:Map<LocalDate,Double>?=null,compare:Comparison=Comparison(),state:AppState?=null,items:List<Entry> = emptyList(),nightCompare:Comparison=compare,liver:LiverReport?=null) {
    val bp=bpTypes.filter { id -> items.any { it.type==id && it.v1!=null && it.v2!=null } }
    var selectedReport by remember(bp) { mutableStateOf(bp.firstOrNull().orEmpty()) }
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var oxygen by remember { mutableStateOf(false) }
    var stats by remember { mutableStateOf(true) }
    var notes by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<ByteArray?>(null) }
    fun report(e:Exception) {
        if(e is CancellationException) throw e
        Toast.makeText(ctx,"PDF konnte nicht erstellt oder gespeichert werden. "+(e.message ?: ""),Toast.LENGTH_LONG).show()
    }
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val bytes=pending
        pending=null
        if(uri!=null && bytes!=null) scope.launch {
            try {
                withContext(Dispatchers.IO) { checkNotNull(ctx.contentResolver.openOutputStream(uri)).use { it.write(bytes) } }
                Toast.makeText(ctx,"PDF gespeichert",Toast.LENGTH_SHORT).show()
            } catch(e:Exception) { report(e) }
        }
    }
    fun export(share:Boolean) {
        val plots=charts.values.map { if(compare.mode==EventMode.WITHOUT) it.copy(track=null,extras=emptyList()) else it }
        val id=selectedReport
        val includeStats=stats
        val summary=oxygen && nights.isNotEmpty()
        val appendix=if(notes && compare.mode!=EventMode.WITHOUT) entries.filter { compare.accepts(it.at.toLocalDate()) && it.type==T.NOTE && it.note.isNotBlank() && it.at.toLocalDate() in from..to }.sortedBy { it.at } else emptyList()
        open=false
        busy=true
        scope.launch {
            try {
                val bytes=withContext(Dispatchers.Default) { when {
                    liver!=null -> LiverPdf.render(liver,from,to)
                    state!=null && id in bp -> PressurePdf.render(PressureReport(id,state,items),from,to,if(id==T.PRESS_NIGHT) nightCompare else compare,compact)
                    summary -> OxygenPdf.render(nights,from,to,compact,alcohol,compare)
                    else -> AnalysisPdf.render(plots,from,to,includeStats,appendix,compare.notice)
                } }
                val name=(if(liver!=null) "Leber-Galle" else if(id in bp) "Blutdruck-"+phase(id) else "Auswertung")+"-${LocalDate.now()}.pdf"
                if(share) Backup.share(ctx,name,"application/pdf",bytes)
                else { pending=bytes; save.launch(name) }
            } catch(e:Exception) { pending=null; report(e) }
            finally { busy=false }
        }
    }
    IconButton({ oxygen=nights.isNotEmpty(); stats=true; notes=false; open=true },enabled=!busy && pending==null) {
        Icon(Icons.Default.PictureAsPdf,"Diagramme als PDF exportieren")
    }
    if(open) AlertDialog(onDismissRequest={ open=false },title={ Text("PDF · A4 hochkant") },text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            if(bp.isNotEmpty()) Choice("Einzelbericht",bp.map { it to ("Blutdruck – "+phase(it)) }+("" to "Diagrammausschnitt"),selectedReport,{selectedReport=it})
            if(compare.filtered) Text(compare.notice)
            if(liver!=null) Text("Leber & Galle · Zwei Seiten mit Verläufen, Statistik, verwendeten Messwerten und Quellen. Die Auswahl der Übersicht hat keinen Einfluss auf diesen Bericht.")
            else if(selectedReport in bp) Text("Zwei Seiten mit Statistik und Quellen für den gefilterten Zeitraum, unabhängig vom Zoom.")
            else if(nights.isNotEmpty()) Toggle("O₂-Nachtbericht",oxygen,"HBₒₓᵢ, ODI3 und T90 · alle gewerteten Nächte im gewählten Zeitraum, unabhängig von Zoom und Pulsfilter. Zwei Seiten mit Statistik und Quellen."+if(alcohol!=null) " Alkohol wird mit exportiert." else "") { oxygen=it }
            if(liver==null && selectedReport !in bp && (!oxygen || nights.isEmpty())) {
            Text("Bis zu zwei Diagramme pro Seite. Die Statistik gilt für den sichtbaren Zeitabschnitt jedes Diagramms.")
            Toggle("Statistische Kennzahlen",stats) { stats=it }
            if(compare.mode!=EventMode.WITHOUT) Toggle("Tagebuchnotizen",notes,"Anhang für den gesamten gewählten Zeitraum, unabhängig vom Zoom.") { notes=it }
            if(charts.isEmpty()) Text("Keine Diagramme im Zeitraum.")
            }
        }
    },confirmButton={
        TextButton({ export(false) },enabled=liver!=null || selectedReport in bp || charts.isNotEmpty() || (oxygen && nights.isNotEmpty())) { Text("Speichern") }
    },dismissButton={
        Row {
            TextButton({ open=false }) { Text("Abbrechen") }
            TextButton({ export(true) },enabled=liver!=null || selectedReport in bp || charts.isNotEmpty() || (oxygen && nights.isNotEmpty())) { Text("Teilen") }
        }
    })
}
