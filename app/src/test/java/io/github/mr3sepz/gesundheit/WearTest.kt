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
        return WearO2.read(TableReader.read(csv.toByteArray())).single()
    }

    @Test fun oneNightAndSeparateAlarmFlags() {
        val e=read(mapOf(15 to "96,60,0,0,0",16 to "93,60,7,0,0",17 to "93,60,0,0,0",
            18 to "94,60,0,0,0",24 to "98,69,0,0,0",25 to "98,95,0,0,0",
            47 to "90,72,1,1,0",48 to "92,75,0,0,1",49 to "91,70,0,0,0",
            85 to "93,70,0,0,0",86 to "92,70,0,0,0"))
        assertEquals(date.toLocalDate().plusDays(1).atStartOfDay(),e.at)
        assertEquals(3.0,e.v1!!,0.0)
        val items=e.attrs.values.toList()
        assertTrue(items[0].startsWith("Fast-Alarmniveau"))
        assertTrue(items[0].contains("Dauer · 16 s"))
        assertTrue(items[0].contains("15,0 %"))
        assertTrue(items[0].contains("Max. Bewegung · 7"))
        assertTrue(items[0].contains("O₂-Alarm laut CSV · Nein"))
        assertTrue(items[1].startsWith("Alarmniveau"))
        assertTrue(items[1].contains("Pulsalarm laut CSV · Ja"))
        assertTrue(items[1].contains("O₂-Alarm laut CSV · Ja"))
        val saved=Backup.parse(Backup.create(AppState(entries=listOf(e)))).entries
        assertEquals(e,saved.single())
        assertTrue(WearO2.changes(listOf(e),saved).isEmpty())
    }

    @Test fun noFalsePositive() {
        val low="93,80,0,0,0"
        val pair=mapOf(18 to low,20 to low)
        for(e in listOf(read(emptyMap()),read(pair,19),read(pair+(19 to "--,--,0,0,0")),
            read(mapOf(15 to "91,68,0,1,0")),read(mapOf(15 to "90,60,0,0,0",22 to "98,80,0,0,0")),
            read(mapOf(110 to "91,90,0,1,1")))) {
            assertEquals(0.0,e.v1!!,0.0)
            assertTrue(e.attrs.isEmpty())
        }
    }

    @Test fun mergeSameNight() {
        val e=read(mapOf(18 to "91,80,0,0,0")).copy(id=9)
        val other=read(mapOf(55 to "91,70,0,0,0"))
        val merged=WearO2.changes(listOf(other),listOf(e)).single()
        assertEquals(9L,merged.id)
        assertEquals(2,merged.attrs.size)
        assertTrue(WearO2.changes(listOf(e),listOf(merged)).isEmpty())
    }

    @Test fun replaceNightAndKeepExactTimes() {
        val old=read(mapOf(18 to "91,80,0,0,0",55 to "91,80,0,0,0")).copy(id=9)
        val other=read(mapOf(18 to "91,80,0,0,0"),base=date.plusDays(1)).copy(id=10)
        val fresh=read(mapOf(55 to "91,80,0,0,0"))
        assertEquals(listOf(date.plusSeconds(18*4L),date.plusSeconds(55*4L)),WearO2.eventTimes(listOf(old)))
        assertEquals(listOf(date.plusSeconds(55*4L)),WearO2.eventTimes(listOf(fresh)))
        val replaced=WearO2.changes(listOf(fresh),listOf(old,other),replace=true).single()
        assertEquals(old.id,replaced.id)
        assertEquals(fresh.attrs,replaced.attrs)
        assertEquals(1.0,replaced.v1!!,0.0)
        assertTrue(WearO2.changes(listOf(fresh),listOf(replaced,other),replace=true).isEmpty())
        val zero=WearO2.changes(listOf(read(emptyMap())),listOf(replaced,other),replace=true).single()
        assertEquals(old.id,zero.id)
        assertEquals(0.0,zero.v1!!,0.0)
        assertTrue(zero.attrs.isEmpty())
        assertEquals(listOf(zero,other).map { it.copy(id=0) },Backup.parse(Backup.create(AppState(entries=listOf(zero,other)))).entries.sortedBy { it.at })
    }

    @Test fun androidSameEventsAndTimestamps() {
        val changes=mapOf(18 to "91,80,2,1,1",55 to "91,80,0,0,0")
        // Der Tag ist absichtlich größer als 12, um eine US-Datumsinterpretation auszuschließen.
        val base=date.withDayOfMonth(23)
        val apple=read(changes,base=base)
        val android=read(changes+(110 to "- -,- -,3,0,0"),base=base,android=true)
        assertEquals(apple.at,android.at)
        assertEquals(2.0,android.v1!!,0.0)
        assertEquals(apple.v1,android.v1)
        assertEquals(WearO2.eventTimes(listOf(apple)),WearO2.eventTimes(listOf(android)))
        assertEquals(apple.attrs.mapValues { it.value.substringBefore("\nO₂-Alarm laut CSV · ") },
            android.attrs.mapValues { it.value.substringBefore("\nO₂-Alarm laut CSV · ") })
        assertTrue(android.attrs.values.all {
            it.contains("O₂-Alarm laut CSV · Nicht verfügbar") && it.contains("Pulsalarm laut CSV · Nicht verfügbar")
        })
        assertTrue(WearO2.changes(listOf(android),listOf(apple)).isEmpty())
        assertEquals(apple.attrs,WearO2.changes(listOf(apple),listOf(android)).single().attrs)
        assertEquals(android.attrs,WearO2.changes(listOf(android),listOf(apple),replace=true).single().attrs)
        assertTrue(WearO2.changes(listOf(android),listOf(android)).isEmpty())
        assertEquals(android,Backup.parse(Backup.create(AppState(entries=listOf(android)))).entries.single())
    }

    @Test fun androidMissingValuesAndGaps() {
        // Ein fehlendes Messpaar bzw. eine Zeitlücke darf nicht zu einem Ereignis verbunden werden.
        val samples=mapOf(18 to "93,80,0,0,0",20 to "93,80,0,0,0")
        assertEquals(0.0,read(samples+(19 to "- -,- -,0,0,0"),android=true).v1!!,0.0)
        assertEquals(0.0,read(samples,skip=19,android=true).v1!!,0.0)
        // 07/03 muss als 7. März interpretiert werden, nicht als 3. Juli.
        assertEquals(date.toLocalDate().plusDays(1).atStartOfDay(),read(emptyMap(),android=true).at)
        // Vorhandene, aber unvollständige Apple-Alarmspalten bleiben wie bisher gekennzeichnet.
        val apple=read(mapOf(18 to "91,80,0,--,--"))
        assertTrue(apple.attrs.values.single().contains("O₂-Alarm laut CSV · Unvollständig"))
        assertTrue(apple.attrs.values.single().contains("Pulsalarm laut CSV · Unvollständig"))
    }
}
