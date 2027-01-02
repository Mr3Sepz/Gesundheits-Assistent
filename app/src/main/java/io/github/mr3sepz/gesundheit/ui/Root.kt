@file:OptIn(ExperimentalMaterial3Api::class)
package io.github.mr3sepz.gesundheit.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.data.*
import java.time.LocalDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Unterseiten, die über den vier Hauptbereichen liegen. */
sealed interface Screen {
    data object New : Screen; data class Edit(val type: String, val entry: Entry? = null) : Screen; data class Panel(val cat: Cat, val at: LocalDateTime? = null) : Screen
    data object Plans : Screen; data object Vaccines : Screen; data class Shot(val entry: Entry? = null) : Screen; data class Plan(val plan: MedPlan?) : Screen
    data object Risk : Screen
    data object Settings : Screen; data object PersonData : Screen; data object Targets : Screen; data object Compare : Screen
    data object Data : Screen; data object Import : Screen; data object Customs : Screen; data object Help : Screen; data object About : Screen; data class Message(val m: Msg) : Screen
}
class Nav {
    var pastSearch by mutableStateOf(false)
    var pastQuery by mutableStateOf("")
    var planSearch by mutableStateOf(false)
    var planQuery by mutableStateOf("")
    val stack = mutableStateListOf<Screen>(); var tab by mutableIntStateOf(0); var filter by mutableStateOf(DiaryFilter())
    fun go(s: Screen) { stack.add(s) }; fun back() { stack.removeLastOrNull2() }
    private fun <T> MutableList<T>.removeLastOrNull2() { if (isNotEmpty()) removeAt(size - 1) }
    fun edit(e: Entry) { val c = Catalog.get(e.type)?.cat; go(if (e.type == T.VACCINE) Screen.Shot(e) else if ((c == Cat.LIPID || c == Cat.VITAMIN || c == Cat.LIVER)) Screen.Panel(c, e.at) else Screen.Edit(e.type, e)) } }
/** Von einer anderen App geteilte Datei, die noch auf den Import wartet. */
object Shared { var uri by mutableStateOf<android.net.Uri?>(null) }
val LocalNav = staticCompositionLocalOf { Nav() }

@Composable
fun rememberNow(): LocalDateTime { var n by remember { mutableStateOf(LocalDateTime.now()) }; LaunchedEffect(Unit) { while (true) { delay(60_000 - System.currentTimeMillis() % 60_000); n = LocalDateTime.now() } }; return n }

@Composable
fun Root(s: AppState) {
    val nav = remember { Nav() }
    val clock = rememberNow()
    val risk = remember(s.entries,s.plans,s.config.person,s.config.risk,s.config.rules,clock) {
        Cardio(s.entries,s.config.person,s.config.risk,clock,s.plans,s.config.rules)
    }
    if(s.loaded && s.error==null) ObserveRisk(risk)
    CompositionLocalProvider(LocalNav provides nav, LocalRisk provides risk) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (!s.loaded) { Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }; return@Surface }
            if (!s.config.welcomed && s.error == null) { Welcome(s); return@Surface }
            BackHandler(nav.stack.isNotEmpty() || nav.tab != 0) { if (nav.stack.isNotEmpty()) nav.back() else nav.tab = 0 }
            LaunchedEffect(Shared.uri) { if (Shared.uri != null && nav.stack.lastOrNull() != Screen.Import) nav.go(Screen.Import) }
            val top = nav.stack.lastOrNull()
            if (top == null) Main(s, nav) else key(nav.stack.size, top) { when (top) {
                Screen.New -> NewEntry(s); is Screen.Edit -> EntryForm(s, top.type, top.entry); is Screen.Panel -> PanelForm(s, top.cat, top.at)
                Screen.Plans -> PlansPage(s); Screen.Vaccines -> VaccinesPage(s); is Screen.Shot -> ShotForm(s, top.entry); is Screen.Plan -> PlanForm(s, top.plan); Screen.Settings -> SettingsPage(s); Screen.PersonData -> PersonPage(s); Screen.Targets -> TargetsPage(s)
                Screen.Risk -> RiskPage(s); Screen.Compare -> ComparePage(s); Screen.Data -> DataPage(s); Screen.Import -> ImportPage(s); Screen.Customs -> CustomsPage(s); Screen.Help -> HelpPage(); Screen.About -> AboutPage(); is Screen.Message -> MessagePage(top.m) } }
            s.error?.let { AlertDialog({ Store.clearError() }, { TextButton({ Store.clearError() }) { Text("OK") } }, title = { Text("Fehler") }, text = { Text(it) }) }
        }
    }
}

@Composable
private fun Welcome(s: AppState) {
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { Store.config { it.copy(welcomed = true) } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).systemBarsPadding().padding(24.dp).widthIn(max = 600.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Gesundheits-Assistent", style = MaterialTheme.typography.headlineMedium)
        Text("Dein Tagebuch für Blutdruck, Laborwerte, Medikamente und mehr.")
        Panel("Alles bleibt auf diesem Gerät") { Text("Die App hat keinen Internetzugriff. Sie kann deine Werte nicht verschicken. Sichere sie deshalb selbst – im Menü unter „Daten“ geht das auch automatisch.") }
        Panel("Kein Ersatz für ärztlichen Rat") { Text("Einordnungen und Meldungen beruhen auf allgemeinen Grenzwerten. Ändere wegen der App keine Behandlung. Bei Beschwerden wie Brustschmerz, Lähmung oder Atemnot ruf die 112.") }
        Btn("Los geht’s", { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else Store.config { it.copy(welcomed = true) } }, Modifier.fillMaxWidth(), primary = true)
        Small("Danach fragt Android, ob die App an Medikamente erinnern darf.")
    }
}

