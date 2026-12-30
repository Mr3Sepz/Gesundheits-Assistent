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

internal open class PdfLayout {
    protected val ink=Color.rgb(26,45,63)
    protected val teal=Color.rgb(0,100,92)
    protected val pale=Color.rgb(237,246,244)
    protected val muted=Color.rgb(65,84,95)
    protected fun pen(z:Float,color:Int=ink,bold:Boolean=false,italic:Boolean=false)=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize=z; this.color=color; isFakeBoldText=bold
        if(italic) textSkewX=-.22f
    }
    protected fun Canvas.text(s:String,x:Float,y:Float,z:Float=10f,color:Int=ink,bold:Boolean=false,align:Paint.Align=Paint.Align.LEFT) {
        drawText(s,x,y,pen(z,color,bold).apply { textAlign=align })
    }
    protected fun Canvas.paragraph(s:String,y:Float,z:Float,italic:Boolean=false):Float {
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
    protected fun Canvas.frame(topic:String,title:String,from:LocalDate,to:LocalDate,page:Int,notice:String,two:Boolean=true) {
        drawColor(Color.WHITE)
        text("Gesundheits-Assistent (${BuildConfig.VERSION_NAME})   /   $topic",34f,31f,10f,teal,true)
        text(from.format(Exporter.d)+" – "+to.format(Exporter.d),560f,31f,10f,muted,align=Paint.Align.RIGHT)
        text(title,34f,62f,if(title.length>39) 16f else 21f,ink,true)
        text(notice,34f,76f,8f,muted)
        drawLine(34f,793f,560f,793f,pen(8f,muted))
        text("Erstellt am "+LocalDate.now().format(Exporter.d),34f,812f,9f,muted)
        text(if(two) "$page / 2" else "Seite $page",560f,812f,9f,muted,align=Paint.Align.RIGHT)
    }

    protected fun Canvas.mini(t:DoseTrack,dates:List<LocalDate>,slots:List<Int>,count:Int,y:Float,h:Float) {
        val values=dates.map { t.values[if(t.alcohol) it.minusDays(1) else it] }
        val high=(values.filterNotNull().maxOrNull() ?: 0.0).coerceAtLeast(.01)
        val color=if(t.alcohol) alcoholBlue.toArgb() else teal
        val w=456f/count
        val p=pen(8f,color)
        val name=(if(t.byNight) "Aufwachen bis Aufwachen · " else "")+t.name+" ("+t.unit+")"
        text(name.take(70)+"  ·  max. "+(values.filterNotNull().maxOrNull()?.let { fmtShort(it) } ?: "–"),58f,y+8,8f,color,true)
        val base=y+h-2
        drawLine(58f,base,514f,base,pen(8f,Color.LTGRAY))
        values.forEachIndexed { i,v ->
            val x=58f+w*slots[i]
            if(v!=null) drawRect(x,base-max(1f,(v/high*(h-13)).toFloat()),x+max(.55f,w*.91f),base,p)
        }
    }
    protected fun Canvas.table(y:Float,rows:List<List<String>>,height:Float=21f,first:Float=176f,bold:Set<Int> = emptySet(),highlight:Int=-1) {
        rows.forEachIndexed { i,row ->
            val top=y+height*i
            val bg=when {i==0->ink;i==highlight->Color.rgb(255,230,159);i%2==0->pale;else->Color.WHITE}
            drawRect(34f,top,560f,top+height,pen(8f,bg))
            val w=(526f-first)/(row.size-1)
            row.forEachIndexed { j,s ->
                val x=if(j==0) 40f else 28f+first+j*w
                val p=pen(9.4f,if(i==0) Color.WHITE else ink,i==0 || j==0 || j in bold)
                val width=(if(j==0) first else w)-9
                p.textSize*=min(1f,width/p.measureText(s).coerceAtLeast(1f))
                if(j>0) p.textAlign=Paint.Align.RIGHT
                drawText(s,x,top+height*.5f+3,p)
            }
        }
    }
}
