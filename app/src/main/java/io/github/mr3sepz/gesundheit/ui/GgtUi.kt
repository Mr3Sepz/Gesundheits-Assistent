package io.github.mr3sepz.gesundheit.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.*
import java.time.format.DateTimeFormatter
import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import java.time.*

@Composable
internal fun GgtButton(state:AppState,now:LocalDateTime) {
    var show by remember { mutableStateOf(false) }
    val enabled=state.config.person.male
    Btn("GGT-Prognose · experimentell", {show=true},enabled=enabled)
    Small("Nur für Männer · hypothetischer Verlauf")
    if(show && enabled) {
        val model=remember(state,AlcoholDay.dayAt(now)) { GgtModel.create(state,now) }
        if(model!=null) GgtDialog(model) { show=false }
    }
}

@Composable
private fun GgtDialog(full:GgtModel,close:()->Unit) {
    var from by remember(full) { mutableStateOf(full.windowStart) }
    val m=remember(full,from) { full.from(from) }
    val days=m.history.size
    var info by remember { mutableStateOf(false) }
    var base by remember(full) { mutableStateOf(m.base?.let { fmtShort(it) }.orEmpty()) }
    var km by remember { mutableStateOf("30") }
    val plan=remember(full) { List(7) { mutableStateOf("0") } }
    val amounts=plan.mapNotNull { parseNumber(it.value.ifBlank { "0" })?.takeIf { a -> a in 0.0..1000.0 } }
    val b=parseNumber(base)?.takeIf { it>=0 && it<=(m.lab?.v1 ?: 0.0) }
    val k=parseNumber(km)?.takeIf { it.isFinite() && it>0 }
    AlertDialog(close,confirmButton={TextButton(close){Text("Schließen")}},title={
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text("GGT-Simulation",Modifier.weight(1f))
            IconButton({info=true}) { Icon(Icons.Default.Info,"GGT-Modell erklären") }
        }
    },text={ Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text("Experimentelle Prognose · nur für Männer")
        Small("Gedankenexperiment, keine Bestimmung der heutigen oder künftigen GGT. Der Plan wird beim Schließen verworfen.")
        val lab=m.lab
        Text(if(lab==null) "Kein GGT-Befund" else "Letzte Messung · ${fmtShort(lab.v1!!)} U/l am ${lab.at.format(Exporter.d)}")
        m.ref?.let { Small(it.label(MUnit("U/l"))) }
        GgtStart(full,from) { from=it }
        Small("Bis ${m.start.minusDays(1).format(Exporter.d)} · $days "+if(days==1) "Tag" else "Tage")
        Text("${m.known.size}/$days erfasst · ${m.known.count { it==0.0 }} alkoholfrei")
        Small("Ø ${fmt(m.mean,1)} g pro Tag · Maximum ${fmtShort(m.known.maxOrNull() ?: 0.0)} g")
        Small("Tage ohne Eingabe zählen hier als 0 g (${days-m.known.size} von $days). Auch leere Planfelder zählen als 0 g. Das Tagebuch bleibt unverändert.")
        Field("Grundwert (Annahme)",base,{base=it},number=true,suffix="U/l",hint="Mitte des Befundbereichs, sofern unter dem Messwert. Sonst manuell.",error=if(base.isNotBlank() && b==null) "Ab 0 bis zur letzten Messung" else null)
        Field("Km (Modellannahme)",km,{km=it},number=true,suffix="g",error=if(k==null) "Positive Zahl erforderlich" else null)
        Text("Plan · 7 Tage ab dem nächsten Mittag")
        plan.forEachIndexed { i,v ->
            Field(m.start.plusDays(i.toLong()).format(DateTimeFormatter.ofPattern("EEE, dd.MM.yyyy",java.util.Locale.GERMAN)),v.value,{v.value=it},number=true,suffix="g",error=if(parseNumber(v.value.ifBlank { "0" })?.let { it in 0.0..1000.0 }!=true) "Ungültige Menge" else null)
        }
        if(k!=null && amounts.size==7) {
            val total=amounts.sum()
            Text("Plan ${fmtShort(total)} g · ${amounts.count { it==0.0 }} alkoholfreie Tage")
            if(m.mean>0) {
                val pct=(total/(7*m.mean)-1)*100
                Small("Gegenüber dem bisherigen Tagesmittel ${if(pct>0) "+" else ""}${fmt(pct,1)} % Alkohol")
            }
            if(amounts.max()>0) Small("Höchste Tagesmenge im Plan · ${fmtShort(amounts.max())} g")
            val plans=listOf(List(7){m.mean},amounts,List(7){0.0})
            val simulations=plans.mapNotNull { m.corridor(it,k,b) }
            val inUnits=simulations.size==plans.size
            val curves=if(inUnits) simulations.map { it.middle.takeLast(8) } else plans.map { m.series(it,k) }
            val initial=curves[0][0]
            val colors=listOf(Color.Gray,Color(0xffef9837),Color(0xff419c75))
            val labels=listOf("Täglich bisheriger Ø","Dein Plan","Ohne Alkohol")
            val history=if(inUnits) simulations[1].middle.dropLast(7) else remember(m,k) { (0..days).map { GgtModel.load(m.history.take(it),k) } }
            if(inUnits) {
                val date=m.anchorDay!!.format(Exporter.d)
                Small("Blauer Punkt · ${fmtShort(history.first())} U/l am $date"+if(m.older) " angenommen. Befund vom ${m.lab!!.at.format(Exporter.d)} liegt vor dem Rückblick." else " gemessen.")
                Small("Planbeginn · ${m.start.format(Exporter.d)} · simuliert ≈ ${fmt(initial,1)} U/l")
            } else Small("Nur Modellpunkte. Für U/l werden ein GGT-Befund und ein Grundwert höchstens in Höhe des Befunds benötigt.")
            GgtPlots(history,curves,m.history+amounts,colors,if(inUnits) "GGT simuliert (U/l)" else "Modellpunkte",
                if(inUnits) simulations[1] else null)
            for(i in listOf(1,2,0)) {
                val last=curves[i].last()
                val change=if(initial>0) "${if(last>initial) "+" else ""}${fmt(100*(last/initial-1),1)} %" else "${fmt(last,2)} Modellpunkte"
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(colors[i]))
                    Small("  ${labels[i]} · $change"+(if(inUnits) " · ≈ ${fmt(last,1)} U/l" else ""))
                }
            }
            if(inUnits) {
                val span=simulations[1]
                Small("Dein Plan · Tag 7 · Modellspanne ${fmt(span.low.last(),2)} bis ${fmt(span.high.last(),2)} U/l")
            }
            Small(if(inUnits) "Änderung der simulierten GGT seit Planbeginn. Nur ein Rechenbeispiel, keine Vorhersage des Laborbefunds." else "Prozentangaben betreffen nur die Modellpunkte seit Planbeginn.")
            Text("Die Sättigung kann hohe Einzelmengen rechnerisch begünstigen. Trinken zu bündeln ist keine Empfehlung. Das Modell bildet akute Risiken nicht ab.")
        }
    } })
    if(info) AlertDialog({info=false},confirmButton={ TextButton({info=false}){Text("Schließen")} },title={Text("Wie das Modell entsteht")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Small("Nur Männer. Stranges et al. fanden nach Berücksichtigung der Gesamtmenge bei Männern im Mittel 50,4 U/l bei täglichem und 38,6 U/l bei reinem Wochenendkonsum. Bei Frauen zeigte sich ein anderes Muster. Die Querschnittsdaten beweisen keine Ursache und liefern keinen Km.")
            Small("Pro Tag zählt A / (Km + A), A in g. Bei Km ist die Hälfte erreicht. 30 g sind ein frei gewähltes Beispiel. Die Sättigung ist eine Hypothese. Maximalbeitrag 1. Kein Grenzwert für sicheres Trinken.")
            Small("Jeder Beitrag wird mit 2 hoch (−Alter in Tagen / 26) gewichtet. Orrego et al. beobachteten 26 Tage Halbwertszeit bei 32 abstinenten Patienten. Die Übertragung auf einzelne Tage ist experimentell.")
            Small("Wähle den ersten Tag der Rückschau im Kalender. Sie endet mit dem laufenden Alkoholtag und umfasst 1 bis 90 Tage von Mittag bis Mittag. Frühere Alkoholmengen bleiben unberücksichtigt. Fehlende Angaben zählen als 0 g. Das kann den Konsum unterschätzen. Der Vergleich verteilt den Durchschnitt der gewählten Tage gleichmäßig. Ohne U/l zeigt die Linie die gewichteten Beiträge ab dem gewählten Beginn, höchstens 90 Tage.")
            Small("Für U/l setzen wir die letzte Messung am Mittag des Messtags an. Ältere Befunde übernehmen wir als Annahme am linken Rand. Ab dort zählt jede Tagesmenge einmal. Die drei Pläne beginnen am nächsten Mittag mit demselben simulierten Wert.")
            Small("Vom Abstand zum Grundwert bleiben pro Tag rund 97,4 % übrig. Dann addieren wir den angenommenen maximalen Tageszuwachs × A / (Km + A). Bei 0 g entfällt der Zuwachs. Der maximale Zuwachs ist wissenschaftlich nicht bestimmt und beeinflusst den Verlauf stark. Auch die Mitte der Laborgrenzen ist nur ein Beispiel für den Grundwert.")
            Small("Die Linie verwendet 0,25 U/l maximalen Zuwachs pro Tag. Für das Farbband halbieren und verdoppeln wir diesen Faktor auf 0,125 und 0,50. Diese frei gewählten Szenarien zeigen, wie stark die Annahme das Ergebnis beeinflusst. Der tatsächliche Laborwert kann auch außerhalb liegen.")
            Small("Herleitung eines Beispiels · Randell et al. beobachteten nach 28 Tagen mit täglich 375 ml Wein bei gesunden Männern im Mittel 19,6 → 22,3 U/l. In 35 von 48 Durchgängen stieg die GGT. Die Studie bestimmt keinen maximalen Tageszuwachs.")
            Small("Nehmen wir 12 Vol.-% an, entsprechen 375 ml etwa 35,5 g Alkohol. Bei Km = 30 g wirken rund 54 % des Maximums. Mit 26 Tagen Halbwertszeit summieren sich 28 Tagesbeiträge auf etwa 20 volle Beiträge. Setzen wir den Ausgangswert als Grundwert an, ergeben 2,7 / (20 × 0,54) rund 0,25 U/l pro Tag. Andere Annahmen ergeben andere Zahlen.")
            Small("Eine kontrollierte Studie mit elf Männern fand nach drei Wochen mit täglich 40 g keinen signifikanten GGT-Effekt. Das Beispiel lässt sich daher nicht verlässlich auf Einzelpersonen übertragen. Ein sinkender Modellwert belegt keine Erholung der Leber.")
            Small("Kein medizinisch validiertes Verfahren. Planwerte fließen weder ins Tagebuch noch in die Risikoberechnung ein. Bei körperlicher Abhängigkeit eine Reduktion ärztlich begleiten lassen.")
            Small("Warum reicht die Grammzahl allein nicht? Bei 30 g und Km = 30 g ergibt die Formel ½. Der Tagesfaktor bestimmt, wie viele U/l diese Hälfte ausmacht. Die ACG-Leitlinie beschreibt große individuelle Unterschiede bei der GGT.")
            SourceButton("ACG-Leitlinie · Alkohol und Leber","https://pubmed.ncbi.nlm.nih.gov/38174913/")
            SourceButton("Randell et al. · Wein über 4 Wochen","https://pubmed.ncbi.nlm.nih.gov/9524293/")
            SourceButton("Kontrollstudie · 40 g täglich","https://pubmed.ncbi.nlm.nih.gov/12544006/")
            SourceButton("Stranges et al. 2004 · Tabelle 5","https://pubmed.ncbi.nlm.nih.gov/15201638/")
            SourceButton("Orrego et al. 1985","https://pubmed.ncbi.nlm.nih.gov/2859812/")
            SourceButton("Episodischer Konsum · 2019","https://pubmed.ncbi.nlm.nih.gov/30890357/")
        }
    })
}
@Composable
internal fun SourceButton(label:String,url:String) {
    val handler=LocalUriHandler.current
    TextButton({runCatching { handler.openUri(url) }}) { Text(label) }
}

