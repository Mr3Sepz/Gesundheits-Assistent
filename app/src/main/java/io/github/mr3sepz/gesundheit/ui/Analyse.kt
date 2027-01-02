@file:OptIn(ExperimentalLayoutApi::class)
package io.github.mr3sepz.gesundheit.ui

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import java.io.ByteArrayOutputStream
import java.time.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val sleepKey = "" to "SLEEP"
private val alcoholKey = "" to "ALCOHOL"
private val wearNightKey = "" to "WEAR_NIGHT"
private val wearEventKey = "" to "WEAR_EVENT"
private val hbNightKey="" to "HB_NIGHT"
private val hbEventKey="" to "HB_EVENT"
internal object Sel { var compact by mutableStateOf(false); var measure by mutableIntStateOf(0); var burden by mutableStateOf(false); var wearFilter by mutableStateOf(WearO2.Filter.COUNTED); var drug by mutableStateOf<Pair<String,String>?>(null); var cat by mutableStateOf(Cat.PRESSURE); val types = mutableStateMapOf<Cat, Set<String>>(); var days by mutableIntStateOf(30); var from by mutableStateOf(LocalDate.now().minusMonths(3)); var to by mutableStateOf(LocalDate.now()); var trend by mutableStateOf(false); var table by mutableStateOf(false); var wearIndividual by mutableStateOf(false) }

