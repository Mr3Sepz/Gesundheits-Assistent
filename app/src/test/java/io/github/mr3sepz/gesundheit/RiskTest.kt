package io.github.mr3sepz.gesundheit

import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.Config
import io.github.mr3sepz.gesundheit.data.AppState
import io.github.mr3sepz.gesundheit.data.Backup
import org.junit.Assert.*
import org.junit.Test
import java.time.*
import kotlin.math.exp

class RiskTest {
    private val now = LocalDateTime.of(2040,5,1,14,0)
    private val date = now.toLocalDate()
    private val p = Person(birth=date.minusYears(60))
    private val cfg = mapOf("review" to "yes","ascvd" to "no","fh" to "no")
    private fun entry(t:String,v:Double)=Entry(type=t,at=now.minusDays(10),v1=v)
    private val sample=listOf(entry(T.TC,200.0),entry(T.HDL,50.0),entry(T.LDL,120.0),
        entry(T.PRESS,130.0).copy(v2=80.0,attrs=mapOf("cond" to "DOCTOR")),entry(T.SMOK,0.0))

    @Test fun pressureEstimateUsesDaysAndPreservesClinicalGoal() {
        val noOffice=sample.filterNot { it.type==T.PRESS }
        val home=entry(T.PRESS,110.0).copy(v2=65.0,attrs=mapOf("cond" to "AUTO"))
        val data=noOffice+home+home.copy(v1=130.0,at=home.at.plusHours(1))+
            home.copy(v1=140.0,at=home.at.plusDays(1))+
            home.copy(v1=90.0,at=home.at.withHour(2))+
            home.copy(v1=170.0,attrs=mapOf("cond" to "EXERCISE"))+
            home.copy(v1=170.0,type=T.PRESS_DAY,attrs=mapOf("calc" to "1"))
        val r=Cardio(data,p,cfg,now)
        assertTrue(r.isEstimate)
        assertEquals(130.0,r.pressureEstimate!!.systolic,.001)
        assertEquals(3,r.pressureEstimate!!.records)
        assertEquals(2,r.pressureEstimate!!.days.size)
        assertEquals(Cardio(sample,p,cfg,now).percent,r.percent)
        assertNull(r.target)
        assertNotNull(r.referenceLimit)
        assertEquals(65.0,Cardio(data,p,cfg+("target" to "65"),now).target!!,.001)
        assertEquals(2,Cardio(data+sample,p,cfg,now).pressureEstimate!!.days.size)
        assertNull(Cardio(data,p,cfg+("pick_PRESS" to "removed"),now).percent)
        assertNull(Cardio(data.filterNot { it.type==T.HDL },p,cfg,now).percent)
    }

    @Test fun dailyMeansAndTimeWindows() {
        val data=sample.filterNot { it.type==T.PRESS }
        val daily=entry(T.PRESS_DAY,125.0).copy(v2=75.0)
        val full=daily.copy(type=T.PRESS_24H,v1=115.0)
        assertEquals(125.0,Cardio(data+full+daily,p,cfg,now).pressureEstimate!!.systolic,.001)
        assertTrue(Cardio(data+full,p,cfg,now).isEstimate)
        assertNull(Cardio(data+daily.copy(type=T.PRESS_NIGHT),p,cfg,now).percent)
        val start=cfg+("start" to date.minusDays(3).toString())
        val recent=daily.copy(at=now.minusDays(1))
        val example=Cardio(data+recent,p,start,now)
        assertNotNull(example.percent)
        assertNotNull(example.currentPressure)
        val earlier=daily.copy(at=now.minusDays(150))
        val previous=Cardio(data+earlier+recent,p,start,now)
        assertTrue(previous.pressureEstimate!!.outside)
        assertEquals(listOf(earlier.at.toLocalDate(),recent.at.toLocalDate()),previous.pressureEstimate!!.days)
        assertTrue(previous.historical)
        assertNull(previous.auto)
        val office=sample.first { it.type==T.PRESS }.copy(at=now.minusDays(100))
        assertTrue(Cardio(data+office,p,cfg,now).isEstimate)
        assertTrue(Cardio(data+office.copy(at=office.at.minusDays(1)),p,cfg,now).isEstimate)
    }

    @Test fun referenceValues() {
        val x=RiskInputs(60,true,false,120.0,6.0,1.3)
        val y=x.copy(male=false)
        assertEquals(6.323048,x.score2(),.00001)
        assertEquals(3.874854,y.score2(),.00001)
        assertEquals(10.376538,x.diabetes(50,31.0,exp(4.5)),.00001)
        assertEquals(7.106731,y.diabetes(50,31.0,exp(4.5)),.00001)
        val op=x.copy(age=73,systolic=150.0,hdl=1.4)
        assertEquals(16.574060,op.older(),.00001)
        assertEquals(12.042118,op.copy(male=false).older(),.00001)
        assertEquals(23.64,RiskInputs(50,false,true,150.0,6.0,1.4).lifetime(),.006)
    }

