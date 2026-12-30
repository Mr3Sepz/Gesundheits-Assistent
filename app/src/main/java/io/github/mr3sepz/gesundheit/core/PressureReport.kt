package io.github.mr3sepz.gesundheit.core

import io.github.mr3sepz.gesundheit.data.*
import java.time.*

internal val bpTypes=listOf(T.PRESS_DAY,T.PRESS_NIGHT,T.PRESS_24H)
internal fun phase(id:String)=when(id) { T.PRESS_DAY->"Wachphase"; T.PRESS_NIGHT->"Schlafphase"; else->"24 Stunden" }
internal fun bounds(id:String)=when(id) {
    T.PRESS_DAY -> listOf(120,70,135,85)
    T.PRESS_NIGHT -> listOf(110,60,120,70)
    else -> listOf(115,65,130,80)
}
internal fun Config.bpTarget(id:String,d:LocalDate):List<Int> {
    pressureLimits[id]?.split("/")?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size==2 }?.let { return it }
    return if(id==T.PRESS_DAY && (person.age(d) ?: 0)>=80) listOf(145,85) else bounds(id).takeLast(2)
}
internal fun Person.pulseBand(id:String,d:LocalDate):Pair<Double,Double>? {
    val a=age(d) ?: return null
    if(a !in 18..65) return null
    if(id==T.PRESS_24H) {
        // MICS supplementary table 2, percentiles 5 and 95.
        val i=((a-20)/5).coerceIn(0,8)
        return if(male) listOf(59.9,60.6,61.6,59.6,60.4,60.0,59.7,58.1,59.8)[i] to
            listOf(89.5,85.4,86.9,88.7,86.9,87.3,87.3,87.4,86.5)[i]
        else listOf(66.8,64.5,65.3,64.4,63.9,64.3,62.5,65.7,65.0)[i] to
            listOf(92.5,91.7,90.4,87.2,89.9,90.1,89.8,88.4,84.8)[i]
    }
    if(a<50) return null
    return when(id) {
        T.PRESS_DAY -> if(male) 60.0 to 96.0 else 65.0 to 97.0
        T.PRESS_NIGHT -> (if(male) 48.0 else 51.0) to 83.0
        else -> null
    }
}
internal const val pulseCaution="Bestimmte Blutdruckmittel wie Betablocker (z. B. Nebivolol) können den Puls senken."
internal fun AppState.pulseHint(days:Set<LocalDate>,night:Boolean=false):Boolean {
    if(days.isEmpty()) return false
    return drugs().any { key ->
        "Blutdruck" in config.assigned[key.first.medKey()].orEmpty() &&
            (if(night) nightDrugTrack(key,days.min(),days.max()) else drugTrack(key,days.min(),days.max())).events.any { it in days }
    }
}
internal fun dipping(wake:Double,sleep:Double)=100*(wake-sleep)/wake
internal fun dipGroup(x:Double)=when {x<0->3;x<10->2;x<=20->1;else->0}
internal val dipNames=listOf("Extreme Dipper","Dipper","Non-Dipper","Reverse Dipper")
internal val classes=listOf("Nicht erhöht","Erhöht","Hypertoniebereich")
internal class PressureReport(val id:String,val state:AppState,items:List<Entry>) {
    val rows=items.filter { it.type==id && it.v1!=null && it.v2!=null }.sortedBy { it.at }
    val dates=rows.map { Pressure.avgDay(it) }
    val avg=Pressure.mean(rows)!!
    val levels=bounds(id)
    val target=state.config.bpTarget(id,dates.last())
    val limits=levels.takeLast(2)
    val wake=state.entries.filter { it.type==T.PRESS_DAY }.associateBy { Pressure.avgDay(it) }
    val pairs=if(id==T.PRESS_NIGHT) rows.mapNotNull { e ->
        val w=wake[Pressure.avgDay(e).minusDays(1)] ?: return@mapNotNull null
        if((w.v1 ?: 0.0)<=0 || (w.v2 ?: 0.0)<=0) null else
            Triple(e,dipping(w.v1!!,e.v1!!),dipping(w.v2!!,e.v2!!))
    } else emptyList()
    fun group(z:Double,i:Int)=when { z<levels[i]->0; z<limits[i]->1;else->2 }
    val grade=if(id!=T.PRESS_NIGHT) maxOf(group(avg.sys,0),group(avg.dia,1)) else if(pairs.isEmpty()) null else
        (if(pairs.map { it.first.v1!! }.average()>=120) 2 else 0)+(if(pairs.map { it.second }.average()<=10) 1 else 0)
    val classification=if(id==T.PRESS_NIGHT) grade?.let { "Gruppe "+"ABCD"[it]+" · experimentell" } ?: "Kein vollständiges Paar" else classes[grade!!]
    val goalLabel=(if(id in state.config.pressureLimits) "Indiv." else "Auto")+" < "+target.joinToString("/")+" mmHg"
    fun difference(i:Int):String {
        val x=(if(i==0) avg.sys else avg.dia)-target[i]
        return (if(x>0) "+" else "")+fmt(x,1)
    }
    val info=when(id) {
        T.PRESS_NIGHT -> "Ab 120 systolisch oder 70 diastolisch liegt das Schlafmittel im Hypertoniebereich. Erhöhter Nachtblutdruck ist mit mehr Herz-Kreislauf-Erkrankungen verbunden. Berechnete Nächte folgen der gespeicherten Schlafzeit und dem Aufwachdatum. Dipping = 100 × (Wachmittel des Vortags − Schlafmittel) / Wachmittel. Meist sinkt der Druck um 10–20 %. Auch bei niedrigem Druck kann der Abfall gering sein. Ein Anstieg ergibt negative Werte. Die Ampel überträgt den Studienvergleich auf mehrere Nächte, keine individuelle Risikoprognose. De la Sierra et al. 2024, Tabellen 4 und 5."
        T.PRESS_DAY -> "Ab 135 systolisch oder 85 diastolisch liegt der Wachmittelwert im Hypertoniebereich. Automatisches Ziel nach NICE NG136, 1.4.22, ab 80 Jahren unter 145/85. Die Diagnosegrenze bleibt gleich."
        else -> "Ab 130 systolisch oder 80 diastolisch liegt das 24-Stunden-Mittel im Hypertoniebereich. Die App verbindet die Wachphase mit der folgenden Nacht."
    }+" Grenzwerte der ambulanten Messung nach ESC 2024, Tabelle 5. Ohne ärztliche Vorgabe dienen sie nachts und über 24 Stunden zur Orientierung."
}

internal val nightGroups=listOf(
    listOf("A","unter 120","> 10 %","Referenz"),
    listOf("B","unter 120","≤ 10 %","+13 %"),
    listOf("C","ab 120","> 10 %","+38 %"),
    listOf("D","ab 120","≤ 10 %","+56 %"))
