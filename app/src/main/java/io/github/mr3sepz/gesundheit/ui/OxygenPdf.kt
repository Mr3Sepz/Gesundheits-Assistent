package io.github.mr3sepz.gesundheit.ui

import android.graphics.*
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.graphics.toArgb
import io.github.mr3sepz.gesundheit.BuildConfig
import io.github.mr3sepz.gesundheit.core.*
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.*

internal object OxygenPdf:PdfLayout() {
    private fun Canvas.graph(values:List<NightResult>,m:OxygenScale,x:Float,y:Float,w:Float,h:Float,slots:Long,compact:Boolean) {
        text(m.title+"  ("+m.unit+")",x,y,10f,ink,true)
        val top=y+10
        val base=top+h
        val alarms=m==OxygenScale.HB && values.any { it.alarm!=null }
        val low=minOf(80,values.mapNotNull { it.alarm?.takeIf { a -> a>0 } }.minOrNull() ?: 80)
        val right=x+w-(if(alarms) 19f else 0f)
        val start=x+28
        val width=(right-start)/slots.toFloat()
        val limit=max(m.cuts.last(),values.mapNotNull { it.value(m) }.maxOrNull() ?: 0.0)*1.12
        fun py(v:Double)=base-(v/limit*h).toFloat()
        val mid=Paint.Align.CENTER
        val step=ceil(30f/width).toLong().coerceAtLeast(1)
        if(alarms) listOf(100,(100+low)/2,low,0).forEach {
            text(if(it==0) "Aus" else it.toString(),right+2,base-h*alarmFraction(it,low)+2,7f,muted)
        }
        val bars=pen(9f)
        for((i,r) in values.withIndex()) {
            val k=if(compact) i.toLong() else ChronoUnit.DAYS.between(values.first().day,r.day)
            val a=start+width*k.toFloat()
            val v=r.value(m) ?: continue
            bars.color=oxiColors[m.band(v)].toArgb()
            drawRect(a,py(v).coerceAtMost(base-.65f),a+width*.91f,base,bars)
            if(alarms) r.alarm?.let { z ->
                drawCircle(a+width/2,base-h*alarmFraction(z,low),3.7f,pen(8f,ink))
                drawCircle(a+width/2,base-h*alarmFraction(z,low),2.9f,pen(8f,Color.rgb(248,191,0)))
            }
            if(slots<=5) text(fmt(v,if(m==OxygenScale.T90) 3 else 1),a+width/2,base+22,7.6f,teal,true,mid)
        }
        drawLine(start,base,right,base,pen(8f,muted))
        text("0",start-4,base,8f,muted,align=Paint.Align.RIGHT)
        for(k in 0L until slots step step) {
            val d=if(compact) values[k.toInt()].day else values.first().day.plusDays(k)
            text(d.format(Exporter.d).take(5),(start+width*(k+.5f)).coerceAtMost(right-8),base+11,8f,muted,align=mid)
        }
        m.cuts.forEachIndexed { i,v ->
            val col=oxiColors[i+1].toArgb()
            val p=pen(8f,col).apply { strokeWidth=1.1f; pathEffect=DashPathEffect(floatArrayOf(4f,3f),0f) }
            drawLine(start,py(v),right,py(v),p)
            text(fmtShort(v),start-3,py(v)+3,8f,Color.rgb(Color.red(col)*2/3,Color.green(col)*2/3,Color.blue(col)*2/3),true,Paint.Align.RIGHT)
        }
    }

    // Keys in the original DoseTrack are the start dates of the noon-to-noon intervals.
    private fun Canvas.alcoholGraph(rows:List<NightResult>,alcohol:Map<LocalDate,Double>,x:Float,y:Float,w:Float,h:Float,slots:Long,compact:Boolean) {
        val blue=alcoholBlue.toArgb()
        val left=x+28
        val width=(w-28)/slots.toFloat()
        val base=y+10+h
        val positions=if(compact) rows.mapIndexed { i,r -> r.day to i.toLong() }.toMap() else emptyMap()
        val points=alcohol.mapNotNull { (start,grams) ->
            val end=start.plusDays(1)
            val k=if(compact) positions[end] ?: return@mapNotNull null else ChronoUnit.DAYS.between(rows.first().day,end)
            if(k in 0L until slots) k to grams else null
        }
        text("Alkohol (g/Tag)",x,y,9f,blue,true)
        if(points.isEmpty()) {
            text("Keine Angabe",left,base-h/2,8f,muted)
            return
        }
        val ceiling=ceil(points.maxOf { it.second }).coerceAtLeast(1.0)
        text(fmtShort(ceiling),left-4,y+13,8f,blue,align=Paint.Align.RIGHT)
        text("0",left-4,base,8f,blue,align=Paint.Align.RIGHT)
        drawLine(left,base,x+w,base,pen(7f,Color.LTGRAY))
        val paint=pen(8f,blue)
        for((k,g) in points) {
            val a=left+width*k.toFloat()
            val top=base-(g/ceiling*h).toFloat()
            if(g==0.0) drawRect(a,base-1.6f,a+width*.91f,base,paint)
            else drawRect(a,top.coerceAtMost(base-2),a+width*.91f,base,paint)
            if(slots<=5) text(fmtShort(g),a+width/2,base+11,8f,blue,true,Paint.Align.CENTER)
        }
    }

