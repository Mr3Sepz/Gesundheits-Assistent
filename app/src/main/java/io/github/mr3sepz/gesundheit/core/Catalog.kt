package io.github.mr3sepz.gesundheit.core

object Catalog {
    private val chol = listOf(MUnit("mg/dl"), MUnit("mmol/l", 0.02586, 2))
    private val sugar = listOf(MUnit("mg/dl"), MUnit("mmol/l", 1 / 18.0156, 1))
    private val len = listOf(MUnit("cm", 1.0, 1), MUnit("in", 1 / 2.54, 1))
    private val pct = listOf(MUnit("%", 1.0, 1))
    private val bp = listOf(MUnit("mmHg"))
    private fun bpRefs(s: Double, d: Double) = listOf(RefLine(s, "syst. ${s.toInt()}", 2, 0), RefLine(d, "diast. ${d.toInt()}", 2, 1))

    val builtIn: List<Metric> = listOf(
        Metric(T.PRESS, "Blutdruck (Einzelmessung)", Cat.PRESSURE, bp, 20.0, 300.0, Kind.PRESSURE, bpRefs(140.0, 90.0),
            "Ein gemessener Wert zu einem bestimmten Zeitpunkt", "Blutdruck"),
        Metric(T.PRESS_DAY, "Blutdruck – Wachphase (Ø)", Cat.PRESSURE, bp, 20.0, 300.0, Kind.PRESSURE, bpRefs(135.0, 85.0),
            "Wird aus Einzelmessungen berechnet oder von Hand eingetragen", "Blutdruck Wachphase (Ø)"),
        Metric(T.PRESS_NIGHT, "Blutdruck – Schlafphase (Ø)", Cat.PRESSURE, bp, 20.0, 300.0, Kind.PRESSURE, bpRefs(120.0, 70.0),
            "Wird aus Einzelmessungen berechnet oder von Hand eingetragen", "Blutdruck Schlafphase (Ø)"),
        Metric(T.PRESS_24H, "Blutdruck – 24 Stunden (Ø)", Cat.PRESSURE, bp, 20.0, 300.0, Kind.PRESSURE, bpRefs(130.0, 80.0),
            "Wird aus Einzelmessungen berechnet oder von Hand eingetragen", "Blutdruck 24 Stunden (Ø)"),

        Metric(T.WEIGHT, "Gewicht", Cat.BODY, listOf(MUnit("kg", 1.0, 1), MUnit("lb", 2.2046226, 1)), 1.0, 500.0),
        Metric(T.WAIST, "Taillenumfang", Cat.BODY, len, 20.0, 300.0, short = "Taille"),
        Metric(T.HEIGHT, "Körpergröße", Cat.BODY, len, 30.0, 260.0, short = "Größe"),
        Metric(T.TEMP, "Körpertemperatur", Cat.BODY, listOf(MUnit("°C", 1.0, 1), MUnit("°F", 1.8, 1, 32.0)), 30.0, 45.0,
            refs = listOf(RefLine(36.6, "36,6", 0), RefLine(37.5, "37,5", 1), RefLine(38.3, "38,3", 2), RefLine(35.0, "35,0", 2)), short = "Temperatur"),
        Metric(T.FAT, "Körperfett", Cat.BODY, pct, 0.0, 100.0),
        Metric(T.WATER, "Körperwasser", Cat.BODY, pct, 0.0, 100.0),

        Metric(T.GLUC, "Nüchternblutzucker", Cat.SUGAR, sugar, 5.0, 1500.0, refs = listOf(RefLine(100.0, "100", 1), RefLine(126.0, "126", 2)), short = "Blutzucker nüchtern"),
        Metric(T.GLUC2H, "Blutzucker nach 2 Stunden", Cat.SUGAR, sugar, 5.0, 1500.0, refs = listOf(RefLine(140.0, "140", 1), RefLine(200.0, "200", 2)), short = "Blutzucker 2 h"),

        Metric(T.TC, "Gesamtcholesterin", Cat.LIPID, chol, 10.0, 2000.0, refs = listOf(RefLine(200.0, "200", 1)), hint = "Englisch: total cholesterol (TC)", short = "Gesamtchol."),
        Metric(T.LDL, "LDL-Cholesterin", Cat.LIPID, chol, 1.0, 1500.0, refs = listOf(RefLine(116.0, "116", 1)), hint = "Low-Density-Lipoprotein; der Zielwert hängt vom persönlichen Risiko ab", short = "LDL"),
        Metric(T.HDL, "HDL-Cholesterin", Cat.LIPID, chol, 1.0, 500.0, refs = listOf(RefLine(40.0, "40", 1)), hint = "High-Density-Lipoprotein", short = "HDL"),
        Metric(T.TGC, "Triglyceride", Cat.LIPID, listOf(MUnit("mg/dl"), MUnit("mmol/l", 0.01129, 2)), 5.0, 10000.0, refs = listOf(RefLine(150.0, "150", 1)), short = "Triglyceride"),
        // Lp(a): Masse und Teilchenzahl sind nicht exakt ineinander umrechenbar, deshalb zwei getrennte Messwerte.
        Metric(T.LPA_NMOL, "Lipoprotein(a) in nmol/l", Cat.LIPID, listOf(MUnit("nmol/l", 1.0, 1)), 0.0, 2000.0,
            refs = listOf(RefLine(75.0, "75", 1), RefLine(125.0, "125", 2)), hint = "Kurz Lp(a). Einheit vom Befund übernehmen – keine exakte Umrechnung in mg/dl möglich", short = "Lp(a)"),
        Metric(T.LPA_MG, "Lipoprotein(a) in mg/dl", Cat.LIPID, listOf(MUnit("mg/dl", 1.0, 1)), 0.0, 1000.0,
            refs = listOf(RefLine(30.0, "30", 1), RefLine(50.0, "50", 2)), hint = "Kurz Lp(a). Einheit vom Befund übernehmen – keine exakte Umrechnung in nmol/l möglich", short = "Lp(a)"),
        Metric(T.APOB, "Apolipoprotein B", Cat.LIPID, listOf(MUnit("mg/dl"), MUnit("g/l", 0.01, 2)), 1.0, 1000.0, hint = "Kurz ApoB; Eiweiß auf LDL- und verwandten Teilchen", short = "ApoB"),

        Metric(T.VIT_D, "Vitamin D (25-OH)", Cat.VITAMIN, listOf(MUnit("ng/ml", 1.0, 1), MUnit("nmol/l", 2.496, 1), MUnit("µg/l",1.0,1)), 0.0, 1000.0,
            refs = listOf(RefLine(12.0, "12", 2), RefLine(20.0, "20", 1)), hint = "25-Hydroxy-Vitamin D (Calcidiol), der übliche Laborwert. µg/l entspricht ng/ml", short = "Vitamin D"),
        Metric(T.VIT_B12, "Vitamin B12 (gesamt)", Cat.VITAMIN, listOf(MUnit("pg/ml"), MUnit("pmol/l", 0.738, 0), MUnit("ng/l")), 0.0, 20000.0, hint = "Cobalamin. ng/l entspricht pg/ml", short = "Vitamin B12"),
        Metric(T.HOLO_TC, "Vitamin B12 HoloTC", Cat.VITAMIN, listOf(MUnit("pmol/l", 1.0, 1)), 0.0, 2000.0, hint = "Holotranscobalamin (aktives Vitamin B12)", short = "Vitamin B12 HoloTC"),
        Metric("FOLATE", "Folsäure (Folat, B9)", Cat.VITAMIN, listOf(MUnit("ng/ml", 1.0, 1), MUnit("nmol/l", 2.266, 1), MUnit("µg/l",1.0,1)), 0.0, 1000.0, hint = "µg/l entspricht ng/ml", short = "Folsäure"),
        Metric("VIT_A", "Vitamin A (Retinol)", Cat.VITAMIN, listOf(MUnit("µg/l"), MUnit("µmol/l", 0.003491, 2)), 0.0, 10000.0, short = "Vitamin A"),
        Metric("VIT_B1", "Vitamin B1 (Thiamin)", Cat.VITAMIN, listOf(MUnit("µg/l", 1.0, 1)), 0.0, 5000.0, short = "Vitamin B1"),
        Metric("VIT_B2", "Vitamin B2 (Riboflavin)", Cat.VITAMIN, listOf(MUnit("µg/l", 1.0, 1)), 0.0, 5000.0, short = "Vitamin B2"),
        Metric("VIT_B6", "Vitamin B6 (PLP)", Cat.VITAMIN, listOf(MUnit("µg/l", 1.0, 1), MUnit("nmol/l", 4.046, 1)), 0.0, 5000.0, hint = "Pyridoxal-5-phosphat", short = "Vitamin B6"),
        Metric("VIT_C", "Vitamin C (Ascorbinsäure)", Cat.VITAMIN, listOf(MUnit("mg/l", 1.0, 1), MUnit("µmol/l", 5.678, 1)), 0.0, 1000.0, short = "Vitamin C"),
        Metric("VIT_E", "Vitamin E (α-Tocopherol)", Cat.VITAMIN, listOf(MUnit("mg/l", 1.0, 1), MUnit("µmol/l", 2.322, 1)), 0.0, 1000.0, short = "Vitamin E"),
        Metric("VIT_K1", "Vitamin K1 (Phyllochinon)", Cat.VITAMIN, listOf(MUnit("ng/l")), 0.0, 100000.0, short = "Vitamin K1"),

        *Labs.metrics.toTypedArray(),
        Metric(T.PHYSACT, "Körperliche Aktivität", Cat.LIFE, listOf(MUnit("min"), MUnit("h", 1 / 60.0, 2)), 0.0, 1440.0, Kind.DURATION, short = "Aktivität"),
        Metric(T.WEAR,"Alarmnahe O₂-Ereignisse/Nacht",Cat.WEAR,listOf(MUnit("Ereignisse")),short="O₂-Ereignisse/Nacht"),
        Metric(T.SLEEP,"Schlafdauer",Cat.LIFE,listOf(MUnit("h",1.0,2)),0.0,24.0,hint="Schlafbeginn und Aufwachzeit"),
        Metric(T.ALCOHOL, "Alkohol pro Tag", Cat.LIFE, listOf(MUnit("g",1.0,2)), 0.0, 1000.0,
            hint="Gesamtmenge reiner Alkohol in Gramm. 0 = alkoholfrei, – = keine Angabe.", short="Alkohol"),
        Metric(T.HSCRP,"Hochsensitives CRP",Cat.LIPID,listOf(MUnit("mg/l",1.0,2)),0.0,2000.0,
            hint="Nur ausdrücklich als hs-CRP gemessene Werte eintragen.",short="hs-CRP"),
        Metric(T.CAC,"Koronarkalk (Agatston-Score)",Cat.BODY,listOf(MUnit("AU",1.0,1)),0.0,100000.0,short="Koronarkalk"),
        Metric(T.A1C,"HbA1c",Cat.SUGAR,listOf(MUnit("mmol/mol",1.0,1), MUnit("%",0.09148,2,2.152)),1.0,300.0),
        Metric(T.EGFR,"eGFR",Cat.SUGAR,listOf(MUnit("ml/min/1,73 m²",1.0,1)),0.1,300.0),
        Metric(T.UACR,"Albumin/Kreatinin im Urin",Cat.SUGAR,listOf(MUnit("mg/g",1.0,2)),0.0,50000.0,short="UACR"),
        Metric(T.SMOK, "Zigaretten pro Tag (ab Datum)", Cat.LIFE, listOf(MUnit("pro Tag", 1.0, 1), MUnit("pro Woche", 7.0, 0)), 0.0, 200.0, hint = "Gilt ab dem Datum, bis du etwas Neues einträgst. 0 = rauchfrei", short = "Rauchen"),
        Metric(T.STOOL, "Stuhlgang", Cat.LIFE, listOf(MUnit("")), kind = Kind.STOOL),
        Metric(T.URINE, "Wasserlassen", Cat.LIFE, listOf(MUnit("")), kind = Kind.URINE),
        Metric(T.NOTE, "Notiz", Cat.LIFE, listOf(MUnit("")), kind = Kind.NOTE),
        Metric(T.MED, "Medikament", Cat.MED, listOf(MUnit("")), kind = Kind.MEDICATION),
        Metric(T.VACCINE, "Impfung", Cat.VACCINE, listOf(MUnit("")), kind = Kind.VACCINE),
    )

