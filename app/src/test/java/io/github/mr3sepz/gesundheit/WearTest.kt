package io.github.mr3sepz.gesundheit

import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class WearTest {
    private val date=LocalDateTime.of(2040,3,7,23,59,0)
    private val fmt=DateTimeFormatter.ofPattern("HH:mm:ss MMM dd uuuu",Locale.ENGLISH)
    private fun read(changes:Map<Int,String>,skip:Int?=null,base:LocalDateTime=date,android:Boolean=false):Entry {
        val csv=buildString {
            val stamp=if(android) DateTimeFormatter.ofPattern("HH:mm:ss dd/MM/uuuu",Locale.ROOT) else fmt
            if(android) append('\uFEFF')
            appendLine("Zeit,Sauerstoff Stufe,Pulsfrequenz,Bewegung"+if(android) "" else ",O2-Erinnerung,PR-Erinnerung")
            for(i in 0..110) if(i!=skip) {
                val values=changes[i] ?: "98,60,0,0,0"
                appendLine(base.plusSeconds(i*4L).format(stamp)+","+(if(android) values.split(',').take(3).joinToString(",") else values))
            }
        }
        return WearO2.legacyScan(TableReader.read(csv.toByteArray())).first.single()
    }

    // Künstliches Plateau, 98 % und 60/min im Vorlauf.
    private fun drop(at:Int=48,length:Int=6,low:Int=92,peak:Int=69,offset:Int=0):Map<Int,String> {
        val x=(at until at+length).associateWith { "$low,60,7,0,0" }.toMutableMap()
        x[at+offset]="${if(offset in 0 until length) low else 98},$peak,7,1,1"
        return x
    }
    private fun only(e:Entry)=e.attrs.values.single()
    private fun count(n:Int,e:Entry)=assertEquals(n.toDouble(),e.v1!!,0.0)

    @Test fun thresholdsAndTiming() {
        for(offset in listOf(-5,0,2)) count(1,read(drop(offset=offset)))
        for(offset in listOf(-6,3)) count(0,read(drop(offset=offset)))
        count(0,read(drop(peak=68)))
        count(0,read(drop(length=5)))
        count(1,read(drop(low=94)))
        assertTrue(read(drop(low=95)).attrs.isEmpty())
        assertTrue(read(drop(low=93,length=5)).attrs.isEmpty())
        val e=read(drop())
        val v=only(e)
        assertEquals(date.toLocalDate().plusDays(1).atStartOfDay(),e.at)
        assertTrue(WearO2.detail(v).contains("24 s"))
        assertTrue(WearO2.detail(v).contains("15,0 %"))
        assertTrue(WearO2.detail(v).contains("Max. Bewegung · 7"))
        assertEquals(67,v.substringAfter('\n').substringBefore('\n').split(';').size)
    }

    @Test fun classificationAndControls() {
        val e=read(drop(low=91,length=10)+drop(at=70,low=94,peak=75)+drop(at=98,length=3))
        count(2,e)
        assertEquals(listOf(WearO2.Grade.HIGH,WearO2.Grade.NORMAL,WearO2.Grade.OUT),e.attrs.values.map(WearO2::grade))
        assertEquals(2,WearO2.eventTimes(listOf(e)).size)
        for(f in listOf(WearO2.Filter.OUT,WearO2.Filter.HIGH,WearO2.Filter.NORMAL)) {
            count(1,WearO2.select(e,f))
            assertEquals(1,WearO2.eventTimes(listOf(e),f).size)
        }
        assertEquals(WearO2.Grade.HIGH,WearO2.grade(only(read(drop(low=91,peak=75)))))
        assertEquals(WearO2.Grade.HIGH,WearO2.grade(only(read(drop(low=94,peak=75,length=10)))))
        assertEquals(WearO2.Grade.NORMAL,WearO2.grade(only(read(drop(low=91,peak=74,length=9)))))
    }

    @Test fun sleepManualAndBackup() {
        val raw=read(drop())
        val d=raw.at.toLocalDate()
        val night=Sleep.preset(d,Config().rules)
        val late=Sleep.make(d,java.time.LocalTime.of(1,0),java.time.LocalTime.of(8,0),Sleep.MANUAL)
        val key=raw.attrs.keys.single()
        val excluded=WearO2.reassess(raw,late)
        count(0,excluded)
        assertTrue(only(excluded).contains("Schlafzeit"))
        assertEquals(raw,WearO2.reassess(excluded,night))
        val manual=WearO2.reassess(raw,night,key,WearO2.Grade.OUT)
        count(0,manual)
        val saved=Backup.parse(Backup.create(AppState(entries=listOf(manual)))).entries.single()
        assertEquals(manual,saved)
        assertEquals(saved,WearO2.prepare(raw,night,saved))
        assertEquals(saved,WearO2.reassess(saved,night))
        assertEquals(raw,WearO2.reassess(saved,night,key,null))
        val old=raw.copy(source="WearO2",attrs=mapOf(key to "Alter Text"))
        assertEquals(old,WearO2.reassess(old,night))
        assertEquals(WearO2.eventTimes(listOf(raw)),WearO2.eventTimes(listOf(old)))
    }

    @Test fun replaceAndDelete() {
        val old=read(drop()+drop(at=79,peak=66)).copy(id=9)
        val other=read(drop(),base=date.plusDays(1)).copy(id=10)
        val key=date.plusSeconds(48*4L).toString()
        val remaining=WearO2.remove(old,key)
        count(0,remaining)
        assertEquals(1,remaining.attrs.size)
        assertEquals(old,WearO2.changes(listOf(read(drop()+drop(at=79,peak=66))),listOf(remaining,other),true).single())
        val merged=WearO2.changes(listOf(read(drop())),listOf(remaining)).single()
        assertEquals(old.attrs.keys,merged.attrs.keys)
        count(1,merged)
        assertTrue(WearO2.changes(listOf(old),listOf(old),true).isEmpty())
        val zero=WearO2.changes(listOf(read(emptyMap())),listOf(old),true).single()
        count(0,zero)
        assertTrue(zero.attrs.isEmpty())
        assertEquals(9L,zero.id)
    }

    @Test fun androidAppleAndFlags() {
        val start=date.withDayOfMonth(23)
        val apple=read(drop(),base=start)
        val android=read(drop(),base=start,android=true)
        assertEquals(apple.at,android.at)
        assertEquals(WearO2.eventTimes(listOf(apple)),WearO2.eventTimes(listOf(android)))
        assertEquals(apple.v1,android.v1)
        assertTrue(only(apple).contains("O₂-Alarm laut CSV · Ja"))
        assertTrue(only(apple).contains("Pulsalarm laut CSV · Ja"))
        assertTrue(only(android).contains("O₂-Alarm laut CSV · Nicht verfügbar"))
        assertTrue(only(read(drop()+(48 to "92,69,7,--,--"))).contains("Pulsalarm laut CSV · Unvollständig"))
        assertTrue(WearO2.changes(listOf(android),listOf(apple)).isEmpty())
        assertEquals(apple,WearO2.changes(listOf(apple),listOf(android)).single())
        assertEquals(android,WearO2.changes(listOf(android),listOf(apple),true).single())
        assertEquals(date.toLocalDate().plusDays(1).atStartOfDay(),read(emptyMap(),android=true).at)
    }

    @Test fun gapsAndIncomplete() {
        for(e in listOf(read(drop(),skip=51),read(drop()+(51 to "- -,- -,3,0,0"),android=true),
            read(drop()+(51 to "--,--,3,0,0")),read(mapOf(110 to "90,77,0,1,0")),read(drop(at=18)))) {
            count(0,e)
            assertTrue(e.attrs.isNotEmpty())
            assertTrue(e.attrs.values.all { WearO2.grade(it)==WearO2.Grade.OUT })
        }
    }
}
