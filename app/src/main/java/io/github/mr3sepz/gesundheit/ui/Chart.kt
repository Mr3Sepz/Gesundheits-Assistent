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

data class Series(val name: String, val color: Color, val points: List<Pair<LocalDateTime, Double>>, val hollow: Boolean = false)
data class Ref(val value: Double, val label: String, val color: Color)

private fun LocalDateTime.sec() = toEpochSecond(ZoneOffset.UTC).toDouble()
private fun Double.time(): LocalDateTime = LocalDateTime.ofEpochSecond(toLong(), 0, ZoneOffset.UTC)

fun niceStep(range: Double, n: Int): Double { val raw = range / n; val p = 10.0.pow(floor(log10(raw))); val f = raw / p; return p * when { f <= 1 -> 1.0; f <= 2 -> 2.0; f <= 5 -> 5.0; else -> 10.0 } }

/** Liniendiagramm: mit zwei Fingern zoomen, seitlich schieben, antippen für den genauen Wert, doppelt tippen zum Zurücksetzen. */
@Composable
fun LineChart(series: List<Series>, refs: List<Ref>, unit: String, trend: Boolean, modifier: Modifier = Modifier) {
    val data = series.filter { it.points.isNotEmpty() }.map { it.copy(points = it.points.sortedBy { p -> p.first }) }
    if (data.isEmpty()) { Text("Für diesen Zeitraum gibt es keine Werte."); return }
    val lo = data.minOf { it.points.first().first.sec() }; val hi = data.maxOf { it.points.last().first.sec() }; val pad = max((hi - lo) * 0.03, 3600.0 * 3)
    var x0 by remember(lo, hi) { mutableDoubleStateOf(lo - pad) }; var x1 by remember(lo, hi) { mutableDoubleStateOf(hi + pad) }
    var pick by remember(series) { mutableStateOf<Triple<Series, LocalDateTime, Double>?>(null) }
    val tm = rememberTextMeasurer(); val c = MaterialTheme.colorScheme; val st = MaterialTheme.typography.labelSmall.copy(color = c.onSurfaceVariant)
    val vis = data.flatMap { s -> s.points.filter { it.first.sec() in x0..x1 }.map { it.second } }.ifEmpty { data.flatMap { s -> s.points.map { it.second } } }
    val near = refs.filter { it.value in vis.min() - (vis.max() - vis.min() + vis.max() * 0.15)..vis.max() + (vis.max() - vis.min() + vis.max() * 0.15) }
    var y0 = min(vis.min(), near.minOfOrNull { it.value } ?: 1e300); var y1 = max(vis.max(), near.maxOfOrNull { it.value } ?: -1e300)
    if (y1 - y0 < 1e-9) { y0 -= 1; y1 += 1 }; val step = niceStep(y1 - y0, 5); y0 = floor(y0 / step - 0.2) * step; y1 = ceil(y1 / step + 0.2) * step
    val cur by rememberUpdatedState(Triple(data, y0, y1))
    val desc = "Diagramm. " + data.joinToString(". ") { "${it.name}: ${it.points.size} Werte von ${fmtShort(it.points.minOf { p -> p.second })} bis ${fmtShort(it.points.maxOf { p -> p.second })} $unit, zuletzt ${fmtShort(it.points.last().second)}" }
    Column(modifier) {
        Text(pick?.let { "${it.first.name}: ${fmtShort(it.third)} $unit am ${it.second.format(Exporter.dt)}" } ?: "$unit – Punkt antippen für den genauen Wert", style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
        val left = tm.measure(fmtShort(y1), st).size.width.coerceAtLeast(tm.measure(fmtShort(y0 + step), st).size.width).toFloat() + 14f
        Canvas(Modifier.fillMaxWidth().height(260.dp).semantics { contentDescription = desc }
            .pointerInput(lo, hi) { detectTapGestures(onDoubleTap = { x0 = lo - pad; x1 = hi + pad }) { o ->
                val w = size.width - left; val h = size.height - 28.dp.toPx()
                val (cd, a0, a1) = cur
                pick = cd.flatMap { s -> s.points.map { Triple(s, it.first, it.second) } }.map { t -> t to hypot((left + (t.second.sec() - x0) / (x1 - x0) * w - o.x), (h - (t.third - a0) / (a1 - a0) * h - o.y)) }.minByOrNull { it.second }?.takeIf { it.second < 40.dp.toPx() }?.first } }
            .pointerInput(lo, hi) { awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false); var moved = 0f; var lock = false
                do { val ev = awaitPointerEvent(); val w = size.width - left; val z = ev.calculateZoom(); val p = ev.calculatePan(); moved += p.x
                    if (!lock && (ev.changes.size > 1 || abs(moved) > viewConfiguration.touchSlop)) lock = true
                    if (lock) { val mid = x0 + (ev.calculateCentroid().x.takeIf { it.isFinite() }?.minus(left) ?: (w / 2)) / w * (x1 - x0); val span = ((x1 - x0) / z).coerceIn(3600.0, (hi - lo + 2 * pad))
                        var a = mid - (mid - x0) * span / (x1 - x0) - p.x / w * span; a = a.coerceIn(lo - pad, hi + pad - span); x0 = a; x1 = a + span; ev.changes.forEach { if (it.positionChanged()) it.consume() } }
                } while (ev.changes.any { it.pressed }) } }) {
            val h = size.height - 28.dp.toPx(); val w = size.width - left
            fun px(t: LocalDateTime) = (left + (t.sec() - x0) / (x1 - x0) * w).toFloat()
            fun py(v: Double) = (h - (v - y0) / (y1 - y0) * h).toFloat()
            var v = y0; while (v <= y1 + step / 2) { drawLine(c.outlineVariant, Offset(left, py(v)), Offset(size.width, py(v)), 1f); val t = tm.measure(fmtShort((v / step).roundToLong() * step), st); if (py(v) > t.size.height / 2) drawText(t, topLeft = Offset(left - 8 - t.size.width, py(v) - t.size.height / 2)); v += step }
            ticks(x0, x1, (w / 72.dp.toPx()).toInt().coerceIn(2, 8)).let { (l, f) -> l.forEach { d -> val x = (left + (d - x0) / (x1 - x0) * w).toFloat(); val t = tm.measure(d.time().format(f), st)
                drawLine(c.outlineVariant, Offset(x, 0f), Offset(x, h + 6), 1f); if (x - t.size.width / 2 >= 0 && x + t.size.width / 2 <= size.width) drawText(t, topLeft = Offset(x - t.size.width / 2, h + 8)) } }
            clipRect(left, 0f, size.width, h + 2) {
                near.forEach { r -> drawLine(r.color.copy(alpha = .8f), Offset(left, py(r.value)), Offset(size.width, py(r.value)), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
                    val t = tm.measure(r.label, st.copy(color = r.color)); drawText(t, topLeft = Offset(size.width - t.size.width - 6, py(r.value) - t.size.height)) }
                data.forEach { s ->
                    val many = s.points.size > 150; val path = Path(); s.points.forEachIndexed { i, p -> if (i == 0) path.moveTo(px(p.first), py(p.second)) else path.lineTo(px(p.first), py(p.second)) }
                    drawPath(path, s.color.copy(alpha = if (trend) .3f else 1f), style = Stroke(if (many) 1.2.dp.toPx() else 2.dp.toPx(), join = StrokeJoin.Round, pathEffect = if (s.hollow) PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) else null))
                    if (s.points.count { it.first.sec() in x0..x1 } < 120) s.points.forEach { p -> val o = Offset(px(p.first), py(p.second)); drawCircle(s.color, 4.dp.toPx(), o); if (s.hollow) drawCircle(c.surface, 2.dp.toPx(), o) }
                    if (trend && s.points.size > 3) { val t = Path(); smooth(s.points).forEachIndexed { i, p -> if (i == 0) t.moveTo(px(p.first), py(p.second)) else t.lineTo(px(p.first), py(p.second)) }; drawPath(t, s.color, style = Stroke(3.dp.toPx(), join = StrokeJoin.Round)) }
                }
                pick?.let { drawCircle(it.first.color, 8.dp.toPx(), Offset(px(it.second), py(it.third)), style = Stroke(2.dp.toPx())) }
            }
        }
    }
}

