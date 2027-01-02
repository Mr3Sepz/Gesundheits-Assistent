package io.github.mr3sepz.gesundheit.core

import io.github.mr3sepz.gesundheit.data.Config
import java.time.*
import java.time.temporal.ChronoUnit
import kotlin.math.*

internal enum class LiverTone { GREEN, YELLOW, ORANGE, RED, LOW, GRAY, BLUE }
internal data class LiverPoint(
    val key:String,val at:LocalDateTime,val value:Double,val unit:String="",
    val tone:LiverTone=LiverTone.GRAY,val meaning:String="",val range:LabRange?=null,
    val inputs:List<String> = emptyList()
) {
    val day get()=at.toLocalDate()
    val shown get()=when(key) {
        "FLI" -> fmt(value,1)
        "DR","R" -> fmt(value,2)
        else -> fmt(value,4).trimEnd('0').trimEnd(',')
    }
    val percent get()=range?.high?.takeIf { it>0 }?.let { 100*value/it }
    val boundaries:List<Double> get() {
        if(key=="FLI") return listOf(0.0,30.0,60.0,100.0)
        if(key=="DR") return listOf(0.0,1.0,2.0,max(3.0,ceil(value)))
        if(key=="R") return listOf(0.0,2.0,5.0,max(7.0,ceil(value)))
        val high=range?.high?.takeIf { it>0 }
        val low=range?.low?.takeIf { it>0 }
        return buildList {
            add(0.0)
            if(low!=null) add(low)
            if(high!=null) {
                add(high)
                add(high*2)
                if(value>=high*2) add(high*5)
                if(value>=high*5) add(max(high*6,value*1.1))
            } else if(low!=null) add(max(low*2,value*1.1))
        }
    }
    fun fraction(v:Double)=(v/boundaries.last()).coerceIn(0.0,1.0).toFloat()
    fun segment(i:Int):LiverTone {
        if(key=="FLI") return Liver.fliTone(boundaries[i])
        if(key=="DR") return if(tone in listOf(LiverTone.GREEN,LiverTone.GRAY,LiverTone.LOW)) tone
            else listOf(LiverTone.YELLOW,LiverTone.ORANGE,LiverTone.RED)[i]
        if(key=="R") return listOf(LiverTone.BLUE,LiverTone.GRAY,LiverTone.LOW)[i]
        return Liver.tone((boundaries[i]+boundaries[i+1])/2,range)
    }
}