    private fun clock(seconds:Double,minutes:Boolean=false):String {
        val n=(seconds/(if(minutes) 60 else 1)).roundToInt()
        return "${n/60}:${(n%60).toString().padStart(2,'0')}"
    }
    fun overviewPage(c:Canvas,rows:List<NightResult>,scales:List<OxygenScale>,details:Boolean,links:MutableList<PdfLink>) {
        with(c) {
            if(details) explain(links,scales)
            else summary(rows,false,null,rows.size,false,scales)
        }
    }
    private fun Canvas.summary(rows:List<NightResult>,compact:Boolean,alcohol:Map<LocalDate,Double>?,measured:Int,more:Boolean,scales:List<OxygenScale> = OxygenScale.entries) {
        val n=rows.size
        val slots=if(compact) n.toLong() else ChronoUnit.DAYS.between(rows.first().day,rows.last().day)+1
        val long=slots>30 || scales.size<3
        val stats=rows.mapNotNull { it.stats }
        text("$measured Nächte   ·   Gültige Messzeit "+(if(stats.isEmpty()) "–" else clock(stats.sumOf { it.seconds.toDouble() },true)+" h:min")+"   ·   WearO2 alle 4 s",34f,98f,11f,teal,true)
        scales.forEachIndexed { i,m ->
            if(long) {
                if(alcohol==null && !more) graph(rows,m,34f,121f+109*i,526f,70f,slots,compact)
                else graph(rows,m,34f,119f+(if(more) 76 else 85)*i,526f,if(more) 44f else 52f,slots,compact)
            } else {
                val x=34f+i*178
                graph(rows,m,x,132f,168f,if(alcohol==null && !more) 178f else 104f,slots,compact)
                if(alcohol!=null) alcoholGraph(rows,alcohol,x,286f,168f,46f,slots,compact)
            }
        }
        if(alcohol!=null) {
            if(long) alcoholGraph(rows,alcohol,34f,376f,526f,39f,slots,compact)
            text("Alkohol bis 12 Uhr am Aufwachdatum (24 h)   ·   Blaue Linie = 0 g   ·   Lücke = keine Angabe",34f,if(long) 442f else 367f,9f,alcoholBlue.toArgb())
        }
        val origin=if(long) 456f else 381f
        text("Aufwachdatum  ·  "+(if(compact) "Tage ohne Messung ausgeblendet" else "Kalendertage")+"  ·  Gestrichelt = Farbschwellen",34f,origin,9f,muted)
        text("Statistik über alle Nächte",34f,origin+30,14f,ink,true)
        val xs=listOf(40f,224f,313f,392f,471f,550f)
        fun line(i:Int,cells:List<String>) {
            val y=origin+56+i*25f
            if(i%2==0) drawRect(34f,y-16,560f,y+8,pen(8f,if(i==0) ink else pale))
            cells.forEachIndexed { j,s -> text(s,xs[j],y,9.5f,if(i==0) Color.WHITE else ink,i==0 || j==0,if(j==0) Paint.Align.LEFT else Paint.Align.RIGHT) }
        }
        line(0,listOf("Kennzahl","Nächte","Mittelwert","Median","Minimum","Maximum"))
        fun row(i:Int,label:String,v:List<Double>,format:(Double)->String) {
            val a=v.sorted()
            val out=if(a.isEmpty()) List(4) { "–" } else listOf(a.average(),(a[a.size/2]+a[(a.size-1)/2])/2,a.first(),a.last()).map(format)
            line(i,listOf(label,a.size.toString())+out)
        }
        var lineNumber=0
        if(OxygenScale.HB in scales) row(++lineNumber,"HBₒₓᵢ (%·min/h)",rows.mapNotNull { it.hb }) { fmt(it,1) }
        if(OxygenScale.ODI in scales) row(++lineNumber,"ODI3 (/h)",stats.map { it.odi }) { fmt(it,1) }
        if(OxygenScale.T90 in scales) row(++lineNumber,"T90 (%)",stats.map { it.t90 }) { fmt(it,3) }
        if(OxygenScale.T90 in scales) row(++lineNumber,"T90 (min:s)",stats.map { it.low.toDouble() }) { clock(it) }
        row(++lineNumber,"Niedrigste SpO₂ (%)",stats.map { it.minimum.toDouble() }) { fmtShort(it) }
        row(++lineNumber,"Messdauer (h:min)",stats.map { it.seconds.toDouble() }) { clock(it,true) }
        paragraph("Jede Nacht zählt gleich viel. Der Median liegt in der Mitte der sortierten Werte. Fehlende Werte werden ausgelassen. Für neue Kennzahlen nach älterem Import oder geänderten Schlafzeiten ist ein erneuter CSV-Import nötig.",origin+236,9.5f)
        paragraph("Die Schlafzeiten stammen aus dem Tagebuch oder sind geschätzt. Wachphasen und Messpausen können das Ergebnis beeinflussen. Die App stellt keine Diagnose.",origin+284,9.5f)
    }

