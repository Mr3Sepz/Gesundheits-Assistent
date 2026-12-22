package io.github.mr3sepz.gesundheit.core

import java.time.*

/** Liest Datumsangaben in den Schreibweisen, die Geräte üblicherweise exportieren. */
object DateGuess {
    const val AUTO = "AUTO"; const val DMY = "DMY"; const val MDY = "MDY"; const val YMD = "YMD"
    val orders = listOf(AUTO to "Automatisch erkennen", DMY to "Tag.Monat.Jahr", MDY to "Monat/Tag/Jahr", YMD to "Jahr-Monat-Tag")
    private val months = listOf("jan", "feb", "mär|mar|mrz", "apr", "mai|may", "jun", "jul", "aug", "sep", "okt|oct", "nov", "dez|dec").map { Regex("\\b($it)[a-zä]*\\.?") }
    private val num = Regex("\\d+")
    private val zone = Regex("(z|[+-]\\d{2}:?\\d{2})$")

    /** Entscheidet bei 05/06/2026 anhand aller Zeilen, was Tag und was Monat ist. */
    fun order(samples: List<String>): String {
        for (s in samples) { if ('/' !in s) continue; val n = num.findAll(s).map { it.value.toInt() }.take(2).toList()
            if (n.size == 2) { if (n[0] in 13..31) return DMY; if (n[1] in 13..31) return MDY } }
        return AUTO
    }

    fun parse(raw: String, order: String = AUTO, zoneId: ZoneId = ZoneId.systemDefault()): LocalDateTime? {
        var s = TableReader.clean(raw).lowercase()
        if (s.isEmpty()) return null
        if (s.all { it.isDigit() } && s.length in 10..13) return LocalDateTime.ofInstant(Instant.ofEpochMilli(if (s.length <= 10) s.toLong() * 1000 else s.toLong()), zoneId)
        s.toDoubleOrNull()?.let { d -> return if (d in 20000.0..80000.0) LocalDateTime.of(1899, 12, 30, 0, 0).plusSeconds(Math.round(d * 86400)) else null }
        val pm = Regex("(\\d|\\s)p\\.?m\\.?").containsMatchIn(s); val am = Regex("(\\d|\\s)a\\.?m\\.?").containsMatchIn(s)
        val off = if ('t' in s && ':' in s) zone.find(s)?.value else null
        if (off != null) s = s.removeSuffix(off)
        months.forEachIndexed { i, r -> if (r.containsMatchIn(s)) { s = r.replaceFirst(s, " ${i + 1} "); if (Regex("^\\s*${i + 1} ").containsMatchIn(s)) return build(s, MDY, pm, am, off, zoneId) } }
        return build(s, order, pm, am, off, zoneId)
    }

    private fun build(s: String, order: String, pm: Boolean, am: Boolean, off: String?, z: ZoneId): LocalDateTime? {
        val n = num.findAll(s).map { it.value }.toList()
        if (n.size < 3) return null
        if (n.any { it.length > 9 }) return null
        val o = when { n[0].length == 4 -> YMD; order == YMD || order == AUTO -> DMY; else -> order }
        val (a, b, c) = n.map { it.toInt() }
        var (y, m, d) = when (o) { YMD -> Triple(a, b, c); MDY -> Triple(c, a, b); else -> Triple(c, b, a) }
        if (y < 100) y += 2000
        var h = n.getOrNull(3)?.toInt() ?: 0
        if (pm && h < 12) h += 12; if (am && h == 12) h = 0
        return try {
            val t = LocalDateTime.of(y, m, d, h, n.getOrNull(4)?.toInt() ?: 0, 0)
            if (y !in 1900..2200) null
            else if (off != null) t.atOffset(if (off == "z") ZoneOffset.UTC else ZoneOffset.of(off)).atZoneSameInstant(z).toLocalDateTime() else t
        } catch (e: DateTimeException) { null }
    }

    private val timeRe = Regex("(\\d{1,2}):(\\d{2})")
    fun time(s: String): LocalTime? {
        val c = TableReader.clean(s).lowercase()
        c.toDoubleOrNull()?.let { if (it in 0.0..0.99999) return LocalTime.ofSecondOfDay(Math.round(it * 86400).coerceAtMost(86399)).withSecond(0) }
        val m = timeRe.find(c) ?: return null
        var h = m.groupValues[1].toInt(); if ("pm" in c && h < 12) h += 12; if ("am" in c && h == 12) h = 0
        return try { LocalTime.of(h, m.groupValues[2].toInt()) } catch (e: DateTimeException) { null }
    }
}
