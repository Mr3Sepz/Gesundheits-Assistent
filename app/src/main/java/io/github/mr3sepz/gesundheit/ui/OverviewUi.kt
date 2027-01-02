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

internal object OverviewStyle {
    val label=13.sp
    val date=10.sp
    val number=14.sp
    val height=48.dp
    val bar=8.dp
    val pointer=5.dp
    val vertical=52.dp
    fun color(t:LiverTone)=Color(LiverPdf.color(t))
    @Composable fun ink(t:LiverTone):Color {
        if(t==LiverTone.GRAY) return MaterialTheme.colorScheme.onSurfaceVariant
        val dark=MaterialTheme.colorScheme.surface.luminance()<.45
        return lerp(color(t),if(dark) Color.White else Color.Black,if(dark) .22f else .43f)
    }
}

@Composable
internal fun FoldPanel(title:String,c:Config,save:((Config)->Config)->Unit={ Store.config(it) },body:@Composable ColumnScope.()->Unit) {
    val folded=title in c.folded
    Panel {
        Row(Modifier.fillMaxWidth().clickable { save { it.copy(folded=if(title in it.folded) it.folded-title else it.folded+title) } }.heightIn(min=36.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
            Icon(if(folded) Icons.Default.ExpandMore else Icons.Default.ExpandLess,if(folded) "Aufklappen" else "Einklappen")
        }
        if(!folded) body()
    }
}
private fun Config.shows(k:String)=if(k in Liver.names) k in liverCards else if(k==Overview.LPA) k !in hiddenCards && !hiddenCards.containsAll(Overview.lpaIds) else k !in hiddenCards

@Composable
internal fun OverviewSettings(c:Config) {
    Panel("Übersicht · Werte auswählen") {
        Small("Die PDF-Auswahl ist unabhängig. Tippe auf eine Überschrift, um die Werte zu ändern.")
        Overview.groups.forEach { (t,ids) ->
            var open by remember { mutableStateOf(false) }
            TextButton({open=!open}) { Text("$t (${ids.count { c.shows(it) }}/${ids.size}) "+if(open) "−" else "+") }
            if(open) ids.forEach { k ->
                Toggle(Overview.names.getValue(k),c.shows(k)) { on -> Store.config {
                    if(k in Liver.names) it.copy(liverCards=if(on) it.liverCards+k else it.liverCards-k)
                    else it.copy(hiddenCards=if(on) (it.hiddenCards-k)-(if(k==Overview.LPA) Overview.lpaIds else emptySet()) else it.hiddenCards+k)
                } }
            }
        }
    }
}

@Composable
private fun Gauge(strip:Strip,first:Double?,second:Double?=null,vertical:Boolean=false,modifier:Modifier=Modifier) {
    val ink=MaterialTheme.colorScheme.onSurface
    Canvas(modifier.then(if(vertical) Modifier.width(36.dp).height(OverviewStyle.vertical) else Modifier.height(26.dp))) {
        val pad=OverviewStyle.pointer.toPx()
        val w=if(vertical) size.height else size.width
        val h=if(vertical) size.width else size.height
        fun xy(x:Float,y:Float)=if(vertical) Offset(y,size.height-x) else Offset(x,y)
        fun at(v:Double)=pad+strip.position(v)*(w-2*pad).coerceAtLeast(0f)
        val a=h*.5f
        val b=a+OverviewStyle.bar.toPx()
        strip.tones.forEachIndexed { i,t ->
            val left=at(strip.cuts[i])
            val right=at(strip.cuts[i+1])
            val start=if(vertical) xy(right,a-pad) else xy(left,a)
            drawRect(OverviewStyle.color(t),start,if(vertical) Size(b-a,right-left) else Size(right-left,b-a))
        }
        fun arrow(v:Double,other:Boolean) {
            val x=at(v)
            val tip=if(other) b-pad+1 else if(vertical) a-pad-1 else a-1
            val base=tip+(if(other) 1 else -1)*pad*1.6f
            val p=xy(x,tip); val q=xy(x-pad,base); val z=xy(x+pad,base)
            drawPath(Path().apply { moveTo(p.x,p.y); lineTo(q.x,q.y); lineTo(z.x,z.y); close() },ink)
        }
        first?.let { arrow(it,false) }; second?.let { arrow(it,true) }
    }
}

@Composable
private fun InfoButton(label:String,open:()->Unit) {
    Box(Modifier.width(30.dp).height(44.dp).clickable(onClick=open),contentAlignment=Alignment.Center) {
        Icon(Icons.Default.Info,"$label erklären",Modifier.size(19.dp))
    }
}
@Composable
private fun LabRows(d:OverviewData,keys:List<String>) {
    var selected by remember { mutableStateOf("") }
    val c=d.state.config
    keys.forEach { k ->
        if(k==keys.firstOrNull { it in listOf("FLI","DR","R") }) Small("Berechnete Indizes")
        val name=Overview.names.getValue(k)
        val points=d.labs[k].orEmpty()
        val p=Overview.vitaminLatest(k,d.labs,c)
        val estimated=p!=null && k==T.VIT_B12 && p!=points.lastOrNull()
        val strip=p?.let { Overview.strip(it) }
        val value=if(p==null) "" else (if(estimated) "≈ "+fmtShort(p.value) else p.shown)+" "+p.unit
        val missing=when(k) {
            "FLI" -> d.liver.issue() ?: "Keine eindeutige GGT-Messung."
            "DR" -> "AST und ALT vom selben Messzeitpunkt erforderlich. ALT muss positiv sein."
            "R" -> "Nur bei erhöhter ALT oder AP, mit beiden Obergrenzen und gleichem Messzeitpunkt."
            T.HOLO_TC -> "Für den jüngsten B12-Befund liegt kein HoloTC vor."
            else -> "Noch kein Messwert"
        }
        Row(Modifier.fillMaxWidth().heightIn(min=OverviewStyle.height),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1.25f)) {
                Text(Overview.short[k] ?: name,fontSize=OverviewStyle.label,lineHeight=15.sp)
                Text(p?.day?.format(Exporter.d) ?: "–",fontSize=OverviewStyle.date,lineHeight=12.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if(p==null) {
                Text(when {
                    k in listOf("FLI","DR","R") -> "Nicht berechenbar"
                    k==T.HOLO_TC && d.labs[T.VIT_B12]!=null -> "–"
                    else -> "Noch kein Messwert"
                },Modifier.weight(2f),fontSize=11.sp)
            } else {
                if(strip!=null) Gauge(strip,p.value,modifier=Modifier.weight(1f))
                else Text("Ohne Referenz",Modifier.weight(1f),fontSize=10.sp)
                Text(value.trim(),Modifier.weight(1f),color=OverviewStyle.ink(p.tone),fontSize=OverviewStyle.label,lineHeight=15.sp,textAlign=androidx.compose.ui.text.style.TextAlign.End)
            }
            InfoButton(name){selected=k}
        }
        if(k!=keys.last()) HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.45f))
        if(selected==k) AlertDialog({selected=""},title={Text(name)},confirmButton={TextButton({selected=""}){ Text("Schließen") }},text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                if(p==null) Small(missing) else {
                    Text("$value · ${p.day.format(Exporter.d)}",color=OverviewStyle.ink(p.tone))
                    if(strip!=null) {
                        Gauge(strip,p.value,modifier=Modifier.fillMaxWidth())
                        Small("Skalenabschnitte · "+strip.cuts.joinToString(" | ") { fmtShort(it) })
                    }
                    Small(p.meaning)
                    if(k in Liver.names) p.range?.let { Small(it.label(MUnit(p.unit))) }
                    p.inputs.forEach { Small(it) }
                    if(k=="FLI") d.liver.issue()?.let { Small(it) }
                }
                (if(estimated || p==null) points.lastOrNull() else points.dropLast(1).lastOrNull())?.let {
                    Small("Vorher gemessen · ${it.shown} ${it.unit} am ${it.day.format(Exporter.d)}")
                }
                if(k==Overview.LPA) d.otherLpa.lastOrNull()?.let { Small("Anderes Messverfahren · ${it.shown} ${it.unit} am ${it.day.format(Exporter.d)}. Separat im Tagebuch.") }
                if(k in Liver.names) LiverDetails(k)
                else {
                    Small(overviewNote(k))
                    overviewSource(k)?.let { SourceButton(it.first,it.second) }
                }
            }
        })
    }
}

