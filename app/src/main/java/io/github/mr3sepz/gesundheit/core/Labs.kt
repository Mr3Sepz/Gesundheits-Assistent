package io.github.mr3sepz.gesundheit.core

import java.time.LocalDate

// Referenzen werden mit jeder Messung in der Grundeinheit eingefroren.
data class LabRange(val source: String, val low: Double? = null, val high: Double? = null,
                    val strictLow: Boolean = false, val strictHigh: Boolean = false) {
    val valid get() = (low != null || high != null) && (low == null || high == null || low < high)
    fun encode() = listOf(source, low, high, strictLow, strictHigh).joinToString("|")
    fun flag(v: Double) = when {
        low != null && (v < low || strictLow && v == low) -> "↓"
        high != null && (v > high || strictHigh && v == high) -> "↑"
        valid -> "✓"
        else -> ""
    }
    fun label(u: MUnit): String {
        if (!valid) return "Keine Referenz"
        fun value(v: Double) = fmt(u.fromBase(v), maxOf(4,u.decimals)).trimEnd('0').trimEnd(',')
        val a = low?.let { (if (strictLow) ">" else "≥") + value(it) }
        val b = high?.let { (if (strictHigh) "<" else "≤") + value(it) }
        return source + " " + listOfNotNull(a,b).joinToString(" · ") + " " + u.label
    }
    companion object {
        fun decode(s: String?): LabRange? {
            val p = s?.split('|') ?: return null
            if (p.size != 5) return null
            return LabRange(p[0],parseNumber(p[1]),parseNumber(p[2]),p[3]=="true",p[4]=="true")
        }
    }
}

object Labs {
    private val enzyme = listOf(MUnit("U/l",1.0,1), MUnit("µkat/l",1.0/60,3))
    private val bili = listOf(MUnit("mg/dl",1.0,2), MUnit("µmol/l",17.1,2))
    private fun lab(id: String, name: String, units: List<MUnit> = enzyme) = Metric(id,name,Cat.LIVER,units)
    private fun result(id: String, name: String) = Metric(id,name,Cat.LIVER,listOf(MUnit("")),kind=Kind.RESULT)
    val metrics = listOf(
        lab("GGT","Gamma-GT (GGT)"), lab("AST","ASAT (GOT)"), lab("ALT","ALAT (GPT)"),
        lab("AP","Alkalische Phosphatase (AP)"), lab("BILI","Bilirubin gesamt",bili), lab("BILI_D","Bilirubin direkt",bili),
        lab("ALB","Albumin",listOf(MUnit("g/l",1.0,1),MUnit("g/dl",0.1,2))),
        lab("QUICK","Quick", listOf(MUnit("%",1.0,1))), lab("INR","INR",listOf(MUnit("",1.0,2))),
        lab("CHE","Cholinesterase",enzyme + MUnit("kU/l",0.001,3)),
        lab("FERR","Ferritin",listOf(MUnit("µg/l",1.0,1),MUnit("ng/ml",1.0,1))),
        lab("TSAT","Transferrinsättigung",listOf(MUnit("%",1.0,1))),
        result("HBSAG","HBsAg"), result("HCV","Anti-HCV"),
        lab("IGG","Immunglobulin G (IgG)",listOf(MUnit("g/l",1.0,2),MUnit("mg/dl",100.0,1))),
        result("SMA","SMA-Antikörper"), lab("AMYL","Amylase gesamt"),
        result("ANA","Antinukleäre Antikörper (ANA)"), result("AMA","Antimitochondriale Antikörper (AMA)")
    )
    fun numeric(m: Metric?) = m?.kind == Kind.VALUE && m.cat in setOf(Cat.LIPID,Cat.VITAMIN,Cat.SUGAR,Cat.LIVER)
    // Orientierungswerte für Erwachsene. Quellen und Abgrenzung zu Therapiezielen im README.
    fun auto(id: String, person: Person, date: LocalDate): LabRange {
        val unavailable = LabRange("–")
        if (person.birth?.plusYears(18)?.isAfter(date) == true) return unavailable
        fun range(a: Int,b: Int) = LabRange("Auto",a.toDouble(),b.toDouble())
        return when(id) {
            "GGT" -> range(5,40)
            "AST" -> range(8,33)
            "ALT" -> range(4,36)
            "AP" -> range(20,130)
            "AMYL" -> range(40,140)
            "ALB" -> range(34,54)
            "BILI" -> LabRange("Auto",0.1,1.2)
            "BILI_D" -> LabRange("Auto",high=0.3,strictHigh=true)
            "IGG" -> range(7,16)
            "TSAT" -> if (person.male) range(20,50) else range(15,45)
            "FOLATE" -> LabRange("Auto",2.7,17.0)
            "FERR" -> if (person.male) range(30,400) else range(13,150)
            T.VIT_B12 -> range(299,1054)
            T.HOLO_TC -> LabRange("Auto",low=50.0,high=151.0,strictLow=true)
            T.VIT_D -> range(20,50)
            T.GLUC -> LabRange("Auto",70.0,100.0,strictHigh=true)
            T.TC -> LabRange("Auto",high=200.0,strictHigh=true)
            T.TGC -> LabRange("Auto",high=150.0,strictHigh=true)
            T.HDL -> LabRange("Auto",low=if(person.male) 40.0 else 50.0)
            else -> unavailable
        }
    }
    fun snapshot(e: Entry, defaults: Map<String,String>, person: Person): Entry {
        if ("ref" in e.attrs || !numeric(Catalog.get(e.type))) return e
        val ref = defaults[e.type] ?: auto(e.type,person,e.at.toLocalDate()).encode()
        return e.copy(attrs=e.attrs + ("ref" to ref))
    }
    // Alte HoloTC-Datensätze enthielten oft nur einen leeren Referenzbereich.
    fun withHoloReference(e: Entry, defaults: Map<String,String>, person: Person): Entry {
        if (e.type!=T.HOLO_TC || LabRange.decode(e.attrs["ref"])?.valid==true) return e
        val r = LabRange.decode(defaults[e.type])?.takeIf { it.valid } ?: auto(e.type,person,e.at.toLocalDate())
        return if (r.valid) e.copy(attrs=e.attrs + ("ref" to r.encode())) else e
    }

