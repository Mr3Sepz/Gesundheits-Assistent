package io.github.mr3sepz.gesundheit

import io.github.mr3sepz.gesundheit.core.*
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.time.*
import java.util.zip.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Alle Werte in diesen Tests sind erfunden. */
class CoreTest {
    private val now = LocalDateTime.of(2030, 1, 10, 12, 0)
    private fun bp(t: String, s: Int, d: Int, p: Int = 60, a: Map<String, String> = emptyMap()) = Entry(type = T.PRESS, at = LocalDateTime.parse(t), v1 = s.toDouble(), v2 = d.toDouble(), v3 = p.toDouble(), attrs = a)

    // Aufbau wie ein Uhren-Export: unsichtbares Zeichen vor dem Datum, „--“ für leer, Komma im Datum
    private val watch = "Datum und Uhrzeit,Systolisch (mmHg),Diastolisch (mmHg),Herzfrequenz (bpm),Ergebnisse,Aktivitäten vor der Messung auswählen,Datenquelle,Hinweis\n" +
        "\"\u200b02.01.2030, 03:10\",100,50,40,Normal,--,Testuhr,--\n\"\u200b02.01.2030, 01:10\",110,60,50,Normal,--,Testuhr,Bewegung. Wert ungenau.\n" +
        "\"\u200b01.01.2030, 20:00\",120,70,60,Normal,--,Testuhr,--\n\"\u200b01.01.2030, 08:00\",130,80,70,Normal,Kaffee,Testuhr,--\n"

    @Test fun watchImport() {
        val t = TableReader.read(watch.toByteArray()); val p = Importer.suggest(t); val r = Importer.run(t, p)
        assertEquals(4, r.entries.size); assertTrue(r.errors.isEmpty())
        val e = r.entries[0]; assertEquals(LocalDateTime.of(2030, 1, 2, 3, 10), e.at); assertEquals(100.0, e.v1!!, 0.0); assertEquals(50.0, e.v2!!, 0.0); assertEquals(40.0, e.v3!!, 0.0)
        assertEquals("Testuhr", e.source); assertNull(e.attrs["flag"]); assertNotNull(r.entries[1].attrs["flag"]); assertEquals("Kaffee", r.entries[3].attrs["act"])
        assertEquals(4, Importer.run(t, p, r.entries).duplicates)
        assertEquals(p, ImportProfile.fromJson(Json.obj(Json.write(p.toJson()))))
    }

    @Test fun overlappingWatchImportKeepsOnlyNewReadings() {
        val t = TableReader.read(watch.toByteArray())
        val p = Importer.suggest(t)
        val half = Importer.run(t.copy(rows=t.rows.take(2)),p).entries
        val rest = Importer.run(t,p,half)
        assertEquals(2,rest.duplicates)
        assertEquals(2,rest.entries.size)
        val all = half + rest.entries
        val calculated = Pressure.averages(all,BpRules(),Importer.affectedDays(rest.entries,BpRules()))
        assertEquals(115.0,calculated.first { it.type==T.PRESS_24H }.v1!!,0.0)
        assertEquals(4,Importer.run(t,p,all+calculated).duplicates)
    }

    @Test fun averages() {
        val t = TableReader.read(watch.toByteArray()); val e = Importer.run(t, Importer.suggest(t)).entries
        val a = Pressure.averages(e, BpRules()).associateBy { it.type }
        assertEquals(125.0, a[T.PRESS_DAY]!!.v1!!, 1e-9); assertEquals(105.0, a[T.PRESS_NIGHT]!!.v1!!, 1e-9); assertEquals(115.0, a[T.PRESS_24H]!!.v1!!, 1e-9)
        assertTrue(a.values.all { it.at.toLocalDate() == LocalDate.of(2030, 1, if(it.type==T.PRESS_NIGHT) 2 else 1) && it.calculated && it.attrs["full"] == "0" })
        // zeitgewichtet: 16 h Tag, 8 h Nacht
        assertEquals(125 * 2 / 3.0 + 105 / 3.0, Pressure.averages(e, BpRules(weighted24h = true)).first { it.type == T.PRESS_24H }.v1!!, 1e-9)
        // markierte Messung ausgeschlossen: nur noch ein Nachtwert, also kein Nacht- und kein 24-h-Wert
        assertEquals(listOf(T.PRESS_DAY), Pressure.averages(e, BpRules(skipFlagged = true)).map { it.type })
        // Eingetragener Durchschnitt hat Vorrang
        val manual = Entry(type = T.PRESS_DAY, at = LocalDateTime.of(2030, 1, 1, 10, 0), v1 = 111.0, v2 = 71.0)
        assertFalse(Pressure.averages(e + manual, BpRules()).any { it.type == T.PRESS_DAY })
    }

