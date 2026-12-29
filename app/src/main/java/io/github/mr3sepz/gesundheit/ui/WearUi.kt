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
        Small("HBₒₓᵢ · In Anlehnung an die Studie von 2023 (PMID 37531573). Ein Abfall und Wiederanstieg um jeweils mindestens 2 Prozentpunkte bilden ein Ereignis. Puls und Dauer sind keine Ausschlusskriterien.")
        Small("Die App richtet die Kurven am Tiefpunkt aus und sucht beidseits Hochpunkte der mittleren Nachtkurve (je maximal 60 s). Sie summiert die Fläche unter dem jeweiligen Ausgangsniveau innerhalb des Fensters und des Ereignisses. Pro Nacht wird durch die eingetragene Schlafzeit in Stunden geteilt. Messlücken können den Wert unterschätzen.")
        Small("Unter 40 % oder bei Messlücken wird getrennt. Abfälle ab 6 Punkten in 4 s unterbrechen die Messreihe. Eigene experimentelle Schwelle in Anlehnung an Andrés-Blanco et al. (2017, PMC5703515), dort Änderungen ab 4 Punkten pro Sekunde.")
        Small("Mit Pulsbeteiligung ab +6/min in Anlehnung an Ayappa et al. (2005, PMID 15716216). Eigene Näherung: Median der fünf Werte vor dem Abfall, Maximum ab Abfallbeginn im Fenster −20 bis +8 s um das erste Minimum. Bei fehlender Referenz bleibt der Puls unklassifiziert.")
        Small("Nur vollständige Ereignisse in der Schlafzeit zählen. Manuelle Ausschlüsse sind möglich. Die Methode ist für WearO2 nicht klinisch validiert. Eine Schlafapnoe lässt sich damit weder feststellen noch ausschließen.")
    }
}
