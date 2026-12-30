package io.github.mr3sepz.gesundheit.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import io.github.mr3sepz.gesundheit.core.*
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.Executors
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

private class Db(c: Context) : SQLiteOpenHelper(c, "gesundheit.db", null, 1) {
    override fun onCreate(d: SQLiteDatabase) {
        d.execSQL("CREATE TABLE entry (id INTEGER PRIMARY KEY AUTOINCREMENT, type TEXT NOT NULL, at TEXT NOT NULL, v1 REAL, v2 REAL, v3 REAL, note TEXT NOT NULL DEFAULT '', attrs TEXT NOT NULL DEFAULT '{}', source TEXT NOT NULL DEFAULT '')")
        d.execSQL("CREATE INDEX entry_at ON entry(at)")
        d.execSQL("CREATE TABLE plan (id INTEGER PRIMARY KEY AUTOINCREMENT, json TEXT NOT NULL)")
        d.execSQL("CREATE TABLE kv (k TEXT PRIMARY KEY, v TEXT NOT NULL)")
    }
    override fun onUpgrade(d: SQLiteDatabase, o: Int, n: Int) {}
}

/** entries ist immer absteigend nach Zeit sortiert. */
data class AppState(val entries: List<Entry> = emptyList(), val plans: List<MedPlan> = emptyList(), val config: Config = Config(), val loaded: Boolean = false, val error: String? = null)

/** Einzige Stelle, die Daten liest und schreibt. Alle Änderungen laufen nacheinander auf einem Hintergrund-Thread. */
object Store {
    private lateinit var app: Context
    private lateinit var db: Db
    private val io = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    val scope = CoroutineScope(SupervisorJob() + io)
    private val flow = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = flow
    private val order = compareByDescending<Entry> { it.at }.thenByDescending { it.id }

    fun init(c: Context) { app = c.applicationContext; db = Db(app); scope.launch { load() } }
    suspend fun ready(): AppState { withContext(io) { if (!flow.value.loaded) load() }; return flow.value }

    private fun load() {
        try {
            val d = db.writableDatabase; val e = ArrayList<Entry>()
            d.rawQuery("SELECT id,type,at,v1,v2,v3,note,attrs,source FROM entry", null).use { c ->
                fun dbl(i: Int) = if (c.isNull(i)) null else c.getDouble(i)
                while (c.moveToNext()) e += Entry(c.getLong(0), c.getString(1), LocalDateTime.parse(c.getString(2)), dbl(3), dbl(4), dbl(5), c.getString(6), attrs(c.getString(7)), c.getString(8)) }
            val p = ArrayList<MedPlan>()
            d.rawQuery("SELECT id,json FROM plan", null).use { c -> while (c.moveToNext()) p += MedPlan.fromJson(Json.obj(c.getString(1))).copy(id = c.getLong(0)) }
            val cfg = d.rawQuery("SELECT v FROM kv WHERE k='config'", null).use { c -> if (c.moveToFirst()) Config.fromJson(Json.obj(c.getString(0))) else Config() }
            Catalog.custom = cfg.customs
            val migrated=d.rawQuery("SELECT 1 FROM kv WHERE k='sleep190'",null).use { it.moveToFirst() }
            val loaded=if(migrated) e else {
                d.beginTransaction()
                try {
                    val added=Sleep.missing(e,e,cfg.rules).map { it.copy(id=d.insertOrThrow("entry",null,values(it))) }
                    val result=recompute(d,e+added,cfg.rules,null)
                    d.execSQL("INSERT INTO kv(k,v) VALUES('sleep190','1')")
                    d.setTransactionSuccessful()
                    result
                } finally { d.endTransaction() }
            }
            flow.value = AppState(loaded.map { Labs.withHoloReference(it,cfg.labDefaults,cfg.person) }.sortedWith(order), p, cfg, true)
            fillSchedule()
        } catch (x: Exception) { flow.value = AppState(loaded = true, error = "Die Daten konnten nicht gelesen werden: ${x.message}") }
    }
    private fun attrs(s: String): Map<String, String> = if (s == "{}") emptyMap() else Json.obj(s).mapValues { it.value.toString() }