    fun b12Flag(e: Entry): String {
        if (B12Overview.filterId(e.type)!=T.VIT_B12) return ""
        val value = e.v1 ?: return ""
        val ref = LabRange.decode(e.attrs["ref"])?.takeIf { it.valid } ?: return ""
        if (e.type==T.HOLO_TC && ref.source=="Auto" && value in 35.0..50.0) return "?"
        return ref.flag(value)
    }

    fun label(e: Entry, unit: Int): String {
        val m = Catalog.get(e.type) ?: return ""
        if (!numeric(m)) return ""
        val r = LabRange.decode(e.attrs["ref"]) ?: return "Keine Referenz"
        if (e.type==T.HOLO_TC && b12Flag(e)=="?") return "Auto 35–50 pmol/l · Grenzbereich ?"
        return r.label(m.unit(unit)).trim() + (e.v1?.let { " " + (if (B12Overview.filterId(e.type)==T.VIT_B12) b12Flag(e) else r.flag(it)) } ?: "")
    }
}

/** Nur für das gemeinsame Diagramm: keine diagnostische Umrechnung und kein neuer Messwert.
 * BOND Vitamin B-12 Review: etwa 20–30 % des zirkulierenden B12 sind an Transcobalamin gebunden.
 * https://doi.org/10.1093/jn/nxy201 – hier vereinfachend 25 %, individuell variabel.
 */
object B12Overview {
    fun filterId(id: String) = if (id == T.HOLO_TC) T.VIT_B12 else id
    fun filters(ids: Collection<String>) = ids.mapTo(linkedSetOf(), ::filterId)
    fun expanded(ids: Set<String>) = if (T.VIT_B12 in ids) ids + T.HOLO_TC else ids
    const val HOLO_FRACTION = 0.25
    fun totalPmol(e: Entry): Double? = e.v1?.let { value ->
        when (e.type) {
            T.VIT_B12 -> Catalog.get(T.VIT_B12)!!.unit(1).fromBase(value)
            T.HOLO_TC -> value / HOLO_FRACTION
            else -> null
        }
    }
}
