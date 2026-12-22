package io.github.mr3sepz.gesundheit.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

data class Disease(val id: String, val name: String, val alias: String = "") { val full get() = name + if (alias.isNotEmpty()) " ($alias)" else "" }

/** Impfungen: Angaben wie im Impfausweis (§ 22 IfSG), Vorschläge und Übersicht nach STIKO. */
object Vaccines {
    const val STAND = "Juli 2026"
    val diseases = listOf(
        Disease("TET", "Tetanus", "Wundstarrkrampf"), Disease("DIP", "Diphtherie"), Disease("PER", "Pertussis", "Keuchhusten"), Disease("POL", "Poliomyelitis", "Kinderlähmung"),
        Disease("MEA", "Masern"), Disease("MUM", "Mumps"), Disease("RUB", "Röteln"), Disease("VAR", "Varizellen", "Windpocken"),
        Disease("INF", "Influenza", "Grippe"), Disease("COV", "COVID-19"), Disease("FSME", "FSME", "Zecken-Hirnhautentzündung"), Disease("HAV", "Hepatitis A"), Disease("HBV", "Hepatitis B"),
        Disease("HPV", "HPV", "Humane Papillomviren"), Disease("PNE", "Pneumokokken"), Disease("ZOS", "Herpes zoster", "Gürtelrose"), Disease("RSV", "RSV"), Disease("MWY", "Meningokokken ACWY"), Disease("MENB", "Meningokokken B"), Disease("MENC", "Meningokokken C"),
        Disease("HIB", "Hib", "Haemophilus influenzae Typ b"), Disease("ROT", "Rotaviren"), Disease("RAB", "Tollwut"), Disease("YF", "Gelbfieber"), Disease("TYP", "Typhus"), Disease("JE", "Japanische Enzephalitis"), Disease("CHO", "Cholera"), Disease("DEN", "Dengue"), Disease("CHI", "Chikungunya"), Disease("MPX", "Mpox"))
    private val byId = diseases.associateBy { it.id }
    val combos = listOf(
        "Td" to listOf("TET", "DIP"), "Tdap" to listOf("TET", "DIP", "PER"), "Tdap-IPV" to listOf("TET", "DIP", "PER", "POL"), "MMR" to listOf("MEA", "MUM", "RUB"), "MMRV" to listOf("MEA", "MUM", "RUB", "VAR"),
        "Hepatitis A+B" to listOf("HAV", "HBV"), "6-fach (Säuglinge)" to listOf("TET", "DIP", "PER", "POL", "HIB", "HBV"))

    const val PRIMARY = "G"; const val PRIMARY_LAST = "GL"; const val BOOSTER = "A"; const val SINGLE = "E"
    val stages = listOf("" to "Weiß ich nicht", PRIMARY to "Grundimmunisierung, weitere Dosis folgt", PRIMARY_LAST to "Grundimmunisierung, letzte Dosis", BOOSTER to "Auffrischung", SINGLE to "Einzelne oder jährliche Impfung")

