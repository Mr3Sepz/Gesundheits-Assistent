package io.github.mr3sepz.gesundheit.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Angaben zur Person, die Grenzwerte und Risikorechner brauchen. Alles freiwillig. */
data class Person(
    val birth: LocalDate? = null, val male: Boolean = true, val lowerLimits: Boolean = false,
    val diabetes1: Boolean = false, val diabetes2: Boolean = false, val everHighGlucose: Boolean = false,
    val cardio: Boolean = false, val kidney: Boolean = false, val organ: Boolean = false,
    val bpTreatment: Boolean = false, val lipidTreatment: Boolean = false,
    val arrhythmia: Boolean = false, val atrialFib: Boolean = false,
    val famCardio: Boolean = false, val famDiabClose: Boolean = false, val famDiabFar: Boolean = false,
    val vegetables: Boolean = false, val activeWork: Boolean = false,
) {
    fun age(at: LocalDate): Int? = birth?.let { ChronoUnit.YEARS.between(it, at).toInt() }
    val diabetes get() = diabetes1 || diabetes2
    val maxBmi get() = if (lowerLimits) 23.0 else 25.0
    val waistLimit get() = if (male) (if (lowerLimits) 90.0 else 94.0) else 80.0
}

class Snapshot(entries: List<Entry>, val now: LocalDateTime, val p: Person) {
    val past = entries.filter { it.at <= now }
    private val byType = past.groupBy { it.type }.mapValues { (_, l) -> l.sortedBy { it.at } }
    val age = p.age(now.toLocalDate())
    fun list(t: String) = byType[t].orEmpty()
    fun last(t: String, maxDays: Long? = null): Entry? = list(t).lastOrNull()?.takeIf { maxDays == null || it.at >= now.minusDays(maxDays) }
    fun value(t: String, maxDays: Long? = null) = last(t, maxDays)?.v1

    val height = value(T.HEIGHT)
    val weight = value(T.WEIGHT)
    val bmi: Double? = if (weight != null && height != null && height > 0) weight / (height / 100 * height / 100) else null
    val bp = Pressure.current(past, now)
    val bpMonth = Pressure.current(past, now, 60, now.minusMonths(1))
    fun activity(days: Long): Double? = if (list(T.PHYSACT).isEmpty()) null
        else list(T.PHYSACT).filter { it.at > now.minusDays(days) }.sumOf { it.v1 ?: 0.0 } / days + if (p.activeWork) 150 / 7.0 else 0.0
    val cigarettes = value(T.SMOK)
    val dailyActive get() = p.activeWork || (activity(30) ?: 0.0) >= 30

    private fun dyslipid() = p.lipidTreatment || (value(T.TC) ?: 0.0) > 190 || (value(T.LDL) ?: 0.0) > 115 || (value(T.TGC) ?: 0.0) > 150 ||
        (value(T.HDL)?.let { it < if (p.male) 40 else 46 } ?: false)

    /** Metabolisches Syndrom nach den IDF-Kriterien: Bauchfett plus mindestens zwei weitere Merkmale. */
    val metabolic: Boolean? get() {
        if (age == null || age < 18) return null
        val waist = value(T.WAIST) ?: return null
        if (waist < p.waistLimit && (bmi ?: 0.0) <= 30) return false
        val c = listOf(p.lipidTreatment || (value(T.TGC) ?: 0.0) >= 150, p.lipidTreatment || (value(T.HDL)?.let { it < if (p.male) 40 else 50 } ?: false),
            p.bpTreatment || (bp?.let { it.sys >= 130 || it.dia >= 85 } ?: false), p.diabetes || (value(T.GLUC) ?: 0.0) >= 100)
        return c.count { it } >= 2
    }

    data class Score(val points: Int, val level: Int, val text: String)

    /** FINDRISC: Fragebogen zum Risiko, in 10 Jahren Typ-2-Diabetes zu bekommen. null = Angaben fehlen. */
    val findrisc: Score? get() {
        val a = age ?: return null; val b = bmi ?: return null; val w = value(T.WAIST) ?: return null
        if (p.diabetes || a < 18) return null
        var s = when { a > 64 -> 4; a >= 55 -> 3; a >= 45 -> 2; else -> 0 }
        s += when { b > 30 -> 3; b >= 25 -> 1; else -> 0 }
        s += if (p.male) (when { w > 102 -> 4; w >= 94 -> 3; else -> 0 }) else (when { w > 88 -> 4; w >= 80 -> 3; else -> 0 })
        if (!dailyActive) s += 2
        if (!p.vegetables) s += 1
        if (p.bpTreatment) s += 2
        if (p.everHighGlucose || list(T.GLUC).any { (it.v1 ?: 0.0) >= 100 }) s += 5
        s += if (p.famDiabClose) 5 else if (p.famDiabFar) 3 else 0
        val (l, t) = when { s > 20 -> 4 to "Sehr hoch (etwa 1 von 2)"; s >= 15 -> 3 to "Hoch (etwa 1 von 3)"; s >= 12 -> 2 to "Mittel (etwa 1 von 6)"; s >= 7 -> 1 to "Leicht erhöht (etwa 1 von 25)"; else -> 0 to "Niedrig (etwa 1 von 100)" }
        return Score(s, l, t)
    }