    private fun values(e: Entry) = ContentValues().apply { put("type", e.type); put("at", e.at.toString()); put("v1", e.v1); put("v2", e.v2); put("v3", e.v3); put("note", e.note); put("attrs", Json.write(e.attrs)); put("source", e.source) }

    /** Schreibt in einer Transaktion und veröffentlicht danach den neuen Stand. */
    private fun write(save: List<Entry>, delete: Set<Long>, recalc: Boolean = true): List<Entry> {
        val cur = flow.value; val byId = cur.entries.associateBy { it.id }; val r = cur.config.rules
        val touched=(save + save.mapNotNull { byId[it.id] } + delete.mapNotNull { byId[it] })
            .filter { it.type in T.PRESSURES || it.type==T.SLEEP }
        val days=touched.flatMap { e ->
            val day=e.at.toLocalDate()
            listOf(day.minusDays(1),day,day.plusDays(1))
        }.toSet()
        val sleepRows=save.filter { it.type==T.SLEEP }
        if(sleepRows.isNotEmpty()) {
            val current=Sleep.index(cur.entries)
            require(Sleep.index(sleepRows).size==sleepRows.size && sleepRows.all { row ->
                val prior=current[row.at.toLocalDate()]
                if(row.id==0L) prior==null else prior?.id==row.id
            }) { "Die Schlafzeit wurde zwischenzeitlich geändert. Bitte öffne den Eintrag erneut." }
        }
        val extras=if(touched.isEmpty()) emptyList() else Sleep.missing(save,cur.entries+save,r)
        val d = db.writableDatabase; val saved = ArrayList<Entry>(); var next: List<Entry> = cur.entries
        d.beginTransaction()
        try {
            delete.forEach { d.delete("entry", "id=?", arrayOf(it.toString())) }
            (save+extras).forEach { raw -> val e = if (raw.id == 0L) Labs.snapshot(raw,cur.config.labDefaults,cur.config.person) else raw; if (e.id == 0L) saved += e.copy(id = d.insertOrThrow("entry", null, values(e))) else { d.update("entry", values(e), "id=?", arrayOf(e.id.toString())); saved += e } }
            val gone = delete + saved.map { it.id }
            next = next.filter { it.id !in gone } + saved
            val sleepDays=(saved+delete.mapNotNull { byId[it] }).filter { it.type==T.SLEEP }.map { it.at.toLocalDate() }.toSet()
            if(sleepDays.isNotEmpty()) {
                val index=Sleep.index(next)
                next=next.map { e ->
                    val date=e.at.toLocalDate()
                    if(e.type!=T.WEAR || date !in sleepDays) e else {
                        val updated=WearO2.reassess(e,index[date] ?: Sleep.preset(date,r))
                        if(updated!=e) d.update("entry",values(updated),"id=?",arrayOf(e.id.toString()))
                        updated
                    }
                }
            }
            if (recalc && days.isNotEmpty()) next = recompute(d, next, r, days)
            d.setTransactionSuccessful()
        } finally { d.endTransaction() }
        flow.value = flow.value.copy(entries = next.sortedWith(order))
        return saved
    }
    private fun recompute(d: SQLiteDatabase, all: List<Entry>, r: BpRules, days: Set<LocalDate>?): List<Entry> {
        val (old, keep) = all.partition { it.calculated && it.type in T.PRESSURES && (days == null || Pressure.avgDay(it) in days) }
        old.forEach { d.delete("entry", "id=?", arrayOf(it.id.toString())) }
        return keep + Pressure.averages(keep, r, days).map { it.copy(id = d.insertOrThrow("entry", null, values(it))) }
    }

