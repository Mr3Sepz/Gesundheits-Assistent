package io.github.mr3sepz.gesundheit.ui

import android.graphics.*
import android.graphics.pdf.PdfDocument
import io.github.mr3sepz.gesundheit.core.*
import java.io.ByteArrayOutputStream
import java.time.LocalDate

internal fun overviewNote(k:String):String=when(k) {
    in Overview.phases -> bounds(k).let { "Mittel der dokumentierten Phasen. Ab ${it[0]}/${it[1]} erhöht, ab ${it[2]}/${it[3]} mmHg im Hypertoniebereich. Beide Werte werden einzeln verglichen." }
    "DS","DD","DIP" -> "Dipping = 100 × (Wachwert des Vortags − Schlafwert) / Wachwert. Unter 0 nachts höher, unter 10 % geringe Absenkung, 10–20 % üblich, darüber stark. Nur vollständige Paare."
    "NIGHT" -> "Experimenteller Vergleich vollständiger Paare. A/B unter 120, C/D ab 120 mmHg systolisch im Schlaf. A/C über 10 %, B/D bis 10 % mittlere systolische Absenkung. Keine persönliche Risikoprognose."
    in Overview.oxygen -> OxygenScale.valueOf(k).ordinal.let { OxygenInfo.advice[it]+" "+OxygenInfo.method[it+1] }
    in Liver.names -> LiverInfo.explanation[when(k) { "DR"->1; "FLI"->2; "R"->3; else->0 }]
    T.VIT_B12,T.HOLO_TC -> "Gesamt-B12 und aktives B12 werden getrennt beurteilt. Die Näherung HoloTC × 4 in pmol/l ist individuell unsicher. Nur Messwerte zählen in der Statistik."
    T.VIT_D -> "25-OH-Vitamin D. Maßgeblich ist der zum Befund gespeicherte Bereich. Die Farbe liefert keine Dosierungsempfehlung."
    T.LDL -> "Für LDL zählt das persönliche Ziel aus den Einstellungen bzw. dem Risikorechner. Eine Zielüberschreitung zeigt keinen Schweregrad an."
    T.HDL -> "Bei HDL zählt die Untergrenze. Ein sehr hoher Wert garantiert keinen Schutz."
    T.LPA_MG,T.LPA_NMOL -> "Lipoprotein(a) wird in Masse oder Teilchenzahl angegeben. Die beiden Einheiten bleiben getrennt."
    T.TGC -> "Triglyceride hängen unter anderem vom Zeitpunkt der letzten Mahlzeit ab. Möglichst unter ähnlichen Bedingungen vergleichen."
    T.APOB -> "ApoB beschreibt die Zahl der potenziell gefäßschädigenden Lipoproteinpartikel. Das persönliche Ziel hängt vom Gesamtrisiko ab."
    else -> "Gesamtcholesterin umfasst mehrere Blutfettanteile und lässt sich zusammen mit LDL und HDL besser einordnen."
}
internal fun overviewSource(k:String):Pair<String,String>?=when(k) {
    in Overview.oxygen -> OxygenInfo.links[OxygenScale.valueOf(k).ordinal]
    "DS","DD","DIP","NIGHT" -> "De la Sierra et al. 2024 · Tabellen 4 und 5" to "https://pubmed.ncbi.nlm.nih.gov/38477142/"
    in Overview.phases -> "ESC 2024 · Tabelle 5" to "https://doi.org/10.1093/eurheartj/ehae178"
    in Liver.names -> LiverInfo.links[when(k) { "DR"->1; "FLI"->2; "R"->3; else->0 }]
    T.VIT_B12,T.HOLO_TC -> "BOND Review · Vitamin B12" to "https://doi.org/10.1093/jn/nxy201"
    T.VIT_D -> "NIH · Vitamin D" to "https://ods.od.nih.gov/factsheets/VitaminD-HealthProfessional/"
    else -> "ESC/EAS · Blutfette" to "https://doi.org/10.1093/eurheartj/ehz455"
}