private data class Tab(val title: String, val icon: androidx.compose.ui.graphics.vector.ImageVector)

@Composable
private fun Main(s: AppState, nav: Nav) {
    val now = rememberNow(); val snap = remember(s.entries, s.config.person, now) { Snapshot(s.entries, now, s.config.person) }
    val risk = LocalRisk.current
    val msgs = remember(snap,risk) { Messages.evaluate(snap) + risk.alerts() }
    LaunchedEffect(msgs) { val gone = s.config.doneMsgs - msgs.map { it.code }.toSet(); if (gone.isNotEmpty()) Store.config { it.copy(doneMsgs = it.doneMsgs - gone) } }
    val visible = msgs.filter { visible(it, s.config, now) }
    val tabs = listOf(Tab("Übersicht", Icons.Default.Favorite), Tab("Tagebuch", Icons.AutoMirrored.Filled.MenuBook), Tab("Auswertung", Icons.AutoMirrored.Filled.ShowChart), Tab("Meldungen", Icons.Default.Notifications))
    val drawer = rememberDrawerState(DrawerValue.Closed); val scope = rememberCoroutineScope()
    BackHandler(drawer.isOpen) { scope.launch { drawer.close() } }
    ModalNavigationDrawer(drawerState = drawer, drawerContent = { ModalDrawerSheet(drawerShape = if (LocalLook.current == Look.MATERIAL) DrawerDefaults.shape else MaterialTheme.shapes.large) { Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
        Text("Gesundheits-Assistent", Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
        val items = listOf(Triple("Neuer Eintrag", Icons.Default.Add, Screen.New), Triple("Medikamentenplan", Icons.Default.Medication, Screen.Plans), Triple("Impfungen", Icons.Default.Vaccines, Screen.Vaccines), Triple("Zeiträume vergleichen", Icons.Default.Compare, Screen.Compare), Triple("Ziele", Icons.Default.Flag, Screen.Targets),
            Triple("Daten: Sicherung, Import, Export", Icons.Default.Save, Screen.Data), Triple("Basisdaten zur Person", Icons.Default.Person, Screen.PersonData), Triple("Eigene Felder", Icons.Default.Tune, Screen.Customs), Triple("Einstellungen", Icons.Default.Settings, Screen.Settings),
            Triple("Anleitung", Icons.AutoMirrored.Filled.HelpOutline, Screen.Help), Triple("Über die App", Icons.Default.Info, Screen.About))
        items.forEach { (t, i, x) -> NavigationDrawerItem({ Text(t) }, false, { scope.launch { drawer.close() }; nav.go(x) }, icon = { Icon(i, null) }, shape = if (LocalLook.current == Look.MATERIAL) CircleShapeOr else MaterialTheme.shapes.small) } } } }) {
        Column(Modifier.fillMaxSize()) {
            TitleBar(tabs[nav.tab].title, onMenu = { scope.launch { drawer.open() } }) { if(nav.tab==0) OverviewExport(s,now.toLocalDate(),risk.range) }
            Box(Modifier.weight(1f)) {
                when (nav.tab) { 0 -> HomeTab(s, snap, visible.count { it.level > 0 }); 1 -> DiaryTab(s, now); 2 -> AnalyseTab(s, now); else -> MessagesTab(s, msgs, now) }
                if (nav.tab == 0 || nav.tab == 1) Box(Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
                    if (LocalLook.current == Look.MATERIAL) ExtendedFloatingActionButton(onClick = { nav.go(Screen.New) }, icon = { Icon(Icons.Default.Add, "Neuer Eintrag") }, text = { Text("Neuer Eintrag") }) else Btn("Neuer Eintrag", { nav.go(Screen.New) }, primary = true, icon = Icons.Default.Add) }
            }
            if (LocalLook.current == Look.CLASSIC) Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).bevel().navigationBarsPadding().padding(4.dp)) {
                tabs.forEachIndexed { i, t -> Column(Modifier.weight(1f).height(56.dp).background(Color(0xFFC0C0C0)).bevel(nav.tab == i).clickable { nav.tab = i }.semantics { selected = nav.tab == i; role = Role.Tab }, Arrangement.Center, Alignment.CenterHorizontally) { Icon(t.icon, null, Modifier.size(20.dp)); Text(t.title, style = MaterialTheme.typography.labelMedium, maxLines = 1) } } }
            else NavigationBar { tabs.forEachIndexed { i, t -> NavigationBarItem(nav.tab == i, { nav.tab = i }, icon = {
                val n = if (i == 3) visible.count { it.level > 0 } else 0; if (n > 0) BadgedBox({ Badge { Text("$n") } }) { Icon(t.icon, null) } else Icon(t.icon, null) }, label = { Text(t.title, maxLines = 1) }) } }
        }
    }
}
private val CircleShapeOr = androidx.compose.foundation.shape.CircleShape

fun visible(m: Msg, c: Config, now: LocalDateTime) = m.code !in c.doneMsgs && c.hiddenMsgs[m.code]?.let { LocalDateTime.parse(it) <= now } != false
