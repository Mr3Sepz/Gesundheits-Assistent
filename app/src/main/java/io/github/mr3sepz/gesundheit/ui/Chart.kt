package io.github.mr3sepz.gesundheit.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.*
import io.github.mr3sepz.gesundheit.core.*
import java.time.*
import java.time.format.DateTimeFormatter
import kotlin.math.*

internal val LocalCompare=staticCompositionLocalOf { Comparison() }

enum class PlotStyle { LINE, DAY_BAR, EVENT, POINTS }

internal val alcoholBlue=Color(0xFF1565C0)
internal fun alcoholTint(surface:Color)=if(surface.luminance()<.5f) Color(0xFF72B7FF) else alcoholBlue

data class Series(val name: String, val color: Color, val points: List<Pair<LocalDateTime, Double>>, val hollow: Boolean = false, val signed:Boolean=false, val absent:Set<LocalDate> = emptySet(), val style:PlotStyle=PlotStyle.LINE, val sleep:Map<LocalDate,Entry>?=null, val pressure:String?=null, val wear:Boolean=false, val quartiles:Boolean=false)
internal val Series.average get() = pressure!=null && pressure!=T.PRESS

// Erst an fehlenden Kalendertagen trennen, dann jeden Abschnitt einzeln glätten.
internal fun Series.runs():List<List<Pair<LocalDateTime,Double>>> {
    if(!average) return listOf(points)
    val result=mutableListOf<List<Pair<LocalDateTime,Double>>>()
    var start=0
    for(i in 1 until points.size) {
        if(points[i].first.toLocalDate()>points[i-1].first.toLocalDate().plusDays(1)) {
            result.add(points.subList(start,i))
            start=i
        }
    }
    if(start<points.size) result.add(points.subList(start,points.size))
    return result
}
data class Band(val at: LocalDateTime, val low: Double?, val high: Double?, val label: String)
data class Ref(val value: Double, val label: String, val color: Color)

internal fun LocalDateTime.sec() = toEpochSecond(ZoneOffset.UTC).toDouble()
internal fun Double.time(): LocalDateTime = LocalDateTime.ofEpochSecond(toLong(), 0, ZoneOffset.UTC)
private val eventStamp=DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss")
private fun Series.stamp(time:LocalDateTime) = when(style) {
    PlotStyle.EVENT -> time.format(eventStamp)
    PlotStyle.DAY_BAR -> sleep?.get(time.plusHours(12).toLocalDate())?.let { Sleep.detail(it) } ?: (time.format(Exporter.dt)+" bis "+time.plusDays(1).format(Exporter.dt))
    else -> time.format(Exporter.dt)
}

fun niceStep(range: Double, n: Int): Double { val raw = range / n; val p = 10.0.pow(floor(log10(raw))); val f = raw / p; return p * when { f <= 1 -> 1.0; f <= 2 -> 2.0; f <= 5 -> 5.0; else -> 10.0 } }

/** Liniendiagramm: mit zwei Fingern zoomen, seitlich schieben, antippen für den genauen Wert, doppelt tippen zum Zurücksetzen. */
@Composable
fun LineChart(series: List<Series>, refs: List<Ref>, unit: String, trend: Boolean, modifier: Modifier = Modifier, bands: List<Band> = emptyList(), track: DoseTrack? = null, joinPoints: Boolean = false, title:String = "") {
    val compact=(Sel.compact || LocalCompare.current.filtered) && LocalAnalysis.current!=null
    val noon=track?.noonSlot==true
    val days=remember(compact,series,noon) { if(compact) ChartDays(series,noon) else null }
    key(days) {
        ChartBody(days?.let { series.map(it::series) } ?: series,refs,unit,trend,modifier,
            days?.bands(bands) ?: bands,track?.let { days?.track(it) ?: it },joinPoints,title,days)
    }
}

