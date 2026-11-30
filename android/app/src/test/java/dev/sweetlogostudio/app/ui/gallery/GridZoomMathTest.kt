package dev.sweetlogostudio.app.ui.gallery

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GridZoomMathTest {
    private val from = Rect(360f, 600f, 720f, 960f)
    private val to = Rect(0f, 100f, 1080f, 1180f)
    private val point = Offset(450f, 870f) // a quarter across, three quarters down

    private fun assertRect(expected: Rect, actual: Rect) {
        assertEquals(expected.left, actual.left, 0.01f)
        assertEquals(expected.top, actual.top, 0.01f)
        assertEquals(expected.right, actual.right, 0.01f)
        assertEquals(expected.bottom, actual.bottom, 0.01f)
    }

    @Test fun columnStepsStopAtBothEnds() {
        assertEquals(2, fewerColumns(3))
        assertEquals(3, fewerColumns(4))
        assertNull(fewerColumns(1))
        assertEquals(2, moreColumns(1))
        assertEquals(4, moreColumns(3))
        assertNull(moreColumns(4))
    }

    @Test fun columnsGoOneAtATimeFromOneToFour() {
        assertEquals(listOf(1, 2, 3, 4), ZoomColumns)
    }

    @Test fun onePinchReachesOnlyTheNeighbouringCounts() {
        assertEquals(2..4, reachableColumns(3))
        assertEquals(1..2, reachableColumns(1))
        assertEquals(3..4, reachableColumns(4))
    }

    @Test fun cellsAndGapsFillTheWidth() {
        assertEquals(356f, cellWidth(1080f, 3, 6f), 0.001f)
        assertEquals(1080f, cellWidth(1080f, 1, 6f), 0.001f)
    }

    @Test fun aPinchStopsExactlyAtTheNeighbouringCellSizes() {
        // From 3 columns of a 1080 px grid: no bigger than the 2-column cell, no smaller than the 4-column one.
        assertEquals(537f, pinchSize(5000f, 3, 1080f, 6f), 0.001f)
        assertEquals(265.5f, pinchSize(1f, 3, 1080f, 6f), 0.001f)
        assertEquals(400f, pinchSize(400f, 3, 1080f, 6f), 0.001f)
    }

    @Test fun atEitherEndAPinchOutwardsChangesNothing() {
        assertEquals(1080f, pinchSize(5000f, 1, 1080f, 6f), 0.001f)
        assertEquals(265.5f, pinchSize(1f, 4, 1080f, 6f), 0.001f)
    }

    @Test fun atTheLimitTheCellIsExactlyTheLaidOutOne() {
        // 4 columns work out at 265.5 px each; the grid lays this cell out 265 or 266 px wide.
        assertEquals(265f, laidOutSize(265.5f, resting = 358f, nominal = 265.5f, laidOut = 265f), 0f)
        assertEquals(358f, laidOutSize(358f, resting = 358f, nominal = 265.5f, laidOut = 265f), 0f)
        assertEquals(311.5f, laidOutSize(311.75f, resting = 358f, nominal = 265.5f, laidOut = 265f), 0.01f)
    }

    @Test fun withNowhereToZoomTheCellKeepsItsRestingSize() {
        assertEquals(266f, laidOutSize(265.5f, resting = 266f, nominal = null, laidOut = null), 0f)
    }

    @Test fun zoomStartsOnTheRestingCellAndEndsOnTheTargetCell() {
        assertRect(from, anchoredRect(from, point, to, from.width, Offset.Zero))
        assertRect(to, anchoredRect(from, point, to, to.width, Offset(80f, -40f)))
    }

    @Test fun theSpotUnderTheFingersStaysThereWithoutATarget() {
        val shown = anchoredRect(from, point, null, 720f, Offset(10f, 20f))
        assertEquals(point.x + 10f, shown.left + 0.25f * shown.width, 0.01f)
        assertEquals(point.y + 20f, shown.top + 0.75f * shown.height, 0.01f)
    }

    @Test fun fingerTravelFollowsAtFullStrengthAtTheStart() {
        val shown = anchoredRect(from, point, to, from.width, Offset(30f, 0f))
        assertRect(from.translate(Offset(30f, 0f)), shown)
    }

    @Test fun placementMapsTheLaidOutRectOntoTheShownRect() {
        val shown = Rect(100f, 200f, 820f, 920f)
        val p = layerPlacement(from, shown)
        assertEquals(shown.left, from.left * p.scale + p.translation.x, 0.01f)
        assertEquals(shown.top, from.top * p.scale + p.translation.y, 0.01f)
        assertEquals(shown.right, from.right * p.scale + p.translation.x, 0.01f)
        assertEquals(IdentityPlacement, layerPlacement(from, from))
    }

    @Test fun crossfadeIsMonotonicAndClamped() {
        assertEquals(0f, crossfade(-0.2f), 0f)
        assertEquals(0f, crossfade(0.05f), 0f)
        assertEquals(0.5f, crossfade(0.5f), 0.001f)
        assertEquals(1f, crossfade(0.95f), 0f)
        assertEquals(1f, crossfade(1.2f), 0f)
    }

    @Test fun releaseSnapsByPositionAndVelocity() {
        assertTrue(settlesOnTarget(0.6f, 0f))
        assertFalse(settlesOnTarget(0.4f, 0f))
        assertTrue(settlesOnTarget(0.2f, 4f))
        assertFalse(settlesOnTarget(0.8f, -4f))
    }

    @Test fun nearestCellPrefersTheOneUnderThePoint() {
        val cells = listOf(Rect(0f, 0f, 100f, 100f), Rect(102f, 0f, 202f, 100f))
        assertEquals(1, nearestRect(Offset(150f, 50f), cells))
        assertEquals(0, nearestRect(Offset(40f, 300f), cells))
        assertEquals(-1, nearestRect(Offset.Zero, emptyList()))
    }

    @Test fun targetScrollKeepsTheSpotAtItsHeight() {
        val before = 90
        val offset = anchorScrollOffset(from, point, 1080f, before)
        // The grid puts the item's top at (top padding - offset).
        val top = before - offset
        assertEquals(point.y, top + 0.75f * 1080f, 0.5f)
    }
}
