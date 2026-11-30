package dev.sweetlogostudio.app.ui.gallery

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * Pure maths of the viewer's filmstrip scrubber. A strip `position` is measured in items: 3f means
 * item 3 is centred, 3.5f means the centre line is half way to item 4.
 */

/**
 * Sizes in px. [thumb] and [gap] are the uniform, collapsed strip; when expanded the centred thumb
 * grows by [extraWidth] and gets [extraMargin] of breathing room on each side.
 */
data class FilmstripMetrics(
    val thumb: Float,
    val gap: Float,
    val extraWidth: Float,
    val extraMargin: Float,
) {
    /** Finger travel per item. */
    val pitch: Float get() = thumb + gap
}

/**
 * Centre of item [index] relative to the strip's centre line. [expansion] is 0 (collapsed, so the
 * strip moves exactly 1:1 with [position]) to 1 (settled). The centred point never moves with
 * [expansion]; the extra room is split between the two sides of it.
 */
fun thumbOffset(index: Int, position: Float, expansion: Float, m: FilmstripMetrics): Float {
    val d = index - position
    return d * m.pitch + expansion * (m.extraWidth / 2f + m.extraMargin) * d.coerceIn(-1f, 1f)
}

/** Width of item [index]: the extra width passes continuously from one item to the next. */
fun thumbWidth(index: Int, position: Float, expansion: Float, m: FilmstripMetrics): Float =
    m.thumb + expansion * m.extraWidth * (1f - abs(index - position)).coerceAtLeast(0f)

/** Items that can reach into a strip extending [halfWidth] to each side of its centre line. */
fun visibleThumbs(position: Float, halfWidth: Float, m: FilmstripMetrics, count: Int): IntRange {
    if (count <= 0 || m.pitch <= 0f) return IntRange.EMPTY
    val reach = halfWidth / m.pitch + 1f
    return floor(position - reach).toInt().coerceAtLeast(0)..ceil(position + reach).toInt().coerceAtMost(count - 1)
}

/** The thumb under [x] (relative to the centre line), or null well outside the ends of the strip. */
fun thumbAt(x: Float, position: Float, expansion: Float, m: FilmstripMetrics, count: Int): Int? {
    var best: Int? = null
    var bestDistance = m.pitch / 2f
    for (i in visibleThumbs(position, abs(x) + m.pitch, m, count)) {
        // Distance to the thumb's edge; negative inside it.
        val distance = abs(x - thumbOffset(i, position, expansion, m)) - thumbWidth(i, position, expansion, m) / 2f
        if (distance <= bestDistance) {
            best = i
            bestDistance = distance
        }
    }
    return best
}

private const val CENTRE_HYSTERESIS = 0.05f

/**
 * The item that counts as centred. It changes just past the midpoint between two thumbs, so finger
 * noise on the boundary cannot make the main picture flicker. [previous] is -1 when there is none.
 */
fun centredIndex(position: Float, previous: Int, count: Int): Int {
    if (count <= 0) return 0
    if (previous in 0 until count && abs(position - previous) <= 0.5f + CENTRE_HYSTERESIS) return previous
    return position.roundToInt().coerceIn(0, count - 1)
}

/** How far (in items) the strip can be pulled past either end. */
private const val OVERSCROLL_LIMIT = 3f
private const val OVERSCROLL_STIFFNESS = 0.55f

private fun resist(over: Float): Float =
    OVERSCROLL_LIMIT * (1f - 1f / (over * OVERSCROLL_STIFFNESS / OVERSCROLL_LIMIT + 1f))

private fun unresist(shown: Float): Float {
    val y = shown.coerceAtMost(OVERSCROLL_LIMIT * 0.95f)
    return OVERSCROLL_LIMIT / OVERSCROLL_STIFFNESS * (1f / (1f - y / OVERSCROLL_LIMIT) - 1f)
}

/** Position shown for a finger that has dragged to [raw]: 1:1 inside the list, resisting outside. */
fun rubberBand(raw: Float, count: Int): Float {
    val last = (count - 1).coerceAtLeast(0).toFloat()
    return when {
        raw < 0f -> -resist(-raw)
        raw > last -> last + resist(raw - last)
        else -> raw
    }
}

/** Inverse of [rubberBand], for grabbing a strip that is still bouncing back. */
fun unrubberBand(shown: Float, count: Int): Float {
    val last = (count - 1).coerceAtLeast(0).toFloat()
    return when {
        shown < 0f -> -unresist(-shown)
        shown > last -> last + unresist(shown - last)
        else -> shown
    }
}