    fun save(vararg e: Entry, delete: Set<Long> = emptySet()) = launch { write(e.toList(), delete); Reminders.schedule(app) }
    fun delete(ids: Set<Long>) = launch { write(emptyList(), ids); Reminders.schedule(app) }
    suspend fun importWear(nights:List<Entry>,bounds:Map<LocalDate,Pair<LocalDateTime,LocalDateTime>>,replace:Boolean,alarm:Int?=null,overrideAlarm:Boolean=false) = withContext(io) {
        val state=flow.value
        val known=Sleep.index(state.entries)
        require(replace || state.entries.none { e -> e.type==T.WEAR && nights.any { it.at==e.at } })
        val existing=state.entries.filter { it.type==T.WEAR }.associateBy { it.at }
        val windows=nights.mapNotNull { item ->
            val day=item.at.toLocalDate()
            val old=known[day]
            val (first,last)=bounds.getValue(day)
            val actual=Sleep.recorded(first,last,state.config.rules,old)?.takeIf { it.at.toLocalDate()==day }
            Oxygen.attach(item,actual ?: old ?: Sleep.preset(day,state.config.rules)).takeIf { it!=old }
        }
        val index=known+Sleep.index(windows)
        // v3 is reserved for the device alarm on WEAR only. Null = unknown, zero = disabled.
        val ready=nights.map {
            val old=existing[it.at]
            WearO2.prepare(it,index.getValue(it.at.toLocalDate()),old).copy(
                v3=if(old!=null && !overrideAlarm) old.v3 else alarm?.toDouble())
        }
        val changes=WearO2.changes(ready,state.entries,true)
        if(changes.isNotEmpty() || windows.isNotEmpty()) write(changes+windows,emptySet())
        configNow { it.copy(lastAlarm=alarm) }
        nights.size
    }
    fun setAlarm(id:Long,value:Int?)=launch {
        flow.value.entries.firstOrNull { it.id==id && it.type==T.WEAR }?.let {
            write(listOf(it.copy(v3=value?.toDouble())),emptySet(),false)
        }
    }
    fun rateEvent(id:Long,key:String,choice:WearO2.Grade?)=launch {
        val state=flow.value
        val night=state.entries.firstOrNull { it.id==id && it.type==T.WEAR } ?: return@launch
        val date=night.at.toLocalDate()
        val sleep=Sleep.index(state.entries)[date] ?: Sleep.preset(date,state.config.rules)
        write(listOf(WearO2.reassess(night,sleep,key,choice)),emptySet())
    }

    suspend fun reassessWear()=withContext(io) {
        val state=flow.value
        val index=Sleep.index(state.entries)
        val nights=state.entries.filter { it.type==T.WEAR && it.attrs.values.any(WearO2::modern) }
        val changes=nights.mapNotNull { night ->
            val day=night.at.toLocalDate()
            WearO2.reassess(night,index[day] ?: Sleep.preset(day,state.config.rules)).takeIf { it!=night }
        }
        if(changes.isNotEmpty()) write(changes,emptySet())

        nights.size
    }
    fun removeEvent(id:Long,key:String)=launch {
        val night=flow.value.entries.firstOrNull { it.id==id && it.type==T.WEAR } ?: return@launch
        write(listOf(WearO2.remove(night,key)),emptySet())
    }
    suspend fun importAll(l: List<Entry>) = withContext(io) { write(l, emptySet()) }

    private fun launch(f: suspend () -> Unit) = scope.launch { try { f() } catch (x: Exception) { flow.value = flow.value.copy(error = "Speichern fehlgeschlagen: ${x.message}") } }
    fun clearError() { flow.value = flow.value.copy(error = null) }

    private fun putConfig(c: Config) {
        db.writableDatabase.insertWithOnConflict("kv", null, ContentValues().apply { put("k", "config"); put("v", Json.write(c.toJson())) }, SQLiteDatabase.CONFLICT_REPLACE)
        Catalog.custom = c.customs; flow.value = flow.value.copy(config = c)
    }
    fun config(f: (Config) -> Config) = launch { configNow(f) }
    suspend fun configNow(f: (Config) -> Config) = withContext(io) {
        val old = flow.value.config; val c = f(old); putConfig(c)
        if (c.hours != old.hours) {
            flow.value.plans.filter { it.scheme.isNotEmpty() }.forEach { p ->
                val updated = Med.withTimes(p,c.hours).copy(skipThrough=LocalDateTime.now())
                putPlan(updated)
                val future = flow.value.entries.filter { it.pending && it.attrs["plan"] == p.id.toString() && it.at > LocalDateTime.now() }
                write(emptyList(), future.mapTo(HashSet()) { it.id })
            }
            fillSchedule()
            Reminders.schedule(app)
        }
        if (c.rules != old.rules) {
            val adjusted=flow.value.entries.filter { it.type==T.SLEEP && it.source==Sleep.WEAR }
                .mapNotNull { e -> Sleep.adjust(e,c.rules).takeIf { it!=e } }
            if(adjusted.isNotEmpty()) write(adjusted,emptySet(),false)
            recalcAll()
        }
        if (c.remind != old.remind || c.remindVac != old.remindVac || c.recheckMin != old.recheckMin || c.repeatMin != old.repeatMin || c.daysBack != old.daysBack) { fillSchedule(); Reminders.schedule(app) }
    }
    private fun recalcAll() {
        val d = db.writableDatabase; var next: List<Entry> = emptyList(); d.beginTransaction()
        try { next = recompute(d, flow.value.entries, flow.value.config.rules, null); d.setTransactionSuccessful() } finally { d.endTransaction() }
        flow.value = flow.value.copy(entries = next.sortedWith(order))
    }

