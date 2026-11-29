package dev.sweetlogostudio.app.ui.motion

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import kotlin.math.pow

const val PLUS_EXPAND_MS = 350
const val PLUS_COLLAPSE_MS = 290
const val TAB_EXIT_MS = 160

val DecelerateEasing: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

/** Custom iOS-style ease-in-out curve for state, sheet, and component transitions. */
val IosEaseInOut: Easing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

/** Standard iOS-style ease-in-out tween spec. */
fun <T> iosEaseInOut(durationMs: Int = 260): TweenSpec<T> =
    tween(durationMillis = durationMs, easing = IosEaseInOut)

private const val PLUS_START_SCALE = 0.37f
private const val TAB_EXIT_OFFSET = -0.70f
private const val TAB_EXIT_POWER = 2.3
private const val UNDERLAY_OFFSET = -0.30f
private const val SWIPE_PROGRESS_THRESHOLD = 0.35f
private const val SWIPE_VELOCITY_FACTOR = 0.6f
private const val SHEET_DRAG_FACTOR = 0.3f
private const val SHEET_FLING_VELOCITY = 1500f
private const val PLUS_ALPHA_END = 0.25f
private const val PLUS_CIRCLE_FADE_END = 0.5f

private fun clamp01(v: Float): Float = v.coerceIn(0f, 1f)

/**
 * Scale of the "+" page: 0.37 at t=0 rising to 1.0 at t=1.
 * Curve is a quartic ease-out, p(t) = 1 - (1 - t)^4: monotonic, no overshoot,
 * and it lags the decelerate curve so that p(82/350) ~ 0.66 and p(123/350) ~ 0.82.
 */
fun plusPageScale(t: Float): Float {
    val p = easeOutQuartic(clamp01(t))
    return PLUS_START_SCALE + (1f - PLUS_START_SCALE) * p
}

/**
 * Opacity of the "+" page: 0 at t=0 to 1 at t=1, using DecelerateEasing.
 * Reaches ~0.87 by t=0.25, so it is >= 0.6 there.
 */
fun plusPageAlpha(t: Float): Float = DecelerateEasing.transform(clamp01(t))

/** Opacity of the "+" circle: 1 at t=0 fading to 0 by t=0.5. */
fun plusCircleAlpha(t: Float): Float = 1f - clamp01(t / PLUS_CIRCLE_FADE_END)

/**
 * Horizontal offset (fraction of width) of the exiting tab: 0 to -0.70.
 * Curve is an ease-in power ramp, p(u) = u^2.3 with u = t / (TAB_EXIT_MS / PLUS_EXPAND_MS),
 * clamped to 1 from u = 1 onward. The exit accelerates, matching the reference
 * (-0.03, -0.15, -0.40, -0.70 at 41, 82, 123, 164 ms of the 350 ms expand).
 */
fun tabExitOffsetFraction(t: Float): Float {
    val end = TAB_EXIT_MS.toFloat() / PLUS_EXPAND_MS
    val u = clamp01(t / end)
    return TAB_EXIT_OFFSET * u.toDouble().pow(TAB_EXIT_POWER).toFloat()
}

/** Ease-out quartic: 1 - (1 - t)^4. Input must already be in 0..1. */
private fun easeOutQuartic(t: Float): Float {
    val inv = 1f - t
    return 1f - inv * inv * inv * inv
}

/** Whether a swipe-back gesture should complete on release. */
fun swipeBackShouldComplete(progress: Float, velocityPxPerSec: Float, widthPx: Float): Boolean {
    val flingThreshold = SWIPE_VELOCITY_FACTOR * widthPx
    if (velocityPxPerSec < -flingThreshold) return false
    return clamp01(progress) > SWIPE_PROGRESS_THRESHOLD || velocityPxPerSec > flingThreshold
}

/** Horizontal offset (fraction of width) of the underlay during swipe-back: -0.30 at progress 0, 0 at progress 1. */
fun swipeBackUnderlayOffsetFraction(progress: Float): Float =
    UNDERLAY_OFFSET * (1f - clamp01(progress))

/** Collapse amount of the large title: 0 when unscrolled, 1 once scrolled across the collapse range. */
fun largeTitleCollapse(scrollPx: Float, collapseRangePx: Float): Float {
    if (collapseRangePx <= 0f) return if (scrollPx > 0f) 1f else 0f
    return clamp01(scrollPx / collapseRangePx)
}

/** Whether a dragged sheet should be dismissed on release. */
fun sheetShouldDismiss(dragPx: Float, sheetHeightPx: Float, velocityPxPerSec: Float): Boolean =
    dragPx > SHEET_DRAG_FACTOR * sheetHeightPx || velocityPxPerSec > SHEET_FLING_VELOCITY