/** Gleitender Mittelwert über bis zu 7 benachbarte Werte. */
fun smooth(p: List<Pair<LocalDateTime, Double>>) = p.indices.map { i -> val k = min(3, min(i, p.lastIndex - i)); p[i].first to p.subList(i - k, i + k + 1).map { it.second }.average() }

private fun ticks(a: Double, b: Double, n: Int): Pair<List<Double>, DateTimeFormatter> {
    val d = (b - a) / 86400.0 / n
    fun f(p: String) = DateTimeFormatter.ofPattern(p, java.util.Locale.GERMANY)
    if (d < 0.75) { val h = listOf(1, 2, 3, 6, 12, 24).first { it / 24.0 >= d || it == 24 } * 3600.0; var t = ceil(a / h) * h; val l = ArrayList<Double>(); while (t <= b) { l += t; t += h }; return l to f(if ((b - a) > 86400 * 1.5) "dd.MM. HH'h'" else "HH:mm") }
    if (d < 25) { val s = listOf(1, 2, 3, 7, 14, 28).first { it >= d || it == 28 } * 86400.0; var t = ceil(a / 86400) * 86400; val l = ArrayList<Double>(); while (t <= b) { l += t; t += s }; return l to f("dd.MM.") }
    val m = listOf(1, 2, 3, 6, 12, 24, 60, 120).first { it * 30.4 >= d || it == 120 }.toLong(); var t = a.time().toLocalDate().withDayOfMonth(1).plusMonths(1); if (m >= 12) t = LocalDate.of(t.year + (if (t.monthValue > 1) 1 else 0), 1, 1)
    val l = ArrayList<Double>(); while (t.atStartOfDay().sec() <= b) { l += t.atStartOfDay().sec(); t = t.plusMonths(m) }; return l to f(if (m >= 12) "yyyy" else "MMM yy")
}
