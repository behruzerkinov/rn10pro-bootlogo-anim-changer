package dev.sweetlogostudio.app.ui.gallery

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridLayoutInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Size change (as a ratio) before a two-finger touch counts as a zoom. */
private const val START_SLOP = 0.012f
private const val SIZE_THRESHOLD_PX = 0.5f

private val SizeSpring = spring<Float>(dampingRatio = 1f, stiffness = 380f, visibilityThreshold = SIZE_THRESHOLD_PX)
private val PanSpring = spring<Float>(dampingRatio = 1f, stiffness = 380f, visibilityThreshold = 0.002f)

/** The cell the zoom hangs on: its rect in the resting grid and the spot under the fingers. */
internal class ZoomAnchor(val index: Int, val columns: Int, val rect: Rect, val point: Offset)

/** The second, inert grid being crossfaded to. Both grids hold the same items at the same indices. */
internal class ZoomTarget(val columns: Int, val state: LazyGridState)

private fun LazyGridLayoutInfo.rectOf(item: LazyGridItemInfo): Rect {
    val left = item.offset.x.toFloat()
    val top = (item.offset.y - viewportStartOffset).toFloat()
    return Rect(left, top, left + item.size.width, top + item.size.height)
}

/**
 * Live pinch zoom between grid densities. While it runs, the resting grid and a [target] grid are
 * both fitted to the anchor cell by layer transforms; [anchor] and [target] change at most a few
 * times per gesture, and everything that changes per frame is read in layer blocks only.
 *
 * A zoom ends by handing the target's scroll position to the resting grid, which then takes the new
 * column count underneath the target; the target is removed once that layout has been drawn.
 */
