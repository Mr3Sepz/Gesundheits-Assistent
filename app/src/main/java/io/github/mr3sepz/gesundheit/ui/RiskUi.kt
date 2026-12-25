package io.github.mr3sepz.gesundheit.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import java.time.LocalDate

val LocalRisk = staticCompositionLocalOf<Cardio> { error("Risikodaten fehlen") }

internal fun updateRisk(change:(Map<String,String>)->Map<String,String>) {
    Store.config { it.copy(risk=change(it.risk)) }
}

// Only keep the active model, last class and one unread change, never a sequence of results.
@Composable
fun ObserveRisk(r:Cardio) {
    LaunchedEffect(r) {
        val method=r.method?.name ?: return@LaunchedEffect
        if(r.pending || r.missing.isNotEmpty()) return@LaunchedEffect
        val tier=if(r.isEstimate) r.settings["tier"] ?: "NONE" else r.tier?.name ?: "NONE"
        if(r.settings["method"]==method && r.settings["tier"]==tier) return@LaunchedEffect
        updateRisk { old ->
            if(old!=r.settings) old else {
                val last=old["tier"]
                val next=old + ("method" to method) + ("tier" to tier)
                if(last!=null && last!=tier && last!="NONE" && tier!="NONE") next + ("changed" to tier)
                else if(tier=="NONE") next-"changed" else next
            }
        }
    }
}

fun Cardio.alerts() = buildList {
    if(pending) add(Msg("RISK_MODEL_"+method?.name,1,"Modellwechsel erforderlich",
        "Bisher ${settings["method"]?.let { key -> Method.entries.find { it.name==key }?.title }}. Vorgesehen ist ${method?.title}. Bitte Angaben prüfen und Wechsel bestätigen. Das automatische Ziel pausiert."))
    else if(!isEstimate && settings["changed"]!=null && tier!=null)
        add(Msg("RISK_CLASS_"+tier?.name,1,"Risikoklasse geändert","Neue Einstufung · ${tier?.title}. Die Änderung gilt bereits."))
    if(review.comparison!=null && clinical==null && individual==null)
        add(Msg("RISK_REVIEW",1,"LDL-Ziel überprüfen","Zusätzliche Risikofaktoren liegen vor. Bitte die Einstufung ärztlich besprechen. Der Vergleichswert wird nicht automatisch übernommen."))
    val value=current?.v1
    val goal=target
    if(goal!=null && value!=null && value>=goal)
        add(Msg("RISK_LDL_$goal",1,"LDL-Ziel noch nicht erreicht","Letzter Wert ${fmtShort(value)} mg/dl · Ziel ${range?.label(MUnit("mg/dl"))}. Bitte ärztlich besprechen."))
    if(needsHalf && reduction?.let { it<50 }==true && treated)
        add(Msg("RISK_HALF",1,"LDL-Senkung prüfen","Die Senkung gegenüber dem unbehandelten Ausgangswert liegt unter 50 %. Bitte ärztlich besprechen."))
}

@Composable
internal fun Section(title:String, initial:Boolean=false, body:@Composable ()->Unit) {
    var open by remember { mutableStateOf(initial) }
    Panel {
        TextButton({ open=!open }) { Text((if(open) "▴  " else "▾  ")+title) }
        if(open) body()
    }
}

