package dev.sweetlogostudio.app.ui.component.kit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TabPagerSyncTest {

    @Test
    fun pagerNeedsScroll_onlyWhenNotExactlyOnTarget() {
        assertFalse(pagerNeedsScroll(target = 2, currentPage = 2, offsetFraction = 0f))
        assertTrue(pagerNeedsScroll(target = 3, currentPage = 2, offsetFraction = 0f))
        // Same page index but stuck half-way: must still animate to rest.
        assertTrue(pagerNeedsScroll(target = 2, currentPage = 2, offsetFraction = 0.3f))
        assertTrue(pagerNeedsScroll(target = 2, currentPage = 2, offsetFraction = -0.2f))
    }

    @Test
    fun settledTabWrite_userSwipeToNewPageWrites() {
        assertEquals(1, settledTabWrite(currentPage = 1, offsetFraction = 0f, navTab = 0, userDriven = true))
    }

    @Test
    fun settledTabWrite_programmaticScrollNeverWrites() {
        // A tap animation cancelled half-way by a newer tap must not overwrite nav.
        assertNull(settledTabWrite(currentPage = 1, offsetFraction = 0f, navTab = 3, userDriven = false))
    }

    @Test
    fun settledTabWrite_samePageOrNotAtRestDoesNotWrite() {
        assertNull(settledTabWrite(currentPage = 2, offsetFraction = 0f, navTab = 2, userDriven = true))
        // Gap between drag end and snap fling: not at rest yet.
        assertNull(settledTabWrite(currentPage = 1, offsetFraction = 0.4f, navTab = 0, userDriven = true))
    }

    @Test
    fun pillPosition_blendsOverrideIntoSource() {
        assertEquals(2.5f, dockPillPosition(source = 1f, override = 2.5f, overrideWeight = 1f), 1e-4f)
        assertEquals(1f, dockPillPosition(source = 1f, override = 2.5f, overrideWeight = 0f), 1e-4f)
        assertEquals(1.75f, dockPillPosition(source = 1f, override = 2.5f, overrideWeight = 0.5f), 1e-4f)
        // Clamped to the tab range.
        assertEquals(3f, dockPillPosition(source = 3.4f, override = 0f, overrideWeight = 0f, maxIndex = 3), 1e-4f)
        assertEquals(0f, dockPillPosition(source = -0.2f, override = 0f, overrideWeight = 0f, maxIndex = 3), 1e-4f)
    }
}
