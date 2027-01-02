package io.github.mr3sepz.gesundheit.core

import io.github.mr3sepz.gesundheit.data.AppState
import java.time.*
import kotlin.math.pow

/** Hypothetical response, never a measured entry or an input to risk scoring. */
internal class GgtModel private constructor(val start:LocalDate,val lab:Entry?,val history:List<Double?>) {
    companion object {
        fun create(s:AppState,now:LocalDateTime):GgtModel? {
            if(!s.config.person.male) return null
            val start=AlcoholDay.dayAt(now).plusDays(1)
            val a=s.entries.filter { it.type==T.ALCOHOL && it.v1!=null && it.v1>=0 && it.v1.isFinite() }
                .sortedBy { it.at }.associate { it.at.toLocalDate() to it.v1 }
            val lab=s.entries.filter { it.type=="GGT" && it.at<=now && it.v1!=null && it.v1.isFinite() && it.v1>0 }.maxByOrNull { it.at }
            return GgtModel(start,lab,(90 downTo 1).map { a[start.minusDays(it.toLong())] })
        }
        fun load(days:List<Double?>,km:Double):Double {
            require(km.isFinite() && km>0)
            return days.takeLast(90).asReversed().mapIndexed { i,a ->
                if(a==null) 0.0 else a/(km+a)*2.0.pow(-i/26.0)
            }.sum()
        }
    }
    val ref=LabRange.decode(lab?.attrs?.get("ref"))?.takeIf { it.valid }
    val base=ref?.let { if(it.low!=null && it.high!=null) (it.low+it.high)/2 else null }
        ?.takeIf { it>=0 && it<(lab?.v1 ?: 0.0) }
    val windowStart=start.minusDays(history.size.toLong())
    fun from(day:LocalDate):GgtModel {
        require(day>=windowStart && day<start)
        return if(day==windowStart) this else GgtModel(start,lab,history.takeLast((start.toEpochDay()-day.toEpochDay()).toInt()))
    }
    val anchorDay=lab?.at?.toLocalDate()?.coerceIn(windowStart,start)
    val older=lab?.at?.toLocalDate()?.isBefore(windowStart)==true
    val known=history.filterNotNull()
    val mean=known.sum()/history.size
    fun series(plan:List<Double>,km:Double):List<Double> {
        require(plan.size==7 && plan.all { it.isFinite() && it>=0 })
        return (0..7).map { load(history+plan.take(it),km) }
    }
    data class Corridor(val low:List<Double>,val middle:List<Double>,val high:List<Double>)
    fun corridor(plan:List<Double>,km:Double,baseline:Double?):Corridor? {
        // Scenario factors, not clinical percentiles.
        val middle=simulation(plan,km,baseline,0.25) ?: return null
        return Corridor(simulation(plan,km,baseline,0.125) ?: return null,
            middle,simulation(plan,km,baseline,0.50) ?: return null)
    }
    // Values at noon boundaries, including the measured or assumed initial value.
    fun simulation(plan:List<Double>,km:Double,baseline:Double?,maximum:Double?):List<Double>? {
        val anchor=lab?.v1 ?: return null
        val day=anchorDay ?: return null
        if(baseline==null || !baseline.isFinite() || baseline<0 || baseline>anchor ||
            maximum==null || !maximum.isFinite() || maximum<=0) return null
        require(plan.size==7 && plan.all { it.isFinite() && it>=0 } && km.isFinite() && km>0)
        val decay=2.0.pow(-1.0/26)
        val offset=(day.toEpochDay()-windowStart.toEpochDay()).toInt()
        return (history.drop(offset)+plan).runningFold(anchor) { previous,amount ->
            val grams=amount ?: 0.0
            baseline+(previous-baseline)*decay+maximum*(grams/(km+grams))
        }.takeIf { it.all(Double::isFinite) }
    }
}
