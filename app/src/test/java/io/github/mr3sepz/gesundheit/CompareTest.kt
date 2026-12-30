package io.github.mr3sepz.gesundheit

import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class CompareTest {
    private val d=LocalDate.of(2040,5,4)
    private val single=Entry(type=T.MED,at=d.atTime(12,0),v1=4.0,v2=0.5,attrs=mapOf("name" to "A","unit" to "mg"))
    @Test fun singleAndPlan() {
        val p=MedPlan(1,"A",3.0,start=d.atStartOfDay())
        val linked=single.copy(v1=3.0,v2=1.0,attrs=single.attrs+("plan" to "1"))
        val s=AppState(listOf(single,linked),listOf(p))
        assertEquals(5.0,s.drugTrack(s.drugs().single(),d,d).values[d]!!,0.001)
        val skip=linked.copy(attrs=linked.attrs+("status" to Med.SKIPPED))
        assertTrue(s.copy(entries=listOf(skip)).drugTrack("A" to "mg",d,d).events.isEmpty())
        assertEquals(listOf("A" to "mg"),AppState(listOf(single)).drugs())
    }
    @Test fun commonFilter() {
        val a=DoseTrack("A","mg",d,d.plusDays(2),mapOf(d to 1.0))
        val b=DoseTrack("B","mg",d,d.plusDays(2),mapOf(d.plusDays(1) to 2.0))
        val c=Comparison(listOf(a,b),EventMode.WITH)
        assertTrue(c.accepts(d) && c.accepts(d.plusDays(1)))
        val n=c.copy(mode=EventMode.WITHOUT)
        assertTrue(n.printTracks.isEmpty() && n.accepts(d.plusDays(2)) && !n.accepts(d))
        assertEquals("Hinweis: Medikamentenfilter gesetzt",n.notice)
        val zero=Comparison(listOf(DoseTrack("Test","g",d,d,mapOf(d to 0.0),alcohol=true)),EventMode.WITHOUT)
        assertTrue(zero.accepts(d.plusDays(1)) && !zero.accepts(d))
    }
    @Test fun settings() {
        val c=Config(assigned=mapOf("a" to listOf("Test")),lastAlarm=0,pressureLimits=mapOf(T.PRESS_DAY to "125/75"))
        val back=Config.fromJson(Json.obj(Json.write(c.toJson())))
        assertEquals(c.assigned,back.assigned)
        assertEquals(listOf(125,75),back.bpTarget(T.PRESS_DAY,d))
        assertEquals(0,back.lastAlarm)
        assertNull(Config.fromJson(emptyMap()).lastAlarm)
        assertEquals(0f,alarmFraction(0,80),0f)
        assertTrue(alarmFraction(90,80)>0)
    }
    @Test fun nightPairs() {
        val w=Entry(type=T.PRESS_DAY,at=d.atStartOfDay(),v1=140.0,v2=80.0)
        val n=w.copy(type=T.PRESS_NIGHT,at=w.at.plusDays(1),v1=112.0,v2=76.0)
        val r=PressureReport(n.type,AppState(listOf(w,n)),listOf(n,n.copy(at=n.at.plusDays(1))))
        assertEquals(20.0,r.pairs.single().second,0.001)
        assertEquals(5.0,r.pairs.single().third,0.001)
        assertEquals(0,r.grade)
        assertNull(PressureReport(n.type,AppState(),listOf(n)).grade)
        assertNull(Person().pulseBand(T.PRESS_DAY,d))
        assertEquals(48.0 to 83.0,Person(d.minusYears(55)).pulseBand(T.PRESS_NIGHT,d))
    }
}
