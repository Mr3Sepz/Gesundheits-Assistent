package io.github.mr3sepz.gesundheit.core

/** Quartile aus Tabelle 1, keine klinischen Schwellen. */
internal object OxiReference {
    const val MEDIAN=34.5
    val labels=listOf("unter 21,7", "21,7 bis < 34,5", "34,5 bis < 53,8", "ab 53,8")
    fun band(value:Double)=when {
        value<21.7 -> 0
        value<MEDIAN -> 1
        value<53.8 -> 2
        else -> 3
    }
    fun compare(burden:Boolean,events:Boolean,filter:WearO2.Filter)=
        burden && !events && filter==WearO2.Filter.COUNTED

    const val legend="Studienquartile · %·min/h · gestrichelt · alle drei Quartilsgrenzen"
    val paragraphs=listOf(
        "Einordnung [1] · Die Farben vergleichen die gesamte Nacht mit 5.655 Studienteilnehmenden. Grün steht für das unterste Viertel, Rot für das oberste. Es sind keine medizinischen Grenzwerte. WearO2 misst alle 4 s, die Studie jede Sekunde. Die Werte sind nur eingeschränkt vergleichbar.",
        "Ereignisse [1] · Abfall und Wiederanstieg um jeweils mindestens 2 Prozentpunkte, ohne Mindestdauer. Nur vollständige Ereignisse innerhalb der Schlafzeit zählen. Manuelle Ausschlüsse sind möglich.",
        "HBₒₓᵢ [1] · Die App richtet die Kurven am ersten Tiefpunkt aus und sucht beidseits Hochpunkte der mittleren Kurve (maximal 60 s je Seite). Die Fläche unter dem Ausgangswert innerhalb von Ereignis und Suchfenster ergibt den Einzelwert in %·min. Die Summe geteilt durch die eingetragene Schlafdauer ergibt %·min/h. Messpausen können das Ergebnis verringern.",
        "Messfehler [2] · Messlücken und Werte unter 40 % trennen Abschnitte. Die App verwirft zusätzlich Abfälle ab 6 Punkten in 4 s. Diese eigene Regel weicht von [2] ab (Änderungen ab 4 Punkten pro Sekunde).",
        "Puls [3] · Ab +6/min mit Pulsbeteiligung. Die App vergleicht den Median der fünf vorherigen Werte mit der Spitze ab Beginn des Abfalls im Zeitraum −20 bis +8 s um das erste Minimum. Fehlt die Referenz, bleibt der Puls unklassifiziert. Die Pulsreaktion beeinflusst die Gesamtbelastung nicht.",
        "Die Auswertung orientiert sich an den Studien und ist für WearO2 nicht klinisch validiert. Auch grüne Werte schließen eine Schlafapnoe nicht aus. Für ältere Importe gelten frühere Regeln."
    )
    val sources=listOf(
        "[1] Esmaeili et al. (2023) · HBₒₓᵢ und Quartile, Tabelle 1 · PMID 37531573",
        "[2] Andrés-Blanco et al. (2017) · Artefakterkennung · PMCID PMC5703515",
        "[3] Ayappa et al. (2005) · Pulsreaktion · PMID 15716216"
    )
}
