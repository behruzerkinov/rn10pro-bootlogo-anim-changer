package dev.sweetlogostudio.app.ui.gallery

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.max
import kotlin.math.min

/**
 * Pure geometry for the gallery zoom. A picture is laid out once at its `base` rect; each animation
 * frame only asks which screen rect should be visible and turns that into one layer transform.
 */

/**
 * @property scale uniform layer scale, pivot = centre of the base rect
 * @property translation layer translation in screen px
 * @property clip visible part in the layer's own (unscaled) coordinates, origin = base top-left
 */
data class LayerFrame(val scale: Float, val translation: Offset, val clip: Rect)

/** Largest rect with [aspect] (width / height) centred inside [area]. */
fun fitRect(aspect: Float, area: Rect): Rect {
    if (aspect <= 0f || area.width <= 0f || area.height <= 0f) return area
    val w = min(area.width, area.height * aspect)
    val h = w / aspect
    val left = area.left + (area.width - w) / 2f
    val top = area.top + (area.height - h) / 2f
    return Rect(left, top, left + w, top + h)
}

/** Unclamped on purpose: a spring overshoot (t > 1) is what gives the open its small bounce. */
fun lerpRect(a: Rect, b: Rect, t: Float): Rect = Rect(
    a.left + (b.left - a.left) * t,
    a.top + (b.top - a.top) * t,
    a.right + (b.right - a.right) * t,
    a.bottom + (b.bottom - a.bottom) * t,
)

/**
 * Transform that makes the picture at [base] cover [visible] with a centred crop. At a square cell
 * this equals ContentScale.Crop; at [base] it is the identity.
 */
fun layerFrame(base: Rect, visible: Rect): LayerFrame {
    if (base.width <= 0f || base.height <= 0f) return LayerFrame(1f, Offset.Zero, Rect.Zero)
    val scale = max(visible.width / base.width, visible.height / base.height).coerceAtLeast(0.0001f)
    val cw = (visible.width / scale).coerceIn(0f, base.width)
    val ch = (visible.height / scale).coerceIn(0f, base.height)
    val left = (base.width - cw) / 2f
    val top = (base.height - ch) / 2f
    return LayerFrame(scale, visible.center - base.center, Rect(left, top, left + cw, top + ch))
}

/** [rect] scaled by [scale] about [anchor], then moved by [offset]. */
fun dragRect(rect: Rect, anchor: Offset, offset: Offset, scale: Float): Rect = Rect(
    anchor.x + (rect.left - anchor.x) * scale + offset.x,
    anchor.y + (rect.top - anchor.y) * scale + offset.y,
    anchor.x + (rect.right - anchor.x) * scale + offset.x,
    anchor.y + (rect.bottom - anchor.y) * scale + offset.y,
)

enum class DismissAxis { Down, FromLeft, FromRight }

private const val DOWN_RANGE = 0.5f
private const val SIDE_RANGE = 0.6f

/** How far a dismiss drag has gone, 0..1. */
fun dismissFraction(axis: DismissAxis, offset: Offset, viewport: Size): Float {
    val raw = when (axis) {
        DismissAxis.Down -> offset.y / (viewport.height * DOWN_RANGE)
        DismissAxis.FromLeft -> offset.x / (viewport.width * SIDE_RANGE)
        DismissAxis.FromRight -> -offset.x / (viewport.width * SIDE_RANGE)
    }
    return if (raw.isNaN()) 0f else raw.coerceIn(0f, 1f)
}

/** Component of a velocity (or offset) that points in the dismiss direction. */
fun along(axis: DismissAxis, v: Offset): Float = when (axis) {
    DismissAxis.Down -> v.y
    DismissAxis.FromLeft -> v.x
    DismissAxis.FromRight -> -v.x
}

private const val COMMIT_FRACTION = 0.22f
private const val COMMIT_FLING = 700f

fun shouldDismiss(fraction: Float, velocityAlong: Float): Boolean = when {
    velocityAlong > COMMIT_FLING -> true
    velocityAlong < -COMMIT_FLING -> false
    else -> fraction > COMMIT_FRACTION
}

private const val MAX_PROGRESS_VELOCITY = 12f

/**
 * Release velocity expressed as open-progress per second (negative = closing), so the close spring
 * starts at the speed the finger was moving toward the cell.
 */
fun progressVelocity(velocity: Offset, from: Offset, to: Offset): Float {
    val path = to - from
    val lengthSq = path.x * path.x + path.y * path.y
    if (lengthSq < 1f) return 0f
    val toward = (velocity.x * path.x + velocity.y * path.y) / lengthSq
    return -toward.coerceIn(0f, MAX_PROGRESS_VELOCITY)
}

/** Keeps a zoomed picture ([shown] is its unzoomed rect) covering the viewport where it can. */
fun clampPan(pan: Offset, zoom: Float, shown: Rect, viewport: Size): Offset {
    val maxX = max(0f, (shown.width * zoom - viewport.width) / 2f)
    val maxY = max(0f, (shown.height * zoom - viewport.height) / 2f)
    return Offset(pan.x.coerceIn(-maxX, maxX) + 0f, pan.y.coerceIn(-maxY, maxY) + 0f)
}
