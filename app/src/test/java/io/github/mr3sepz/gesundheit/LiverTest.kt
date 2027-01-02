package io.github.mr3sepz.gesundheit

import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class LiverTest {
    private val d=LocalDate.of(2040,5,20)
    private fun e(k:String,v:Double,dt:LocalDate=d)=Entry(type=k,at=dt.atTime(8,0),v1=v,
        attrs=mapOf("ref" to LabRange("Labor",high=50.0).encode()))
    private fun calc(vararg es:Entry)=Liver.evaluate(es.toList(),Config(),d,d)
    @Test fun fliWithNearestInputs() {
        val values=listOf(e("GGT",48.0),e(T.TGC,150.0,d.plusYears(1)),e(T.HEIGHT,180.0,d.minusYears(3)),
            e(T.WAIST,96.0,d.minusYears(1)),e(T.WEIGHT,84.0,d.minusDays(2)),e(T.WEIGHT,92.0,d.plusDays(2)))
        val p=calc(*values.toTypedArray()).latest("FLI")!!
        assertEquals(62.27792,p.value,.0001)
        assertEquals(.6227792f,p.fraction(p.value),.0001f)
        assertEquals(LiverTone.RED,p.tone)
        assertEquals(LiverTone.YELLOW,Liver.fliTone(30.0))
        assertEquals(LiverTone.RED,Liver.fliTone(60.0))
        val bad=values.map { if(it.type==T.TGC) it.copy(at=it.at.plusDays(1)) else it }
        assertNull(calc(*bad.toTypedArray()).latest("FLI"))
    }
    @Test fun pairs() {
        val a=e("AST",40.0)
        val b=e("ALT",20.0)
        assertEquals(LiverTone.GREEN,calc(a,b).latest("DR")!!.tone)
        assertNull(calc(a,b.copy(at=b.at.plusMinutes(5))).latest("DR"))
        assertNull(calc(a,b,b).latest("DR"))
        assertNull(calc(a,e("ALT",0.0)).latest("DR"))
        val z=calc(e("AST",98.0),b,e("GGT",75.0)).latest("DR")!!
        assertEquals(LiverTone.RED,z.tone)
        assertTrue(z.meaning.contains("GGT"))
        assertEquals(5.0,calc(e("ALT",100.0),e("AP",20.0)).latest("R")!!.value,.001)
        assertNull(calc(b,e("AP",10.0)).latest("R"))
        assertNull(calc(b,e("AP",90.0).copy(attrs=emptyMap())).latest("R"))
        assertEquals(.44f,calc(e("ALT",44.0)).latest("ALT")!!.fraction(44.0),.00001f)
    }
    @Test fun coverageAndSettings() {
        val a=Liver.alcohol(listOf(e(T.ALCOHOL,8.0,d.minusDays(30)),e(T.ALCOHOL,0.0,d.minusDays(1)),
            e(T.ALCOHOL,6.0,d.minusDays(31)),e(T.ALCOHOL,4.0)),d)
        assertEquals(2,a.size)
        assertEquals(4.0,a.average(),.001)
        assertEquals(Liver.defaults,Config.fromJson(emptyMap()).liverCards)
        for(p in listOf(emptySet(),setOf("DR","AP"))) {
            assertEquals(p,Backup.parse(Backup.create(AppState(config=Config(liverCards=p)))).config.liverCards)
        }
    }
}
