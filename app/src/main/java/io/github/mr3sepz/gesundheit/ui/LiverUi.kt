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
internal fun LiverDetails(k:String) {
    val i=when(k) { "DR"->1; "FLI"->2; "R"->3; else->0 }
    val uri=LocalUriHandler.current
    Small(LiverInfo.explanation[i])
    Text(LiverInfo.examples[i],style=MaterialTheme.typography.bodySmall,fontStyle=FontStyle.Italic)
    if(i==2) { Small(LiverInfo.method); Small(LiverInfo.formula) }
    val (title,url)=LiverInfo.links[i]
    Text(title,Modifier.clickable { runCatching { uri.openUri(url) } }.padding(vertical=8.dp),color=MaterialTheme.colorScheme.primary)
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
