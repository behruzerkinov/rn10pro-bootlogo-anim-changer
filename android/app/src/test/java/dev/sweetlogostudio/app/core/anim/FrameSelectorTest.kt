package dev.sweetlogostudio.app.core.anim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameSelectorTest {
    /** Feeds source pts in order and returns, per output frame, the source index it got. */
    private fun run(source: LongArray, targets: LongArray): List<Int> {
        val selector = FrameSelector(targets)
        val out = ArrayList<Int>()
        for (i in source.indices) {
            val next = source.getOrNull(i + 1)
            val range = selector.claim(source[i], next)
            if (!range.isEmpty()) {
                assertEquals("ranges must be contiguous", out.size, range.first)
                repeat(range.count()) { out.add(i) }
            }
        }
        assertTrue(selector.done)
        return out
    }

    private fun times(count: Int, fps: Int, startUs: Long = 0L) =
        LongArray(count) { startUs + it * 1_000_000L / fps }

    @Test
    fun sameRateKeepsEveryFrameOnceInOrder() {
        assertEquals((0 until 90).toList(), run(times(90, 30), times(90, 30)))
    }

    @Test
    fun halfRateSkipsEveryOtherFrame() {
        assertEquals(listOf(0, 2, 4, 6, 8), run(times(10, 30), times(5, 15)))
    }

    @Test
    fun doubleRateRepeatsFrames() {
        // A target half way between two frames goes to the earlier one.
        assertEquals(listOf(0, 0, 1, 1, 2, 2), run(times(3, 30), times(6, 60)))
    }

    @Test
    fun picksTheClosestFrame() {
        assertEquals(listOf(1, 2), run(longArrayOf(0, 100, 200), longArrayOf(60, 160)))
    }

    @Test
    fun targetsPastTheEndHoldTheLastFrame() {
        assertEquals(listOf(0, 1, 2, 2, 2), run(times(3, 10), times(5, 10)))
    }

    @Test
    fun targetsBeforeTheFirstFrameUseIt() {
        assertEquals(listOf(0, 0), run(longArrayOf(500, 600), longArrayOf(0, 100)))
    }

    @Test
    fun framesBeforeTheStartAreSkipped() {
        assertEquals(listOf(30, 31, 32), run(times(60, 30), times(3, 30, startUs = 1_000_000L)))
    }
}
