package io.github.mr3sepz.gesundheit.core

import java.time.temporal.ChronoUnit

/** level: 0 Info/Lob, 1 Hinweis, 2 Warnung, 3 dringend */
data class Msg(val code: String, val level: Int, val title: String, val text: String)

object Messages {
    private const val DOC = " Besprich das mit deiner Ärztin oder deinem Arzt."
    private const val EMERGENCY = " Bei Brustschmerz, Atemnot, Lähmung, Sprach- oder Sehstörungen sofort 112 rufen."

    fun evaluate(s: Snapshot): List<Msg> {
        val o = ArrayList<Msg>(); val p = s.p; val adult = (s.age ?: 18) >= 18
        fun add(c: String, l: Int, t: String, x: String) { o += Msg(c, l, t, x) }

        // Fehlende Angaben
        if (p.birth == null) add("BASIC", 0, "Basisdaten ergänzen", "Mit Geburtsdatum und Geschlecht kann die App Grenzwerte und Risikorechner passend anwenden.")
        if (s.height == null) add("HEIGHT", 0, "Körpergröße eintragen", "Sie wird für den BMI gebraucht.")
        if (s.last(T.WEIGHT, 90) == null) add("WEIGHT", 0, "Gewicht eintragen", "Der letzte Wert fehlt oder ist älter als drei Monate.")
        if (s.value(T.WAIST) == null) add("WAIST", 0, "Taillenumfang eintragen", "Er wird für FINDRISC und das metabolische Syndrom gebraucht.")
        if (s.last(T.GLUC, 365) == null) add("GLUC", 0, "Blutzucker eintragen", "Im letzten Jahr gibt es keinen Nüchternwert.")
        if (s.last(T.LDL, 1825) == null && s.last(T.TC, 1825) == null) add("CHOL", 0, "Blutfette eintragen", "In den letzten fünf Jahren gibt es keinen Cholesterinwert.")
        if (s.bp == null) add("PRESSAV", 0, "Blutdruck messen", "Für einen Durchschnitt fehlen Messungen. Günstig sind mehrere Tage, jeweils morgens und abends in Ruhe.")

        // Blutdruck: letzte Einzelmessung
        val lp = s.last(T.PRESS, 1)
        if (lp?.v1 != null && lp.v2 != null) {
            if (lp.v1 >= 180 || lp.v2 >= 110) add("BP_CRISIS", 3, "Sehr hoher Einzelwert", "Setz dich hin und miss nach 5 Minuten Ruhe noch einmal. Bleibt der Wert so hoch, hol noch heute ärztlichen Rat." + EMERGENCY)
            else if (lp.v1 < 90 || lp.v2 < 50) add("BP_LOW", 2, "Niedriger Einzelwert", "Bei Schwindel oder Schwäche hinlegen und die Beine hochlagern. Halten Beschwerden an, hol ärztlichen Rat.")
            val b = Pressure.current(s.past.filter { it.at < lp.at.toLocalDate().atStartOfDay() }, s.now)
            if (b != null && lp.v1 < 180 && lp.v1 - b.sys >= 30) add("BP_JUMP", 2, "Deutlich höher als sonst", "Der letzte Wert liegt mindestens 30 mmHg über deinem bisherigen Durchschnitt. Miss in Ruhe noch einmal." + EMERGENCY)
            if (b != null && b.sys - lp.v1 >= 30) add("BP_DROP", 2, "Deutlich niedriger als sonst", "Der letzte Wert liegt mindestens 30 mmHg unter deinem bisherigen Durchschnitt. Achte auf Schwindel und miss noch einmal.")
        }
        // Blutdruck: Durchschnitt
        if (adult) s.bp?.let { b -> when (Pressure.grade(b.sys, b.dia)) {
            1 -> add("BP_1", 1, "Durchschnitt im hochnormalen Bereich", "Dein aktueller Durchschnitt liegt bei ${fmt(b.sys)}/${fmt(b.dia)} mmHg. Bewegung, wenig Salz und Normalgewicht können helfen, dass er nicht weiter steigt.")
            2 -> add("BP_2", 2, "Durchschnitt im Bereich Hypertonie Grad 1", "Dein aktueller Durchschnitt liegt bei ${fmt(b.sys)}/${fmt(b.dia)} mmHg.$DOC")
            3 -> add("BP_3", 2, "Durchschnitt im Bereich Hypertonie Grad 2", "Dein aktueller Durchschnitt liegt bei ${fmt(b.sys)}/${fmt(b.dia)} mmHg. Vereinbare zeitnah einen Termin.")
            4 -> add("BP_4", 3, "Durchschnitt im Bereich Hypertonie Grad 3", "Dein aktueller Durchschnitt liegt bei ${fmt(b.sys)}/${fmt(b.dia)} mmHg. Hol umgehend ärztlichen Rat.$EMERGENCY")
        } }
        // Langzeitprofil nur bewerten, wenn genug Messungen vorliegen oder der Wert aus einem Befund stammt
        if (adult) listOf(Triple(T.PRESS_24H, 130.0 to 80.0, "24-Stunden-Durchschnitt"), Triple(T.PRESS_DAY, 135.0 to 85.0, "Tagesdurchschnitt"), Triple(T.PRESS_NIGHT, 120.0 to 70.0, "Nachtdurchschnitt")).forEach { (t, lim, n) ->
            s.last(t, 7)?.takeIf { it.attrs["full"] != "0" }?.let { e -> if ((e.v1 ?: 0.0) >= lim.first || (e.v2 ?: 0.0) >= lim.second)
                add("L_$t", 2, "$n über dem Grenzwert", "Zuletzt ${fmt(e.v1!!)}/${fmt(e.v2!!)} mmHg; als erhöht gelten Werte ab ${lim.first.toInt()}/${lim.second.toInt()}.$DOC") } }

        // Puls und Rhythmus
        val rh = s.last(T.PRESS, 2)?.attrs?.get("rhythm")
        if (rh == "2" && !p.atrialFib) add("AF", 3, "Vorhofflimmern vermerkt", "Tritt das zum ersten Mal auf, hol noch heute ärztlichen Rat; der Zeitpunkt des Beginns ist für die Behandlung wichtig.$EMERGENCY")
        else if (rh == "2") add("AF_KNOWN", 2, "Vorhofflimmern vermerkt", "Halte dich an den Plan, den du mit deiner Praxis vereinbart hast. Melde dich dort, wenn der Puls ungewöhnlich schnell oder langsam ist.")
        else if (rh == "1" && !p.arrhythmia) add("ARR", 2, "Unregelmäßiger Puls vermerkt", "Miss in Ruhe noch einmal. Tritt es wiederholt auf, lass ein EKG schreiben. Messgeräte erkennen Rhythmusstörungen nicht zuverlässig.")
        lp?.v3?.takeIf { it > 0 && adult }?.let { x ->
            if (x < 40) add("PULSE_VLOW", 3, "Sehr langsamer Puls", "Der letzte Puls lag bei ${fmt(x)} pro Minute. Hol ärztlichen Rat, wenn das für dich ungewohnt ist. Bei Ohnmacht oder Atemnot 112 rufen.")
            else if (x < 50) add("PULSE_LOW", 1, "Langsamer Puls", "Der letzte Puls lag bei ${fmt(x)} pro Minute. Bei Sporttreibenden ist das oft normal; bei Schwindel ärztlich abklären.")
            else if (x > 120 && lp.attrs["cond"] !in setOf("EXERCISE", "EXERCISE_30")) add("PULSE_VHIGH", 3, "Sehr schneller Puls", "Der letzte Puls lag in Ruhe bei ${fmt(x)} pro Minute. Bleibt er so hoch, hol noch heute ärztlichen Rat.$EMERGENCY")
            else if (x > 100 && lp.attrs["cond"] !in setOf("EXERCISE", "EXERCISE_30")) add("PULSE_HIGH", 2, "Schneller Puls", "Der letzte Puls lag bei ${fmt(x)} pro Minute. Miss nach einigen Minuten Ruhe noch einmal.") }

        // Gewicht
        if (adult) s.bmi?.let { b -> val t = s.bmiText()!!; val v = "Dein BMI liegt bei ${fmt(b, 1)}."
            when { b < 16 -> add("BMI_VL", 3, t, "$v Hol bitte zeitnah ärztlichen Rat."); b < 18.5 -> add("BMI_L", 2, t, "$v$DOC")
                b >= 35 -> add("BMI_VH", 2, t, "$v$DOC"); b >= 30 -> add("BMI_H", 2, t, "$v$DOC"); b >= p.maxBmi -> add("BMI_O", 1, t, "$v Bei viel Muskelmasse sagt der BMI wenig aus; der Taillenumfang ist dann aussagekräftiger.") } }
        s.last(T.WEIGHT, 31)?.let { cur ->
            for ((days, warn, hard) in listOf(Triple(7L, 0.02, 0.03), Triple(30L, 0.05, 0.07), Triple(91L, 0.075, 0.10), Triple(182L, 0.10, 0.15))) {
                val old = s.list(T.WEIGHT).lastOrNull { it.at <= cur.at.minusDays(days) && it.at >= cur.at.minusDays(days * 2) }?.v1 ?: continue
                val loss = (old - cur.v1!!) / old
                if (loss >= warn) { val z = mapOf(7L to "einer Woche", 30L to "einem Monat", 91L to "drei Monaten", 182L to "sechs Monaten")[days]
                    add("WLOSS", if (loss >= hard) 3 else 2, "Schneller Gewichtsverlust", "Du hast in etwa $z rund ${fmt(loss * 100, 1)} % abgenommen. War das nicht beabsichtigt, lass die Ursache ärztlich klären."); break }
            } }
        if (adult && s.metabolic == true) add("METS", 2, "Merkmale des metabolischen Syndroms", "Taille, Blutdruck, Blutfette und Blutzucker erfüllen zusammen die IDF-Kriterien.$DOC")

        // Bewegung
        if (adult && s.last(T.PHYSACT, 30) != null) { val m = s.activity(30)!!; val w = s.activity(7)!!
            if (m >= 30) add("PA_OK", 0, "Gut in Bewegung", "Im letzten Monat waren es im Schnitt ${fmt(m)} Minuten am Tag. Weiter so.")
            else if (w < 21) add("PA_LOW", 1, "Wenig Bewegung in dieser Woche", "Eingetragen sind im Schnitt ${fmt(w)} Minuten am Tag. Empfohlen werden mindestens 150 Minuten pro Woche.") }

        // Blutzucker
        s.value(T.GLUC, 365)?.let { g -> when {
            g < 54 -> add("GL_VL", 3, "Sehr niedriger Blutzucker", "Iss oder trink sofort etwas Zuckerhaltiges und miss nach 15 Minuten erneut. Bei Bewusstseinsstörung 112 rufen.")
            g < 70 -> add("GL_L", 2, "Niedriger Blutzucker", "Der letzte Nüchternwert liegt unter 70 mg/dl. Bei Zittern oder Schwitzen etwas Zuckerhaltiges nehmen.")
            g > 250 -> add("GL_VH", 3, "Sehr hoher Blutzucker", "Hol zeitnah ärztlichen Rat. Bei starkem Durst, Erbrechen oder Benommenheit 112 rufen.")
            p.diabetes -> if (g > 130) add("GL_D", 1, "Nüchternwert über 130 mg/dl", "Vergleiche ihn mit dem Zielbereich, den du mit deiner Praxis vereinbart hast.")
            g >= 126 -> add("GL_H", 2, "Nüchternblutzucker im Diabetesbereich", "Ab 126 mg/dl sollte der Wert im Labor bestätigt werden.$DOC")
            g >= 100 -> add("GL_P", 1, "Nüchternblutzucker leicht erhöht", "Werte von 100 bis 125 mg/dl können auf eine Vorstufe von Diabetes hinweisen. Sprich es beim nächsten Termin an.") } }
        if (!p.diabetes) s.value(T.GLUC2H, 365)?.let { g -> if (g >= 200) add("G2_H", 2, "2-Stunden-Wert im Diabetesbereich", "Ab 200 mg/dl sollte das ärztlich abgeklärt werden.") else if (g >= 140) add("G2_P", 1, "2-Stunden-Wert erhöht", "Werte von 140 bis 199 mg/dl sprechen für eine gestörte Glukosetoleranz.$DOC") }

        // Blutfette
        s.value(T.LDL)?.let { if (it >= 190) add("LDL_VH", 2, "LDL-Cholesterin stark erhöht", "Ab 190 mg/dl sollte auch eine erbliche Ursache geprüft werden.$DOC") else if (it > 115) add("LDL_H", 1, "LDL-Cholesterin über 115 mg/dl", "Welcher Zielwert für dich gilt, hängt vom gesamten Risiko ab.$DOC") }
        if (s.value(T.LDL) == null) s.value(T.TC)?.let { if (it >= 240) add("TC_H", 2, "Gesamtcholesterin erhöht", "Lass LDL, HDL und Triglyceride einzeln bestimmen.$DOC") else if (it > 200) add("TC_B", 1, "Gesamtcholesterin leicht erhöht", "Aussagekräftiger sind die Einzelwerte LDL und HDL.") }
        s.value(T.HDL)?.let { if (it < if (p.male) 40 else 46) add("HDL_L", 1, "HDL-Cholesterin niedrig", "Bewegung und Nichtrauchen wirken sich günstig aus.") }
        s.value(T.TGC)?.let { when { it >= 880 -> add("TG_VH", 3, "Triglyceride sehr stark erhöht", "In diesem Bereich steigt das Risiko einer Bauchspeicheldrüsenentzündung. Hol zeitnah ärztlichen Rat."); it >= 200 -> add("TG_H", 2, "Triglyceride erhöht", "War die Blutabnahme nüchtern?$DOC"); it > 150 -> add("TG_B", 1, "Triglyceride grenzwertig", "Alkohol, Zucker und eine nicht nüchterne Blutabnahme können den Wert anheben.") } }
        val lpa = maxOf((s.value(T.LPA_NMOL) ?: 0.0) / 125, (s.value(T.LPA_MG) ?: 0.0) / 50)
        if (lpa >= 1) add("LPA_H", 2, "Lipoprotein(a) erhöht", "Der Wert ist überwiegend erblich und bleibt meist lebenslang ähnlich. Er kann beeinflussen, wie streng andere Risikofaktoren behandelt werden.$DOC")

        // Vitamine
        s.value(T.VIT_D, 365)?.let { if (it < 12) add("VD_L", 2, "Vitamin D im Mangelbereich", "Der letzte Wert liegt unter 12 ng/ml (30 nmol/l).$DOC") else if (it < 20) add("VD_B", 1, "Vitamin D nicht optimal", "Der letzte Wert liegt zwischen 12 und 20 ng/ml. Im Winter ist das häufig.") }
        s.value(T.VIT_B12, 365)?.let { if (it < 200) add("B12_L", 2, "Vitamin B12 niedrig", "Vergleiche den Wert mit dem Referenzbereich auf deinem Befund. Holotranscobalamin kann die Einordnung verbessern.$DOC") }

        // Temperatur
        s.value(T.TEMP, 2)?.let { when { it >= 40 -> add("TP_VH", 3, "Sehr hohes Fieber", "Hol heute noch ärztlichen Rat. Bei Nackensteife, Verwirrtheit oder Atemnot 112 rufen."); it >= 38.3 -> add("TP_H", 2, "Fieber", "Trink viel und ruh dich aus. Hält es länger als drei Tage an, hol ärztlichen Rat."); it > 37.5 -> add("TP_B", 1, "Erhöhte Temperatur", "Beobachte den Verlauf."); it <= 35 -> add("TP_L", 3, "Untertemperatur", "Wärm dich auf und miss erneut. Bei Benommenheit 112 rufen.") } }
        s.cigarettes?.takeIf { it > 0 }?.let { add("SMOK", if (it >= 10) 2 else 1, "Rauchen", "Aufhören lohnt sich in jedem Alter. Die BZgA berät kostenlos zum Rauchstopp.") }
        s.last(T.STOOL, 14)?.v1?.toInt()?.let { if (it in setOf(2, 4, 5)) add("STOOL", 3, "Blut oder schwarzer Stuhl vermerkt", "Lass das zeitnah ärztlich abklären. Bei Kreislaufproblemen oder starker Blutung 112 rufen.") }
        val late = s.past.count { it.pending && ChronoUnit.HOURS.between(it.at, s.now) in 1..47 }
        if (late > 0) add("MED_LATE", 2, "Offene Medikamente", "$late geplante Einnahme(n) sind noch nicht bestätigt. Nimm vergessene Dosen nicht einfach doppelt; im Zweifel hilft Packungsbeilage oder Apotheke.")
        o += Vaccines.messages(s.past, s.now.toLocalDate())
        return o.sortedByDescending { it.level }
    }
}
