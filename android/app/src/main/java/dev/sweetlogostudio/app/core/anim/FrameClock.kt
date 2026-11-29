package dev.sweetlogostudio.app.core.anim

/**
 * Frame to show [elapsedMs] after playback started. Loops modulo [count], or holds the last
 * frame when [loop] is false. Invalid fps/count/elapsed yields frame 0.
 *
 * Named `loopFrameIndexAt` because `frameIndexAt(Long, LongArray)` already exists in AnimTiming.kt.
 */
fun loopFrameIndexAt(elapsedMs: Long, fps: Int, count: Int, loop: Boolean): Int {
    if (fps <= 0 || count <= 0 || elapsedMs <= 0L) return 0
    val ticks = elapsedMs * fps / 1000L
    return if (loop) (ticks % count).toInt() else minOf(ticks, (count - 1).toLong()).toInt()
}