    /** Einordnung nach der Risikomatrix aus Blutdruckbereich und Risikofaktoren (ESH/ESC 2007). */
    val cardioRisk: Score? get() {
        val b = bp ?: return null; val a = age ?: return null
        if (a < 18) return null
        val row = if (p.cardio || p.kidney) 3 else {
            var f = 0
            if (a > if (p.male) 55 else 65) f++
            if ((cigarettes ?: 0.0) > 0) f++
            if (dyslipid()) f++
            if (p.famCardio) f++
            if ((value(T.GLUC) ?: 0.0) > 101) f++
            if ((value(T.WAIST) ?: 0.0) > if (p.male) 102 else 88) f++
            if (p.organ || p.diabetes || metabolic == true || f >= 3) 2 else if (f > 0) 1 else 0
        }
        val m = arrayOf(intArrayOf(0, 0, 1, 2, 3), intArrayOf(1, 1, 2, 2, 4), intArrayOf(2, 3, 3, 3, 4), intArrayOf(4, 4, 4, 4, 4))
        val l = m[row][Pressure.grade(b.sys, b.dia)]
        return Score(l, l, listOf("Durchschnittlich", "Leicht erhöht", "Mäßig erhöht", "Hoch", "Sehr hoch")[l])
    }

    data class Part(val name: String, val minus: Double, val max: Double)

    /** Gesundheitsindex: 100 minus Abzüge. Eigene, offen gelegte Formel – kein medizinischer Test. */
    val indexParts: List<Part> get() {
        if ((age ?: 99) < 15) return emptyList()
        val o = ArrayList<Part>()
        fun add(n: String, v: Double, max: Double) { o += Part(n, v.coerceIn(0.0, max), max) }
        bp?.let { add("Blutdruck", (it.sys - 129).coerceAtLeast(0.0) * 0.5 + (it.dia - 84).coerceAtLeast(0.0) * 0.5, 40.0) }
        val ldl = value(T.LDL); val tc = value(T.TC); val tg = value(T.TGC)
        if (ldl != null || tc != null || tg != null) add("Blutfette", (if (ldl != null) (ldl - 115) / 12 else ((tc ?: 0.0) - 200) / 12).coerceIn(0.0, 5.0) + (((tg ?: 0.0) - 150) / 12).coerceIn(0.0, 5.0), 10.0)
        bmi?.let { add("BMI", if (it > p.maxBmi) (it - p.maxBmi) * 2 else if (it < 18.5) (18.5 - it) * 2 else 0.0, 10.0) }
        value(T.WAIST)?.let { add("Taille", (it - p.waistLimit) * 1.25, 10.0) }
        if (!p.diabetes) value(T.GLUC)?.let { add("Blutzucker", (it - 100) * 0.4, 10.0) }
        cigarettes?.let { add("Rauchen", if (it > 0) 5 + it * 0.75 else 0.0, 20.0) }
        activity(30)?.let { add("Bewegung", (30 - it) / 3, 10.0) }
        return o
    }
    val index: Double? get() = indexParts.takeIf { it.isNotEmpty() }?.let { 100 - it.sumOf { x -> x.minus } }

    fun bmiText(): String? = bmi?.let { b -> if ((age ?: 18) < 18) "Unter 18 gelten Altersperzentilen" else when {
        b < 16 -> "Starkes Untergewicht"; b < 18.5 -> "Untergewicht"; b < p.maxBmi -> "Normalgewicht"; b < 30 -> "Übergewicht"
        b < 35 -> "Adipositas Grad I"; b < 40 -> "Adipositas Grad II"; else -> "Adipositas Grad III" } }
}

/** Ziel mit Start, Zielwert und Zeitraum. metric = Messwert-ID oder INDEX. */
data class Target(val metric: String, val goal: Double, val from: LocalDate, val to: LocalDate) {
    data class Progress(val start: Double, val now: Double, val done: Double, val time: Double, val daysLeft: Long, val days: Long)
    fun progress(all: List<Entry>, today: LocalDateTime, p: Person): Progress? {
        fun at(t: LocalDateTime): Double? = if (metric == INDEX) Snapshot(all, t, p).index else all.filter { it.type == metric && it.at <= t }.maxByOrNull { it.at }?.v1
        val cur = at(today) ?: return null
        val start = at(from.atTime(23, 59)) ?: all.filter { it.type == metric && it.at <= today }.minByOrNull { it.at }?.v1 ?: cur
        val days = ChronoUnit.DAYS.between(from, to).coerceAtLeast(1); val gone = ChronoUnit.DAYS.between(from, today.toLocalDate()).coerceIn(0, days)
        val reached = if (goal >= start) cur >= goal else cur <= goal
        return Progress(start, cur, if (reached) 1.0 else ((cur - start) / (goal - start)).coerceIn(0.0, 1.0), gone.toDouble() / days, days - gone, days)
    }
    fun toJson() = mapOf("metric" to metric, "goal" to goal, "from" to from.toString(), "to" to to.toString())
    companion object { const val INDEX = "INDEX"
        fun fromJson(j: Map<String, Any?>) = Target(j["metric"] as String, j["goal"] as Double, LocalDate.parse(j["from"] as String), LocalDate.parse(j["to"] as String)) }
}