/** Eine gemeinsame linke Kante hält Tagesbalken und Verlauf übereinander. */
@Composable
private fun GgtChart(
    values:List<Double>,height:Dp,zero:Boolean=false,
    plot:androidx.compose.ui.graphics.drawscope.DrawScope.((Double)->Float)->Unit
) {
    val grid=MaterialTheme.colorScheme.outlineVariant
    val ink=MaterialTheme.colorScheme.onSurfaceVariant
    val bottom=if(zero) 0.0 else kotlin.math.floor(values.min()).coerceAtLeast(0.0)
    val top=maxOf(bottom+1.0,kotlin.math.ceil(values.max()))
    val count=if(zero) 2 else 4
    val ticks=(0..count).map { top-(top-bottom)*it/count }
    val precision=when {
        ticks.all { it%1.0==0.0 } -> 0
        ticks.all { (it*10)%1.0==0.0 } -> 1
        else -> 2
    }
    Canvas(Modifier.fillMaxWidth().height(height).padding(vertical=10.dp)) {
        val pen=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color=ink.toArgb()
            textAlign=android.graphics.Paint.Align.RIGHT
            textSize=11.sp.toPx()
        }
        val left=47.dp.toPx()
        val labels=ticks.map { fmt(it,precision) }
        val available=left-6.dp.toPx()
        pen.textSize*=minOf(1f,available/labels.maxOf { pen.measureText(it) })
        val h=size.height
        fun y(value:Double)=h*((top-value)/(top-bottom)).toFloat()
        ticks.forEachIndexed { i,tick ->
            val at=y(tick)
            drawLine(grid,Offset(left,at),Offset(size.width,at))
            drawContext.canvas.nativeCanvas.drawText(labels[i],available,at-(pen.ascent()+pen.descent())/2,pen)
        }
        drawLine(grid,Offset(left,0f),Offset(left,h))
        inset(left,0f,0f,0f) { plot(::y) }
    }
}

