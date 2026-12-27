package io.github.mr3sepz.gesundheit.core

import java.time.LocalDate
import java.time.LocalDateTime

/** target: "PRESS.1/2/3" (systolisch, diastolisch, Puls; ebenso PRESS_DAY …), eine Messwert-ID oder eines der Textziele unten. */
data class ColMap(val column: String, val target: String, val unit: Int = 0)

data class ImportProfile(
    val name: String, val dateColumn: String, val timeColumn: String? = null, val order: String = DateGuess.AUTO,
    val maps: List<ColMap> = emptyList(), val delimiter: String = "",
) {
    fun toJson(): Map<String, Any?> = mapOf("name" to name, "date" to dateColumn, "time" to timeColumn, "order" to order, "delimiter" to delimiter,
        "columns" to maps.map { mapOf("column" to it.column, "target" to it.target, "unit" to it.unit) })
    companion object {
        @Suppress("UNCHECKED_CAST")
        fun fromJson(j: Map<String, Any?>) = ImportProfile(j["name"] as String, j["date"] as String, j["time"] as? String, j["order"] as? String ?: DateGuess.AUTO,
            (j["columns"] as? List<Map<String, Any?>>).orEmpty().map { ColMap(it["column"] as String, it["target"] as String, (it["unit"] as? Double)?.toInt() ?: 0) }, j["delimiter"] as? String ?: "")
    }
}

data class ImportResult(val entries: List<Entry>, val errors: List<String>, val duplicates: Int, val rows: Int)

object Importer {
    const val NOTE = "note"; const val FLAG = "flag"; const val SOURCE = "source"; const val ACTIVITY = "activity"
    val textTargets = listOf(NOTE to "Notiz", FLAG to "Gerätehinweis (z. B. „ungenau“)", ACTIVITY to "Aktivität vor der Messung", SOURCE to "Gerät / Quelle")

    fun targetName(t: String): String {
        textTargets.firstOrNull { it.first == t }?.let { return it.second }
        val (id, f) = split(t); val m = Catalog.get(id) ?: return t
        return if (m.kind == Kind.PRESSURE) m.short + ": " + listOf("systolisch", "diastolisch", "Puls")[f - 1] else m.name
    }
    fun targets(): List<String> = Catalog.all.filterNot { it.id==T.WEAR || it.id==T.SLEEP }.flatMap { m ->
        when (m.kind) { Kind.PRESSURE -> listOf(1, 2, 3).map { "${m.id}.$it" }; Kind.RESULT, Kind.VALUE, Kind.DURATION -> listOf(m.id); else -> emptyList() } } + textTargets.map { it.first }
    fun split(t: String): Pair<String, Int> = if (t.length > 2 && t[t.length - 2] == '.' && t.last() in '1'..'3') t.dropLast(2) to t.last().digitToInt() else t to 1

    private val empty = setOf("", "-", "--", "---", "–", "n/a", "na", "null", "nan", "none")
    private fun List<String>.cell(i: Int) = getOrNull(i)?.takeIf { it.lowercase() !in empty } ?: ""

    /** Passt ein gespeichertes Profil zu dieser Tabelle? */
    fun matches(p: ImportProfile, t: Table) = p.dateColumn in t.headers && (p.timeColumn == null || p.timeColumn in t.headers) && p.maps.isNotEmpty() && p.maps.all { it.column in t.headers }

