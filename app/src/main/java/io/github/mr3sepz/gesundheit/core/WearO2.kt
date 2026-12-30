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
    private val androidHeader=listOf("Zeit","Sauerstoff Stufe","Pulsfrequenz","Bewegung")
    private val appleHeader=androidHeader+listOf("O2-Erinnerung","PR-Erinnerung")
    private val androidStamp=DateTimeFormatter.ofPattern("HH:mm:ss dd/MM/uuuu",Locale.ROOT)
        .withResolverStyle(ResolverStyle.STRICT)
    private val appleStamp=DateTimeFormatterBuilder().parseCaseInsensitive()
        .appendPattern("HH:mm:ss MMM d uuuu").toFormatter(Locale.ENGLISH).withResolverStyle(ResolverStyle.STRICT)
    private val display=DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss")
    internal data class Sample(val time:LocalDateTime,val o:Int?,val pulse:Int?,val motion:Int?,val oxygenAlarm:Int?,val pulseAlarm:Int?)
    private fun night(time:LocalDateTime)=time.plusHours(12).toLocalDate()
    fun matches(t:Table)=t.headers.map { it.trim() }.let { it==appleHeader || it==androidHeader }

    private fun parse(row:List<String>,line:Int,hasReminders:Boolean):Sample {
        val error="WearO2 · ungültige Daten in Zeile $line"
        require(row.size==(if(hasReminders) appleHeader.size else androidHeader.size)) { error }
        fun number(i:Int,range:IntRange):Int? {
            val value=row[i]
            if(value=="--" || value=="- -" || value.isBlank()) return null
            return value.toIntOrNull()?.takeIf { it in range } ?: throw IllegalArgumentException(error)
        }
        val time=runCatching { LocalDateTime.parse(row[0].replace(Regex(" +")," "),if(hasReminders) appleStamp else androidStamp) }
            .getOrElse { throw IllegalArgumentException(error) }
        return Sample(time,number(1,1..100),number(2,1..Int.MAX_VALUE),number(3,0..Int.MAX_VALUE),
            if(hasReminders) number(4,0..Int.MAX_VALUE) else null,if(hasReminders) number(5,0..Int.MAX_VALUE) else null)
    }

    /** Eine Zeile pro Nacht. Nur Ereignisdetails, keine Dateinamen oder Messreihen speichern. */
    fun read(t:Table):List<Entry> = scan(t).first
    fun remove(e:Entry,key:String):Entry {
        val remaining=e.attrs-key
        return counted(e,remaining)
    }
    // Keep compact integer records per day; expand just one night at a time.
    class Batch {
        private val chunks=sortedMapOf<LocalDate,MutableList<IntArray>>()
        val conflicts=mutableListOf<String>()
        var duplicates=0
        private val seen=mutableSetOf<String>()
        fun add(t:Table) {
            require(matches(t)) { "Keine WearO2-Datei" }
            var prev:LocalDateTime?=null
            val rows=t.rows.mapIndexed { i,row ->
                val x=parse(row,i+t.firstLine,t.headers.size==6)
                require(prev==null || x.time>prev!!) { "Zeitangaben nicht aufsteigend" }
                prev=x.time
                x
            }
            require(rows.any { it.o!=null }) { "Keine Sauerstoffdaten" }
            val hash=java.security.MessageDigest.getInstance("SHA-256")
            val packed=rows.groupBy { night(it.time) }.mapValues { (day,list) ->
                val data=IntArray(list.size*6)
                val noon=day.minusDays(1).atTime(12,0)
                list.forEachIndexed { i,x ->
                    val j=i*6
                    data[j]=ChronoUnit.SECONDS.between(noon,x.time).toInt()
                    data[j+1]=x.o ?: -1
                    data[j+2]=x.pulse ?: -1
                    data[j+3]=x.motion ?: -1
                    data[j+4]=x.oxygenAlarm ?: -1
                    data[j+5]=x.pulseAlarm ?: -1
                }
                hash.update(day.toString().toByteArray())
                val bytes=java.nio.ByteBuffer.allocate(data.size*4)
                bytes.asIntBuffer().put(data)
                hash.update(bytes.array())
                data
            }
            if(!seen.add(java.util.Arrays.toString(hash.digest()))) { duplicates++; return }
            packed.forEach { (day,data) -> chunks.getOrPut(day) { mutableListOf() }.add(data) }
        }
        fun finish():Pair<List<Entry>,Map<LocalDate,Pair<LocalDateTime,LocalDateTime>>> {
            val bounds=mutableMapOf<LocalDate,Pair<LocalDateTime,LocalDateTime>>()
            val entries=mutableListOf<Entry>()
            for((day,blocks) in chunks) {
                val noon=day.minusDays(1).atTime(12,0)
                val values=sortedMapOf<Int,IntArray>()
                var conflict:Int?=null
                for(data in blocks) for(i in data.indices step 6) {
                    val v=values.getOrPut(data[i]) { IntArray(5) { -1 } }
                    for(j in v.indices) {
                        val x=data[i+j+1]
                        if(x<0) continue
                        if(v[j]>=0 && v[j]!=x) conflict=data[i]
                        v[j]=x
                    }
                }
                blocks.clear()
                values.keys.zipWithNext().firstOrNull { (a,b) -> b-a<4 }?.let { conflict=it.second }
                if(conflict!=null) {
                    conflicts.add("Nacht $day ausgelassen · widersprüchliche Werte am "+noon.plusSeconds(checkNotNull(conflict).toLong()).format(display))
                    continue
                }
                val samples=values.map { (sec,v) ->
                    fun get(j:Int)=v[j].takeIf { it>=0 }
                    Sample(noon.plusSeconds(sec.toLong()),get(0),get(1),get(2),get(3),get(4))
                }
                if(samples.none { (it.o ?: 0)>=40 }) { conflicts.add("$day · keine gültigen Messungen"); continue }
                bounds[day]=samples.first().time to samples.last().time
                entries.add(Oxi.night(day,samples))
            }
            chunks.clear()
            return entries to bounds
        }
    }

    fun scan(t:Table)=Batch().apply { add(t) }.finish().also {
        require(it.first.isNotEmpty()) { "Keine gültige WearO2-Messnacht." }
    }

    internal fun legacyScan(t:Table):Pair<List<Entry>,Map<LocalDate,Pair<LocalDateTime,LocalDateTime>>> {
        val bounds=mutableMapOf<LocalDate,Pair<LocalDateTime,LocalDateTime>>()
        require(matches(t)) { "Unbekannte WearO2-Spalten" }
        val hasReminders=t.headers.map { it.trim() }==appleHeader
        val nights=sortedMapOf<LocalDate,MutableMap<String,String>>()
        val segment=ArrayList<Sample>()
        var previous:LocalDateTime?=null
        fun flush() {
            detect(segment,hasReminders) { time,detail -> nights.getValue(night(time))[time.toString()]=detail }
            segment.clear()
        }
        t.rows.forEachIndexed { index,row ->
            val x=parse(row,index+t.firstLine,hasReminders)
            previous?.let {
                require(x.time>it) { "WearO2 · Zeitangaben müssen aufsteigend sein." }
                if(x.time!=it.plusSeconds(4)) flush()
            }
            previous=x.time
            val day=night(x.time)
            bounds[day]=(bounds[day]?.first ?: x.time) to x.time
            if(x.o==null || x.pulse==null) flush() else {
                nights.getOrPut(night(x.time)) { sortedMapOf() }
                segment.add(x)
            }
        }
        flush()
        require(nights.isNotEmpty()) { "Keine gültigen WearO2-Messungen gefunden." }
        return nights.map { (date,details) ->
            counted(Entry(type=T.WEAR,at=date.atStartOfDay(),source="WearO2 E1"),details)
        } to bounds
    }

    enum class Grade(val label:String) {
        HIGH("Mit Pulsbeteiligung"), NORMAL("Ohne Pulsbeteiligung"), OUT("Nicht gewertet"), UNKNOWN("Puls nicht beurteilbar"), OLD("Frühere Filterregel")
    }
    enum class Filter(val label:String) {
        COUNTED("Alle gewerteten"), HIGH("Mit Pulsbeteiligung"), NORMAL("Ohne Pulsbeteiligung"), OUT("Nicht gewertet"), ALL("Alle einschließlich nicht gewerteter");
        fun accepts(g:Grade)=when(this) {
            COUNTED -> g!=Grade.OUT
            ALL -> true
            else -> name==g.name
        }
    }

    private fun median(values:List<Int>):Double {
        val x=values.sorted()
        return (x[(x.size-1)/2]+x[x.size/2])/2.0
    }

    // Die vier Sekunden zwischen den Messpaaren sind in scan geprüft.
    private fun detect(rows:List<Sample>,hasReminders:Boolean,emit:(LocalDateTime,String)->Unit) {
        var i=0
        while(i<rows.size) {
            val ref=if(i>=30) median(rows.subList(i-30,i).map { it.o!! }) else null
            val relative=ref!=null && ref-rows[i].o!!>=2
            if(!relative && rows[i].o!!>=93) { i++; continue }
            val recovery=if(relative) ref!!-1 else 93.0
            var end=i+1
            while(end<rows.size && rows[end].o!!<recovery) end++
            val complete=end<rows.size
            val last=minOf(end,rows.lastIndex)
            val low=rows.subList(i,last+1).minOf { it.o!! }
            if(low<93 || (ref!=null && ref-low>=4 && complete)) {
                val first=maxOf(0,i-45)
                val data=rows.subList(first,minOf(rows.size,last+16))
                val clip=Clip(data,i-first,last-first,complete,hasReminders)
                val value=evaluate(clip,null,null)
                if(low<93 || grade(value)!=Grade.OUT) emit(rows[i].time,value)
            }
            i=end+1
        }
    }

    // E1: Kategorie, manuelle Wahl, Beginn/Ende im Ausschnitt, Erholung, Alarmspalten.
    // Die zweite Zeile enthält nur Messpaare des Ausschnitts, danach folgt der Anzeigetext.
    private data class Clip(val data:List<Sample>,val start:Int,val end:Int,val complete:Boolean,val alarms:Boolean)
    fun modern(value:String)=value.startsWith("E1|") || value.startsWith("F2|")
    fun grade(value:String):Grade=if(!modern(value)) Grade.OLD else Grade.valueOf(value.substringAfter('|').substringBefore('|'))
    fun manual(value:String):Grade?=if(!modern(value)) null else value.substringBefore('\n').split('|')[2].takeIf { it!="" }?.let { Grade.valueOf(it) }
    fun detail(value:String)=if(value.startsWith("F2|")) value.substringAfter('\n').trimStart() else if(modern(value)) value.substringAfter('\n').substringAfter('\n') else value

    private fun unpack(key:String,value:String):Clip {
        val h=value.substringBefore('\n').split('|')
        val start=h[3].toInt()
        val at=LocalDateTime.parse(key)
        val rows=value.substringAfter('\n').substringBefore('\n').split(';').mapIndexed { i,line ->
            val x=line.split(',').map { it.toIntOrNull() }
            Sample(at.plusSeconds((i-start)*4L),x[0],x[1],x[2],x[3],x[4])
        }
        return Clip(rows,start,h[4].toInt(),h[5]=="1",h[6]=="1")
    }

    private fun evaluate(clip:Clip,sleep:Entry?,choice:Grade?):String {
        val (rows,i,j,complete,alarms)=clip
        val window=rows.subList(i,j+1)
        val at=rows[i].time
        val end=rows[j].time
        val duration=(j-i)*4
        val nadir=i+window.indices.minBy { window[it].o!! }
        val low=rows[nadir].o!!
        val ref=if(i>=30) median(rows.subList(i-30,i).map { it.o!! }) else null
        // Bei 4 s Abtastung fallen -88, -84, ... -32 s in das Intervall [-90,-30].
        val base=if(i>=22) median(rows.subList(i-22,i-7).map { it.pulse!! }) else null
        val peak=rows.subList(maxOf(0,nadir-5),minOf(rows.size,nadir+3)).maxBy { it.pulse!! }
        val rise=base?.let { 100*(peak.pulse!!-it)/it }
        val reasons=mutableListOf<String>()
        if(ref==null) reasons+="Weniger als 120 s zusammenhängender Vorlauf"
        else if(ref-low<4) reasons+="Abfall unter 4 Prozentpunkten"
        if(!complete) reasons+="Erholung vor Messlücke oder Aufnahmeende nicht belegt"
        if(duration<24) reasons+="Zu kurz ($duration statt mindestens 24 s)"
        if(base==null) reasons+="Pulsreferenz fehlt"
        else if(100*peak.pulse!!.toDouble()<115*base) reasons+="Pulsanstieg unter 15 %"
        val outside=sleep!=null && (at<Sleep.begin(sleep) || end>Sleep.end(sleep))
        if(outside) reasons+="Außerhalb der Schlafzeit"
        val score=listOf(low<=91,duration>=40,base!=null && 100*peak.pulse!!.toDouble()>=125*base).count { it }
        val auto=when {
            reasons.isNotEmpty() -> Grade.OUT
            score>=2 -> Grade.HIGH
            else -> Grade.NORMAL
        }
        val result=if(outside) Grade.OUT else choice ?: auto
        fun flag(values:List<Int?>)=when {
            !alarms -> "Nicht verfügbar"
            values.any { (it ?: 0)>0 } -> "Ja"
            values.any { it==null } -> "Unvollständig"
            else -> "Nein"
        }
        return buildString {
            appendLine("E1|${result.name}|${choice?.name.orEmpty()}|$i|$j|${if(complete) 1 else 0}|${if(alarms) 1 else 0}")
            appendLine(rows.joinToString(";") { r ->
                listOf(r.o,r.pulse,r.motion,r.oxygenAlarm,r.pulseAlarm).joinToString(",") { it?.toString().orEmpty() }
            })
            appendLine(at.format(display)+" – "+end.format(display)+" · $duration s")
            appendLine("SpO₂ · "+(ref?.let { fmtShort(it)+" → " } ?: "")+"$low % um "+rows[nadir].time.format(display))
            appendLine("Puls · "+(base?.let { fmtShort(it)+" → " } ?: "")+"${peak.pulse}/min um "+peak.time.format(display))
            if(rise!=null) appendLine("Pulsanstieg · "+fmt(rise,1)+" %")
            appendLine("Zusatzkriterien · $score von 3")
            if(choice!=null) appendLine("Manuell · ${choice.label} · Automatisch · ${auto.label}")
            if(reasons.isNotEmpty()) appendLine(reasons.joinToString("\n"))
            appendLine("Max. Bewegung · "+(window.mapNotNull { it.motion }.maxOrNull()?.toString() ?: "–"))
            appendLine("O₂-Alarm laut CSV · "+flag(window.map { it.oxygenAlarm }))
            append("Pulsalarm laut CSV · "+flag(window.map { it.pulseAlarm }))
        }
    }

    private fun counted(e:Entry,attrs:Map<String,String>)=e.copy(attrs=attrs,v1=attrs.values.count { grade(it)!=Grade.OUT }.toDouble())

    fun reassess(e:Entry,sleep:Entry,key:String?=null,choice:Grade?=null):Entry {
        if(e.source==Oxi.SOURCE) return counted(e.copy(v2=sleep.v1),e.attrs.mapValues { (k,v) ->
            Oxi.rate(k,v,sleep,if(k==key) choice else manual(v))
        })
        if(e.attrs.values.none(::modern)) return e
        return counted(e,e.attrs.mapValues { (k,v) ->
            if(!modern(v)) v else evaluate(unpack(k,v),sleep,if(k==key) choice else manual(v))
        })
    }

    fun prepare(e:Entry,sleep:Entry,prior:Entry?):Entry {
        if(e.source==Oxi.SOURCE) return counted(e.copy(v2=sleep.v1),e.attrs.mapValues { (k,v) ->
            val old=prior?.attrs?.get(k)
            val chosen=old?.let(::manual)?.takeIf { old.startsWith("F2|") || it==Grade.OUT }
            Oxi.rate(k,v,sleep,chosen)
        })
        val updated=reassess(e,sleep)
        return counted(updated,updated.attrs.mapValues { (k,v) ->
            val choice=prior?.attrs?.get(k)?.let(::manual)
            if(choice==null || !modern(v)) v else evaluate(unpack(k,v),sleep,choice)
        })
    }

    fun select(e:Entry,filter:Filter):Entry {
        if(e.type!=T.WEAR || filter==Filter.ALL) return e
        if(e.source!=Oxi.SOURCE && e.source!="WearO2 E1" && filter in listOf(Filter.HIGH,Filter.NORMAL)) return e.copy(v1=0.0,attrs=emptyMap())
        val kept=e.attrs.filterValues { filter.accepts(grade(it)) }
        if(filter==Filter.COUNTED) return e.copy(attrs=kept)
        return e.copy(attrs=kept,v1=kept.size.toDouble())
    }
    fun eventTimes(entries:List<Entry>,filter:Filter=Filter.COUNTED):List<LocalDateTime> = entries.filter { it.type==T.WEAR }
        .flatMap { e -> select(e,filter).attrs.keys.mapNotNull { runCatching { LocalDateTime.parse(it) }.getOrNull() } }
        .distinct().sorted()

    fun changes(incoming:List<Entry>,existing:List<Entry>,replace:Boolean=false):List<Entry> {
        val known=existing.filter { it.type==T.WEAR }.associateBy { it.at }
        return incoming.mapNotNull { item ->
            val old=known[item.at] ?: return@mapNotNull item
            val merged=if(replace) item.attrs else old.attrs+item.attrs.mapValues { (at,value) ->
                val prior=old.attrs[at]
                if(prior!=null && detail(value).contains("O₂-Alarm laut CSV · Nicht verfügbar") &&
                    detail(prior).substringBefore("\nO₂-Alarm laut CSV")==detail(value).substringBefore("\nO₂-Alarm laut CSV")) prior else value
            }
            val result=counted(old.copy(source=item.source,v2=item.v2,v3=if(replace) item.v3 else old.v3),merged)
            result.takeIf { it!=old }
        }
    }
}
