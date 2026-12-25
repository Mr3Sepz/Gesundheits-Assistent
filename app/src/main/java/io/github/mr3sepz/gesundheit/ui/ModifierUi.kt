package io.github.mr3sepz.gesundheit.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import io.github.mr3sepz.gesundheit.core.*

private fun answer(key:String, value:String) = updateRisk { if(value.isEmpty()) it-key else it+(key to value) }
private fun sampleLabel(e:Entry)=e.at.format(dDate)+" · "+Exporter.valueText(e)

@Composable
internal fun ModifierPanel(r:Cardio,unit:MUnit) {
    val a=r.settings
    val details=r.review
    val nav=LocalNav.current
    val example=details.comparison
    val clinical=r.clinical
    if(details.factors.isNotEmpty() || details.clarification.isNotEmpty()) Panel("Zusätzliche Risikofaktoren") {
        details.factors.forEach { Text("• "+it) }
        details.clarification.forEach { Small(it) }
        if(example!=null) {
            Text("Einstufung ärztlich prüfen",style=MaterialTheme.typography.titleMedium)
            Small("Beispiel für die nächsthöhere Klasse · ${example.title} · LDL < ${unit.format(example.limit)} ${unit.label}"+
                if(example>=Tier.HIGH) " und mindestens 50 % Senkung" else "")
            Small("Dieser Vergleich ist kein persönliches Ziel. Die Faktoren ändern weder Prozentwert noch Klasse automatisch.")
        } else Small("Diese Angaben können für das ärztliche Gespräch wichtig sein. Sie ändern den Score nicht.")
    }
    Section("Gefäßbefund und weitere Faktoren") {
        Choice("Gefäßablagerungen",plaqueOptions,details.plaque,{ v ->
            updateRisk { old -> if(v.isEmpty()) old-"plaque" else old+("plaque" to v) }
        })
        if(details.plaque.isNotBlank() || a["plaqueNote"]!=null || details.plaqueDate!=null) {
            var note by remember(a["plaqueNote"]) { mutableStateOf(a["plaqueNote"].orEmpty()) }
            Field("Ärztlicher Befund (optional)",note,{note=it},lines=3)
            Btn("Befund speichern",{answer("plaqueNote",note.trim())},enabled=note!=a["plaqueNote"].orEmpty())
            Small(plaqueOptions.find { it.first==details.plaque }?.second.orEmpty())
            var edit by remember { mutableStateOf(false) }
            var invalid by remember { mutableStateOf(false) }
            if(details.plaqueDate!=null || edit) {
                DateField("Untersuchungsdatum",details.plaqueDate ?: r.today,{ d ->
                    invalid=d>r.today || r.p.birth?.let { d<it }==true
                    if(!invalid) answer("plaqueDate",d.toString())
                })
                if(invalid) Small("Bitte ein Datum zwischen Geburt und heute wählen.")
                if(details.plaqueDate==null) Btn("Heutiges Datum übernehmen",{ answer("plaqueDate",r.today.toString()) })
                TextButton({ edit=false; invalid=false; answer("plaqueDate","") }) { Text("Datum unbekannt") }
            } else TextButton({ edit=true }) { Text("Untersuchungsdatum ergänzen") }
        }
        Section("ⓘ Was zählt als Plaque?") {
            Small("Den ärztlichen Ultraschallbefund übernehmen. Auch eine ausdrücklich festgestellte Plaque ohne Verengung zählt. Eine Wanddicke allein belegt keine relevante Plaque. Bei unklarer Bedeutung die ASCVD-Einstufung ärztlich klären.")
        }
        Text("Gespeicherte Messwerte",style=MaterialTheme.typography.titleMedium)
        Small("Lp(a) · "+details.lipids.joinToString(" / ") { sampleLabel(it) }.ifBlank { "–" })
        Small("BMI · "+(details.bmi?.let { fmt(it,1) } ?: "–")+" · ab 30 Hinweis auf Adipositas bei Erwachsenen")
        Small("Bewegung der letzten 7 Tage · "+if(details.activity.isEmpty()) "–" else
            fmtShort(details.activity.sumOf { it.v1 ?: 0.0 })+" min erfasst")
        if(r.p.activeWork) Small("Körperlich aktive Arbeit im Profil angegeben")
        Small("Fehlende Einträge belegen keinen Bewegungsmangel.")
        Small("hs-CRP · "+details.inflammation.joinToString(" / ") { sampleLabel(it) }.ifBlank { "–" })
        Small("Koronarkalk · "+(details.calcium?.let(::sampleLabel) ?: "–"))
        TextButton({nav.go(Screen.Panel(Cat.LIPID))}) { Text("Lp(a) oder hs-CRP ergänzen") }
        TextButton({nav.go(Screen.Edit(T.CAC))}) { Text("Koronarkalk ergänzen") }
        Text("Ergänzende Angaben",style=MaterialTheme.typography.titleMedium)
        Small("Unbekannt bleibt offen. Nur gesicherte Angaben auswählen.")
        for((key,title) in extraQuestions) {
            Text(title)
            when(key) {
                "early" -> Small("Männer vor 55, Frauen vor 60 Jahren. Die bisherige Familienangabe verwendet andere Altersgrenzen.")
                "persistent" -> Small("Ein einzelner erhöhter Wert oder ein gewöhnlicher CRP-Test genügt nicht.")
                "cac" -> Small("Ein positiver Wert bedeutet nicht automatisch ein erhöhtes Risiko für die Altersgruppe.")
            }
            Chips(if(key=="sleep") listOf("yes" to "Ja","no" to "Nein") else listOf("" to "Unbekannt","no" to "Nein","yes" to "Ja"),setOf(a[key].orEmpty())) { answer(key,it) }
        }
    }
    Section("Ärztlich festgelegte Risikoklasse") {
        Small("Nur nach ärztlicher Festlegung speichern. Ein eigener LDL-Zahlenwert hat immer Vorrang.")
        var selection by remember(clinical) { mutableStateOf(clinical?.name.orEmpty()) }
        Choice("Klasse",listOf("" to "Keine Festlegung")+Tier.entries.map {
            it.name to (it.title+" · < "+unit.format(it.limit)+" "+unit.label)
        },selection,{ selection=it })
        Btn(if(selection.isBlank()) "Ärztliche Klasse entfernen" else "Ärztliche Klasse speichern",
            { answer("clinical",selection) },enabled=selection!=clinical?.name.orEmpty())
        if(clinical!=null && r.tier!=null && clinical<r.tier!!)
            Small("Die ärztliche Angabe liegt unter der berechneten Klasse. Bitte abgleichen.")
    }
}

