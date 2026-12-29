package io.github.mr3sepz.gesundheit.core

import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.abs

/** Alle Eintragsarten landen in derselben Form; Zahlen stehen immer in der Grundeinheit (= erste Einheit) des Messwerts. */
data class Entry(
    val id: Long = 0,
    val type: String,
    val at: LocalDateTime,
    val v1: Double? = null,
    val v2: Double? = null,
    val v3: Double? = null,
    val note: String = "",
    val attrs: Map<String, String> = emptyMap(),
    val source: String = "",
) {
    /** Von der App berechnet (nicht gemessen, nicht eingetippt). */
    internal var importOxygen: IntArray? = null // Nur bis zur Übernahme. Kein Bestandteil von copy, SQLite oder Backup.
    val calculated get() = attrs["calc"] == "1"
    val pending get() = type == T.MED && attrs["status"] == Med.SCHEDULED
}

object T {
    const val PRESS = "PRESS"; const val PRESS_DAY = "PRESS_DAY"; const val PRESS_NIGHT = "PRESS_NIGHT"; const val PRESS_24H = "PRESS_24H"
    const val WEIGHT = "WEIGHT"; const val WAIST = "WAIST"; const val HEIGHT = "HEIGHT"; const val TEMP = "TEMP"; const val FAT = "FAT"; const val WATER = "WATER"
    const val GLUC = "GLUC"; const val GLUC2H = "GLUC2H"
    const val TC = "TC"; const val LDL = "LDL"; const val HDL = "HDL"; const val TGC = "TGC"
    const val LPA_NMOL = "LPA_NMOL"; const val LPA_MG = "LPA_MG"; const val APOB = "APOB"
    const val HSCRP = "HSCRP"
    const val CAC = "CAC"
    const val SLEEP = "SLEEP_WINDOW"
    const val WEAR = "WEARO2_NIGHT"
    const val ALCOHOL = "ALCOHOL"
    const val EGFR = "EGFR"
    const val A1C = "HBA1C"
    const val UACR = "UACR"
    const val SMOK = "SMOK"; const val PHYSACT = "PHYSACT"
    const val STOOL = "FECES"; const val URINE = "URINATE"; const val NOTE = "TEXTNOTE"; const val MED = "MEDICINE"; const val VACCINE = "VACCINE"
    const val VIT_D = "VIT_D"; const val VIT_B12 = "VIT_B12"; const val HOLO_TC = "HOLO_TC"
    val PRESSURES = listOf(PRESS, PRESS_DAY, PRESS_NIGHT, PRESS_24H)
}

/** Anzeigewert = Grundwert * factor + offset */
data class MUnit(val label: String, val factor: Double = 1.0, val decimals: Int = 0, val offset: Double = 0.0) {
    fun fromBase(b: Double) = b * factor + offset
    fun toBase(v: Double) = (v - offset) / factor
    fun format(b: Double): String = String.format(Locale.GERMANY, "%.${decimals}f", fromBase(b))
}

enum class Kind { RESULT, VALUE, PRESSURE, DURATION, STOOL, URINE, NOTE, MEDICATION, VACCINE }
enum class Cat(val title: String) {
    PRESSURE("Blutdruck"), BODY("Körper"), SUGAR("Blutzucker"), LIPID("Blutfette (Lipide)"), VITAMIN("Vitamine"),
    LIVER("Galle / Leber"), LIFE("Alltag"), WEAR("WearO2"), MED("Medikamente"), VACCINE("Impfungen"), CUSTOM("Eigene Felder")
}

/** Orientierungslinie im Diagramm, in der Grundeinheit. level: 0 gut, 1 Hinweis, 2 Grenze */
data class RefLine(val value: Double, val label: String, val level: Int = 2, val series: Int = 0)

data class Metric(
    val id: String, val name: String, val cat: Cat, val units: List<MUnit>,
    val min: Double = 0.0, val max: Double = 1e6, val kind: Kind = Kind.VALUE,
    val refs: List<RefLine> = emptyList(), val hint: String = "", val short: String = name, val custom: Boolean = false,
) {
    fun unit(i: Int) = units.getOrElse(i) { units[0] }
}

fun parseNumber(s: String?): Double? {
    var t = s?.trim()?.replace("\u00a0", "")?.replace("\u200b", "")?.replace(" ", "") ?: return null
    if (t.isEmpty()) return null
    val c = t.lastIndexOf(','); val p = t.lastIndexOf('.')
    t = when {
        c >= 0 && p >= 0 -> if (c > p) t.replace(".", "").replace(',', '.') else t.replace(",", "")
        c >= 0 -> t.replace(',', '.')
        else -> t
    }
    return t.toDoubleOrNull()?.takeIf { !it.isNaN() && !it.isInfinite() }
}

fun fmt(v: Double, dec: Int = 0): String = String.format(Locale.GERMANY, "%.${dec}f", v)
fun fmtShort(v: Double): String = if (abs(v - Math.rint(v)) < 1e-9) fmt(v) else fmt(v, 2).trimEnd('0').trimEnd(',')

/** Alkohol-Tagesmenge: Der gewählte Tag beginnt um 12 Uhr (lokale Zeit). */
object AlcoholDay {
    fun start(day: java.time.LocalDate): LocalDateTime = day.atTime(12,0)
    fun dayAt(time: LocalDateTime): java.time.LocalDate = time.minusHours(12).toLocalDate()
}