    @Test fun categoriesAndConsent() {
        assertEquals(Tier.LOW,Tier.of(1.999,false))
        assertEquals(Tier.MODERATE,Tier.of(2.0,false))
        assertEquals(Tier.LOW,Tier.of(4.99,true))
        assertEquals(Tier.MODERATE,Tier.of(5.0,true))
        assertEquals(Tier.HIGH,Tier.of(10.0,false))
        assertEquals(Tier.VERY,Tier.of(20.0,false))
        fun age(n:Long)=Cardio(sample,p.copy(birth=date.minusYears(n)),cfg,now)
        assertNull(age(34).percent)
        assertNotNull(age(35).percent)
        assertNull(age(39).auto)
        assertEquals(Method.STANDARD,age(40).method)
        assertEquals(Method.STANDARD,age(69).method)
        assertEquals(Method.OLDER,age(70).method)
        assertNotNull(age(89).percent)
        assertNull(age(90).percent)
        val changed=Cardio(sample,p.copy(birth=date.minusYears(70)),cfg+("method" to "STANDARD"),now)
        assertTrue(changed.pending)
        assertNull(changed.percent)
        assertNull(changed.auto)
        assertNull(Cardio(sample.dropLast(1),p,cfg,now).percent)
        assertNull(Cardio(sample,p,cfg+("pick_HDL" to "deleted"),now).percent)
    }

    @Test fun priorAndCurrent() {
        val treated=p.copy(lipidTreatment=true)
        assertNull(Cardio(sample,treated,cfg,now).percent)
        val data=sample+sample.map { it.copy(at=now,v1=if(it.type==T.LDL) 60.0 else 20.0) }
        val config=Config(risk=cfg+("start" to date.minusDays(5).toString())+("target" to "65"))
        val restored=Config.fromJson(Json.obj(Json.write(config.toJson())))
        val r=Cardio(data,treated,restored.risk,now)
        assertEquals(config.risk,restored.risk)
        assertTrue(r.historical)
        assertNotNull(r.percent)
        assertEquals(50.0,r.reduction!!,.001)
        assertEquals(65.0,r.target!!,.001)
        assertEquals("↑",r.range!!.flag(65.0))
        assertEquals("✓",r.range!!.flag(64.9))
        assertEquals(Tier.VERY,Cardio(emptyList(),p,cfg+("ascvd" to "yes"),now).tier)
        assertEquals(Tier.HIGH,Cardio(sample+entry(T.EGFR,51.0),p.copy(kidney=true),cfg,now).tier)
    }

    @Test fun backupRoundTrip() {
        val alternate=entry(T.PRESS,110.0).copy(id=815,v2=70.0,attrs=mapOf("cond" to "DOCTOR"),at=now.minusDays(15))
        val config=Config(person=p,risk=cfg+("pick_PRESS" to alternate.riskKey()))
        val data=sample+alternate+entry(T.ALCOHOL,0.0)+entry(T.ALCOHOL,12.5).copy(at=now)
        val restored=Backup.parse(Backup.create(AppState(entries=data,config=config)))
        val r=Cardio(restored.entries,restored.config.person,restored.config.risk,now)
        assertEquals(110.0,r.choices.first { it.type==T.PRESS }.selected!!.v1!!,.001)
        assertEquals(listOf(0.0,12.5),restored.entries.filter { it.type==T.ALCOHOL }.map { it.v1 })
        assertTrue(Config.fromJson(emptyMap()).risk.isEmpty())
        assertFalse(Summary.compare(Summary(data,date.minusDays(30),date),null) { 0 }.any { it.first.contains("Alkohol") })
    }

    @Test fun treatmentAndDiabetes() {
        val plan=MedPlan(name="Simvastatin",start=now.minusDays(4))
        val first=Cardio(sample,p,cfg,now,listOf(plan))
        assertTrue(first.treated)
        assertNull(first.percent)
        val later=sample.map { it.copy(at=now) }
        val checked=Cardio(sample+later,p,cfg+("prior" to sample.first().riskKey()),now,listOf(plan))
        assertNotNull(checked.percent)
        assertEquals(1,checked.availablePanels.size)
        val person=p.copy(diabetes2=true)
        val settings=cfg+("diagnosis" to "54")+("damage" to "no")
        assertNull(Cardio(sample,person,settings,now).percent)
        val labs=sample+entry(T.A1C,62.0)+entry(T.EGFR,70.0)
        val diabetic=Cardio(labs,person,settings,now)
        assertEquals(Method.DM,diabetic.method)
        assertNotNull(diabetic.percent)
        val severe=Cardio(labs,person,settings+("damage" to "yes"),now)
        assertEquals(Tier.VERY,severe.tier)
        assertNull(severe.percent)
        val family=Cardio(sample,p,cfg+("fh" to "major"),now)
        assertEquals(55.0,family.auto!!,.01)
    }