@Composable
private fun ChartBody(series:List<Series>,refs:List<Ref>,unit:String,trend:Boolean,modifier:Modifier,
    bands:List<Band>,track:DoseTrack?,joinPoints:Boolean,title:String,days:ChartDays?) {
    fun actual(t:LocalDateTime)=days?.real(t) ?: t
    val scaleType=OxygenScale.entries.firstOrNull { title.startsWith(it.title) } ?: OxygenScale.HB
    val data = series.filter { it.points.isNotEmpty() }.map { it.copy(points = it.points.sortedBy { p -> p.first }) }
    if (data.isEmpty()) { Text("Für diesen Zeitraum gibt es keine Werte."); return }
    val comparison=LocalCompare.current
    val state=LocalAnalysis.current
    val extra=if(track!=null) comparison.tracks.drop(1).map { days?.track(it) ?: it } else emptyList()
    val pulse=if(unit=="mmHg" && state!=null) data.mapNotNull { it.pressure }.distinct().map { id ->
        val raw=state.entries.filter { it.type==id && (it.v3 ?: 0.0)>0 }.associate { it.at to it.v3!! }
        id to data.first { it.pressure==id }.points.mapNotNull { (at,_) -> raw[actual(at)]?.let { at to it } }
    }.filter { it.second.isNotEmpty() } else emptyList()
    val alarm=if(title.startsWith("HBₒₓᵢ/Nacht")) state?.entries.orEmpty().filter { it.type==T.WEAR && it.v3!=null }.associate { it.at to it.v3!!.toInt() } else emptyMap()
    val lowAlarm=minOf(80,alarm.values.filter { it>0 }.minOrNull() ?: 80)
    val quartiles=data.any { it.quartiles }
    val bars=data.any { it.style==PlotStyle.DAY_BAR }
    val precise=data.any { it.style==PlotStyle.EVENT } || track?.eventTimes!=null
    val minimum=if(precise) 60.0 else Viewport.MIN_SPAN
    val lo = data.minOf { it.points.first().first.sec() }
    val hi = data.maxOf { s -> s.points.last().first.let { if(s.style==PlotStyle.DAY_BAR) it.plusDays(1) else it }.sec() }
    val pad = max((hi - lo) * 0.03, if(precise) 1800.0 else 3600.0 * 3)
    val full = if(days!=null) Viewport(days.first.atStartOfDay().sec(),days.last.plusDays(1).atStartOfDay().sec()) else if (track==null || (!track.alcohol && !track.wear && track.sleep==null && state!=null)) {
        if(bars) Viewport(lo,hi) else Viewport(lo-pad,hi+pad)
    } else Viewport(minOf(lo,track.start(track.from).sec(),track.eventTimes?.firstOrNull()?.sec() ?: lo),
        maxOf(hi,track.start(track.to.plusDays(1)).sec(),(track.eventTimes?.lastOrNull()?.sec() ?: hi)))
    var vertical by remember(full,series) { mutableStateOf<Viewport?>(null) }
    val scales=remember(track,extra) { mutableStateMapOf<Int,Viewport>() }
    var selectedDay by remember(track) { mutableStateOf<LocalDate?>(null) }
    var selectedEvent by remember(track) { mutableStateOf<LocalDateTime?>(null) }
    var view by remember(full) { mutableStateOf(full) }; val x0 = view.from; val x1 = view.to
    var pick by remember(series,track) { mutableStateOf<Triple<Series, LocalDateTime, Double>?>(null) }
    val tm = rememberTextMeasurer(); val c = MaterialTheme.colorScheme; val st = MaterialTheme.typography.labelSmall.copy(color = c.onSurfaceVariant)
    val vis = data.flatMap { s -> s.points.filter { (it.first.sec() in x0..x1 || s.style==PlotStyle.DAY_BAR && it.first.sec()<x0 && it.first.plusDays(1).sec()>x0) }.map { it.second } }.ifEmpty { data.flatMap { s -> s.points.map { it.second } } }
    val zones=remember(data,view) { pressureBands(data,view) }
    val near = refs.filter { it.value in vis.min() - (vis.max() - vis.min() + vis.max() * 0.15)..vis.max() + (vis.max() - vis.min() + vis.max() * 0.15) }
    var y0 = min(vis.min(), near.minOfOrNull { it.value } ?: 1e300); var y1 = max(vis.max(), near.maxOfOrNull { it.value } ?: -1e300)
    bands.filter { it.at.sec() in x0..x1 }.forEach { b ->
        b.low?.let { y0 = min(y0,it); y1=max(y1,it) }
        b.high?.let { y0 = min(y0,it); y1=max(y1,it) }
    }
    if(zones!=null) {
        y0=min(y0,zones.bottom)
        y1=max(y1,zones.top)
    }
    if(quartiles) y1=max(y1,scaleType.cuts.last())
    if(bars || data.any { it.style==PlotStyle.EVENT }) y0=min(0.0,y0)
    if (y1 - y0 < 1e-9) { y0 -= 1; y1 += 1 }; var step = niceStep(y1 - y0, 5); y0 = floor(y0 / step - 0.2) * step; y1 = ceil(y1 / step + 0.2) * step
    val signed=data.any { it.signed || it.points.any { p -> p.second<0 } }
    val automatic = Viewport(if(signed) y0 else max(0.0,y0),y1)
    val upper = vertical ?: automatic
    y0 = upper.from
    y1 = upper.to
    step = niceStep(upper.span,5)
    val bottom = if (track==null) 28.dp else 8.dp
    val right = if (track==null && pulse.isEmpty() && alarm.isEmpty()) 0f else with(androidx.compose.ui.platform.LocalDensity.current) { 43.dp.toPx() }
    val cur by rememberUpdatedState(Triple(data, y0, y1))
    val desc = "Diagramm. Y ${axis(y0,step)} bis ${axis(y1,step)}. " + data.joinToString(". ") { "${it.name}: ${it.points.size} Werte von ${fmtShort(it.points.minOf { p -> p.second })} bis ${fmtShort(it.points.maxOf { p -> p.second })} $unit, zuletzt ${fmtShort(it.points.last().second)}" }
    fun reset() { view=full; vertical=null; scales.clear(); pick=null; selectedDay=null; selectedEvent=null }
    val rawLimit=if(track?.eventTimes!=null) (track.areas.values.maxOrNull() ?: 1.0).coerceAtLeast(.01) else (track?.values?.values?.maxOrNull() ?: 0.0).takeIf { it>0 } ?: 1.0
    val limit=if(track?.quartiles==true) max(rawLimit,53.8) else rawLimit
    RegisterChart(PrintChart(title,data,unit,refs,bands,track,view,upper,scales[0] ?: Viewport(0.0,limit*1.12),trend,joinPoints,days,extra,data.first().points.mapNotNull { (at,_) -> alarm[actual(at)]?.let { at to it } }.toMap(),scales.toMap()))
    Column(modifier) {
        if(data.any { it.sleep!=null }) SleepLegend()
        val selected=pick
        val type=selected?.first?.pressure
        if(alarm.isNotEmpty()) Small("🟡 Alarmschwelle SpO₂ (%) · Aus auf der Grundlinie · kein Punkt = unbekannt"+(selected?.let { " · "+alarmText(alarm[actual(it.second)]) } ?: ""))
        if(state!=null && selected!=null && type!=null && type!=T.PRESS)
            PressureInfo(state,type,actual(selected.second),unit=="pro Minute")
        else Text(pick?.let { "${it.first.name}: ${if(it.second.toLocalDate() in it.first.absent) "–" else (if(scaleType==OxygenScale.T90) fmt(it.third,3) else fmtShort(it.third))+" "+unit} am ${if(days!=null && it.first.sleep!=null) Sleep.detail(it.first.sleep!!.getValue(it.second.toLocalDate())) else it.first.stamp(actual(it.second))}" + (bands.find { b -> b.at == it.second }?.let { b -> " · ${b.label}" } ?: "") } ?: if(data.any { it.style==PlotStyle.POINTS }) "$unit – Punkt antippen für Anzeigewert" else "$unit – Punkt antippen für den genauen Wert", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
        val left = tm.measure(axis(y1,step), st).size.width.coerceAtLeast(tm.measure(axis(y0,step), st).size.width).toFloat() + 14f
        val currentLeft by rememberUpdatedState(left)
        val currentAuto by rememberUpdatedState(automatic)

        Canvas(Modifier.fillMaxWidth().height(260.dp).semantics { contentDescription = desc }
            .pointerInput(full,bottom,series,track) { detectTapGestures(onDoubleTap = { reset() }) { o ->
                val w = (size.width - currentLeft - right).coerceAtLeast(1f); val h = size.height - bottom.toPx()
                val (cd, a0, a1) = cur
                pick = cd.flatMap { s -> s.points.map { Triple(s, it.first, it.second) } }.map { t ->
                    val x=currentLeft+(t.second.sec()-view.from)/view.span*w
                    val y=h-(t.third-a0)/(a1-a0)*h
                    val dx=if(t.first.style==PlotStyle.DAY_BAR) o.x.toDouble().coerceIn(x,x+86400.0/view.span*w)-o.x else x-o.x
                    val dy=if(t.first.style==PlotStyle.DAY_BAR || t.first.style==PlotStyle.EVENT) o.y.toDouble().coerceIn(min(y,h.toDouble()),max(y,h.toDouble()))-o.y else y-o.y
                    t to hypot(dx,dy)
                }.minByOrNull { it.second }?.takeIf { it.second < 40.dp.toPx() }?.first
                selectedDay = pick?.second?.let { if(days!=null) it.toLocalDate() else if(track?.eventTimes!=null) it.plusHours(12).toLocalDate() else track?.dayAt(it) ?: it.toLocalDate() }
                selectedEvent=null
            } }
            .plotGestures(full,left,right,bottom) { zx,zy,fx,fy,dx,dy ->
                view = view.change(full,zx,fx,dx,minimum)
                if (zy!=1.0 || vertical!=null) {
                    val bounds = currentAuto
                    val next = (vertical ?: bounds).vertical(bounds,zy,fy,dy,signed)
                    vertical = next.takeUnless { it==bounds }
                }
            }) {
            val h = size.height - bottom.toPx(); val w = size.width - left - right
            fun px(t: LocalDateTime) = (left + (t.sec() - x0) / (x1 - x0) * w).toFloat()
            fun py(v: Double) = (h - (v - y0) / (y1 - y0) * h).toFloat()
            if(zones!=null) drawContext.canvas.nativeCanvas.pressureBackground(zones,left,left+w,0f,h,
                c.surface.luminance()<.5f,c.background.toArgb(),::py)
            if(alarm.isNotEmpty()) listOf(100,(100+lowAlarm)/2,lowAlarm,0).forEach { a ->
                val label=tm.measure(if(a==0) "Aus" else "$a",st)
                drawText(label,topLeft=Offset(left+w+5,h*(1f-alarmFraction(a,lowAlarm))-label.size.height*.75f))
            }
            for (i in 0..8) {
                val v = (ceil(y0/step)+i)*step
                if (v>y1) break
                drawLine(c.outlineVariant,Offset(left,py(v)),Offset(left+w,py(v)),1f)
                val t = tm.measure(axis(v,step),st)
                if (py(v)>t.size.height/2) drawText(t,topLeft=Offset(left-8-t.size.width,py(v)-t.size.height/2))
            }
            (days?.ticks(x0,x1,(w/72.dp.toPx()).toInt().coerceIn(2,8)) ?: ticks(x0, x1, (w / 72.dp.toPx()).toInt().coerceIn(2, 8))).let { (l, f) -> l.forEach { d -> val x = (left + (d - x0) / (x1 - x0) * w).toFloat(); val t = tm.measure((days?.real(d.time().toLocalDate())?.atStartOfDay() ?: d.time()).format(f), st)
                drawLine(c.outlineVariant, Offset(x, 0f), Offset(x, h + 6), 1f); if (track==null && x - t.size.width / 2 >= 0 && x + t.size.width / 2 <= size.width) drawText(t, topLeft = Offset(x - t.size.width / 2, h + 8)) } }
            clipRect(left, 0f, left+w, h + if(alarm.isEmpty()) 2f else 5.dp.toPx()) {
                bands.forEachIndexed { i,b ->
                    if (b.high == null && b.low == null) return@forEachIndexed
                    val from = if (i==0) left else (px(bands[i-1].at)+px(b.at))/2
                    val until = if (i==bands.lastIndex) size.width else (px(b.at)+px(bands[i+1].at))/2
                    val top = b.high?.let { py(it) } ?: 0f
                    val bottom = b.low?.let { py(it) } ?: h
                    if (until>from && bottom>top) drawRect(Color(0x282EAD59),Offset(from,top),Size(until-from,bottom-top))
                }
                refs.forEach { r -> drawLine(r.color.copy(alpha = .8f), Offset(left, py(r.value)), Offset(size.width, py(r.value)), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
                    val t = tm.measure(r.label, st.copy(color = r.color)); drawText(t, topLeft = Offset(left+w - t.size.width - 6, py(r.value) - t.size.height)) }
                fun line(p: List<Pair<LocalDateTime, Double>>) = Path().apply {
                    view.clip(p.map { it.first.sec() to it.second }).forEachIndexed { i, (x, v) ->
                        val o = Offset((left + (x - x0) / (x1 - x0) * w).toFloat(), py(v))
                        if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y)
                    }
                }
                if (joinPoints) {
                    val path = data.flatMap { it.points }.sortedBy { it.first }
                    val color = series.first().color
                    drawPath(line(path), color, style=Stroke(2.dp.toPx(), join=StrokeJoin.Round))
                    if (trend && path.size>3 && path.zipWithNext().all { it.first.first < it.second.first })
                        drawPath(line(smooth(path)), color, style=Stroke(3.dp.toPx(),join=StrokeJoin.Round))
                }
                data.forEach { s ->
                    if(s.style==PlotStyle.DAY_BAR) {
                        s.points.filter { (it.first.sec()<=x1 && it.first.plusDays(1).sec()>=x0) && it.first.toLocalDate() !in s.absent }.forEach { (at,value) ->
                            val leftBar=px(at)
                            val rightBar=px(at.plusDays(1))
                            val top=py(value)
                            val base=py(0.0)
                            val tint=if(s.quartiles) oxiColors[scaleType.band(value)] else s.sleep?.get(at.plusHours(12).toLocalDate())?.let { sleepColor(it.source) } ?: s.color.copy(alpha=.78f)
                            if(value==0.0) drawLine(tint,Offset(leftBar,base-1),Offset(rightBar,base-1),2.dp.toPx())
                            else drawRect(tint,Offset(leftBar,top),Size((rightBar-leftBar-1).coerceAtLeast(1f),(base-top).coerceAtLeast(0f)))
                        }
                        return@forEach
                    }
                    if(s.style==PlotStyle.EVENT) {
                        s.points.filter { it.first.sec() in x0..x1 }.forEach { (at,value) ->
                            val x=px(at); val y=py(value)
                            if(value==0.0) drawCircle(s.color,3.dp.toPx(),Offset(x,y-2))
                            else drawLine(s.color,Offset(x,py(0.0)),Offset(x,y),if(unit=="%·min") 5.dp.toPx() else 2.dp.toPx())
                        }
                        return@forEach
                    }
                    if(s.style==PlotStyle.POINTS) {
                        s.points.filter { it.first.sec() in x0..x1 }.forEach { (at,value) ->
                            drawCircle(s.color, 4.dp.toPx(), Offset(px(at),py(value)))
                        }
                        return@forEach
                    }
                    val shown = s.points.filter { it.first.sec() in x0..x1 }; val many = shown.size > 150
                    if (!joinPoints) s.runs().forEach { run -> drawPath(line(run), s.color.copy(alpha = if (trend) .3f else 1f), style = Stroke(if (many) 1.2.dp.toPx() else 2.dp.toPx(), join = StrokeJoin.Round, pathEffect = if (s.hollow) PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) else null)) }
                    val radius = if(joinPoints) 4.dp.toPx() else max(if(s.average) 1 else 0,markerSize(shown.size)).dp.toPx()
                    if (radius>0) shown.forEach { p ->
                        val o = Offset(px(p.first),py(p.second))
                        if(s.hollow && zones?.overlap(p.second)==true)
                            drawCircle(Color(0xffed7373),radius+2.dp.toPx(),o)
                        drawCircle(s.color.copy(alpha=if (!joinPoints && trend && shown.size>3) .5f else 1f),radius,o)
                        if (s.hollow && shown.size<=30) drawCircle(c.surface,radius/2,o)
                    }
                    if (!joinPoints && trend) s.runs().filter { it.size>3 }.forEach { run ->
                        drawPath(line(smooth(run)), s.color, style = Stroke(3.dp.toPx(), join = StrokeJoin.Round))
                    }
                }
                if(quartiles) scaleType.cuts.forEachIndexed { index,cut ->
                    val middle=py(cut)
                    drawLine(oxiColors[index+1],Offset(left,middle),Offset(left+w,middle),1.4.dp.toPx(),pathEffect=PathEffect.dashPathEffect(floatArrayOf(12f,8f)))
                }
                if(alarm.isNotEmpty()) data.first().points.forEach { (at,_) ->
                    alarm[actual(at)]?.let { a ->
                        val point=Offset(px(at.plusHours(12)),h*(1f-alarmFraction(a,lowAlarm)))
                        drawCircle(Color.DarkGray,5.dp.toPx(),point)
                        drawCircle(Color(0xFFFFDA28),3.7.dp.toPx(),point)
                    }
                }
                pick?.let { drawCircle(it.first.color, 8.dp.toPx(), Offset(px(it.second), py(it.third)), style = Stroke(2.dp.toPx())) }
            }
        }
        if(alarm.isNotEmpty()) Spacer(Modifier.height(1.dp))
        if(quartiles) OxiLegend(scaleType)
        if(pulse.isNotEmpty() && state!=null) PulseStrip(pulse,state,left,right,view,days,selected?.second) { at ->
            pick=data.firstNotNullOfOrNull { s -> s.points.find { it.first==at }?.let { Triple(s,it.first,it.second) } }
        }
        (listOfNotNull(track)+extra).forEachIndexed { index,track ->
            val trackColor = if(track.alcohol) alcoholTint(c.surface) else if (c.surface.luminance()<0.5f) Color(0xFF76E398) else Color(0xFF126639)
            val individual=track.eventTimes!=null
            val base = Viewport(0.0,(if(index==0) limit else (track.values.values.maxOrNull() ?: 1.0).coerceAtLeast(.01))*1.12)
            val scale = scales[index] ?: base
            val tick = niceStep(scale.span,3)
            val trackLabel=when {
                track.sleep!=null -> "Schlafdauer (h)"
                track.alcohol -> "Alkohol (g/Tag)"
                track.burden -> if(individual) "HBₒₓᵢ · Ereignisfläche (%·min)" else "HBₒₓᵢ/Nacht (%·min/h)"
                individual -> "O₂-Einzelereignisse"
                track.wear -> "O₂-Ereignisse/Nacht"
                else -> (if(track.byNight) "Dosis bis zum Aufwachen" else "Tagesdosis")+" · ${track.name} (${track.unit})"
            }
            Text(trackLabel+if(track.wearLabel.isEmpty()) "" else " · "+track.wearLabel,color=trackColor,style=MaterialTheme.typography.titleSmall)
            if(track.sleep!=null) SleepLegend()
            selectedEvent?.let { Small("O₂-Ereignis · "+actual(it).format(eventStamp)+(track.areas[it]?.let { z -> " · "+fmt(z,2)+" %·min" } ?: "")) }
            selectedDay?.let { d ->
                val dose = if(track.sleep!=null) track.sleep[d]?.let { fmt(it.v1!!,2)+" h · "+Sleep.detail(it) } ?: "Keine Schlafzeit" else track.values[d]?.let { PlanView.number(it)+" "+track.unit } ?: if(track.alcohol) "–" else if(track.wear) "Keine Messnacht" else "Keine Planangabe"
                val sample = pick?.second
                val readings = if (sample==null) "" else data.mapNotNull { s ->
                    s.points.firstOrNull { it.first==sample }?.let { s.name+" "+if(it.first.toLocalDate() in s.absent) "–" else fmtShort(it.second) }
                }.joinToString(" · ")
                Small(listOf(if(days!=null) days.real(d).format(Exporter.d) else if(track.alcohol) track.start(d).format(Exporter.dt)+" – "+track.start(d.plusDays(1)).format(Exporter.dt) else d.format(Exporter.d),dose,readings).filter { it.isNotBlank() }.joinToString(" · "))
            }
            if(track.wear && track.values.isEmpty() && track.eventTimes.orEmpty().isEmpty()) Small("Keine Messnacht in diesem Zeitraum.")
            else if (track.sleep==null && !track.wear && !track.alcohol && track.values.isEmpty()) Small("Keine eindeutige Dosis für diesen Zeitraum.")
            Canvas(Modifier.fillMaxWidth().height(132.dp)
                .semantics { contentDescription="$trackLabel. Y ${axis(scale.from,tick)} bis ${axis(scale.to,tick)}." }
                .pointerInput(full,track,series) { detectTapGestures(onDoubleTap={ reset() }) { o ->
                    val fraction = ((o.x-currentLeft)/(size.width-currentLeft-right)).coerceIn(0f,0.999999f)
                    val tapped = view.from+fraction*view.span
                    val day = track.dayAt(tapped.time())
                    selectedEvent = track.eventTimes?.filter { it.sec() in view.from..view.to }
                        ?.minByOrNull { abs(it.sec()-tapped) }
                        ?.takeIf { abs(it.sec()-tapped)/view.span*(size.width-currentLeft-right)<32.dp.toPx() }
                    selectedDay=if(days!=null) day else if(individual) (selectedEvent ?: tapped.time()).plusHours(12).toLocalDate() else day
                    pick=cur.first.asSequence().flatMap { series ->
                        series.points.asSequence().filter {
                            if(series.style==PlotStyle.DAY_BAR) tapped>=it.first.sec() && tapped<it.first.plusDays(1).sec()
                            else if(track.alcohol || track.noonSlot) track.dayAt(it.first)==day else it.first.toLocalDate()==day
                        }
                            .map { Triple(series,it.first,it.second) }
                    }.minByOrNull { abs(it.second.sec()-tapped) }
                } }
                .plotGestures(full,left,right,28.dp) { zx,zy,fx,fy,dx,dy ->
                    view=view.change(full,zx,fx,dx,minimum)
                    // Mehrere Gestenereignisse können vor der nächsten Recomposition eintreffen.
                    scales[index]=(scales[index] ?: base).vertical(base,zy,fy,dy)
                }) {
                val h = size.height-28.dp.toPx()
                val w = size.width-left-right
                fun x(t: Double) = left+((t-x0)/view.span*w).toFloat()
                fun y(v: Double) = h-((v-scale.from)/scale.span*h).toFloat()
                for (i in 0..6) {
                    val v=(ceil(scale.from/tick)+i)*tick
                    if (v>scale.to) break
                    drawLine(c.outlineVariant,Offset(left,y(v)),Offset(left+w,y(v)),1f)
                    val t=tm.measure(axis(v,tick),st)
                    drawText(t,topLeft=Offset(left+w+5,max(0f,y(v)-t.size.height/2)))
                }
                val (times,format)=days?.ticks(x0,x1,(w/72.dp.toPx()).toInt().coerceIn(2,8)) ?: ticks(x0,x1,(w/72.dp.toPx()).toInt().coerceIn(2,8))
                times.forEach { time ->
                    val at=x(time)
                    drawLine(c.outlineVariant,Offset(at,0f),Offset(at,h+6),1f)
                    val label=tm.measure((days?.real(time.time().toLocalDate())?.atStartOfDay() ?: time.time()).format(format),st)
                    if(at>=label.size.width/2 && at+label.size.width/2<=size.width)
                        drawText(label,topLeft=Offset(at-label.size.width/2,h+8))
                }
                clipRect(left,0f,left+w,h+3) {
                    val path=Path()
                    if(individual) {
                        track.eventTimes.orEmpty().filter { it.sec() in x0..x1 }.forEach { at ->
                            val px=x(at.sec())
                            drawLine(trackColor,Offset(px,y(0.0)),Offset(px,y(track.areas[at] ?: 1.0)),if(track.burden) 5.dp.toPx() else 2.dp.toPx())
                        }
                        track.values.filterValues { it==0.0 }.keys.forEach { day ->
                            val px=x(day.atStartOfDay().sec())
                            if(px in left..left+w) drawCircle(trackColor,3.dp.toPx(),Offset(px,y(0.0)-2))
                        }
                    } else if(track.sleep!=null) {
                        track.sleep.forEach { (day,e) ->
                            val a=x(track.start(day).sec())
                            val b=x(track.start(day.plusDays(1)).sec())
                            val top=y(e.v1!!)
                            if(b>=left && a<=left+w) drawRect(sleepColor(e.source),Offset(a,top),Size((b-a-1).coerceAtLeast(1f),(y(0.0)-top).coerceAtLeast(0f)))
                        }
                    } else if(track.wear && !track.burden) {
                        var prev: Pair<LocalDate,Double>?=null
                        track.values.toSortedMap().forEach { (day,value) ->
                            val px=x(day.atStartOfDay().sec())
                            val py=y(value)
                            prev?.let { (d,v) -> if(d.plusDays(1)==day) drawLine(trackColor,Offset(x(d.atStartOfDay().sec()),y(v)),Offset(px,py),2.dp.toPx()) }
                            if(px in left..left+w) drawCircle(trackColor,3.dp.toPx(),Offset(px,if(value==0.0) py-2 else py))
                            prev=day to value
                        }
                    } else {
                        var day=track.dayAt(x0.time())
                        var connected=false
                        while (day<=track.dayAt(x1.time())) {
                            val value=track.plotValue(day)
                            val a=x(track.start(day).sec())
                            day=day.plusDays(1)
                            if (value==null) { connected=false; continue }
                            val b=x(track.start(day).sec())
                            if(track.alcohol || track.burden) {
                                val tint=if(track.quartiles) oxiColor(value) else trackColor.copy(alpha=.78f)
                                if(value==0.0) drawLine(tint,Offset(a,y(0.0)-1),Offset(b,y(0.0)-1),2.dp.toPx())
                                else drawRect(tint,Offset(a,y(value)),Size((b-a-1).coerceAtLeast(1f),(y(0.0)-y(value)).coerceAtLeast(0f)))
                            } else {
                                if (connected) path.lineTo(a,y(value)) else path.moveTo(a,y(value))
                                path.lineTo(b,y(value))
                                connected=true
                            }
                        }
                        if(!track.alcohol && !track.burden) drawPath(path,trackColor,style=Stroke(2.dp.toPx()))
                    }
                    if(track.quartiles) OxygenScale.HB.cuts.forEachIndexed { index,cut ->
                        val middle=y(cut)
                        drawLine(oxiColors[index+1],Offset(left,middle),Offset(left+w,middle),1.4.dp.toPx(),pathEffect=PathEffect.dashPathEffect(floatArrayOf(12f,8f)))
                    }
                }
            }
            if(track.quartiles) OxiLegend()
            Small(when {
                track.sleep!=null -> "Balken nach Aufwachdatum · Lücke = keine Angabe"
                track.alcohol -> "12–12 Uhr · Lücke = keine Angabe · 0 g = alkoholfrei"
                track.burden -> if(individual) "Balken = Fläche eines O₂-Abfalls" else "Flächensumme je Schlafstunde"
                individual -> "Markierung = Ereignisbeginn · Punkt bei 0 = Messnacht ohne Ereignis"
                track.wear -> "0 = gemessen ohne passendes Ereignis · Lücke = keine Messnacht"
                else -> "0 = Pause laut Plan · Lücke = keine eindeutige Angabe"
            })
        }
        Small("Mit zwei Fingern zoomen · Doppeltippen zum Zurücksetzen")
    }
}

