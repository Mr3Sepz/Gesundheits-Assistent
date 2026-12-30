package io.github.mr3sepz.gesundheit.core

import java.time.LocalDate
import io.github.mr3sepz.gesundheit.data.*

internal fun String.medKey()=trim().lowercase()
internal fun Entry.singleDose()=type==T.MED && attrs["plan"].isNullOrBlank() &&
    attrs["status"] !in listOf(Med.SKIPPED,Med.SCHEDULED) && !attrs["name"].isNullOrBlank()

internal fun AppState.drugs():List<Pair<String,String>> =
    (plans.map { it.name.trim() to it.unit } + entries.filter { it.singleDose() }.map {
        it.attrs.getValue("name").trim() to it.attrs["unit"].orEmpty()
    }).distinctBy { it.first.medKey() to it.second }.sortedBy { it.first.medKey() }

internal fun AppState.drugTrack(key:Pair<String,String>,from:LocalDate,to:LocalDate):DoseTrack {
    val (name,unit)=key
    val known=plans.filter { it.name.medKey()==name.medKey() }
    val start=if(from==LocalDate.MIN) minOf(to,known.minOfOrNull { it.start.toLocalDate() } ?: to,
        entries.minOfOrNull { it.at.toLocalDate() } ?: to) else from
    val track=PlanView.track(known,name,unit,start,to)
    val values=track.values.toMutableMap()
    val events=track.events.toMutableSet()
    val unknown=mutableSetOf<LocalDate>()
    for(p in known.filter { it.unit==unit }) {
        if(p.dose<=0 || unit=="%" || unit.isBlank())
            Med.doses(p,start.atStartOfDay(),to.atTime(23,59,59)).forEach { events.add(it.at.toLocalDate()) }
    }
    for(e in entries) {
        if(e.type!=T.MED || e.attrs["name"].orEmpty().medKey()!=name.medKey() || e.attrs["unit"].orEmpty()!=unit) continue
        val day=e.at.toLocalDate()
        if(day !in start..to) continue
        val qty=(e.v1 ?: 0.0)*(e.v2 ?: 1.0)
        if(e.singleDose()) {
            events.add(day)
            if(qty<=0 || unit=="%" || unit.isBlank()) unknown.add(day)
            else values[day]=(values[day] ?: 0.0)+qty
        } else if(e.attrs["status"]==Med.SKIPPED && known.any { it.id.toString()==e.attrs["plan"] }) {
            values[day]?.let { values[day]=(it-qty).coerceAtLeast(0.0) }
        }
    }
    unknown.forEach { values.remove(it) }
    events.removeAll { values[it]==0.0 }
    return track.copy(values=values,events=events)
}

internal enum class EventMode(val label:String) { ALL("Alle"), WITH("Mit Event"), WITHOUT("Ohne Event") }
internal data class Comparison(val tracks:List<DoseTrack> = emptyList(),val mode:EventMode=EventMode.ALL) {
    val primary=tracks.firstOrNull()
    val filtered=mode!=EventMode.ALL && primary!=null
    val notice=if(!filtered) "" else "Hinweis: "+when {
        primary!!.alcohol -> "Alkoholfilter"
        primary.wear -> "O₂-Ereignisfilter"
        primary.sleep!=null -> "Schlafzeitfilter"
        else -> "Medikamentenfilter"
    }+" gesetzt"
    val printTracks get()=if(mode==EventMode.WITHOUT) emptyList() else tracks
    fun accepts(d:LocalDate):Boolean {
        if(!filtered) return true
        val t=primary!!
        val key=if(t.alcohol) d.minusDays(1) else d
        if((t.alcohol || t.wear) && key !in t.values) return false
        return (mode==EventMode.WITH)==tracks.any { key in it.events }
    }
}

internal fun alarmText(v:Int?)=when(v) { null -> "Unbekannt"; 0 -> "Aus"; else -> "$v %" }
internal fun alarmFraction(v:Int,lowest:Int):Float=if(v==0) 0f else .14f+.80f*(v-lowest)/(100-lowest)