    @Test fun nightBoundaries() {
        val r = BpRules(); assertTrue(r.isNight(LocalTime.of(22, 0))); assertTrue(r.isNight(LocalTime.of(5, 59))); assertFalse(r.isNight(LocalTime.of(6, 0))); assertFalse(r.isNight(LocalTime.of(21, 59)))
        val l = BpRules(LocalTime.of(8, 0), LocalTime.of(0, 30)); assertFalse(l.isNight(LocalTime.of(0, 10))); assertTrue(l.isNight(LocalTime.of(0, 30))); assertEquals(7.5, l.nightHours, 1e-9)
        assertEquals(LocalDate.of(2030, 1, 1), l.bucket(LocalDateTime.of(2030, 1, 2, 7, 59)))
    }

    @Test fun otherTables() {
        val de = TableReader.read("Gerät X\nDatum;Uhrzeit;Gewicht (kg);Körperfett (%)\n03.02.2030;07:15;70,5;20,1\n04.02.2030;07:20;abc;20,0\n".toByteArray(Charset.forName("windows-1252")))
        val r = Importer.run(de, Importer.suggest(de)); assertEquals(3, r.entries.size); assertEquals(1, r.errors.size); assertTrue(r.errors[0].startsWith("Zeile"))
        assertEquals(70.5, r.entries.first { it.type == T.WEIGHT }.v1!!, 1e-9); assertEquals(LocalTime.of(7, 15), r.entries[0].at.toLocalTime())
        val us = TableReader.read("Date\tLDL (mmol/L)\n1/2/2030 8:00 PM\t3.0\n1/25/2030 8:00 AM\t2.5\n".toByteArray())
        val u = Importer.run(us, Importer.suggest(us)).entries; assertEquals(LocalDateTime.of(2030, 1, 2, 20, 0), u[0].at); assertEquals(116.0, u[0].v1!!, 0.1)
        assertTrue(Importer.run(TableReader.read("Datum;Systolisch;Diastolisch\n01.01.2030 08:00;70;120\n".toByteArray()), ImportProfile("x", "Datum", maps = listOf(ColMap("Systolisch", "PRESS.1"), ColMap("Diastolisch", "PRESS.2")))).entries.isEmpty())
    }

