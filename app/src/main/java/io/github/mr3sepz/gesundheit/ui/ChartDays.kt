package io.github.mr3sepz.gesundheit.ui

import io.github.mr3sepz.gesundheit.core.*
import java.time.*
import java.time.format.DateTimeFormatter

/** Compress only the display coordinates. Never modify diary dates. */
internal class ChartDays(series:List<Series>,nightSlots:Boolean=false) {
    private val noon=nightSlots || series.any { it.style==PlotStyle.DAY_BAR && it.points.firstOrNull()?.first?.hour==12 }
    private val offset=if(noon) 12L else 0L
    private fun date(t:LocalDateTime)=t.plusHours(offset).toLocalDate()
    private val dates=series.flatMap { s -> s.points.filterNot { it.first.toLocalDate() in s.absent }.map { date(it.first) } }.distinct().sorted()
    val first=dates.firstOrNull() ?: LocalDate.of(2000,1,1)
    val last=first.plusDays((dates.size-1).coerceAtLeast(0).toLong())
    private val index=dates.mapIndexed { i,d -> d to first.plusDays(i.toLong()) }.toMap()
    fun real(d:LocalDate)=dates.getOrNull((d.toEpochDay()-first.toEpochDay()).toInt()) ?: d
    fun real(t:LocalDateTime)=real(t.toLocalDate()).atTime(t.toLocalTime()).minusHours(offset)
    private fun slot(t:LocalDateTime)=index[date(t)]?.atTime(t.plusHours(offset).toLocalTime())
    fun series(s:Series)=s.copy(points=s.points.mapNotNull { (at,v) ->
        if(at.toLocalDate() in s.absent) null else slot(at)?.let { it to v }
    },absent=emptySet(),sleep=s.sleep?.let { map(it) })
    fun bands(b:List<Band>)=b.mapNotNull { v -> slot(v.at)?.let { v.copy(at=it) } }
    private fun <V> map(values:Map<LocalDate,V>,shift:Long=0)=values.entries.mapNotNull { (d,v) ->
        index[d.plusDays(shift)]?.let { it to v }
    }.toMap()
    fun track(t:DoseTrack)=t.copy(from=first,to=last,compact=true,
        values=map(t.values,if(t.alcohol) 1L else 0L),sleep=t.sleep?.let { map(it) },
        eventTimes=t.eventTimes?.mapNotNull(::slot),areas=t.areas.mapNotNull { (k,v) -> slot(k)?.let { it to v } }.toMap())
    fun ticks(a:Double,b:Double,n:Int):Pair<List<Double>,DateTimeFormatter> {
        val step=kotlin.math.ceil((b-a)/86400/n).toInt().coerceAtLeast(1)
        val f=DateTimeFormatter.ofPattern(if(dates.firstOrNull()?.year==dates.lastOrNull()?.year) "dd.MM." else "dd.MM.yy")
        return dates.indices.asSequence().map { first.plusDays(it.toLong()).atTime(12,0).sec() }
            .filter { it in a..b }.filterIndexed { i,_ -> i%step==0 }.toList() to f
    }
}
