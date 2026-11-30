package dev.sweetlogostudio.app.ui.motion

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween

val DecelerateEasing: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

/** Custom iOS-style ease-in-out curve for state, sheet, and component transitions. */
val IosEaseInOut: Easing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

/** Standard iOS-style ease-in-out tween spec. */
fun <T> iosEaseInOut(durationMs: Int = 260): TweenSpec<T> =
    tween(durationMillis = durationMs, easing = IosEaseInOut)

private const val UNDERLAY_OFFSET = -0.30f
private const val SWIPE_PROGRESS_THRESHOLD = 0.35f
private const val SWIPE_VELOCITY_FACTOR = 0.6f
private const val SHEET_DRAG_FACTOR = 0.3f
private const val SHEET_FLING_VELOCITY = 1500f

private fun clamp01(v: Float): Float = v.coerceIn(0f, 1f)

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
