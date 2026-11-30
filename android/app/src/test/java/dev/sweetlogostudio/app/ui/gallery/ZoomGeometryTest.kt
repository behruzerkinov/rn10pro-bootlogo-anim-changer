package dev.sweetlogostudio.app.ui.gallery

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val E = 0.01f

class ZoomGeometryTest {
    /** A 9:20 picture laid out full width. */
    private val base = Rect(0f, 0f, 1080f, 2400f)
    /** A square grid cell. */
    private val cell = Rect(360f, 600f, 719f, 959f)

    private fun assertRect(expected: Rect, actual: Rect) {
        assertEquals(expected.left, actual.left, E)
        assertEquals(expected.top, actual.top, E)
        assertEquals(expected.right, actual.right, E)
        assertEquals(expected.bottom, actual.bottom, E)
    }

    /** Where the clipped part of a layer lands on screen. */
    private fun onScreen(base: Rect, f: LayerFrame): Rect {
        val cx = base.center.x + f.translation.x
        val cy = base.center.y + f.translation.y
        val w = f.clip.width * f.scale
        val h = f.clip.height * f.scale
        return Rect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
    }

    @Test fun fitCentresATallPictureInAWideArea() {
        assertRect(Rect(275f, 0f, 725f, 1000f), fitRect(0.45f, Rect(0f, 0f, 1000f, 1000f)))
    }

    @Test fun fitCentresAWidePictureInATallArea() {
        assertRect(Rect(0f, 250f, 1000f, 750f), fitRect(2f, Rect(0f, 0f, 1000f, 1000f)))
    }

    @Test fun atTheCellTheLayerIsACentreCropOfExactlyTheCell() {
        val f = layerFrame(base, cell)
        assertRect(cell, onScreen(base, f))
        // Cover scale of a 9:20 picture into a square is set by the width.
        assertEquals(359f / 1080f, f.scale, 0.0001f)
        // The crop is centred in the picture's own coordinates, like ContentScale.Crop in the grid.
        assertEquals(1200f, f.clip.center.y, E)
        assertEquals(540f, f.clip.center.x, E)
    }

    @Test fun atFullSizeTheLayerIsUntouched() {
        val f = layerFrame(base, base)
        assertEquals(1f, f.scale, 0.0001f)
        assertEquals(Offset.Zero, f.translation)
        assertRect(Rect(0f, 0f, 1080f, 2400f), f.clip)
    }

    @Test fun midwayTheVisiblePartMatchesTheInterpolatedRect() {
        val mid = lerpRect(cell, base, 0.5f)
        assertRect(mid, onScreen(base, layerFrame(base, mid)))
    }

    @Test fun springOvershootNeverClipsOutsideThePicture() {
        val f = layerFrame(base, lerpRect(cell, base, 1.03f))
        assertTrue(f.clip.left >= -E && f.clip.top >= -E)
        assertTrue(f.clip.right <= base.width + E && f.clip.bottom <= base.height + E)
        assertTrue(f.scale > 1f)
    }

    @Test fun dragShrinksTowardTheFingerAndFollowsIt() {
        val anchor = Offset(200f, 1000f)
        val moved = dragRect(base, anchor, Offset(0f, 300f), 0.5f)
        // The point under the finger stays under the finger.
        assertRect(Rect(100f, 800f, 640f, 2000f), moved)
    }

    @Test fun dragProgressIsZeroForAnUpwardPullAndCapsAtOne() {
        val vp = Size(1080f, 2400f)
        assertEquals(0f, dismissFraction(DismissAxis.Down, Offset(0f, -400f), vp), E)
        assertEquals(0.5f, dismissFraction(DismissAxis.Down, Offset(0f, 600f), vp), E)
        assertEquals(1f, dismissFraction(DismissAxis.Down, Offset(0f, 5000f), vp), E)
    }

    @Test fun edgeSwipeProgressUsesItsOwnDirection() {
        val vp = Size(1000f, 2000f)
        assertEquals(0.5f, dismissFraction(DismissAxis.FromLeft, Offset(300f, 0f), vp), E)
        assertEquals(0f, dismissFraction(DismissAxis.FromLeft, Offset(-300f, 0f), vp), E)
        assertEquals(0.5f, dismissFraction(DismissAxis.FromRight, Offset(-300f, 0f), vp), E)
    }

    @Test fun releaseCommitsOnDistanceOrFlingButNotWhenFlungBack() {
        assertTrue(shouldDismiss(fraction = 0.3f, velocityAlong = 0f))
        assertTrue(shouldDismiss(fraction = 0.05f, velocityAlong = 1500f))
        assertFalse(shouldDismiss(fraction = 0.1f, velocityAlong = 0f))
        assertFalse(shouldDismiss(fraction = 0.6f, velocityAlong = -1500f))
    }

    @Test fun flingTowardTheCellBecomesNegativeProgressVelocity() {
        // Cell is 1000 px above the picture; flinging up at 2000 px/s covers two paths a second.
        val v = progressVelocity(Offset(0f, -2000f), from = Offset(0f, 1000f), to = Offset(0f, 0f))
        assertEquals(-2f, v, E)
    }

    @Test fun flingAwayFromTheCellAddsNoVelocity() {
        assertEquals(0f, progressVelocity(Offset(0f, 2000f), Offset(0f, 1000f), Offset(0f, 0f)), E)
        assertEquals(0f, progressVelocity(Offset(0f, 2000f), Offset.Zero, Offset.Zero), E)
    }

    @Test fun panIsClampedSoZoomedPictureCannotLeaveTheViewport() {
        val viewport = Size(1000f, 2000f)
        val shown = Rect(0f, 500f, 1000f, 1500f)
        // At 3x the picture is 3000 x 3000: it can pan 1000 sideways and 500 up or down.
        assertEquals(Offset(1000f, -500f), clampPan(Offset(4000f, -4000f), 3f, shown, viewport))
        assertEquals(Offset.Zero, clampPan(Offset(50f, 50f), 1f, shown, viewport))
    }
}
