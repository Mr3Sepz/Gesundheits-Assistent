package io.github.mr3sepz.gesundheit.ui

import android.graphics.*
import android.graphics.pdf.PdfDocument
import io.github.mr3sepz.gesundheit.core.*
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import kotlin.math.*

internal object LiverPdf:PdfLayout() {
    fun color(t:LiverTone)=when(t) {
        LiverTone.GREEN -> 0xff52b981.toInt()
        LiverTone.YELLOW -> 0xffefc34d.toInt()
        LiverTone.ORANGE -> 0xffe89036.toInt()
        LiverTone.RED -> 0xffde5657.toInt()
        LiverTone.LOW -> 0xffac8dda.toInt()
        LiverTone.GRAY -> 0xff929da9.toInt()
        LiverTone.BLUE -> 0xff4583c1.toInt()
    }
    private val tones=listOf(0xff1466be.toInt(),0xff8a4ab2.toInt(),0xff945022.toInt(),0xff007e7b.toInt())
    fun height(r:LiverReport)=327+39*r.tracks.size
    fun charts(c:Canvas,r:LiverReport,pick:LocalDate?=null)=with(c) {
        val days=r.days
        val width=456f/r.count
        val positions=days.zip(r.slots).toMap()
        fun x(d:LocalDate)=58f+width*(positions.getValue(d)+.5f)
        if(pick!=null) drawRect(20f,84f,574f,85f+height(r),pen(8f,Color.WHITE))
        fun plot(name:String,top:Float,keys:List<String>,base:Double,levels:List<Double>,bands:List<LiverTone>) {
            val series=keys.map { k -> r.data.series[k].orEmpty().mapNotNull { p ->
                (if(keys.size>1) p.percent else p.value)?.let { p to it }
            } }
            val high=if(keys.first()=="FLI") 100.0 else max(base,(series.flatten().maxOfOrNull { it.second } ?: 0.0)*1.06)
            val bottom=top+76f
            fun y(v:Double)=bottom-(v/high*58).toFloat()
            text(name,34f,top+9,10f,ink,true)
            if(keys.size>1) keys.forEachIndexed { i,k -> text("● $k",316f+58*i,top+9,9f,tones[i],true) }
            else text(if(keys[0]=="DR") "Orientierung · Befundtext beachten" else "0 bis 100 Punkte",526f,top+9,8f,muted,align=Paint.Align.RIGHT)
            val limits=listOf(0.0)+levels.filter { it<high }+high
            limits.zipWithNext().forEachIndexed { i,(lo,hi) ->
                drawRect(58f,y(hi),514f,y(lo),pen(8f,color(bands[i])).apply { alpha=45 })
            }
            val stroke=pen(8f,muted).apply { strokeWidth=.65f; pathEffect=DashPathEffect(floatArrayOf(3f,3f),0f) }
            var last=bottom+12
            for(v in limits) {
                val yy=y(v)
                stroke.color=if(v in levels) color(bands[levels.indexOf(v)+1]) else muted
                drawLine(58f,yy,514f,yy,stroke)
                if(last-yy>=9) {
                    text(fmtShort(v),54f,yy+3,8f,muted,align=Paint.Align.RIGHT)
                    last=yy
                }
            }
            if(pick!=null) drawLine(x(pick),top+17,x(pick),bottom,pen(8f,ink))
            if(series.all { it.isEmpty() }) text("Keine auswertbaren Werte",70f,bottom-22,9f,muted)
            series.forEachIndexed { i,line ->
                val p=pen(8f,if(keys.size>1) tones[i] else ink).apply { strokeWidth=1.35f }
                line.zipWithNext().forEach { (a,b) -> drawLine(x(a.first.day),y(a.second),x(b.first.day),y(b.second),p) }
                line.forEach { (point,v) ->
                    val px=x(point.day)
                    drawCircle(px,y(v),3.2f,p)
                    if(keys.size==1 || point.tone==LiverTone.LOW) drawCircle(px,y(v),2.4f,pen(8f,color(point.tone)))
                }
            }
        }
        plot("Enzyme · % der Laborobergrenze",88f,Liver.enzymes,210.0,listOf(100.0,200.0,500.0),listOf(LiverTone.GREEN,LiverTone.YELLOW,LiverTone.ORANGE,LiverTone.RED))
        plot("De-Ritis-Quotient · AST / ALT",182f,listOf("DR"),3.0,listOf(1.0,2.0),List(3){LiverTone.GRAY})
        plot("Fatty Liver Index",276f,listOf("FLI"),100.0,listOf(30.0,60.0),listOf(LiverTone.GREEN,LiverTone.YELLOW,LiverTone.RED))
        val dateY=370f
        var prev=-100f
        days.forEach { day ->
            val px=x(day)
            if(px-prev>=56 && (day==days.last() || x(days.last())-px>=56)) {
                text(day.format(Exporter.d),px,dateY,8f,muted,align=Paint.Align.CENTER)
                prev=px
            }
        }
        r.tracks.forEachIndexed { i,t ->
            val start=377f+39*i
            mini(t,days,r.slots,r.count,start,38f)
            if(r.useMean && days.size<=10) days.forEach { day ->
                text("${r.coverage[day]?.size ?: 0}/30",x(day),start+18,7f,ink,align=Paint.Align.CENTER)
            }
        }
        val note=when {
            r.useMean -> "30 Vortage · Mittel nur über dokumentierte Tage. "+r.span(days.last())
            r.tracks.any { it.alcohol } -> "Alkohol in g · 12 Uhr am Vortag bis 12 Uhr am Labortag. Lücke = keine Angabe."
            else -> "Messpunkte im Zeitverlauf · Enzyme ohne bekannte Obergrenze fehlen im oberen Diagramm."
        }
        text(note,34f,394f+39*r.tracks.size,8f,muted)
    }

