package io.github.mr3sepz.gesundheit.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

data class MedPlan(
    val id: Long = 0, val name: String, val dose: Double = 0.0, val unit: String = "mg", val note: String = "",
    val start: LocalDateTime, val end: LocalDateTime? = null,
    val mode: Int = Med.DAILY, val everyHours: Int = 8, val amount: Double = 1.0,
    val times: List<Pair<LocalTime, Double>> = listOf(LocalTime.of(8, 0) to 1.0),
    val limitDays: Int? = null, val limitDoses: Double? = null,
    val track: Boolean = false, val alert: Boolean = false,
    val scheme: List<Double> = emptyList(),
    // Beim Altimport übersprungene Termine auch nach einem Neustart nicht nachtragen.
    val skipThrough: LocalDateTime? = null,
) {
    fun label() = name + if (dose > 0) " ${fmtShort(dose)} $unit" else ""
    fun toJson(): Map<String, Any?> = mapOf("id" to id, "name" to name, "dose" to dose, "unit" to unit, "note" to note, "start" to start.toString(), "end" to end?.toString(),
        "mode" to mode, "hours" to everyHours, "amount" to amount, "times" to times.map { mapOf("t" to it.first.toString(), "n" to it.second) }, "days" to limitDays, "doses" to limitDoses, "track" to track, "alert" to alert, "scheme" to scheme, "skipThrough" to skipThrough?.toString())
    companion object {
        @Suppress("UNCHECKED_CAST")
        fun fromJson(j: Map<String, Any?>) = MedPlan((j["id"] as? Double)?.toLong() ?: 0, j["name"] as String, j["dose"] as? Double ?: 0.0, j["unit"] as? String ?: "", j["note"] as? String ?: "",
            LocalDateTime.parse(j["start"] as String), (j["end"] as? String)?.let { LocalDateTime.parse(it) }, (j["mode"] as? Double)?.toInt() ?: 0, (j["hours"] as? Double)?.toInt() ?: 8,
            j["amount"] as? Double ?: 1.0, (j["times"] as? List<Map<String, Any?>>).orEmpty().map { LocalTime.parse(it["t"] as String) to (it["n"] as? Double ?: 1.0) },
            (j["days"] as? Double)?.toInt(), j["doses"] as? Double,
            j["track"] as? Boolean ?: true, j["alert"] as? Boolean ?: true,
            (j["scheme"] as? List<*>)?.filterIsInstance<Double>()?.takeIf { it.size == 4 }.orEmpty(),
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
        return plans.filter { it.track }.flatMap { p -> doses(p, now.minusDays(daysBack.toLong()).toLocalDate().atStartOfDay(), to)
            .filter { p.skipThrough == null || it.at > p.skipThrough }
            .filter { (p.id.toString() to it.at.toString()) !in have }
            .map { Entry(type = T.MED, at = it.at, v1 = p.dose, v2 = it.amount, attrs = mapOf("name" to p.name, "unit" to p.unit, "status" to SCHEDULED, "plan" to p.id.toString(), "slot" to it.at.toString())) } }
    }

    val defaults = listOf(8, 12, 18, 22).map { LocalTime.of(it, 0) }
    val periods = listOf("Morgens", "Mittags", "Abends", "Nachts")
    fun withTimes(p: MedPlan, hours: List<LocalTime>) = if (p.scheme.size != 4) p else
        p.copy(times = hours.zip(p.scheme).filter { it.second > 0 })
    fun portion(n: Double) = when(n) { 0.25 -> "¼"; 0.5 -> "½"; 0.75 -> "¾"; else -> fmtShort(n) }
    fun compact(p: MedPlan): String {
        if (p.mode == EVERY_HOURS) return "${portion(p.amount)} alle ${p.everyHours} h"
        val prefix = if (p.mode == EVERY_2_DAYS) "Alle 2 Tage · " else ""
        return prefix + when {
            p.scheme.isNotEmpty() -> p.scheme.joinToString("–") { portion(it) }
            p.times.isEmpty() -> "Keine Zeitangabe"
            p.times.all { it.second == 1.0 && it.first.minute == 0 } -> p.times.joinToString(" · ") { it.first.hour.toString() } + " Uhr"
            else -> p.times.joinToString(" · ") { (t,n) -> if (n == 1.0) "$t" else "${portion(n)} × $t" }
        }
    }

    // Erinnerungen ohne Protokoll existieren nur im Arbeitsspeicher.
    fun notices(plans: List<MedPlan>, entries: List<Entry>, now: LocalDateTime): List<Entry> {
        val enabled = plans.filter { it.alert }.associateBy { it.id }
        val pending = entries.filter { e -> e.pending && (e.attrs["plan"]?.toLongOrNull()?.let { enabled[it]?.track == true } ?: (e.source != "Health Assistant")) }
        return pending + enabled.values.filterNot { it.track }.flatMap { p ->
            doses(p, now.minusDays(1), now.plusDays(1)).filter { p.skipThrough == null || it.at > p.skipThrough }.map { d ->
                Entry(-p.id, T.MED, d.at, p.dose, d.amount, attrs = mapOf("name" to p.name, "unit" to p.unit))
            }
        }
    }

    fun finish(p: MedPlan): LocalDateTime? {
        val end = listOfNotNull(p.end, p.limitDays?.let { p.start.plusDays(it.toLong()).minusMinutes(1) }).minOrNull()
        val limit = p.limitDoses ?: return end
        val amounts = if (p.mode == EVERY_HOURS) listOf(p.amount) else p.times.map { it.second }
        if (amounts.isEmpty() || amounts.any { it <= 0 }) return end
        val days = (limit / amounts.sum() + 2) * when(p.mode) { EVERY_HOURS -> p.everyHours / 24.0; EVERY_2_DAYS -> 2.0; else -> 1.0 }
        if (days > 36525) return end
        return doses(p, p.start, p.start.plusDays(days.toLong()+2)).lastOrNull()?.at ?: p.start
    }
    fun active(p: MedPlan, now: LocalDateTime) = p.start <= now && (finish(p)?.let { it >= now } ?: true)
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

/** Eine Auswahl umfasst nur gleichnamige Pläne mit derselben Einheit. */
data class DoseTrack(val name: String, val unit: String, val from: LocalDate, val to: LocalDate,
                     val values: Map<LocalDate, Double>, val alcohol: Boolean = false,
                     val wear: Boolean = false, val eventTimes: List<LocalDateTime>? = null, val sleep:Map<LocalDate,Entry>?=null, val wearLabel:String="",val burden:Boolean=false,val areas:Map<LocalDateTime,Double> = emptyMap(),val quartiles:Boolean=false,val compact:Boolean=false,val events:Set<LocalDate> = values.filterValues { it>0 }.keys,val byNight:Boolean=false,val noonSlot:Boolean=false) {
    fun plotValue(day: LocalDate) = values[day]
    fun start(day: LocalDate): LocalDateTime = if(compact) day.atStartOfDay() else if(sleep!=null || noonSlot) day.minusDays(1).atTime(12,0) else if(alcohol) AlcoholDay.start(day) else day.atStartOfDay()
    fun dayAt(time: LocalDateTime): LocalDate = if(compact) time.toLocalDate() else if(sleep!=null || noonSlot) time.plusHours(12).toLocalDate() else if(alcohol) AlcoholDay.dayAt(time) else time.toLocalDate()
}

object PlanView {
    fun matches(name: String, query: String): Boolean {
        val words = query.split('+').map { it.trim() }.filter { it.isNotEmpty() }
        return words.isEmpty() || words.any { name.contains(it,ignoreCase=true) }
    }
    fun nextSort(current: Int, column: Int) = if (current == column*2) column*2+1 else column*2
    fun sorted(plans: List<MedPlan>, active: Boolean, sort: Int): List<MedPlan> {
        val names = compareBy<MedPlan> { it.name.lowercase(java.util.Locale.GERMAN) }
        if (sort<0) return plans.sortedWith(names)
        val by = when (sort/2) {
            1 -> if (active) compareBy<MedPlan> { firstTime(it) ?: LocalTime.MAX } else compareBy { it.start }
            2 -> if (active) compareBy<MedPlan> { it.start } else compareBy { Med.finish(it) }
            else -> names
        }
        val ordered = plans.sortedWith((if (sort%2 == 0) by else by.reversed()).then(names))
        return if (active && sort/2==1) ordered.sortedBy { firstTime(it)==null } else ordered
    }
    private fun firstTime(p: MedPlan) = if (p.mode == Med.EVERY_HOURS) p.start.toLocalTime() else p.times.minOfOrNull { it.first }
    fun number(v: Double) = java.math.BigDecimal.valueOf(v).round(java.math.MathContext(12)).stripTrailingZeros().toPlainString().replace('.',',')
    fun label(p: MedPlan): String {
        if (p.dose <= 0) return "–"
        val total = if (p.scheme.isEmpty()) p.dose else p.dose * p.scheme.sum()
        return if (total.isFinite()) "${number(total)} ${p.unit}".trim() else "–"
    }

    /** Summe je Kalendertag nach Plan. Fehlende Stärke, widersprüchliche Pläne
     * und Zeiten außerhalb der dokumentierten Historie bleiben ohne Wert. */
    fun track(plans: List<MedPlan>, name: String, unit: String, from: LocalDate, to: LocalDate): DoseTrack {
        val totals = sortedMapOf<LocalDate,Double>()
        val invalid = mutableSetOf<LocalDate>()
        val history = plans.filter { it.name.trim().equals(name,true) }.sortedBy { it.start }
        var previous: LocalDateTime? = null
        var previousPlan: MedPlan? = null
        for (p in history) {
            val end = Med.finish(p) ?: to.atTime(23,59,59)
            val a = maxOf(from,p.start.toLocalDate())
            val b = minOf(to,end.toLocalDate())
            val last = previous
            val prior = previousPlan
            // Keine Pausen aus lückenhaften Altimporten oder einem Wechsel der Einheit ableiten.
            if (prior != null && prior.unit == unit && prior.end == last && prior.skipThrough == null && prior.dose>0 && p.dose>0 && unit.isNotBlank() && unit!="%" &&
                p.skipThrough == null && last != null && last < p.start && p.unit == unit) {
                var day = maxOf(from,last.toLocalDate().plusDays(1))
                while (day < a && day <= to) { totals.putIfAbsent(day,0.0); day = day.plusDays(1) }
            }
            if (last == null || end>last) { previous=end; previousPlan=p }
            if (a>b) continue
            val known = p.unit == unit && p.dose>0 && unit.isNotBlank() && unit!="%" &&
                (p.mode==Med.EVERY_HOURS || p.times.isNotEmpty())
            var day = a
            while (day<=b) {
                if (!known || (last!=null && last>=p.start && day<=last.toLocalDate())) invalid += day
                else totals.putIfAbsent(day,0.0)
                day = day.plusDays(1)
            }
            if (known) for (d in Med.doses(p,a.atStartOfDay(),b.atTime(23,59,59))) {
                val date = d.at.toLocalDate()
                val total = (totals[date] ?: 0.0) + p.dose*d.amount
                if (total.isFinite()) totals[date] = total else invalid += date
            }
        }
        invalid.forEach { totals.remove(it) }
        return DoseTrack(name,unit,from,to,totals)
    }
}