internal object OverviewPdf:PdfLayout() {
    private data class Item(val k:String,val series:List<List<LiverPoint>>)
    fun render(d:OverviewData):ByteArray? {
        val doc=PdfDocument()
        var page=0
        val out=ByteArrayOutputStream()
        val sources=mutableMapOf<Int,List<PdfLink>>()
        try {
            for((topic,ids) in Overview.groups) {
                val start=d.from(topic)
                val blocks=ids.filter { it in d.plan.keys }.mapNotNull { k ->
                    val points=when(topic) {
                        Overview.BP -> d.bp(k,start)
                        Overview.OX -> d.oxygen(k,start)
                        else -> d.labs[k].orEmpty()
                    }
                    if(points.isEmpty()) null else Item(k,points.groupBy { it.key }.values.toList())
                }
                val groups=if(topic==Overview.BP) listOf(blocks.filter { it.k in Overview.phases },blocks.filter { it.k !in Overview.phases }).filter { it.isNotEmpty() } else blocks.chunked(3)
                for((idx,group) in groups.withIndex()) {
                    val p=doc.startPage(PdfDocument.PageInfo.Builder(595,842,++page).create())
                    val urls=mutableListOf<PdfLink>()
                    try {
                        with(p.canvas) {
                            frame("Übersicht",topic+"  ·  ${idx+1}/${groups.size}",start,d.end,page,when(topic) {
                                Overview.OX -> "Mittel je gültiger Nacht · Lücken ausgelassen · Studienfarben zur Orientierung · keine Diagnose"
                                Overview.BP -> "Systolisch blau · diastolisch violett · nur erfasste Phasen · Datum der Nacht nach dem Aufwachen"
                                else -> "Originalmessungen und ausgewählte Indizes · Referenz der letzten Messung · Lücken ausgelassen"
                            },false)
                            group.forEachIndexed { i,item -> block(item,98f+225*i,urls,d) }
                            val foot=when(topic) {
                                Overview.OX -> OxygenInfo.method[0]+" "+OxygenInfo.warning
                                Overview.LIVER -> if(group.any { it.k=="FLI" }) LiverInfo.method+" "+LiverInfo.formula else "Farbgrenzen sind Orientierungshilfen. Ärztliche Festlegungen haben Vorrang."
                                else -> "Linien verbinden erfasste Werte. Fehlende Tage zählen nicht als null. Die Statistik bezieht sich auf den gewählten Zeitraum. Orientierung ohne Diagnose."
                            }
                            paragraph(foot,757f,8f)
                        }
                    } finally { doc.finishPage(p) }
                    sources[page]=urls
                }
            }
            if(page==0) return null
            doc.writeTo(out)
        } finally {doc.close()}
        return PdfLink.pages(out.toByteArray(),sources)
    }