internal object Liver {
    val names=linkedMapOf("FLI" to "Fatty Liver Index","DR" to "De-Ritis-Quotient","R" to "R-Quotient",
        "ALT" to "ALT (GPT)","AST" to "AST (GOT)","GGT" to "Gamma-GT","AP" to "Alkalische Phosphatase",
        "BILI" to "Bilirubin gesamt","BILI_D" to "Bilirubin direkt","ALB" to "Albumin",
        "CHE" to "Cholinesterase","QUICK" to "Quick","INR" to "INR")
    val labs=names.keys.drop(3)
    val enzymes=labs.take(4)
    val defaults=setOf("FLI","DR")+enzymes
    fun tone(v:Double,r:LabRange?)=when(r?.flag(v)) {
        "↓" -> LiverTone.LOW
        "✓" -> LiverTone.GREEN
        "↑" -> when {
            v>=5*r.high!! -> LiverTone.RED
            v>=2*r.high -> LiverTone.ORANGE
            else -> LiverTone.YELLOW
        }
        else -> LiverTone.GRAY
    }
    fun fliTone(v:Double)=when { v<30 -> LiverTone.GREEN; v<60 -> LiverTone.YELLOW; else -> LiverTone.RED }
    private fun lab(e:Entry,c:Config):LiverPoint {
        val u=Catalog.get(e.type)!!.unit(c.unit(e.type))
        val r=LabRange.decode(e.attrs["ref"])?.takeIf { it.valid }?.let {
            it.copy(low=it.low?.let(u::fromBase),high=it.high?.let(u::fromBase))
        }
        val v=u.fromBase(e.v1!!)
        val label=when(r?.flag(v)) {
            "↓" -> "Unter dem Referenzbereich"
            "✓" -> "Im Referenzbereich"
            "↑" -> "Über dem Referenzbereich"
            else -> "Referenzbereich fehlt"
        }
        return LiverPoint(e.type,e.at,v,u.label,tone(v,r),label,r)
    }
    private fun ratio(a:Entry,b:Entry,g:Entry?):LiverPoint {
        val q=a.v1!!/b.v1!!
        fun flag(e:Entry?)=e?.let { LabRange.decode(it.attrs["ref"])?.takeIf { r -> r.valid }?.flag(it.v1!!) }
        val flags=listOf(flag(a),flag(b))
        val (color,msg)=when {
            null in flags -> LiverTone.GRAY to "Referenz fehlt. Beide Enzyme gemeinsam beurteilen."
            flags.all { it=="✓" } -> LiverTone.GREEN to "Beide Enzyme im Referenzbereich. Der Quotient allein ist kein Warnsignal."
            "↑" !in flags -> LiverTone.LOW to "Mindestens ein Wert erniedrigt. Keine Beurteilung anhand des Verhältnisses."
            q<1 -> LiverTone.YELLOW to "ALT überwiegt. Möglich etwa bei Fettleber oder Leberentzündung."
            q<2 -> LiverTone.ORANGE to "AST mindestens so hoch wie ALT. Auch bei fortgeschrittenen Lebererkrankungen möglich."
            else -> LiverTone.RED to "AST mindestens doppelt so hoch wie ALT. Alkoholassoziierte Schäden sind eine mögliche Ursache."+
                if(flag(g)=="↑") " Auch die GGT ist erhöht. Gemeinsam ärztlich einordnen lassen." else ""
        }
        val relation=when {
            q<1 -> "AST ist niedriger als ALT."
            q==1.0 -> "AST und ALT sind gleich hoch."
            q<2 -> "AST ist höher als ALT."
            else -> "AST ist mindestens doppelt so hoch wie ALT."
        }
        val explanation=if(color in listOf(LiverTone.GREEN,LiverTone.GRAY,LiverTone.LOW)) "$relation $msg" else msg
        return LiverPoint("DR",a.at,q,tone=color,meaning=explanation,inputs=listOf("AST ${fmtShort(a.v1)} / ALT ${fmtShort(b.v1)} (U/l)"))
    }
    private fun fli(g:Entry,all:Map<String,List<Entry>>,missing:MutableList<String>):LiverPoint? {
        val d=g.at.toLocalDate()
        fun near(id:String):Entry? {
            val rows=all[id].orEmpty().filter { it.v1!!>0 }
            val e=if(id==T.HEIGHT) rows.lastOrNull { it.at<=g.at } else rows.filter {
                it.at.toLocalDate() in d.minusYears(1)..d.plusYears(1)
            }.minWithOrNull(compareBy<Entry>({ abs(ChronoUnit.DAYS.between(d,it.at.toLocalDate())) },{ it.at.toLocalDate() },{ abs(Duration.between(g.at,it.at).seconds) }))
            if(e==null) missing.add(Catalog.name(id))
            return e
        }
        val w=near(T.WEIGHT)
        val height=near(T.HEIGHT)
        val waist=near(T.WAIST)
        val tg=near(T.TGC)
        if(g.v1!!<=0) missing.add("GGT > 0")
        if(w==null || height==null || waist==null || tg==null || missing.isNotEmpty()) return null
        val bmi=w.v1!!/(height.v1!!/100).pow(2)
        val z=.953*ln(tg.v1!!)+.139*bmi+.718*ln(g.v1)+.053*waist.v1!!-15.745
        val v=100/(1+exp(-z))
        val text=when { v<30 -> "Fettleber eher unwahrscheinlich"; v<60 -> "Unklarer Bereich"; else -> "Erhöhte Wahrscheinlichkeit einer Fettleber" }
        val used=listOf(g,tg,w,waist,height)
        val lines=used.map { e ->
            val m=Catalog.get(e.type)!!
            "${m.short} · ${fmtShort(e.v1!!)} ${m.unit(0).label} · ${e.at.format(Exporter.d)}"
        }+"BMI · ${fmt(bmi,2)} kg/m²"
        return LiverPoint("FLI",g.at,v,tone=fliTone(v),meaning=text+
            if(used.any { it.at.toLocalDate()!=d }) " · Zeitversetzte Werte" else "",inputs=lines)
    }
    fun evaluate(entries:List<Entry>,config:Config,from:LocalDate,to:LocalDate):LiverData {
        val all=entries.filter { it.v1?.isFinite()==true && it.v1>=0 && it.type in relevant }.sortedBy { it.at }
        val byType=all.groupBy { it.type }
        val selected=all.filter { it.type in labs && it.at.toLocalDate() in from..to }
        val out=selected.map { lab(it,config) }.toMutableList()
        val missing=mutableMapOf<LocalDateTime,List<String>>()
        // Only pair unique measurements at the same recorded sampling time.
        for((at,group) in selected.groupBy { it.at }) {
            fun one(id:String)=group.singleOrNull { it.type==id }
            val a=one("AST")
            val b=one("ALT")
            val g=one("GGT")
            val ap=one("AP")
            if(a!=null && b!=null && b.v1!!>0) out.add(ratio(a,b,g))
            if(b!=null && ap!=null && ap.v1!!>0) {
                val x=lab(b,config)
                val y=lab(ap,config)
                val u=x.percent
                val v=y.percent
                if(u!=null && v!=null && v>0 && (x.range?.flag(x.value)=="↑" || y.range?.flag(y.value)=="↑")) {
                    val r=u/v
                    val pattern=when { r<=2 -> "Gallenstau-betont"; r<5 -> "Gemischtes Muster"; else -> "Leberzell-betont" }
                    out.add(LiverPoint("R",at,r,meaning="$pattern · nur bei Verdacht auf medikamentöse Leberschädigung einordnen.",inputs=listOf("ALT ${fmtShort(u)} % / AP ${fmtShort(v)} % der Obergrenzen")))
                }
            }
            if(g!=null) {
                val m=mutableListOf<String>()
                fli(g,byType,m)?.let { out.add(it) } ?: run { missing[at]=m }
            }
        }
        return LiverData(out.sortedBy { it.at },missing)
    }
    private val relevant=labs.toSet()+setOf(T.TGC,T.WEIGHT,T.HEIGHT,T.WAIST)
    fun alcohol(entries:List<Entry>,d:LocalDate):List<Double> = entries.filter {
        it.type==T.ALCOHOL && it.v1!=null && it.at.toLocalDate() in d.minusDays(30)..d.minusDays(1)
    }.sortedBy { it.at }.associate { it.at.toLocalDate() to it.v1!! }.values.toList()
}

