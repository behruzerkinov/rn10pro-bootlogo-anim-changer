package dev.sweetlogostudio.app.ui.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val E = 0.001f

/** One frame at 30 fps, rounded up. */
private const val FRAME_30 = 33_333_334L

class VideoMathTest {
    @Test fun frameComesFromThePositionAndStaysInRange() {
        assertEquals(0, frameOfPosition(0f, 90))
        assertEquals(3, frameOfPosition(3.99f, 90))
        assertEquals(89, frameOfPosition(200f, 90))
        assertEquals(0, frameOfPosition(5f, 0))
    }

    @Test fun playbackAdvancesBySpeedAndLoops() {
        assertEquals(1f, advancePosition(0f, FRAME_30, 30, 1f, 90), E)
        assertEquals(2f, advancePosition(0f, FRAME_30, 30, 2f, 90), E)
        assertEquals(0.5f, advancePosition(0f, FRAME_30, 30, 0.5f, 90), E)
        assertEquals(0.5f, advancePosition(89.5f, FRAME_30, 30, 1f, 90), E)
    }

    @Test fun aStalledClockCannotLeap() {
        assertEquals(3f, advancePosition(0f, 5_000_000_000L, 30, 1f, 90), E)
        assertEquals(4f, advancePosition(4f, -1L, 30, 1f, 90), E)
    }

    @Test fun scrubbingToTheEndStaysOnTheLastFrame() {
        assertEquals(89, frameOfPosition(positionAtFraction(1f, 90), 90))
        assertEquals(45, frameOfPosition(positionAtFraction(0.5f, 90), 90))
        assertEquals(0f, positionAtFraction(-1f, 90), E)
    }

    @Test fun playheadFollowsTheFinger() {
        for (x in listOf(2f, 50f, 151f, 298f)) {
            assertEquals(x, playheadX(fractionAtX(x, 300f, 4f), 300f, 4f), E)
        }
        assertEquals(0f, fractionAtX(-40f, 300f, 4f), E)
        assertEquals(1f, fractionAtX(900f, 300f, 4f), E)
        assertEquals(0f, fractionAtX(10f, 0f, 4f), E)
    }

    @Test fun steppingWrapsLikeTheLoop() {
        assertEquals(89, stepFrame(0, -1, 90))
        assertEquals(0, stepFrame(89, 1, 90))
        assertEquals(0, stepFrame(0, 1, 0))
    }

    @Test fun speedButtonCycles() {
        assertEquals(2f, nextSpeed(1f), E)
        assertEquals(0.5f, nextSpeed(2f), E)
        assertEquals(1f, nextSpeed(0.5f), E)
        assertEquals("1×", speedLabel(1f))
        assertEquals("0.5×", speedLabel(0.5f))
    }

    @Test fun scrubberThumbnailsSpreadOverTheClip() {
        assertEquals(10, scrubberTileCount(220f, 22f))
        assertEquals(11, scrubberTileCount(230f, 22f))
        assertEquals(listOf(5, 15, 25, 35, 45, 55, 65, 75, 85, 95), scrubberFrames(10, 100))
        assertTrue(scrubberFrames(10, 3).all { it in 0..2 })
        assertTrue(scrubberFrames(10, 0).isEmpty())
    }

    @Test fun elapsedAndRemainingAlwaysAddUp() {
        for (frame in 0 until 100) {
            val (elapsed, remaining) = videoSeconds(frame, 100, 30)
            assertEquals(3, elapsed + remaining)
            assertTrue(remaining >= 0)
        }
        assertEquals(0 to 1, videoSeconds(0, 5, 30))
        assertEquals("0:07", timeLabel(7))
        assertEquals("1:05", timeLabel(65))
    }

    @Test fun scrubbingHoldsPlaybackAndResumesIt() {
        val state = VideoPlayerState(count = 90, fps = 30)
        state.scrubTo(0.5f)
        state.tick(FRAME_30)
        assertEquals(45, state.frame)
        state.scrubEnd()
        assertTrue(state.advancing)
        state.tick(FRAME_30)
        assertEquals(46, state.frame)
    }

    @Test fun aPausedVideoStaysPausedAfterSteppingAndScrubbing() {
        val state = VideoPlayerState(count = 90, fps = 30)
        state.step(-1)
        assertEquals(89, state.frame)
        state.scrubTo(0f)
        state.scrubEnd()
        state.tick(FRAME_30)
        assertEquals(0, state.frame)
        assertFalse(state.playing)
    }
}
