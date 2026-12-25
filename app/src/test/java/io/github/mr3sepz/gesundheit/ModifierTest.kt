package io.github.mr3sepz.gesundheit

import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

class ModifierTest {
    private val now=LocalDateTime.of(2040,5,1,13,0)
    private val adult=Person(birth=now.minusYears(60).toLocalDate())
    private val cfg=mapOf("review" to "yes","fh" to "no","ascvd" to "no")
    private fun e(type:String,v:Double)=Entry(type=type,v1=v,at=now.minusDays(5))
    private val labs=listOf(e(T.LDL,120.0),e(T.HDL,50.0),e(T.TC,200.0),e(T.SMOK,0.0),
        e(T.PRESS,125.0).copy(v2=75.0,attrs=mapOf("cond" to "DOCTOR")))
    private fun calc(options:Map<String,String>, extra:List<Entry> = emptyList()) =
        Cardio(labs+extra,adult,cfg+options,now)

    @Test fun comparisonNeverChangesRisk() {
        val plain=calc(emptyMap())
        val changed=calc(mapOf("plaque" to "yes"))
        assertEquals(Tier.MODERATE,plain.tier)
        assertNull(changed.review.comparison)
        assertEquals(Tier.HIGH,changed.review.apnoeaExample)
        assertNull(plain.review.comparison)
        assertEquals(plain.percent,changed.percent)
        assertEquals(plain.target,changed.target)
        assertNull(changed.review.plaqueDate)
        assertEquals("yes",changed.review.plaque)
        assertNull(calc(mapOf("plaque" to "no")).review.comparison)
        assertNull(calc(mapOf("method" to "OLDER","plaque" to "small")).review.comparison)
        assertEquals(Tier.MODERATE,calc(mapOf("plaque" to "stenosis")).tier)
    }
    @Test fun clinicalTargetPriority() {
        val assigned=calc(mapOf("clinical" to "HIGH"))
        assertEquals(70.0,assigned.target!!,.001)
        assertTrue(assigned.needsHalf)
        assertEquals("Indiv",assigned.range!!.source)
        assertEquals(100.0,assigned.referenceLimit!!,.001)
        assertEquals(68.0,calc(mapOf("clinical" to "HIGH","target" to "68")).target!!,.001)
    }
    @Test fun modifiersAreIndependent() {
        val single=calc(emptyMap(),listOf(e(T.HSCRP,4.0),e(T.CAC,5.0),e(T.LPA_MG,30.0)))
        assertTrue(single.review.factors.isEmpty())
        assertEquals(2,single.review.clarification.size)
        val more=calc(mapOf("sleep" to "yes","persistent" to "yes"),
            listOf(e(T.LPA_NMOL,110.0),e(T.HEIGHT,200.0),e(T.WEIGHT,124.0)))
        assertEquals(4,more.review.factors.size)
        assertEquals(single.percent,more.percent)
    }
    @Test fun dlcnBoundaries() {
        assertEquals(listOf(0,1,1,3,3,5,5,8),listOf(154,155,190,191,250,251,324,325).map { Dlcn.ldlPoints(it.toDouble()) })
        val answers=mapOf("fh_family" to "2","fh_history" to "1","fh_exam" to "0","fh_gene" to "untested")
        assertNull(Dlcn.score(null,answers))
        assertNull(Dlcn.score(210.0,answers-"fh_family"))
        assertEquals(6,Dlcn.score(210.0,answers))
        assertEquals(14,Dlcn.score(210.0,answers+("fh_gene" to "8")))
        assertEquals("FH möglich",Dlcn.label(3))
        assertEquals("FH wahrscheinlich",Dlcn.label(8))
        assertEquals("Kriterien für sichere FH erfüllt",Dlcn.label(9))
    }
    @Test fun savedSelectionsSurviveZip() {
        val old=e(T.LDL,205.0).copy(id=18,at=now.minusDays(100))
        val values=mapOf("start" to now.minusDays(20).toLocalDate().toString(),"fh_ldl" to old.riskKey(),
            "plaque" to "small","plaqueNote" to "Test","sleep" to "no","plaqueDate" to "2039-10-10","fh_gene" to "untested",
            "fh_exam" to "0","fh_history" to "0","fh_family" to "0")
        val state=AppState(entries=labs+old,config=Config(person=adult,risk=cfg+values))
        val saved=Backup.parse(Backup.create(state))
        val r=Cardio(saved.entries,saved.config.person,saved.config.risk,now)
        assertEquals("2039-10-10",r.review.plaqueDate.toString())
        assertEquals("Test",r.settings["plaqueNote"])
        assertEquals("no",r.settings["sleep"])
        assertEquals(1,r.review.candidates.size)
        assertEquals(3,r.review.points)
        assertNull(calc(values).review.points)
        assertNull(calc(values+("fh_ldl" to labs.first().riskKey()),listOf(old)).review.points)
    }
}
