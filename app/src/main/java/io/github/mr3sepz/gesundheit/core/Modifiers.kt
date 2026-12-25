package io.github.mr3sepz.gesundheit.core

import java.time.LocalDate

// ESC/EAS 2019, Tabelle 12. Pro Gruppe zählt nur das stärkste erfüllte Kriterium.
object Dlcn {
    val groups = linkedMapOf(
        "family" to listOf(
            1 to "Verwandte 1. Grades mit früher koronarer oder anderer Gefäßerkrankung oder LDL über der 95. Perzentile",
            2 to "Verwandte 1. Grades mit Sehnenxanthomen oder Hornhautring oder Kind unter 18 mit LDL über der 95. Perzentile"),
        "history" to listOf(
            1 to "Eigene frühe Erkrankung der Hirn- oder peripheren Gefäße",
            2 to "Eigene frühe koronare Herzkrankheit"),
        "exam" to listOf(
            4 to "Hornhautring vor dem 45. Geburtstag",
            6 to "Sehnenxanthome"),
        "gene" to listOf(8 to "Krankheitsverursachende Variante in LDLR, APOB oder PCSK9 nachgewiesen")
    )
    fun ldlPoints(mg:Double) = when {
        mg>=325 -> 8
        mg>=251 -> 5
        mg>=191 -> 3
        mg>=155 -> 1
        else -> 0
    }

    fun score(mg:Double?, answers:Map<String,String>):Int? {
        if(mg==null || !mg.isFinite() || mg<=0) return null
        var result=ldlPoints(mg)
        for((group,options) in groups) {
            val answer=answers["fh_"+group]
            if(group=="gene" && answer=="untested") continue
            val n=answer?.toIntOrNull() ?: return null
            if(n!=0 && options.none { it.first==n }) return null
            result+=n
        }
        return result
    }

    fun label(value:Int) = when {
        value>8 -> "Kriterien für sichere FH erfüllt"
        value>=6 -> "FH wahrscheinlich"
        value>=3 -> "FH möglich"
        else -> "FH unwahrscheinlich"
    }
}

val plaqueOptions = listOf(
    "" to "Unbekannt / nicht untersucht",
    "no" to "Keine Ablagerungen nachgewiesen",
    "yes" to "Vorhanden, Ausmaß unbekannt",
    "small" to "Plaques ohne relevante Verengung",
    "stenosis" to "Plaques mit Gefäßverengung",
    "significant" to "Ärztlich bestätigte bedeutende Atherosklerose"
)
val extraQuestions = linkedMapOf(
    "early" to "Frühe Herz-Kreislauf-Erkrankung in der Familie",
    "inactive" to "Bewegungsmangel",
    "sleep" to "Obstruktive Schlafapnoe",
    "immune" to "Chronische immunvermittelte oder entzündliche Erkrankung",
    "stress" to "Psychosoziale Belastung oder Stresssymptome",
    "cac" to "Ärztlich als erhöht beurteilter Koronarkalk",
    "persistent" to "Anhaltend erhöhtes hs-CRP über 2 mg/l",
    "origin" to "Herkunft mit erhöhtem Risiko, z. B. Südasien",
    "social" to "Soziale Benachteiligung",
    "mental" to "Schwere psychische Erkrankung",
    "menopause" to "Vorzeitige Menopause",
    "pregnancy" to "Präeklampsie oder Bluthochdruck in der Schwangerschaft",
    "hiv" to "HIV-Infektion"
)

/** Aktuelle Hinweise ergänzen auch historische Scores, ohne deren Eingabedaten zu verändern. */
class RiskReview(val r:Cardio, private val data:Map<String,List<Entry>>, cutoff:LocalDate?) {
    private val answers=r.settings
    private fun last(id:String)=data[id]?.firstOrNull()
    val plaque=answers["plaque"].orEmpty()
    val hasPlaque=plaqueOptions.any { it.first==plaque && plaque !in listOf("","no") }
    val plaqueDate=answers["plaqueDate"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val bmi=last(T.HEIGHT)?.v1?.takeIf { it>0 }?.let { h -> last(T.WEIGHT)?.v1?.let { it*10000/(h*h) } }
    val activity=data[T.PHYSACT].orEmpty().filter { it.at.toLocalDate()>=r.today.minusDays(6) }
    val lipids=listOfNotNull(last(T.LPA_MG),last(T.LPA_NMOL))
    val inflammation=data[T.HSCRP].orEmpty().distinctBy { it.at.toLocalDate() }.take(2)
    val calcium=last(T.CAC)
    val factors=buildList {
        if(hasPlaque) add("Gefäßablagerungen")
        if(lipids.any { it.v1!! > if(it.type==T.LPA_MG) 50.0 else 105.0 }) add("Erhöhtes Lipoprotein(a)")
        if(bmi!=null && bmi>=30 && (r.p.age(r.today) ?: 0)>=18) add("BMI ab 30")
        extraQuestions.forEach { (key,title) -> if(answers[key]=="yes") add(title) }
    }
    val clarification=buildList {
        if(r.p.famCardio && answers["early"]==null) add("Altersgrenzen der Familienangabe prüfen")
        if(inflammation.firstOrNull()?.v1?.let { it>2 }==true && answers["persistent"]==null)
            add("hs-CRP über 2 mg/l · Dauer und mögliche akute Entzündung klären")
        if((calcium?.v1 ?: 0.0)>0 && answers["cac"]==null) add("Koronarkalk ärztlich einordnen lassen")
        if(plaque=="significant" && answers["ascvd"]!="yes") add("Bedeutenden Befund mit der ASCVD-Angabe abgleichen")
    }

    // Nur ein Vergleich, keine automatische Reklassifikation.
    val apnoeaExample get() = if(r.referenceLimit!=null && r.method in listOf(Method.STANDARD,Method.OLDER))
        r.tier?.let { Tier.entries.getOrNull(it.ordinal+1) } else null
    val comparison get() = if(factors.isEmpty() || r.pending || r.auto==null || r.method !in listOf(Method.STANDARD,Method.OLDER)) null
        else when(r.tier) { Tier.LOW -> Tier.MODERATE; Tier.MODERATE -> Tier.HIGH; Tier.HIGH -> Tier.VERY; else -> null }

    val candidates=data[T.LDL].orEmpty().filter { e ->
        e.v1!!>0 && (cutoff==null || e.at.toLocalDate()<cutoff)
    }.sortedByDescending { it.v1 }
    val chosen=candidates.firstOrNull { it.riskKey()==answers["fh_ldl"] }
    val points=if((r.p.age(r.today) ?: 0)>=18) Dlcn.score(chosen?.v1,answers) else null
}
