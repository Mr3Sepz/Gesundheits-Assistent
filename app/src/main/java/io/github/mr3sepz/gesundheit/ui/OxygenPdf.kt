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

internal object OxygenPdf {
    private val ink=Color.rgb(26,45,63)
    private val teal=Color.rgb(0,100,92)
    private val pale=Color.rgb(237,246,244)
    private val muted=Color.rgb(65,84,95)
    private fun pen(z:Float,color:Int=ink,bold:Boolean=false,italic:Boolean=false)=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize=z; this.color=color; isFakeBoldText=bold
        if(italic) textSkewX=-.22f
    }
    private fun Canvas.text(s:String,x:Float,y:Float,z:Float=10f,color:Int=ink,bold:Boolean=false,align:Paint.Align=Paint.Align.LEFT) {
        drawText(s,x,y,pen(z,color,bold).apply { textAlign=align })
    }
    private fun Canvas.paragraph(s:String,y:Float,z:Float,italic:Boolean=false):Float {
        val p=pen(z,if(italic) muted else ink,italic=italic)
        var at=y
        for(line in s.lines()) {
            var rest=line
            while(rest.isNotEmpty()) {
                var n=p.breakText(rest,true,518f,null).coerceAtLeast(1)
                if(n<rest.length) n=rest.lastIndexOf(' ',n).takeIf { it>0 } ?: n
                drawText(rest.substring(0,n),38f,at,p)
                at+=z*1.25f
                rest=rest.substring(n).trimStart()
            }
        }
        return at
    }
    private fun Canvas.graph(values:List<NightResult>,m:OxygenScale,x:Float,y:Float,w:Float,h:Float,slots:Long,compact:Boolean) {
        text(m.title+"  ("+m.unit+")",x,y,10f,ink,true)
        val top=y+10
        val base=top+h
        val right=x+w
        val start=x+28
        val width=(right-start)/slots.toFloat()
        val limit=max(m.cuts.last(),values.mapNotNull { it.value(m) }.maxOrNull() ?: 0.0)*1.12
        fun py(v:Double)=base-(v/limit*h).toFloat()
        val mid=Paint.Align.CENTER
        val step=ceil(30f/width).toLong().coerceAtLeast(1)
        val bars=pen(9f)
        for((i,r) in values.withIndex()) {
            val k=if(compact) i.toLong() else ChronoUnit.DAYS.between(values.first().day,r.day)
            val a=start+width*k.toFloat()
            val v=r.value(m) ?: continue
            bars.color=oxiColors[m.band(v)].toArgb()
            drawRect(a,py(v).coerceAtMost(base-.65f),a+width*.91f,base,bars)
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

    private fun clock(seconds:Double,minutes:Boolean=false):String {
        val n=(seconds/(if(minutes) 60 else 1)).roundToInt()
        return "${n/60}:${(n%60).toString().padStart(2,'0')}"
    }
    private fun Canvas.summary(rows:List<NightResult>,compact:Boolean) {
        val n=rows.size
        val slots=if(compact) n.toLong() else ChronoUnit.DAYS.between(rows.first().day,rows.last().day)+1
        val long=slots>30
        val stats=rows.mapNotNull { it.stats }
        text("$n Nächte   ·   Gültige Messzeit "+(if(stats.isEmpty()) "–" else clock(stats.sumOf { it.seconds.toDouble() },true)+" h:min")+"   ·   WearO2 alle 4 s",34f,98f,11f,teal,true)
        OxygenScale.entries.forEachIndexed { i,m ->
            if(long) graph(rows,m,34f,121f+109*i,526f,70f,slots,compact)
            else graph(rows,m,34f+i*178,132f,168f,178f,slots,compact)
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
        row(1,"HBₒₓᵢ (%·min/h)",rows.mapNotNull { it.hb }) { fmt(it,1) }
        row(2,"ODI3 (/h)",stats.map { it.odi }) { fmt(it,1) }
        row(3,"T90 (%)",stats.map { it.t90 }) { fmt(it,3) }
        row(4,"T90 (min:s)",stats.map { it.low.toDouble() }) { clock(it) }
        row(5,"Niedrigste SpO₂ (%)",stats.map { it.minimum.toDouble() }) { fmtShort(it) }
        row(6,"Messdauer (h:min)",stats.map { it.seconds.toDouble() }) { clock(it,true) }
        paragraph("Jede Nacht zählt gleich viel. Der Median liegt in der Mitte der sortierten Werte. Fehlende Werte werden ausgelassen. Für neue Kennzahlen nach älterem Import oder geänderten Schlafzeiten ist ein erneuter CSV-Import nötig.",origin+236,9.5f)
        paragraph("Die Schlafzeiten stammen aus dem Tagebuch oder sind geschätzt. Wachphasen und Messpausen können das Ergebnis beeinflussen. Die App stellt keine Diagnose.",origin+284,9.5f)
    }

    private fun Canvas.explain(links:MutableList<PdfLink>) {
        var y=paragraph(OxygenInfo.warning,93f,10f)+9f
        fun source(i:Int,x:Float,at:Float) {
            val (name,url)=OxygenInfo.links[i]
            val p=pen(8.7f,teal).apply { isUnderlineText=true }
            drawText(name,x,at,p)
            links.add(PdfLink(x,at,p.measureText(name),url))
        }
        val titles=listOf("Wie tief und wie lange sinkt die Sättigung?","Wie oft sinkt die Sättigung um mindestens 3 Punkte?","Wie lange liegt die Sättigung unter 90 %?")
        OxygenScale.entries.forEachIndexed { i,m ->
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
        OxygenInfo.method.forEach { y=paragraph(it,y,8.8f)+3 }
        source(3,38f,y); source(4,200f,y); source(5,395f,y)
    }
    fun render(rows:List<NightResult>,from:LocalDate,to:LocalDate,compact:Boolean):ByteArray {
        require(rows.isNotEmpty())
        val links=mutableListOf<PdfLink>()
        val bytes=ByteArrayOutputStream()
        val doc=PdfDocument()
        try {
            for(i in 1..2) {
                val page=doc.startPage(PdfDocument.PageInfo.Builder(595,842,i).create())
                try {
                    with(page.canvas) {
                        text("Gesundheits-Assistent (${BuildConfig.VERSION_NAME})   /   WearO2",34f,31f,10f,teal,true)
                        text(from.format(Exporter.d)+" – "+to.format(Exporter.d),560f,31f,10f,muted,align=Paint.Align.RIGHT)
                        text(if(i==1) "Sauerstoff im Schlaf" else "Was die Werte bedeuten",34f,64f,21f,ink,true)
                        if(i==1) summary(rows,compact) else explain(links)
                        drawLine(34f,793f,560f,793f,pen(8f,muted))
                        text("Erstellt am "+LocalDate.now().format(Exporter.d),34f,812f,9f,muted)
                        text("$i / 2",560f,812f,9f,muted,align=Paint.Align.RIGHT)
                    }
                } finally { doc.finishPage(page) }
            }
            doc.writeTo(bytes)
        } finally { doc.close() }
        return PdfLink.annotate(bytes.toByteArray(),links)
    }
}