    // Medikamente
    fun savePlan(p: MedPlan, previous: MedPlan? = null) = launch {
        val before = flow.value
        val d = db.writableDatabase
        d.beginTransaction()
        try {
            previous?.let { replan(putPlan(it)) }
            replan(putPlan(p))
            d.setTransactionSuccessful()
        } catch (x: Exception) { flow.value = before; throw x }
        finally { d.endTransaction(); Reminders.schedule(app) }
    }
    private fun putPlan(p: MedPlan): Long {
        val v = ContentValues().apply { put("json", Json.write(p.toJson())) }; val d = db.writableDatabase
        val id = if (p.id == 0L) d.insertOrThrow("plan", null, v) else { d.update("plan", v, "id=?", arrayOf(p.id.toString())); p.id }
        flow.value = flow.value.copy(plans = flow.value.plans.filter { it.id != id } + p.copy(id = id)); return id
    }
    fun deletePlan(id: Long) = launch { db.writableDatabase.delete("plan", "id=?", arrayOf(id.toString())); flow.value = flow.value.copy(plans = flow.value.plans.filter { it.id != id }); replan(id) }
    private fun replan(id: Long) { write(emptyList(), flow.value.entries.filter { it.pending && it.attrs["plan"] == id.toString() }.mapTo(HashSet()) { it.id }); fillSchedule(); Reminders.schedule(app) }
    fun fillSchedule() { val s = flow.value; val m = Med.missing(s.plans, s.entries, LocalDateTime.now(), s.config.daysBack); if (m.isNotEmpty()) write(m, emptySet()) }
    fun refreshSchedule() = launch { if (flow.value.loaded) fillSchedule() }
    suspend fun daily() = withContext(io) { fillSchedule() }
    suspend fun setStatus(id: Long, status: String) = withContext(io) { flow.value.entries.firstOrNull { it.id == id && it.pending }?.let { write(listOf(it.copy(attrs = it.attrs + ("status" to status))), emptySet()) } }

    /** Ersetzt alles durch den Inhalt einer Sicherung. Bei einem Fehler bleibt der alte Stand erhalten. */
    suspend fun replaceAll(entries: List<Entry>, plans: List<MedPlan>, c: Config) = withContext(io) {
        val d = db.writableDatabase; d.beginTransaction()
        try {
            d.delete("entry", null, null); d.delete("plan", null, null); d.delete("kv", null, null)
            entries.forEach { e -> d.insertOrThrow("entry", null, values(e)) }
            plans.forEach { p -> d.insertOrThrow("plan", null, ContentValues().apply { put("id", p.id); put("json", Json.write(p.toJson())) }) }
            d.insertOrThrow("kv", null, ContentValues().apply { put("k", "config"); put("v", Json.write(c.toJson())) })
            d.setTransactionSuccessful()
        } finally { d.endTransaction() }
        load(); Reminders.schedule(app)
    }
    suspend fun addPlans(l: List<MedPlan>): Map<Long, Long> = withContext(io) {
        val map = HashMap<Long, Long>(); val d = db.writableDatabase; val added = ArrayList<MedPlan>()
        l.forEach { p -> val id = d.insertOrThrow("plan", null, ContentValues().apply { put("json", Json.write(p.toJson())) }); map[p.id] = id; added += p.copy(id = id) }
        flow.value = flow.value.copy(plans = flow.value.plans + added); map
    }
}
