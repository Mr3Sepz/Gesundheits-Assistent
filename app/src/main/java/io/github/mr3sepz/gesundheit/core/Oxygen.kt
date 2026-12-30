package io.github.mr3sepz.gesundheit.core

import java.time.*

/** Independent of pulse classification and manual HB event edits. */
internal data class Oxygen(val seconds:Int,val low:Int,val minimum:Int,val count:Int) {
    val odi get() = count*3600.0/seconds
    val t90 get() = low*100.0/seconds

    companion object {
        private fun window(s:Entry)="${Sleep.begin(s)}|${Sleep.end(s)}"
        fun read(s:Entry?):Oxygen? {
            if(s==null || s.attrs["oxiWindow"]!=window(s)) return null
            val v=s.attrs["oxiStats"]?.split(',')?.map { it.toIntOrNull() ?: return null } ?: return null
            if(v.size!=4 || v[0]<=0 || v[1] !in 0..v[0] || v[2] !in 40..100 || v[3]<0) return null
            return Oxygen(v[0],v[1],v[2],v[3])
        }
        fun attach(night:Entry,s:Entry):Entry {
            val stats=compute(night,s)
            val a=s.attrs-"oxiWindow"-"oxiStats"
            return s.copy(attrs=if(stats==null) a else a+mapOf("oxiWindow" to window(s),
                "oxiStats" to listOf(stats.seconds,stats.low,stats.minimum,stats.count).joinToString(",")))
        }
        fun compute(night:Entry,s:Entry):Oxygen? {
            val raw=night.importOxygen ?: return null
            val noon=night.at.minusHours(12)
            val start=Duration.between(noon,Sleep.begin(s)).seconds.toInt()
            val end=Duration.between(noon,Sleep.end(s)).seconds.toInt()
            var previous=-100
            var last=0
            var seconds=0
            var low=0
            var minimum=101
            var count=0
            var peak=0
            var bottom=0
            var peakAt=0
            var nadirAt=0
            for(code in raw) {
                val at=code/128
                val value=code%128
                if(at!=previous+4) { last=0; peak=0; bottom=0 }
                previous=at
                if(value<40 || last-value>=6) { last=0; peak=0; bottom=0; continue }
                last=value
                if(at<start || at>=end) continue
                val duration=minOf(4,end-at)
                seconds+=duration
                minimum=minOf(minimum,value)
                if(value<90) low+=duration
                if(bottom==0) {
                    if(value>=peak) { peak=value; peakAt=at }
                    else if(peak-value>=3) { bottom=value; nadirAt=at }
                } else if(value<bottom) {
                    bottom=value
                    nadirAt=at
                } else if(value-bottom>=3) {
                    if(nadirAt-peakAt in 8..120 && at-nadirAt<=20) count++
                    peak=value
                    peakAt=at
                    bottom=0
                }
            }
            return if(seconds==0) null else Oxygen(seconds,low,minimum,count)
        }
    }
}

internal enum class OxygenScale(val title:String,val unit:String,val cuts:List<Double>) {
    HB("HBₒₓᵢ","%·min/h",listOf(21.7,34.5,53.8)),
    ODI("ODI3","/h",listOf(5.0,15.0,30.0)),
    T90("T90","%",listOf(5.0,10.0,25.0));
    fun band(v:Double)=cuts.count { if(this==T90) v>it else v>=it }
    val labels get()=when(this) {
        HB -> OxiReference.labels
        ODI -> listOf("unter 5","5 bis < 15","15 bis < 30","ab 30")
        T90 -> listOf("bis 5","> 5 bis 10","> 10 bis 25","über 25")
    }
}

internal data class NightResult(val day:LocalDate,val hb:Double?,val stats:Oxygen?,val alarm:Int?=null) {
    fun value(scale:OxygenScale)=when(scale) {
        OxygenScale.HB -> hb
        OxygenScale.ODI -> stats?.odi
        OxygenScale.T90 -> stats?.t90
    }
}