/** Gleitender Mittelwert über bis zu 7 benachbarte Werte. */
fun smooth(p: List<Pair<LocalDateTime, Double>>) = p.indices.map { i -> val k = min(3, min(i, p.lastIndex - i)); p[i].first to p.subList(i - k, i + k + 1).map { it.second }.average() }

internal fun ticks(a: Double, b: Double, n: Int): Pair<List<Double>, DateTimeFormatter> {
    val d = (b - a) / 86400.0 / n
    fun f(p: String) = DateTimeFormatter.ofPattern(p, java.util.Locale.GERMANY)
    if(d<1.0/24) {
        val step=listOf(10,15,30,60,120,300,600,900,1800,3600).first { it>=d*86400 || it==3600 }.toDouble()
        val l=ArrayList<Double>(); var t=ceil(a/step)*step
        while(t<=b) { l+=t; t+=step }
        return l to f(if(step<60) "HH:mm:ss" else "HH:mm")
    }
    if (d < 0.75) { val h = listOf(1, 2, 3, 6, 12, 24).first { it / 24.0 >= d || it == 24 } * 3600.0; var t = ceil(a / h) * h; val l = ArrayList<Double>(); while (t <= b) { l += t; t += h }; return l to f(if ((b - a) > 86400 * 1.5) "dd.MM. HH'h'" else "HH:mm") }
    if (d < 25) { val s = listOf(1, 2, 3, 7, 14, 28).first { it >= d || it == 28 } * 86400.0; var t = ceil(a / 86400) * 86400; val l = ArrayList<Double>(); while (t <= b) { l += t; t += s }; return l to f("dd.MM.") }
    val m = listOf(1, 2, 3, 6, 12, 24, 60, 120).first { it * 30.4 >= d || it == 120 }.toLong(); var t = a.time().toLocalDate().withDayOfMonth(1).plusMonths(1); if (m >= 12) t = LocalDate.of(t.year + (if (t.monthValue > 1) 1 else 0), 1, 1)
    val l = ArrayList<Double>(); while (t.atStartOfDay().sec() <= b) { l += t.atStartOfDay().sec(); t = t.plusMonths(m) }; return l to f(if (m >= 12) "yyyy" else "MMM yy")
}