    /** Vitamine, die im Formular sofort sichtbar sind; der Rest liegt unter „Weitere“. */
    val primaryVitamins = setOf(T.VIT_D, T.VIT_B12, T.HOLO_TC)

    @Volatile var custom: List<Metric> = emptyList()
    private val byId = builtIn.associateBy { it.id }
    val all: List<Metric> get() = builtIn + custom
    fun get(id: String): Metric? = byId[id] ?: custom.firstOrNull { it.id == id }
    fun name(id: String) = get(id)?.name ?: id
    fun of(cat: Cat) = all.filter { it.cat == cat }

    val arms = listOf("L" to "Links", "R" to "Rechts")
    val conditions = listOf(
        "RECOMMENDED" to "In Ruhe, nach Empfehlung gemessen", "AUTO" to "Automatisch vom Gerät gemessen",
        "EXERCISE" to "Direkt nach Belastung oder Stress", "EXERCISE_30" to "Mehr als 30 min nach Belastung",
        "MALAISE" to "Unwohlsein", "ILNESS" to "Krank", "DOCTOR" to "In der Arztpraxis")
    val rhythms = listOf("0" to "Regelmäßig", "1" to "Unregelmäßig (Arrhythmie)", "2" to "Vorhofflimmern")
    val stool = listOf("Normal", "Weich / flüssig", "Weich mit Blut", "Hart", "Hart mit Blut", "Schwarz", "Anderes")
    val amount = listOf("Normale Menge", "Weniger als normal", "Mehr als normal")
    val urine = listOf("Normal", "Wenig", "Viel", "Beschwerden, normale Menge", "Beschwerden, wenig", "Beschwerden, viel", "Anderes")
    val importance = listOf("Gering", "Normal", "Mittel", "Hoch", "Sehr hoch")

    fun customToJson(m: Metric) = mapOf("id" to m.id, "name" to m.name, "unit" to m.units[0].label, "dec" to m.units[0].decimals, "low" to m.refs.getOrNull(0)?.value, "high" to m.refs.getOrNull(1)?.value)
    fun customFromJson(j: Map<String, Any?>): Metric = custom(j["id"] as String, j["name"] as String, j["unit"] as? String ?: "", (j["dec"] as? Double)?.toInt() ?: 1)
    fun custom(id: String, name: String, unit: String, dec: Int) =
        Metric(id, name, Cat.CUSTOM, listOf(MUnit(unit, 1.0, dec)), -1e9, 1e9, custom = true)
}