@Composable
fun AnalyseTab(s: AppState, now: LocalDateTime) {
    val nav = LocalNav.current; val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val layer = rememberGraphicsLayer(); val bg = MaterialTheme.colorScheme.background
    val ldlGoal=LocalRisk.current.range
    val chartable = Catalog.all.filter { it.kind in setOf(Kind.RESULT, Kind.VALUE, Kind.PRESSURE, Kind.DURATION) || it.id==T.MED }; val used = remember(s.entries) { s.entries.mapTo(HashSet()) { it.type } }
    val cats = Cat.entries.filter { c -> chartable.any { it.cat == c } }; val metrics = chartable.filter { it.cat == Sel.cat && (it.id in used || (it.id==T.MED && s.plans.isNotEmpty()) || it.cat == Cat.PRESSURE) }
    val options = B12Overview.filters(metrics.map { it.id }).mapNotNull { Catalog.get(it) }
    val selected = Sel.types[Sel.cat]?.filter { t -> options.any { it.id == t } }?.toSet()?.takeIf { it.isNotEmpty() } ?: (if (Sel.cat == Cat.PRESSURE) setOf(T.PRESS) else options.filter { it.id != T.HEIGHT }.take(if (Sel.cat == Cat.LIPID) 4 else 1).map { it.id }.toSet())
    var liverMode by remember { mutableStateOf(true) }
    var averageAlcohol by remember { mutableStateOf(false) }
    val hepatic=Sel.cat==Cat.LIVER && liverMode && !Sel.table
    val chosen = if(hepatic) Liver.labs.toSet() else B12Overview.expanded(selected)
    val from = if (Sel.days == -1) Sel.from else if (Sel.days == 0) LocalDate.MIN else now.toLocalDate().minusDays(Sel.days - 1L); val to = if (Sel.days == -1) Sel.to else now.toLocalDate()
    val nightMode=Sel.cat==Cat.WEAR && Sel.measure>=2 && !Sel.table
    val wf=if(nightMode) WearO2.Filter.COUNTED else Sel.wearFilter
    val choices=remember(s.entries,s.plans) { s.drugs() }
    var mainDrug by remember(choices) { mutableStateOf(choices.firstOrNull()) }
    val raw = if(Sel.cat==Cat.MED && !Sel.table) remember(s,mainDrug,from,to) {
        mainDrug?.let { k -> s.drugTrack(k,from,to).values.filterValues { it>0 }.toSortedMap().map { (d,v) ->
            Entry(type=T.MED,at=d.atStartOfDay(),v1=v,v2=1.0,attrs=mapOf("name" to k.first,"unit" to k.second))
        } }.orEmpty()
    } else remember(s.entries, chosen, from, to, Sel.table,wf) { s.entries.filter {
        val date=if (!Sel.table && it.type==T.ALCOHOL) it.at.toLocalDate().plusDays(1) else it.at.toLocalDate()
        it.type in chosen && date in from..to
    }.filter { it.type!=T.WEAR || wf==WearO2.Filter.COUNTED || it.source==Oxi.SOURCE }.map { WearO2.select(it,wf) } }
    val rawResults=remember(s.entries,from,to,Sel.cat) {
        if(Sel.cat!=Cat.WEAR) emptyList() else {
            val windows=Sleep.index(s.entries)
            s.entries.filter { it.type==T.WEAR && it.at.toLocalDate() in from..to }.map { e ->
                val d=e.at.toLocalDate()
                NightResult(d,Oxi.burden(e),Oxygen.read(windows[d]),e.v3?.toInt())
            }.sortedBy { it.day }
        }
    }
    val shown = metrics.filter { it.id in chosen }
    val combinedB12 = T.VIT_B12 in chosen && T.HOLO_TC in chosen
    val labels=s.config.labels.filter { tag -> choices.any { tag in s.config.assigned[it.first.medKey()].orEmpty() } }
    val allOptions = listOf<Pair<Pair<String,String>?,String>>(null to "Keine") +
        (if(T.SLEEP in chosen) emptyList() else listOf(sleepKey to "Schlafdauer (h)")) +
        (if(T.ALCOHOL in chosen) emptyList() else listOf(alcoholKey to "Alkohol (g/Tag)")) +
        (if(Sel.cat==Cat.WEAR) emptyList() else listOf(wearNightKey to "O₂-Ereignisse/Nacht",wearEventKey to "O₂-Einzelereignisse",hbNightKey to "HBₒₓᵢ/Nacht",hbEventKey to "HBₒₓᵢ · Ereignisfläche")) +
        labels.map { ("" to "LABEL:$it") to "Label · $it" } +
        choices.map { it to (it.first + if (it.second.isBlank()) "" else " (${it.second})") }
    val secondaryOptions=if(hepatic) allOptions.filterNot { it.first in listOf(sleepKey,wearNightKey,wearEventKey,hbNightKey,hbEventKey) } else allOptions
    val selection = Sel.drug?.takeIf { key -> secondaryOptions.any { it.first==key } }
    val hasNight=chosen.any { it.nightMetric() } && !Sel.table
    val onlyNight=hasNight && chosen.all { it.nightMetric() }
    val noonSlot=T.SLEEP in chosen || (T.WEAR in chosen && Sel.wearIndividual && !nightMode)
    fun dose(key:Pair<String,String>)=if(onlyNight) s.nightDrugTrack(key,from,to).copy(noonSlot=noonSlot) else s.drugTrack(key,from,to)
    val basic = remember(selection,s,from,to,raw,chosen,wf,onlyNight,noonSlot) {
        selection?.let { (name,unit) ->
            val wear = (selection==wearNightKey || selection==hbNightKey) || (selection==wearEventKey || selection==hbEventKey)
            val secondaryDates = when {
                selection==sleepKey -> s.entries.filter { it.type==T.SLEEP }.map { it.at.toLocalDate() }
                selection==alcoholKey -> s.entries.filter { it.type==T.ALCOHOL }.map { it.at.toLocalDate() }
                wear -> s.entries.filter { it.type==T.WEAR }.map { it.at.toLocalDate() }
                else -> s.plans.filter { it.name.trim().equals(name,true) }.map { it.start.toLocalDate() }
            }
            val start = if (from != LocalDate.MIN) from else
                minOf(raw.minOfOrNull { it.at.toLocalDate() } ?: to,secondaryDates.minOrNull() ?: to)
            if (start>to || raw.isEmpty()) null else if(selection==sleepKey) {
                val nights=Sleep.index(s.entries).filterKeys { it in start..to }
                DoseTrack("Schlafdauer","h",start,to,nights.mapValues { it.value.v1!! },sleep=nights)
            } else if(selection==alcoholKey) {
                // Auch der am Vortag beginnende Alkoholbalken kann in die gewählte Messnacht reichen.
                val first=start.minusDays(1)
                val values=s.entries.filter { it.type==T.ALCOHOL && it.at.toLocalDate() in first..to && it.v1!=null }
                    .sortedBy { it.at }.associate { it.at.toLocalDate() to it.v1!! }
                DoseTrack("Alkohol","g",first,to,values,true)
            } else if(wear) {
                val last=to
                val nightEnd=if((selection==wearEventKey || selection==hbEventKey) && T.SLEEP !in chosen && T.ALCOHOL !in chosen) to.plusDays(1) else last
                val hb=selection==hbEventKey || selection==hbNightKey
                if(hb && wf==WearO2.Filter.OUT) return@let null
                val nights=s.entries.filter { it.type==T.WEAR && it.at.toLocalDate() in start..nightEnd && (wf==WearO2.Filter.COUNTED || it.source==Oxi.SOURCE) }.map { WearO2.select(it,wf) }
                val values=nights.mapNotNull { e -> (if(hb) Oxi.burden(e) else e.v1)?.let { e.at.toLocalDate() to it } }.toMap()
                // Für eine Einzelmessung nach Mittag liegt das Ereignis in der Nacht des folgenden Morgens.
                val events=if((selection==wearEventKey || selection==hbEventKey)) {
                    val end=if(T.ALCOHOL in chosen || T.SLEEP in chosen) AlcoholDay.start(to) else to.plusDays(1).atStartOfDay()
                    WearO2.eventTimes(nights.filter { !hb || it.source==Oxi.SOURCE },WearO2.Filter.ALL)
                        .filter { it>=(if(T.SLEEP in chosen || T.ALCOHOL in chosen) start.minusDays(1).atTime(12,0) else start.atStartOfDay()) && it<end }
                } else null
                DoseTrack("O₂",if(hb) "%·min/h" else "Ereignisse",start,last,values,wear=true,eventTimes=events,wearLabel=wf.label,
                    burden=hb,quartiles=OxiReference.compare(hb,events!=null,wf),areas=if(hb && events!=null) Oxi.bars(nights).toMap() else emptyMap())
            } else if(name.isNotEmpty()) dose(name to unit) else null
        }
    }
    val group=selection?.takeIf { it.first.isEmpty() && it.second.startsWith("LABEL:") }?.second?.removePrefix("LABEL:")
    val candidates=remember(s,group,from,to,hasNight,onlyNight,noonSlot) {
        if(group==null) emptyList() else choices.filter { group in s.config.assigned[it.first.medKey()].orEmpty() }
            .map { dose(it) }.filter { it.events.isNotEmpty() ||
                (hasNight && !onlyNight && s.nightDrugTrack(it.name to it.unit,from,to).events.isNotEmpty()) }
    }
    var selectedDrugs by remember(candidates) { mutableStateOf(candidates.take(3)) }
    val tracks=if(group==null) listOfNotNull(basic) else selectedDrugs
    var filterMode by remember(selection) { mutableStateOf(EventMode.ALL) }
    val compare=Comparison(tracks,if(Sel.table || tracks.isEmpty()) EventMode.ALL else filterMode)
    val track=compare.primary
    val mixed=hasNight && !onlyNight && track!=null && !track.alcohol && !track.wear && track.sleep==null
    val nightCompare=remember(s,compare,mixed,noonSlot,from,to) {
        if(!mixed) compare else Comparison(tracks.map {
            s.nightDrugTrack(it.name to it.unit,from,to).copy(noonSlot=noonSlot)
        },compare.mode)
    }
    val data=remember(raw,compare,nightCompare) { raw.filter {
        val filter=if(it.type.nightMetric()) nightCompare else compare
        filter.accepts(if(it.type==T.ALCOHOL) it.at.toLocalDate().plusDays(1) else it.at.toLocalDate())
    } }
    val report=remember(hepatic,s.entries,s.config,from,to,compare,Sel.compact,averageAlcohol) {
        if(!hepatic) null else {
            val r=Liver.evaluate(s.entries,s.config,from,to)
            LiverReport(r.copy(points=r.points.filter { compare.accepts(it.day) }),compare,s.entries,Sel.compact || compare.filtered,averageAlcohol)
        }
    }
    val results=rawResults.filter { compare.accepts(it.day) }
    val charts=remember { linkedMapOf<Any,PrintChart>() }
    val view: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f)) { Chips(listOf("d" to "Diagramm", "t" to "Tabelle"), setOf(if (Sel.table) "t" else "d")) { Sel.table = it == "t" } }
            if (combinedB12) B12Info()
            if (!Sel.table && data.isNotEmpty() && shown.any { it.kind!=Kind.RESULT }) PdfButton(charts,s.entries,if(from==LocalDate.MIN) data.minOf { it.at.toLocalDate() } else from,to,results,Sel.compact || compare.filtered,compare.printTracks.firstOrNull()?.takeIf { it.alcohol }?.values,compare,s,data,nightCompare,report)
            if (!Sel.table) IconButton({ scope.launch { val b = layer.toImageBitmap().asAndroidBitmap(); val png = withContext(Dispatchers.Default) { ByteArrayOutputStream().also { o -> b.copy(Bitmap.Config.ARGB_8888, false).compress(Bitmap.CompressFormat.PNG, 100, o) }.toByteArray() }; Backup.share(ctx, "diagramm-${LocalDate.now()}.png", "image/png", png) } }, enabled = data.isNotEmpty()) { Icon(Icons.Default.Image, "Diagramm als Bild teilen") }
            IconButton({ Backup.share(ctx, "werte-${LocalDate.now()}.csv", "text/csv", Exporter.csv(data) { s.config.unit(it) }.toByteArray()) }, enabled = data.isNotEmpty()) { Icon(Icons.Default.Share, "Werte als CSV-Tabelle teilen") } }
    }
    val head: @Composable ColumnScope.() -> Unit = {
        Chips(cats.map { it.name to it.title }, setOf(Sel.cat.name)) { Sel.cat = Cat.valueOf(it) }
        if(Sel.cat==Cat.MED && !Sel.table) mainDrug?.let { key ->
            Choice("Medikament · Tagesdosis",choices.map { it to (it.first+" "+it.second) },key,{mainDrug=it})
        }
        if(Sel.cat==Cat.LIVER && !Sel.table) Choice("Ansicht",listOf(true to "Leber & Galle",false to "Einzelwerte"),liverMode,{liverMode=it})
        if (!hepatic && options.size > 1) { HorizontalDivider(); Chips(options.map { it.id to (if (it.id == T.PRESS) "Einzelmessungen" else it.short.removePrefix("Blutdruck ") + if (it.id == T.LPA_MG) " mg/dl" else if (it.id == T.LPA_NMOL) " nmol/l" else "") }, selected) { t -> val n = if (t in selected) selected - t else selected + t; if (n.isNotEmpty()) Sel.types[Sel.cat] = n } }
        if(Sel.cat==Cat.WEAR && !nightMode) WearChoice(wf) { Sel.wearFilter=it }
        Choice("Zeitraum", periods, Sel.days, { Sel.days = it })
        if (Sel.days == -1) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { DateField("Von", Sel.from, { Sel.from = it }, Modifier.weight(1f)); DateField("Bis", Sel.to, { Sel.to = it }, Modifier.weight(1f)) }
    }
    if (Sel.table) Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(horizontal = 16.dp)) { view() }
        Column(Modifier.heightIn(max = 270.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = head)
        if (data.isEmpty()) Text("Für diesen Zeitraum gibt es keine Werte.", Modifier.padding(16.dp)) else {
            // Laborwerte und Durchschnitte eines Zeitpunkts stehen in einer Zeile, jede Art hat ihre Spalte.
            val rows = remember(data) { data.groupBy { if (it.type in T.PRESSURES && it.type != T.PRESS) it.at.toLocalDate().atStartOfDay() else it.at }.toSortedMap(compareByDescending { it }).toList() }
            val pulse = shown.any { it.kind == Kind.PRESSURE }
            val cols = listOf("Datum") + shown.map { m -> val u = m.unit(s.config.unit(m.id)); m.short.removePrefix("Blutdruck ") + if (u.label.isNotEmpty()) "\n(${u.label})" else "" } + if (pulse) listOf("Puls") else emptyList()
            DataTable(cols, listOf(124.dp) + shown.map { 112.dp } + if (pulse) listOf(if (shown.size > 1) 150.dp else 64.dp) else emptyList(), rows.size, { i -> val (at, l) = rows[i]
                listOf(if (l.all { it.type in T.PRESSURES && it.type != T.PRESS }) at.format(dDate) else at.format(dShort)) + shown.map { m -> l.filter { it.type == m.id }.joinToString("\n") { Exporter.valueText(it, s.config.unit(m.id), false) + (if(m.id==T.LDL && ldlGoal!=null) ldlGoal.label(m.unit(s.config.unit(m.id)))+" "+ldlGoal.flag(it.v1 ?: 0.0) else Labs.label(it,s.config.unit(m.id))).let { label -> if(label.isEmpty()) "" else "\n$label" } } } + if (pulse) listOf(shown.filter { it.kind == Kind.PRESSURE }.joinToString(" / ") { m -> l.firstOrNull { it.type == m.id }?.v3?.let { fmt(it) } ?: "–" }) else emptyList() },
                { i -> nav.edit(rows[i].second.first()) }, modifier = Modifier.weight(1f).fillMaxWidth(), b12Cell = { row,col ->
                    val id = shown.getOrNull(col-1)?.id
                    if (id==T.VIT_B12 || id==T.HOLO_TC) rows[row].second.singleOrNull { it.type==id } else null
                }) } }
    else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp).widthIn(max = 900.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        view(); head()
        Toggle("Tage ohne Messwerte ausblenden",Sel.compact,"Die erste Y-Achse bestimmt die Tage für beide Diagramme. Zeitabstände werden verkürzt.") { Sel.compact=it }
         if(!hepatic && Sel.cat!=Cat.WEAR && chosen.any { it!=T.ALCOHOL && it!=T.SLEEP }) Toggle("Geglätteten Verlauf hervorheben", Sel.trend) { Sel.trend = it }
        if(Sel.cat==Cat.WEAR) {
            Choice("Messgröße",listOf(0 to "Anzahl",1 to "HBₒₓᵢ",2 to "ODI3",3 to "T90"),Sel.measure,{Sel.measure=it; Sel.burden=it==1})
            if(results.any { it.stats==null }) Small("ODI3 und T90 fehlen für einzelne Nächte. Bei früherem Import oder geänderter Schlafzeit bitte CSV erneut importieren. Fehlende Werte zählen nicht als null.")
            if(!nightMode)
            Choice("Darstellung",listOf(false to "Pro Nacht",true to "Einzelereignisse"),Sel.wearIndividual,{Sel.wearIndividual=it})
        }
        if (shown.any { it.kind != Kind.RESULT }) {
            Choice("Zweite Y-Achse",secondaryOptions,selection,{ Sel.drug=it })
            if(hepatic && track?.alcohol==true && filterMode!=EventMode.WITHOUT) {
                Choice("Alkohol zum Labortag",listOf(false to "Tagesmenge",true to "Ø 30 Vortage"),averageAlcohol,{averageAlcohol=it})
                if(averageAlcohol) Small("Nur erfasste Tage inklusive 0 g. Der Ereignisfilter bezieht sich weiterhin auf den einzelnen Vortag.")
            }
            if(group!=null && candidates.isEmpty()) Small("Keine Einnahmen dieses Labels im Zeitraum.")
            if(candidates.size>3) {
                Small("Bis zu drei Medikamente auswählen")
                candidates.forEach { drug ->
                    Toggle(drug.name+" ("+drug.unit+")",drug in selectedDrugs) { on ->
                        if(on && selectedDrugs.size<3) selectedDrugs=selectedDrugs+drug
                        if(!on) selectedDrugs=selectedDrugs-drug
                    }
                }
            }
            if(tracks.isNotEmpty()) {
                Chips(EventMode.entries.map { it.name to it.label },setOf(filterMode.name)) { filterMode=EventMode.valueOf(it) }
                if(track!=null && !track.alcohol && !track.wear && track.sleep==null)
                    Small((if(hasNight) "Für Schlafwerte zählen Einnahmen ab dem vorherigen Aufwachen bis unmittelbar vor dem nächsten Aufwachen. Datum der Nacht = Aufwachdatum. Fehlende Aufwachzeiten aus den Einstellungen. " else "")+
                        (if(!onlyNight) "Für andere Werte gilt der Kalendertag. " else "")+
                        "Plan und Einzeleinnahmen, keine Aussage zur tatsächlichen Wirkung. Ohne Event = keine dokumentierte oder geplante Einnahme.")
            }
        }
        if((selection==wearEventKey || selection==hbEventKey) || (selection==wearNightKey || selection==hbNightKey)) {
            WearChoice(wf) { Sel.wearFilter=it }
            if((selection==hbEventKey || selection==hbNightKey) && wf==WearO2.Filter.OUT) Small("Nicht gewertete Ereignisse tragen nicht zur Belastung bei.")
            var info by remember { mutableStateOf(false) }
            IconButton({info=!info}) { Icon(Icons.Default.Info,"WearO2-Regel anzeigen") }
            if(info) WearExplanation()
        }
        if((Sel.cat==Cat.WEAR || (selection==wearEventKey || selection==hbEventKey) || (selection==wearNightKey || selection==hbNightKey)) && s.entries.any { it.type==T.WEAR && it.source!=Oxi.SOURCE && it.at.toLocalDate() in from..to })
            Small("Frühere Importe zählen nur bei „Alle gewerteten“. Für die Einteilung bitte erneut importieren.")
        val x = LocalExtra.current
        CompositionLocalProvider(LocalCompare provides compare,LocalCharts provides charts, LocalAnalysis provides s) {
        Column(Modifier.drawWithContent { layer.record { drawRect(bg); this@drawWithContent.drawContent() }; drawLayer(layer) }.padding(4.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (shown.isEmpty() || data.isEmpty()) Text("Für diese Auswahl gibt es im Zeitraum keine Werte.")
            else if(report!=null) LiverView(report)
            else if(Sel.cat==Cat.MED) mainDrug?.let { k ->
                Block(k.first+" · Tagesdosis",listOf(Series(k.first,x.series[0],data.map { it.at to it.v1!! },style=PlotStyle.DAY_BAR)),emptyList(),k.second,track=track)
            }
            else if(nightMode) {
                val m=OxygenScale.entries[Sel.measure-1]
                var info by remember { mutableStateOf(false) }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(m.title+" pro Nacht",Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
                    IconButton({ info=!info }) { Icon(Icons.Default.Info,"WearO2-Regel anzeigen") }
                }
                if(info) WearExplanation()
                val points=results.mapNotNull { r -> r.value(m)?.let { r.day.atStartOfDay() to it } }
                LineChart(listOf(Series(m.title,x.series[0],points,wear=true,quartiles=true,style=PlotStyle.DAY_BAR)),emptyList(),m.unit,false,track=track,title=m.title+" pro Nacht")
                Small(if(m==OxygenScale.T90) "Anteil unter 90 % · gültige Messzeit" else "Abfälle je gültiger Messstunde · Aufwachdatum")
            }
            else if(Sel.cat==Cat.WEAR) WearChart(data,x.series[0],Sel.wearIndividual,track,wf,Sel.burden)
            else if (Sel.cat == Cat.PRESSURE) {
                // Unterschiedliche Zeitfenster brauchen getrennte Dosisachsen.
                shown.groupBy { mixed && it.id==T.PRESS_NIGHT }.forEach { (isNight,metricsForAxis) ->
                    val axis=if(isNight) nightCompare else compare
                    val valuesForAxis=data.filter { e -> metricsForAxis.any { it.id==e.type } }
                    if(valuesForAxis.isNotEmpty()) CompositionLocalProvider(LocalCompare provides axis) {
                        val label=metricsForAxis.joinToString(", ") { pressureName(it.id) }
                        val series = metricsForAxis.flatMapIndexed { i,m ->
                            val rows=valuesForAxis.filter { it.type==m.id }
                            val pre=if(metricsForAxis.size>1) pressureName(m.id)+" · " else ""
                            listOf(Series(pre+"systolisch",x.series[(i*2)%8],rows.mapNotNull { e -> e.v1?.let { e.at to it } },pressure=m.id),
                                Series(pre+"diastolisch",x.series[(i*2+1)%8],rows.mapNotNull { e -> e.v2?.let { e.at to it } },true,pressure=m.id))
                        }
                        val refs = if(metricsForAxis.size==1 && metricsForAxis.first().id in bpTypes)
                            s.config.bpTarget(metricsForAxis.first().id,valuesForAxis.maxOf { it.at.toLocalDate() }).map { Ref(it.toDouble(),it.toString(),x.good) }
                        else if (metricsForAxis.size == 1) metricsForAxis[0].refs.map { Ref(it.value,it.label,x.good) } else emptyList()
                        if(metricsForAxis.size==1 && metricsForAxis.first().id in bpTypes && valuesForAxis.any { it.v1!=null && it.v2!=null }) PressureSummary(s,valuesForAxis,metricsForAxis.first().id)
                        Block("Blutdruck – "+label,series,refs,"mmHg",track=axis.primary)
                    }
                }
            } else {
                if (combinedB12) {
                    fun points(type: String) = data.filter { it.type == type }.mapNotNull { e -> B12Overview.totalPmol(e)?.let { e.at to it } }
                    val series = listOf(
                        Series("Gesamt-B12 (gemessen)", x.series[0], points(T.VIT_B12)),
                        Series("Holo-TC × 4 (geschätzt)", x.series[1], points(T.HOLO_TC), style = PlotStyle.POINTS)
                    )
                    if (series.any { it.points.isNotEmpty() }) {
                        val u = Catalog.get(T.VIT_B12)!!.unit(1)
                        val default = LabRange.decode(s.config.labDefaults[T.VIT_B12])?.takeIf { it.valid }
                        val bands = data.filter { B12Overview.filterId(it.type)==T.VIT_B12 && it.v1!=null }
                            .sortedBy { it.at }.map { e ->
                                val saved = if (e.type==T.VIT_B12) LabRange.decode(e.attrs["ref"])?.takeIf { it.valid } else null
                                val r = saved ?: default ?: Labs.auto(T.VIT_B12,s.config.person,e.at.toLocalDate())
                                Band(e.at,r.low?.let(u::fromBase),r.high?.let(u::fromBase),r.label(u))
                            }
                        Block("Vitamin B12 – gemeinsamer Verlauf", series, emptyList(), "pmol/l", bands, track, joinPoints=true)
                        Small("Grüner Bereich für Gesamt-B12 · " + bands.map { it.label }.distinct().joinToString(" / "))
                        Small("Holo-TC × 4: grobe Hochrechnung unter der Annahme eines Anteils von 25 %. Der tatsächliche Anteil schwankt. Die Linie verbindet Messungen und Schätzungen. Das grüne Band gilt nur für gemessenes Gesamt-B12.")
                    }
                }
                shown.filterNot { combinedB12 && it.id in setOf(T.VIT_B12, T.HOLO_TC) }.groupBy { if (it.id==T.SLEEP || it.cat == Cat.LIVER || Labs.numeric(it)) it.id else it.unit(s.config.unit(it.id)).label }.forEach { (_, ms) ->
                    val metric = ms.first()
                    val unit = metric.unit(s.config.unit(metric.id))
                    val u = unit.label
                    val samples = data.filter { it.type == metric.id }.sortedBy { it.at }
                    if (metric.kind == Kind.RESULT) {
                        Text(metric.name)
                        samples.takeLast(10).forEach { Small("${it.at.format(dDate)} · ${Exporter.valueText(it)}") }
                        if (samples.size>10) Small("Weitere Befunde in der Tabelle")
                        return@forEach
                    }
                    val bands = if (Labs.numeric(metric)) samples.map { e ->
                        val r = if(metric.id==T.LDL && ldlGoal!=null) ldlGoal else LabRange.decode(e.attrs["ref"])
                        Band(e.at,r?.low?.let(unit::fromBase),r?.high?.let(unit::fromBase),r?.label(unit) ?: "Keine Referenz")
                    } else emptyList()
                    val series = ms.mapIndexed { i, m ->
                        val un = m.unit(s.config.unit(m.id))
                        val points=data.filter { it.type==m.id }.mapNotNull { e -> e.v1?.let { e.at to un.fromBase(it) } }
                        if(m.id==T.SLEEP) {
                            val nights=Sleep.index(samples)
                            Series(m.short,x.series[1],nights.map { (day,e) -> day.minusDays(1).atTime(12,0) to e.v1!! },
                                style=PlotStyle.DAY_BAR,sleep=nights)
                        } else if(m.id==T.ALCOHOL && points.isNotEmpty()) {
                            val daily=points.sortedBy { it.first }.associate { it.first.toLocalDate() to it.second }
                            val start=if(from==LocalDate.MIN) daily.keys.min() else from.minusDays(1)
                            val days=generateSequence(start) { if(it<to.minusDays(1)) it.plusDays(1) else null }.toList()
                            Series(m.short,alcoholTint(MaterialTheme.colorScheme.surface),days.map { AlcoholDay.start(it) to (daily[it] ?: 0.0) },
                                absent=days.filterNot { it in daily }.toSet(),style=PlotStyle.DAY_BAR)
                        } else Series(m.short,x.series[i%8],points,signed=m.min<0)
                    }
                    val refs = if (ms.size == 1 && bands.isEmpty()) refs(s, ms[0], now).map { r -> val un = ms[0].unit(s.config.unit(ms[0].id)); Ref(un.fromBase(r.value), un.format(r.value), listOf(x.good, x.warn, x.bad)[r.level]) } else emptyList()
                    val axis=if(metric.id==T.SLEEP) nightCompare else compare
                    CompositionLocalProvider(LocalCompare provides axis) {
                        Block(ms.joinToString(", ") { it.short }, series, refs, u, bands,axis.primary)
                    }
                    if(metric.id==T.ALCOHOL) Small("12–12 Uhr · Lücke = keine Angabe · 0 g = alkoholfrei")
                    if (bands.isNotEmpty()) Small(bands.map { it.label }.distinct().joinToString(" / "))
                }
            }
        }
        }
        if(!hepatic) shown.forEach { m -> val l = data.filter { it.type == m.id }; if (m.id!=T.WEAR && m.id!=T.ALCOHOL && l.isNotEmpty() && m.kind != Kind.RESULT) Panel(m.name) { val u = m.unit(s.config.unit(m.id))
            if(m.id==T.SLEEP && l.any { it.source==Sleep.DEFAULT }) Small(Sleep.WARNING)
            if (m.kind == Kind.PRESSURE) { val q = Pressure.mean(l)!!; Text("Durchschnitt ${fmt(q.sys)}/${fmt(q.dia)} mmHg aus ${q.n} Werten"); Small("Systolisch ${fmt(l.minOf { it.v1 ?: 0.0 })}–${fmt(l.maxOf { it.v1 ?: 0.0 })}, diastolisch ${fmt(l.minOf { it.v2 ?: 0.0 })}–${fmt(l.maxOf { it.v2 ?: 0.0 })}") }
            else if(m.id==T.MED) {
                val v=l.mapNotNull { it.v1 }
                Text("Ø "+fmtShort(v.average())+" "+mainDrug?.second+" an "+v.size+" Tagen mit bekannter Dosis")
            }
            else { val v = l.mapNotNull { it.v1 }; Text("Durchschnitt ${u.format(v.average())} ${u.label} aus ${v.size} Werten"); Small("Kleinster ${u.format(v.min())}, größter ${u.format(v.max())}") } } }
        Spacer(Modifier.height(24.dp))
    }
}
/** Beim Gewicht ergeben sich die Linien aus Körpergröße und BMI-Grenzen. */
private fun refs(s: AppState, m: Metric, now: LocalDateTime): List<RefLine> {
    val h = s.entries.firstOrNull { it.type == T.HEIGHT && it.at <= now }?.v1?.div(100); val goal = s.config.targets.firstOrNull { it.metric == m.id }?.let { RefLine(it.goal, "Ziel", 0) }
    return (if (m.id == T.WEIGHT && h != null) listOf(RefLine(18.5 * h * h, "", 2), RefLine(s.config.person.maxBmi * h * h, "", 2)) else if (m.id == T.WAIST) listOf(RefLine(s.config.person.waistLimit, "", 2)) else if (m.id == T.HDL && !s.config.person.male) listOf(RefLine(46.0, "", 1)) else m.refs) + listOfNotNull(goal)
}

