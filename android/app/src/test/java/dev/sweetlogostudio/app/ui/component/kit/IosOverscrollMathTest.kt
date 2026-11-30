package dev.sweetlogostudio.app.ui.component.kit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val H = 2000f

class IosOverscrollMathTest {

    @Test
    fun rubberBand_restsAtZeroAndIsOdd() {
        assertEquals(0f, rubberBand(0f, H), 0.001f)
        assertEquals(-rubberBand(300f, H), rubberBand(-300f, H), 0.001f)
    }

    @Test
    fun rubberBand_followsAtCoefficientThenStiffens() {
        assertEquals(RUBBER_BAND_COEFFICIENT, rubberBand(1f, H), 0.01f)
        val first = rubberBand(500f, H)
        val second = rubberBand(1000f, H) - first
        assertTrue(second > 0f)
        assertTrue(second < first)
    }

    @Test
    fun rubberBand_neverReachesTheViewport() {
        assertTrue(rubberBand(1_000_000f, H) < H)
        assertEquals(0f, rubberBand(100f, 0f), 0.001f)
    }

    @Test
    fun rubberBandPull_invertsTheCurve() {
        for (pull in listOf(-900f, -10f, 0f, 45f, 1500f)) {
            assertEquals(pull, rubberBandPull(rubberBand(pull, H), H), 0.1f)
        }
    }

    @Test
    fun rubberBandSlope_matchesTheCurve() {
        val pull = 600f
        val numeric = (rubberBand(pull + 1f, H) - rubberBand(pull - 1f, H)) / 2f
        assertEquals(numeric, rubberBandSlope(rubberBand(pull, H), H), 0.001f)
    }

    @Test
    fun unwindPull_takesOnlyTheReturningPartOfADrag() {
        assertEquals(PullStep(60f, -40f), unwindPull(100f, -40f))
        assertEquals(PullStep(0f, -100f), unwindPull(100f, -130f))
        assertEquals(PullStep(0f, 100f), unwindPull(-100f, 130f))
    }

    @Test
    fun unwindPull_leavesOutwardAndRestingDragsAlone() {
        assertEquals(PullStep(100f, 0f), unwindPull(100f, 20f))
        assertEquals(PullStep(0f, 0f), unwindPull(0f, -20f))
    }

    @Test
    fun bounceVelocity_capsHardFlingsOnly() {
        assertEquals(800f, bounceVelocity(800f, H), 0.001f)
        val capped = bounceVelocity(100_000f, H)
        assertTrue(capped < 100_000f)
        assertEquals(-capped, bounceVelocity(-100_000f, H), 0.001f)
        // Peak of a critically damped spring from rest is v / (omega * e).
        val peak = capped / (kotlin.math.sqrt(OVERSCROLL_STIFFNESS) * kotlin.math.E.toFloat())
        assertEquals(MAX_BOUNCE_FRACTION * H, peak, 0.5f)
    }

    @Test
    fun largeTitleRange_fullShortenedOrNone() {
        assertEquals(200f, largeTitleRange(900f, 200f), 0.001f)
        assertEquals(120f, largeTitleRange(120f, 200f), 0.001f)
        assertEquals(0f, largeTitleRange(30f, 200f), 0.001f)
        assertEquals(0f, largeTitleRange(0f, 200f), 0.001f)
    }

    @Test
    fun largeTitleSnapTarget_neverRestsHalfCollapsed() {
        assertEquals(0f, largeTitleSnapTarget(80f, 200f)!!, 0.001f)
        assertEquals(200f, largeTitleSnapTarget(120f, 200f)!!, 0.001f)
        assertNull(largeTitleSnapTarget(0f, 200f))
        assertNull(largeTitleSnapTarget(200f, 200f))
        assertNull(largeTitleSnapTarget(500f, 200f))
        assertNull(largeTitleSnapTarget(20f, 0f))
    }

    @Test
    fun largeTitlePose_expandedTitleRidesATopStretch() {
        assertEquals(LargeTitlePose(0f, 90f), largeTitlePose(0f, 200f, 90f, 200f))
    }

    @Test
    fun largeTitlePose_collapsedTitleIgnoresABottomStretch() {
        assertEquals(1f, largeTitlePose(200f, 200f, -90f, 200f).collapse, 0.001f)
    }

    @Test
    fun largeTitlePose_shortPageGlidesWhilePulledAndReturns() {
        assertEquals(0.5f, largeTitlePose(0f, 0f, -100f, 200f).collapse, 0.001f)
        assertEquals(LargeTitlePose(0f, 0f), largeTitlePose(0f, 0f, 0f, 200f))
        assertEquals(LargeTitlePose(0f, -30f), largeTitlePose(30f, 0f, 0f, 200f))
    }
}
