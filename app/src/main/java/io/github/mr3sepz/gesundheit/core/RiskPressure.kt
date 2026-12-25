package io.github.mr3sepz.gesundheit.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** Ein reiner Anzeigewert. Die Schätzung wird nie ins Tagebuch geschrieben. */
data class RiskPressure(
    val systolic:Double, val source:String, val days:List<LocalDate>,
    val records:Int, val outside:Boolean, val later:Boolean
)

/** Ein Tagesmittel pro Messtag. Keine Doppelzählung der daraus berechneten Einträge. */
internal fun estimatePressure(
    entries:Map<String,List<Entry>>, anchor:LocalDate, before:LocalDate?, rules:BpRules
):RiskPressure? {
    fun usable(e:Entry)=e.v1?.let { it in 20.0..300.0 }==true &&
        (e.v2==null || e.v2 in 20.0..300.0 && e.v2<e.v1!!) &&
        !(rules.skipFlagged && !e.attrs["flag"].isNullOrBlank())
    fun series(type:String)=entries[type].orEmpty().filter(::usable)
    val raw=series(T.PRESS)
    val day=raw.filter { !rules.isNight(it.at.toLocalTime()) &&
        it.attrs["cond"].orEmpty() in setOf("","AUTO","RECOMMENDED") }
    val office=raw.filter { it.attrs["cond"]=="DOCTOR" }
    val means=series(T.PRESS_DAY).filterNot { it.calculated }
    val full=series(T.PRESS_24H).filterNot { it.calculated }
    fun distance(d:LocalDate)=abs(ChronoUnit.DAYS.between(anchor,d))
    // Erst zeitnah, dann andere Daten vor Behandlungsbeginn, zuletzt ein getrenntes Szenario.
    fun period(d:LocalDate)=when {
        before!=null && d>=before -> 2
        distance(d)>90 -> 1
        else -> 0
    }
    val sources=listOf("Praxis" to office,"Tagesmessungen" to day,
        "Tagesdurchschnitt" to means,"24-Stunden-Mittel" to full)
    for(bucket in 0..2) {
        val candidates=sources.mapNotNull { (label,list) ->
            val days=list.filter { period(it.at.toLocalDate())==bucket }
                .groupBy { it.at.toLocalDate() }
            val nearest=days.keys.minByOrNull(::distance) ?: return@mapNotNull null
            Triple(label,days,nearest)
        }
        // Außerhalb des Fensters zählt vor allem die Nähe zum Laborbefund.
        val best=if(bucket==0) candidates.firstOrNull() else candidates.minByOrNull { distance(it.third) }
        if(best==null) continue
        val (label,byDay,nearest)=best
        val days=byDay.keys.filter { abs(ChronoUnit.DAYS.between(it,nearest))<=90 }
            .sortedBy(::distance).take(7).sorted()
        val sys=days.map { d -> byDay.getValue(d).map { it.v1!! }.average() }.average()
        return RiskPressure(sys,label,days,days.sumOf { byDay.getValue(it).size },
            days.any { distance(it)>90 },bucket==2)
    }
    return null
}