@Composable
private fun Block(title: String, series: List<Series>, refs: List<Ref>, unit: String, bands: List<Band> = emptyList(),track: DoseTrack? = null, joinPoints: Boolean = false) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(title, fontWeight = FontWeight.SemiBold)
    if (series.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) { series.filter { it.points.isNotEmpty() }.forEach { Row(verticalAlignment = Alignment.CenterVertically) { Canvas(Modifier.size(12.dp)) { drawCircle(it.color); }; Small(it.name + if (it.hollow) " (gestrichelt)" else "", modifier = Modifier.padding(start = 6.dp)) } } }
    LineChart(series, refs, unit, Sel.trend && title!="Alkohol",bands=bands,track=track,joinPoints=joinPoints,title=title) }

@Composable
fun ComparePage(s: AppState) {
    val nav = LocalNav.current; val t = LocalDate.now(); val ctx = LocalContext.current
    var a0 by remember { mutableStateOf(t.minusDays(29)) }; var a1 by remember { mutableStateOf(t) }; var b0 by remember { mutableStateOf(t.minusDays(59)) }; var b1 by remember { mutableStateOf(t.minusDays(30)) }; var two by remember { mutableStateOf(true) }
    val r = remember(s.entries, a0, a1, b0, b1, two) { if (a0 > a1 || two && b0 > b1) null else Summary.compare(Summary(s.entries, a0, a1), if (two) Summary(s.entries, b0, b1) else null) { s.config.unit(it) } }
    fun set(d: Long) { a1 = t; a0 = t.minusDays(d - 1); b1 = a0.minusDays(1); b0 = b1.minusDays(d - 1) }
    Page("Zeiträume vergleichen", nav::back, actions = { IconButton({ r?.let { l -> Backup.share(ctx, "vergleich-$t.csv", "text/csv", ("\uFEFFBereich;Wert;${a0.format(dDate)}–${a1.format(dDate)};" + (if (two) "${b0.format(dDate)}–${b1.format(dDate)}" else "") + ";Unterschied\r\n" + l.joinToString("") { (n, rows) -> rows.joinToString("") { "$n;${it.label};${it.a};${it.b};${it.diff}\r\n" } }).toByteArray()) } }) { Icon(Icons.Default.Share, "Als CSV teilen") } }) {
        Chips(listOf("7" to "7 Tage", "30" to "30 Tage", "91" to "3 Monate", "182" to "6 Monate", "365" to "1 Jahr"), emptySet()) { set(it.toLong()) }
        Text("Hauptzeitraum", style = MaterialTheme.typography.labelLarge); Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { DateField("Von", a0, { a0 = it }, Modifier.weight(1f)); DateField("Bis", a1, { a1 = it }, Modifier.weight(1f)) }
        Toggle("Mit zweitem Zeitraum vergleichen", two) { two = it }
        if (two) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { DateField("Von", b0, { b0 = it }, Modifier.weight(1f)); DateField("Bis", b1, { b1 = it }, Modifier.weight(1f)) }
        if (r == null) Text("Das Anfangsdatum liegt nach dem Enddatum.", color = MaterialTheme.colorScheme.error) else if (r.isEmpty()) Text("In diesen Zeiträumen gibt es keine Werte.")
        r?.forEach { (n, rows) -> Panel(n) { if (two) Row { Spacer(Modifier.weight(1.6f)); listOf("Haupt", "Vergleich", "Unterschied").forEach { Small(it, modifier = Modifier.weight(1f)) } }
            rows.forEach { x -> Row { Text(x.label, Modifier.weight(1.6f), style = MaterialTheme.typography.bodyMedium); Text(x.a, Modifier.weight(1f), fontWeight = FontWeight.SemiBold); if (two) { Text(x.b, Modifier.weight(1f)); Text(x.diff, Modifier.weight(1f)) } } } } }
    }
}

