package io.github.mr3sepz.gesundheit.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Eine Zeile der Tabelle HHIST aus der alten App „Health Assistant“. */
data class LegacyRow(val id: Long, val at: String, val type: String, val desc: String?, val v: List<Double?>, val cond: String?, val note: String?, val importance: Int?, val stat1: String?, val stat2: String?, val times: List<Pair<String, Double>>)
data class LegacyResult(val entries: List<Entry>, val plans: List<MedPlan>, val skipped: Int, val omittedPending: Int)

object Legacy {
    fun date(s: String): LocalDateTime? = runCatching { val t = s.trim().replace(' ', 'T'); if (t.length <= 10) LocalDate.parse(t).atStartOfDay() else LocalDateTime.parse(t).withSecond(0).withNano(0) }.getOrNull()

    fun convert(rows: List<LegacyRow>, now: LocalDateTime, includePending: Boolean = true): LegacyResult {
        val out = ArrayList<Entry>(); var skipped = 0; val src = "Health Assistant"
        var omittedPending = 0
        val plans = plans(rows).map { it.copy(skipThrough = now, track = false, alert = false) }
        for (r in rows) {
            val at = date(r.at); if (at == null) { skipped++; continue }
            val note = r.note.orEmpty(); val v = r.v
            when (r.type) {
                T.MED -> { val a = r.stat1?.toIntOrNull() ?: 3
                    if (a <= 2) continue // Beginn, Dosisänderung, Ende stecken im Einnahmeplan
                    val open = a != 6 && v[3] == 1.0
                    if (open && at > now) continue // Zukünftige Termine legt der Plan neu an
                    if (open && !includePending) { omittedPending++; continue }
                    val plan = plans.firstOrNull { it.name.equals(r.desc, true) && it.start <= at && (it.end == null || it.end >= at) }
                    out += Entry(type = T.MED, at = at, v1 = v[0], v2 = v[1] ?: 1.0, note = note, source = src, attrs = buildMap {
                        put("name", r.desc.orEmpty()); put("unit", unit(r.cond)); put("status", if (a == 6) Med.SKIPPED else if (open) Med.SCHEDULED else Med.TAKEN)
                        if (plan != null) { put("plan", plan.id.toString()); put("slot", at.toString()) } }) }
                T.PRESS -> if (v[0] == null || v[1] == null) skipped++ else out += Entry(type = T.PRESS, at = at, v1 = v[0], v2 = v[1], v3 = v[2]?.takeIf { it > 0 }, note = note, source = src,
                    attrs = mapOf("arm" to if (v[3] == 1.0) "R" else "L", "cond" to (r.cond?.ifEmpty { null } ?: "RECOMMENDED"), "rhythm" to (r.importance ?: 0).coerceIn(0, 2).toString()))
                T.STOOL, T.URINE, T.NOTE -> out += Entry(type = r.type, at = at, v1 = v[0], v2 = v[1], note = note, source = src)
                else -> if (Catalog.get(r.type) != null && v[0] != null) out += Entry(type = r.type, at = at, v1 = v[0], note = note, source = src) else skipped++
            }
        }
        // Explizite Planwechsel haben Vorrang. Bei Einzelbuchungen niemals
        // aus fehlenden Tagen eine Pause oder eine dauerhafte Verordnung ableiten.
        val periods = plans.toMutableList()
        var id = (plans.maxOfOrNull { it.id } ?: 0L) + 1
        val history = out.filter { it.type == T.MED && !it.pending }
        history.groupBy { it.attrs["plan"] to it.attrs["name"].orEmpty().trim().lowercase() }.forEach { (key, records) ->
            val original = plans.find { it.id.toString() == key.first }
            val taken = records.filter { it.attrs["status"] == Med.TAKEN }.sortedBy { it.at }
            if (taken.isEmpty()) return@forEach
            if (original != null) periods.remove(original)
            val runs = mutableListOf<MutableList<Entry>>()
            for (e in taken) {
                val last = runs.lastOrNull()?.last()
                if (last == null || last.v1 != e.v1 || last.attrs["unit"] != e.attrs["unit"] ||
                    (last.v2 != e.v2 && last.at.toLocalTime() == e.at.toLocalTime())) runs.add(mutableListOf())
                runs.last().add(e)
            }
            runs.forEachIndexed { index, group ->
                val first = group.first()
                val base = original ?: MedPlan(name = first.attrs["name"].orEmpty().ifBlank { "Unbenannt" }, start = first.at, times = emptyList())
                val start = if (index == 0) base.start else first.at
                val next = runs.getOrNull(index+1)?.first()?.at
                val end = if (next != null) {
                    val boundary = if (original == null) group.last().at else next.minusMinutes(1)
                    maxOf(start, boundary)
                } else if (original != null) base.end else group.last().at
                val notes = (listOf(base.note) + group.map { it.note }).filter { it.isNotBlank() }.distinct()
                val observed = group.map { it.at.toLocalTime() to (it.v2 ?: 1.0) }.distinct()
                // Nur eindeutige Uhrzeiten übernehmen, keine tägliche Erinnerung aus Einzelwerten ableiten.
                val times = if (original == null && observed.size <= 4 && observed.distinctBy { it.first }.size == observed.size)
                    observed.sortedBy { it.first } else base.times
                periods += base.copy(id = if (index == 0 && original != null) base.id else id++, start = start, end = end,
                    dose = first.v1?.takeIf { it > 0 } ?: base.dose, unit = first.attrs["unit"].orEmpty().ifEmpty { base.unit },
                    times = times, note = notes.joinToString("\n"), track = false, alert = false, skipThrough = now)
            }
        }
        // Nur ausdrücklich gewünschte unbestätigte Termine bleiben Einzelbuchungen.
        val entries = out.filter { it.type != T.MED || it.pending }
        return LegacyResult(entries, periods.sortedBy { it.start }, skipped, omittedPending)
    }

    private fun unit(s: String?) = when (s) { null, "" -> ""; "microg", "mcg" -> "µg"; "j", "IU" -> "I.E."; else -> s }

    private fun plans(rows: List<LegacyRow>): List<MedPlan> {
        val out = ArrayList<MedPlan>(); var id = 1L
        rows.filter { it.type == T.MED && !it.desc.isNullOrBlank() }.groupBy { it.desc!!.uppercase() }.values.forEach { l ->
            var cur: MedPlan? = null
            l.mapNotNull { r -> date(r.at)?.let { it to r } }.sortedBy { it.first }.forEach { (at, r) ->
                when (r.stat1?.toIntOrNull()) {
                    0, 1 -> { cur?.let { out += it.copy(end = it.end ?: at.minusMinutes(1)) }
                        val n = r.v[4]?.takeIf { it > 0 }
                        cur = MedPlan(id++, r.desc!!, r.v[0] ?: 0.0, unit(r.cond), r.note.orEmpty(), at, null, r.stat2?.toIntOrNull() ?: 0, r.v[1]?.toInt()?.takeIf { it > 0 } ?: 8, r.v[2] ?: 1.0,
                            r.times.mapNotNull { (t, a) -> runCatching { LocalTime.parse(t.trim().padStart(5, '0')) to a }.getOrNull() },
                            if (r.v[5] == 0.0) n?.toInt() else null, if (r.v[5] == 1.0) n else null) }
                    2, 5 -> { cur?.let { out += it.copy(end = at) }; cur = null }
                }
            }
            cur?.let { out += it }
        }
        return out
    }
}
