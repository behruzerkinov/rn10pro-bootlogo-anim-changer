package dev.sweetlogostudio.app.ui.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionSpecsTest {

    @Test
    fun plusPageScale_endpoints() {
        assertEquals(0.37f, plusPageScale(0f), 0.001f)
        assertEquals(1.0f, plusPageScale(1f), 0.001f)
    }

    @Test
    fun plusPageScale_clampsInput() {
        assertEquals(0.37f, plusPageScale(-1f), 0.001f)
        assertEquals(1.0f, plusPageScale(2f), 0.001f)
    }

    @Test
    fun plusPageScale_isMonotonic() {
        var previous = plusPageScale(0f)
        for (i in 1..10) {
            val current = plusPageScale(i / 10f)
            assertTrue("scale must not decrease at t=${i / 10f}", current >= previous)
            previous = current
        }
    }

    @Test
    fun plusPageAlpha_endpoints() {
        assertEquals(0f, plusPageAlpha(0f), 0.001f)
        assertEquals(1f, plusPageAlpha(1f), 0.001f)
    }

    @Test
    fun plusPageAlpha_reachesSixtyPercentByQuarter() {
        assertTrue(plusPageAlpha(0.25f) >= 0.6f)
    }

    @Test
    fun plusCircleAlpha_endpoints() {
        assertEquals(1f, plusCircleAlpha(0f), 0.001f)
        assertEquals(0f, plusCircleAlpha(1f), 0.001f)
    }

    @Test
    fun plusCircleAlpha_isZeroByHalf() {
        assertEquals(0f, plusCircleAlpha(0.5f), 0.001f)
    }

    @Test
    fun tabExitOffsetFraction_endpoints() {
        assertEquals(0f, tabExitOffsetFraction(0f), 0.001f)
        assertEquals(-0.70f, tabExitOffsetFraction(1f), 0.001f)
    }

    @Test
    fun tabExitOffsetFraction_finishedAtTabExitDuration() {
        assertEquals(-0.70f, tabExitOffsetFraction(TAB_EXIT_MS.toFloat() / PLUS_EXPAND_MS), 0.01f)
    }

    @Test
    fun tabExitOffsetFraction_matchesReferenceSamples() {
        assertEquals(-0.03f, tabExitOffsetFraction(41f / PLUS_EXPAND_MS), 0.05f)
        assertEquals(-0.15f, tabExitOffsetFraction(82f / PLUS_EXPAND_MS), 0.06f)
        assertEquals(-0.40f, tabExitOffsetFraction(123f / PLUS_EXPAND_MS), 0.08f)
        assertEquals(-0.70f, tabExitOffsetFraction(160f / PLUS_EXPAND_MS), 0.01f)
        assertEquals(-0.70f, tabExitOffsetFraction(1f), 0.001f)
    }

    @Test
    fun plusPageScale_matchesReferenceSamples() {
        assertEquals(0.78f, plusPageScale(82f / PLUS_EXPAND_MS), 0.05f)
        assertEquals(0.87f, plusPageScale(123f / PLUS_EXPAND_MS), 0.05f)
    }

    @Test
    fun swipeBackShouldComplete_byProgress() {
        assertTrue(swipeBackShouldComplete(0.4f, 0f, 1080f))
        assertFalse(swipeBackShouldComplete(0.2f, 0f, 1080f))
    }

    @Test
    fun swipeBackShouldComplete_byFlingVelocity() {
        assertTrue(swipeBackShouldComplete(0.1f, 900f, 1080f))
    }

    @Test
    fun swipeBackShouldComplete_rejectsStrongReverseFling() {
        assertFalse(swipeBackShouldComplete(0.5f, -2000f, 1080f))
    }

    @Test
    fun swipeBackUnderlayOffsetFraction_endpoints() {
        assertEquals(-0.30f, swipeBackUnderlayOffsetFraction(0f), 0.001f)
        assertEquals(0f, swipeBackUnderlayOffsetFraction(1f), 0.001f)
    }

    @Test
    fun largeTitleCollapse_mapsScrollToZeroToOne() {
        assertEquals(0f, largeTitleCollapse(0f, 100f), 0.001f)
        assertEquals(0.5f, largeTitleCollapse(50f, 100f), 0.001f)
        assertEquals(1f, largeTitleCollapse(200f, 100f), 0.001f)
        assertEquals(0f, largeTitleCollapse(-10f, 100f), 0.001f)
    }

    @Test
    fun sheetShouldDismiss_byDragDistance() {
        assertTrue(sheetShouldDismiss(300f, 800f, 0f))
        assertFalse(sheetShouldDismiss(200f, 800f, 0f))
    }

    @Test
    fun sheetShouldDismiss_byDownwardFling() {
        assertTrue(sheetShouldDismiss(0f, 800f, 2000f))
        assertFalse(sheetShouldDismiss(0f, 800f, 1000f))
    }
}
