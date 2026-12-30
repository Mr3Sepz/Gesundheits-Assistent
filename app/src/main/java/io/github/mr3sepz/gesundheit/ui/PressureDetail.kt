package io.github.mr3sepz.gesundheit.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.AppState
import io.github.mr3sepz.gesundheit.data.Store
import java.time.LocalDateTime

internal fun pressureName(type:String) = if(type==T.PRESS) "Einzelmessungen"
    else Catalog.get(type)!!.short.removePrefix("Blutdruck ")

internal class PressureDetail(val avg:Entry, entries:List<Entry>, rules:BpRules, pulse:Boolean) {
    private val date=Pressure.avgDay(avg)
    private val night=avg.type==T.PRESS_NIGHT
    private val first=if(night) date.minusDays(1) else date
    private val last=if(avg.type==T.PRESS_DAY) date else first.plusDays(1)
    private val cal=Sleep.Calendar(entries,rules)
    private val period=when(avg.type) {
        T.PRESS_NIGHT -> "Nacht "+first.format(dDate)+" – "+last.format(dDate)
        T.PRESS_DAY -> date.format(dDate)
        else -> first.format(dDate)+" – "+last.format(dDate)
    }
    private val start=if(night) Sleep.begin(cal.night(last)) else Sleep.end(cal.night(first))
    private val end=if(avg.type==T.PRESS_DAY) Sleep.begin(cal.night(first.plusDays(1))) else Sleep.end(cal.night(last))
    val rows=if(!avg.calculated) emptyList() else entries.filter { e ->
        Pressure.usable(e,rules) && (!pulse || (e.v3 ?: 0.0)>0) && cal.classify(e.at).let { (day,asleep) ->
            if(asleep) avg.type!=T.PRESS_DAY && day==last else !night && day==first
        }
    }.sortedBy { it.at }
    val notes=entries.filter { it.type==T.NOTE && it.note.isNotBlank() && it.at.toLocalDate() in first..last }.sortedBy { it.at }
    val title=(if(pulse) "Puls" else "Blutdruck")+" – "+pressureName(avg.type)
    val summary=buildString {
        appendLine(period)
        if(avg.calculated) appendLine(start.format(Exporter.dt)+" – "+end.format(Exporter.dt))
        append("${fmtShort(avg.v1!!)} / ${fmtShort(avg.v2!!)} mmHg")
        avg.v3?.let { append(" · Puls ${fmtShort(it)}/min") }
        if(avg.calculated) {
            append("\n${rows.size} "+if(rows.size==1) "Messung" else "Messungen")
            if(avg.type==T.PRESS_24H && rules.weighted24h) append(" · zeitgewichtet")
        } else append("\nÜbernommener Mittelwert · Einzelmessungen nicht zugeordnet")
    }
}

@Composable
internal fun PressureInfo(state:AppState,type:String,at:LocalDateTime,pulse:Boolean) {
    val detail=remember(state.entries,state.config.rules,type,at,pulse) {
        state.entries.firstOrNull { it.at==at && it.type==type }?.let { PressureDetail(it,state.entries,state.config.rules,pulse) }
    } ?: return
    var open by remember(detail) { mutableStateOf(false) }
    Row(verticalAlignment=Alignment.CenterVertically) {
        Text(pressureName(type)+"\n"+detail.summary,Modifier.weight(1f),style=MaterialTheme.typography.labelMedium)
        IconButton({ open=true }) { Icon(Icons.Default.Info,"Einzelmessungen und Tagebuchnotizen") }
    }
    if(open) AlertDialog(onDismissRequest={ open=false },title={ Text(detail.title) },text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Text(detail.summary)
            if(detail.rows.isNotEmpty()) {
                HorizontalDivider()
                Text("Datum und Uhrzeit · mmHg · Puls/min")
                detail.rows.forEach { e -> Text(e.at.format(dShort)+" · "+fmtShort(e.v1!!)+"/"+fmtShort(e.v2!!)+" · "+(e.v3?.takeIf { it>0 }?.let { fmtShort(it) } ?: "–")) }
            }
            if(detail.notes.isNotEmpty()) {
                HorizontalDivider()
                Text("Tagebuchnotizen",style=MaterialTheme.typography.titleSmall)
                detail.notes.forEach { Text(it.at.format(Exporter.dt)+"\n"+it.note) }
            }
        }
    },confirmButton={ TextButton({ open=false }) { Text("Schließen") } })
}

@Composable
internal fun PressureSummary(s:AppState,items:List<Entry>,id:String) {
    val r=remember(s,items,id) { PressureReport(id,s,items) }
    var info by remember { mutableStateOf(false) }
    Row(verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(r.classification)
            Small("Ziel "+r.goalLabel+" · Abstand "+r.difference(0)+" / "+r.difference(1)+" mmHg")
        }
        IconButton({info=!info}) { Icon(Icons.Default.Info,"Blutdruck – Grenzwerte und Quellen") }
    }
    if(info) {
        Small(r.info)
        if(id==T.PRESS_NIGHT) {
            Small("Systolisch · relative Gesamtsterberate (59.124 Personen, Median 10 Jahre)")
            nightGroups.forEach { Small(it.joinToString("   ·   ")) }
        }
        val nav=LocalNav.current; TextButton({nav.go(Screen.Targets)}) { Text("Blutdruckziele bearbeiten") }
    }
}
@Composable
internal fun PressureTargets(s:AppState) {
    Panel("Ärztliche Blutdruckziele") {
        bpTypes.forEach { id ->
            val saved=s.config.pressureLimits[id]
            var sys by remember(saved) {mutableStateOf(saved?.substringBefore("/").orEmpty())}
            var dia by remember(saved) {mutableStateOf(saved?.substringAfter("/").orEmpty())}
            val a=sys.toIntOrNull()
            val b=dia.toIntOrNull()
            Text(phase(id)+" · "+(if(saved==null) "Auto" else "Indiv.")+" < "+s.config.bpTarget(id,java.time.LocalDate.now()).joinToString("/")+" mmHg")
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Field("Systolisch",sys,{sys=it},Modifier.weight(1f),true)
                Field("Diastolisch",dia,{dia=it},Modifier.weight(1f),true)
            }
            Row {
                TextButton({Store.config { it.copy(pressureLimits=it.pressureLimits+(id to "$a/$b")) }},enabled=a!=null && b!=null && a in 60..260 && b in 30 until a) { Text("Übernehmen") }
                TextButton({sys="";dia="";Store.config {it.copy(pressureLimits=it.pressureLimits-id)} }) { Text("Automatisch") }
            }
        }
    }
}