/** Seconds of the natural deceleration: a fling carries about velocity times this. */
private const val DECAY_TAU = 0.32f
private const val MIN_DECAY_TAU = 0.06f

/** Items per second below which a release just snaps to the nearest thumb. */
private const val MIN_FLING = 1.2f

/**
 * @property target the thumb the strip will rest on
 * @property decayTau time constant of an exponential glide that starts at the finger's velocity and
 *   ends exactly on [target]; null when only the snap spring is needed
 */
data class FlingPlan(val target: Int, val decayTau: Float?)

fun flingPlan(position: Float, velocity: Float, count: Int): FlingPlan {
    val last = (count - 1).coerceAtLeast(0)
    val nearest = position.roundToInt().coerceIn(0, last)
    if (abs(velocity) < MIN_FLING) return FlingPlan(nearest, null)
    val target = (position + velocity * DECAY_TAU).roundToInt().coerceIn(0, last)
    // Past an end, or about to hit one hard: the spring takes over and gives the bounce.
    if (position < 0f || position > last) return FlingPlan(target, null)
    val tau = (target - position) / velocity
    return FlingPlan(target, tau.takeIf { it >= MIN_DECAY_TAU })
}

/**
 * Start velocity for the snap spring (critically damped, natural frequency [omega]) covering
 * [distance] to its target. A fast approach keeps its speed; the part that would carry it past the
 * target is limited to [bounce] items per second, so the overshoot stays small.
 */
fun snapVelocity(velocity: Float, distance: Float, omega: Float, bounce: Float): Float {
    val toward = if (velocity * distance > 0f) omega * abs(distance) else 0f
    return velocity.coerceIn(-(bounce + toward), bounce + toward)
}

/** [center] first, then outwards: the order thumbnails are decoded in. */
fun preloadOrder(center: Int, count: Int, radius: Int): List<Int> {
    if (count <= 0) return emptyList()
    val c = center.coerceIn(0, count - 1)
    return buildList {
        add(c)
        for (step in 1..radius) {
            if (c + step < count) add(c + step)
            if (c - step >= 0) add(c - step)
        }
    }
}

/** Left, top, width and height of the centred crop of a picture that fills [dstWidth] x [dstHeight]. */
fun cropSource(imageWidth: Int, imageHeight: Int, dstWidth: Float, dstHeight: Float): IntArray {
    if (imageWidth <= 0 || imageHeight <= 0 || dstWidth <= 0f || dstHeight <= 0f) {
        return intArrayOf(0, 0, imageWidth.coerceAtLeast(0), imageHeight.coerceAtLeast(0))
    }
    val scale = maxOf(dstWidth / imageWidth, dstHeight / imageHeight)
    val w = (dstWidth / scale).roundToInt().coerceIn(1, imageWidth)
    val h = (dstHeight / scale).roundToInt().coerceIn(1, imageHeight)
    return intArrayOf((imageWidth - w) / 2, (imageHeight - h) / 2, w, h)
}

// ---- the main picture's mini transition ----

/** Adds [layer] on top, keeping at most [max]; the oldest goes first. */
fun <T> MutableList<T>.pushLayer(layer: T, max: Int) {
    add(layer)
    while (size > max) removeAt(0)
}

/** Once [layer] is fully opaque, nothing under it can be seen any more. */
fun <T> MutableList<T>.dropBelow(layer: T) {
    repeat(indexOf(layer).coerceAtLeast(0)) { removeAt(0) }
}

private const val INCOMING_SCALE = 0.975f

/**
 * Opacity of one layer of the crossfade. The bottom layer is always opaque, so the page never shows
 * through. A layer of a different shape than the one on [topFade] would peek out around it, so it
 * fades out instead.
 */
fun layerAlpha(isBottom: Boolean, fade: Float, sameShapeAsTop: Boolean, topFade: Float): Float {
    val own = if (isBottom) 1f else fade.coerceIn(0f, 1f)
    return if (sameShapeAsTop) own else own * (1f - topFade.coerceIn(0f, 1f))
}

/** The incoming picture grows very slightly into place. */
fun layerScale(isBottom: Boolean, fade: Float): Float =
    if (isBottom) 1f else INCOMING_SCALE + (1f - INCOMING_SCALE) * fade.coerceIn(0f, 1f)