    fun ids(e: Entry): List<String> = e.attrs["dis"].orEmpty().split(',').filter { it.isNotEmpty() }
    fun due(e: Entry): LocalDate? = e.attrs["due"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    fun name(id: String) = byId[id]?.name ?: id
    fun names(e: Entry): String = (ids(e).map { name(it) } + listOfNotNull(e.attrs["other"]?.ifEmpty { null })).joinToString(", ")
    fun shots(all: List<Entry>) = all.filter { it.type == T.VACCINE }.sortedByDescending { it.at }

    data class Suggestion(val date: LocalDate, val why: String)

    /** Vorschlag für die nächste Impfung. Nur dort, wo es eine allgemeine Regel gibt; sonst null. */
    fun suggest(ids: Collection<String>, stage: String, on: LocalDate, birth: LocalDate?, product: String = ""): Suggestion? {
        val age = birth?.let { ChronoUnit.YEARS.between(it, on).toInt() }
        fun autumn(): LocalDate { val a = LocalDate.of(on.year, 10, 1); return if (a >= on.plusMonths(6)) a else a.plusYears(1) }
        val o = ArrayList<Suggestion>()
        if (stage == PRIMARY) { if ("ZOS" in ids) o += Suggestion(on.plusMonths(2), "Zweite Dosis gegen Gürtelrose nach 2 bis 6 Monaten") }
        else {
            val done = stage == BOOSTER || stage == PRIMARY_LAST && (age == null || age >= 18)
            if (done && ("TET" in ids || "DIP" in ids) && (age == null || age >= 9)) o += Suggestion(on.plusYears(10), "Auffrischung gegen Tetanus und Diphtherie nach 10 Jahren")
            if ("FSME" in ids && stage == PRIMARY_LAST) o += Suggestion(on.plusYears(3), "Erste FSME-Auffrischung nach 3 Jahren")
            if ("FSME" in ids && stage == BOOSTER) { val short = age != null && (age >= 60 || age >= 50 && "encepur" in product.lowercase()); o += Suggestion(on.plusYears(if (short) 3 else 5), if (short) "FSME-Auffrischung in deinem Alter nach 3 Jahren" else "Weitere FSME-Auffrischung nach 5 Jahren, ab 50 oder 60 Jahren je nach Impfstoff nach 3 Jahren") }
            if ("INF" in ids && age != null && age >= 60) o += Suggestion(autumn(), "Grippeimpfung ab 60 jährlich im Herbst")
            if ("COV" in ids && age != null && age >= 75) o += Suggestion(autumn(), "COVID-19-Impfung ab 75 jährlich im Herbst")
        }
        return o.minByOrNull { it.date }
    }
    /** Krankheiten, für die der Folgetermin einer Kombinationsimpfung gemeint ist. */
    private val repeated = setOf("TET", "DIP", "FSME", "INF", "COV")
    private fun meant(e: Entry): List<String> { val i = ids(e); return if (e.attrs["stage"] == PRIMARY) i else i.filter { it in repeated }.ifEmpty { i } }

    data class Next(val date: LocalDate, val ids: List<String>, val label: String)
    /** Offene Folgetermine. Ein Termin entfällt, sobald eine spätere Impfung dieselbe Krankheit abdeckt. */
    fun next(all: List<Entry>): List<Next> {
        val s = shots(all)
        return s.mapNotNull { e -> val d = due(e) ?: return@mapNotNull null
            val open = meant(e).filter { id -> s.none { it.at > e.at && id in ids(it) } }
            if (ids(e).isEmpty()) { val o = e.attrs["other"].orEmpty(); if (s.any { it.at > e.at && it.attrs["other"].equals(o, true) }) null else Next(d, listOf("X" + o.lowercase()), o) }
            else if (open.isEmpty()) null else Next(d, open, open.joinToString(", ") { name(it) }) }
            .sortedBy { it.date }.distinctBy { it.ids.toSet() }
    }
    /** Erinnert wird 14 Tage vorher und am Tag selbst, jeweils um 10 Uhr. */
    fun notices(all: List<Entry>): List<Pair<LocalDateTime, Next>> = next(all).flatMap { n -> listOf(n.date.minusDays(14).atTime(10, 0) to n, n.date.atTime(10, 0) to n) }

    data class Protection(val id: String, val name: String, val count: Int, val last: LocalDate, val next: LocalDate?)
    fun protection(all: List<Entry>): List<Protection> { val s = shots(all); val n = next(all)
        return diseases.mapNotNull { d -> s.filter { d.id in ids(it) }.takeIf { it.isNotEmpty() }?.let { l -> Protection(d.id, d.full, l.size, l[0].at.toLocalDate(), n.firstOrNull { d.id in it.ids }?.date) } } +
            s.mapNotNull { it.attrs["other"]?.ifEmpty { null } }.distinctBy { it.lowercase() }.map { o -> val l = s.filter { it.attrs["other"].equals(o, true) }; Protection("X" + o.lowercase(), o, l.size, l[0].at.toLocalDate(), n.firstOrNull { "X" + o.lowercase() in it.ids }?.date) } }

    /** ok = passender Eintrag vorhanden, sonst fehlt er im Tagebuch. Das heißt nicht, dass die Impfung fehlt. */
    data class Check(val title: String, val ok: Boolean, val detail: String)

    /** Allgemeine STIKO-Empfehlungen für Erwachsene im Vergleich mit den Einträgen. */
    fun checklist(all: List<Entry>, birth: LocalDate, today: LocalDate): List<Check> {
        val s = shots(all).filter { it.at.toLocalDate() <= today }
        fun age(at: LocalDate) = ChronoUnit.YEARS.between(birth, at).toInt()
        val a = age(today)
        if (a < 18) return emptyList()
        fun l(id: String) = s.filter { id in ids(it) }.map { it.at.toLocalDate() }
        val o = ArrayList<Check>()
        val td = listOf("TET", "DIP").map { l(it).firstOrNull() }
        o += Check("Tetanus und Diphtherie", td.all { it != null && it > today.minusYears(10) }, "Auffrischung alle 10 Jahre")
        o += Check("Pertussis (Keuchhusten)", l("PER").any { age(it) >= 18 }, "Einmal im Erwachsenenalter, zusammen mit der nächsten Tetanus-Diphtherie-Impfung")
        val polio = s.filter { "POL" in ids(it) }; o += Check("Poliomyelitis (Kinderlähmung)", polio.size >= 4 || polio.any { it.attrs["stage"] == BOOSTER }, "Vollständige Grundimmunisierung und mindestens eine Auffrischung im Leben")
        if (birth.year > 1970) o += Check("Masern", l("MEA").let { it.size >= 2 || it.any { d -> age(d) >= 18 } }, "Einmal MMR, wenn du als Kind keine oder nur eine Impfung hattest oder es unklar ist")
        val season = LocalDate.of(if (today.monthValue >= 8) today.year else today.year - 1, 8, 1); val pause = today.monthValue in 4..8
        fun yearly(id: String, t: String) { o += Check(t, l(id).any { it >= season } || pause, if (pause) "Wieder ab Herbst, einmal pro Saison" else "Einmal pro Saison im Herbst oder Winter") }
        if (a >= 60) { yearly("INF", "Influenza (Grippe)"); o += Check("Pneumokokken", l("PNE").any { age(it) >= 60 }, "Einmal ab 60. Nach älteren Impfstoffen (PPSV23) in der Praxis nachfragen"); o += Check("Herpes zoster (Gürtelrose)", l("ZOS").size >= 2, "Zwei Dosen im Abstand von 2 bis 6 Monaten") }
        if (a >= 75) { o += Check("RSV", l("RSV").isNotEmpty(), "Einmal, möglichst im Spätsommer oder Herbst"); yearly("COV", "COVID-19") }
        return o
    }

    fun messages(all: List<Entry>, today: LocalDate): List<Msg> = next(all).filter { it.date <= today.plusDays(30) }.map { n -> val c = "VAC_" + n.ids.joinToString("_") + "_" + n.date; val d = n.date.format(Exporter.d)
        if (n.date >= today) Msg(c, 1, "Impfung steht an: ${n.label}", "Vorgemerkt für den $d. Vereinbare einen Termin und nimm deinen Impfausweis mit.")
        else Msg(c, 2, "Impfung überfällig: ${n.label}", "Vorgemerkt war der $d. Eine begonnene Impfserie muss meist nicht neu gestartet werden, jede Impfung zählt. Besprich das Nachholen in der Praxis.") }

    fun csv(all: List<Entry>): String = "\uFEFFDatum;Krankheiten;Impfstoff;Chargennummer;Art;Praxis;Nächste Impfung;Reaktion;Notiz\r\n" + shots(all).joinToString("") { e -> val a = e.attrs
        listOf(e.at.format(Exporter.d), names(e), a["product"].orEmpty(), a["batch"].orEmpty(), stages.first { it.first == a["stage"].orEmpty() }.second.takeIf { a["stage"] != null }.orEmpty(), a["by"].orEmpty(), due(e)?.format(Exporter.d).orEmpty(), a["react"].orEmpty(), e.note).joinToString(";") { Exporter.q(it) } + "\r\n" }
}
