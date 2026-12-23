package io.github.mr3sepz.gesundheit.core

import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

data class MedPlan(
    val id: Long = 0, val name: String, val dose: Double = 0.0, val unit: String = "mg", val note: String = "",
    val start: LocalDateTime, val end: LocalDateTime? = null,
    val mode: Int = Med.DAILY, val everyHours: Int = 8, val amount: Double = 1.0,
    val times: List<Pair<LocalTime, Double>> = listOf(LocalTime.of(8, 0) to 1.0),
    val limitDays: Int? = null, val limitDoses: Double? = null,
    // Beim Altimport übersprungene Termine auch nach einem Neustart nicht nachtragen.
    val skipThrough: LocalDateTime? = null,
) {
    fun label() = name + if (dose > 0) " ${fmtShort(dose)} $unit" else ""
    fun toJson(): Map<String, Any?> = mapOf("id" to id, "name" to name, "dose" to dose, "unit" to unit, "note" to note, "start" to start.toString(), "end" to end?.toString(),
        "mode" to mode, "hours" to everyHours, "amount" to amount, "times" to times.map { mapOf("t" to it.first.toString(), "n" to it.second) }, "days" to limitDays, "doses" to limitDoses, "skipThrough" to skipThrough?.toString())
    companion object {
        @Suppress("UNCHECKED_CAST")
        fun fromJson(j: Map<String, Any?>) = MedPlan((j["id"] as? Double)?.toLong() ?: 0, j["name"] as String, j["dose"] as? Double ?: 0.0, j["unit"] as? String ?: "", j["note"] as? String ?: "",
            LocalDateTime.parse(j["start"] as String), (j["end"] as? String)?.let { LocalDateTime.parse(it) }, (j["mode"] as? Double)?.toInt() ?: 0, (j["hours"] as? Double)?.toInt() ?: 8,
            j["amount"] as? Double ?: 1.0, (j["times"] as? List<Map<String, Any?>>).orEmpty().map { LocalTime.parse(it["t"] as String) to (it["n"] as? Double ?: 1.0) },
            (j["days"] as? Double)?.toInt(), j["doses"] as? Double,
            (j["skipThrough"] as? String)?.let { LocalDateTime.parse(it) })
    }
}

object Med {
    const val DAILY = 0; const val EVERY_HOURS = 1; const val EVERY_2_DAYS = 2
    const val SCHEDULED = "SCHEDULED"; const val TAKEN = "TAKEN"; const val SKIPPED = "SKIPPED"
    val modes = listOf("Jeden Tag", "Alle … Stunden", "Jeden 2. Tag")
    val units = listOf("mg", "g", "µg", "I.E.", "ml", "Tropfen", "Hub", "%")

    data class Dose(val at: LocalDateTime, val amount: Double)

    /** Alle Einnahmezeitpunkte des Plans im Zeitraum (beide Grenzen eingeschlossen). */
    fun doses(p: MedPlan, from: LocalDateTime, to: LocalDateTime): List<Dose> {
        val out = ArrayList<Dose>(); var used = 0.0
        val end = listOfNotNull(p.end, p.limitDays?.let { p.start.plusDays(it.toLong()).minusMinutes(1) }, to).min()
        fun take(d: Dose): Boolean { // false = Vorrat laut Plan aufgebraucht
            if (p.limitDoses != null && used + d.amount > p.limitDoses + 1e-9) return false
            used += d.amount; if (d.at >= from) out += d; return true }
        if (p.mode == EVERY_HOURS) {
            val h = p.everyHours.coerceAtLeast(1).toLong()
            var t = p.start
            if (p.limitDoses == null && from > t) t = t.plusHours(ChronoUnit.HOURS.between(t, from) / h * h)
            while (t <= end) { if (!take(Dose(t, p.amount))) break; t = t.plusHours(h) }
        } else {
            val step = if (p.mode == EVERY_2_DAYS) 2L else 1L
            var d = p.start.toLocalDate()
            if (p.limitDoses == null && from.toLocalDate() > d) d = d.plusDays(ChronoUnit.DAYS.between(d, from.toLocalDate()) / step * step)
            loop@ while (d <= end.toLocalDate()) {
                for ((t, n) in p.times.sortedBy { it.first }) { val at = d.atTime(t); if (at < p.start) continue; if (at > end) break@loop; if (!take(Dose(at, n))) break@loop }
                d = d.plusDays(step)
            }
        }
        return out
    }

    /** Neue „geplant“-Einträge, die im Tagebuch noch fehlen. */
    fun missing(plans: List<MedPlan>, entries: List<Entry>, now: LocalDateTime, daysBack: Int): List<Entry> {
        val have = entries.filter { it.type == T.MED }.mapNotNullTo(HashSet()) { e -> e.attrs["plan"]?.let { it to e.attrs["slot"] } }
        val to = now.toLocalDate().plusDays(1).atTime(23, 59)
        return plans.flatMap { p -> doses(p, now.minusDays(daysBack.toLong()).toLocalDate().atStartOfDay(), to)
            .filter { p.skipThrough == null || it.at > p.skipThrough }
            .filter { (p.id.toString() to it.at.toString()) !in have }
            .map { Entry(type = T.MED, at = it.at, v1 = p.dose, v2 = it.amount, attrs = mapOf("name" to p.name, "unit" to p.unit, "status" to SCHEDULED, "plan" to p.id.toString(), "slot" to it.at.toString())) } }
    }

    fun active(p: MedPlan, now: LocalDateTime) = p.start.toLocalDate() <= now.toLocalDate() && doses(p, now, now.plusDays(3)).isNotEmpty() || p.start > now && (p.end == null || p.end > now)

    fun describe(e: Entry): String {
        val d = e.v1?.takeIf { it > 0 }?.let { " ${fmtShort(it)} ${e.attrs["unit"] ?: ""}" } ?: ""
        val s = when (e.attrs["status"]) { SCHEDULED -> "geplant"; SKIPPED -> "ausgelassen"; else -> "genommen" }
        return "${e.attrs["name"] ?: ""}$d × ${fmtShort(e.v2 ?: 1.0)} – $s"
    }
    fun planText(p: MedPlan): String = when (p.mode) {
        EVERY_HOURS -> "alle ${p.everyHours} Stunden × ${fmtShort(p.amount)}"
        else -> (if (p.mode == EVERY_2_DAYS) "jeden 2. Tag: " else "täglich: ") + p.times.joinToString(", ") { "${it.first} × ${fmtShort(it.second)}" }
    } + (p.limitDays?.let { ", $it Tage lang" } ?: "") + (p.limitDoses?.let { ", insgesamt ${fmtShort(it)} Stück" } ?: "")

    /** Brucheingabe wie „1/2“ oder „1 1/2“. */
    fun fraction(s: String): Double? {
        val m = Regex("^\\s*(?:(\\d+)\\s+)?(\\d+)\\s*/\\s*(\\d+)\\s*$").find(s) ?: return parseNumber(s)?.takeIf { it > 0 }
        val z = m.groupValues[3].toDouble(); if (z == 0.0) return null
        return (m.groupValues[1].toDoubleOrNull() ?: 0.0) + m.groupValues[2].toDouble() / z
    }
}
