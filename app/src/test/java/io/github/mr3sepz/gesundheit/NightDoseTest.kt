package io.github.mr3sepz.gesundheit

import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class NightDoseTest {
    private val d=LocalDate.of(2042,3,7)
    private val next=d.plusDays(1)
    private val key="Test A" to "mg"
    private fun dose(at:LocalDateTime,v:Double=1.0)=Entry(type=T.MED,at=at,v1=v,v2=1.0,
        attrs=mapOf("name" to key.first,"unit" to key.second,"status" to Med.TAKEN))

    @Test fun eveningOnly() {
        val s=AppState(listOf(dose(d.atTime(22,30))))
        val t=s.nightDrugTrack(key,d,next)
        val c=Comparison(listOf(t),EventMode.WITH)
        assertFalse(c.accepts(d))
        assertTrue(c.accepts(next))
        assertTrue(c.copy(mode=EventMode.WITHOUT).accepts(d))
        assertFalse(c.copy(mode=EventMode.WITHOUT).accepts(next))
        assertEquals(setOf(next),s.nightDrugTrack(key,next,next).events)
        assertEquals(setOf(d),s.drugTrack(key,d,next).events)
        assertEquals(t.values,s.nightDrugTrack(key,LocalDate.MIN,next).values)
    }
    @Test fun boundariesAndSum() {
        val s=AppState(listOf(dose(d.atTime(6,59),2.0),dose(d.atTime(7,0)),dose(d.atTime(9,0)),
            dose(d.atTime(23,0)),dose(next.atTime(1,0)),dose(next.atTime(6,59)),dose(next.atTime(7,0),3.0)))
        assertEquals(mapOf(d to 2.0,next to 5.0,next.plusDays(1) to 3.0),s.nightDrugTrack(key,d,next.plusDays(1)).values)
    }
    @Test fun editedWakeTime() {
        val x=dose(d.atTime(7,45))
        val sleep=Sleep.make(d,LocalTime.of(0,30),LocalTime.of(8,0),Sleep.MANUAL)
        val s=AppState(listOf(x,sleep))
        assertEquals(setOf(d),s.nightDrugTrack(key,d,next).events)
        val changed=Sleep.make(d,LocalTime.of(0,30),LocalTime.of(7,30),Sleep.MANUAL,sleep)
        assertEquals(setOf(next),s.copy(entries=listOf(x,changed)).nightDrugTrack(key,d,next).events)
        assertEquals(setOf(d),AppState(listOf(x),config=Config(rules=Config().rules.copy(dayStart=LocalTime.of(9,0)))).nightDrugTrack(key,d,next).events)
    }
    @Test fun planWithConfirmationsAndOmissions() {
        val p=MedPlan(9,key.first,2.0,start=d.atStartOfDay(),times=listOf(LocalTime.of(9,0) to 1.0,LocalTime.of(22,0) to 1.0))
        fun linked(hour:Int,status:String):Entry {
            val x=dose(d.atTime(hour,0),2.0)
            return x.copy(attrs=x.attrs+mapOf("plan" to "9","slot" to x.at.toString(),"status" to status))
        }
        val s=AppState(listOf(linked(9,Med.SKIPPED),linked(22,Med.TAKEN),dose(next.atTime(2,0))),listOf(p))
        assertEquals(mapOf(next to 3.0),s.nightDrugTrack(key,next,next).values)
        val skipped=s.copy(entries=listOf(linked(9,Med.SKIPPED),linked(22,Med.SKIPPED)))
        assertTrue(skipped.nightDrugTrack(key,next,next).events.isEmpty())
        val moved=linked(22,Med.TAKEN).copy(at=next.atTime(7,15))
        assertTrue(skipped.copy(entries=listOf(linked(9,Med.SKIPPED),moved)).nightDrugTrack(key,next,next).events.isEmpty())
    }
    @Test fun labelAndUnknownDose() {
        val s=AppState(listOf(dose(d.atTime(22,30),0.0)),config=Config(assigned=mapOf(key.first.medKey() to listOf("Blutdruck"))))
        val t=s.nightDrugTrack(key,d,next)
        assertTrue(t.values.isEmpty())
        assertTrue(s.pulseHint(setOf(next),true))
        assertFalse(s.pulseHint(setOf(d),true))
        assertTrue(Comparison(listOf(t.copy(events=emptySet()),t),EventMode.WITH).accepts(next))
        assertTrue(listOf(T.SLEEP,T.PRESS_NIGHT,T.WEAR).all { it.nightMetric() })
        assertFalse(T.PRESS_DAY.nightMetric())
    }
}
