package io.github.mr3sepz.gesundheit.core

import io.github.mr3sepz.gesundheit.data.*
import java.time.*

internal data class PeriodChoice(val days:Int=30,val years:Int=1) {
    fun start(end:LocalDate):LocalDate {
        require(days in listOf(0,7,30,90) && (days!=0 || years>0))
        return if(days>0) end.minusDays(days-1L) else end.minusYears(years.toLong().coerceAtMost(999999999L)).plusDays(1)
    }
}
internal data class OverviewPlan(val keys:Set<String> = Overview.names.keys,
    val bp:PeriodChoice=PeriodChoice(),val oxygen:PeriodChoice=PeriodChoice(),val years:Int=10) {
    fun period(topic:String)=when(topic) {
        Overview.BP->bp
        Overview.OX->oxygen
        else->PeriodChoice(0,years)
    }
}

internal data class Strip(val cuts:List<Double>,val tones:List<LiverTone>,val widths:List<Double> = emptyList()) {
    fun position(v:Double):Float {
        val x=v.coerceIn(cuts.first(),cuts.last())
        if(widths.isEmpty()) return ((x-cuts.first())/(cuts.last()-cuts.first())).toFloat()
        val i=cuts.indexOfLast { it<=x }.coerceIn(0,widths.lastIndex)
        return (widths.take(i).sum()+widths[i]*(x-cuts[i])/(cuts[i+1]-cuts[i])).toFloat()
    }
}
internal object Overview {
    const val BP="Blutdruck"
    const val LPA="LPA_ALL"
    val lpaIds=setOf(T.LPA_MG,T.LPA_NMOL)
    const val FAT="Fette"
    const val LIVER="Galle / Leber"
    const val VIT="Vitamine"
    const val OX="Sauerstoff im Schlaf"
    val phases=listOf(T.PRESS_24H,T.PRESS_DAY,T.PRESS_NIGHT)
    val dippers=listOf("DS","DD")
    val oxygen=OxygenScale.entries.map { it.name }
    val groups=linkedMapOf(BP to phases+dippers+"NIGHT",
        FAT to listOf(T.LDL,T.HDL,T.TC,T.TGC,LPA,T.APOB),
        LIVER to Liver.labs+listOf("FLI","DR","R"),
        VIT to listOf(T.VIT_D,T.VIT_B12,T.HOLO_TC), OX to oxygen)
    val names=groups.values.flatten().associateWith { k -> when(k) {
        LPA -> "Lipoprotein(a)"
        in phases -> phase(k)
        "DS" -> "Dipping systolisch"
        "DD" -> "Dipping diastolisch"
        "NIGHT" -> "Nachtampel"
        in oxygen -> OxygenScale.valueOf(k).title
        else -> Liver.names[k] ?: Catalog.get(k)!!.name
    } }
    val short=mapOf(T.LDL to "LDL",T.HDL to "HDL",T.TC to "Gesamt-Chol.",LPA to "Lp(a)",T.APOB to "ApoB",T.VIT_D to "Vitamin D",T.VIT_B12 to "B12 gesamt",
        T.HOLO_TC to "B12 HoloTC","AP" to "Alk. Phosphatase","BILI" to "Bilirubin ges.","DR" to "De-Ritis-Quot.","FLI" to "Fatty Liver Index")
    val windows=listOf(PeriodChoice(7),PeriodChoice(),PeriodChoice(90),PeriodChoice(0))
    val colors=listOf(LiverTone.GREEN,LiverTone.YELLOW,LiverTone.ORANGE,LiverTone.RED)
    fun dipTone(v:Double)=listOf(LiverTone.LOW,LiverTone.GREEN,LiverTone.ORANGE,LiverTone.RED)[dipGroup(v)]
    fun pressureTone(k:String,i:Int,v:Double)=bounds(k).let { if(v<it[i]) colors[0] else if(v<it[i+2]) colors[1] else colors[3] }
    fun strip(p:LiverPoint):Strip? {
        val v=p.value
        val k=p.key
        val (g,y,o,r)=colors
        val l=LiverTone.LOW
        if(k in oxygen) {
            val a=OxygenScale.valueOf(k).cuts
            return Strip(listOf(0.0)+a+maxOf(a.last()*1.25,v*1.1),colors)
        }
        if(k in dippers) return Strip(listOf(minOf(-10.0,v-1),0.0,10.0,20.0,maxOf(25.0,v+1)),listOf(r,o,g,l))
        if(k in listOf("FLI","DR","R")) return Strip(p.boundaries,(0..2).map { p.segment(it) })
        if(k==T.LPA_MG || k==T.LPA_NMOL) {
            val a=if(k==T.LPA_MG) 50.0 else 125.0
            return Strip(listOf(0.0,a*.6,a,maxOf(a*1.3,v*1.1)),listOf(g,y,r))
        }
        val ref=p.range ?: return null
        val a=ref.low?.takeIf { it>0 }
        val b=ref.high?.takeIf { it>0 }
        if(k==T.HOLO_TC && ref.source=="Auto" && a==50.0 && b==151.0)
            return Strip(listOf(0.0,35.0,50.0,151.0,maxOf(180.0,v*1.1)),listOf(r,y,g,l))
        if(b==null) return a?.let { Strip(listOf(0.0,it,maxOf(it*2,v*1.1)),listOf(r,g)) }
        if(k in Liver.labs) {
            val steps=listOf(b,2*b,5*b,maxOf(6*b,v*1.1))
            return if(a==null) Strip(listOf(0.0)+steps,colors,listOf(.46,.23,.19,.12))
            else Strip(listOf(0.0,a)+steps,listOf(l)+colors,listOf(.12,.39,.2,.17,.12))
        }
        return if(a!=null) Strip(listOf(0.0,a,b,maxOf(b*1.25,v*1.1)),listOf(r,g,l))
        else Strip(listOf(0.0,b,maxOf(b*1.4,v*1.1)),listOf(g,r))
    }
    fun lab(e:Entry,c:Config,ldl:LabRange?):LiverPoint {
        val k=e.type
        val u=Catalog.get(k)!!.unit(c.unit(k))
        val raw=e.v1!!
        val x=u.fromBase(raw)
        val ref=(if(k==T.LDL && ldl!=null) ldl else LabRange.decode(e.attrs["ref"])?.takeIf { it.valid }
            ?: Labs.auto(k,c.person,e.at.toLocalDate()).takeIf { it.valid })
        val flag=ref?.flag(raw)
        val tone=when {
            k==T.LPA_MG || k==T.LPA_NMOL -> {
                val hi=if(k==T.LPA_MG) 50 else 125
                if(raw>=hi) LiverTone.RED else if(raw>=hi*.6) LiverTone.YELLOW else LiverTone.GREEN
            }
            k==T.HOLO_TC && ref?.source=="Auto" && raw in 35.0..50.0 -> LiverTone.YELLOW
            flag=="✓" -> LiverTone.GREEN
            flag=="↑" && k in groups.getValue(VIT) -> LiverTone.LOW
            flag=="↑" || flag=="↓" -> LiverTone.RED
            else -> LiverTone.GRAY
        }
        val msg=when(k) {
            T.LPA_MG -> "Orientierung bei 30 und 50 mg/dl"
            T.LPA_NMOL -> "Orientierung bei 75 und 125 nmol/l"
            else -> when(tone) {
                LiverTone.YELLOW -> "Grenzbereich"
                LiverTone.GRAY -> "Keine Referenz hinterlegt"
                else -> (if(k==T.LDL) "Ziel" else "Referenz")+" "+ref!!.label(u)+" "+flag
            }
        }
        return LiverPoint(k,e.at,x,u.label,tone,msg,ref?.copy(low=ref.low?.let(u::fromBase),high=ref.high?.let(u::fromBase)))
    }
    fun vitaminLatest(k:String,points:Map<String,List<LiverPoint>>,c:Config):LiverPoint? {
        val total=points[T.VIT_B12]?.lastOrNull()
        val active=points[T.HOLO_TC]?.lastOrNull()
        if(k==T.HOLO_TC && total!=null && (active==null || total.day>active.day)) return null
        if(k==T.VIT_B12 && active!=null && (total==null || active.day>total.day)) {
            val m=Catalog.get(k)!!
            val u=m.unit(c.unit(k))
            val pmol=B12Overview.totalPmol(Entry(type=T.HOLO_TC,at=active.at,v1=active.value))!!
            val reference=total?.range?.let { it.copy(low=it.low?.let(u::toBase),high=it.high?.let(u::toBase)).encode() }
                ?: c.labDefaults[k]
            val sample=Entry(type=k,at=active.at,v1=m.unit(1).toBase(pmol),attrs=reference?.let { mapOf("ref" to it) }.orEmpty())
            val estimate=lab(sample,c,null)
            return estimate.copy(meaning="Schätzung aus HoloTC × 4 in pmol/l. Der Anteil ist individuell verschieden. Die Farbe vergleicht den Schätzwert mit dem Gesamt-B12-Bereich. "+estimate.meaning)
        }
        return points[k]?.lastOrNull()
    }
}

