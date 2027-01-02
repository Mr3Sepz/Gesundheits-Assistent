package io.github.mr3sepz.gesundheit.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.*
import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import java.time.*

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import kotlinx.coroutines.*

@Composable
internal fun OverviewExport(s:AppState,end:LocalDate,ldl:LabRange?) {
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var bytes by remember { mutableStateOf<ByteArray?>(null) }
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    fun notice(t:String)=Toast.makeText(ctx,t,Toast.LENGTH_LONG).show()
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val data=bytes
        bytes=null
        if(uri!=null && data!=null) scope.launch {
            busy=true
            try {
                withContext(Dispatchers.IO) { checkNotNull(ctx.contentResolver.openOutputStream(uri)).use { it.write(data) } }
                notice("PDF gespeichert")
            } catch(e:Exception) { if(e is CancellationException) throw e; notice("Speichern fehlgeschlagen") }
            finally { busy=false }
        }
    }
    IconButton({open=true},enabled=!busy && bytes==null) {
        if(busy) CircularProgressIndicator(Modifier.size(22.dp))
        else Icon(Icons.Default.PictureAsPdf,"PDF-Auswertung")
    }
    if(open) OverviewPicker({open=false}) { plan ->
        open=false
        scope.launch {
            busy=true
            try {
                val data=withContext(Dispatchers.Default) { OverviewPdf.render(OverviewData(s,end,ldl,plan)) }
                if(data==null) notice("Keine Messwerte für diese Auswahl im Zeitraum.")
                else { bytes=data; save.launch("Gesundheits-Assistent-$end.pdf") }
            } catch(e:Exception) {
                bytes=null
                if(e is CancellationException) throw e
                notice("PDF konnte nicht erstellt werden. "+e.message.orEmpty())
            } finally { busy=false }
        }
    }
}
@Composable
private fun PeriodPick(choice:PeriodChoice,change:(PeriodChoice)->Unit,year:String,onYear:(String)->Unit) {
    listOf(7,30,90,0).chunked(2).forEach { pair ->
        Row {
            pair.forEach { n ->
                Row(Modifier.weight(1f).clickable { change(choice.copy(days=n)) },verticalAlignment=Alignment.CenterVertically) {
                    RadioButton(choice.days==n,{change(choice.copy(days=n))})
                    Small(if(n==0) "Jahre" else "$n Tage")
                }
            }
        }
    }
    if(choice.days==0) YearInput(year,onYear)
}
@Composable
private fun YearInput(year:String,change:(String)->Unit) {
    Field("Letzte Jahre",year,change,number=true,error=if((year.toIntOrNull() ?: 0)<=0) "Ganze Zahl ab 1" else null)
}
@Composable
internal fun OverviewPicker(close:()->Unit,submit:(OverviewPlan)->Unit) {
    var keys by remember { mutableStateOf(Overview.names.keys.toSet()) }
    var bp by remember { mutableStateOf(PeriodChoice()) }
    var ox by remember { mutableStateOf(PeriodChoice()) }
    var byear by remember { mutableStateOf("1") }
    var oyear by remember { mutableStateOf("1") }
    var years by remember { mutableStateOf("10") }
    var expanded by remember { mutableStateOf(setOf(Overview.BP,Overview.OX)) }
    val both=listOf(Overview.BP,Overview.OX)
    fun active(t:String)=Overview.groups.getValue(t).any { it in keys }
    val valid=keys.isNotEmpty() && (!active(Overview.BP) || bp.days>0 || (byear.toIntOrNull() ?: 0)>0) &&
        (!active(Overview.OX) || ox.days>0 || (oyear.toIntOrNull() ?: 0)>0) &&
        (Overview.groups.keys.none { it !in both && active(it) } || (years.toIntOrNull() ?: 0)>0)
    AlertDialog(close,title={Text("PDF-Auswertung")},confirmButton={
        TextButton({submit(OverviewPlan(keys,bp.copy(years=byear.toIntOrNull() ?: 1),ox.copy(years=oyear.toIntOrNull() ?: 1),years.toIntOrNull() ?: 10))},enabled=valid){Text("PDF erstellen")}
    },dismissButton={TextButton(close){Text("Abbrechen")}},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Checkbox(keys.size==Overview.names.size,{ keys=if(it) Overview.names.keys else emptySet() })
                Text("Alle auswählen")
            }
            Small("Jedes Thema beginnt auf einer neuen Seite. Werte ohne Daten entfallen. Berechnungen können abgewählte Messwerte als Grundlage nutzen.")
            Overview.groups.keys.sortedBy { when(it) { Overview.BP->0; Overview.OX->1; else->2 } }.forEach { t ->
                if(t==Overview.FAT) {
                    Text("Fette, Galle / Leber und Vitamine")
                    YearInput(years){years=it}
                }
                HorizontalDivider()
                val ids=Overview.groups.getValue(t)
                val n=ids.count { it in keys }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    TriStateCheckbox(when(n){0->ToggleableState.Off; ids.size->ToggleableState.On; else->ToggleableState.Indeterminate},
                        {keys=if(n==ids.size) keys-ids.toSet() else keys+ids})
                    Row(Modifier.weight(1f).clickable {expanded=if(t in expanded) expanded-t else expanded+t},verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t)
                            Small("$n von ${ids.size}")
                        }
                        Icon(if(t in expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,"$t auswählen")
                    }
                }
                if(t in expanded) {
                    if(t==Overview.BP) PeriodPick(bp,{bp=it},byear){byear=it}
                    if(t==Overview.OX) PeriodPick(ox,{ox=it},oyear){oyear=it}
                    ids.forEach { k ->
                        Row(Modifier.padding(start=8.dp).fillMaxWidth().clickable { keys=if(k in keys) keys-k else keys+k },verticalAlignment=Alignment.CenterVertically) {
                            Checkbox(k in keys,{keys=if(it) keys+k else keys-k})
                            Small(Overview.names.getValue(k))
                        }
                    }
                }
            }
        }
    })
}