    @Test fun dailyAndZoom() {
        val track=DoseTrack("Alkohol","g",date,date.plusDays(2),mapOf(date to 0.0,date.plusDays(2) to 8.5),true)
        assertNull(track.values[date.plusDays(1)])
        assertNotNull(track.values[date])
        assertNull(track.plotValue(date.plusDays(1)))
        assertEquals(0.0,track.plotValue(date)!!,0.0)
        assertEquals(date.atTime(12,0),track.start(date))
        assertEquals(date,track.dayAt(date.plusDays(1).atTime(11,59)))
        assertEquals(date.plusDays(1),track.dayAt(date.plusDays(1).atTime(12,0)))
        assertNull(track.copy(alcohol=false).plotValue(date.plusDays(1)))
        val base=Viewport(60.0,180.0)
        val wide=base.vertical(base,.5,.5,0.0)
        assertEquals(Viewport(0.0,240.0),wide)
        assertEquals(base,wide.vertical(base,2.0,.5,0.0))
        val lower=Viewport(0.0,10.0)
        assertEquals(Viewport(0.0,20.0),lower.vertical(lower,.5,.5,0.0))
    }

    @Test fun expandWindowAndKeepDaysEqual() {
        val raw=(1..12).map { entry(T.PRESS,120.0).copy(at=now.minusDays(it*6L)) }
        val data=sample+raw+raw.first().copy(v1=144.0)+raw.first().copy(at=now.minusDays(120),v1=180.0)
        val r=Cardio(data,p,cfg,now)
        assertEquals(12,r.pressureEstimate!!.days.size)
        assertEquals(13,r.pressureEstimate!!.records)
        assertEquals(121.0,r.pressureEstimate!!.systolic,.001)
        assertNotNull(r.orientation)
        assertNull(r.range)
        val few=Cardio(sample+raw.take(4),p,cfg,now)
        assertEquals(4,few.pressureEstimate!!.days.size)
        assertNotNull(few.percent)
        assertTrue(few.isEstimate)
        val office=raw.map { it.copy(attrs=mapOf("cond" to "DOCTOR")) }
        val complete=Cardio(sample+office,p,cfg,now)
        assertNotNull(complete.range)
        val historical=Cardio(sample+office,p,cfg+("start" to date.toString()),now)
        assertTrue(historical.historical)
        assertNull(historical.range)
        assertNotNull(historical.orientation)
    }

    @Test fun directAndSleep() {
        val direct=Cardio(listOf(entry(T.LDL,196.0)),p,cfg,now)
        assertEquals(Method.EXTREME,direct.method)
        assertEquals(70.0,direct.target!!,.001)
        assertTrue(direct.reason.contains("LDL"))
        val single=Cardio(listOf(entry(T.PRESS,185.0).copy(v2=95.0,attrs=mapOf("cond" to "DOCTOR"))),p,cfg,now)
        assertTrue(single.singlePressure)
        assertNotNull(single.orientation)
        assertNull(single.range)
        val old=Cardio(listOf(entry(T.LDL,196.0).copy(at=now.minusYears(2))),p,cfg,now)
        assertNull(old.range)
        assertTrue(old.oldPanel)
        val yes=Cardio(sample,p,cfg+("sleep" to "yes"),now)
        val no=Cardio(sample,p,cfg+("sleep" to "no"),now)
        assertEquals(yes.range,no.range)
        assertEquals(yes.percent,no.percent)
        assertEquals(Tier.HIGH,yes.review.apnoeaExample)
        assertNull(yes.target)
        assertNotNull(yes.orientation)
        assertEquals(65.0,Cardio(sample,p,cfg+("sleep" to "yes")+("target" to "65"),now).range!!.high!!,.001)
    }

    @Test fun historicalFullWindowKeepsLastUntreatedPanel() {
        val anchor=now.minusDays(500)
        val labs=sample.filterNot { it.type==T.PRESS }.map { it.copy(at=anchor) }
        val other=labs.filter { it.type!=T.SMOK }.flatMap {
            listOf(it.copy(at=anchor.minusYears(2),v1=it.v1!!+10),
                it.copy(at=anchor.plusDays(60),v1=it.v1!!-10))
        }
        fun day(d:Long,v:Double)=entry(T.PRESS,v).copy(at=anchor.plusDays(d),v2=70.0)
        val raw=(1L..10L).map { day(it,120.0) } + listOf(day(-365,110.0),day(365,150.0),
            day(365,130.0).copy(at=anchor.plusDays(365).plusHours(1)),
            day(-366,200.0),day(366,210.0),day(40,190.0).copy(at=anchor.plusDays(40).withHour(2)))
        val options=cfg+("start" to anchor.plusDays(2).toLocalDate().toString())
        val r=Cardio(labs+other+raw,p.copy(bpTreatment=true),options,now)
        val b=r.pressureEstimate!!
        assertEquals(12,b.days.size)
        assertEquals(13,b.records)
        assertEquals(1450.0/12,b.systolic,.0001)
        assertEquals(200.0,r.panel!!.v1!!,.001)
        assertEquals(50.0,r.choices.first { it.type==T.HDL }.selected!!.v1!!,.001)
        assertEquals(120.0,r.baseline!!,.001)
        assertEquals(58,r.age)
        assertTrue(r.historical)
        assertNotNull(r.orientation)
        assertNull(r.range)
        val few=Cardio(labs+listOf(day(1,110.0),day(240,150.0)),p,options,now)
        assertEquals(130.0,few.pressureEstimate!!.systolic,.001)
        assertTrue(few.isEstimate)
    }
}