internal class OverviewData(val state:AppState,val end:LocalDate,val ldl:LabRange?,val plan:OverviewPlan=OverviewPlan(),val home:Boolean=false) {
    val rows=state.entries.filter { it.at.toLocalDate()<=end && it.v1?.isFinite()==true }.sortedBy { it.at }
    fun from(t:String)=if(home) LocalDate.MIN else plan.period(t).start(end)
    val liver by lazy { Liver.evaluate(rows,state.config,from(Overview.LIVER),end) }
    private val lpa by lazy { rows.filter { it.type in Overview.lpaIds && it.at.toLocalDate()>=from(Overview.FAT) }
        .map { Overview.lab(it,state.config,null) } }
    val otherLpa by lazy { lpa.filter { it.key!=lpa.lastOrNull()?.key } }
    val labs by lazy {
        val ids=Overview.groups.getValue(Overview.FAT)+Overview.groups.getValue(Overview.VIT)
        rows.filter { it.type in ids && it.at.toLocalDate()>=from(Overview.VIT) }.map { Overview.lab(it,state.config,ldl) }.groupBy { it.key }+liver.series+mapOf(Overview.LPA to lpa.filter { it.key==lpa.lastOrNull()?.key })
    }
    val nights by lazy {
        val windows=Sleep.index(state.entries)
        rows.filter { it.type==T.WEAR && it.at.toLocalDate()>=from(Overview.OX) }.map {
            val d=it.at.toLocalDate()
            NightResult(d,Oxi.burden(it),Oxygen.read(windows[d]))
        }
    }
    fun oxygen(k:String,start:LocalDate)=nights.filter { it.day>=start }.mapNotNull { n ->
        val m=OxygenScale.valueOf(k)
        n.value(m)?.let { LiverPoint(k,n.day.atStartOfDay(),it,m.unit,Overview.colors[m.band(it)]) }
    }
    fun bp(k:String,start:LocalDate):List<LiverPoint> {
        val id=if(k in Overview.phases) k else T.PRESS_NIGHT
        val source=rows.filter { it.type==id && it.v2!=null && Pressure.avgDay(it)>=start }
        if(id==k) return source.flatMap { e -> listOf(e.v1!!,e.v2!!).mapIndexed { i,v ->
            LiverPoint(k+i,e.at,v,"mmHg",Overview.pressureTone(k,i,v))
        } }
        if(source.isEmpty()) return emptyList()
        val report=PressureReport(id,state,source)
        if(k=="NIGHT") return report.grade?.let { listOf(LiverPoint(k,report.pairs.last().first.at,it.toDouble(),tone=Overview.colors[it],meaning=report.classification)) }.orEmpty()
        return report.pairs.map { pair ->
            val v=if(k=="DS") pair.second else pair.third
            LiverPoint(k,pair.first.at,v,"%",Overview.dipTone(v))
        }
    }
}