@Composable
internal fun WearChart(entries:List<Entry>,color:androidx.compose.ui.graphics.Color,individual:Boolean=false,track:DoseTrack?=null,filter:WearO2.Filter=WearO2.Filter.COUNTED,burden:Boolean=false) {
    var info by remember { mutableStateOf(false) }
    Row(verticalAlignment=Alignment.CenterVertically) {
        val title=if(burden) (if(individual) "HBₒₓᵢ · Ereignisfläche" else "HBₒₓᵢ/Nacht") else if(individual) "O₂-Einzelereignisse" else "O₂-Ereignisse/Nacht"
        Text(title,Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
        IconButton({ info=!info }) { Icon(Icons.Default.Info,"WearO2-Regel anzeigen") }
    }
    if(info) WearExplanation()
    Small(filter.label)
    val tone=when(filter) {
        WearO2.Filter.HIGH -> wearColor(WearO2.Grade.HIGH)
        WearO2.Filter.NORMAL -> wearColor(WearO2.Grade.NORMAL)
        WearO2.Filter.OUT -> wearColor(WearO2.Grade.OUT)
        else -> color
    }
    if(burden) {
        if(filter==WearO2.Filter.OUT) { Small("Nicht gewertete Ereignisse tragen nicht zur Belastung bei."); return }
        val points=remember(entries,individual) {
            if(individual) Oxi.bars(entries) else entries.mapNotNull { e -> Oxi.burden(e)?.let { e.at to it } }.sortedBy { it.first }
        }
        val title=if(individual) "HBₒₓᵢ · Ereignisfläche" else "HBₒₓᵢ/Nacht"
        if(points.isEmpty()) Small("Keine passenden HBₒₓᵢ-Daten. Ältere Nächte bitte erneut importieren.")
        else LineChart(listOf(Series(title,tone,points,wear=true,quartiles=OxiReference.compare(true,individual,filter),style=if(individual) PlotStyle.EVENT else PlotStyle.DAY_BAR)),emptyList(),
            if(individual) "%·min" else "%·min/h",false,track=track,title=title+" · "+filter.label)
        Small(if(individual) "Balkenhöhe = Fläche des einzelnen Abfalls ab Ereignisbeginn." else "Summe der Flächen je Schlafstunde · Aufwachdatum")
        return
    }
    // Eine Linie verbindet nur direkt aufeinanderfolgende Messnächte.
    val segments=remember(entries,tone,individual,filter) {
        if(individual) {
            val marks=WearO2.eventTimes(entries,filter).map { it to 1.0 }
            val empty=entries.filter { it.v1==0.0 }.map { it.at to 0.0 }
            listOf(Series("O₂-Einzelereignis",tone,marks,wear=true,style=PlotStyle.EVENT),
                Series("Messnacht ohne Ereignis",tone,empty,wear=true,style=PlotStyle.EVENT))
        } else {
        val parts=mutableListOf<MutableList<Pair<LocalDateTime,Double>>>()
        for(e in entries.sortedBy { it.at }) {
            if(parts.lastOrNull()?.lastOrNull()?.first?.plusDays(1)!=e.at) parts.add(mutableListOf())
            parts.last().add(e.at to e.v1!!)
        }
        parts.map { Series("WearO2",tone,it,wear=true) }
        }
    }
    LineChart(segments,emptyList(),"Ereignisse",false,track=track,title=(if(individual) "O₂-Einzelereignisse" else "O₂-Ereignisse/Nacht")+" · "+filter.label)
    Small(if(individual) "Markierung = Ereignisbeginn (lokale Uhrzeit) · Punkt bei 0 = Messnacht ohne Ereignis" else "0 = gemessen ohne passendes Ereignis · Lücke = keine Messnacht")
}
