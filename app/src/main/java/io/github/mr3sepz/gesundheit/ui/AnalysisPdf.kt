package io.github.mr3sepz.gesundheit.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.compose.ui.graphics.toArgb
import io.github.mr3sepz.gesundheit.core.*
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.*

/** A4 in PostScript-Punkten. Identische Schriftmessung für Umbruch und Ausgabe. */
internal object AnalysisPdf:PdfLayout() {
    private const val TOP=81f
    private const val HEIGHT=702f

    private val green=Color.rgb(19,108,71)
    private val grid=Color.rgb(216,225,230)
    private fun chartPen(size:Float=10f,color:Int=ink,bold:Boolean=false)=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize=size; this.color=color; isFakeBoldText=bold
    }
    private fun wrap(text:String,p:Paint,width:Float=524f)=buildList<String> {
        for(line in text.lines()) {
            var i=0
            if(line.isEmpty()) add("")
            while(i<line.length) {
                var j=i+p.breakText(line,i,line.length,true,width,null).coerceAtLeast(1)
                if(j<line.length) line.lastIndexOf(' ',j).takeIf { it>i }?.let { j=it }
                add(line.substring(i,j))
                i=j
                while(i<line.length && line[i]==' ') i++
            }
        }
    }
    private data class Row(val text:String,val paint:Paint,val dot:Int?=null) {
        val height=ceil(paint.fontSpacing)+3f
    }
    private data class Block(val chart:PrintChart,val rows:List<Row>) {
        val textHeight=rows.sumOf { it.height.toDouble() }.toFloat()
        val minimum=textHeight+if(chart.track==null) 184f else 266f+chart.extras.size*90f
    }
    private fun Series.printColor():Int {
        val c=color.toArgb()
        val factor=min(1.0,137.0/max(1.0,Color.red(c)*.30+Color.green(c)*.59+Color.blue(c)*.11))
        return Color.rgb((Color.red(c)*factor).toInt(),(Color.green(c)*factor).toInt(),(Color.blue(c)*factor).toInt())
    }
    private fun metric(c:PrintChart)=OxygenScale.entries.firstOrNull { c.title.startsWith(it.title) } ?: OxygenScale.HB
    private fun block(c:PrintChart,stats:Boolean):Block {
        val rows=mutableListOf<Row>()
        fun add(t:String,p:Paint=chartPen(),dot:Int?=null) {
            wrap(t,p,if(dot==null) 524f else 508f).forEach { rows.add(Row(it,p,dot)) }
        }
        add(c.title+"  ("+c.unit+")",chartPen(13f,ink,true))
        if(c.alarms.isNotEmpty()) add("Gelbe Punkte · SpO₂-Alarm in % rechts · Grundlinie = Aus · ohne Punkt = unbekannt")
        val window=c.view.from..c.view.to
        if(c.days!=null) add("Zeitachse ohne leere Tage · erste Y-Achse bestimmt die Auswahl") else add("Zeitachse  "+c.view.from.time().format(Exporter.dt)+" – "+c.view.to.time().format(Exporter.dt))
        c.series.groupBy { it.name }.forEach { (name,list) ->
            val s=list.first()
            val values=list.flatMap { it.points }.filter { (t,_) ->
                t.toLocalDate() !in s.absent && (if(s.style==PlotStyle.DAY_BAR) t.sec()<c.view.to && t.plusDays(1).sec()>c.view.from else t.sec() in window)
            }.map { it.second }
            val info=when {
                !stats -> ""
                s.style==PlotStyle.EVENT -> " · Anzahl ${values.size}"
                values.isEmpty() -> " · keine Werte im Ausschnitt"
                else -> " · Ø ${fmtShort(values.average())} · Min ${fmtShort(values.min())} · Max ${fmtShort(values.max())} · n = ${values.size}"
            }
            add(name+(if(s.hollow) " (gestrichelt)" else "")+info,chartPen(),if(s.quartiles) null else s.printColor())
        }
        if(c.refs.isNotEmpty()) add("Referenzlinien  "+c.refs.joinToString(" · ") { it.label })
        if(c.bands.any { it.high!=null || it.low!=null }) add("Grün hinterlegt · Referenzbereich"+if(c.join) " für gemessenes Gesamt-B12" else "")
        if(c.join) add("Holo-TC × 4 ist eine grobe Schätzung mit angenommenen 25 % Anteil. Der tatsächliche Anteil schwankt.")
        if(c.trend && c.series.any { it.style==PlotStyle.LINE }) add(if(stats) "Glättung aktiviert · Kennzahlen aus den ursprünglichen Punkten" else "Glättung aktiviert")
        val t=c.track
        if(t!=null && t.wearLabel.isNotEmpty()) add("O₂-Filter · "+t.wearLabel)
        if(t!=null) add("Untere Achse · "+when {
            t.sleep!=null -> "Schlafdauer (h)"
            t.alcohol -> "Alkohol (g/Tag), 12–12 Uhr"
            t.burden -> if(t.eventTimes!=null) "HBₒₓᵢ · Ereignisfläche (%·min)" else "HBₒₓᵢ/Nacht (%·min/h)"
            t.eventTimes!=null -> "O₂-Einzelereignisse"
            t.wear -> "O₂-Ereignisse/Nacht"
            else -> (if(t.byNight) "Dosis bis zum Aufwachen" else "Tagesdosis")+" · ${t.name} (${t.unit})"
        },chartPen(10f,if(t.alcohol) alcoholBlue.toArgb() else green,true))
        val sleep=c.series.firstNotNullOfOrNull { it.sleep } ?: t?.sleep
        if(sleep!=null) {
            add("Schlafdauer nach Aufwachdatum · Mint = Voreinstellung · Hellblau = Oxymeter · Blau = manuell")
            if(sleep.values.any { it.source==Sleep.DEFAULT }) add(Sleep.WARNING)
        }
        if(c.series.any { it.quartiles } || t?.quartiles==true) {
            val m=if(c.series.any { it.quartiles }) metric(c) else OxygenScale.HB
            add(m.title+" · gestrichelte Farbschwellen",chartPen(10f,ink,true))
            m.labels.forEachIndexed { i,label ->
                add(label+" "+m.unit,chartPen(),oxiColors[i].toArgb())
            }
        }
        if(c.series.any { it.wear } || t?.wear==true) add("Studienvergleich · keine klinischen Grenzwerte oder Schlafapnoe-Diagnose")
        return Block(c,rows)
    }

    fun render(charts:List<PrintChart>,from:LocalDate,to:LocalDate,stats:Boolean,notes:List<Entry>,notice:String=""):ByteArray {
        require(charts.isNotEmpty())
        val blocks=charts.map { block(it,stats) }
        require(blocks.all { it.minimum<=HEIGHT }) { "Zu viele Beschriftungen für A4. Bitte weniger Reihen wählen." }
        val doc=PdfDocument()
        return try {
            var number=0
            fun page(heading:String,draw:(Canvas)->Unit) {
                val page=doc.startPage(PdfDocument.PageInfo.Builder(595,842,++number).create())
                try {
                    val g=page.canvas
                    g.frame("Auswertung",heading,from,to,number,notice,false)
                    draw(g)
                } finally { doc.finishPage(page) }
            }
            var i=0
            while(i<blocks.size) {
                val a=blocks[i++]
                val b=blocks.getOrNull(i)?.takeIf { a.minimum+it.minimum+20<=HEIGHT }
                page("Auswertung") { g ->
                    if(b==null) drawBlock(g,a,TOP,HEIGHT)
                    else {
                        val h=(HEIGHT-20+a.minimum-b.minimum)/2
                        drawBlock(g,a,TOP,h)
                        g.drawLine(34f,TOP+h+10,561f,TOP+h+10,chartPen(color=grid))
                        drawBlock(g,b,TOP+h+20,HEIGHT-h-20)
                        i++
                    }
                }
            }
            if(charts.any { c -> c.series.any { it.wear } || c.track?.wear==true }) {
                val info=buildList<Row> {
                    fun paragraph(text:String,size:Float=11f,bold:Boolean=false) {
                        val paint=chartPen(size,ink,bold)
                        wrap(text,paint).forEach { add(Row(it,paint)) }
                        add(Row("",chartPen(4f)))
                    }
                    OxygenInfo.method.drop(2).forEach { paragraph(it,10f) }
                    paragraph("ODI3 und T90 · Onuki et al. (2023), Nakano (2007), Wang et al. (2022). Studienbeispiele und Links im O₂-Nachtbericht.",9f)
                    OxiReference.paragraphs.forEach { paragraph(it) }
                    paragraph("Quellen",12f,true)
                    OxiReference.sources.forEach { paragraph(it,10f) }
                }
                var pos=0
                while(pos<info.size) page("WearO2 · Methode und Quellen") { g ->
                    var y=TOP
                    while(pos<info.size) {
                        val row=info[pos]
                        if(y+row.height>TOP+HEIGHT) break
                        g.drawText(row.text,34f,y-row.paint.ascent(),row.paint)
                        y+=row.height
                        pos++
                    }
                }
            }
            val lines=notes.flatMap { e ->
                listOf(Row(e.at.format(Exporter.dt),chartPen(11f,green,true)))+wrap(e.note,chartPen(11f)).map { Row(it,chartPen(11f)) }
            }
            var k=0
            while(k<lines.size) page("Tagebuchnotizen") { g ->
                var y=TOP
                while(k<lines.size) {
                    val r=lines[k]
                    if(y+r.height+(if(r.paint.isFakeBoldText) 20f else 0f)>TOP+HEIGHT) break
                    g.drawText(r.text,34f,y-r.paint.ascent(),r.paint)
                    y+=r.height
                    k++
                }
            }
            ByteArrayOutputStream().use { doc.writeTo(it); it.toByteArray() }
        } finally { doc.close() }
    }
    private fun drawBlock(g:Canvas,b:Block,top:Float,height:Float) {
        var y=top
        b.rows.forEach { r ->
            r.dot?.let { g.drawCircle(39f,y+6,3.8f,chartPen(color=it)) }
            g.drawText(r.text,if(r.dot==null) 34f else 50f,y-r.paint.ascent(),r.paint)
            y+=r.height
        }
        val c=b.chart
        val h=height-b.textHeight-35
        val bottom=top+height-21
        val split=if(c.track==null) bottom else bottom-h*(.31f+.13f*c.extras.size)
        plot(g,c,y+12,split,c.upper,false)
        if(c.track!=null) {
            val step=(bottom-split)/(1+c.extras.size)
            plot(g,c,split+18,split+step,c.lower,true)
            c.extras.forEachIndexed { i,t ->
                val y=split+step*(i+1)
                g.drawText((t.name+" · "+t.unit).take(74),36f,y+27,chartPen(9f,ink,true))
                plot(g,c.copy(track=t),y+34,y+step,c.scales[i+1] ?: Viewport(0.0,((t.values.values.maxOrNull() ?: 0.0).takeIf { it>0 } ?: 1.0)*1.12),true)
            }
        }
    }
    private fun plot(g:Canvas,c:PrintChart,top:Float,bottom:Float,scale:Viewport,secondary:Boolean) {
        val l=89f
        val r=if(c.alarms.isEmpty()) 557f else 532f
        val v=c.view
        fun x(t:Double)=l+((t-v.from)/v.span*(r-l)).toFloat()
        fun y(value:Double)=bottom-((value-scale.from)/scale.span*(bottom-top)).toFloat()
        val zones=if(secondary) null else pressureBands(c.series,v)
        if(zones!=null) g.pressureBackground(zones,l,r,top,bottom,false,Color.WHITE,::y)
        val p=chartPen()
        val rule=chartPen(color=grid).apply { strokeWidth=.55f }
        val step=niceStep(scale.span,((bottom-top)/23).toInt().coerceIn(2,7))
        var value=ceil(scale.from/step)*step
        repeat(10) {
            if(value<=scale.to) {
                val label=axis(value,step)
                g.drawLine(l,y(value),r,y(value),rule)
                g.drawText(label,l-6-p.measureText(label),y(value)+3,p)
            }
            value+=step
        }
        val (times,format)=c.days?.ticks(v.from,v.to,6) ?: ticks(v.from,v.to,6)
        var last=0f
        for(t in times) {
            val label=(c.days?.real(t.time().toLocalDate())?.atStartOfDay() ?: t.time()).format(format)
            val width=p.measureText(label)
            val a=(x(t)-width/2).coerceIn(l-width/2,r-width)
            if(a<last+6) continue
            g.drawLine(x(t),top,x(t),bottom,rule)
            if(secondary || c.track==null) g.drawText(label,a,bottom+16,p)
            last=a+width
        }
        g.save()
        g.clipRect(l-2,top-1,r+2,bottom+1)
        fun stroke(a:Float,b:Float,d:Float,e:Float,color:Int,dash:Boolean=false,width:Float=1.2f) {
            p.color=color
            p.strokeWidth=width
            p.pathEffect=if(dash) DashPathEffect(floatArrayOf(4f,3f),0f) else null
            g.drawLine(a,b,d,e,p)
        }
        fun dot(a:Float,b:Float,color:Int) {
            p.color=color; p.pathEffect=null
            g.drawCircle(a,b,2f,p)
        }
        fun bar(t:LocalDateTime,z:Double,color:Int) {
            val a=x(t.sec())
            val b=x(t.plusDays(1).sec())
            if(b<l || a>r) return
            if(z==0.0) stroke(a,y(0.0),b,y(0.0),color)
            else g.drawRect(a,min(y(z),y(0.0)),max(a+.5f,b-.5f),max(y(z),y(0.0)),chartPen(color=color))
        }
        fun line(points:List<Pair<LocalDateTime,Double>>,color:Int,dash:Boolean=false) {
            fun path(values:List<Pair<LocalDateTime,Double>>,tone:Int,width:Float) {
                v.clip(values.map { it.first.sec() to it.second }).zipWithNext { a,b ->
                    stroke(x(a.first),y(a.second),x(b.first),y(b.second),tone,dash,width)
                }
            }
            if(c.trend && points.size>3) {
                path(points,Color.argb(100,Color.red(color),Color.green(color),Color.blue(color)),.9f)
                path(smooth(points),color,1.8f)
            } else path(points,color,1.2f)
        }
        if(!secondary) {
            c.bands.forEachIndexed { i,b ->
                if(b.low!=null || b.high!=null) {
                    val a=if(i==0) l else x((c.bands[i-1].at.sec()+b.at.sec())/2)
                    val d=if(i==c.bands.lastIndex) r else x((b.at.sec()+c.bands[i+1].at.sec())/2)
                    val hi=b.high?.let { y(it) } ?: top
                    val lo=b.low?.let { y(it) } ?: bottom
                    g.drawRect(a,hi,d,lo,chartPen(color=Color.argb(40,40,170,80)))
                    b.high?.let { stroke(a,hi,d,hi,green,true) }
                    b.low?.let { stroke(a,lo,d,lo,green,true) }
                }
            }
            c.refs.forEach { stroke(l,y(it.value),r,y(it.value),it.color.toArgb(),true,.9f) }
            if(c.join) line(c.series.flatMap { it.points }.sortedBy { it.first },c.series.first().printColor())
            c.series.forEach { s ->
                val color=s.printColor()
                if(s.style==PlotStyle.LINE && !c.join) s.runs().forEach { line(it,color,s.hollow) }
                for((t,z) in s.points) {
                    if(t.toLocalDate() in s.absent) continue
                    if(s.style==PlotStyle.DAY_BAR) {
                        val source=s.sleep?.get(t.plusHours(12).toLocalDate())?.source
                        bar(t,z,if(s.quartiles) oxiColors[metric(c).band(z)].toArgb() else source?.let { sleepColor(it).toArgb() } ?: color)
                    } else if(t.sec() in v.from..v.to) {
                        val a=x(t.sec())
                        if(s.style==PlotStyle.EVENT) stroke(a,y(0.0),a,y(z),color)
                        if(s.hollow && zones?.overlap(z)==true)
                            g.drawCircle(a,y(z),3.7f,chartPen(color=0xffed7373.toInt()))
                        dot(a,y(z),color)
                    }
                }
            }
        } else {
            val t=checkNotNull(c.track)
            if(t.eventTimes!=null) t.eventTimes.filter { it.sec() in v.from..v.to }.forEach {
                stroke(x(it.sec()),y(0.0),x(it.sec()),y(t.areas[it] ?: 1.0),green)
            } else for((day,z) in t.values.toSortedMap()) {
                val at=t.start(day)
                val a=x(at.sec())
                val b=x(at.plusDays(1).sec())
                when {
                    t.sleep!=null -> bar(at,z,sleepColor(t.sleep.getValue(day).source).toArgb())
                    t.alcohol -> bar(at,z,alcoholBlue.toArgb())
                    t.burden -> bar(at,z,if(t.quartiles) oxiColor(z).toArgb() else green)
                    t.wear -> {
                        t.values[day.minusDays(1)]?.let { stroke(x(at.minusDays(1).sec()),y(it),a,y(z),green) }
                        dot(a,y(z),green)
                    }
                    else -> {
                        stroke(a,y(z),b,y(z),green)
                        t.values[day.plusDays(1)]?.let { stroke(b,y(z),b,y(it),green) }
                    }
                }
            }
        }
        if(if(secondary) c.track?.quartiles==true else c.series.any { it.quartiles }) {
            val m=if(secondary) OxygenScale.HB else metric(c)
            m.cuts.forEachIndexed { i,z -> stroke(l,y(z),r,y(z),oxiColors[i+1].toArgb(),true,1f) }
        }
        g.restore()
        if(!secondary && c.alarms.isNotEmpty()) {
            val low=min(80,c.alarms.values.filter { it>0 }.minOrNull() ?: 80)
            fun pos(a:Int)=bottom-(bottom-top)*alarmFraction(a,low)
            listOf(100,(low+100)/2,low,0).forEach { g.text(if(it==0) "Aus" else it.toString(),r+5,pos(it)+2,8f,muted) }
            for((at,a) in c.alarms) {
                val center=x(at.plusHours(12).sec())
                if(center in l..r) {
                    g.drawCircle(center,pos(a),3.7f,chartPen(8f,ink))
                    g.drawCircle(center,pos(a),2.9f,chartPen(8f,Color.rgb(248,191,0)))
                }
            }
        }
    }
}
