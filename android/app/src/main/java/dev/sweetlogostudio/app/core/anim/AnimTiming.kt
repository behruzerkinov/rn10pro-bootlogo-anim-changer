package dev.sweetlogostudio.app.core.anim

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

const val ANIM_MIN_SEC = 0.5f
const val ANIM_MAX_SEC = 60f

/** Browser rule: frame delays of 10 ms or less are treated as 100 ms. */
fun effectiveFrameDelayMs(delayMs: Int): Int = if (delayMs <= 10) 100 else delayMs

/** Longest boot animation (seconds) that fits in the clip from [startMs], in 0.5 s steps. */
fun animMaxSec(clipMs: Long, startMs: Long): Float {
    val remainSec = (clipMs - startMs).coerceAtLeast(0L) / 1000f
    val stepped = floor(remainSec * 2f) / 2f
    return max(ANIM_MIN_SEC, min(ANIM_MAX_SEC, stepped))
}

fun clampAnimDuration(requestedSec: Float, clipMs: Long, startMs: Long): Float =
    requestedSec.coerceIn(ANIM_MIN_SEC, animMaxSec(clipMs, startMs))

fun animatedDurationMs(frameDelaysMs: List<Int>): Long =
    frameDelaysMs.sumOf { effectiveFrameDelayMs(it).toLong() }

fun defaultAnimSec(clipMs: Long): Float = min(6f, animMaxSec(clipMs, 0))

/** Source frame shown at [timeMs] given cumulative frame end times; wraps around the total duration. */
fun frameIndexAt(timeMs: Long, cumulativeEndsMs: LongArray): Int {
    val total = cumulativeEndsMs.last()
    val t = timeMs.coerceAtLeast(0L) % total
    val idx = cumulativeEndsMs.indexOfFirst { t < it }
    return if (idx < 0) cumulativeEndsMs.size - 1 else idx
}

/**
 * Source frames that must be rendered, in order, to go from [current] (-1 = nothing rendered yet)
 * to [target]. Frames are composited incrementally, so going forward renders only the new ones;
 * going backwards (loop wrap) restarts from frame 0.
 */
fun framesToRender(current: Int, target: Int): IntRange =
    if (target > current) (current + 1)..target
    else if (target == current) IntRange.EMPTY
    else 0..target
