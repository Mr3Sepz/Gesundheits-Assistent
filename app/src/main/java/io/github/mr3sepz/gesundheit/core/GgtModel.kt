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
            val lab=s.entries.filter { it.type=="GGT" && it.at<=now && it.v1!=null && it.v1>0 }.maxByOrNull { it.at }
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
    val known=history.filterNotNull()
    val mean=known.takeIf { it.isNotEmpty() }?.average()
    fun series(plan:List<Double>,km:Double):List<Double> {
        require(plan.size==7 && plan.all { it.isFinite() && it>=0 })
        return (0..7).map { load(history+plan.take(it),km) }
    }
    fun estimate(base:Double?,initial:Double,value:Double):Double? {
        val anchor=lab?.v1 ?: return null
        if(base==null || !base.isFinite() || base<0 || base>=anchor || initial<=0 || known.size!=90) return null
        return (base+(anchor-base)*value/initial).takeIf { it.isFinite() }
    }
}