@Stable
internal class GridZoomState(
    private val scope: CoroutineScope,
    private val grid: LazyGridState,
    private val columns: () -> Int,
    private val onColumns: (Int) -> Unit,
) {
    var gapPx = 0f

    /** Which grid keys are pictures; headers are never anchors. */
    var isTile: (Any) -> Boolean = { false }

    var anchor by mutableStateOf<ZoomAnchor?>(null)
        private set
    var target by mutableStateOf<ZoomTarget?>(null)
        private set

    /** The resting grid is taking over from the target. */
    private var committing by mutableStateOf(false)

    /** Anything is zooming: item animations must be off. */
    val running: Boolean get() = anchor != null

    val targetOnTop: Boolean
        get() {
            val a = anchor ?: return false
            val t = target ?: return false
            return committing || t.columns < a.columns
        }

    /** On-screen size of the anchor cell; never past a neighbouring density. */
    private var size by mutableFloatStateOf(0f)
    private var pan by mutableStateOf(Offset.Zero)

    /** Size the fingers ask for, held to the limits so turning back answers at once. */
    private var raw = 0f

    /** Finger zoom collected while there is no anchor yet. */
    private var carry = 1f

    private var settleJob: Job? = null

    /** The density a release is springing to; null when it springs back. */
    private var settlingOn: ZoomTarget? = null
    private var handoffJob: Job? = null
    private val tracker = VelocityTracker()

    private val width: Float get() = grid.layoutInfo.viewportSize.width.toFloat()
    private fun widthOf(columns: Int): Float = cellWidth(width, columns, gapPx)
    private fun limited(value: Float, from: Int): Float = pinchSize(value, from, width, gapPx)

    /**
     * Two fingers are down. A zoom on its way to a new density is finished first, so this gesture
     * steps from there; one on its way back is caught where it is.
     */
    fun start() {
        val arriving = settlingOn?.takeIf { settleJob?.isActive == true }
        settleJob?.cancel()
        settlingOn = null
        tracker.resetTracking()
        if (committing) return
        carry = 1f
        if (arriving != null) {
            commit(arriving)
            return
        }
        if (anchor != null) raw = size
    }

    fun pinch(centroid: Offset, zoomChange: Float, move: Offset, timeMillis: Long) {
        if (zoomChange <= 0f || !zoomChange.isFinite()) return
        if (committing) {
            carry *= zoomChange
            return
        }
        var current = anchor
        if (current == null) {
            carry *= zoomChange
            if (abs(carry - 1f) < START_SLOP) return
            current = anchorAt(centroid) ?: return
            anchor = current
            pan = Offset.Zero
            raw = current.rect.width * carry
            carry = 1f
            tracker.resetTracking()
        } else {
            raw *= zoomChange
            pan += move
        }
        raw = limited(raw, current.columns)
        tracker.addPosition(timeMillis, Offset(raw, 0f))
        size = raw
        retarget(current)
    }

    private fun retarget(from: ZoomAnchor) {
        val resting = from.rect.width
        val wanted = when {
            raw > resting -> fewerColumns(from.columns)
            raw < resting -> moreColumns(from.columns)
            else -> return
        }
        if (wanted == null) {
            target = null
            return
        }
        if (target?.columns != wanted) {
            val offset = anchorScrollOffset(from.rect, from.point, widthOf(wanted), grid.layoutInfo.beforeContentPadding)
            target = ZoomTarget(wanted, LazyGridState(from.index, offset))
        }
    }

    /** The fingers lifted: spring to the nearer density, carrying the pinch velocity. */
    fun release() {
        if (committing) return
        val from = anchor ?: return
        val next = target
        val resting = from.rect.width
        val destination = next?.let { widthOf(it.columns) }
        val speed = tracker.calculateVelocity().x
        val commits = destination != null &&
            settlesOnTarget(zoomFraction(size, resting, destination), speed / (destination - resting))
        settleJob?.cancel()
        settlingOn = if (commits) next else null
        settleJob = scope.launch {
            coroutineScope {
                if (!commits) {
                    val fromPan = pan
                    launch { Animatable(1f, 0.002f).animateTo(0f, PanSpring) { pan = fromPan * value } }
                }
                val start = size
                val goal = if (commits && destination != null) destination else resting
                // A fast release must not carry the grid past where it is going.
                Animatable(start, SIZE_THRESHOLD_PX).animateTo(goal, SizeSpring, speed) {
                    size = value.coerceIn(minOf(start, goal), maxOf(start, goal))
                }
                size = goal
            }
            if (commits && next != null) commit(next) else clear()
        }
    }

    /** Drops a zoom at once (the items changed, or the tab was left). */
    fun cancel() {
        settleJob?.cancel()
        settlingOn = null
        handoffJob?.cancel()
        carry = 1f
        clear()
    }

    private fun commit(next: ZoomTarget) {
        committing = true
        carry = 1f
        onColumns(next.columns)
        grid.requestScrollToItem(next.state.firstVisibleItemIndex, next.state.firstVisibleItemScrollOffset)
        handoffJob?.cancel()
        handoffJob = scope.launch {
            // One frame lays the resting grid out in its new density, one draws it.
            withFrameNanos { }
            withFrameNanos { }
            clear()
        }
    }

    private fun clear() {
        target = null
        anchor = null
        committing = false
    }

    private fun anchorAt(point: Offset): ZoomAnchor? {
        val info = grid.layoutInfo
        val tiles = info.visibleItemsInfo.filter { isTile(it.key) }
        val rects = tiles.map { info.rectOf(it) }
        val at = nearestRect(point, rects)
        if (at < 0) return null
        val rect = rects[at]
        val inside = Offset(point.x.coerceIn(rect.left, rect.right), point.y.coerceIn(rect.top, rect.bottom))
        return ZoomAnchor(tiles[at].index, columns(), rect, inside)
    }

    /** The anchor cell in the target grid; null until that grid has been laid out. */
    private fun targetRect(next: ZoomTarget): Rect? {
        val index = anchor?.index ?: return null
        val info = next.state.layoutInfo
        return info.visibleItemsInfo.firstOrNull { it.index == index }?.let { info.rectOf(it) }
    }

    /** Layer block of the resting grid. */
    fun applyResting(layer: GraphicsLayerScope) {
        val from = anchor
        if (from == null || committing) {
            layer.place(IdentityPlacement, 1f)
            return
        }
        val next = target
        val to = next?.let { targetRect(it) }
        // With nowhere to zoom to (1 or 4 columns, pushing further) the grid holds still.
        val travel = if (next == null) Offset.Zero else pan
        val shown = onScreen(from, next, to)
        val placement = layerPlacement(from.rect, anchoredRect(from.rect, from.point, to, shown, travel))
        // Zooming out, the resting grid is on top and fades away.
        val alpha = if (next != null && to != null && next.columns > from.columns) {
            1f - crossfade(zoomFraction(shown, from.rect.width, to.width))
        } else {
            1f
        }
        layer.place(placement, alpha)
    }

    /** Layer block of the target grid. */
    fun applyTarget(layer: GraphicsLayerScope, next: ZoomTarget) {
        if (committing) {
            layer.place(IdentityPlacement, 1f)
            return
        }
        val from = anchor
        val to = targetRect(next)
        if (from == null || to == null) {
            layer.place(IdentityPlacement, 0f)
            return
        }
        val shown = onScreen(from, next, to)
        val placement = layerPlacement(to, anchoredRect(from.rect, from.point, to, shown, pan))
        val alpha = if (next.columns < from.columns) crossfade(zoomFraction(shown, from.rect.width, to.width)) else 1f
        layer.place(placement, alpha)
    }

    private fun onScreen(from: ZoomAnchor, next: ZoomTarget?, to: Rect?): Float =
        laidOutSize(size, from.rect.width, next?.let { widthOf(it.columns) }, to?.width)

    private fun GraphicsLayerScope.place(placement: LayerPlacement, opacity: Float) {
        transformOrigin = TransformOrigin(0f, 0f)
        scaleX = placement.scale
        scaleY = placement.scale
        translationX = placement.translation.x
        translationY = placement.translation.y
        alpha = opacity
    }
}

/**
 * Two-finger zoom over the grid. Runs in the Initial pass, ahead of the grid, its tiles and the tab
 * pager around it: from the second finger until the last one lifts, every change is consumed, so
 * nothing scrolls, pages, taps or long-presses. One finger is left alone.
 */
internal fun Modifier.gridPinch(zoom: GridZoomState, enabled: () -> Boolean): Modifier = pointerInput(zoom) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var claimed = false
        var pinching = false
        // One gesture, one step: once a finger of the pair lifts, nothing more until all are up.
        var spent = false
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val fingers = event.changes.count { it.pressed }
                if (fingers >= 2 && !spent && (claimed || enabled())) {
                    claimed = true
                    if (!pinching) {
                        pinching = true
                        zoom.start()
                    }
                    val centroid = event.calculateCentroid()
                    if (centroid.isSpecified) {
                        zoom.pinch(centroid, event.calculateZoom(), event.calculatePan(), event.changes.first().uptimeMillis)
                    }
                } else if (pinching && fingers < 2) {
                    pinching = false
                    spent = true
                    zoom.release()
                }
                if (claimed) event.changes.forEach { it.consume() }
                if (fingers == 0) break
            }
        } finally {
            if (pinching) zoom.release()
        }
    }
}
