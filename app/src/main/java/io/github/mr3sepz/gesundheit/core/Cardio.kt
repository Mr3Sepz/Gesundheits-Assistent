package io.github.mr3sepz.gesundheit.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs

enum class Method(val title:String) {
    LIFE("LIFE-CVD2"), STANDARD("SCORE2"), OLDER("SCORE2-OP"), DM("SCORE2-Diabetes"),
    ASCVD("Gefäßerkrankung"), CKD("Nierenerkrankung"), FH("Familiäre Hypercholesterinämie"),
    DAMAGE("Diabetes mit hohem Zusatzrisiko"), EXTREME("Stark erhöhter Einzelwert")
}

enum class Tier(val title:String, val limit:Double) {
    LOW("Niedrig",116.0), MODERATE("Moderat",100.0), HIGH("Hoch",70.0), VERY("Sehr hoch",55.0);
    companion object {
        fun of(percent:Double, diabetes:Boolean) = when {
            percent>=20 -> VERY
            percent>=10 -> HIGH
            percent>=(if(diabetes) 5 else 2) -> MODERATE
            else -> LOW
        }
    }
}

data class Selection(val type:String, val label:String, val options:List<Entry>, val selected:Entry?)

// Backups may change numeric row IDs. Never silently substitute a different sample for a pinned one.
fun Entry.riskKey() = listOf(at,v1,v2).joinToString("|")

fun probableLipidPlan(plans:List<MedPlan>,today:LocalDate):MedPlan? {
    val names=Regex("(?:atorva|rosuva|simva|prava|fluva|pitava|lova)statin|ezetimib|alirocumab|evolocumab|inclisiran|bempedoin",RegexOption.IGNORE_CASE)
    return plans.filter { it.start.toLocalDate()<=today && names.containsMatchIn(it.name) }.minByOrNull { it.start }
}

