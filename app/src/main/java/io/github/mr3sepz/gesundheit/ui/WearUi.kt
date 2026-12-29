package io.github.mr3sepz.gesundheit.ui

import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.LocalUriHandler
import io.github.mr3sepz.gesundheit.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import io.github.mr3sepz.gesundheit.core.OxiReference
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
        Small(OxygenInfo.warning)
        val handler=LocalUriHandler.current
        OxygenScale.entries.forEachIndexed { i,m ->
            Text(m.title,style=MaterialTheme.typography.titleSmall)
            Small(OxygenInfo.advice[i])
            Text(OxygenInfo.examples[i],style=MaterialTheme.typography.bodySmall,fontStyle=FontStyle.Italic)
            val (name,url)=OxygenInfo.links[i]
            Text(name,Modifier.clickable { runCatching { handler.openUri(url) } },color=MaterialTheme.colorScheme.primary)
        }
        OxygenInfo.method.drop(2).forEach { Small(it) }
        OxygenInfo.links.drop(3).forEach { (name,url) ->
            Text(name,Modifier.clickable { runCatching { handler.openUri(url) } },color=MaterialTheme.colorScheme.primary)
        }
        OxiReference.paragraphs.forEach { Small(it) }
        Small("Quellen")
        OxiReference.sources.forEach { Small(it) }
    }
}

internal val oxiColors=listOf(Color(0xFF43956C),Color(0xFFA8B94F),Color(0xFFE29548),Color(0xFFCB6262))
internal fun oxiColor(value:Double)=oxiColors[OxiReference.band(value)]

@Composable
internal fun OxiLegend(scale:OxygenScale=OxygenScale.HB) {
    Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Small(if(scale==OxygenScale.HB) OxiReference.legend else scale.title+" · "+scale.unit+" · gestrichelte Farbschwellen")
        for(i in 0..2 step 2) Row(Modifier.fillMaxWidth()) {
            for(k in i..i+1) Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(oxiColors[k]))
                Spacer(Modifier.width(6.dp))
                Small(scale.labels[k])
            }
        }
        Small("Statistischer Vergleich · keine medizinischen Grenzwerte")
    }
}
