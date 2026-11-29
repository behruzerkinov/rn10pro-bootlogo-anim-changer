package dev.sweetlogostudio.app.core.anim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimTimingTest {
    @Test fun logoFrameNoLongerCaps() = assertEquals(10f, animMaxSec(10_000, 0), 0f)
    @Test fun longClipCapsAt60() = assertEquals(60f, animMaxSec(600_000, 0), 0f)
    @Test fun tinyClipNeverBelowMin() = assertEquals(0.5f, animMaxSec(200, 0), 0f)
    @Test fun startNearEndStillValid() = assertTrue(animMaxSec(10_000, 9_900) >= ANIM_MIN_SEC)
    @Test fun clampRespectsRange() {
        assertEquals(0.5f, clampAnimDuration(0.1f, 10_000, 0), 0f)
        assertEquals(10f, clampAnimDuration(30f, 10_000, 0), 0f)
    }
    @Test fun zeroDelayGifFramesUse100ms() = assertEquals(1000L, animatedDurationMs(List(10) { 0 }))
    @Test fun normalDelaysSummed() = assertEquals(400L, animatedDurationMs(listOf(40, 60, 300)))
    @Test fun defaultIsSixOrClip() {
        assertEquals(6f, defaultAnimSec(20_000), 0f)
        assertEquals(2f, defaultAnimSec(2_000), 0f)
    }
}