private data class Cell(val a:List<LiverPoint>,val b:List<LiverPoint> = emptyList()) {
    val x=a.takeIf { it.isNotEmpty() }?.map { it.value }?.average()
    val y=b.takeIf { it.isNotEmpty() }?.map { it.value }?.average()
}
private fun OverviewData.cell(k:String,date:LocalDate):Cell=when(k) {
    in Overview.oxygen -> Cell(oxygen(k,date))
    "DIP" -> Cell(bp("DS",date).takeIf { state.config.shows("DS") }.orEmpty(),bp("DD",date).takeIf { state.config.shows("DD") }.orEmpty())
    in Overview.phases -> bp(k,date).let { list -> Cell(list.filter { it.key==k+"0" },list.filter { it.key==k+"1" }) }
    else -> Cell(bp(k,date))
}
private fun stripFor(k:String,c:Cell):Strip {
    if(k in Overview.phases) {
        val l=bounds(k)
        return Strip(listOf(minOf(l[0]-10.0,c.x!!-2,c.y!!+48),l[0].toDouble(),l[2].toDouble(),maxOf(l[2]+10.0,c.x+2,c.y+52)),listOf(LiverTone.GREEN,LiverTone.YELLOW,LiverTone.RED))
    }
    if(k=="DIP") return Strip(listOf(minOf(-10.0,c.x ?: 0.0,c.y ?: 0.0),0.0,10.0,20.0,maxOf(25.0,c.x ?: 0.0,c.y ?: 0.0)),listOf(LiverTone.RED,LiverTone.ORANGE,LiverTone.GREEN,LiverTone.LOW))
    return Overview.strip(c.a.first().copy(value=c.x!!))!!
}
@Composable
private fun WindowRows(d:OverviewData,keys:List<String>,ox:Boolean) {
    val cols=keys.map { if(it in Overview.dippers) "DIP" else it }.distinct()
    val rows=remember(d,keys) { Overview.windows.map { w -> cols.map { d.cell(it,w.start(d.end)) } } }
    var selected by remember { mutableStateOf("") }
    val titles=mapOf(T.PRESS_24H to "24 h",T.PRESS_DAY to "Wach",T.PRESS_NIGHT to "Schlaf","DIP" to "Dipping","NIGHT" to "Nacht")
    val periods=listOf("7 Tage","30 Tage","90 Tage","1 Jahr")
    BoxWithConstraints(Modifier.fillMaxWidth()) {
    val columnWidth=((maxWidth-50.dp)/cols.size).coerceIn(if(ox) 68.dp else 48.dp,if(ox) 120.dp else 86.dp)
    Column(Modifier.horizontalScroll(rememberScrollState())) {
        Row(verticalAlignment=Alignment.Bottom) {
            Text("Letzte",Modifier.width(50.dp),fontSize=11.sp)
            cols.forEach { k ->
                Column(Modifier.width(columnWidth).clickable { selected=k },horizontalAlignment=Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Info,"${titles[k] ?: k} erklären",Modifier.size(17.dp))
                    Text(titles[k] ?: OxygenScale.valueOf(k).title,fontSize=12.sp)
                    if(ox) Text(OxygenScale.valueOf(k).unit,fontSize=10.sp)
                }
            }
        }
        rows.forEachIndexed { i,row ->
            Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.padding(vertical=4.dp)) {
                Text(periods[i],Modifier.width(50.dp),fontSize=12.sp)
                row.forEachIndexed { j,c ->
                    val k=cols[j]
                    Column(Modifier.width(columnWidth),horizontalAlignment=Alignment.CenterHorizontally) {
                        if(c.x==null && c.y==null) Small("–")
                        else if(k=="NIGHT") {
                            "ABCD".forEachIndexed { n,a ->
                                val active=c.x?.toInt()==n
                                Text((if(active) "● " else "○ ")+a,fontSize=11.sp,lineHeight=15.sp,color=if(active) OverviewStyle.ink(Overview.colors[n]) else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            Gauge(stripFor(k,c),c.x,c.y?.let { if(k=="DIP") it else it+50 },true)
                            if(ox) {
                                val scale=OxygenScale.valueOf(k)
                                Text(fmt(c.x!!,if(k=="T90") 3 else 1),color=OverviewStyle.ink(Overview.colors[scale.band(c.x)]),fontSize=OverviewStyle.number)
                                Text("${c.a.size} Nächte",fontSize=10.sp)
                            } else Row {
                                listOf(c.x,c.y).forEachIndexed { n,v ->
                                    if(n==1) Text("/",fontSize=10.sp)
                                    Text(v?.let { fmt(it) } ?: "–",fontSize=12.sp,color=OverviewStyle.ink(if(v==null) LiverTone.GRAY else if(k=="DIP") Overview.dipTone(v) else Overview.pressureTone(k,n,v)))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
    Small(if(ox) "Mittel gültiger Nächte je Kennzahl · Studienfarben zur Orientierung" else "Links systolisch, rechts diastolisch · mmHg · Dipping in % · Nachtampel experimentell")
    if(selected in cols) {
        val k=selected
        val j=cols.indexOf(k)
        AlertDialog({selected=""},title={Text(titles[k] ?: Overview.names.getValue(k))},confirmButton={TextButton({selected=""}){Text("Schließen")}},text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                rows.forEachIndexed { i,row ->
                    val z=row[j]
                    val t=if(k=="NIGHT") z.a.firstOrNull()?.meaning ?: "–" else listOfNotNull(z.x,z.y).joinToString(" / ") { fmt(it,if(k=="T90") 3 else 1) }.ifBlank { "–" }
                    Small(periods[i]+" · "+t+if(k=="NIGHT") "" else " (n = ${maxOf(z.a.size,z.b.size)})")
                }
                Small(overviewNote(k))
                if(ox) {
                    val m=OxygenScale.valueOf(k)
                    Small(m.labels.joinToString(" · "))
                    Small(OxygenInfo.examples[m.ordinal])
                }
                overviewSource(k)?.let { SourceButton(it.first,it.second) }
            }
        })
    }
}

@Composable
internal fun OverviewHome(s:AppState,now:LocalDateTime,ldl:LabRange?) {
    val d=remember(s,now.toLocalDate(),ldl) { OverviewData(s,now.toLocalDate(),ldl,home=true) }
    Overview.groups.forEach { (t,ids) ->
        val keys=ids.filter { s.config.shows(it) }
        if(keys.isNotEmpty()) FoldPanel(t,s.config) {
            if(t==Overview.BP || t==Overview.OX) WindowRows(d,keys,t==Overview.OX)
            else Column { LabRows(d,keys) }
        }
    }
}