class Cardio(entries:List<Entry>, val p:Person, val settings:Map<String,String>, now:LocalDateTime,
             plans:List<MedPlan> = emptyList(), private val rules:BpRules=BpRules()) {
    val today = now.toLocalDate()
    private val byType = entries.filter { it.at<=now && it.v1?.isFinite()==true }
        .groupBy { it.type }.mapValues { (_,l) -> l.sortedByDescending { it.at } }
    private fun all(type:String) = byType[type].orEmpty()
    val missing = mutableListOf<String>()
    val choices = mutableListOf<Selection>()

    val current = all(T.LDL).firstOrNull()
    val individual = settings["target"]?.toDoubleOrNull()?.takeIf { it.isFinite() && it>0 }
    val probable = probableLipidPlan(plans,today)
    val treated = p.lipidTreatment || settings["start"]!=null || probable!=null
    private val firstSuggestedDay = probable?.start?.toLocalDate()
    private val start = settings["start"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val availablePanels=all(T.TC).filter { e ->
        val cutoff=listOfNotNull(start,firstSuggestedDay).minOrNull()
        cutoff==null || e.at.toLocalDate()<cutoff
    }
    private val untreated = availablePanels.filter { !treated || start!=null || settings["prior"]==it.riskKey() }
    val panel = settings["prior"]?.let { key -> untreated.find { it.riskKey()==key } }
        ?: if(settings["prior"]==null) untreated.firstOrNull { tc -> all(T.HDL).any { it.at.toLocalDate()==tc.at.toLocalDate() } } ?: untreated.firstOrNull() else null
    private val fallbackLdl=if(settings["prior"]==null && (!treated || start!=null))
        all(T.LDL).firstOrNull { it.v1!!>0 && listOfNotNull(start,firstSuggestedDay).all { d -> it.at.toLocalDate()<d } }
        else null
    val date = panel?.at?.toLocalDate() ?: fallbackLdl?.at?.toLocalDate()
    val age = p.age(if(treated) date ?: today else today)
    val stichtag = if(treated) date ?: today else today
    var baseline:Double? = null
        private set
    var method:Method? = null
        private set
    var tier:Tier? = null
        private set
    var percent:Double? = null
        private set
    val pending get() = method!=null && settings["method"]!=null && settings["method"]!=method?.name
    var pressureEstimate:RiskPressure? = null
        private set
    val currentPressure by lazy { estimatePressure(byType,today,null,rules) }
    val oldPanel get() = !treated && date?.isBefore(today.minusDays(365))==true
    var singlePressure=false
        private set
    val isEstimate get() = singlePressure || (pressureEstimate?.limited==true && percent!=null) ||
        (oldPanel && (percent!=null || method==Method.EXTREME))
    var reason:String = ""
        private set
    val auto get() = referenceLimit?.takeUnless { isEstimate || historical }
    val referenceLimit get() = tier?.limit?.takeUnless { pending || method==Method.DM && tier==Tier.LOW }
    val orientation get() = referenceLimit?.takeIf { auto==null && individual==null && clinical==null }
    val clinical = Tier.entries.find { it.name==settings["clinical"] }
    val target:Double? get() = individual ?: clinical?.limit ?: auto
    val review by lazy { RiskReview(this,byType,listOfNotNull(start,firstSuggestedDay).minOrNull()) }
    val range get() = target?.let { LabRange(if(individual!=null || clinical!=null) "Indiv" else "Auto",high=it,strictHigh=true) }
    val reduction get() = baseline?.let { b ->
        current?.takeIf { e -> date!=null && e.at.toLocalDate()>date && (start==null || e.at.toLocalDate()>=start) }
            ?.v1?.let { 100*(1-it/b) }
    }
    val needsHalf get() = (clinical ?: tier?.takeUnless { isEstimate || historical })?.let { it==Tier.HIGH || it==Tier.VERY } == true
    val historical get() = treated && method in listOf(Method.STANDARD,Method.OLDER,Method.DM,Method.LIFE,Method.EXTREME)
    val summary get() = when {
        pending -> "Modellwechsel bestätigen"
        missing.isNotEmpty() -> "Angaben prüfen"
        else -> listOfNotNull(if(isEstimate) "Schätzung" else null,tier?.title,percent?.let { fmt(it,2)+" %" }).joinToString(" · ")
    }

    private fun pick(type:String,label:String,options:List<Entry>,required:Boolean=true):Entry? {
        val key=settings["pick_"+type]
        val entry=if(key==null && type==T.PRESS) null else if(key==null) options.firstOrNull() else options.find { it.riskKey()==key }
        choices+=Selection(type,label,options,entry)
        if(entry==null && required) missing+=label
        return entry
    }

    init { assess() }

    private fun assess() {
        if(settings["review"]!="yes") missing+="Basisdaten und Erkrankungen bestätigen"
        if(p.birth==null) missing+="Geburtsdatum"
        if((p.age(today) ?: 18)<18) missing+="Nur für Erwachsene"
        if(p.diabetes1 && p.diabetes2) missing+="Diabetestyp klären"
        if(settings["fh"]==null) missing+="Familiäre Hypercholesterinämie klären"
        if(settings["ascvd"]==null) missing+="Art der Herz-Kreislauf-Erkrankung"
        val confirmed = settings["ascvd"]=="yes"
        val fh = settings["fh"]
        val dmDamage = p.diabetes && settings["damage"]=="yes"
        val gfrNow=all(T.EGFR).firstOrNull()?.v1
        val acrNow=all(T.UACR).firstOrNull()?.v1
        val kidneyWarning = gfrNow!=null && gfrNow<60 || acrNow!=null && acrNow>=30
        val severeDm = p.diabetes && (dmDamage || p.kidney && ((gfrNow ?: 100.0)<45 ||
            ((gfrNow ?: 100.0)<60 && (acrNow ?: 0.0)>=30) || (acrNow ?: 0.0)>300))
        val direct = when {
            confirmed -> Method.ASCVD
            severeDm -> Method.DAMAGE
            fh=="major" -> Method.FH
            p.kidney && gfrNow!=null && gfrNow<30 -> Method.CKD
            fh=="yes" -> Method.FH
            p.kidney && !p.diabetes -> Method.CKD
            else -> null
        }
        fun sameDay(type:String) = all(type).filter { date!=null && it.at.toLocalDate()==date }
        val ldl = pick(T.LDL,"LDL-Ausgangswert",sameDay(T.LDL),false)?.v1
        baseline=ldl?.takeIf { it>0 }
        if(direct!=null) {
            reason=when(direct) {
                Method.ASCVD -> "Gesicherte atherosklerotische Gefäßerkrankung (ASCVD)"
                Method.FH -> if(fh=="major") "Familiäre Hypercholesterinämie mit weiterem Hauptrisikofaktor" else "Familiäre Hypercholesterinämie"
                Method.CKD -> "Chronische Nierenerkrankung · eGFR ${gfrNow?.let { fmtShort(it) } ?: "–"} ml/min/1,73 m²"
                else -> if(dmDamage) "Diabetes mit bestätigtem Zusatzrisiko" else "Diabetes mit schwerer Nierenbeteiligung · eGFR ${gfrNow ?: "–"} · UACR ${acrNow ?: "–"}"
            }
            method=direct
            if(direct==Method.CKD && (gfrNow==null || gfrNow>=60))
                missing+="eGFR für die direkte Einstufung (unter 60), sonst ärztliches Ziel verwenden"
            if(missing.isEmpty() && !pending) tier=if(confirmed || severeDm || fh=="major" || p.kidney && (gfrNow ?: 100.0)<30) Tier.VERY else Tier.HIGH
            return
        }
        if(p.diabetes1) missing+="Typ-1-Diabetes – individuelles Ziel ärztlich klären"
        if(p.diabetes2 && p.organ && !dmDamage) missing+="Festgestellten Organschaden ärztlich zuordnen"
        if(p.diabetes2 && settings["damage"]==null) missing+="Diabetes-Risikofaktoren und Organschäden klären"
        if(!p.kidney && kidneyWarning)
            missing+="Auffällige Nierenwerte ärztlich klären"
        if(start!=null && (start>today || firstSuggestedDay!=null && start>firstSuggestedDay))
            missing+="Beginn der Behandlung prüfen – ersten Lipidsenker auswählen"
        if(treated && start==null && settings["prior"]==null) missing+="Behandlungsbeginn oder bestätigter unbehandelter Befund"
        val tc = panel?.v1
        val anchor=date ?: today
        // Zeitfenster für die Auswahl, kein klinischer Grenzwert.
        fun around(type:String) = all(type).filter {
            abs(ChronoUnit.DAYS.between(anchor,it.at.toLocalDate()))<=90 &&
                (!treated || it.at.toLocalDate() < (start ?: anchor.plusDays(1)))
        }.sortedBy { abs(ChronoUnit.DAYS.between(anchor,it.at.toLocalDate())) }
        val bpAnchor=if(treated) anchor else today
        val cutoff=if(treated) start ?: anchor.plusDays(1) else null
        val office=all(T.PRESS).filter {
            it.attrs["cond"]=="DOCTOR" && usablePressure(it,rules) &&
                abs(ChronoUnit.DAYS.between(bpAnchor,it.at.toLocalDate()))<=90 &&
                (cutoff==null || it.at.toLocalDate()<cutoff)
        }
        val chosen=pick(T.PRESS,"Praxiswert einzeln auswählen (±90 Tage)",office,false)
        val pinned=settings["pick_"+T.PRESS]!=null
        if(pinned && chosen==null) missing+="Ausgewählter Praxiswert nicht mehr verfügbar · bitte Auswahl zurücksetzen"
        else {
            pressureEstimate=estimatePressure(byType,bpAnchor,cutoff,rules,if(pinned) chosen else null)
        }
        val sys=pressureEstimate?.systolic
        val bp=if(pinned) chosen else office.firstOrNull()
        val a=age ?: return
        if(a<18) { missing+="Ausgangsbefund aus dem Erwachsenenalter"; return }
        if(p.diabetes1) return
        val extreme=(ldl ?: 0.0)>190 || (tc ?: 0.0)>310 || (bp?.v1 ?: 0.0)>=180 || (bp?.v2 ?: 0.0)>=110
        method=when {
            p.diabetes2 && a in 40..69 -> Method.DM
            p.diabetes2 -> null
            extreme -> Method.EXTREME
            a in 35..39 -> Method.LIFE
            a in 40..69 -> Method.STANDARD
            a in 70..89 -> Method.OLDER
            else -> null
        }
        if(method==Method.EXTREME) {
            singlePressure=(ldl ?: 0.0)<=190 && (tc ?: 0.0)<=310
            reason=when {
                (ldl ?: 0.0)>190 -> "LDL über 190 mg/dl"
                (tc ?: 0.0)>310 -> "Gesamtcholesterin über 310 mg/dl"
                else -> "Stark erhöhter Praxiswert vom ${bp?.at?.toLocalDate()} · ${bp?.v1}/${bp?.v2 ?: "–"} mmHg"
            }
            if(missing.isEmpty() && !pending) tier=Tier.HIGH
            return
        }
        if(panel==null) missing+="Gesamtcholesterin ohne Lipidsenker"
        val hd = pick(T.HDL,"HDL am gleichen Labortag",sameDay(T.HDL))?.v1
        if(tc!=null && hd!=null && (tc<=hd || hd<=0)) missing+="Plausible Cholesterinwerte"
        if(!pinned) {
            if(pressureEstimate==null) missing+="Blutdruck innerhalb von 365 Tagen zum Stichtag"+if(treated) " vor der Behandlung" else " (keine reinen Nachtwerte)"
        }
        val smoking=pick(T.SMOK,"Raucherstatus am Stichtag",all(T.SMOK).filter { it.at.toLocalDate()<=stichtag }.take(1))?.v1
        if(method==null) missing+="Kein passendes Modell für dieses Alter"
        val diagnosis=settings["diagnosis"]?.toIntOrNull()
        var gfr:Double?=null
        var a1c:Double?=null
        if(method==Method.DM) {
            if(diagnosis==null || diagnosis !in 0..a) missing+="Alter bei Diabetesdiagnose"
            gfr=pick(T.EGFR,"eGFR (±90 Tage)",around(T.EGFR))?.v1
            a1c=pick(T.A1C,"HbA1c (±90 Tage)",around(T.A1C))?.v1
            if(gfr!=null && gfr<45 || a1c!=null && a1c<=0) missing+="Diabetes-Ausgangswerte prüfen"
        }
        if(missing.isNotEmpty() || pending || tc==null || hd==null || sys==null || smoking==null) return
        val x=RiskInputs(a,p.male,smoking>0,sys,tc*.02586,hd*.02586)
        val risk=when(method) {
            Method.DM -> x.diabetes(diagnosis!!,a1c!!,gfr!!)
            Method.STANDARD -> x.score2()
            Method.OLDER -> x.older()
            Method.LIFE -> x.lifetime()
            else -> return
        }
        if(!risk.isFinite()) { missing+="Messwerte prüfen"; return }
        percent=risk
        if(method!=Method.LIFE) {
            tier=Tier.of(risk,method==Method.DM)
            if(method==Method.DM && (extreme || p.kidney || a-diagnosis!!>=10 || smoking>0 || p.bpTreatment))
                tier=maxOf(Tier.HIGH,tier!!)
        }
    }
}
