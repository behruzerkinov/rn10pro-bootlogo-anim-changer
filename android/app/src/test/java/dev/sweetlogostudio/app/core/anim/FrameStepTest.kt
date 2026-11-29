package dev.sweetlogostudio.app.core.anim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameStepTest {
    // 10 frames x 100 ms = 1000 ms loop
    private val ends = LongArray(10) { (it + 1) * 100L }

    @Test fun indexMapsAndWraps() {
        assertEquals(0, frameIndexAt(0, ends))
        assertEquals(0, frameIndexAt(99, ends))
        assertEquals(1, frameIndexAt(100, ends))
        assertEquals(9, frameIndexAt(999, ends))
        assertEquals(0, frameIndexAt(1000, ends))
        assertEquals(3, frameIndexAt(2350, ends))
    }

    @Test fun firstRenderStartsAtZero() = assertEquals(listOf(0, 1, 2), framesToRender(-1, 2).toList())

    @Test fun forwardRendersOnlyNewFrames() {
        assertEquals(listOf(3, 4), framesToRender(2, 4).toList())
        assertTrue(framesToRender(4, 4).toList().isEmpty())
    }

    @Test fun wrapRestartsFromZero() = assertEquals(listOf(0, 1), framesToRender(9, 1).toList())

    @Test fun sequentialSamplingIsLinearPerLoop() {
        // 30 fps output over 3 loops of a 10-frame/1 s source: total renders must be O(frames), not O(n^2)
        var cur = -1
        var renders = 0
        var prevTarget = -1
        var wraps = 0
        for (i in 0 until 90) {
            val target = frameIndexAt(i * 1000L / 30, ends)
            if (target < prevTarget) wraps++
            prevTarget = target
            renders += framesToRender(cur, target).count()
            cur = target
        }
        assertEquals(2, wraps)
        assertEquals(30, renders) // 10 frames x 3 loops
    }
}
