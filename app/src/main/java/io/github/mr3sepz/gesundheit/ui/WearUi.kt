package io.github.mr3sepz.gesundheit.ui

import androidx.compose.runtime.Composable
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import io.github.mr3sepz.gesundheit.core.WearO2

@Composable
internal fun WearChoice(value:WearO2.Filter,all:Boolean=false,change:(WearO2.Filter)->Unit) {
    Choice("O₂-Ereignisse",WearO2.Filter.entries.filter { all || it!=WearO2.Filter.ALL }.map { it to it.label },value,change)
}

@Composable
internal fun wearColor(g:WearO2.Grade):Color {
    val dark=MaterialTheme.colorScheme.surface.luminance()<0.5f
    return when(g) {
        WearO2.Grade.HIGH -> if(dark) Color(0xFFFF8787) else Color(0xFFAD171B)
        WearO2.Grade.NORMAL -> if(dark) Color(0xFFFFB362) else Color(0xFF9A4900)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}

@Composable
internal fun WearExplanation() {
    Panel("Experimentelles Monitoring") {
        Small("Filter E · Die Sättigung muss um mindestens 4 Prozentpunkte gegenüber dem Median der vorigen zwei Minuten fallen. Die Zeit zählt ab 2 Punkten Abfall bis zur Erholung auf höchstens einen Punkt unter dem Ausgangswert. Der gesamte Verlauf muss mindestens 24 Sekunden dauern und in der Schlafzeit liegen.")
        Small("Der höchste Puls von 20 Sekunden vor bis 8 Sekunden nach dem ersten Sauerstofftief muss mindestens 15 % über dem Vergleichswert liegen. Dieser ist der Median 90 bis 30 Sekunden vor Beginn. Das Fenster berücksichtigt die verzögerte Sauerstoffmessung am Finger.")
        Small("Besonders auffällig bei mindestens zwei Merkmalen · Tiefpunkt bei 91 % oder tiefer, Dauer ab 40 Sekunden, Pulsanstieg ab 25 %. Sonst auffällig. Beide Gruppen zählen.")
        Small("Unter 93 % bleiben auch nicht gewertete Fälle zur Kontrolle sichtbar. Messlücken trennen die Abschnitte. Bewegung ist Zusatzinformation. Manuelle Bewertungen gelten innerhalb der Schlafzeit.")
        Small("Die Nacht zählt zum Aufwachdatum. Ältere Importe ohne Messabschnitte bitte für Filter E neu importieren. Die Anzeige dient der persönlichen Beobachtung. Sie kann Schlafapnoe weder feststellen noch ausschließen.")
    }
}
