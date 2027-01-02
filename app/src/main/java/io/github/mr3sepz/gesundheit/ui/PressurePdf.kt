package io.github.mr3sepz.gesundheit.ui

import android.graphics.*
import android.graphics.pdf.PdfDocument
import io.github.mr3sepz.gesundheit.core.*
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import kotlin.math.*

internal object PressurePdf:PdfLayout() {
    private val colors=listOf(0xff39946b.toInt(),0xffe6bc24.toInt(),0xffdb7d29.toInt(),0xffbf4152.toInt())
    private val dipColors=listOf(0xff8052ab.toInt(),colors[0],colors[2],colors[3])
    private val green=0xff136c47.toInt()
    private val violet=0xff7547a0.toInt()
    fun render(r:PressureReport,from:LocalDate,to:LocalDate,compare:Comparison,compact:Boolean):ByteArray {
        val doc=PdfDocument()
        val out=ByteArrayOutputStream()
        val links=mutableListOf<PdfLink>()
        try {
            for(i in 1..2) {
                val page=doc.startPage(PdfDocument.PageInfo.Builder(595,842,i).create())
                try {
                    with(page.canvas) {
                        frame("Blutdruck","Blutdruck – "+phase(r.id),from,to,i,compare.notice)
                        if(i==1) results(r,compare,compact) else explain(r,links)
                    }
                } finally {doc.finishPage(page)}
            }
            doc.writeTo(out)
        } finally {doc.close()}
        return PdfLink.annotate(out.toByteArray(),links)
    }

    fun overviewPage(canvas:Canvas,r:PressureReport,keys:Set<String>,details:Boolean,links:MutableList<PdfLink>) {
        with(canvas) {
            if(details) explain(r,links,keys) else results(r,Comparison(),false,keys)
        }
    }

