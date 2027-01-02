package io.github.mr3sepz.gesundheit.data

import io.github.mr3sepz.gesundheit.core.*
import java.time.LocalDate
import java.time.LocalTime

enum class Look(val title: String) { MATERIAL("Material You"), CLASSIC("Classic (graue Fenster)"), ORIGINAL("Wie die alte App") }

/** Sämtliche Einstellungen; werden als ein JSON-Text gespeichert und mitgesichert. */
data class Config(
    val labels:List<String> = listOf("Blutdruck","Cholesterin","Vitamin B","Vitamin D","Supplemente","Schmerzmittel","Antibiotika"),
    val assigned:Map<String,List<String>> = emptyMap(),
    val pressureLimits:Map<String,String> = emptyMap(),
    val lastAlarm:Int? = null,
    val risk: Map<String,String> = emptyMap(),
    val hours: List<LocalTime> = Med.defaults, val planSort: Int = 5, val activeSort: Int = -1,
    val labDefaults: Map<String,String> = emptyMap(),
    val look: Look = Look.MATERIAL, val dark: Int = 0, val dynamic: Boolean = true,
    val units: Map<String, Int> = emptyMap(), val person: Person = Person(), val rules: BpRules = BpRules(LocalTime.of(7,0),LocalTime.of(23,0)),
    val targets: List<Goal> = emptyList(), val profiles: List<ImportProfile> = emptyList(), val customs: List<Metric> = emptyList(),
    val hiddenMsgs: Map<String, String> = emptyMap(), val doneMsgs: Set<String> = emptySet(),
    val stool: Boolean = false, val remind: Boolean = true, val remindVac: Boolean = true, val recheckMin: Int = 30, val repeatMin: Int = 60, val daysBack: Int = 1,
    val backupFolder: String? = null, val backupEvery: Int = 7, val lastBackup: String? = null, val backupError: String? = null, val welcomed: Boolean = false,
    val folded:Set<String> = emptySet(),
    val hiddenCards:Set<String> = emptySet(),
    val liverCards:Set<String> = Liver.defaults,
) {
    fun unit(id: String) = units[id] ?: 0

    fun toJson(): Map<String, Any?> = mapOf(
        "overviewFolded" to folded.toList(), "overviewHidden" to hiddenCards.toList(),
        "liverCards" to liverCards.toList(),
        "labels" to labels, "assigned" to assigned, "pressureLimits" to pressureLimits, "lastAlarm" to lastAlarm,
        "risk" to risk,
        "hours" to hours.map { it.toString() }, "planSort" to planSort, "activeSort" to activeSort, "labs" to labDefaults,
        "look" to look.name, "dark" to dark, "dynamic" to dynamic, "units" to units,
        "person" to person.run { mapOf("birth" to birth?.toString(), "male" to male, "lowerLimits" to lowerLimits, "diabetes1" to diabetes1, "diabetes2" to diabetes2, "everHighGlucose" to everHighGlucose, "cardio" to cardio,
            "kidney" to kidney, "organ" to organ, "bpTreatment" to bpTreatment, "lipidTreatment" to lipidTreatment, "arrhythmia" to arrhythmia, "atrialFib" to atrialFib, "famCardio" to famCardio,
            "famDiabClose" to famDiabClose, "famDiabFar" to famDiabFar, "vegetables" to vegetables, "activeWork" to activeWork) },
        "rules" to mapOf("day" to rules.dayStart.toString(), "night" to rules.nightStart.toString(), "skipFlagged" to rules.skipFlagged, "weighted" to rules.weighted24h,"delay" to rules.delay,"early" to rules.early),
        "targets" to targets.map { it.toJson() }, "profiles" to profiles.map { it.toJson() }, "customs" to customs.map { Catalog.customToJson(it) },
        "hidden" to hiddenMsgs, "done" to doneMsgs.toList(), "stool" to stool, "remind" to remind, "remindVac" to remindVac, "recheck" to recheckMin, "repeat" to repeatMin, "daysBack" to daysBack,
        "backupFolder" to backupFolder, "backupEvery" to backupEvery, "lastBackup" to lastBackup, "backupError" to backupError, "welcomed" to welcomed)

    companion object {
        @Suppress("UNCHECKED_CAST")
        fun fromJson(j: Map<String, Any?>): Config {
            val d = Config()
            fun b(k: String, x: Boolean, m: Map<String, Any?> = j) = m[k] as? Boolean ?: x
            fun i(k: String, x: Int) = (j[k] as? Double)?.toInt() ?: x
            fun map(k: String) = j[k] as? Map<String, Any?> ?: emptyMap()
            fun list(k: String) = j[k] as? List<Map<String, Any?>> ?: emptyList()
            val p = map("person"); val r = map("rules")
            return Config(
                folded=(j["overviewFolded"] as? List<String>)?.toSet().orEmpty(),
                hiddenCards=(j["overviewHidden"] as? List<String>)?.toSet().orEmpty(),
                liverCards=(j["liverCards"] as? List<String>)?.toSet() ?: d.liverCards,
                labels=(j["labels"] as? List<String>) ?: d.labels,
                assigned=map("assigned").mapValues { (it.value as? List<String>).orEmpty() },
                pressureLimits=map("pressureLimits").mapValues { it.value.toString() },
                lastAlarm=(j["lastAlarm"] as? Number)?.toInt(),
                risk = map("risk").mapValues { it.value.toString() },
                hours = (j["hours"] as? List<String>)?.map { LocalTime.parse(it) }?.takeIf { it.size == 4 } ?: Med.defaults,
                planSort = i("planSort",5), activeSort = i("activeSort",-1), labDefaults = map("labs").mapValues { it.value.toString() },
                look = Look.entries.firstOrNull { it.name == j["look"] } ?: d.look, dark = i("dark", 0), dynamic = b("dynamic", true),
                units = map("units").mapValues { (it.value as Double).toInt() },
                person = Person((p["birth"] as? String)?.let { LocalDate.parse(it) }, b("male", true, p), b("lowerLimits", false, p), b("diabetes1", false, p), b("diabetes2", false, p), b("everHighGlucose", false, p), b("cardio", false, p),
                    b("kidney", false, p), b("organ", false, p), b("bpTreatment", false, p), b("lipidTreatment", false, p), b("arrhythmia", false, p), b("atrialFib", false, p), b("famCardio", false, p),
                    b("famDiabClose", false, p), b("famDiabFar", false, p), b("vegetables", false, p), b("activeWork", false, p)),
                rules = BpRules((r["day"] as? String)?.let { LocalTime.parse(it) } ?: d.rules.dayStart, (r["night"] as? String)?.let { LocalTime.parse(it) } ?: d.rules.nightStart, b("skipFlagged", false, r), b("weighted", false, r),(r["delay"] as? Number)?.toInt() ?: 10,(r["early"] as? Number)?.toInt() ?: 5),
                targets = list("targets").map { Goal.fromJson(it) }, profiles = list("profiles").map { ImportProfile.fromJson(it) }, customs = list("customs").map { Catalog.customFromJson(it) },
                hiddenMsgs = map("hidden").mapValues { it.value as String }, doneMsgs = (j["done"] as? List<String>).orEmpty().toSet(),
                stool = b("stool", false), remind = b("remind", true), remindVac = b("remindVac", true), recheckMin = i("recheck", 30), repeatMin = i("repeat", 60), daysBack = i("daysBack", 1),
                backupFolder = j["backupFolder"] as? String, backupEvery = i("backupEvery", 7), lastBackup = j["lastBackup"] as? String, backupError = j["backupError"] as? String, welcomed = b("welcomed", false))
        }
    }
}
