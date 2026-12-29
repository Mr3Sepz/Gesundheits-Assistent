package io.github.mr3sepz.gesundheit.core

import java.time.LocalDateTime
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import io.github.mr3sepz.gesundheit.core.WearO2.Grade

/** F2 keeps event summaries, no overnight sample arrays. Areas in percentage-point seconds. */
object Oxi {
    const val SOURCE="WearO2 F2"
    private const val RADIUS=15 // 60 s per side at WearO2's four-second cadence
    private val clock=DateTimeFormatter.ofPattern("HH:mm:ss")
    private data class Dip(val rows:List<WearO2.Sample>,val a:Int,val n:Int,val b:Int) {
        fun o(k:Int)=rows[k].o!!
    }

    // Direction changes are confirmed only after two points of recovery/drop.
    private fun collectDips(r:List<WearO2.Sample>,out:MutableList<Dip>) {
        if(r.isEmpty()) return
        var peak=0
        var start=0
        var bottom=-1
        fun o(k:Int)=r[k].o!!
        for(i in 1 until r.size) {
            if(bottom<0) {
                if(o(i)>=o(peak)) peak=i
                else if(o(peak)-o(i)>=2) { start=peak; bottom=i }
            } else {
                if(o(i)<o(bottom)) bottom=i
                if(o(i)-o(bottom)>=2) {
                    var end=i
                    while(end<r.lastIndex && o(end)<o(start) && o(end+1)>o(end)) end++
                    out.add(Dip(r,start,bottom,end))
                    bottom=-1
                    peak=i
                }
            }
        }
    }

    internal fun night(day:LocalDate, samples:List<WearO2.Sample>):Entry {
        val dips=mutableListOf<Dip>()
        var segment=ArrayList<WearO2.Sample>()
        fun flush() { collectDips(segment,dips); segment=ArrayList() }
        var previous:WearO2.Sample?=null
        for(x in samples) {
            val p=previous
            if(p!=null && p.time.plusSeconds(4)!=x.time) flush()
            if(x.o==null || x.o<40) { flush(); previous=null; continue }
            if(segment.isNotEmpty() && segment.last().o!!-x.o>=6) {
                flush()
                previous=null
                continue
            }
            segment.add(x)
            previous=x
        }
        flush()
        val mean=(-RADIUS..RADIUS).associateWith { offset ->
            dips.mapNotNull { it.rows.getOrNull(it.n+offset)?.o }.average()
        }
        // Nearest local maxima of the aligned mean, first point on a plateau.
        fun edge(dir:Int):Int {
            fun value(i:Int)=mean.getValue(i*dir)
            return (1 until RADIUS).firstOrNull {
                value(it)>value(it-1) && value(it)>=value(it+1)
            } ?: (1..RADIUS).filter { value(it).isFinite() }.maxByOrNull { value(it) } ?: 1
        }
        val left=edge(-1)
        val right=edge(1)
        val attrs=linkedMapOf<String,String>()
        for(d in dips) {
            val (r,a,n,b)=d
            val start=r[a].time
            val end=r[b].time
            val base=d.o(a)
            val lo=maxOf(a,n-left)
            val hi=minOf(b,n+right)
            fun deficit(i:Int)=(base-d.o(i)).coerceAtLeast(0)
            val area=(lo until hi).sumOf { 2.0*(deficit(it)+deficit(it+1)) }
            val before=(a-4..a).mapNotNull { r.getOrNull(it)?.pulse }.sorted()
            val peak=(maxOf(a+1,n-5)..minOf(r.lastIndex,n+2)).mapNotNull { r[it].pulse }.maxOrNull()
            val delta=if(before.size==5 && peak!=null) peak-before[2] else null
            val auto=when { delta==null -> Grade.UNKNOWN; delta>=6 -> Grade.HIGH; else -> Grade.NORMAL }
            val region=r.subList(a,b+1)
            val summary=buildString {
                appendLine("SpO₂ · $base → ${d.o(n)} % um ${r[n].time.format(clock)} · bis ${end.format(clock)}")
                appendLine(if(delta==null) "Puls nicht beurteilbar" else "Puls · ${before[2]} → $peak/min · Δ $delta/min")
                appendLine("Fläche · ${fmt(area/60,2)} %·min · Suchfenster −${left*4}/+${right*4} s")
                append("Max. Bewegung · "+(region.mapNotNull { it.motion }.maxOrNull() ?: "–"))
                if(region.any { it.oxygenAlarm!=null || it.pulseAlarm!=null }) {
                    fun flag(v:List<Int?>)=when { v.any { (it ?: 0)>0 } -> "Ja"; null in v -> "Unvollständig"; else -> "Nein" }
                    append("\nO₂-Alarm laut CSV · "+flag(region.map { it.oxygenAlarm }))
                    append("\nPulsalarm laut CSV · "+flag(region.map { it.pulseAlarm }))
                }
            }
            attrs[start.toString()]="F2|$auto||$auto|$end|$area\n\n$summary"
        }
        return Entry(type=T.WEAR,at=day.atStartOfDay(),v1=attrs.size.toDouble(),attrs=attrs,source=SOURCE).also { entry ->
            val noon=day.minusDays(1).atTime(12,0)
            entry.importOxygen=IntArray(samples.size) { i ->
                val s=samples[i]
                java.time.Duration.between(noon,s.time).seconds.toInt()*128+(s.o ?: 0)
            }
        }
    }
    fun rate(key:String,v:String,sleep:Entry,choice:Grade?):String {
        val h=v.substringBefore('\n').split('|').toMutableList()
        val outside=LocalDateTime.parse(key)<Sleep.begin(sleep) || LocalDateTime.parse(h[4])>Sleep.end(sleep)
        h[1]=if(outside) "OUT" else choice?.name ?: h[3]
        h[2]=choice?.name.orEmpty()
        val why=if(outside) "Außerhalb der Schlafzeit" else if(choice!=null) "Manuell · ${choice.label}" else ""
        return h.joinToString("|")+"\n"+why+"\n"+v.substringAfter('\n').substringAfter('\n')
    }
    fun area(v:String)=v.substringBefore('\n').substringAfterLast('|').toDouble()/60.0
    fun burden(e:Entry):Double? {
        if(e.source!=SOURCE || (e.v2 ?: 0.0)<=0) return null
        return e.attrs.values.filter { WearO2.grade(it)!=Grade.OUT }.sumOf(::area)/e.v2!!
    }
    fun bars(entries:List<Entry>)=entries.filter { it.source==SOURCE }.flatMap { e ->
        e.attrs.filterValues { WearO2.grade(it)!=Grade.OUT }.map { (k,v) -> LocalDateTime.parse(k) to area(v) }
    }.sortedBy { it.first }
}
