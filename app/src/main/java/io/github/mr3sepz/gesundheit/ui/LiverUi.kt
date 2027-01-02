package io.github.mr3sepz.gesundheit.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import java.time.*

@Composable
internal fun LiverSettings(c:Config) {
    var open by remember { mutableStateOf(false) }
    Panel("Übersicht · Leber & Galle") {
        TextButton({open=!open}) { Text(if(open) "Auswahl schließen" else "Werte auswählen (${c.liverCards.size})") }
        if(open) {
            Small("Diese Auswahl betrifft nur die Übersicht. Der Bericht enthält alle verfügbaren Werte.")
            Liver.names.forEach { (k,label) ->
                Toggle(label,k in c.liverCards) { yes -> Store.config { it.copy(liverCards=if(yes) it.liverCards+k else it.liverCards-k) } }
            }
        }
    }
}

@Composable
private fun LiverDetails(k:String) {
    val i=when(k) { "DR"->1; "FLI"->2; "R"->3; else->0 }
    val uri=LocalUriHandler.current
    Small(LiverInfo.explanation[i])
    Text(LiverInfo.examples[i],style=MaterialTheme.typography.bodySmall,fontStyle=FontStyle.Italic)
    if(i==2) { Small(LiverInfo.method); Small(LiverInfo.formula) }
    val (title,url)=LiverInfo.links[i]
    Text(title,Modifier.clickable { runCatching { uri.openUri(url) } }.padding(vertical=8.dp),color=MaterialTheme.colorScheme.primary)
}

@Composable
private fun Meter(p:LiverPoint) {
    val ink=MaterialTheme.colorScheme.onSurface
    val stops=p.boundaries
    if(stops.size<2) return
    Canvas(Modifier.fillMaxWidth().height(47.dp)) {
        val pad=22.dp.toPx()
        fun x(v:Double)=pad+p.fraction(v)*(size.width-2*pad)
        val top=15.dp.toPx()
        for(i in 0 until stops.lastIndex) {
            val a=x(stops[i])
            drawRect(Color(LiverPdf.color(p.segment(i))),Offset(a,top),Size(x(stops[i+1])-a,7.dp.toPx()))
        }
        val center=x(p.value)
        val radius=6.dp.toPx()
        drawPath(Path().apply { moveTo(center-radius,0f); lineTo(center+radius,0f); lineTo(center,top-2.dp.toPx()); close() },ink)
        val paint=android.graphics.Paint(1).apply {
            color=ink.toArgb(); textSize=11.dp.toPx(); textAlign=android.graphics.Paint.Align.CENTER
        }
        var edge=-1f
        for(v in stops) {
            val str=fmt(v,4).trimEnd('0').trimEnd(',')
            val half=paint.measureText(str)/2
            val pos=x(v).coerceIn(half,size.width.coerceAtLeast(2*half)-half)
            if(pos-half>edge) {
                drawContext.canvas.nativeCanvas.drawText(str,pos,38.dp.toPx(),paint)
                edge=pos+half+4.dp.toPx()
            }
        }
    }
}

@Composable
internal fun LiverHome(s:AppState,now:LocalDateTime) {
    val keys=s.config.liverCards
    if(keys.isEmpty()) return
    val r=remember(s.entries,s.config,now.toLocalDate()) {
        Liver.evaluate(s.entries.filter { it.at<=now },s.config,LocalDate.MIN,now.toLocalDate())
    }
    if(r.points.isEmpty() || keys.none { it in r.series || it in listOf("FLI","DR","R") }) return
    Panel("Leber & Galle") {
        Liver.names.filterKeys { it in keys }.forEach { (k,name) ->
            val p=r.latest(k)
            if(p!=null) {
                var info by remember(k) { mutableStateOf(false) }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(name,Modifier.weight(1f),style=MaterialTheme.typography.titleSmall)
                    Text((p.shown+" "+p.unit).trim(),style=MaterialTheme.typography.titleMedium)
                    IconButton({ info=!info }) { Icon(Icons.Default.Info,"$name erklären") }
                }
                val prev=r.series[k]?.dropLast(1)?.lastOrNull()
                Small(p.day.format(Exporter.d)+(prev?.let { " · zuvor ${it.shown} am ${it.day.format(Exporter.d)}" } ?: ""))
                Meter(p)
                Small(p.meaning)
                p.range?.let { Small(it.label(MUnit(p.unit))) }
                if(k=="DR") Small(p.inputs.first()+" · Orientierung bei 1 und 2")
                if(k=="FLI") {
                    var expanded by remember { mutableStateOf(false) }
                    TextButton({ expanded=!expanded }) { Text(if(expanded) "Messwerte ausblenden" else "Verwendete Messwerte anzeigen") }
                    if(expanded) p.inputs.forEach { Small(it) }
                }
                if(info) LiverDetails(k)
                HorizontalDivider()
            }
            if(k=="FLI") r.issue()?.let { Small(it) }
            if(k=="DR" && p==null) Small("De Ritis · AST und ALT vom selben Messzeitpunkt erforderlich (ALT > 0).")
            if(k=="R" && p==null) Small("R-Quotient · nur bei erhöhter ALT oder AP und passenden Referenzen.")
        }
        Small("Orientierung · keine Diagnose. Auswahl unter Einstellungen → Übersicht · Leber & Galle.")
    }
}

@Composable
internal fun LiverView(r:LiverReport) {
    if(r.days.isEmpty()) { Small("Keine passenden Leberwerte im Zeitraum."); return }
    val h=LiverPdf.height(r)
    var i by remember(r.days) { mutableIntStateOf(r.days.lastIndex) }
    val d=r.days[i]
    Small("Alle Diagramme nutzen dieselbe Zeitachse. Für Details den Messtag wechseln.")
    Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        Canvas(Modifier.width(548.dp).height(h.dp)) {
            drawContext.canvas.nativeCanvas.apply {
                save()
                try {
                    scale(size.width/548f,size.width/548f)
                    translate(-23f,-85f)
                    LiverPdf.charts(this,r,d)
                } finally { restore() }
            }
        }
    }
    Row(verticalAlignment=Alignment.CenterVertically) {
        TextButton({i--},enabled=i>0) { Text("‹ Zurück") }
        Text(d.format(Exporter.d),Modifier.weight(1f))
        TextButton({i++},enabled=i<r.days.lastIndex) { Text("Weiter ›") }
    }
    if(r.useMean) Small(r.span(d))
    r.data.points.filter { it.day==d }.forEach { p ->
        Text("${Liver.names[p.key]} · ${p.shown} ${p.unit}")
        Small(p.meaning)
        if(p.key=="FLI") p.inputs.forEach { Small(it) }
    }
    r.data.issue()?.let { Small(it) }
    var info by remember { mutableStateOf(false) }
    TextButton({ info=!info }) { Text(if(info) "Erklärung schließen" else "ⓘ Berechnung und Studien") }
    if(info) listOf("ALT","DR","FLI","R").forEach { LiverDetails(it) }
}