@Composable
private fun GgtPlots(
    history:List<Double>,curves:List<List<Double>>,bars:List<Double?>,
    colors:List<Color>,unit:String,band:GgtModel.Corridor?
) {
    val grid=MaterialTheme.colorScheme.outlineVariant
    val blue=Color(0xff508fce)
    val past=bars.size-7
    val values=history+curves[1].drop(1)
    val first=past+1-history.size
    Text("$past "+(if(past==1) "Tag" else "Tage")+" Rückblick und dein Plan")
    Small("Verlauf · $unit")
    if(band!=null) Small("Linie · mittlere Modellreaktion\nFarbband · schwache bis starke Reaktion für deinen Plan. Keine statistische Vorhersagespanne.")
    val limits=if(band==null) values else band.low+band.high
    GgtChart(limits,150.dp) { y ->
        val dx=size.width/bars.size
        fun point(i:Int)=Offset((first+i)*dx,y(values[i]))
        drawLine(grid,Offset(past*dx,0f),Offset(past*dx,size.height))
        if(band!=null) {
            val split=history.lastIndex
            ribbon(band,0,split,first*dx,dx,y,blue)
            ribbon(band,split,values.lastIndex,first*dx,dx,y,colors[1])
        }
        for(i in 1 until values.size) {
            drawLine(if(i<history.size) blue else colors[1],point(i-1),point(i),1.8.dp.toPx())
        }
        drawCircle(blue,3.dp.toPx(),point(0))
    }
    Small("Alkohol · g/Tag")
    GgtChart(bars.map { it ?: 0.0 },86.dp,true) { y ->
        val dx=size.width/bars.size
        drawLine(grid,Offset(past*dx,0f),Offset(past*dx,size.height))
        bars.forEachIndexed { i,a ->
            val col=if(i<past) blue else colors[1]
            val h=if(a==null) 2.dp.toPx() else maxOf(1f,size.height-y(a))
            drawRect(if(a==null) Color.Gray else col,Offset(i*dx,size.height-h),Size(.88f*dx,h))
        }
    }
    Small("Blau · Rückblick   Orange · Plan\nGraue Markierung · kein Eintrag, als 0 g gerechnet")
    Text("Planbeginn bis Tag 7 · $unit")
    val zoom=if(band==null) curves.flatten() else curves.flatten()+band.low.takeLast(8)+band.high.takeLast(8)
    GgtChart(zoom,155.dp) { y ->
        if(band!=null) ribbon(band,band.low.lastIndex-7,band.low.lastIndex,
            -(band.low.lastIndex-7)*(size.width/7),size.width/7,y,colors[1])
        for(i in 0..7) {
            val x=i*size.width/7
            drawLine(grid,Offset(x,0f),Offset(x,size.height))
        }
        for(j in listOf(2,1,0)) {
            fun pt(i:Int)=Offset(i*size.width/7,y(curves[j][i]))
            for(i in 1..7) drawLine(colors[j],pt(i-1),pt(i),if(j==0) 1.4.dp.toPx() else 2.dp.toPx(),
                pathEffect=if(j==0) PathEffect.dashPathEffect(floatArrayOf(9f,6f)) else null)
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.ribbon(
    band:GgtModel.Corridor,start:Int,end:Int,origin:Float,step:Float,
    y:(Double)->Float,color:Color
) {
    if(start>=end) return
    fun x(i:Int)=origin+i*step
    val area=Path().apply {
        moveTo(x(start),y(band.high[start]))
        for(i in start+1..end) lineTo(x(i),y(band.high[i]))
        for(i in end downTo start) lineTo(x(i),y(band.low[i]))
        close()
    }
    drawPath(area,color.copy(alpha=.26f))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GgtStart(full:GgtModel,from:LocalDate,select:(LocalDate)->Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth()) {
        Icon(Icons.Default.CalendarMonth,null)
        Spacer(Modifier.width(6.dp))
        Text("Rückschau ab ${from.format(Exporter.d)}")
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
        for(n in listOf(7L,30L,90L)) {
            TextButton(onClick={select(full.start.minusDays(n))}) { Text("$n Tage") }
        }
    }
    if(!open) return
    val first=full.windowStart
    val last=full.start.minusDays(1)
    val allowed=remember(first,last) {
        object:SelectableDates {
            override fun isSelectableDate(utcTimeMillis:Long):Boolean =
                Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate() in first..last
            override fun isSelectableYear(year:Int)=year in first.year..last.year
        }
    }
    val picker=rememberDatePickerState(
        initialSelectedDateMillis=from.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        yearRange=first.year..last.year,selectableDates=allowed)
    DatePickerDialog(onDismissRequest={open=false},confirmButton={
        TextButton(enabled=picker.selectedDateMillis?.let(allowed::isSelectableDate)==true,onClick={
            picker.selectedDateMillis?.let {
                val day=Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                if(day in first..last) select(day)
            }
            open=false
        }) { Text("OK") }
    },dismissButton={ TextButton({open=false}) { Text("Abbrechen") } }) {
        DatePicker(picker,title=null)
    }
}