    @Test fun xlsx() {
        val b = ByteArrayOutputStream(); ZipOutputStream(b).use { z ->
            fun f(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            f("xl/sharedStrings.xml", "<sst><si><t>Datum</t></si><si><t>Vitamin D (nmol/l)</t></si></sst>")
            f("xl/worksheets/sheet1.xml", "<worksheet><sheetData><row><c r=\"A1\" t=\"s\"><v>0</v></c><c r=\"B1\" t=\"s\"><v>1</v></c></row><row><c r=\"A2\"><v>47484.5</v></c><c r=\"B2\"><v>49.92</v></c></row></sheetData></worksheet>") }
        val t = TableReader.read(b.toByteArray()); val e = Importer.run(t, Importer.suggest(t)).entries.single()
        assertEquals(T.VIT_D, e.type); assertEquals(20.0, e.v1!!, 1e-6); assertEquals(LocalDateTime.of(2030, 1, 1, 12, 0), e.at)
    }

    @Test fun dates() {
        val x = LocalDateTime.of(2030, 12, 22, 9, 5)
        for (s in listOf("22.12.2030, 09:05", "2030-12-22T09:05:33", "2030/12/22 9:05", "22 Dez 2030 09:05", "Dec 22, 2030 9:05 AM", "22.12.30 09:05")) assertEquals(s, x, DateGuess.parse(s))
        assertEquals(x, DateGuess.parse("2030-12-22T08:05:00Z", zoneId = ZoneId.of("Europe/Berlin"))); assertEquals(x, DateGuess.parse("12/22/2030 09:05", DateGuess.MDY))
        assertNull(DateGuess.parse("120")); assertNull(DateGuess.parse("99.99.2030")); assertNull(DateGuess.parse("--"))
    }

    @Test fun units() {
        assertEquals(1.0, Catalog.get(T.GLUC)!!.units[1].fromBase(18.0156), 1e-6); assertEquals(38.0, Catalog.get(T.TEMP)!!.units[1].toBase(100.4), 1e-6)
        assertEquals(73.8, Catalog.get(T.VIT_B12)!!.units[1].fromBase(100.0), 1e-6)
        for (m in Catalog.builtIn) for (u in m.units) assertEquals(12.0, u.toBase(u.fromBase(12.0)), 1e-9)
        assertEquals(1234.5, parseNumber("1.234,5")!!, 0.0); assertEquals(1234.5, parseNumber("1,234.5")!!, 0.0)
        assertEquals(Catalog.builtIn.size, Catalog.builtIn.map { it.id }.toSet().size)
    }

    @Test fun separateB12MeasurementsAndDisplayEstimate() {
        val total = Entry(type=T.VIT_B12, at=now, v1=400.0, attrs=mapOf("ref" to LabRange("Indiv", 200.0, 900.0).encode()))
        val holo = Entry(type=T.HOLO_TC, at=now.plusDays(2), v1=60.0, attrs=mapOf("ref" to LabRange("Indiv", 30.0, 120.0).encode()))
        assertTrue(T.VIT_B12 in Catalog.primaryVitamins && T.HOLO_TC in Catalog.primaryVitamins)
        assertEquals(295.2, B12Overview.totalPmol(total)!!, 1e-9)
        assertEquals(240.0, B12Overview.totalPmol(holo)!!, 1e-9)
        assertEquals(60.0, holo.v1!!, 0.0)
        assertEquals(400.0, total.v1!!, 0.0)
        assertEquals("✓", LabRange.decode(holo.attrs["ref"])!!.flag(holo.v1!!))
        assertEquals("✓", LabRange.decode(total.attrs["ref"])!!.flag(total.v1!!))
        assertNull(B12Overview.totalPmol(holo.copy(v1=null)))
        assertNull(B12Overview.totalPmol(Entry(type=T.VIT_D, at=now, v1=20.0)))
    }

    @Test fun b12FilterAndIndividualUpperLimits() {
        val both = setOf(T.VIT_B12,T.HOLO_TC)
        assertEquals(setOf(T.VIT_B12),B12Overview.filters(both))
        assertEquals(both,B12Overview.expanded(B12Overview.filters(listOf(T.HOLO_TC))))
        val entries = (both + T.VIT_D).map { Entry(type=it, at=now, v1=87.0) }
        for (type in both) {
            val filter = io.github.mr3sepz.gesundheit.ui.DiaryFilter(types=setOf(type))
            assertEquals(both,filter.apply(entries,now).map { it.type }.toSet())
            val limits = LabRange("Indiv", 40.0,86.0)
            val item = Labs.snapshot(entries.first { it.type==type },mapOf(type to limits.encode()),Person())
            assertTrue(Labs.label(item,0).endsWith("↑"))
            assertEquals("↑",Labs.b12Flag(item))
            assertEquals("↓",Labs.b12Flag(item.copy(v1=39.9)))
            assertEquals("✓",Labs.b12Flag(item.copy(v1=40.0)))
            assertTrue(Labs.label(item.copy(v1=86.0),0).endsWith("✓"))
        }
        assertEquals("↑",Labs.auto(T.VIT_B12,Person(),now.toLocalDate()).flag(1055.0))
    }

    @Test fun holoReferenceBoundariesAndLegacyFallback() {
        val old = Entry(type=T.HOLO_TC,at=now,v1=45.0,attrs=mapOf("ref" to LabRange("–").encode()))
        val restored = Labs.withHoloReference(old,emptyMap(),Person())
        assertEquals(old.v1,restored.v1)
        assertTrue(Labs.label(restored,0).contains("Grenzbereich"))
        for ((value,flag) in listOf(0.0 to "↓",34.9 to "↓",35.0 to "?",50.0 to "?",50.1 to "✓",151.0 to "✓",151.1 to "↑")) {
            val fresh = Labs.snapshot(old.copy(attrs=emptyMap(),v1=value),emptyMap(),Person())
            assertEquals(flag,Labs.b12Flag(fresh))
            assertEquals(flag,Labs.b12Flag(restored.copy(v1=value)))
        }
        val custom = Labs.withHoloReference(old,mapOf(T.HOLO_TC to LabRange("Indiv",25.0,80.0).encode()),Person())
        assertEquals("✓",Labs.b12Flag(custom))
        assertEquals(custom,Labs.withHoloReference(custom,emptyMap(),Person()))
        assertEquals(old,Labs.withHoloReference(old,emptyMap(),Person(birth=now.minusYears(10).toLocalDate())))
    }

    @Test fun medication() {
        val p = MedPlan(1, "A", 5.0, track=true, alert=true, start = LocalDateTime.of(2030, 1, 9, 12, 0), times = listOf(LocalTime.of(8, 0) to 1.0, LocalTime.of(20, 0) to 0.5))
        val m = Med.missing(listOf(p), emptyList(), now, 2); assertEquals(listOf("2030-01-09T20:00", "2030-01-10T08:00", "2030-01-10T20:00", "2030-01-11T08:00", "2030-01-11T20:00"), m.map { it.at.toString() })
        assertTrue(Med.missing(listOf(p), m, now, 2).isEmpty())
        assertEquals(3, Med.doses(p.copy(limitDoses = 2.5), p.start, now.plusYears(1)).size)
        assertEquals(6, Med.doses(p.copy(mode = Med.EVERY_HOURS, everyHours = 8, limitDays = 2), p.start, now.plusYears(1)).size)
        assertEquals(listOf(9, 11, 13), Med.doses(p.copy(mode = Med.EVERY_2_DAYS, times = listOf(LocalTime.of(20, 0) to 1.0)), p.start, LocalDateTime.of(2030, 1, 14, 0, 0)).map { it.at.dayOfMonth })
        assertEquals(1.5, Med.fraction("1 1/2")!!, 0.0); assertEquals(0.5, Med.fraction("1/2")!!, 0.0); assertNull(Med.fraction("1/0"))
        assertEquals(p, MedPlan.fromJson(Json.obj(Json.write(p.toJson()))))
    }

    @Test fun indicators() {
        fun e(t: String, v: Double) = Entry(type = t, at = now.minusDays(1), v1 = v)
        val p = Person(birth = LocalDate.of(1980, 1, 1), male = true, famDiabFar = true)
        val s = Snapshot(listOf(e(T.HEIGHT, 200.0), e(T.WEIGHT, 104.0), e(T.WAIST, 95.0), bp("2030-01-09T08:00", 150, 85)), now, p)
        assertEquals(26.0, s.bmi!!, 1e-9); assertEquals(2 + 1 + 3 + 2 + 1 + 3, s.findrisc!!.points); assertEquals(2, s.findrisc!!.level)
        assertNull(Cardio(s.past,p,emptyMap(),now).percent); assertEquals(100 - 10.5 - 0.5 - 2 - 1.25, s.index!!, 1e-6)
        val m = Messages.evaluate(s).map { it.code }; assertTrue("BP_2" in m); assertFalse("BP_CRISIS" in m)
        assertTrue("BP_CRISIS" in Messages.evaluate(Snapshot(listOf(bp("2030-01-10T08:00", 185, 100)), now, p)).map { it.code })
        assertNull(Snapshot(emptyList(), now, Person()).index)
        assertFalse(Messages.evaluate(Snapshot(emptyList(), now, Person())).any { it.level > 0 })
    }

    @Test fun legacy() {
        fun row(id: Long, at: String, t: String, d: String? = null, v: List<Double?>, c: String? = null, a: String? = null, b: String? = null, times: List<Pair<String, Double>> = emptyList()) =
            LegacyRow(id, at, t, d, v + List(6 - v.size) { null }, c, null, 1, a, b, times)
        val r = Legacy.convert(listOf(row(1, "2030-01-01 08:00", "PRESS", v = listOf(120.0, 80.0, 60.0, 1.0), c = "DOCTOR"), row(2, "2030-01-01", "WEIGHT", v = listOf(70.0)),
            row(3, "2030-01-02 07:00", "MEDICINE", "ABC", listOf(5.0, null, null, 1.0, -1.0), "mg", "0", "0", listOf("8:00" to 1.0)),
            row(4, "2030-01-03 08:00", "MEDICINE", "ABC", listOf(5.0, 1.0, null, 0.0), "mg", "4"), row(5, "2030-01-05 09:00", "MEDICINE", "ABC", listOf(5.0), "mg", "2"), row(6, "kaputt", "WEIGHT", v = listOf(1.0))), now)
        assertEquals(2, r.entries.size); assertEquals(1, r.skipped); assertEquals("R", r.entries[0].attrs["arm"]); assertEquals("DOCTOR", r.entries[0].attrs["cond"]); assertEquals("1", r.entries[0].attrs["rhythm"])
        val p = r.plans.single(); assertEquals(LocalDateTime.of(2030, 1, 5, 9, 0), p.end); assertEquals(LocalTime.of(8, 0), p.times[0].first); assertFalse(p.track); assertFalse(p.alert)
    }

    @Test fun legacyPendingChoice() {
        fun row(id: Long, at: LocalDateTime, status: String, pending: Double) =
            LegacyRow(id, at.toString(), T.MED, "Test", listOf(1.0, 1.0, null, pending, null, null),
                "mg", null, null, status, "0", listOf("12:00" to 1.0, "18:00" to 1.0))
        val rows = listOf(row(1, now.minusDays(4), "0", 0.0), row(2, now.minusDays(3), "4", 0.0),
            row(3, now.minusDays(2), "6", 1.0), row(4, now.minusDays(1), "4", 1.0),
            row(5, now, "4", 1.0), row(6, now.plusHours(6), "4", 1.0))
        val all = Legacy.convert(rows, now, includePending = true)
        assertEquals(2, all.entries.count { it.pending })
        assertFalse(all.plans.single().track)
        val filtered = Legacy.convert(rows, now, includePending = false)
        assertEquals(2, filtered.omittedPending)
        assertTrue(filtered.entries.isEmpty())
        val plan = MedPlan.fromJson(Json.obj(Json.write(filtered.plans.single().toJson())))
        assertTrue(Med.missing(listOf(plan), filtered.entries, now, 7).isEmpty())
        val missing = Med.missing(listOf(plan.copy(track = true)), filtered.entries, now.plusHours(1), 7)
        assertEquals(listOf(now.plusHours(6), now.plusDays(1), now.plusDays(1).plusHours(6)), missing.map { it.at })
    }

    @Test fun exportAndSummary() {
        val l = listOf(bp("2030-01-01T08:00", 120, 80), Entry(type = T.LDL, at = now, v1 = 100.0, note = "=1+1;x"))
        val c = Exporter.csv(l) { if (it == T.LDL) 1 else 0 }; assertTrue(c, "2,59" in c); assertTrue("\"'=1+1;x\"" in c); assertTrue(";120;80;60;mmHg" in c)
        // Eigener Export lässt sich wieder einlesen
        val t = TableReader.read(Exporter.csv(l.take(1)).toByteArray()); assertEquals("01.01.2030 08:00", t.rows[0][0])
        val s = Summary.compare(Summary(l, LocalDate.of(2030, 1, 1), LocalDate.of(2030, 1, 31)), null) { 0 }; assertTrue(s.any { it.first.startsWith("Blutdruck") }); assertTrue(s.any { it.first.startsWith("LDL") })
        val g = Goal(T.WEIGHT, 70.0, LocalDate.of(2030, 1, 1), LocalDate.of(2030, 1, 21)).progress(listOf(Entry(type = T.WEIGHT, at = LocalDateTime.of(2030, 1, 1, 8, 0), v1 = 80.0), Entry(type = T.WEIGHT, at = now, v1 = 75.0)), now, Person())!!
        assertEquals(0.5, g.done, 1e-9); assertEquals(11L, g.daysLeft)
    }

    /** Regression zu 1.0.0: Zoomen bis zum vollen Ausschnitt stürzte durch Rundung ab. */
    @Test fun zoomNeverLeavesRange() {
        val r = java.util.Random(1)
        repeat(3000) {
            val lo = 1.9e9 + r.nextInt(30000000); val full = Viewport(lo - 10800, lo + r.nextInt(31536000) + 10800); var v = full
            repeat(30) { v = v.change(full, if (r.nextInt(20) == 0) 0.0 else 0.5 + r.nextDouble() * 1.5, r.nextDouble() * 1.4 - 0.2, r.nextDouble() - 0.5); assertTrue("$v in $full", v.from >= full.from && v.to <= full.to && v.span >= 3599.9) }
        }
        val f = Viewport(0.0, 100000.0); assertEquals(Viewport(25000.0, 75000.0), f.change(f, 2.0, 0.5, 0.0)); assertEquals(f, f.change(f, Double.NaN, Double.NaN, Double.NaN)); assertEquals(0.0, Viewport(25000.0, 75000.0).change(f, 1.0, 0.5, 9.0).from, 0.0)
    }

    @Test fun clipLine() {
        val p = listOf(0.0 to 0.0, 10.0 to 10.0, 20.0 to 0.0)
        assertEquals(listOf(5.0 to 5.0, 10.0 to 10.0, 15.0 to 5.0), Viewport(5.0, 15.0).clip(p)); assertEquals(listOf(2.0 to 2.0, 4.0 to 4.0), Viewport(2.0, 4.0).clip(p)); assertEquals(p, Viewport(-5.0, 25.0).clip(p)); assertTrue(Viewport(30.0, 40.0).clip(p).isEmpty())
    }

    private fun shot(d: String, ids: String, stage: String = "", due: String? = null) = Entry(type = T.VACCINE, at = LocalDate.parse(d).atTime(12, 0), attrs = buildMap { put("dis", ids); put("stage", stage); due?.let { put("due", it) } })

    @Test fun vaccineSuggestions() {
        val on = LocalDate.of(2026, 10, 20); val b80 = LocalDate.of(1980, 1, 1); val b70 = LocalDate.of(1970, 1, 1); val b50 = LocalDate.of(1950, 1, 1)
        assertEquals(LocalDate.of(2036, 10, 20), Vaccines.suggest(listOf("TET", "DIP", "PER"), "A", on, b80)!!.date); assertNull(Vaccines.suggest(listOf("TET", "DIP"), "G", on, b80)); assertNull(Vaccines.suggest(listOf("MEA"), "E", on, b80))
        assertEquals(2029, Vaccines.suggest(listOf("FSME"), "GL", on, b80)!!.date.year); assertEquals(2031, Vaccines.suggest(listOf("FSME"), "A", on, b80)!!.date.year)
        assertEquals(2029, Vaccines.suggest(listOf("FSME"), "A", on, b70, "Encepur")!!.date.year); assertEquals(2031, Vaccines.suggest(listOf("FSME"), "A", on, b70, "FSME-Immun")!!.date.year); assertEquals(2029, Vaccines.suggest(listOf("FSME"), "A", on, b50)!!.date.year)
        assertNull(Vaccines.suggest(listOf("INF"), "E", on, b80)); assertEquals(LocalDate.of(2027, 10, 1), Vaccines.suggest(listOf("INF"), "E", on, b50)!!.date); assertEquals(LocalDate.of(2027, 10, 1), Vaccines.suggest(listOf("INF"), "E", LocalDate.of(2027, 1, 10), b50)!!.date)
        assertNull(Vaccines.suggest(listOf("COV"), "E", on, LocalDate.of(1955, 1, 1))); assertEquals(2027, Vaccines.suggest(listOf("COV"), "E", on, b50)!!.date.year); assertEquals(LocalDate.of(2026, 12, 20), Vaccines.suggest(listOf("ZOS"), "G", on, b50)!!.date)
    }

    @Test fun vaccineNextAndMessages() {
        val a = shot("2020-01-10", "TET,DIP,PER", "A", "2030-01-10"); val n = Vaccines.next(listOf(a)).single()
        assertEquals(listOf("TET", "DIP"), n.ids); assertEquals(listOf(LocalDateTime.of(2029, 12, 27, 10, 0), LocalDateTime.of(2030, 1, 10, 10, 0)), Vaccines.notices(listOf(a)).map { it.first })
        assertEquals(1, Vaccines.messages(listOf(a), LocalDate.of(2030, 1, 10)).single().level); assertEquals(2, Vaccines.messages(listOf(a), LocalDate.of(2030, 1, 11)).single().level); assertTrue(Vaccines.messages(listOf(a), LocalDate.of(2029, 12, 1)).isEmpty())
        assertTrue(Vaccines.next(listOf(a, shot("2029-05-01", "TET,DIP"))).isEmpty()); assertEquals("Diphtherie", Vaccines.next(listOf(a, shot("2029-05-01", "TET"))).single().label)
        assertEquals(2, Vaccines.protection(listOf(a, shot("2010-01-01", "TET"))).first { it.id == "TET" }.count); assertTrue("Tetanus, Diphtherie, Pertussis" in Vaccines.csv(listOf(a)))
    }

    @Test fun vaccineChecklist() {
        val t = LocalDate.of(2026, 12, 22); fun c(b: Int, vararg e: Entry) = Vaccines.checklist(e.toList(), LocalDate.of(b, 1, 1), t).associate { it.title to it.ok }
        assertTrue(c(2015).isEmpty()); assertEquals(4, c(1990).size); assertEquals(3, c(1968).size); assertFalse(c(1990).values.any { it }); assertEquals(6, c(1960).size); assertEquals(8, c(1950).size)
        val x = c(1990, shot("2020-01-01", "TET,DIP,PER,POL", "A"), shot("1992-01-01", "MEA")); assertTrue(x["Tetanus und Diphtherie"]!! && x["Pertussis (Keuchhusten)"]!! && x["Poliomyelitis (Kinderlähmung)"]!!); assertFalse(x["Masern"]!!)
        assertFalse(c(1990, shot("2016-12-01", "TET,DIP"))["Tetanus und Diphtherie"]!!); assertTrue(c(1950, shot("2026-10-01", "INF"))["Influenza (Grippe)"]!!); assertFalse(c(1950, shot("2025-10-01", "INF"))["Influenza (Grippe)"]!!)
    }

    @Test fun periodsAndModes() {
        fun row(n:Long, strength:Double, status:String="4") = LegacyRow(n,now.minusDays(10-n).toString(),T.MED,"Demo",
            listOf(strength,1.0,null,0.0,null,null),"mg",null,null,status,null,emptyList())
        val result = Legacy.convert(listOf(row(1,2.0),row(2,2.0,"6"),row(5,2.0),row(6,3.0)),now,false)
        assertEquals(2,result.plans.size)
        assertEquals(0,result.entries.size)
        assertEquals(now.minusDays(4),result.plans.last().end)
        val p = Med.withTimes(MedPlan(id=4,name="Test",start=now.minusDays(1),scheme=listOf(1.0,0.0,0.5,0.25)),Med.defaults)
        assertEquals("1–0–½–¼",Med.compact(p))
        assertEquals(p,MedPlan.fromJson(Json.obj(Json.write(p.toJson()))))
        for (track in listOf(false,true)) for (alert in listOf(false,true)) {
            val plans = listOf(p.copy(track=track,alert=alert))
            val diary = Med.missing(plans,emptyList(),now,1)
            assertEquals(track,diary.isNotEmpty())
            assertEquals(alert,Med.notices(plans,diary,now).isNotEmpty())
        }
        val old = MedPlan.fromJson(Json.obj(Json.write(p.toJson() - "track" - "alert" - "scheme")))
        assertTrue(old.track && old.alert && old.scheme.isEmpty())
    }

    @Test fun monthOfDoses() {
        val records = (1..31).map { day ->
            LegacyRow(day.toLong(),LocalDateTime.of(2031,1,day,8,0).toString(),T.MED,"Test",
                listOf(2.0,0.5,null,0.0,null,null),"mg",null,null,"4",null,emptyList())
        }
        val result = Legacy.convert(records,now.plusYears(2),false)
        val p = result.plans.single()
        assertEquals(1,p.start.dayOfMonth)
        assertEquals(31,p.end!!.dayOfMonth)
        assertTrue(result.entries.isEmpty())
        assertFalse(p.track || p.alert)
        assertEquals(0.5,p.times.single().second,0.0)
    }

    @Test fun laboratory() {
        assertEquals(19,Catalog.of(Cat.LIVER).size)
        assertEquals(1.0,Catalog.get("AST")!!.unit(1).fromBase(60.0),1e-8)
        val r = LabRange("Indiv",high=9.0,strictHigh=true)
        assertEquals("↑",r.flag(9.0))
        assertEquals("✓",r.flag(8.9))
        val e = Entry(type="GGT",at=now,v1=9.0)
        val x = Labs.snapshot(e,mapOf("GGT" to r.encode()),Person())
        assertEquals(x,Labs.snapshot(x,emptyMap(),Person()))
        assertTrue("Indiv" in Exporter.csv(listOf(x)))
        assertTrue("Auto" in Labs.label(Labs.snapshot(e,emptyMap(),Person()),0))
        val table=TableReader.read("Datum;Befund;Enzym\n01.01.2030;<1:40;1,5".toByteArray(),';')
        val items=Importer.run(table,ImportProfile("Demo","Datum",maps=listOf(ColMap("Befund","ANA"),ColMap("Enzym","AST",1)))).entries
        assertEquals("<1:40",Exporter.valueText(items.first { it.type=="ANA" }))
        assertEquals(90.0,items.first { it.type=="AST" }.v1!!,0.001)
    }

    @Test fun medicationListAndSearch() {
        val a = MedPlan(name="Aven",dose=10.0,start=now,scheme=listOf(0.5,0.0,0.0,0.0))
        val b = a.copy(name="Beta",start=now.minusDays(2),times=listOf(LocalTime.NOON to 1.0))
        val c = a.copy(name="Lumo",start=now.minusDays(4),times=listOf(LocalTime.of(9,0) to 1.0))
        val items=listOf(b,c,a)
        for (q in listOf("av+lum","AV + LuM","av+ lum ","+ av +lum+")) {
            assertEquals(listOf(c,a),items.filter { PlanView.matches(it.name,q) })
        }
        assertTrue(PlanView.matches("Beta",""))
        assertEquals("5 mg",PlanView.label(a))
        assertEquals("1,25 mg",PlanView.label(a.copy(dose=5.0,scheme=listOf(0.25,0.0,0.0,0.0))))
        assertEquals("10 mg",PlanView.label(a.copy(scheme=listOf(0.5,0.0,0.5,0.0))))
        assertEquals(listOf(a,c,b),PlanView.sorted(items,true,2))
        assertEquals(listOf(c,b,a),PlanView.sorted(items,true,4))
        for (col in 0..2) {
            val first=PlanView.nextSort(-1,col)
            assertEquals(col*2,first)
            assertEquals(first+1,PlanView.nextSort(first,col))
            assertEquals(first,PlanView.nextSort(first+1,col))
        }
        val ended=listOf(a.copy(end=now.plusDays(2)),b.copy(end=now),c.copy(end=now.plusDays(1)))
        assertEquals(listOf("Beta","Lumo","Aven"),PlanView.sorted(ended,false,4).map { it.name })
        assertEquals(listOf("Aven","Beta","Lumo"),PlanView.sorted(ended,false,3).map { it.name })
    }

    @Test fun doseHistoryAndUnknownDays() {
        val d=now.toLocalDate()
        val a=MedPlan(name="Test",dose=4.0,start=d.atStartOfDay(),end=d.plusDays(1).atTime(23,59))
        val b=a.copy(start=d.plusDays(4).atStartOfDay(),end=null,times=listOf(LocalTime.NOON to 0.5))
        fun values(vararg p:MedPlan)=PlanView.track(p.toList(),"test","mg",d.minusDays(1),d.plusDays(6)).values
        val v=values(b,a)
        assertNull(v[d.minusDays(1)])
        assertEquals(4.0,v[d]!!,0.0)
        assertEquals(0.0,v[d.plusDays(2)]!!,0.0)
        assertEquals(2.0,v[d.plusDays(4)]!!,0.0)
        assertNull(values(a.copy(skipThrough=now),b)[d.plusDays(2)])
        assertNull(values(a,b.copy(unit="g"))[d.plusDays(4)])
        assertNull(values(a.copy(dose=0.0))[d])
        assertNull(values(a,a)[d])
        assertEquals(0.0,values(a.copy(mode=Med.EVERY_2_DAYS))[d.plusDays(1)]!!,0.0)
        assertEquals(12.0,values(a.copy(mode=Med.EVERY_HOURS,everyHours=8))[d]!!,0.0)
        val change=a.copy(start=d.atTime(12,0),dose=2.0,times=listOf(LocalTime.of(18,0) to 1.0))
        assertEquals(6.0,values(a.copy(end=change.start.minusMinutes(1)),change)[d]!!,0.0)
    }

    @Test fun verticalZoomAndMarkers() {
        val full=Viewport(60.0,160.0)
        val zoom=full.change(full,2.0,0.5,0.0,1.0)
        assertEquals(Viewport(85.0,135.0),zoom)
        assertEquals(Viewport(110.0,160.0),zoom.change(full,1.0,0.5,-1.0,1.0))
        assertEquals(full,zoom.change(full,0.1,0.5,0.0,1.0))
        assertEquals(listOf(4,2,2,1,1,0),listOf(15,16,30,31,60,61).map(::markerSize))
    }
}
