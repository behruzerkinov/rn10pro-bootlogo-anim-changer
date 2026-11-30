package dev.sweetlogostudio.app.ui.gallery

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val E = 0.01f

class FilmstripMathTest {
    private val m = FilmstripMetrics(thumb = 28f, gap = 2f, extraWidth = 8f, extraMargin = 6f)

    private fun left(i: Int, p: Float, e: Float) = thumbOffset(i, p, e, m) - thumbWidth(i, p, e, m) / 2f
    private fun right(i: Int, p: Float, e: Float) = thumbOffset(i, p, e, m) + thumbWidth(i, p, e, m) / 2f

    @Test fun collapsedStripMovesOneToOneWithThePosition() {
        for (i in 0..8) {
            assertEquals((i - 3.3f) * 30f, thumbOffset(i, 3.3f, 0f, m), E)
            assertEquals(28f, thumbWidth(i, 3.3f, 0f, m), E)
        }
    }

    @Test fun settledCurrentThumbIsCentredWiderAndHasRoom() {
        assertEquals(0f, thumbOffset(4, 4f, 1f, m), E)
        assertEquals(36f, thumbWidth(4, 4f, 1f, m), E)
        assertEquals(28f, thumbWidth(5, 4f, 1f, m), E)
        assertEquals(m.gap + m.extraMargin, left(5, 4f, 1f) - right(4, 4f, 1f), E)
        assertEquals(m.gap + m.extraMargin, left(4, 4f, 1f) - right(3, 4f, 1f), E)
        assertEquals(m.gap, left(6, 4f, 1f) - right(5, 4f, 1f), E)
    }

    @Test fun expandingNeverOverlapsOrLosesWidth() {
        for (step in 0..40) {
            val p = 2f + step / 20f
            for (i in 0..7) assertTrue(left(i + 1, p, 1f) - right(i, p, 1f) >= m.gap - E)
            // The total is constant, so nothing far from the centre ever moves because of the morph.
            if (p <= 4f) assertEquals(8 * 30f + 20f + 28f, right(8, p, 1f) - left(0, p, 1f), E)
        }
    }

    @Test fun offsetsAreContinuousInThePosition() {
        var previous = thumbOffset(3, 1f, 1f, m)
        for (step in 1..400) {
            val next = thumbOffset(3, 1f + step / 100f, 1f, m)
            assertTrue(next < previous)
            assertTrue(previous - next < 0.6f)
            previous = next
        }
    }

    @Test fun visibleThumbsStayInsideTheList() {
        assertEquals(0..8, visibleThumbs(0f, 200f, m, 100))
        assertEquals(42..58, visibleThumbs(50f, 200f, m, 100))
        assertEquals(0..2, visibleThumbs(1f, 500f, m, 3))
        assertTrue(visibleThumbs(0f, 200f, m, 0).isEmpty())
    }

    @Test fun tapsHitTheThumbUnderTheFinger() {
        assertEquals(5, thumbAt(0f, 5f, 1f, m, 20))
        assertEquals(7, thumbAt(thumbOffset(7, 5f, 1f, m) + 9f, 5f, 1f, m, 20))
        assertEquals(2, thumbAt(thumbOffset(2, 5f, 1f, m), 5f, 1f, m, 20))
        // In the margin beside the current thumb, the nearer one wins.
        assertEquals(5, thumbAt(right(5, 5f, 1f) + 1f, 5f, 1f, m, 20))
        assertEquals(0, thumbAt(-10f, 0f, 1f, m, 20))
        assertNull(thumbAt(-150f, 0f, 1f, m, 20))
        assertNotNull(thumbAt(150f, 0f, 1f, m, 20))
    }

    @Test fun centreChangesJustPastTheMidpoint() {
        assertEquals(3, centredIndex(3.52f, 3, 10))
        assertEquals(4, centredIndex(3.56f, 3, 10))
        assertEquals(4, centredIndex(3.48f, 4, 10))
        assertEquals(3, centredIndex(3.44f, 4, 10))
        assertEquals(7, centredIndex(6.9f, 1, 10))
        assertEquals(4, centredIndex(3.6f, -1, 10))
        assertEquals(0, centredIndex(-1.4f, 0, 10))
        assertEquals(9, centredIndex(11f, 9, 10))
    }

    @Test fun rubberBandIsOneToOneInsideAndResistsOutside() {
        assertEquals(4.25f, rubberBand(4.25f, 10), E)
        assertTrue(rubberBand(-1f, 10) > -0.6f)
        assertTrue(rubberBand(-1f, 10) < 0f)
        assertTrue(rubberBand(10f, 10) < 9.6f)
        assertTrue(rubberBand(1000f, 10) < 12f)
    }