    private val rules: List<Pair<Regex, String>> = listOf(
        "systol|^sys\\b|^sbp|hoher blutdruck" to "PRESS.1", "diastol|^dia\\b|^dbp" to "PRESS.2",
        "herzfrequenz|^puls|pulse|heart ?rate|\\bbpm\\b" to "PRESS.3",
        "gewicht|weight" to T.WEIGHT, "körperfett|body ?fat|fettanteil" to T.FAT, "körperwasser|body ?water" to T.WATER,
        "taille|waist|bauchumfang" to T.WAIST, "temperatur" to T.TEMP,
        "lp ?\\(a\\)|lipoprotein ?\\(a\\)|lipo ?-?a\\b" to T.LPA_NMOL, "apo ?-?b|apolipoprotein b" to T.APOB,
        "^non.?hdl" to "", "\\bldl" to T.LDL, "\\bhdl" to T.HDL, "triglycerid|^tg\\b" to T.TGC, "gesamtcholesterin|total chol|^cholesterin|^cholesterol" to T.TC,
        "gamma.?gt|^ggt" to "GGT", "^(asat|ast|got)\\b" to "AST", "^(alat|alt|gpt)\\b" to "ALT",
        "alkal.*phosphatase|^ap\\b" to "AP", "bilirubin.*direkt|direkt.*bilirubin" to "BILI_D", "bilirubin.*gesamt|gesamt.*bilirubin" to "BILI",
        "^albumin" to "ALB", "^quick" to "QUICK", "^inr" to "INR", "cholinesterase" to "CHE",
        "^ferritin" to "FERR", "^transferrinsättigung" to "TSAT", "^hbs.?ag" to "HBSAG", "^anti.?hcv" to "HCV",
        "^igg|immunglobulin g" to "IGG", "^sma\\b" to "SMA", "^amylase" to "AMYL", "^ana\\b" to "ANA", "^ama\\b" to "AMA",
        "holo" to "HOLO_TC", "b ?12|cobalamin" to T.VIT_B12, "vitamin d|25-?oh" to T.VIT_D, "folsäure|folat|folic" to "FOLATE",
        "glu[ck]ose|blutzucker|glucose" to T.GLUC, "aktivität.*vor|activit.*before" to ACTIVITY,
        "hinweis|warnung|warning|status" to FLAG, "notiz|bemerkung|kommentar|note|comment" to NOTE, "datenquelle|gerät|device|source" to SOURCE,
    ).map { Regex(it.first) to it.second }

    /** Schlägt anhand der Spaltennamen eine Zuordnung vor, die der Nutzer danach ändern kann. */
    fun suggest(t: Table, name: String = "Neues Profil"): ImportProfile {
        fun share(i: Int, f: (String) -> Boolean): Double { val s = t.rows.take(50).map { it.cell(i) }.filter { it.isNotEmpty() }; return if (s.isEmpty()) 0.0 else s.count(f).toDouble() / s.size }
        val low = t.headers.map { it.lowercase() }
        val dateIdx = t.headers.indices.maxByOrNull { i -> share(i) { DateGuess.parse(it) != null } * 10 + (if (Regex("dat(um|e)|time|zeit").containsMatchIn(low[i])) 1 else 0) - i * 0.01 } ?: 0
        val hasTime = share(dateIdx) { ':' in it || (it.length >= 10 && it.all { c -> c.isDigit() }) || (it.toDoubleOrNull()?.let { d -> d % 1 != 0.0 } ?: false) } > 0
        val timeIdx = if (hasTime) -1 else t.headers.indices.firstOrNull { i -> i != dateIdx && share(i) { DateGuess.time(it) != null } > 0.8 } ?: -1
        val used = HashSet<String>(); val maps = ArrayList<ColMap>()
        t.headers.forEachIndexed { i, h ->
            if (i == dateIdx || i == timeIdx) return@forEachIndexed
            var target = rules.firstOrNull { it.first.containsMatchIn(low[i]) }?.second?.ifEmpty { null } ?: Catalog.custom.firstOrNull { it.name.lowercase() in low[i] }?.id ?: return@forEachIndexed
            if (target == T.LPA_NMOL && "mg" in low[i]) target = T.LPA_MG
            if (!used.add(target)) return@forEachIndexed
            val units = Catalog.get(split(target).first)?.units.orEmpty()
            val u = units.indices.filter { units[it].label.isNotEmpty() && Regex("(^|[^a-zµ])" + Regex.escape(units[it].label.lowercase()) + "([^a-z]|$)").containsMatchIn(low[i]) }.maxByOrNull { units[it].label.length } ?: 0
            maps += ColMap(h, target, u)
        }
        // Puls ohne Blutdruckspalten ergibt keinen Eintrag.
        if ("PRESS.1" !in used) maps.removeAll { it.target.startsWith("PRESS.") }
        return ImportProfile(name, t.headers[dateIdx], t.headers.getOrNull(timeIdx), DateGuess.order(t.rows.map { it.cell(dateIdx) }), maps)
    }

