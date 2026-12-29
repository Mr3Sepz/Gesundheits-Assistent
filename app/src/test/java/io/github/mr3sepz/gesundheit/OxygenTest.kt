package io.github.mr3sepz.gesundheit

import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import io.github.mr3sepz.gesundheit.ui.*
import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test
import java.time.*

class OxygenTest {
    private val d=LocalDate.of(2040,5,7)
    private val sleep=Sleep.make(d,LocalTime.MIDNIGHT,LocalTime.of(2,0),Sleep.MANUAL)
    private fun night(vararg v:Int)=Oxi.night(d,v.mapIndexed { i,o ->
        WearO2.Sample(d.atStartOfDay().plusSeconds(i*4L),o.takeIf { it>0 },null,null,null,null)
    })
    @Test fun limits() {
        fun events(vararg v:Int)=Oxygen.compute(night(*v),sleep)!!.count
        assertEquals(1,events(98,96,92,92,92,92,92,95))
        assertEquals(0,events(98,96,92,92,92,92,92,92,95))
        assertEquals(0,events(98,95,98))
        assertEquals(0,events(98,96,0,92,95))
        assertEquals(0,events(98,97,91,95))
        assertEquals(1,events(98,*IntArray(29){97},94,97))
        assertEquals(0,events(98,*IntArray(30){97},94,97))
        assertEquals(0,OxygenScale.T90.band(5.0))
        assertEquals(1,OxygenScale.ODI.band(5.0))
    }
    @Test fun backupAndWindow() {
        val n=night(94,90,89,92,0,90,84,94)
        val saved=Oxygen.attach(n,sleep)
        val raw=Backup.parse(Backup.create(AppState(entries=listOf(saved)))).entries.single()
        val r=Oxygen.read(raw)!!
        assertEquals(Oxygen(24,4,89,1),r)
        assertEquals(150.0,r.odi,0.01)
        assertEquals(100.0/6,r.t90,0.01)
        assertNull(Oxygen.read(Sleep.make(d,LocalTime.of(1,0),LocalTime.of(2,0),Sleep.MANUAL,raw)))
        assertNull(Oxygen.read(sleep))
    }
    @Test fun compactAxis() {
        val b=d.plusDays(2)
        val s=Series("A",Color.Blue,listOf(d.atTime(3,0) to 1.0,b.atTime(4,0) to 2.0))
        val days=ChartDays(listOf(s))
        val t=days.track(DoseTrack("B","g",d,b,mapOf(d.plusDays(1) to 4.0,b to 8.0)))
        assertEquals(mapOf(d.plusDays(1) to 8.0),t.values)
        assertEquals(b.atTime(4,0),days.real(days.series(s).points.last().first))
    }
}
