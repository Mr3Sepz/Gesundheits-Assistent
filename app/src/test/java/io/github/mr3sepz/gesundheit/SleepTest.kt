package io.github.mr3sepz.gesundheit

import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class SleepTest {
    private val d=LocalDate.of(2040,3,8)
    private val r=Config().rules
    private fun bp(t:LocalDateTime,v:Double)=Entry(type=T.PRESS,at=t,v1=v,v2=70.0)
    @Test fun csvAndBackup() {
        val csv="Zeit,Sauerstoff Stufe,Pulsfrequenz,Bewegung\n23:00:00 07/03/2040,97,60,0\n07:00:00 08/03/2040,98,63,0\n"
        val (items,bounds)=WearO2.scan(TableReader.read(csv.toByteArray()))
        val (a,b)=bounds.getValue(d)
        val e=Sleep.recorded(a,b,r)!!
        assertEquals(7.75,e.v1!!,0.0001)
        assertEquals(d.atTime(6,55),e.at)
        assertNull(Sleep.recorded(a,a.plusMinutes(4),r))
        val backup=Backup.parse(Backup.create(AppState(entries=items+e,config=Config(rules=r.copy(delay=18)))))
        assertEquals(e.attrs,backup.entries.single { it.type==T.SLEEP }.attrs)
        assertEquals(18,backup.config.rules.delay)
        val manual=Sleep.make(d,LocalTime.MIDNIGHT,LocalTime.of(8,0),Sleep.MANUAL,e)
        assertEquals(manual,Sleep.recorded(a,b,r,manual))
        assertEquals(manual,Sleep.adjust(manual,r))
        assertEquals(7.5,Sleep.adjust(e,r.copy(delay=25)).v1!!,0.0001)
    }
    @Test fun afterMidnight() {
        val m=Sleep.make(d,LocalTime.of(0,30),LocalTime.of(8,0),Sleep.MANUAL)
        val c=Sleep.Calendar(listOf(m),r)
        assertEquals(d.minusDays(1) to false,c.classify(d.atTime(0,29)))
        assertEquals(d to true,c.classify(d.atTime(0,30)))
        assertEquals(d to false,c.classify(d.atTime(8,0)))
        val inputs=listOf(bp(d.atTime(0,25),140.0),bp(d.atTime(0,30),100.0),bp(d.atTime(7,59),110.0),bp(d.atTime(8,0),130.0),bp(d.atTime(9,0),120.0))
        val a=Pressure.averages(inputs+m,r)
        assertEquals(105.0,a.single { it.type==T.PRESS_NIGHT }.v1!!,0.001)
        assertEquals(125.0,a.single { it.type==T.PRESS_DAY }.v1!!,0.001)
        assertTrue(a.all { it.at.toLocalDate()==d })
        assertTrue(Sleep.missing(inputs,listOf(m),r).isEmpty())
        assertEquals(1,Sleep.missing(inputs,emptyList(),r).size)
        val manual=Entry(type=T.PRESS_NIGHT,at=d.atStartOfDay(),v1=120.0,v2=75.0)
        assertFalse(Pressure.averages(inputs+m+manual,r).any { it.type==T.PRESS_NIGHT })
    }
    @Test fun deletionAndRestore() {
        val key=d.atTime(1,2).toString()
        val night=Entry(type=T.WEAR,at=d.atStartOfDay(),attrs=mapOf(key to "Test"),v1=1.0)
        val empty=WearO2.remove(night,key)
        assertTrue(WearO2.eventTimes(listOf(empty)).isEmpty())
        assertEquals(0.0,empty.v1!!,0.0)
        assertEquals(night,WearO2.changes(listOf(night),listOf(empty),true).single())
        val s=Sleep.missing(listOf(empty),emptyList(),r).single()
        assertEquals(Sleep.DEFAULT,s.source)
        assertTrue(Sleep.missing(listOf(empty),listOf(s),r).isEmpty())
        val summary=Summary(listOf(s,Sleep.recorded(d.atTime(23,0),d.plusDays(1).atTime(7,0),r)!!),d,d.plusDays(1))
        assertEquals(7.875,summary.stat(T.SLEEP)!!.mean,0.001)
        assertTrue(Summary.compare(summary,null){0}.any { it.second.any { row -> row.label==Sleep.WARNING } })
    }
    @Test fun changingWakeTimeMovesReadingsWithoutDuplicates() {
        val raw=listOf(1,2,6,7,8,9).map { bp(d.atTime(it,15),100.0+it) }
        val before=Pressure.averages(raw+Sleep.preset(d,r),r)
        val later=Sleep.make(d,LocalTime.of(23,0),LocalTime.of(8,0),Sleep.MANUAL)
        val after=Pressure.averages(raw+later,r)
        assertEquals("3",before.single { it.type==T.PRESS_NIGHT }.attrs["n"])
        assertEquals("4",after.single { it.type==T.PRESS_NIGHT }.attrs["n"])
        assertEquals("2",after.single { it.type==T.PRESS_DAY }.attrs["n"])
        assertEquals(6,after.sumOf { it.attrs.getValue("n").toInt() })
        assertEquals(2,Sleep.missing(raw+bp(d.plusDays(3).atTime(10,0),110.0),emptyList(),r).size)
    }
}