internal fun axis(value: Double, step: Double): String {
    val digits = ceil(-log10(step)).toInt().coerceIn(0,8)
    return fmt(if (abs(value)<step/100) 0.0 else value,digits)
}

@Composable
private fun Modifier.plotGestures(key: Viewport, left: Float, right: Float, bottom: Dp,
    transform: (Double,Double,Double,Double,Double,Double)->Unit): Modifier {
    val applyChange by rememberUpdatedState(transform)
    val margin by rememberUpdatedState(left)
    return pointerInput(key,right,bottom) {
        val threshold = 18.dp.toPx()
        fun ratio(a: Float,b: Float): Double =
            if (abs(a)<threshold || abs(b)<threshold) 1.0 else abs(b/a).toDouble()
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed=false)
            var travelled=0f
            var locked=false
            do {
                val event=awaitPointerEvent()
                val fingers=event.changes.filter { it.pressed && it.previousPressed }
                val pan=event.calculatePan()
                travelled+=pan.x
                if (fingers.size>=2 || abs(travelled)>viewConfiguration.touchSlop) locked=true
                if (locked && fingers.isNotEmpty()) {
                    val w=(size.width-margin-right).coerceAtLeast(1f)
                    val h=(size.height-bottom.toPx()).coerceAtLeast(1f)
                    val center=event.calculateCentroid(useCurrent=false)
                    val two=fingers.size>=2
                    val before=if(two) fingers[0].previousPosition-fingers[1].previousPosition else Offset.Zero
                    val after=if(two) fingers[0].position-fingers[1].position else Offset.Zero
                    applyChange(ratio(before.x,after.x),ratio(before.y,after.y),
                        ((center.x-margin)/w).toDouble(),1.0-center.y/h,
                        (pan.x/w).toDouble(),if(two) -(pan.y/h).toDouble() else 0.0)
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
            } while (event.changes.any { it.pressed })
        }
    }
}

