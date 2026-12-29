package io.github.mr3sepz.gesundheit

import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class OxiTest {
    private val day=LocalDate.of(2042,3,2)
    private val sleep=Sleep.make(day,LocalTime.MIDNIGHT,LocalTime.of(2,0),Sleep.MANUAL)
    private fun table(vararg values:Int,peak:Int=66)=Table(listOf("Zeit","Sauerstoff Stufe","Pulsfrequenz","Bewegung"),
        values.mapIndexed { i,o -> listOf("01:00:"+((i*4).toString().padStart(2,'0'))+" 02/03/2042",o.toString(),if(i==5) peak.toString() else "60","0") })
    private val sample=table(97,97,97,97,97,92,97)
    @Test fun merge() {
        val batch=WearO2.Batch()
        batch.add(sample.copy(rows=sample.rows.drop(4)))
        batch.add(sample.copy(rows=sample.rows.take(6)))
        batch.add(sample.copy(rows=sample.rows.take(6)))
        val result=batch.finish()
        assertEquals(1,batch.duplicates)
        assertEquals(WearO2.scan(sample),result)
        val conflict=WearO2.Batch()
        conflict.add(sample)
        conflict.add(table(97,97,97,97,97,93,97))
        assertTrue(conflict.finish().first.isEmpty())
        assertEquals(1,conflict.conflicts.size)
    }
    @Test fun mixedExportsAndIndependentNights() {
        val ios=Table(sample.headers+listOf("O2-Erinnerung","PR-Erinnerung"),sample.rows.map {
            listOf(it.first().take(8)+" Mar 02 2042")+it.drop(1)+listOf("1","0")
        })
        val mixed=WearO2.Batch()
        mixed.add(ios); mixed.add(sample)
        assertEquals(WearO2.scan(ios),mixed.finish())
        val batch=WearO2.Batch()
        batch.add(sample)
        batch.add(table(97,97,97,97,97,94,97))
        batch.add(sample.copy(rows=sample.rows.map { row -> row.map { it.replace("02/03/2042","03/03/2042") } }))
        assertEquals(day.plusDays(1),batch.finish().first.single().at.toLocalDate())
        assertEquals(1,batch.conflicts.size)
    }
    @Test fun areaAndBackup() {
        val e=WearO2.prepare(WearO2.read(sample).single(),sleep,null)
        assertEquals(1.0,e.v1!!,0.0)
        assertEquals(20.0/60,Oxi.bars(listOf(e)).single().second,1e-8)
        assertEquals(20.0/120,Oxi.burden(e)!!,1e-8)
        assertEquals(WearO2.Grade.HIGH,WearO2.grade(e.attrs.values.single()))
        assertEquals(e,Backup.parse(Backup.create(AppState(entries=listOf(e)))).entries.single())
        val excluded=WearO2.reassess(e,sleep,e.attrs.keys.single(),WearO2.Grade.OUT)
        assertEquals(0.0,Oxi.burden(excluded)!!,0.0)
        assertEquals(excluded,WearO2.prepare(e,sleep,excluded))
        assertEquals(0.0,Oxi.burden(WearO2.reassess(e,Sleep.make(day,LocalTime.of(3,0),LocalTime.of(7,0),Sleep.MANUAL)))!!,0.0)
        assertNull(Oxi.burden(e.copy(source="WearO2 E1")))
    }
    @Test fun thresholds() {
        val x=WearO2.read(table(97,97,97,97,97,95,97,peak=65)).single()
        assertEquals(WearO2.Grade.NORMAL,WearO2.grade(x.attrs.values.single()))
        for(t in listOf(table(97,96,97),table(97,91,97),table(97,39,97),table(97,94,95),
            sample.copy(rows=sample.rows.filterIndexed { i,_ -> i!=4 && i!=3 && i!=2 && i!=1 }))) {
            assertTrue(WearO2.read(t).single().attrs.isEmpty())
        }
        assertEquals(1,WearO2.read(table(97,93,91,98)).single().attrs.size)
    }
}
