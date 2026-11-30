package dev.sweetlogostudio.app.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Test

class DialMathTest {
    @Test fun dialCatchesOnZeroWithoutJumping() {
        assertEquals(0f, dialValue(3.9f, 4f, -100f, 100f), 0f)
        assertEquals(0f, dialValue(-4f, 4f, -100f, 100f), 0f)
        assertEquals(1f, dialValue(5f, 4f, -100f, 100f), 0.0001f)
        assertEquals(-1f, dialValue(-5f, 4f, -100f, 100f), 0.0001f)
    }

    @Test fun rawAndValueRoundTrip() {
        for (v in listOf(-100f, -12.5f, 0f, 1f, 100f)) {
            assertEquals(v, dialValue(dialRaw(v, 4f), 4f, -100f, 100f), 0.0001f)
        }
    }

    @Test fun travelStopsAtTheEnds() {
        assertEquals(104f, dialClamp(500f, 4f, -100f, 100f), 0f)
        assertEquals(-104f, dialClamp(-500f, 4f, -100f, 100f), 0f)
        assertEquals(-4f, dialClamp(-500f, 4f, 0f, 100f), 0f)
    }

    @Test fun onlyTicksInReachAndRange() {
        assertEquals(-2..2, visibleTicks(0f, 11f, 5f, -100f, 100f))
        assertEquals(18..20, visibleTicks(100f, 11f, 5f, -100f, 100f))
        assertEquals(0..2, visibleTicks(0f, 11f, 5f, 0f, 100f))
    }
}
