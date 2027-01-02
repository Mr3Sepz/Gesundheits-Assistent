package io.github.mr3sepz.gesundheit

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import io.github.mr3sepz.gesundheit.data.Config
import io.github.mr3sepz.gesundheit.ui.*
import java.time.LocalDateTime
import io.github.mr3sepz.gesundheit.core.*
import androidx.compose.ui.semantics.SemanticsProperties
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Bedient das Diagramm mit echten Fingergesten. Alle Werte sind erfunden. */
class ChartGestureTest {
    @get:Rule val rule = createComposeRule()

    @Test fun toggleGroup() {
        val state=androidx.compose.runtime.mutableStateOf(Config())
        rule.setContent { AppTheme(state.value) {
            FoldPanel("Blutdruck",state.value,save={ f -> state.value=f(state.value) }) {
                androidx.compose.material3.Text("Inhalt")
            }
        } }
        rule.onNodeWithText("Inhalt").assertExists()
        rule.onNodeWithText("Blutdruck").performClick()
        rule.onNodeWithText("Inhalt").assertDoesNotExist()
        rule.onNodeWithText("Blutdruck").performClick()
        rule.onNodeWithText("Inhalt").assertExists()
    }
    @Test fun profileGate() {
        val cfg=Config(person=Person(male=false))
        rule.setContent { AppTheme(cfg) {
            Column { GgtButton(io.github.mr3sepz.gesundheit.data.AppState(config=cfg),LocalDateTime.of(2040,4,1,7,0)) }
        } }
        rule.onNodeWithText("GGT-Prognose",substring=true).assertIsNotEnabled()
    }
    @Test fun modelWithResult() {
        val now=LocalDateTime.of(2040,4,1,16,0)
        val lab=Entry(type="GGT",at=now.minusMonths(5),v1=79.0,
            attrs=mapOf("ref" to LabRange("Labor",10.0,60.0).encode()))
        val state=io.github.mr3sepz.gesundheit.data.AppState(entries=listOf(lab,Entry(type=T.ALCOHOL,at=now.minusDays(1),v1=25.0)),config=Config(person=Person(male=true)))
        rule.setContent { AppTheme(state.config) { Column { GgtButton(state,now) } } }
        rule.onNodeWithText("GGT-Prognose",substring=true).performClick()
        rule.onNodeWithText("Farbband · schwache",substring=true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("liegt vor dem Rückblick",substring=true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Planbeginn bis Tag 7 · GGT simuliert (U/l)").performScrollTo().assertIsDisplayed()
    }
    @Test fun ggtRange() {
        val cfg=Config(person=Person(male=true))
        rule.setContent { AppTheme(cfg) {
            Column { GgtButton(io.github.mr3sepz.gesundheit.data.AppState(config=cfg),LocalDateTime.of(2040,1,3,7,0)) }
        } }
        rule.onNodeWithText("GGT-Prognose",substring=true).performClick()
        rule.onNodeWithText("7 Tage").performScrollTo().performClick()
        rule.onNodeWithText("Rückschau ab",substring=true).performScrollTo().performClick()
        rule.onNodeWithText("Abbrechen").performClick()
        rule.onNodeWithText("7 Tage Rückblick und dein Plan").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("90 Tage").performScrollTo().performClick()
        rule.onNodeWithText("90 Tage Rückblick und dein Plan").performScrollTo().assertIsDisplayed()
    }
    @Test fun modelDialog() {
        val cfg=Config(person=Person(male=true))
        rule.setContent { AppTheme(cfg) {
            Column { GgtButton(io.github.mr3sepz.gesundheit.data.AppState(config=cfg),LocalDateTime.of(2040,4,1,7,0)) }
        } }
        rule.onNodeWithText("GGT-Prognose",substring=true).performClick()
        rule.onNodeWithText("Kein GGT-Befund").assertExists()
        rule.onNodeWithText("Alkohol · g/Tag").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Planbeginn bis Tag 7 · Modellpunkte").performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("GGT-Modell erklären").performClick()
        rule.onNodeWithText("Stranges et al. 2004",substring=true).assertExists()
    }
    @Test fun liverCards() {
        val at=LocalDateTime.of(2040,4,1,7,0)
        val rows=listOf("AST","ALT").map { Entry(type=it,at=at,v1=24.0,attrs=mapOf("ref" to LabRange("Labor",high=40.0).encode())) }
        val state=io.github.mr3sepz.gesundheit.data.AppState(entries=rows,config=Config(liverCards=setOf("DR"),folded=Overview.groups.keys-Overview.LIVER))
        rule.setContent { AppTheme(state.config) {
            Column(androidx.compose.ui.Modifier.verticalScroll(rememberScrollState())) { OverviewHome(state,at,null) }
        } }
        rule.onNodeWithText("De-Ritis-Quot.").assertExists()
        rule.onNodeWithText("ALT (GPT)").assertDoesNotExist()
        rule.onNodeWithContentDescription("De-Ritis-Quotient erklären").performClick()
        rule.onNodeWithText("69 %",substring=true).assertExists()
    }
    private fun play(count: Int, minutes: Long, trend: Boolean) {
        val t = LocalDateTime.of(2030, 1, 3, 7, 13)
        fun s(n: String, base: Double, h: Boolean) = Series(n, Color.Red, List(count) { t.plusMinutes(it * minutes) to base + it % 17 }, h)
        rule.setContent { AppTheme(Config()) { Column(androidx.compose.ui.Modifier.verticalScroll(rememberScrollState())) { LineChart(listOf(s("a", 120.0, false), s("b", 70.0, true)), listOf(Ref(140.0, "140", Color.Blue)), "mmHg", trend) } } }
        val chart = rule.onNodeWithContentDescription("Diagramm", substring = true)
        fun two(from: Float, to: Float, shift: Float = 0f) { chart.performTouchInput { val m = Offset(width * .55f, height * .5f); pinch(m - Offset(width * from, 0f), m - Offset(width * to - width * shift, 0f), m + Offset(width * from, 0f), m + Offset(width * to + width * shift, 0f)) }; rule.waitForIdle() }
        repeat(6) { two(.3f, .02f) }                 // herauszoomen am vollen Ausschnitt
        repeat(12) { two(.03f, .35f) }               // weit hinein
        repeat(3) { chart.performTouchInput { swipeLeft() }; chart.performTouchInput { swipeRight() } }
        repeat(15) { two(.32f, .05f, .05f) }         // zurück bis zum Anschlag
        chart.performTouchInput { doubleClick() }; chart.performTouchInput { click(center) }
        chart.assertExists()
    }
    @Test fun estimatedB12PointCanBeSelectedWithTrendEnabled() {
        val t = LocalDateTime.of(2040, 5, 1, 0, 0)
        val measured = Series("Gesamt-B12 (gemessen)", Color.Blue,
            listOf(t to 100.0, t.plusDays(2) to 300.0))
        val estimated = Series("Holo-TC × 4 (geschätzt)", Color.Red,
            listOf(t.plusDays(1) to 200.0), style=PlotStyle.POINTS)
        rule.setContent { AppTheme(Config()) {
            LineChart(listOf(measured, estimated), emptyList(), "pmol/l", true, bands=listOf(Band(t,110.0,290.0,"Test")), joinPoints=true)
        } }
        val chart=rule.onNodeWithContentDescription("Diagramm.", substring=true)
        chart.assertExists()
        rule.onNodeWithText("pmol/l – Punkt antippen für Anzeigewert").assertExists()
        chart.performTouchInput { click(Offset(width * .54f, height * .45f)) }
        // detectTapGestures wartet wegen Doppeltipp-Reset zunächst auf einen möglichen zweiten Tipp.
        val detail = "Holo-TC × 4 (geschätzt): 200 pmol/l"
        rule.waitUntil(timeoutMillis=5000) { rule.onAllNodesWithText(detail, substring=true).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(detail, substring=true).assertExists()
        chart.performTouchInput { doubleClick() }
        rule.waitUntil(timeoutMillis=5000) { rule.onAllNodesWithText("pmol/l – Punkt antippen für Anzeigewert").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("pmol/l – Punkt antippen für Anzeigewert").assertExists()
    }

    @Test fun b12LegendExplainsUpperLimit() {
        rule.setContent { AppTheme(Config()) { B12Info() } }
        rule.onNodeWithContentDescription("Vitamin B12 – Farben erklären").performClick()
        rule.onNodeWithText("↑ Lila · über der Obergrenze").assertExists()
        rule.onNodeWithText("Schließen").performClick()
        rule.onNodeWithText("↑ Lila · über der Obergrenze").assertDoesNotExist()
    }
    @Test fun halfHourly() = play(400, 30, false)
    @Test fun oneYearWithTrend() = play(60, 8761, true)
    // Bei diesen Zeiträumen liegt die Obergrenze durch Rundung unter der Untergrenze; Version 1.0.0 stürzte hier ab.
    @Test fun roundingThreePoints() = play(3, 8761, false)
    @Test fun roundingThirteenPoints() = play(13, 8761, true)
    @Test fun singleValue() = play(1, 1, false)

    @Test fun homePressureShowsEstimate() {
        val time=LocalDateTime.of(2040,5,1,13,0)
        fun e(type:String,v:Double)=Entry(type=type,v1=v,at=time)
        val samples=listOf(e(T.TC,200.0),e(T.HDL,50.0),e(T.SMOK,0.0),e(T.PRESS,130.0).copy(v2=80.0))
        val config=Config(person=Person(birth=time.minusYears(60).toLocalDate()),
            risk=mapOf("review" to "yes","ascvd" to "no","fh" to "no"))
        val state=io.github.mr3sepz.gesundheit.data.AppState(entries=samples,config=config)
        val r=Cardio(samples,config.person,config.risk,time)
        rule.setContent { AppTheme(config) {
            androidx.compose.runtime.CompositionLocalProvider(LocalRisk provides r) { RiskPage(state) }
        } }
        rule.onNodeWithText("Keine Berechnung möglich").assertDoesNotExist()
        rule.onNodeWithText("Eingeschränkte Aussagekraft").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Auto (Orientierung)",substring=true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("LDL-Ziel erklären").performScrollTo().performClick()
        rule.onNodeWithText("So entsteht dein LDL-Ziel").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Verwendete Blutdruckmessungen (1)",substring=true).performScrollTo().performClick()
        rule.onNodeWithText("13:00 Uhr – 130",substring=true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithContentDescription("LDL-Erklärung schließen").performScrollTo().performClick()
        rule.onNodeWithText("So entsteht dein LDL-Ziel").assertDoesNotExist()
        rule.onNodeWithText("Mit Apnoe",substring=true).performScrollTo().assertIsDisplayed()
    }

    @Test fun riskPageListsMissingData() {
        val state=io.github.mr3sepz.gesundheit.data.AppState()
        val r=io.github.mr3sepz.gesundheit.core.Cardio(emptyList(),state.config.person,emptyMap(),LocalDateTime.of(2040,1,1,0,0))
        rule.setContent { AppTheme(state.config) {
            androidx.compose.runtime.CompositionLocalProvider(LocalRisk provides r) { RiskPage(state) }
        } }
        rule.onNodeWithText("Keine Berechnung möglich").assertExists()
        rule.onNodeWithText("• Geburtsdatum").assertExists()
        rule.onNodeWithText("Basisdaten prüfen").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Verwendete Daten",substring=true).performScrollTo().performClick()
        rule.onNodeWithText("Basisdaten prüfen").assertDoesNotExist()
    }

    @Test fun openRiskDetails() {
        val state=io.github.mr3sepz.gesundheit.data.AppState()
        val r=io.github.mr3sepz.gesundheit.core.Cardio(emptyList(),state.config.person,
            mapOf("plaque" to "yes"),LocalDateTime.of(2040,1,1,0,0))
        rule.setContent { AppTheme(state.config) {
            androidx.compose.runtime.CompositionLocalProvider(LocalRisk provides r) { RiskPage(state) }
        } }
        fun tap(part:String) { rule.onNodeWithText(part,substring=true).performScrollTo().performClick() }
        tap("Gefäßbefund und weitere Faktoren")
        rule.onNodeWithText("Untersuchungsdatum ergänzen").performScrollTo().assertIsDisplayed()
        tap("Gefäßbefund und weitere Faktoren")
        tap("Familiäre Hypercholesterinämie · DLCN")
        rule.onNodeWithText("DLCN noch offen").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("Unbehandeltes LDL fehlt").assertExists()
    }

    @Test fun separateVerticalScales() {
        val start = LocalDateTime.of(2030,1,1,0,0)
        val day=start.toLocalDate()
        val series=Series("Demo",Color.Red,List(90) { start.plusDays(it.toLong()) to 100.0+it%25 })
        val track=DoseTrack("Test","mg",day,day.plusDays(89),mapOf(day to 5.0))
        val others=listOf(track.copy(name="Zwei"),track.copy(name="Drei"))
        rule.setContent { AppTheme(Config()) { Column(androidx.compose.ui.Modifier.verticalScroll(rememberScrollState())) {
            androidx.compose.runtime.CompositionLocalProvider(LocalCompare provides Comparison(listOf(track)+others)) {
                LineChart(listOf(series),emptyList(),"mmHg",false,track=track)
            }
        } } }
        val top=rule.onNodeWithContentDescription("Diagramm.",substring=true)
        val lower=rule.onNodeWithContentDescription("Tagesdosis · Test (mg)",substring=true)
        fun text(n: SemanticsNodeInteraction)=n.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].first()
        fun zoom(n: SemanticsNodeInteraction, out: Boolean = false) {
            n.performScrollTo().performTouchInput {
                val a=Offset(0f,height*.10f)
                val b=Offset(0f,height*.30f)
                if(out) pinch(center-b,center-a,center+b,center+a) else pinch(center-a,center-b,center+a,center+b)
            }
            rule.waitForIdle()
        }
        val t=text(top)
        val l=text(lower)
        zoom(top,true)
        assertNotEquals(t,text(top))
        assertEquals(l,text(lower))
        zoom(lower,true)
        assertNotEquals(l,text(lower))
        top.performScrollTo().performTouchInput { doubleClick() }
        rule.waitForIdle()
        assertEquals(t,text(top))
        assertEquals(l,text(lower))
        zoom(top)
        val enlarged=text(top)
        assertNotEquals(t,enlarged)
        assertEquals(l,text(lower))
        zoom(lower)
        assertNotEquals(l,text(lower))
        assertEquals(enlarged,text(top))
        lower.performTouchInput { doubleClick() }
        rule.waitForIdle()
        assertEquals(t,text(top))
        assertEquals(l,text(lower))
        val other=others.map { rule.onNodeWithContentDescription("Tagesdosis · "+it.name,substring=true) }
        val before=other.map(::text)
        other.forEachIndexed { index,node ->
            zoom(node,true)
            assertNotEquals(before[index],text(node))
            assertEquals(l,text(lower))
            assertEquals(t,text(top))
        }
        top.performScrollTo().performTouchInput { doubleClick() }
        rule.waitForIdle()
        assertEquals(before,other.map(::text))
    }

    @Test fun wearInfo() {
        val night=Entry(type=T.WEAR,at=LocalDateTime.of(2040,3,1,0,0),v1=0.0)
        rule.setContent { AppTheme(Config()) {
            Column(androidx.compose.ui.Modifier.verticalScroll(rememberScrollState())) { WearChart(listOf(night),Color.Blue) }
        } }
        rule.onNodeWithContentDescription("WearO2-Regel anzeigen").performClick()
        rule.onNodeWithText("Experimentelles Monitoring").assertExists()
        rule.onNodeWithContentDescription("WearO2-Regel anzeigen").performClick()
        rule.onNodeWithText("Experimentelles Monitoring").assertDoesNotExist()
    }

    @Test fun wearAndAlcoholTracks() {
        val time=LocalDateTime.of(2040,3,7,23,59,12)
        val day=time.toLocalDate()
        val night=Entry(type=T.WEAR,at=day.plusDays(1).atStartOfDay(),v1=1.0,attrs=mapOf(time.toString() to "Testereignis"))
        val track=DoseTrack("Alkohol","g",day,day.plusDays(1),mapOf(day to 12.0,day.plusDays(1) to 0.0),true)
        rule.setContent { AppTheme(Config()) {
            Column(androidx.compose.ui.Modifier.verticalScroll(rememberScrollState())) {
                WearChart(listOf(night),Color.Blue,true,track)
            }
        } }
        rule.onNodeWithText("O₂-Einzelereignisse").assertExists()
        rule.onNodeWithContentDescription("Diagramm.",substring=true).assertExists()
        rule.onNodeWithContentDescription("Alkohol (g/Tag)",substring=true).performScrollTo().assertIsDisplayed()
    }
    @Test fun alcoholAndWearEvents() {
        val day=java.time.LocalDate.of(2040,3,7)
        val mark=day.atTime(23,59,12)
        val track=DoseTrack("O₂","Ereignisse",day,day.plusDays(1),mapOf(day.plusDays(1) to 1.0),wear=true,eventTimes=listOf(mark))
        val series=Series("Alkohol",Color.Blue,listOf(AlcoholDay.start(day) to 10.0,AlcoholDay.start(day.plusDays(1)) to 0.0),style=PlotStyle.DAY_BAR)
        rule.setContent { AppTheme(Config()) {
            Column(androidx.compose.ui.Modifier.verticalScroll(rememberScrollState())) {
                LineChart(listOf(series),emptyList(),"g",false,track=track)
            }
        } }
        rule.onNodeWithContentDescription("Diagramm.",substring=true).assertExists()
        rule.onNodeWithContentDescription("O₂-Einzelereignisse",substring=true).performScrollTo().assertIsDisplayed()
    }
    @Test fun sleepOnBothAxes() {
        val day=java.time.LocalDate.of(2040,3,7)
        val night=Sleep.preset(day,Config().rules)
        val nights=mapOf(day to night)
        val track=DoseTrack("Schlafdauer","h",day,day,mapOf(day to 8.0),sleep=nights)
        val bars=Series("Schlafdauer",Color.Blue,listOf(track.start(day) to 8.0),style=PlotStyle.DAY_BAR,sleep=nights)
        rule.setContent { AppTheme(Config()) {
            Column(androidx.compose.ui.Modifier.verticalScroll(rememberScrollState())) {
                LineChart(listOf(bars),emptyList(),"h",false)
                LineChart(listOf(Series("Test",Color.Red,listOf(day.atStartOfDay() to 110.0))),emptyList(),"mmHg",false,track=track)
            }
        } }
        rule.onAllNodesWithText("Voreinstellung").assertCountEquals(2)
        rule.onNodeWithContentDescription("Schlafdauer (h). Y",substring=true).performScrollTo().assertIsDisplayed()
    }
    @Test fun cancelSingleEventDeletion() {
        val key="2040-03-08T03:01:02"
        val e=Entry(type=T.WEAR,at=LocalDateTime.of(2040,3,8,0,0),v1=1.0,attrs=mapOf(key to "Test\nDetail"))
        rule.setContent { AppTheme(Config()) { WearNight(e) } }
        rule.onNodeWithContentDescription("Ereignis löschen · $key").performScrollTo().performClick()
        rule.onNodeWithText("03:01:02",substring=true).assertExists()
        rule.onNodeWithText("Abbrechen").performClick()
        rule.onNodeWithText("O₂-Ereignisse · 1").assertExists()
    }
}