internal fun sleepColor(source:String)=when(source) {
    Sleep.DEFAULT -> Color(0xFF80CBC4)
    Sleep.WEAR -> Color(0xFF81D4FA)
    else -> Color(0xFF548FF0)
}

@Composable
private fun SleepLegend() {
    Column {
        listOf(Sleep.DEFAULT,Sleep.WEAR,Sleep.MANUAL).forEach { source ->
            Row(verticalAlignment=Alignment.CenterVertically) {
                Canvas(Modifier.size(12.dp)) { drawRect(sleepColor(source)) }
                Small(source,modifier=Modifier.padding(start=5.dp))
            }
        }
    }
}

@Composable
private fun PulseStrip(lines:List<Pair<String,List<Pair<LocalDateTime,Double>>>>,state:io.github.mr3sepz.gesundheit.data.AppState,
                       left:Float,right:Float,view:Viewport,days:ChartDays?,selected:LocalDateTime?,tap:(LocalDateTime)->Unit) {
    val points=lines.flatMap { it.second }
    val dates=points.map { days?.real(it.first)?.toLocalDate() ?: it.first.toLocalDate() }.toSet()
    val night=lines.all { it.first==T.PRESS_NIGHT }
    val hint=remember(state,dates,night) { state.pulseHint(dates,night) }
    val band=lines.singleOrNull()?.let { line -> dates.map { state.config.person.pulseBand(line.first,it) }.distinct().singleOrNull() }
    val lo=min(points.minOf { it.second },band?.first ?: 1000.0)-5
    val hi=max(points.maxOf { it.second },band?.second ?: 0.0)+5
    val tm=rememberTextMeasurer()
    val st=MaterialTheme.typography.labelSmall.copy(color=MaterialTheme.colorScheme.onSurface)
    val color=if(MaterialTheme.colorScheme.surface.luminance()<.5f) Color(0xFFCEADFF) else Color(0xFF6D3899)
    Small("Puls /min"+(band?.let { " · Vergleich "+fmtShort(it.first)+"–"+fmtShort(it.second)+" (Langzeit-EKG)" } ?: ""))
    if(lines.size>1) lines.forEachIndexed { i,line ->
        Text(pressureName(line.first),color=if(i==0) color else oxiColors[i%4],style=MaterialTheme.typography.labelSmall)
    }
    Canvas(Modifier.fillMaxWidth().height(92.dp).pointerInput(view,points) {
        detectTapGestures { o ->
            val time=view.from+(o.x-left)/(size.width-left-right)*view.span
            points.minByOrNull { abs(it.first.sec()-time) }?.let { tap(it.first) }
        }
    }) {
        val w=size.width-left-right
        fun x(at:LocalDateTime)=left+((at.sec()-view.from)*w/view.span).toFloat()
        fun y(z:Double)=size.height*(1-(z-lo)/(hi-lo)).toFloat()
        band?.let { (a,b) -> drawRect(Color(0x5548C774),Offset(left,y(b)),Size(w,y(a)-y(b))) }
        listOf(band?.first ?: lo+3,band?.second ?: hi-3).forEach {
            drawText(tm.measure(fmtShort(it),st),topLeft=Offset(left+w+3,y(it).coerceIn(0f,size.height-16.dp.toPx())))
        }
        clipRect(left,0f,left+w,size.height) {
            lines.forEachIndexed { i,(_,line) ->
                val tint=if(i==0) color else oxiColors[i%4]
                var prev:Offset?=null
                line.forEach { (at,v) ->
                    val o=Offset(x(at),y(v))
                    prev?.let { drawLine(tint,it,o,1.6.dp.toPx()) }
                    drawCircle(tint,if(at==selected) 5.dp.toPx() else 3.dp.toPx(),o)
                    prev=o
                }
            }
        }
    }
    if(hint) Small(pulseCaution)
}
