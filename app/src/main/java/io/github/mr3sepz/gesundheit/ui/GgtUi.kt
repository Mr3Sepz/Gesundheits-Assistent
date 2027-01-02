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
private fun GgtDialog(m:GgtModel,close:()->Unit) {
    var info by remember { mutableStateOf(false) }
    var base by remember(m) { mutableStateOf(m.base?.let { fmtShort(it) }.orEmpty()) }
    var km by remember { mutableStateOf("30") }
    val plan=remember(m) { List(7) { mutableStateOf("0") } }
    val amounts=plan.mapNotNull { parseNumber(it.value.ifBlank { "0" })?.takeIf { a -> a in 0.0..1000.0 } }
    val b=parseNumber(base)?.takeIf { it>=0 && it<(m.lab?.v1 ?: 0.0) }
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
        Text("${m.known.size}/90 Tage erfasst · ${m.known.count { it==0.0 }} alkoholfrei")
        Small("Ø ${fmt(m.mean,1)} g pro Tag · Maximum ${fmtShort(m.known.maxOrNull() ?: 0.0)} g")
        Small("Tage ohne Eingabe zählen hier als 0 g (${90-m.known.size} von 90 Tagen). Auch leere Planfelder zählen als 0 g. Das Tagebuch bleibt unverändert.")
        Field("Grundwert (Annahme)",base,{base=it},number=true,suffix="U/l",hint="Mitte des Befundbereichs, sofern unter dem Messwert. Sonst manuell.",error=if(base.isNotBlank() && b==null) "Ab 0 und unter der letzten Messung" else null)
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
            val curves=listOf(m.series(List(7){m.mean},k),m.series(amounts,k),m.series(List(7){0.0},k))
            val initial=curves[0][0]
            val colors=listOf(Color.Gray,Color(0xffef9837),Color(0xff419c75))
            val labels=listOf("Täglich bisheriger Ø","Dein Plan","Ohne Alkohol")
            val history=remember(m,k) { (0..90).map { GgtModel.load(m.history.take(it),k) } }
            GgtPlots(history,curves,m.history+amounts,colors,"Modellpunkte")
            for(i in listOf(1,2,0)) {
                val last=curves[i].last()
                val approx=m.estimate(b,initial,last)
                val change=if(initial>0) "${if(last>initial) "+" else ""}${fmt(100*(last/initial-1),1)} %" else "${fmt(last,2)} Modellpunkte"
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).background(colors[i]))
                    Small("  ${labels[i]} · $change"+(approx?.let { " · hypothetisch ≈ ${fmt(it)} U/l" } ?: ""))
                }
            }
            Small("Prozentangaben betreffen nur die modellierte Zusatzbelastung. U/l setzen voraus, dass die letzte Messung heute noch gilt. Bei Startwert null sind nur Modellpunkte möglich.")
            Text("Die Sättigung kann hohe Einzelmengen rechnerisch begünstigen. Trinken zu bündeln ist keine Empfehlung. Das Modell bildet akute Risiken nicht ab.")
        }
    } })
    if(info) AlertDialog({info=false},confirmButton={ TextButton({info=false}){Text("Schließen")} },title={Text("Wie das Modell entsteht")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Small("Nur Männer. Stranges et al. fanden nach Berücksichtigung der Gesamtmenge bei Männern im Mittel 50,4 U/l bei täglichem und 38,6 U/l bei reinem Wochenendkonsum. Bei Frauen zeigte sich ein anderes Muster. Die Querschnittsdaten beweisen keine Ursache und liefern keinen Km.")
            Small("Pro Tag zählt A / (Km + A), A in g. Bei Km ist die Hälfte erreicht. 30 g sind ein frei gewähltes Beispiel. Die Sättigung ist eine Hypothese. Maximalbeitrag 1. Kein Grenzwert für sicheres Trinken.")
            Small("Jeder Beitrag wird mit 2 hoch (−Alter in Tagen / 26) gewichtet. Orrego et al. beobachteten 26 Tage Halbwertszeit bei 32 abstinenten Patienten. Die Übertragung auf einzelne Tage ist experimentell.")
            Small("Die Summe B umfasst jeweils 90 Tage von Mittag bis Mittag. Der laufende Tag zählt nach Eintrag. Ältere Beiträge entfallen. Tage ohne Eintrag zählen auch im Durchschnitt als 0 g. Das kann den Konsum unterschätzen. Der Vergleich verteilt den bisherigen Durchschnitt gleichmäßig.")
            Small("Bei vorhandenem Befund, passendem Grundwert und B am Start > 0 gilt als Rechenbeispiel G = Grundwert + (letzte GGT − Grundwert) × B am Tag / B am Start. Die Mitte der Laborgrenzen ist eine Annahme. Der tatsächliche Grundwert und andere Ursachen einer Erhöhung bleiben unbekannt. Alte Befunde können stark abweichen.")
            Small("Kein medizinisch validiertes Verfahren. Planwerte fließen weder ins Tagebuch noch in die Risikoberechnung ein. Bei körperlicher Abhängigkeit eine Reduktion ärztlich begleiten lassen.")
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
    colors:List<Color>,unit:String
) {
    val grid=MaterialTheme.colorScheme.outlineVariant
    val blue=Color(0xff508fce)
    val past=bars.size-7
    val values=history+curves[1].drop(1)
    val first=past+1-history.size
    Text("90 Tage Rückblick und dein Plan")
    Small("Verlauf · $unit")
    GgtChart(values,137.dp) { y ->
        val dx=size.width/bars.size
        fun point(i:Int)=Offset((first+i)*dx,y(values[i]))
        drawLine(grid,Offset(past*dx,0f),Offset(past*dx,size.height))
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
    GgtChart(curves.flatten(),136.dp) { y ->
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
