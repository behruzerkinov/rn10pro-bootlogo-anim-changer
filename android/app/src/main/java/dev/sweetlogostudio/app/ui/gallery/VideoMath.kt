package dev.sweetlogostudio.app.ui.gallery

import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Pure frame/time maths of the viewer's video player. A playback `position` is measured in frames:
 * 3.5f is half way through frame 3. Boot animations loop, so it lives in [0, count).
 */

/** The speeds the speed button steps through. */
internal val VideoSpeeds = listOf(1f, 2f, 0.5f)

/** Longest step one clock tick may take, so playback never leaps after a stall or a pause. */
private const val MAX_TICK_NANOS = 100_000_000L

/** Keeps the end of the scrubber inside the last frame instead of wrapping to the first. */
private const val END_MARGIN = 0.01f

internal fun frameOfPosition(position: Float, count: Int): Int =
    if (count <= 0) 0 else position.toInt().coerceIn(0, count - 1)

/** Position [elapsedNanos] after [position] at [fps] times [speed], looping. */
internal fun advancePosition(position: Float, elapsedNanos: Long, fps: Int, speed: Float, count: Int): Float {
    if (count <= 0) return 0f
    if (fps <= 0 || elapsedNanos <= 0L) return position
    val next = position + elapsedNanos.coerceAtMost(MAX_TICK_NANOS) / 1e9f * fps * speed
    return if (next < count) next else next % count
}

/** Position for the scrubber at [fraction] (0..1) of the clip. */
internal fun positionAtFraction(fraction: Float, count: Int): Float =
    if (count <= 0) 0f else (fraction.coerceIn(0f, 1f) * count).coerceAtMost(count - END_MARGIN)

internal fun fractionOfPosition(position: Float, count: Int): Float =
    if (count <= 0) 0f else (position / count).coerceIn(0f, 1f)

/** [delta] frames from [frame], wrapping like the loop does. */
internal fun stepFrame(frame: Int, delta: Int, count: Int): Int =
    if (count <= 0) 0 else Math.floorMod(frame + delta, count)

internal fun nextSpeed(speed: Float): Float = VideoSpeeds[(VideoSpeeds.indexOf(speed) + 1) % VideoSpeeds.size]

internal fun speedLabel(speed: Float): String =
    if (speed == speed.toInt().toFloat()) "${speed.toInt()}×" else "$speed×"

/** Centre x of the playhead on a strip [width] wide; the playhead never leaves the strip. */
internal fun playheadX(fraction: Float, width: Float, headWidth: Float): Float =
    headWidth / 2f + fraction.coerceIn(0f, 1f) * (width - headWidth).coerceAtLeast(0f)

/** Inverse of [playheadX]: the fraction that puts the playhead under a finger at [x]. */
internal fun fractionAtX(x: Float, width: Float, headWidth: Float): Float {
    val travel = width - headWidth
    return if (travel <= 0f) 0f else ((x - headWidth / 2f) / travel).coerceIn(0f, 1f)
}

/** Thumbnails that fill a strip [width] wide at about [tileWidth] each. */
internal fun scrubberTileCount(width: Float, tileWidth: Float): Int =
    if (width <= 0f || tileWidth <= 0f) 0 else ceil(width / tileWidth - 0.001f).toInt().coerceAtLeast(1)

/** The frame each of [tiles] thumbnails shows: the one in the middle of the stretch it covers. */
internal fun scrubberFrames(tiles: Int, count: Int): List<Int> =
    if (tiles <= 0 || count <= 0) {
        emptyList()
    } else {
        List(tiles) { frameOfPosition((it + 0.5f) / tiles * count, count) }
    }

/** Elapsed and remaining whole seconds at [frame]; they always add up to the clip's length. */
internal fun videoSeconds(frame: Int, count: Int, fps: Int): Pair<Int, Int> {
    if (count <= 0 || fps <= 0) return 0 to 0
    val total = maxOf(1, (count.toFloat() / fps).roundToInt())
    val elapsed = (frame.coerceAtLeast(0) / fps).coerceAtMost(total)
    return elapsed to total - elapsed
}

/** "0:07", as iOS writes video times. */
internal fun timeLabel(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}