internal data class LiverData(val points:List<LiverPoint>,val missing:Map<LocalDateTime,List<String>>) {
    val series=points.groupBy { it.key }
    val days=points.map { it.day }.distinct()
    fun latest(k:String)=series[k]?.lastOrNull()
    fun issue():String? {
        val g=latest("GGT") ?: return "FLI · GGT fehlt."
        return missing[g.at]?.let { "FLI am ${g.day.format(Exporter.d)} nicht berechenbar. Es fehlt: "+it.joinToString() }
    }
}

internal object LiverInfo {
    val topics=listOf("Enzyme und Gallenwege","De-Ritis-Quotient","Fatty Liver Index (FLI)","R-Quotient")
    val explanation=listOf(
        "ALT und AST können bei Zellschäden steigen. AP und GGT können zusammen auf gestörten Galleabfluss hinweisen. AP stammt auch aus Knochen. 100 % entsprechen der jeweiligen Obergrenze. Grün liegt im Referenzbereich, Lila darunter. Oberhalb folgen Gelb, ab dem Doppelten Orange und ab dem Fünffachen Rot. Grau bedeutet fehlende Einordnung.",
        "AST geteilt durch ALT derselben Blutentnahme. Bei 0,5 ist ALT doppelt so hoch, bei 1 sind beide gleich, bei 2 ist AST doppelt so hoch. Bei erhöhten Enzymen zeigt Gelb unter 1 ein Überwiegen der ALT, Orange ab 1 und Rot ab 2 ein zunehmend AST-betontes Muster. Farben zeigen keine Schweregrade.",
        "Der FLI schätzt die Wahrscheinlichkeit einer Fettleber. Unter 30 eher unwahrscheinlich, 30 bis unter 60 unklar, ab 60 wahrscheinlicher. Ein Wert von 70 bedeutet weder 70 % Fett noch 70 % persönliches Risiko.",
        "ALT und AP jeweils durch die eigene Obergrenze teilen, dann den ALT-Anteil durch den AP-Anteil. Nur bei erhöhter ALT oder AP angezeigt. Bei Verdacht auf medikamentöse Leberschädigung spricht R ≤ 2 für ein Gallenstau-Muster, R ≥ 5 für ein Leberzell-Muster, dazwischen für eine Mischform."
    )
    val examples=listOf(
        "Eine erhöhte GGT allein klärt die Ursache nicht. Auch normale Enzyme schließen eine Lebererkrankung nicht aus. Die Farbgrenzen sind Orientierungshilfen der App.",
        "Bei Nyblom et al. hatten 69 % der Patienten mit alkoholbedingter Zirrhose einen Quotienten ab 2. In der Entzugsgruppe lagen 64 % bei höchstens 1. Daraus folgt keine individuelle Diagnose. Auch Muskelbelastung kann AST erhöhen.",
        "Bei Bedogni et al. erreichten 87 % der Menschen mit Fettleber mindestens 30 Punkte. 86 % der Personen ohne Fettleber lagen unter 60. Zeitversetzte Messungen schränken die Vergleichbarkeit ein.",
        "Die Muster dienen der ärztlichen Einordnung bei Verdacht. Aus dem Quotienten lässt sich kein bestimmtes Medikament als Ursache ableiten."
    )
    val links=listOf(
        "AASLD · Erhöhte Leberenzyme" to "https://www.aasld.org/liver-fellow-network/core-series/back-basics/how-approach-elevated-liver-enzymes",
        "Nyblom et al. (2004) · AST/ALT" to "https://pubmed.ncbi.nlm.nih.gov/15208167/",
        "Bedogni et al. (2006) · FLI" to "https://pmc.ncbi.nlm.nih.gov/articles/PMC1636651/",
        "AASLD (2023) · Arzneimittel und Leber" to "https://pmc.ncbi.nlm.nih.gov/articles/PMC9936988/"
    )
    const val formula="FLI = 100 / (1 + exp(−z)). z = 0,953 × ln(Triglyceride in mg/dl) + 0,139 × BMI + 0,718 × ln(GGT in U/l) + 0,053 × Taille in cm − 15,745."
    const val method="Zum GGT-Datum jeweils nächstes Gewicht, nächste Taille und nächste Triglyceride innerhalb ±1 Jahr, bei gleichem Abstand früheres Datum. Letzte vorherige Größe. Zeitfenster der App, auch spätere Werte möglich. Nachträge können frühere Schätzungen ändern."
}

internal class LiverReport(val data:LiverData,val compare:Comparison,entries:List<Entry>,val compact:Boolean,val average:Boolean) {
    val days=data.days
    val slots=days.mapIndexed { i,d -> if(compact) i else (d.toEpochDay()-days.first().toEpochDay()).toInt() }
    val count=(slots.lastOrNull() ?: 0)+1
    val useMean=average && compare.printTracks.firstOrNull()?.alcohol==true
    val coverage=if(useMean) days.associateWith { Liver.alcohol(entries,it) } else emptyMap()
    val tracks=compare.printTracks.take(3).map { t ->
        if(useMean) t.copy(name="Alkohol · 30 Vortage",unit="g/Tag",values=coverage.mapNotNull { (d,v) ->
            if(v.isEmpty()) null else d.minusDays(1) to v.average()
        }.toMap()) else t
    }
    fun span(day:LocalDate):String {
        val v=coverage[day] ?: return ""
        return "Alkohol · "+(if(v.isEmpty()) "–" else fmt(v.average(),1)+" g/Tag")+" · ${v.size}/30 Vortage erfasst"
    }
}