    private fun Canvas.block(item:Item,top:Float,urls:MutableList<PdfLink>,d:OverviewData) {
        val k=item.k
        val sets=item.series
        val points=sets.flatten()
        val last=sets.first().last()
        val title=Overview.names.getValue(k)
        text(title,36f,top,12f,teal,true)
        val current=if(k=="NIGHT") last.meaning else sets.joinToString(" / ") { it.last().shown }+" "+last.unit+" · "+last.day.format(Exporter.d)
        text(current,556f,top,10f,ink,true,align=Paint.Align.RIGHT)
        if(k=="NIGHT") {
            val pairs=d.bp("DS",d.from(Overview.BP))
            text("Auswertung über ${pairs.size} vollständige Paare · Gruppe ${"ABCD"[last.value.toInt()]}",38f,top+36,11f,ink,true)
            table(top+48,listOf(listOf("Gruppe","Schlaf","Dipping","Studienvergleich"))+nightGroups,17f,90f,highlight=last.value.toInt()+1)
            paragraph("Vergleich der Gesamtsterberaten in der Studie, bezogen auf Gruppe A.",top+144,8f)
        } else {
            val first=points.minOf { it.day }.toEpochDay()
            val end=points.maxOf { it.day }.toEpochDay()
            val ticks=when {
                k in Overview.phases -> bounds(k).map { it.toDouble() }
                k in Overview.dippers -> listOf(0.0,10.0,20.0)
                else -> Overview.strip(last)?.cuts?.drop(1)?.dropLast(1).orEmpty().filter { it<=maxOf(points.maxOf { p -> p.value }*1.6,last.range?.high ?: 0.0) || k in Overview.oxygen || k=="FLI" }
            }
            val min=minOf(0.0,points.minOf { it.value })
            val max=maxOf(min+.01,points.maxOf { it.value },ticks.maxOrNull() ?: 0.0)
            fun x(v:LiverPoint)=if(end==first) 306f else 63f+487f*(v.day.toEpochDay()-first)/(end-first)
            fun y(v:Double)=top+76f-((v-min)/(max-min)*57).toFloat()
            val paint=pen(8f,Color.LTGRAY).apply { pathEffect=DashPathEffect(floatArrayOf(3f,3f),0f) }
            drawLine(63f,y(min),550f,y(min),paint)
            drawLine(63f,y(max),63f,y(min),pen(8f,muted))
            if(first!=end) for(n in 1..3) {
                val at=63f+487f*n/4
                drawLine(at,y(max),at,y(min),paint)
            }
            text(fmtShort(max),59f,y(max)+2,7f,muted,align=Paint.Align.RIGHT)
            text(fmtShort(min),59f,y(min)+2,7f,muted,align=Paint.Align.RIGHT)
            ticks.forEachIndexed { i,v ->
                paint.color=if(k in Overview.oxygen) LiverPdf.color(Overview.colors[i+1]) else Color.GRAY
                drawLine(63f,y(v),550f,y(v),paint)
            }
            sets.forEachIndexed { i,values ->
                val stroke=pen(9f,if(i==0) 0xff2866ad.toInt() else 0xff8238ab.toInt()).apply { strokeWidth=1.1f }
                values.zipWithNext().forEach { (a,b) -> drawLine(x(a),y(a.value),x(b),y(b.value),stroke) }
                values.forEach { v ->
                    if(k in Overview.oxygen) {
                        stroke.color=LiverPdf.color(v.tone)
                        val half=(185f/(end-first+1)).coerceIn(.35f,9f)
                        drawRect(x(v)-half,y(v.value)-.65f,x(v)+half,y(min),stroke)
                    } else drawCircle(x(v),y(v.value),2.1f,stroke)
                }
            }
            text(LocalDate.ofEpochDay(first).format(Exporter.d),63f,top+89,8f,muted)
            text(LocalDate.ofEpochDay(end).format(Exporter.d),550f,top+89,8f,muted,align=Paint.Align.RIGHT)
            if(ticks.isNotEmpty()) text("Linien · "+ticks.joinToString(" / ") {fmtShort(it)},300f,top+89,8f,muted,align=Paint.Align.CENTER)
            sets.forEachIndexed { i,values ->
                val a=values.map { it.value }.sorted()
                val median=(a[a.size/2]+a[(a.size-1)/2])/2
                fun f(v:Double)=fmt(v,if(k=="T90") 3 else 2)
                text((if(sets.size==1) "" else if(i==0) "Sys · " else "Dia · ")+"n = ${a.size}     Ø ${f(a.average())}     Median ${f(median)}     Min. ${f(a.first())}     Max. ${f(a.last())}     Vorwert ${values.dropLast(1).lastOrNull()?.shown ?: "–"}",38f,top+104+11*i,9f,ink,true)
            }
            val detail=when {
                k in Overview.oxygen -> OxygenScale.valueOf(k).labels.joinToString(" · ")
                k in Liver.names -> last.meaning+" "+(last.range?.label(MUnit(last.unit)) ?: "")
                else -> last.meaning
            }
            paragraph(detail,top+128,8f)
        }
        var y=paragraph(overviewNote(k),top+153,8f)
        if(k in Overview.oxygen) paragraph(OxygenInfo.examples[OxygenScale.valueOf(k).ordinal].replace("\n"," "),y,7.5f,true)
        if(k=="FLI") paragraph(last.inputs.joinToString(" / "),y,7.5f,true)
        if(k=="DR") paragraph(LiverInfo.examples[1],y,7.5f,true)
        overviewSource(k)?.let { (name,url) ->
            val t="$name · $url"
            text(t,38f,top+201,7.5f,teal)
            urls.add(PdfLink(38f,top+201,pen(7.5f).measureText(t),url))
        }
        drawLine(35f,top+209,558f,top+209,pen(8f,Color.LTGRAY))
    }
}