    private fun Canvas.explain(links:MutableList<PdfLink>,scales:List<OxygenScale> = OxygenScale.entries) {
        var y=paragraph(OxygenInfo.warning,93f,10f)+9f
        fun source(i:Int,x:Float,at:Float) {
            val (name,url)=OxygenInfo.links[i]
            val p=pen(8.7f,teal).apply { isUnderlineText=true }
            drawText(name,x,at,p)
            links.add(PdfLink(x,at,p.measureText(name),url))
        }
        val titles=listOf("Wie tief und wie lange sinkt die Sättigung?","Wie oft sinkt die Sättigung um mindestens 3 Punkte?","Wie lange liegt die Sättigung unter 90 %?")
        scales.forEach { m ->
            val i=m.ordinal
            text(m.title+"   ·   "+titles[i],38f,y,12f,ink,true)
            m.labels.forEachIndexed { j,label ->
                val x=38f+j*131f
                drawRect(x,y+8,x+125,y+12,pen(8f,oxiColors[j].toArgb()))
                text(label+" "+m.unit,x+62,y+24,8.5f,ink,true,Paint.Align.CENTER)
            }
            y=paragraph(OxygenInfo.advice[i],y+40,9.8f)+3
            y=paragraph(OxygenInfo.examples[i],y,8.8f,true)+2
            source(i,38f,y)
            if(i==1) source(6,330f,y)
            y+=22
        }
        text("So rechnet die App",38f,y,12f,teal,true)
        y+=16
        OxygenInfo.method.filterIndexed { i,_ -> i==0 || OxygenScale.entries[i-1] in scales }.forEach { y=paragraph(it,y,8.8f)+3 }
        if(OxygenScale.ODI in scales) source(3,38f,y)
        source(4,200f,y)
        if(OxygenScale.HB in scales) source(5,395f,y)
    }
    fun render(rows:List<NightResult>,from:LocalDate,to:LocalDate,compact:Boolean,alcohol:Map<LocalDate,Double>?=null,compare:Comparison=Comparison()):ByteArray {
        require(rows.isNotEmpty())
        val links=mutableListOf<PdfLink>()
        val bytes=ByteArrayOutputStream()
        val doc=PdfDocument()
        try {
            for(i in 1..2) {
                val page=doc.startPage(PdfDocument.PageInfo.Builder(595,842,i).create())
                try {
                    with(page.canvas) {
                        frame("WearO2",if(i==1) "Sauerstoff im Schlaf" else "Was die Werte bedeuten",from,to,i,compare.notice)
                        if(i==1) {
                            val calendar=if(compact || alcohol.isNullOrEmpty()) rows else {
                                val days=alcohol.keys.map { it.plusDays(1) }.filter { it in from..to }.toSet()
                                val measured=rows.map { it.day }.toSet()
                                (rows+(days-measured).map { NightResult(it,null,null) }).sortedBy { it.day }
                            }
                            summary(calendar,compact,alcohol,rows.size,compare.printTracks.any { !it.alcohol })
                            if(rows.any { it.alarm!=null }) text("Gelb: SpO₂-Alarm (%) · Aus = Grundlinie",560f,98f,8f,muted,align=Paint.Align.RIGHT)
                            val others=compare.printTracks.filterNot { it.alcohol }
                            if(others.isNotEmpty()) {
                                val first=rows.first().day
                                val count=if(compact) rows.size else ChronoUnit.DAYS.between(first,rows.last().day).toInt()+1
                                val dates=rows.map { it.day }
                                val pos=dates.mapIndexed { j,d -> if(compact) j else ChronoUnit.DAYS.between(first,d).toInt() }
                                val start=if(count>30) 350f else 274f
                                others.forEachIndexed { j,tr -> mini(tr,dates,pos,count,start+j*32,30f) }
                            }
                        } else explain(links)
                    }
                } finally { doc.finishPage(page) }
            }
            doc.writeTo(bytes)
        } finally { doc.close() }
        return PdfLink.annotate(bytes.toByteArray(),links)
    }
}
