package io.github.mr3sepz.gesundheit.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Rohwerte existieren nur während der Auswertung. Eine Nacht endet mittags am Folgetag. */
object WearO2 {
    private val header=listOf("Zeit","Sauerstoff Stufe","Pulsfrequenz","Bewegung","O2-Erinnerung","PR-Erinnerung")
    private val stamp=DateTimeFormatterBuilder().parseCaseInsensitive()
        .appendPattern("HH:mm:ss MMM d uuuu").toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT)
    private val display=DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss")
    private data class Sample(val time:LocalDateTime,val o:Int?,val pulse:Int?,val motion:Int?,val oxygenAlarm:Int?,val pulseAlarm:Int?)
    private fun night(time:LocalDateTime)=time.plusHours(12).toLocalDate()
    fun matches(t:Table)=t.headers.map { it.trim() }==header

    private fun parse(row:List<String>,line:Int):Sample {
        val error="WearO2 · ungültige Daten in Zeile $line"
        require(row.size==6) { error }
        fun number(i:Int,range:IntRange):Int? {
            val value=row[i]
            if(value=="--" || value.isBlank()) return null
            return value.toIntOrNull()?.takeIf { it in range } ?: throw IllegalArgumentException(error)
        }
        val time=runCatching { LocalDateTime.parse(row[0].replace(Regex(" +")," "),stamp) }
            .getOrElse { throw IllegalArgumentException(error) }
        return Sample(time,number(1,1..100),number(2,1..Int.MAX_VALUE),number(3,0..Int.MAX_VALUE),
            number(4,0..Int.MAX_VALUE),number(5,0..Int.MAX_VALUE))
    }

    /** Eine Zeile pro Nacht. Nur Ereignisdetails, keine Dateinamen oder Messreihen speichern. */
    fun read(t:Table):List<Entry> {
        require(matches(t)) { "Unbekannte WearO2-Spalten" }
        val nights=sortedMapOf<LocalDate,MutableMap<String,String>>()
        val segment=ArrayList<Sample>()
        var previous:LocalDateTime?=null
        fun flush() {
            detect(segment) { time,detail -> nights.getValue(night(time))[time.toString()]=detail }
            segment.clear()
        }
        t.rows.forEachIndexed { index,row ->
            val x=parse(row,index+t.firstLine)
            previous?.let {
                require(x.time>it) { "WearO2 · Zeitangaben müssen aufsteigend sein." }
                if(x.time!=it.plusSeconds(4)) flush()
            }
            previous=x.time
            if(x.o==null || x.pulse==null) flush() else {
                nights.getOrPut(night(x.time)) { sortedMapOf() }
                segment.add(x)
            }
        }
        flush()
        require(nights.isNotEmpty()) { "Keine gültigen WearO2-Messungen gefunden." }
        return nights.map { (date,details) ->
            Entry(type=T.WEAR,at=date.atStartOfDay(),v1=details.size.toDouble(),attrs=details,source="WearO2")
        }
    }

    private fun detect(rows:List<Sample>, emit:(LocalDateTime,String)->Unit) {
        // [Beginn - 60 s, Beginn) umfasst bei 4 s Abstand genau 15 Messungen.
        var start=15
        while(start<rows.size) {
            val history=rows.subList(start-15,start)
            val ref=history.map { it.o!! }.sorted()[7]
            val first=rows[start]
            if(first.o!!>93 && ref-first.o<2) { start++; continue }
            var end=start+1
            while(end<rows.size && rows[end].o!!<maxOf(94,ref-1)) end++
            if(end==rows.size) break // keine belegte Erholung
            val window=rows.subList(start,end+1)
            val low=window.minBy { it.o!! }
            val alarm=low.o!!<=91
            val near=alarm || (start until end).any { rows[it].o!!<=93 && rows[it+1].o!!<=93 }
            if(near) {
                val base=history.map { it.pulse!! }.sorted()[7]
                val peak=rows.subList(start,minOf(rows.size,end+6)).maxBy { it.pulse!! }
                val delta=peak.pulse!!-base
                if(100L*delta>=15L*base) {
                    val last=rows[end]
                    fun flag(values:List<Int?>)=when {
                        values.any { (it ?: 0)>0 } -> "Ja"
                        values.any { it==null } -> "Unvollständig"
                        else -> "Nein"
                    }
                    val details=listOf(
                        if(alarm) "Alarmniveau" else "Fast-Alarmniveau",
                        first.time.format(display)+" – "+last.time.format(display),
                        "Dauer · "+ChronoUnit.SECONDS.between(first.time,last.time)+" s",
                        "SpO₂ · $ref → ${low.o} % um ${low.time.format(display)}",
                        "Abfall · ${ref-low.o} Prozentpunkte",
                        "Puls · $base → ${peak.pulse}/min um ${peak.time.format(display)}",
                        "Pulsanstieg · "+fmt(100.0*delta/base,1)+" %",
                        "Max. Bewegung · "+(window.mapNotNull { it.motion }.maxOrNull()?.toString() ?: "–"),
                        "O₂-Alarm laut CSV · "+flag(window.map { it.oxygenAlarm }),
                        "Pulsalarm laut CSV · "+flag(window.map { it.pulseAlarm })
                    )
                    emit(first.time,details.joinToString("\n"))
                }
            }
            start=end+1
        }
    }

    /** Die Schlüssel der Ereignisdetails sind bereits seit 1.7 sekundengenaue lokale Zeitstempel. */
    fun eventTimes(entries: List<Entry>): List<LocalDateTime> = entries.filter { it.type == T.WEAR }
        .flatMap { e -> e.attrs.keys.mapNotNull { runCatching { LocalDateTime.parse(it) }.getOrNull() } }
        .distinct().sorted()

    /** Gleiche Nacht auch bei aufgeteilten Dateien nur einmal speichern. Beim Ersetzen nur die neu ausgewertete Nacht übernehmen. */
    fun changes(incoming:List<Entry>,existing:List<Entry>,replace:Boolean=false):List<Entry> {
        val known=existing.filter { it.type==T.WEAR }.associateBy { it.at }
        return incoming.mapNotNull { item ->
            val old=known[item.at] ?: return@mapNotNull item
            val merged=if(replace) item.attrs else old.attrs+item.attrs
            if(merged==old.attrs && old.v1==merged.size.toDouble()) null else old.copy(attrs=merged,v1=merged.size.toDouble())
        }
    }
}