    private fun Canvas.results(r:PressureReport,compare:Comparison,compact:Boolean,keys:Set<String> = Overview.names.keys) {
        val dates=r.dates
        val slots=dates.mapIndexed { i,d -> if(compact) i else (d.toEpochDay()-dates.first().toEpochDay()).toInt() }
        val count=slots.last()+1
        val tracks=compare.printTracks
        val night=r.id==T.PRESS_NIGHT
        val p=r.rows.map { it.v3?.takeIf { pulse -> pulse>0 } }
        val sys=r.rows.map { it.v1!! }
        val dia=r.rows.map { it.v2!! }
        val band=dates.map { r.state.config.person.pulseBand(r.id,it) }.distinct().singleOrNull()
        val h=if(tracks.isEmpty()) 158f else 116f
        val width=456f/count
        fun x(i:Int)=58f+width*(slots[i]+.5f)
        text("${dates.size} "+(if(night) "Nächte · Aufwachdatum" else "Tage")+"   /   "+(if(compact) "ohne Lücken" else "Kalendertage")+"   /   "+r.goalLabel,34f,95f,10f,teal,true)
        val red=0xffb94839.toInt()
        val blue=0xff2464ae.toInt()
        text("Systolisch (mmHg)",34f,114f,9f,red,true)
        text("Diastolisch (mmHg)",147f,114f,9f,blue,true)
        text("Grün: Zielgrenzen "+r.target.joinToString("/"),269f,114f,9f,green,true)
        if(p.any { it!=null }) text("Puls rechts (/min)",550f,114f,9f,violet,true,Paint.Align.RIGHT)
        val zones=PressureBands(r.id,sys.max(),dia.max())
        val low=min(zones.bottom,min(dia.min(),r.target[1].toDouble())-6)
        val high=max(zones.top,max(sys.max(),r.target[0].toDouble())+6)
        fun y(z:Double)=124f+((high-z)/(high-low)*h).toFloat()
        pressureBackground(zones,58f,514f,124f,124f+h,false,Color.WHITE,::y)
        val rule=pen(8f,green).apply {strokeWidth=1f;pathEffect=DashPathEffect(floatArrayOf(4f,3f),0f)}
        for(z in r.target) {
            val a=y(z.toDouble())
            drawLine(58f,a,514f,a,rule)
            text(z.toString(),54f,a+3,8f,green,true,Paint.Align.RIGHT)
        }
        for(z in (ceil(low/20).toInt()*20)..high.toInt() step 20) if(r.target.none { abs(it-z)*h/(high-low)<11 }) {
            drawLine(58f,y(z.toDouble()),514f,y(z.toDouble()),pen(8f,0xffdce4ea.toInt()))
            text("$z",54f,y(z.toDouble())+3,8f,muted,align=Paint.Align.RIGHT)
        }
        fun line(v:List<Double?>,color:Int,pos:(Double)->Float) {
            val paint=pen(9f,color).apply {strokeWidth=1.35f}
            v.forEachIndexed { i,z ->
                if(z!=null) {
                    if(i>0 && slots[i]-slots[i-1]==1) v[i-1]?.let {drawLine(x(i-1),pos(it),x(i),pos(z),paint)}
                    if(color==blue && zones.overlap(z)) drawCircle(x(i),pos(z),3.7f,pen(8f,0xffed7373.toInt()))
                    drawCircle(x(i),pos(z),if(count>100) .9f else 2f,paint)
                }
            }
        }
        line(sys,red,::y);line(dia,blue,::y)
        var at=132f+h
        if(p.any { it!=null }) {
            val lo=min(p.filterNotNull().min(),band?.first ?: 1000.0)-5
            val hi=max(p.filterNotNull().max(),band?.second ?: 0.0)+5
            fun py(z:Double)=at+((hi-z)*45/(hi-lo)).toFloat()
            if(band!=null) drawRect(58f,py(band.second),514f,py(band.first),pen(8f,0xffd6f1d9.toInt()))
            for(z in listOf(band?.first ?: lo,band?.second ?: hi)) text(fmtShort(z),520f,py(z)+3,8f,violet)
            line(p,violet,::py)
            at+=48
        }
        val step=ceil(56f/width).toInt().coerceAtLeast(1)
        var last=-step
        dates.forEachIndexed { i,d -> if(slots[i]-last>=step) {
            text(d.format(Exporter.d),x(i),at+10,8f,muted,align=Paint.Align.CENTER);last=slots[i]
        } }
        at+=15
        if(p.any { it!=null } && r.state.pulseHint(dates.toSet(),night)) {text(if(compare.mode==EventMode.WITHOUT) "Bestimmte Blutdruckmittel können den Puls senken." else pulseCaution,34f,at+9,8.5f,teal,true);at+=14}
        tracks.forEach { mini(it,dates,slots,count,at,34f);at+=36 }
        at+=7
        val panels=at
        for(i in 0..2) {
            if(night && listOf("DS","DD","NIGHT")[i] !in keys) continue
            val left=34f+i*177
            drawRoundRect(left,at,left+169,at+107,5f,5f,pen(8f,0xfff3f6f7.toInt()))
            text(if(i==2) "Ampel · Zeitraum" else (if(night) "Dipping " else "")+(if(i==0) "systolisch" else "diastolisch")+(if(night) " (%)" else ""),left+7,at+14,9f,ink,true)
            if(i==2) {
                val labels=if(night) listOf("A · beide unauffällig","B · geringe Absenkung","C · Nachtwert erhöht","D · beide auffällig") else classes
                labels.forEachIndexed { j,name ->
                    val y0=at+28+j*15
                    if(j==r.grade) drawRect(left+3,y0-9,left+165,y0+4,pen(8f,0xffffe8b3.toInt()))
                    drawCircle(left+11,y0-3,4f,pen(8f,colors[if(!night && j==2) 3 else j]))
                    text(name,left+20,y0,8.5f,ink,j==r.grade)
                }
                val detail=if(night && "DS" !in keys) r.classification else if(!night) fmt(r.avg.sys,1)+" / "+fmt(r.avg.dia,1)+" mmHg" else if(r.pairs.isEmpty()) "Keine vollständigen Paare" else
                    fmt(r.pairs.map { it.first.v1!! }.average(),1)+" mmHg · "+fmt(r.pairs.map { it.second }.average(),1)+" % syst."
                text(detail,left+8,at+98,8.6f,teal,true)
            } else if(night) {
                val dips=r.pairs.associate { it.first.at to if(i==0) it.second else it.third }
                val lower=min(-5.0,dips.values.minOrNull() ?: 0.0)
                val upper=max(23.0,dips.values.maxOrNull() ?: 0.0)
                fun dy(v:Double)=panels+20+((upper-v)*65/(upper-lower)).toFloat()
                val w=132f/count
                r.rows.forEachIndexed { j,e -> dips[e.at]?.let { z ->
                    val a=left+25+w*slots[j]
                    drawRect(a,min(dy(0.0),dy(z)),a+max(.45f,w*.85f),max(dy(0.0)+.7f,dy(z)),pen(8f,dipColors[dipGroup(z)]))
                } }
                listOf(0,10,20).forEach { z ->
                    val y0=dy(z.toDouble())
                    text("$z",left+6,y0+3,8f,muted)
                    drawLine(left+24,y0,left+158,y0,rule)
                }
                text("Ø "+(if(dips.isEmpty()) "–" else fmt(dips.values.average(),1)+" %"),left+7,at+99,9f,teal,true)
            } else {
                val values=if(i==0) sys else dia
                val a=r.levels[i];val b=r.limits[i]
                listOf("< $a","$a bis < $b","≥ $b").forEachIndexed { j,name ->
                    val n=values.count { r.group(it,i)==j }
                    val y0=at+34+j*27
                    if(r.group(values.average(),i)==j) drawRect(left+4,y0-10,left+164,y0+12,pen(8f,0xffffe8b3.toInt()))
                    text("$name mmHg",left+8,y0,8.5f)
                    text("$n Tage",left+160,y0,8.5f,align=Paint.Align.RIGHT)
                    drawRect(left+8,y0+3,left+8+150f*n/values.size,y0+9,pen(8f,colors[if(j==2) 3 else j]))
                }
            }
        }
        at+=127
        text("Statistik im Zeitraum",34f,at,13f,ink,true)
        val rows=mutableListOf(listOf("Kennzahl","Anzahl","Mittelwert","Median","Minimum","Maximum"))
        fun stats(label:String,data:List<Double>) {
            val sorted=data.sorted()
            val n=data.size
            rows.add(listOf(label,n.toString())+if(n==0) List(4){"–"} else listOf(data.average(),(sorted[(n-1)/2]+sorted[n/2])/2,sorted.first(),sorted.last()).map { fmt(it,1) })
        }
        stats("Systolisch (mmHg)",sys);stats("Diastolisch (mmHg)",dia);stats("Puls (/min)",p.filterNotNull())
        if(night) {
            if("DS" in keys) stats("Dipping systolisch (%)",r.pairs.map {it.second})
            if("DD" in keys) stats("Dipping diastolisch (%)",r.pairs.map {it.third})
        }
        table(at+8,rows,18f,150f)
        at+=rows.size*18+23
        val n=r.rows.count { it.v1!!>=r.target[0] || it.v2!!>=r.target[1] }
        text("$n von ${dates.size} Mittelwerten erreichen mindestens eine Zielgrenze. Jede Messperiode zählt gleich.",34f,at,9f)
        if(band!=null && p.any { it!=null }) text(if(r.id==T.PRESS_24H) "Hellgrün: MICS, mittlere 90 % im 24-h-EKG. Vergleich, kein Therapieziel." else "Hellgrün: Persson et al., mittlere 95 % im Langzeit-EKG, 50–65 Jahre, ohne Betablocker. Nur Orientierung.",34f,at+14,8.6f,muted)
        if(r.rows.any { it.attrs["full"]=="0" }) text("Einzelne Mittelwerte beruhen auf wenigen Messungen und sind eingeschränkt aussagekräftig.",34f,at+27,8.6f,muted)
    }