internal object OxygenInfo {
    val advice=listOf(
        "Je tiefer und länger die Sättigung sinkt, desto größer die Belastung. Höhere Werte gingen mit Bluthochdruck, Tagesmüdigkeit und mehr Herz-Kreislauf-Todesfällen einher.",
        "Der ODI3 zählt Sauerstoffabfälle pro Stunde. Ob dabei die Atmung ausgesetzt hat, lässt sich an der Sättigung allein nicht erkennen.",
        "T90 zeigt den Anteil der gültigen Messzeit unter 90 %. Bei schwerer obstruktiver Schlafapnoe gingen längere Zeiten mit häufigerem Bluthochdruck einher."
    )
    val examples=listOf(
        "Eine Verdopplung des HBₒₓᵢ war näherungsweise mit einer um 15 % höheren Sterberate durch Herz-Kreislauf-Erkrankungen verbunden. Die Studie nennt 15 % je Standardabweichung des logarithmierten Wertes. Die Verdopplung ist aus den Quartilen geschätzt, unter Annahme einer annähernden Normalverteilung der logarithmierten Werte.",
        "CIRCS verglich mindestens 5 mit weniger als 5 Abfällen pro Stunde. Nach Berücksichtigung weiterer Risikofaktoren ergaben sich in der Gruppe ab 5 folgende Unterschiede.\n• 45 % höhere Rate an Herz-Kreislauf-Erkrankungen\n• 86 % höhere Rate an koronaren Herzerkrankungen (Erkrankungen der Herzkranzgefäße)\n• 107 % höhere Rate an lakunären Hirninfarkten (kleinen Hirninfarkten)",
        "Bei acht Stunden Messzeit entsprechen 5 % genau 24 Minuten. Wer mehr als 48 Minuten bis zu zwei Stunden unter 90 % lag, hatte in der Studie häufiger Bluthochdruck als die Gruppe mit höchstens 24 Minuten."
    )
    val links=listOf(
        "Esmaeili et al. (2023), Tabellen 1 und 4" to "https://pubmed.ncbi.nlm.nih.gov/37531573/",
        "Onuki et al. (2023), CIRCS, Tabelle 2, Modell 3" to "https://pmc.ncbi.nlm.nih.gov/articles/PMC10499452/",
        "Wang et al. (2022), T90" to "https://pubmed.ncbi.nlm.nih.gov/36474481/",
        "Nakano (2007), Abb. 6" to "https://www.jstage.jst.go.jp/article/ikakikaigaku/77/2/77_KJ00004534175/_pdf#page=4",
        "Andrés-Blanco et al. (2017)" to "https://pmc.ncbi.nlm.nih.gov/articles/PMC5703515/",
        "Ayappa et al. (2005)" to "https://pubmed.ncbi.nlm.nih.gov/15716216/",
        "ODI-Gruppen (2023)" to "https://www.mdpi.com/2077-0383/12/3/858"
    )
    const val warning="Experimentelle Orientierung. Farben zeigen Studiengruppen oder Häufigkeiten. Relative Unterschiede zwischen Gruppen lassen sich weder addieren noch als persönliches Risiko lesen. Grün schließt Schlafapnoe nicht aus."
    val method=listOf(
        "WearO2 misst alle 4 s. Nur gültige Messzeit im eingetragenen Schlafzeitraum zählt. Lücken, Werte unter 40 % und Abfälle ab 6 Punkten in 4 s trennen Abschnitte. Der Sprungfilter ist eine eigene Anpassung nach Andrés-Blanco.",
        "HBₒₓᵢ · Abfall und Erholung um je mindestens 2 Punkte. Die Tiefpunkte werden übereinandergelegt. Hochpunkte der mittleren Kurve bis 60 s je Seite begrenzen das Fenster. Flächen unter dem Ausgangswert innerhalb der Ereignisse summieren und durch Schlafstunden teilen. 4 Punkte für 30 s ergeben 2 %·min vor der Teilung.",
        "ODI3 · Abfall um mindestens 3 Punkte in 8–120 s, danach Anstieg um mindestens 3 Punkte binnen 20 s ab Tiefpunkt. In Anlehnung an Onuki und Nakano, ohne Mindestgefälle. Anzahl durch gültige Messstunden teilen.",
        "T90 · Sekunden unter 90 % durch gültige Messsekunden teilen und mit 100 multiplizieren. Genau 90 % zählen nicht. Puls ist optional. Manuelle Ereignisausschlüsse ändern HBₒₓᵢ, nicht ODI3 oder T90."
    )
}
