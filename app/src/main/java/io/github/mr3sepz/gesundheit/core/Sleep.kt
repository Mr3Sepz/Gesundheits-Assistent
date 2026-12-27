package io.github.mr3sepz.gesundheit.core

import java.time.*

object Sleep {
    const val DEFAULT="Voreinstellung"
    const val WEAR="Oxymeter"
    const val MANUAL="Manuell"
    const val WARNING="Achtung: Enthält Werte aus Voreinstellungen."
    fun index(entries:List<Entry>)=entries.filter { it.type==T.SLEEP }.associateBy { it.at.toLocalDate() }
    fun begin(e:Entry)=LocalDateTime.parse(e.attrs.getValue("start"))
    fun end(e:Entry)=LocalDateTime.parse(e.attrs.getValue("end"))
    fun detail(e:Entry)=begin(e).format(Exporter.dt)+" – "+end(e).format(Exporter.dt)+" · "+e.source
    fun make(day:LocalDate,a:LocalTime,b:LocalTime,source:String,old:Entry?=null):Entry {
        require(a!=b) { "Beginn und Ende müssen verschieden sein." }
        val start=(if(a>b) day.minusDays(1) else day).atTime(a)
        val end=day.atTime(b)
        return (old ?: Entry(type=T.SLEEP,at=end)).copy(at=end,source=source,
            v1=Duration.between(start,end).seconds/3600.0,
            attrs=old?.attrs.orEmpty()+mapOf("start" to start.toString(),"end" to end.toString()))
    }
    fun preset(day:LocalDate,r:BpRules)=make(day,r.nightStart,r.dayStart,DEFAULT)
    fun recorded(first:LocalDateTime,last:LocalDateTime,r:BpRules,old:Entry?=null):Entry? {
        if(old?.source==MANUAL) return old
        val a=first.plusMinutes(r.delay.toLong())
        val b=last.minusMinutes(r.early.toLong())
        if(a>=b || Duration.between(a,b).toMinutes()>=1440) return null
        return make(b.toLocalDate(),a.toLocalTime(),b.toLocalTime(),WEAR,old).let {
            it.copy(attrs=it.attrs+mapOf("first" to first.toString(),"last" to last.toString()))
        }
    }
    fun adjust(e:Entry,r:BpRules):Entry {
        if(e.source!=WEAR) return e
        return recorded(LocalDateTime.parse(e.attrs.getValue("first")),LocalDateTime.parse(e.attrs.getValue("last")),r,e)
            ?.takeIf { it.at.toLocalDate()==e.at.toLocalDate() } ?: e
    }
    fun missing(incoming:List<Entry>,existing:List<Entry>,r:BpRules):List<Entry> {
        val known=index(existing)
        return incoming.filter { !it.calculated && (it.type in T.PRESSURES || it.type==T.WEAR) }
            .map { e ->
                val d=e.at.toLocalDate()
                if(e.type==T.PRESS && e.at.toLocalTime()>=LocalTime.NOON &&
                    e.at>=begin(known[d.plusDays(1)] ?: preset(d.plusDays(1),r))) d.plusDays(1) else d
            }.distinct().sorted().filterNot { it in known }.map { preset(it,r) }
    }
    // Der Wachabschnitt gehört zum Morgen seines Beginns, die folgende Nacht zum nächsten Morgen.
    class Calendar(entries:List<Entry>,val rules:BpRules) {
        private val nights=index(entries).toMutableMap()
        fun night(d:LocalDate)=nights.getOrPut(d) { preset(d,rules) }
        fun classify(t:LocalDateTime):Pair<LocalDate,Boolean> {
            val d=t.toLocalDate()
            val today=night(d)
            if(t<end(today)) return if(t>=begin(today)) d to true else d.minusDays(1) to false
            val next=d.plusDays(1)
            return if(t>=begin(night(next))) next to true else d to false
        }
    }
}