@Composable
internal fun FamilyPanel(r:Cardio) {
    val review=r.review
    val a=r.settings
    val points=review.points
    Section("Familiäre Hypercholesterinämie · DLCN") {
        Small("Verdachtsprüfung für Erwachsene. Bitte je Gruppe den zutreffenden Befund mit der höchsten Punktzahl wählen. Früh bedeutet bei Männern vor 55, bei Frauen vor 60 Jahren.")
        Small("Höchsten sicher unbehandelten LDL-Wert aus dem Labor auswählen. Die Liste ist absteigend sortiert. Werte unter Therapie sind ungeeignet.")
        Choice("Bestätigt unbehandeltes LDL",listOf("" to "Keine Auswahl")+review.candidates.map {
            it.riskKey() to (it.at.format(Exporter.dt)+" · "+Exporter.valueText(it))
        },review.chosen?.riskKey().orEmpty(),{ answer("fh_ldl",it) })
        review.chosen?.let { Small("${Dlcn.ldlPoints(it.v1!!)} Punkte aus LDL") }
        val nav=LocalNav.current
        TextButton({ nav.go(Screen.Panel(Cat.LIPID)) }) { Text("Laborbefund ergänzen") }
        val titles=mapOf("family" to "Verwandte 1. Grades","history" to "Eigene Vorgeschichte",
            "exam" to "Körperliche Befunde","gene" to "Genetik")
        for((key,options) in Dlcn.groups) {
            Text(titles.getValue(key),style=MaterialTheme.typography.titleSmall)
            val choices=buildList {
                add("" to "Unbekannt")
                add("0" to "Kein Kriterium erfüllt")
                if(key=="gene") add("untested" to "Kein Gentest durchgeführt")
                options.forEach { (n,label) -> add(n.toString() to "$n · $label") }
            }
            val selected=a["fh_"+key].orEmpty()
            choices.forEach { (v,label) ->
                TextButton({answer("fh_"+key,v)}) { Text((if(selected==v) "◉ " else "○ ")+label) }
            }
        }
        if(points!=null) {
            Text("$points Punkte · "+Dlcn.label(points),style=MaterialTheme.typography.titleMedium)
            if(a["fh_gene"]=="untested") Small("Bewertung ohne Gentest.")
            if(points>=3) Small("Bitte ärztlich abklären. Der Fragebogen ändert weder die Diagnose im Profil noch das LDL-Ziel.")
        } else {
            Text("DLCN noch offen")
            if((r.p.age(r.today) ?: 0)<18) Small("Geburtsdatum und Volljährigkeit erforderlich")
            if(review.chosen==null) Small("Unbehandeltes LDL fehlt")
            titles.forEach { (key,title) -> if(a["fh_"+key]==null) Small("Offen · $title") }
        }
        TextButton({ updateRisk { old -> old.filterKeys { !it.startsWith("fh_") } } }) { Text("DLCN-Auswahl zurücksetzen") }
    }
}
