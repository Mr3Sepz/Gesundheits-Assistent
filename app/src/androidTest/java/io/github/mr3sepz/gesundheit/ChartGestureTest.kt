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
import org.junit.Rule
import org.junit.Test

/** Bedient das Diagramm mit echten Fingergesten. Alle Werte sind erfunden. */
class ChartGestureTest {
    @get:Rule val rule = createComposeRule()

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
    @Test fun halfHourly() = play(400, 30, false)
    @Test fun oneYearWithTrend() = play(60, 8761, true)
    // Bei diesen Zeiträumen liegt die Obergrenze durch Rundung unter der Untergrenze; Version 1.0.0 stürzte hier ab.
    @Test fun roundingThreePoints() = play(3, 8761, false)
    @Test fun roundingThirteenPoints() = play(13, 8761, true)
    @Test fun singleValue() = play(1, 1, false)
}
