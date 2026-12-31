package io.github.mr3sepz.gesundheit

import io.github.mr3sepz.gesundheit.core.*
import io.github.mr3sepz.gesundheit.ui.*
import org.junit.Test
import org.junit.Assert.*

class PressureZoneTest {
    @Test fun upperLimitFollowsPeak() {
        for((peak,edge) in listOf(128 to 145,138 to 145,150 to 155,175 to 180,190 to 195)) {
            val b=PressureBands(T.PRESS_DAY,peak.toDouble(),81.0)
            assertEquals(edge.toDouble(),b.upper.top,0.0)
            assertEquals(95.0,b.lower.top,0.0)
            assertEquals(110.0,b.upper.bottom,0.0)
            assertEquals(60.0,b.bottom,0.0)
        }
    }
    @Test fun separateScales() {
        for((id,low,high) in listOf(Triple(T.PRESS_DAY,120,135),Triple(T.PRESS_NIGHT,110,120),Triple(T.PRESS_24H,115,130))) {
            val b=PressureBands(id,high.toDouble(),low-3.0)
            assertEquals(low.toDouble(),b.upper.low,0.0)
            assertEquals(high-50.0,b.lower.high,0.0)
            assertEquals(low-60.0,b.bottom,0.0)
            assertEquals(low+2.0,b.lower.top,0.0)
            assertTrue(b.overlap(low+1.0))
            assertFalse(b.overlap(low-1.0))
        }
    }
}
