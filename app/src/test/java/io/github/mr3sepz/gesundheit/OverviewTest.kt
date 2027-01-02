package io.github.mr3sepz.gesundheit

import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class OverviewTest {
    private val now=LocalDateTime.of(2040,5,20,19,0)
    private val today=now.toLocalDate()
    private val lab=Entry(type="GGT",at=now.minusMonths(19),v1=95.0,attrs=mapOf("ref" to LabRange("Labor",10.0,60.0).encode()))
    private val rows=(0..90).map { Entry(type=T.ALCOHOL,at=AlcoholDay.start(today.minusDays(it.toLong())),v1=if(it==90) 500.0 else if(it==0) 30.0 else 0.0) }+lab
    @Test fun experiment() {
        val s=AppState(entries=rows)
        assertNull(GgtModel.create(s.copy(config=Config(person=Person(male=false))),now))
        val m=GgtModel.create(s,now)!!
        assertEquals(35.0,m.base!!,.0001)
        assertTrue(m.older)
        assertEquals(m.windowStart,m.anchorDay)
        val recent=GgtModel.create(s.copy(entries=listOf(lab.copy(at=now.minusDays(8)))),now)!!
        assertFalse(recent.older)
        assertEquals(today.minusDays(8),recent.anchorDay)
        assertEquals(today.plusDays(1),m.start)
        assertEquals(90,m.known.size)
        assertEquals(30.0,m.known.sum(),.00001)
        assertEquals(.25,GgtModel.load(listOf(30.0)+List(26){0.0},30.0),.00001)
        assertEquals(0.0,GgtModel.load(listOf(30.0)+List(90){0.0},30.0),.00001)
        val a=m.series(List(7){0.0},30.0)
        assertEquals(.5,a.first(),.0001)
        assertTrue(a.zipWithNext().all { it.first>it.second })
        assertTrue(m.series(List(7){30.0},30.0).last()>a.first())
        val dry=List(7){0.0}
        val track=m.simulation(dry,30.0,35.0,3.0)!!
        assertEquals(98,track.size)
        assertEquals(95.0,track.first(),.00001)
        assertEquals(65.0,track[26],.00001)
        val recentTrack=recent.simulation(dry,30.0,35.0,3.0)!!
        assertEquals(1+9+7,recentTrack.size)
        assertEquals(35.0+60.0*Math.pow(2.0,-9.0/26),recentTrack.takeLast(8).first(),.00001)
        val plan=m.simulation(listOf(30.0)+dry.drop(1),30.0,35.0,3.0)!!
        assertEquals(track.take(91),plan.take(91))
        assertEquals(1.5,plan[91]-track[91],.00001)
        assertNull(m.simulation(dry,30.0,96.0,3.0))
        assertNull(m.simulation(dry,30.0,35.0,null))
        val wines=(1..28).map { Entry(type=T.ALCOHOL,at=AlcoholDay.start(today.minusDays(it.toLong()-1)),v1=35.5) }
        val example=GgtModel.create(s.copy(entries=wines+lab.copy(at=now.minusDays(27),v1=19.6)),now)!!
        assertEquals(22.3,example.simulation(dry,30.0,19.6,.25)!![28],.02)
        val band=example.corridor(dry,30.0,19.6)!!
        assertEquals(22.3,band.middle[28],.02)
        assertEquals(band.low.first(),band.high.first(),.0)
        assertTrue(band.middle.indices.all { band.low[it]<=band.middle[it] && band.middle[it]<=band.high[it] })
        val withPlan=example.corridor(List(7){30.0},30.0,19.6)!!
        assertEquals(band.middle.dropLast(7),withPlan.middle.dropLast(7))
        assertTrue(withPlan.high.last()>band.high.last())
        assertNull(example.corridor(dry,30.0,null))
        val partial=GgtModel.create(s.copy(entries=listOf(rows.first(),lab)),now)!!
        assertEquals(30.0/90,partial.mean,.00001)
        assertEquals(track,partial.simulation(dry,30.0,35.0,3.0))
        assertEquals(a,partial.series(List(7){0.0},30.0))
        assertEquals(today,GgtModel.create(s,now.withHour(11))!!.start)
        assertNull(GgtModel.create(s.copy(entries=listOf(lab.copy(v1=31.0))),now)!!.base)
    }
    @Test fun chosenHistory() {
        val prior=Entry(type=T.ALCOHOL,at=now.minusDays(7),v1=80.0)
        val full=GgtModel.create(AppState(entries=rows+prior),now)!!
        val dry=List(7){0.0}
        for(n in 1..90) {
            val day=full.start.minusDays(n.toLong())
            val m=full.from(day)
            assertEquals(full.start,m.start)
            assertEquals(day,m.windowStart)
            assertEquals(n,m.history.size)
            assertEquals(day,m.anchorDay)
            assertEquals(n+8,m.corridor(dry,30.0,m.base)!!.middle.size)
            assertEquals((if(n>=8) 110.0 else 30.0)/n,m.mean,.00001)
            assertEquals(m.series(dry,30.0).first(),GgtModel.load(m.history,30.0),.00001)
        }
        assertTrue(runCatching { full.from(full.start) }.isFailure)
        assertTrue(runCatching { full.from(full.windowStart.minusDays(1)) }.isFailure)
        val recent=GgtModel.create(AppState(entries=listOf(lab.copy(at=now.minusDays(4)))),now)!!
        assertEquals(today.minusDays(4),recent.from(today.minusDays(6)).anchorDay)
        assertTrue(recent.from(today).older)
        assertEquals(today,recent.from(today).anchorDay)
    }
    @Test fun oneLpa() {
        val recent=Entry(type=T.LPA_NMOL,at=now,v1=86.0)
        val old=Entry(type=T.LPA_MG,at=now.minusDays(2),v1=26.0)
        val data=OverviewData(AppState(entries=listOf(recent,old)),today,null)
        assertEquals(T.LPA_MG,data.otherLpa.single().key)
        val latest=data.labs.getValue(Overview.LPA).single()
        assertEquals(T.LPA_NMOL,latest.key)
        assertEquals(LiverTone.YELLOW,latest.tone)
        assertEquals(125.0,Overview.strip(latest)!!.cuts[2],.001)
    }
    @Test fun rangeAndB12() {
        val c=Config(units=mapOf(T.VIT_B12 to 1),folded=setOf(Overview.VIT),hiddenCards=setOf(T.TC))
        val active=Entry(type=T.HOLO_TC,at=now,v1=44.0)
        val total=Entry(type=T.VIT_B12,at=now,v1=500.0)
        fun last(k:String,vararg entries:Entry):LiverPoint? {
            val d=OverviewData(AppState(config=c,entries=entries.toList()),today,null)
            return Overview.vitaminLatest(k,d.labs,c)
        }
        val estimated=last(T.VIT_B12,active)!!
        assertNotNull(Overview.strip(estimated))
        assertEquals(LiverTone.RED,estimated.tone)
        assertEquals(176.0,last(T.VIT_B12,active,total.copy(at=now.minusDays(1)))!!.value,.0001)
        assertEquals(369.0,last(T.VIT_B12,active,total)!!.value,.0001)
        assertNull(last(T.HOLO_TC,total,active.copy(at=now.minusDays(1))))
        assertEquals(LiverTone.YELLOW,last(T.HOLO_TC,active)!!.tone)
        val saved=Backup.parse(Backup.create(AppState(config=c))).config
        assertEquals(c.folded,saved.folded)
        assertEquals(c.hiddenCards,saved.hiddenCards)
        assertEquals(today.minusDays(6),PeriodChoice(7).start(today))
        assertEquals(today.minusYears(3).plusDays(1),PeriodChoice(0,3).start(today))
        assertEquals(3,Overview.groups.getValue(Overview.OX).size)
        val p=Overview.strip(Liver.evaluate(rows,c,today.minusYears(2),today).latest("GGT")!!)!!
        assertEquals(.88f,p.position(300.0),.0001f)
        assertEquals(.51f,p.position(60.0),.0001f)
    }
}