@Composable
fun RiskPage(s:AppState) {
    val r=LocalRisk.current
    val p=r.p
    val cfg=r.settings
    val nav=LocalNav.current
    val u=Catalog.get(T.LDL)!!.unit(s.config.unit(T.LDL))
    fun set(key:String,value:String) = updateRisk { if(value.isBlank()) it-key else it+(key to value) }
    val answers=listOf("" to "Bitte auswählen","no" to "Nein","yes" to "Ja")
    val old=Method.entries.find { it.name==cfg["method"] }
    val current=r.method
    Page("Herz-Kreislauf-Risiko",nav::back) {
        Panel(current?.title ?: "Risikorechner") {
            Text(r.summary,style=MaterialTheme.typography.titleLarge)
            if(r.pending && current!=null) {
                Text("Wechsel von ${old?.title} zu ${current.title}. Die bisherige Einstufung ist nicht mehr aktuell.")
                Btn("Modellwechsel bestätigen",{ set("method",current.name) },primary=true)
                Btn("Später",nav::back)
            }
            if(r.missing.isNotEmpty()) {
                Text("Keine Berechnung möglich")
                r.missing.forEach { Small("• "+it) }
            }
            if(r.isEstimate) {
                val b=r.pressureEstimate!!
                Text("Eingeschränkte Aussagekraft",color=levelColor(1))
                Small("Zum Laborbefund fehlt ein passender Praxisblutdruck. Verwendet wurden ${b.source} mit systolisch ${fmt(b.systolic,1)} mmHg.")
                Small("${b.days.first().format(dDate)} – ${b.days.last().format(dDate)} · ${b.days.size} Messtag(e) · ${b.records} Wert(e)")
                if(b.outside) Small("Die Blutdruckdaten liegen außerhalb des Zeitfensters von ±90 Tagen.")
                if(b.later) Text("Rechenbeispiel mit späteren Blutdruckwerten. Das damalige Risiko lässt sich daraus nicht sicher ableiten.")
                Small("Die Schätzung dient zur Orientierung und setzt kein automatisches LDL-Ziel.")
            }
            if(r.percent!=null) {
                Small(if(current==Method.LIFE) "Bis zum 80. Lebensjahr · kein automatisches LDL-Ziel" else "10-Jahres-Risiko · Herzinfarkt, Schlaganfall oder kardiovaskulärer Tod")
                if(r.pressureEstimate?.later==true) Small("Unbehandelter Laborbefund · ${r.date?.format(dDate)}")
                else if(r.historical) Text("Historisches Ausgangsrisiko vor Behandlung · ${r.date?.format(dDate)}")
                else Small("Stichtag ${r.today.format(dDate)} · Labor vom ${r.date?.format(dDate)}")
            }
            if(current==Method.DM && r.percent!=null && r.tier!=Tier.of(r.percent!!,true))
                Small("Erhöhte LDL-Risikoklasse wegen Diabetesdauer oder weiterer Risikofaktoren.")
            if(r.tier!=null && r.percent==null) Small("Direkte Einstufung ohne Prozentwert")
            if(current==Method.EXTREME && r.historical) Small("Unbehandelter Ausgangsbefund · ${r.date?.format(dDate)}")
            if(cfg["changed"]!=null) TextButton({ set("changed","") }) { Text("Änderung zur Kenntnis genommen") }
        }
        ModifierPanel(r,u)
        Panel("LDL-Cholesterin") {
            fun number(v:Double) = u.format(v)+" "+u.label
            if(r.isEstimate && r.referenceLimit!=null) {
                Text("Vergleichswert zur Schätzung · < "+number(r.referenceLimit!!))
                Small("Kein bestätigter Zielwert")
            } else Text("Auto · "+(r.auto?.let { "< "+number(it) } ?: "–"))
            r.clinical?.let { Text("Indiv · ärztliche Klasse ${it.title} · < "+number(it.limit)) }
            r.individual?.let { Text("Indiv · < "+fmtShort(u.fromBase(it))+" "+u.label+" (hat Vorrang)") }
            Text("Ausgangswert · "+(r.baseline?.let { number(it) } ?: "–"))
            r.current?.let { e ->
                val v=e.v1!!
                val flag=r.range?.flag(v)
                Text("Letzter Wert · "+number(v)+" "+flag.orEmpty(),color=when(flag) {
                    "✓" -> levelColor(0)
                    "↑" -> levelColor(3)
                    else -> MaterialTheme.colorScheme.onSurface
                })
            }
            if(r.needsHalf) Text("Zusätzlich mindestens 50 % Senkung gegenüber dem unbehandelten LDL")
            if(r.treated && r.needsHalf && r.reduction!=null) {
                val ok=r.reduction!!>=50
                Text(if(ok) "✓ Senkung erreicht" else "Senkung unter 50 %",color=levelColor(if(ok) 0 else 3))
            }
            if(r.treated) Small("Senkung · "+(r.reduction?.let { fmt(it,1)+" %" } ?: "Ausgangs- oder Kontrollwert fehlt"))
            var value by remember(r.individual,u) { mutableStateOf(r.individual?.let { fmtShort(u.fromBase(it)) }.orEmpty()) }
            val limit=parseNumber(value)?.let { u.toBase(it) }
            Field("Ärztlich festgelegtes Ziel unter",value,{value=it},number=true,suffix=u.label)
            Btn("Individuellen Zahlenwert speichern",{ set("target",limit.toString()) },enabled=limit!=null && limit>0 && limit<=1500)
            if(r.individual!=null) TextButton({ set("target","") }) { Text("Individuellen Zahlenwert entfernen") }
        }
        Section("Verwendete Daten",r.missing.isNotEmpty()) {
            Text("Deutschland · moderate Risikoregion")
            Text((if(p.male) "Männlich" else "Weiblich")+" · Alter am Stichtag ${r.age ?: "–"}")
            Small(listOfNotNull(if(p.diabetes1) "Diabetes Typ 1" else null,if(p.diabetes2) "Diabetes Typ 2" else null,
                if(p.kidney) "Nierenerkrankung" else null,if(p.cardio) "Herz-Kreislauf-Erkrankung" else null,
                if(p.organ) "Organschaden" else null,if(p.lipidTreatment) "Blutfettbehandlung" else null).joinToString(" · ").ifEmpty { "Keine entsprechenden Erkrankungen oder Blutfettbehandlung im Profil markiert" })
            Btn("Basisdaten prüfen", { nav.go(Screen.PersonData) })
            Choice("Atherosklerotische Erkrankung (ASCVD)",answers,cfg["ascvd"].orEmpty(),{ set("ascvd",it) })
            Small("Nur bei gesicherter Diagnose, z. B. Herzinfarkt, pAVK oder eindeutig bestätigter ASCVD in der Bildgebung.")
            Choice("Familiäre Hypercholesterinämie",answers+("major" to "Ja, mit weiterem Hauptrisikofaktor"),cfg["fh"].orEmpty(),{set("fh",it)})
            if(p.diabetes) {
                Choice("Diabetes mit Zusatzrisiko",answers,cfg["damage"].orEmpty(),{set("damage",it)})
                Small("Organschäden, mindestens drei Hauptrisikofaktoren oder früher Typ 1 seit über 20 Jahren. Bei Unsicherheit ärztlich klären.")
                if(p.diabetes2) Choice("Alter bei Diagnose",listOf("" to "–")+(0..(r.age ?: 0).coerceIn(0,100)).map { it.toString() to "$it Jahre" },cfg["diagnosis"].orEmpty(),{set("diagnosis",it)})
            }
            listOf(T.EGFR,T.UACR).forEach { type ->
                s.entries.filter { it.type==type && it.at.toLocalDate()<=r.today }.maxByOrNull { it.at }?.let {
                    Small(Catalog.get(type)!!.short+" · "+Exporter.valueText(it)+" · "+it.at.format(dDate))
                }
            }
            Section("ⓘ Einordnung von ASCVD und FH") {
                Small("ASCVD umfasst zum Beispiel Herzinfarkt, koronare Herzkrankheit, ischämischen Schlaganfall, TIA und pAVK. Eine kleine Plaque allein belegt keine bedeutende ASCVD. Die ärztliche Einordnung zählt.")
                Small("FH ist eine erbliche Störung des LDL-Stoffwechsels. Erhöhte Werte bei Angehörigen allein sichern die Diagnose nicht. Der DLCN-Fragebogen prüft den Verdacht.")
            }
            val plans=s.plans.filter { it.start.toLocalDate()<=r.today }.sortedBy { it.start }
            val probable=r.probable
            if(probable!=null) Small("Möglicher Therapiebeginn · ${probable.name} am ${probable.start.format(dDate)}. Bitte ersten Lipidsenker prüfen.")
            fun clearPicks(m:Map<String,String>)=m.filterKeys { !it.startsWith("pick_") && it!="prior" }
            Choice("Erster Lipidsenker laut Plan",listOf("" to "Kein Beginn gewählt")+
                plans.map { it.start.toLocalDate().toString() to (it.start.format(dDate)+" · "+it.name) },
                cfg["start"].orEmpty(),{ d -> updateRisk { if(d.isBlank()) clearPicks(it)-"start" else clearPicks(it)+("start" to d) } })
            cfg["start"]?.let { d -> Small("Beginn · "+(runCatching { LocalDate.parse(d).format(dDate) }.getOrNull() ?: "Bitte neu wählen")) }
            Small("Bei Behandlung ohne Plan den letzten sicher unbehandelten Befund auswählen. Keine Werte unter Therapie verwenden.")
            fun label(e:Entry) = e.at.format(Exporter.dt)+" · "+Exporter.valueText(e)
            val panels=r.availablePanels
            Choice("Unbehandeltes Gesamtcholesterin",listOf("" to "Automatisch")+
                panels.map { it.riskKey() to label(it) },cfg["prior"].orEmpty(),{ key ->
                updateRisk { if(key.isEmpty()) clearPicks(it) else clearPicks(it)+("prior" to key) }
            })
            Small("Verwendet · "+(r.panel?.let(::label) ?: "–"))
            r.choices.forEach { c ->
                Choice(c.label,listOf("" to "Automatisch") + c.options.map { it.riskKey() to label(it) },
                    cfg["pick_"+c.type].orEmpty(),{set("pick_"+c.type,it)})
                val estimate=r.pressureEstimate
                if(c.type==T.PRESS && estimate!=null) {
                    Small("Ersatz für fehlenden Praxiswert · ${estimate.source} · ${fmt(estimate.systolic,1)} mmHg systolisch")
                    Small("Messtage · "+estimate.days.joinToString(", ") { it.format(dDate) })
                    Small("Die bis zu sieben zeitlich nächsten Messtage zählen gleich viel. Nachtwerte werden nicht einzeln verwendet.")
                } else Small("Verwendet · "+(c.selected?.let(::label) ?: "–"))
            }
            Btn("Messwertauswahl zurücksetzen",{updateRisk { clearPicks(it) }})
            Btn("Fehlende Angaben ergänzen",{nav.go(Screen.New)})
            Toggle("Angaben geprüft",cfg["review"]=="yes","Profil, Erkrankungen, Behandlung und deutsche Risikoregion stimmen. Bei historischen Werten müssen die Angaben zum damaligen Zeitpunkt passen.") {
                set("review",if(it) "yes" else "")
            }
        }
        FamilyPanel(r)
        Section("Berechnungsgrundlage und Quellen") {
            Small("Risikomodifikatoren · ESC/EAS 2025, Box 1. DLCN · ESC/EAS 2019, Tabelle 12, 10.1093/eurheartj/ehz455.")
            Small("ESC/EAS 2025 · 10.1093/eurheartj/ehaf190 · SCORE2 und SCORE2-OP ab 2 / 10 / 20 % moderat, hoch und sehr hoch. Diabetes gemäß ESC 2023 (ehad192) ab 5 / 10 / 20 %.")
            Small("SCORE2 (40–69) ehab309 · SCORE2-OP (70–89) ehab312 · SCORE2-Diabetes (40–69) ehad260 · LIFE-CVD2 (hier 35–39) 10.1093/eurjpc/zwae174.")
            Small("Schätzung zur Orientierung. Zielwert und Behandlung ärztlich besprechen. Medikamente nicht eigenständig ändern.")
        }
    }
}
