package io.github.mr3sepz.gesundheit.ui

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import io.github.mr3sepz.gesundheit.core.*

internal data class PressureZone(val low:Double,val high:Double,val peak:Double) {
    val bottom=low-10.0
    val top=maxOf(high+10.0,peak+5.0)
}

internal class PressureBands(id:String,sys:Double,dia:Double) {
    private val limits=bounds(id)
    val upper=PressureZone(limits[0].toDouble(),limits[2].toDouble(),sys)
    val lower=PressureZone(limits[1].toDouble(),limits[3].toDouble(),dia)
    val top=maxOf(upper.top,lower.top)
    val bottom=lower.bottom
    // Nur bei extremen diastolischen Werten im systolischen gelben Band.
    fun overlap(value:Double)=value>=upper.low && value<upper.high
}

// Reihen mit unterschiedlichen Zeitfenstern haben keine gemeinsame Referenz.
internal fun pressureBands(series:List<Series>,view:Viewport):PressureBands? {
    val id=series.map { it.pressure }.distinct().singleOrNull() ?: return null
    if(id !in bpTypes) return null
    fun peak(diastolic:Boolean)=series.asSequence().filter { it.hollow==diastolic }
        .flatMap { it.points.asSequence() }.filter { it.first.sec() in view.from..view.to }
        .maxOfOrNull { it.second } ?: 0.0
    return PressureBands(id,peak(false),peak(true))
}

// Identische Farbflächen für Compose, den Diagrammausschnitt und die Einzelberichte.
internal fun Canvas.pressureBackground(b:PressureBands,left:Float,right:Float,top:Float,bottom:Float,
                                       dark:Boolean,bg:Int,y:(Double)->Float) {
    val green=if(dark) 0xff25563e.toInt() else 0xffa9e5bf.toInt()
    val yellow=if(dark) 0xff58462a.toInt() else 0xffffe7aa.toInt()
    val red=if(dark) 0xff74373e.toInt() else 0xffffb9ba.toInt()
    val faint=if(dark) 0xff552f36.toInt() else 0xffffd6d6.toInt()
    val p=Paint()
    fun gradient(a:Double,z:Double,c1:Int,c2:Int) {
        val start=y(a)
        val end=y(z)
        if(start==end || minOf(start,end)>=bottom || maxOf(start,end)<=top) return
        p.shader=LinearGradient(0f,start,0f,end,c1,c2,Shader.TileMode.CLAMP)
        drawRect(left,minOf(start,end),right,maxOf(start,end),p)
        p.shader=null
    }
    save()
    try {
        clipRect(left,top,right,bottom)
        val zones=listOf(b.lower,b.upper)
        for(zone in zones) gradient(zone.low,zone.bottom,green,bg)
        // Rot hat Vorrang vor Grün. Bis fünf mmHg vor dem Ende bleibt es gut sichtbar.
        for(zone in zones) {
            gradient(zone.high,zone.top-5,red,faint)
            gradient(zone.top-5,zone.top,faint,bg)
        }
        p.color=yellow
        for(zone in zones) drawRect(left,y(zone.high),right,y(zone.low),p)
    } finally { restore() }
}