    @Test fun rubberBandCanBeInverted() {
        for (raw in listOf(-2.5f, -0.4f, 0f, 3.7f, 9f, 9.8f, 13f)) {
            assertEquals(raw, unrubberBand(rubberBand(raw, 10), 10), E)
        }
    }

    @Test fun slowReleaseSnapsToTheNearestThumb() {
        assertEquals(FlingPlan(3, null), flingPlan(3.4f, 0.5f, 10))
        assertEquals(FlingPlan(4, null), flingPlan(3.6f, -0.5f, 10))
    }

    @Test fun flingGlidesFromTheFingerSpeedExactlyOntoAThumb() {
        val plan = flingPlan(10.3f, 40f, 100)
        assertEquals(23, plan.target)
        // An exponential glide starts at distance / tau.
        assertEquals(40f, (plan.target - 10.3f) / plan.decayTau!!, E)
        val back = flingPlan(50.6f, -30f, 100)
        assertEquals(41, back.target)
        assertEquals(-30f, (back.target - 50.6f) / back.decayTau!!, E)
    }

    @Test fun hardFlingIntoAnEndBouncesOnTheSpring() {
        assertEquals(FlingPlan(9, null), flingPlan(8.5f, 60f, 10))
        assertEquals(FlingPlan(0, null), flingPlan(-0.4f, -20f, 10))
        // Released while pulled past the end: always the spring.
        assertEquals(FlingPlan(8, null), flingPlan(9.3f, -5f, 10))
    }

    @Test fun flickAgainstTheSnapDirectionUsesTheSpring() {
        // Barely a fling: it projects back onto the thumb behind the finger's travel.
        assertEquals(FlingPlan(3, null), flingPlan(3.05f, 1.3f, 10))
    }

    @Test fun snapKeepsAFastApproachButLimitsTheBounce() {
        assertEquals(60f, snapVelocity(60f, 4f, 16f, 14f), E)
        assertEquals(78f, snapVelocity(100f, 4f, 16f, 14f), E)
        assertEquals(-14f, snapVelocity(-90f, 0f, 16f, 14f), E)
        // Moving away from the target gets no extra allowance.
        assertEquals(14f, snapVelocity(90f, -2f, 16f, 14f), E)
    }

    @Test fun preloadWorksOutwardsFromTheCentre() {
        assertEquals(listOf(5, 6, 4, 7, 3), preloadOrder(5, 20, 2))
        assertEquals(listOf(0, 1, 2), preloadOrder(0, 20, 2))
        assertEquals(listOf(2, 1, 0), preloadOrder(9, 3, 5))
        assertTrue(preloadOrder(0, 0, 3).isEmpty())
    }

    @Test fun cropIsCentred() {
        assertArrayEquals(intArrayOf(0, 100, 100, 200), cropSource(100, 400, 50f, 100f))
        assertArrayEquals(intArrayOf(150, 0, 100, 200), cropSource(400, 200, 50f, 100f))
    }

    @Test fun crossfadeStackKeepsFewLayersAndDropsHiddenOnes() {
        val stack = mutableListOf("a")
        stack.pushLayer("b", 3)
        stack.pushLayer("c", 3)
        stack.pushLayer("d", 3)
        assertEquals(listOf("b", "c", "d"), stack)
        stack.dropBelow("c")
        assertEquals(listOf("c", "d"), stack)
        // A layer that was already trimmed changes nothing.
        stack.dropBelow("a")
        assertEquals(listOf("c", "d"), stack)
    }

    @Test fun crossfadeNeverShowsThePageThrough() {
        assertEquals(1f, layerAlpha(isBottom = true, fade = 0f, sameShapeAsTop = true, topFade = 0.3f), E)
        assertEquals(0.4f, layerAlpha(isBottom = false, fade = 0.4f, sameShapeAsTop = true, topFade = 0.4f), E)
        // A different shape underneath leaves as the new picture arrives.
        assertEquals(0.25f, layerAlpha(isBottom = true, fade = 1f, sameShapeAsTop = false, topFade = 0.75f), E)
    }

    @Test fun incomingPictureGrowsOnlySlightly() {
        assertEquals(0.975f, layerScale(isBottom = false, fade = 0f), 0.0001f)
        assertEquals(1f, layerScale(isBottom = false, fade = 1f), 0.0001f)
        assertEquals(1f, layerScale(isBottom = true, fade = 0f), 0.0001f)
    }
}
