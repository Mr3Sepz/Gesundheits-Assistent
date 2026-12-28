package io.github.mr3sepz.gesundheit.core

import java.time.format.DateTimeFormatter

object Exporter {
    val dt: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
    val d: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    fun q(s: String): String { // Tabellenprogramme sollen Text nie als Formel ausführen.
        val t = if (s.isNotEmpty() && s[0] in "=+-@\t") "'$s" else s
        return if (t.any { it in ";\"\n\r" }) "\"" + t.replace("\"", "\"\"") + "\"" else t }

    fun attrText(e: Entry): String {
        if(e.type==T.WEAR) {
            if(e.attrs.values.any { !WearO2.modern(it) } || e.source!="WearO2 E1") return "Frühere Filterregel"
            return e.attrs.values.groupingBy { WearO2.grade(it) }.eachCount().entries.joinToString(" · ") { "${it.key.label} ${it.value}" }
        }
        if(e.type==T.SLEEP) return Sleep.detail(e)
        val a = e.attrs; val o = ArrayList<String>()
        a["arm"]?.let { k -> Catalog.arms.firstOrNull { it.first == k }?.let { o += "Arm: ${it.second}" } }
        a["cond"]?.let { k -> if (k != "RECOMMENDED" && k != "AUTO") Catalog.conditions.firstOrNull { it.first == k }?.let { o += it.second } }
        a["rhythm"]?.let { k -> if (k != "0") Catalog.rhythms.firstOrNull { it.first == k }?.let { o += it.second } }
        a["act"]?.let { o += "Vorher: $it" }; a["flag"]?.let { o += "Gerätehinweis: $it" }
        if (e.type == T.VACCINE) { a["stage"]?.let { k -> Vaccines.stages.firstOrNull { it.first == k && k.isNotEmpty() }?.let { o += it.second } }; a["batch"]?.let { o += "Charge: $it" }; a["by"]?.let { o += it }; a["react"]?.let { o += "Reaktion: $it" }; Vaccines.due(e)?.let { o += "Nächste Impfung: ${it.format(d)}" } }
        if (e.calculated) o += "berechnet aus ${a["n"]} Messungen" + if (a["full"] == "0") " (unvollständiges Profil)" else ""
        return o.joinToString("; ")
    }

    /** Lesbarer Wert ohne Einheit-Angabe für Medikamente usw. */
    fun valueText(e: Entry, unit: Int = 0, withUnit: Boolean = true): String {
        val m = Catalog.get(e.type) ?: return e.v1?.let { fmtShort(it) } ?: ""
        val u = m.unit(unit); val s = if (withUnit && u.label.isNotEmpty()) " " + u.label else ""
        return when (m.kind) {
            Kind.RESULT -> e.attrs["result"].orEmpty()
            Kind.PRESSURE -> "${fmt(e.v1 ?: 0.0)}/${fmt(e.v2 ?: 0.0)}$s" + (e.v3?.takeIf { it > 0 && withUnit }?.let { " · Puls ${fmt(it)}" } ?: "")
            Kind.STOOL -> Catalog.stool.getOrElse(e.v1?.toInt() ?: 0) { "" } + ", " + Catalog.amount.getOrElse(e.v2?.toInt() ?: 0) { "" }
            Kind.URINE -> Catalog.urine.getOrElse(e.v1?.toInt() ?: 0) { "" }
            Kind.NOTE -> "Wichtigkeit: " + Catalog.importance.getOrElse(e.v1?.toInt() ?: 1) { "" }
            Kind.MEDICATION -> Med.describe(e)
            Kind.VACCINE -> Vaccines.names(e) + (e.attrs["product"]?.let { " – $it" } ?: "")
            else -> (e.v1?.let { u.format(it) } ?: "–") + s
        }
    }

    fun csv(l: List<Entry>, unitOf: (String) -> Int = { 0 }): String {
        val sb = StringBuilder("\uFEFFDatum und Uhrzeit;Art;Wert;Diastolisch;Puls;Einheit;Beschreibung;Details;Notiz;Quelle;Referenz\r\n")
        for (e in l) {
            val m = Catalog.get(e.type); val u = m?.unit(unitOf(e.type)) ?: MUnit("")
            val numeric = m != null && (m.kind == Kind.VALUE || m.kind == Kind.DURATION || m.kind == Kind.PRESSURE)
            val dec = if (m?.kind == Kind.PRESSURE && e.calculated) 1 else u.decimals
            sb.append(listOf(e.at.format(dt), m?.name ?: e.type,
                if (numeric) e.v1?.let { fmt(u.fromBase(it), dec) } ?: "" else "",
                if (m?.kind == Kind.PRESSURE) e.v2?.let { fmt(it, dec) } ?: "" else "", if (m?.kind == Kind.PRESSURE) e.v3?.let { fmt(it) } ?: "" else "",
                u.label, if (numeric) "" else valueText(e, 0, false), attrText(e), e.note, e.source, Labs.label(e,unitOf(e.type))).mapIndexed { i, s -> if (i in 2..4) s else q(s) }.joinToString(";")).append("\r\n")
        }
        return sb.toString()
    }
}
