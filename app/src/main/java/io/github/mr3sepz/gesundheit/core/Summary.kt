package io.github.mr3sepz.gesundheit.core

import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class Stat(val n: Int, val mean: Double, val min: Double, val max: Double, val first: Double, val last: Double)

class Summary(all: List<Entry>, val from: LocalDate, val to: LocalDate) {
    val entries = all.filter { it.at.toLocalDate() in from..to }.sortedBy { it.at }
    val days = ChronoUnit.DAYS.between(from, to) + 1
    fun stat(type: String, f: (Entry) -> Double? = { it.v1 }): Stat? = entries.filter { it.type == type }.mapNotNull(f).takeIf { it.isNotEmpty() }
        ?.let { Stat(it.size, it.average(), it.min(), it.max(), it.first(), it.last()) }
    fun bp(type: String = T.PRESS, arm: String? = null): Mean? = Pressure.mean(entries.filter { it.type == type && (arm == null || it.attrs["arm"] == arm) })
    val activity = entries.filter { it.type == T.PHYSACT }.takeIf { it.isNotEmpty() }?.sumOf { it.v1 ?: 0.0 }?.div(days)
    fun counts(type: String, names: List<String>) = entries.filter { it.type == type }.groupingBy { it.v1?.toInt() ?: 0 }.eachCount().toSortedMap().map { names.getOrElse(it.key) { "?" } to it.value }

    data class Row(val label: String, val a: String, val b: String, val diff: String)
    companion object {
        fun compare(a: Summary, b: Summary?, unitOf: (String) -> Int): List<Pair<String, List<Row>>> {
            fun num(l: String, x: Double?, y: Double?, d: Int): Row? = if (x == null && y == null) null else
                Row(l, x?.let { fmt(it, d) } ?: "–", y?.let { fmt(it, d) } ?: "–", if (x != null && y != null) (if (x - y > 0) "+" else "") + fmt(x - y, d) else "")
            fun bpRow(l: String, x: Mean?, y: Mean?): Row? = if (x == null && y == null) null else Row(l, x?.let { "${fmt(it.sys)}/${fmt(it.dia)}" } ?: "–", y?.let { "${fmt(it.sys)}/${fmt(it.dia)}" } ?: "–",
                if (x != null && y != null) String.format(java.util.Locale.GERMANY, "%+.0f/%+.0f", x.sys - y.sys, x.dia - y.dia) else "")
            val out = ArrayList<Pair<String, List<Row>>>()
            fun sec(t: String, r: List<Row?>) { r.filterNotNull().takeIf { it.isNotEmpty() }?.let { out += t to it } }
            sec("Blutdruck (mmHg)", listOf(bpRow("Ø aller Messungen", a.bp(), b?.bp()), bpRow("Ø Tag", a.bp(T.PRESS_DAY), b?.bp(T.PRESS_DAY)), bpRow("Ø Nacht", a.bp(T.PRESS_NIGHT), b?.bp(T.PRESS_NIGHT)),
                bpRow("Ø 24 Stunden", a.bp(T.PRESS_24H), b?.bp(T.PRESS_24H)), bpRow("Linker Arm", a.bp(arm = "L"), b?.bp(arm = "L")), bpRow("Rechter Arm", a.bp(arm = "R"), b?.bp(arm = "R")),
                num("Höchster syst. Wert", a.stat(T.PRESS)?.max, b?.stat(T.PRESS)?.max, 0), num("Niedrigster syst. Wert", a.stat(T.PRESS)?.min, b?.stat(T.PRESS)?.min, 0), num("Anzahl Messungen", a.stat(T.PRESS)?.n?.toDouble(), b?.stat(T.PRESS)?.n?.toDouble(), 0)))
            sec("Puls (pro Minute)", listOf(num("Durchschnitt", a.bp()?.pulse, b?.bp()?.pulse, 0), num("Linker Arm", a.bp(arm = "L")?.pulse, b?.bp(arm = "L")?.pulse, 0), num("Rechter Arm", a.bp(arm = "R")?.pulse, b?.bp(arm = "R")?.pulse, 0)))
            Catalog.get(T.WEIGHT)!!.unit(unitOf(T.WEIGHT)).let { u -> val x = a.stat(T.WEIGHT); val y = b?.stat(T.WEIGHT); fun c(v: Double?) = v?.let { u.fromBase(it) }
                sec("Gewicht (${u.label})", listOf(num("Anfang", c(x?.first), c(y?.first), 1), num("Ende", c(x?.last), c(y?.last), 1), num("Kleinster Wert", c(x?.min), c(y?.min), 1), num("Größter Wert", c(x?.max), c(y?.max), 1))) }
            sec("Bewegung", listOf(num("Minuten pro Tag", a.activity, b?.activity, 0)))
            for (m in Catalog.all) { if (m.kind != Kind.VALUE || m.id in setOf(T.WEIGHT, T.HEIGHT,T.ALCOHOL,T.WEAR)) continue
                val u = m.unit(unitOf(m.id)); val x = a.stat(m.id); val y = b?.stat(m.id); fun c(v: Double?) = v?.let { u.fromBase(it) }
                val warning=m.id==T.SLEEP && (a.entries+b?.entries.orEmpty()).any { it.type==T.SLEEP && it.source==Sleep.DEFAULT }
                sec("${m.name} (${u.label})", listOf(num("Durchschnitt", c(x?.mean), c(y?.mean), u.decimals), num("Letzter Wert", c(x?.last), c(y?.last), u.decimals),if(warning) Row(Sleep.WARNING,"","","") else null)) }
            for ((t, n, title) in listOf(Triple(T.STOOL, Catalog.stool, "Stuhlgang"), Triple(T.URINE, Catalog.urine, "Wasserlassen"))) { val x = a.counts(t, n).toMap(); val y = b?.counts(t, n)?.toMap().orEmpty()
                sec("$title (Anzahl)", n.filter { it in x || it in y }.map { num(it, (x[it] ?: 0).toDouble(), if (b == null) null else (y[it] ?: 0).toDouble(), 0) }) }
            return out
        }
    }
}