    private fun Canvas.explain(r:PressureReport,links:MutableList<PdfLink>,keys:Set<String> = Overview.names.keys) {
        val night=r.id==T.PRESS_NIGHT
        val day=r.id==T.PRESS_DAY
        val y=paragraph(r.info,94f,9.5f)
        val top=max(y+6,137f)
        drawRect(34f,top,560f,top+45,pen(8f,0xffffe8b3.toInt()))
        text("Mittelwert   "+fmt(r.avg.sys,1)+" / "+fmt(r.avg.dia,1)+" mmHg     ·     Ziel "+r.goalLabel,43f,top+16,10f,ink,true)
        for(i in 0..1) {
            val value=if(i==0) r.avg.sys else r.avg.dia
            text((if(i==0) "Systolisch" else "Diastolisch")+"   "+r.difference(i)+" mmHg zur Zielgrenze",43f+i*259,top+34,9f,if(value>=r.target[i]) colors[3] else green,true)
        }
        var a=top+66
        if(night) {
            if(Overview.dippers.any { it in keys }) {
            text("Dipping im Zeitraum",34f,a,12f,teal,true)
            fun frequency(i:Int,sys:Boolean):String {
                if((if(sys) "DS" else "DD") !in keys) return "–"
                val n=r.pairs.count { dipGroup(if(sys) it.second else it.third)==i }
                return if(r.pairs.isEmpty()) "–" else "$n ("+fmt(100.0*n/r.pairs.size,1)+" %)"
            }
            table(a+8,listOf(listOf("Muster","Absenkung","Systolisch","Diastolisch"))+dipNames.mapIndexed { i,name ->
                listOf(name,listOf("> 20 %","10 bis 20 %","0 bis < 10 %","Anstieg")[i],frequency(i,true),frequency(i,false))
            },18f)
            a+=116
            text("Relative Sterberaten im Vergleich zu Dippern",34f,a,12f,teal,true)
            a=paragraph("De la Sierra et al. beobachteten 59.124 Personen im Median zehn Jahre lang. Die ersten beiden Spalten betreffen alle Todesursachen, die letzten beiden Herz-Kreislauf-Todesfälle (Tabelle 4).",a+15,9.5f)+4
            table(a,listOf(listOf("Muster","Alle syst.","Alle diast.","Herz/Kr. syst.","Herz/Kr. diast."),
                listOf(dipNames[0],"−10 %*","−7 %*","−5 %*","−10 %*"),
                listOf(dipNames[1],"Referenz","Referenz","Referenz","Referenz"),
                listOf(dipNames[2],"+13 %","+20 %","+22 %","+23 %"),
                listOf(dipNames[3],"+41 %","+49 %","+54 %","+56 %")),18f)
            text("* Statistisch nicht eindeutig. Die Spalten sind getrennte Vergleiche.",34f,a+103,9f)
            a+=126
            }
            if("NIGHT" in keys) {
            text("Ampel · systolisches Schlafmittel und Dipping",34f,a,12f,teal,true)
            table(a+8,listOf(listOf("Gruppe","Nacht (mmHg)","Dipping","Gesamtsterberate"))+nightGroups,18f,96f,highlight=r.grade?.plus(1) ?: -1)
            paragraph("Tabelle 5 schließt genau 10 % in die geringere Absenkung ein. Die App mittelt für diese Orientierung nur vollständige Paare, jeweils getrennt für Schlafdruck und Dipping. Die Studie verwendete eine Langzeitmessung. Gruppenunterschiede sind keine persönliche Prognose.",a+112,9.4f)
            }
        } else {
            text(if(day) "Höherer Tagesblutdruck" else "Tagesblutdruck mit und ohne Berücksichtigung der Nacht",34f,a,12f,teal,true)
            a=paragraph("Yang et al. untersuchten 11.135 Erwachsene im Median 13,8 Jahre lang. Die Angaben sind relative Unterschiede zwischen Gruppen. Sie lassen sich nicht addieren und sagen das persönliche Risiko nicht voraus. In Europa galt 10 bis 20 Uhr als Tageszeit. Die App folgt der hinterlegten Schlafzeit.",a+16,9.5f)+10
            val names=listOf("Gesamtsterblichkeit","Herz-Kreislauf-Ereignisse","Herz-Kreislauf-Sterblichkeit","Koronare Ereignisse","Schlaganfall")
            val sys=listOf(14,33,34,27,45)
            val dia=listOf(9,21,19,11,29)
            fun half(v:Int)="+"+fmt((sqrt(1+v/100.0)-1)*100,1)+" %"
            val headings=if(day) listOf("Ereignis","Syst. +20","Syst. +10","Diast. +10","Diast. +5") else listOf("Tageswert","Syst. +20","Diast. +10","Syst. +20","Diast. +10")
            if(!day) {
                text("Ohne Nachtwert",307f,a,9f,teal,true,Paint.Align.CENTER)
                text("Bei ähnlichem Nachtwert",476f,a,9f,teal,true,Paint.Align.CENTER)
                a+=7
            }
            table(a,listOf(headings)+names.indices.map { i ->
                if(day) listOf(names[i],"+${sys[i]} %",half(sys[i]),"+${dia[i]} %",half(dia[i]))
                else listOf(names[i],"+${sys[i]} %","+${dia[i]} %",listOf("−2 %*","+11 %","+9 %*","+7 %*","+19 %")[i],listOf("−1 %*","+7 %","+4 %*","+1 %*","+12 %")[i])
            },22f,180f,if(day) setOf(1,3) else setOf(1,2,3,4))
            a+=150
            if(day) {
                a=paragraph("Fett gedruckt sind die Originalwerte für 20 mmHg mehr systolisch bzw. 10 mmHg mehr diastolisch. Die übrigen Spalten zeigen Näherungen für die halbe Differenz. Bei angenommenem logarithmisch linearem Zusammenhang entspricht dies der Quadratwurzel der veröffentlichten Hazard Ratio.",a,10f)+22
                text("Wie lese ich die Tabelle?",34f,a,12f,teal,true)
                paragraph("Bei einem um 20 mmHg höheren systolischen Tagesmittel lag die Schlaganfallrate in der Studie um 45 % höher. Für 10 mmHg ergibt die Umrechnung etwa 20,4 %. Die Zielgrenze oben ist kein fester Ausgangswert der Studie. Der separate Bericht über 24 Stunden erklärt, warum auch der Nachtblutdruck zählt.",a+19,10f)
            } else {
                a=paragraph("* Statistisch nicht eindeutig. Beide Vergleiche beziehen sich auf den Tageswert in mmHg. Sie berücksichtigen unter anderem Alter, Rauchen und Medikamente.",a,9f)+15
                text("Warum auch der Nachtblutdruck zählt",34f,a,12f,teal,true)
                a=paragraph("Bei höherem Tagesdruck ist häufig auch der Nachtwert höher. Für 20 mmHg mehr systolisch am Tag lag die Schlaganfallrate zunächst um 45 % höher. Bei ähnlichem Nachtwert betrug der Unterschied noch 19 %. Umgekehrt war bei ähnlichem Tageswert ein um 20 mmHg höherer Nachtwert mit einer um 34 % höheren Rate verbunden. Ähnliche Tageswerte können also Unterschiede in der Nacht verdecken. Eine Ursache ist damit nicht bewiesen.",a+15,9.5f)+14
                text("Höheres 24-Stunden-Mittel · gesonderter Vergleich",34f,a,12f,teal,true)
                table(a+7,listOf(listOf("Ereignis","Syst. +20 mmHg","Diast. +10 mmHg"))+names.indices.map { i ->
                    listOf(names[i],"+${listOf(22,45,48,35,60)[i]} %","+${listOf(14,30,29,18,41)[i]} %")
                },17f,200f,setOf(1,2))
            }
        }
        val sources=listOf("ESC 2024 · Tabelle 5, Abschnitt 9.12" to "https://doi.org/10.1093/eurheartj/ehae178",
            if(night) "De la Sierra et al. 2024 · Tabellen 4 und 5" to "https://pubmed.ncbi.nlm.nih.gov/38477142/" else "Yang et al. 2019 · Tabellen 2, 3 und eTable 5" to "https://jamanetwork.com/journals/jama/fullarticle/2740719",
            if(r.id==T.PRESS_24H) "Jarczok et al. 2021 · MICS, Supplement 2" to "https://doi.org/10.3389/fnins.2021.600865" else "Persson et al. 2024 · Tabelle 2" to "https://doi.org/10.1136/heartjnl-2023-323681",
            "NICE NG136 · Abschnitt 1.4.22" to "https://www.nice.org.uk/guidance/ng136/chapter/recommendations")
        sources.take(if(day) 4 else 3).forEachIndexed { i,(name,url) ->
            val x=34f+268*(i%2);val y0=755f+17*(i/2)
            text(name,x,y0,9f,teal,true)
            links.add(PdfLink(x,y0,230f,url))
        }
    }
}
