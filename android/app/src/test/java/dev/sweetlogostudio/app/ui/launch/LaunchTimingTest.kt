package dev.sweetlogostudio.app.ui.launch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LaunchTimingTest {

    private val draw = LaunchTiming.MARK_DRAW_MS.toLong()
    private val hold = LaunchTiming.MARK_HOLD_MS.toLong()
    private val total = LaunchTiming.TOTAL_MS.toLong()

    @Test
    fun total_isShortAndCalm() {
        assertTrue(LaunchTiming.TOTAL_MS in 700..900)
        assertEquals(
            LaunchTiming.MARK_DRAW_MS + LaunchTiming.MARK_HOLD_MS + LaunchTiming.EXPAND_MS,
            LaunchTiming.TOTAL_MS,
        )
    }

    @Test
    fun launchPhase_boundaries() {
        assertEquals(LaunchPhase.Draw, launchPhase(0L))
        assertEquals(LaunchPhase.Draw, launchPhase(draw - 1))
        assertEquals(LaunchPhase.Hold, launchPhase(draw))
        assertEquals(LaunchPhase.Hold, launchPhase(draw + hold - 1))
        assertEquals(LaunchPhase.Expand, launchPhase(draw + hold))
        assertEquals(LaunchPhase.Expand, launchPhase(total - 1))
        assertEquals(LaunchPhase.Done, launchPhase(total))
        assertEquals(LaunchPhase.Done, launchPhase(total + 10_000))
    }

    @Test
    fun negativeElapsed_isDrawAtZero() {
        assertEquals(LaunchPhase.Draw, launchPhase(-50L))
        assertEquals(0f, phaseProgress(-50L), 0f)
    }

    @Test
    fun phaseProgress_isZeroAtEachPhaseStart() {
        assertEquals(0f, phaseProgress(0L), 0f)
        assertEquals(0f, phaseProgress(draw), 0f)
        assertEquals(0f, phaseProgress(draw + hold), 0f)
    }

    @Test
    fun phaseProgress_approachesOneAtEachPhaseEnd() {
        assertTrue(phaseProgress(draw - 1) > 0.99f)
        assertTrue(phaseProgress(draw + hold - 1) > 0.99f)
        assertTrue(phaseProgress(total - 1) > 0.99f)
        assertEquals(1f, phaseProgress(total), 0f)
    }

    @Test
    fun phaseProgress_isMonotonicWithinAPhase() {
        var last = -1f
        for (t in 0L until draw) {
            val p = phaseProgress(t)
            assertTrue(p in 0f..1f)
            assertTrue(p >= last)
            last = p
        }
    }
}
