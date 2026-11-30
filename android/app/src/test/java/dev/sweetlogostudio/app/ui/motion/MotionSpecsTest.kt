package dev.sweetlogostudio.app.ui.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionSpecsTest {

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
