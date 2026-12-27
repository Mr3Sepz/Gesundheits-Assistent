package io.github.mr3sepz.gesundheit.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

data class RiskPressure(
    val systolic:Double, val source:String, val days:List<LocalDate>,
    val measurements:List<Entry>, val outside:Boolean, val office:Boolean
) {
    val records get() = measurements.size
    val limited get() = !office || outside || days.size<10
}

internal fun usablePressure(e:Entry,rules:BpRules)=e.v1?.let { it in 20.0..300.0 }==true &&
    (e.v2==null || e.v2 in 20.0..300.0 && e.v2<e.v1!!) &&
    !(rules.skipFlagged && !e.attrs["flag"].isNullOrBlank())

/** Separate Quellen, gleiche Gewichte pro Tag. Fenster sind Auswahlhilfen, keine medizinischen Schwellen. */
internal fun estimatePressure(
    entries:Map<String,List<Entry>>, anchor:LocalDate, rules:BpRules,
    pinned:Entry?=null, historical:Boolean=false
):RiskPressure? {
    fun distance(d:LocalDate)=abs(ChronoUnit.DAYS.between(anchor,d))
    fun series(type:String)=entries[type].orEmpty().filter {
        val d=it.at.toLocalDate()
        distance(d)<=365 && usablePressure(it,rules)
    }
    val raw=series(T.PRESS)
    val office=raw.filter { it.attrs["cond"]=="DOCTOR" }
    val sleep=Sleep.Calendar(entries[T.SLEEP].orEmpty(),rules)
    val day=raw.filter { !sleep.classify(it.at).second &&
        it.attrs["cond"].orEmpty() in setOf("","AUTO","RECOMMENDED") }
    val dayLabel="Tagesmessungen"
    val sources=if(pinned!=null) listOf("Praxis (ausgewählt)" to listOf(pinned)) else listOf(
        "Praxis" to office, dayLabel to day,
        "Tagesdurchschnitt" to series(T.PRESS_DAY).filterNot { it.calculated },
        "24-Stunden-Mittel" to series(T.PRESS_24H).filterNot { it.calculated })
    val candidates=sources.mapIndexedNotNull { index,(label,list) ->
        if(list.isEmpty()) return@mapIndexedNotNull null
        val byDay=list.groupBy { it.at.toLocalDate() }
        val span=if(historical) 365 else listOf(30,90,180,365).first { n -> n==365 || byDay.keys.count { distance(it)<=n }>=10 }
        val days=byDay.keys.filter { distance(it)<=span }.sorted()
        val sys=days.map { d -> byDay.getValue(d).map { it.v1!! }.average() }.average()
        RiskPressure(sys,label,days,days.flatMap { byDay.getValue(it).sortedBy { e -> e.at } },
            days.any { distance(it)>90 },index==0)
    }
    // Beim Ausgangsbefund zählt das ganze Fenster, auch nach Beginn der Lipidsenkung.
    if(historical) return candidates.firstOrNull { it.source==dayLabel }
        ?: candidates.maxByOrNull { it.days.size }
    return candidates.firstOrNull { it.office && !it.limited }
        ?: candidates.firstOrNull { it.days.size>=10 && !it.outside }
        ?: candidates.firstOrNull { it.days.size>=10 }
        ?: candidates.maxByOrNull { it.days.size }
}