    private fun key(e: Entry) = "${e.attrs["result"]}|${e.type}|${e.at}|${e.v1?.let { Math.round(it * 100) }}|${e.v2?.let { Math.round(it * 100) }}|${e.v3?.let { Math.round(it * 100) }}"

    fun run(t: Table, p: ImportProfile, existing: List<Entry> = emptyList()): ImportResult {
        val idx = t.headers.withIndex().associate { it.value to it.index }
        val di = idx[p.dateColumn] ?: throw IllegalArgumentException("Die Datumsspalte „${p.dateColumn}“ fehlt in der Datei.")
        val ti = p.timeColumn?.let { idx[it] ?: throw IllegalArgumentException("Die Zeitspalte „$it“ fehlt in der Datei.") }
        val order = if (p.order == DateGuess.AUTO) DateGuess.order(t.rows.map { it.cell(di) }) else p.order
        val seen = existing.filterNot { it.calculated }.mapTo(HashSet()) { key(it) }
        val out = ArrayList<Entry>(); val err = ArrayList<String>(); var dup = 0
        val text = textTargets.map { it.first }.toSet()
        t.rows.forEachIndexed { r, row ->
            val line = "Zeile ${t.firstLine + r}"
            var at: LocalDateTime = DateGuess.parse(row.cell(di), order) ?: run { err += "$line: Datum „${row.cell(di).take(30)}“ nicht lesbar"; return@forEachIndexed }
            if (ti != null) DateGuess.time(row.cell(ti))?.let { at = at.toLocalDate().atTime(it) }
            at = at.withSecond(0).withNano(0)
            var note = ""; var source = ""; val attrs = LinkedHashMap<String, String>()
            val findings = mutableMapOf<String,String>()
            val vals = LinkedHashMap<String, Array<Double?>>()
            for (m in p.maps) {
                val i = idx[m.column] ?: continue; val c = row.cell(i); if (c.isEmpty()) continue
                when (m.target) {
                    NOTE -> note = listOf(note, c).filter { it.isNotEmpty() }.joinToString("; "); SOURCE -> source = c; FLAG -> attrs["flag"] = c; ACTIVITY -> attrs["act"] = c
                    in text -> {}
                    else -> {
                        val (id, f) = split(m.target); val metric = Catalog.get(id) ?: continue
                        if (metric.kind == Kind.RESULT) { findings[id] = c; vals[id] = arrayOfNulls(3); continue }
                        if (Labs.numeric(metric) && c.trimStart().firstOrNull() in listOf('<','>','≤','≥')) {
                            err += "$line: Messgrenze bitte als Notiz erfassen"; continue
                        }
                        val x = parseNumber(c) ?: parseNumber(Regex("-?\\d+([.,]\\d+)?").find(c)?.value)
                        if (x == null) { err += "$line: „${c.take(20)}“ in „${m.column}“ ist keine Zahl"; continue }
                        val b = metric.unit(m.unit).toBase(x)
                        if (b < metric.min || b > metric.max) { err += "$line: ${fmtShort(x)} in „${m.column}“ liegt außerhalb des möglichen Bereichs"; continue }
                        vals.getOrPut(id) { arrayOfNulls(3) }[f - 1] = b
                    }
                }
            }
            for ((id, v) in vals) {
                val press = Catalog.get(id)?.kind == Kind.PRESSURE
                if (press && (v[0] == null || v[1] == null)) { err += "$line: Blutdruck unvollständig"; continue }
                if (press && v[1]!! >= v[0]!!) { err += "$line: diastolischer Wert ist nicht kleiner als der systolische"; continue }
                val e = Entry(type = id, at = at, v1 = v[0], v2 = v[1], v3 = v[2], note = note, attrs = if (id in findings) attrs + ("result" to findings.getValue(id)) else if (press) attrs + ("cond" to "AUTO") else attrs.toMap(), source = source.ifEmpty { "Import: ${p.name}" })
                if (seen.add(key(e))) out += e else dup++
            }
        }
        return ImportResult(out, err, dup, t.rows.size)
    }

    /** Tage, deren Durchschnitte nach einem Import neu berechnet werden müssen. */
    fun affectedDays(e: List<Entry>, r: BpRules): Set<LocalDate> = e.filter { it.type == T.PRESS }.mapTo(HashSet()) { r.bucket(it.at) }
}