    private fun Canvas.statistics(r:LiverReport) {
        val y=411f+39*r.tracks.size
        val rows=mutableListOf(listOf("Wert · Einheit","Stand","Aktuell","Vorwert","Median","Min.","Max.","Referenz"))
        for((k,name) in Liver.names) {
            val points=r.data.series[k] ?: continue
            val v=points.map { it.value }.sorted()
            val m=v.size/2
            val p=points.last()
            fun show(a:Double)=p.copy(value=a).shown
            val label=p.range?.let { it.label(MUnit("")).removePrefix(it.source).trim() } ?: when(k) {
                "FLI" -> "30 / 60"
                "DR" -> "1 / 2"
                "R" -> "2 / 5"
                else -> "–"
            }
            rows.add(listOf((if(k=="AP") "AP" else name)+" "+p.unit,p.day.format(Exporter.d),p.shown,
                points.dropLast(1).lastOrNull()?.shown ?: "–",show((v[m]+v[(v.size-1)/2])/2),show(v.first()),show(v.last()),label))
        }
        text("Auswertung je Kennzahl",34f,y,12f,ink,true)
        table(y+9,rows,min(21f,(752f-y)/rows.size),126f,setOf(2))
        paragraph("Referenz der jeweils letzten Messung bzw. Orientierungslinien der Indizes. Jede Zeile verwendet die verfügbaren Werte im Zeitraum. Fehlende Angaben zählen nicht als null.",770f,8f)
    }
    fun overviewDetails(c:Canvas,r:LiverReport,keys:Set<String>,links:MutableList<PdfLink>) {
        with(c) { details(r,links,keys) }
    }
    private fun Canvas.details(r:LiverReport,links:MutableList<PdfLink>,keys:Set<String> = Liver.names.keys) {
        var y=100f
        LiverInfo.topics.forEachIndexed { i,title ->
            if(i==0 && keys.none { it in Liver.labs } || i>0 && listOf("DR","FLI","R")[i-1] !in keys) return@forEachIndexed
            text(title,38f,y,12f,teal,true)
            y=paragraph(LiverInfo.explanation[i],y+15,9.5f)+2
            y=paragraph(LiverInfo.examples[i],y,8.7f,true)
            val (name,url)=LiverInfo.links[i]
            val p=pen(8.7f,teal).apply { isUnderlineText=true }
            drawText(name,38f,y,p)
            links.add(PdfLink(38f,y,p.measureText(name),url))
            y+=22
        }
        if("FLI" in keys) {
        text("Verwendete Werte und Berechnung",38f,y,12f,ink,true)
        y=paragraph(LiverInfo.method,y+15,9f)
        y=paragraph(LiverInfo.formula,y+3,9f)
        val f=r.data.latest("FLI")
        if(f!=null) {
            y=paragraph("FLI ${f.shown} am ${f.day.format(Exporter.d)} · "+f.inputs.joinToString("  /  "),y+5,9f)
        }
        r.data.issue()?.let { y=paragraph(it,y+3,9f) }
        }
        for(k in listOf("DR","R")) if(k in keys) r.data.latest(k)?.let {
            y=paragraph("${Liver.names[k]} ${it.shown} am ${it.day.format(Exporter.d)} · ${it.meaning}",y+4,9f)
        }
    }
    fun render(r:LiverReport,from:LocalDate,to:LocalDate):ByteArray {
        require(r.days.isNotEmpty())
        val doc=PdfDocument()
        val out=ByteArrayOutputStream()
        val links=mutableListOf<PdfLink>()
        try {
            for(i in 1..2) {
                val page=doc.startPage(PdfDocument.PageInfo.Builder(595,842,i).create())
                try {
                    with(page.canvas) {
                        frame("Leber & Galle",if(i==1) "Leber & Galle" else "Was die Werte bedeuten",from,to,i,
                            listOf("Orientierung · keine Diagnose",r.compare.notice,if(r.compact) "Nur Messtage" else "").filter { it.isNotBlank() }.joinToString(" · "))
                        if(i==1) { charts(this,r); statistics(r) } else details(r,links)
                    }
                } finally { doc.finishPage(page) }
            }
            doc.writeTo(out)
        } finally { doc.close() }
        return PdfLink.annotate(out.toByteArray(),links)
    }
}
