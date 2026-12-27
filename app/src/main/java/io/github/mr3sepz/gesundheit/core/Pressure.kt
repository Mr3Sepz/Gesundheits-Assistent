package io.github.mr3sepz.gesundheit.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Zeitfenster und Regeln für die berechneten Durchschnitte. */
data class BpRules(
    val dayStart: LocalTime = LocalTime.of(6, 0),
    val nightStart: LocalTime = LocalTime.of(22, 0),
    val skipFlagged: Boolean = false,
    val weighted24h: Boolean = false,
    val delay:Int=10, val early:Int=5,
) {
    fun isNight(t: LocalTime) = if (dayStart < nightStart) t < dayStart || t >= nightStart else t >= nightStart && t < dayStart
    /** Kalendertag, zu dem eine Messung zählt: von Tagesbeginn bis Tagesbeginn. Nur für das Tagesprofil mit anschließender Nacht. Nachtmittel nutzen das Aufwachdatum. */
    fun bucket(at: LocalDateTime): LocalDate = if (at.toLocalTime() < dayStart) at.toLocalDate().minusDays(1) else at.toLocalDate()
    val nightHours: Double get() { val m = (dayStart.toSecondOfDay() - nightStart.toSecondOfDay()).let { if (it <= 0) it + 86400 else it }; return m / 3600.0 }
}

data class Mean(val sys: Double, val dia: Double, val pulse: Double?, val n: Int)

object Pressure {
    /** Für ein aussagekräftiges Langzeitprofil üblich: mindestens 20 Werte am Tag und 7 in der Nacht. */
    const val FULL_DAY = 20
    const val FULL_NIGHT = 7
    private const val MIN = 2

    fun mean(l: List<Entry>): Mean? {
        val x = l.filter { it.v1 != null && it.v2 != null }
        if (x.isEmpty()) return null
        val p = x.mapNotNull { it.v3 }.filter { it > 0 }
        return Mean(x.sumOf { it.v1!! } / x.size, x.sumOf { it.v2!! } / x.size, if (p.isEmpty()) null else p.average(), x.size)
    }

    fun usable(e: Entry, r: BpRules) = e.type == T.PRESS && e.v1 != null && e.v2 != null && !(r.skipFlagged && !e.attrs["flag"].isNullOrEmpty())

    /**
     * Berechnet Tages-, Nacht- und 24-h-Durchschnitt für jeden Tag mit genug Einzelmessungen.
     * [manual] sind von Hand eingetragene oder vom Gerät gelieferte Durchschnitte; sie haben Vorrang.
     */
    fun averages(entries: List<Entry>, r: BpRules, days: Set<LocalDate>? = null): List<Entry> {
        val manual = entries.filter { it.type in T.PRESSURES && it.type != T.PRESS && !it.calculated }
            .map { it.type to avgDay(it) }.toSet()
        val out = ArrayList<Entry>()
        val calendar=Sleep.Calendar(entries,r)
        val groups=entries.filter { usable(it,r) }.groupBy { calendar.classify(it.at) }
        val dates=groups.keys.map { if(it.second) it.first.minusDays(1) else it.first }.distinct()
        dates.forEach { day ->
            val wake=day.plusDays(1)
            val n=groups[wake to true].orEmpty()
            val d=groups[day to false].orEmpty()
            val l=d+n
            val md = if (d.size >= MIN) mean(d) else null
            val mn = if (n.size >= MIN) mean(n) else null
            fun add(type: String, m: Mean, full: Boolean) {
                val date=if(type==T.PRESS_NIGHT) wake else day
                if (type to date in manual || days!=null && date !in days) return
                out += Entry(type = type, at = stamp(type, date), v1 = m.sys, v2 = m.dia, v3 = m.pulse,
                    attrs = mapOf("calc" to "1", "n" to m.n.toString(), "full" to if (full) "1" else "0"), source = "Berechnet")
            }
            if (md != null) add(T.PRESS_DAY, md, md.n >= FULL_DAY)
            if (mn != null) add(T.PRESS_NIGHT, mn, mn.n >= FULL_NIGHT)
            if (md != null && mn != null) {
                val all = if (r.weighted24h) {
                    val wn = calendar.night(wake).v1!! / 24; val wd = 1 - wn
                    val p = if (md.pulse != null && mn.pulse != null) md.pulse * wd + mn.pulse * wn else md.pulse ?: mn.pulse
                    Mean(md.sys * wd + mn.sys * wn, md.dia * wd + mn.dia * wn, p, md.n + mn.n)
                } else mean(l)!!
                add(T.PRESS_24H, all, md.n >= FULL_DAY && mn.n >= FULL_NIGHT)
            }
        }
        return out.sortedBy { it.at }
    }

    /** Durchschnitte stehen im Tagebuch an festen Uhrzeiten ihres Tages. */
    fun stamp(type: String, day: LocalDate): LocalDateTime = when (type) {
        T.PRESS_DAY -> day.atTime(21, 57); T.PRESS_NIGHT -> day.atStartOfDay(); else -> day.atTime(23, 59)
    }
    fun avgDay(e: Entry): LocalDate = e.at.toLocalDate()

    /** Nächtlicher Abfall in Prozent (systolisch). */
    fun dip(day: Double, night: Double) = (day - night) / day * 100

    /** 0 unauffällig, 1 erhöht/hochnormal, 2/3/4 Hypertonie-Bereich Grad 1–3. Praxis-Grenzen nach ESH. */
    fun grade(s: Double, d: Double): Int = maxOf(
        when { s >= 180 -> 4; s >= 160 -> 3; s >= 140 -> 2; s >= 130 -> 1; else -> 0 },
        when { d >= 110 -> 4; d >= 100 -> 3; d >= 90 -> 2; d >= 85 -> 1; else -> 0 })
    val gradeNames = listOf("Unauffälliger Bereich", "Hochnormaler Bereich", "Bereich Hypertonie Grad 1", "Bereich Hypertonie Grad 2", "Bereich Hypertonie Grad 3")

    /** Aktueller Blutdruck wie in der alten App: Mittel der Tagesmittel aus den letzten [days] Tagen mit Messungen. */
    fun current(entries: List<Entry>, until: LocalDateTime, days: Int = 6, from: LocalDateTime = until.minusYears(1), arm: String? = null): Mean? {
        val byDay = entries.filter { it.type == T.PRESS && it.v1 != null && it.v2 != null && it.at <= until && it.at >= from &&
            (it.attrs["cond"] ?: "RECOMMENDED") in setOf("RECOMMENDED", "AUTO") && (arm == null || it.attrs["arm"] == arm) }
            .groupBy { it.at.toLocalDate() }.toSortedMap(compareByDescending { it }).values.take(days).mapNotNull { mean(it) }
        if (byDay.isEmpty()) return null
        val p = byDay.mapNotNull { it.pulse }
        return Mean(byDay.map { it.sys }.average(), byDay.map { it.dia }.average(), if (p.isEmpty()) null else p.average(), byDay.sumOf { it.n })
    }
}
