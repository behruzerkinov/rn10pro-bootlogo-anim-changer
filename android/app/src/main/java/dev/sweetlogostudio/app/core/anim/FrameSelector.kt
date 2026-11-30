package dev.sweetlogostudio.app.core.anim

/**
 * Hands each output time to the source frame closest to it, while the source is decoded once from
 * front to back. [targetsUs] must not decrease. Times past the last frame stay on it.
 */
internal class FrameSelector(private val targetsUs: LongArray) {
    private var next = 0

    val done: Boolean get() = next >= targetsUs.size

    /**
     * The outputs that show the frame at [ptsUs], given that the frame after it is at [nextPtsUs]
     * (null when this is the last one). Call once per source frame, in presentation order.
     */
    fun claim(ptsUs: Long, nextPtsUs: Long?): IntRange {
        val from = next
        // Half-way goes to the earlier frame; the 2 absorbs times truncated to whole microseconds.
        while (!done && (nextPtsUs == null || targetsUs[next] * 2 <= ptsUs + nextPtsUs + 2)) next++
        return from until next
    }
}
