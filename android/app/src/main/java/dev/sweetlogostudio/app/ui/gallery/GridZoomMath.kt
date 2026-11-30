package dev.sweetlogostudio.app.ui.gallery

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.math.max

/**
 * Pure maths for the pinch that changes the grid density. The whole zoom is described by one number,
 * the on-screen size of the cell under the fingers; both grid layers are fitted to that cell.
 */

/** Column counts a pinch steps through, biggest tiles first. */
internal val ZoomColumns = listOf(1, 2, 3, 4)

internal const val DEFAULT_COLUMNS = 3

/** The next density with bigger tiles, or null at the end. */
internal fun fewerColumns(columns: Int): Int? = ZoomColumns.lastOrNull { it < columns }

/** The next density with smaller tiles, or null at the end. */
internal fun moreColumns(columns: Int): Int? = ZoomColumns.firstOrNull { it > columns }

/** The densities one pinch can reach from [columns]: one step either way, never further. */
internal fun reachableColumns(columns: Int): IntRange =
    (fewerColumns(columns) ?: columns)..(moreColumns(columns) ?: columns)

internal fun cellWidth(gridWidth: Float, columns: Int, gap: Float): Float =
    (gridWidth - (columns - 1) * gap) / columns

/**
 * The anchor cell's size for a pinch asking for [raw] from a grid of [columns]. It stops dead at
 * the neighbouring densities: nothing stretches past the step and springs back.
 */
internal fun pinchSize(raw: Float, columns: Int, gridWidth: Float, gap: Float): Float {
    val reach = reachableColumns(columns)
    return raw.coerceIn(cellWidth(gridWidth, reach.last, gap), cellWidth(gridWidth, reach.first, gap))
}

/**
 * The cell size to draw. A pinch runs between [resting] and [nominal], the target density's exact
 * cell width, but the grid lays cells out in whole pixels ([laidOut]): the way travelled is mapped
 * onto that, so a pinch at its limit shows the final layout to the pixel. Without a target the cell
 * stays as it is.
 */
internal fun laidOutSize(size: Float, resting: Float, nominal: Float?, laidOut: Float?): Float =
    if (nominal == null || laidOut == null) {
        resting
    } else {
        resting + zoomFraction(size, resting, nominal).coerceIn(0f, 1f) * (laidOut - resting)
    }

/** How far a cell of [size] has gone from [from] to [to]. */
internal fun zoomFraction(size: Float, from: Float, to: Float): Float =
    if (abs(to - from) < 0.5f) 0f else (size - from) / (to - from)

/**
 * Where the anchor cell appears. [point] (inside [from]) is the spot under the fingers; [to] is the
 * same cell in the layout being zoomed to, or null when there is none. The spot keeps its relative
 * place in the cell and slides to where it ends up in [to]; the finger travel [pan] fades out on the
 * way, so at [to] the result is exactly [to].
 */
internal fun anchoredRect(from: Rect, point: Offset, to: Rect?, size: Float, pan: Offset): Rect {
    val u = if (from.width > 0f) (point.x - from.left) / from.width else 0.5f
    val v = if (from.height > 0f) (point.y - from.top) / from.height else 0.5f
    val f = if (to == null) 0f else zoomFraction(size, from.width, to.width)
    val end = if (to == null) point else Offset(to.left + u * to.width, to.top + v * to.height)
    val spot = point + (end - point) * f + pan * (1f - f).coerceIn(0f, 1f)
    val left = spot.x - u * size
    val top = spot.y - v * size
    return Rect(left, top, left + size, top + size)
}

/** Layer transform (pivot = top-left corner) that draws the rect [from] at [shown]. */
data class LayerPlacement(val scale: Float, val translation: Offset)

internal val IdentityPlacement = LayerPlacement(1f, Offset.Zero)

internal fun layerPlacement(from: Rect, shown: Rect): LayerPlacement {
    if (from.width <= 0f) return IdentityPlacement
    val scale = shown.width / from.width
    return LayerPlacement(scale, shown.topLeft - from.topLeft * scale)
}

private const val FADE_FROM = 0.1f
private const val FADE_TO = 0.9f

/** Opacity of the incoming layer at [fraction]: smooth, and settled a little before both ends. */
internal fun crossfade(fraction: Float): Float {
    val t = ((fraction - FADE_FROM) / (FADE_TO - FADE_FROM)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Seconds of release velocity added to the position when choosing where to snap. */
private const val PROJECTION = 0.12f

/** True when a release at [fraction], moving [velocity] fractions per second, snaps to the target. */
internal fun settlesOnTarget(fraction: Float, velocity: Float): Boolean =
    fraction + velocity * PROJECTION > 0.5f

/** Index into [rects] of the one containing, or else nearest to, [point]; -1 when empty. */
internal fun nearestRect(point: Offset, rects: List<Rect>): Int {
    var best = -1
    var distance = Float.MAX_VALUE
    rects.forEachIndexed { i, r ->
        val dx = max(0f, max(r.left - point.x, point.x - r.right))
        val dy = max(0f, max(r.top - point.y, point.y - r.bottom))
        val d = dx * dx + dy * dy
        if (d < distance) {
            best = i
            distance = d
        }
    }
    return best
}

/**
 * Initial scroll offset of the target grid that puts the anchor cell, [size] big there, so that the
 * spot under the fingers keeps its height on screen. [beforePadding] is the grid's top padding.
 */
internal fun anchorScrollOffset(from: Rect, point: Offset, size: Float, beforePadding: Int): Int {
    val v = if (from.height > 0f) (point.y - from.top) / from.height else 0.5f
    return Math.round(beforePadding - (point.y - v * size))
}
