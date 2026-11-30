package dev.sweetlogostudio.app.ui.gallery

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private const val PROGRESS_THRESHOLD = 0.0008f

/** Small, visible bounce (about 2 % overshoot) on the way in. */
private val OpenSpring = spring(dampingRatio = 0.78f, stiffness = 340f, visibilityThreshold = PROGRESS_THRESHOLD)

/** Settles into the cell without a noticeable bounce. */
private val CloseSpring = spring(dampingRatio = 0.88f, stiffness = 380f, visibilityThreshold = PROGRESS_THRESHOLD)

private val ReturnSpring = spring(dampingRatio = 0.82f, stiffness = 420f, visibilityThreshold = Offset(0.5f, 0.5f))
private val ChromeSpring = spring(dampingRatio = 1f, stiffness = 500f, visibilityThreshold = PROGRESS_THRESHOLD)
private val ZoomSpring = spring(dampingRatio = 0.86f, stiffness = 380f, visibilityThreshold = 0.002f)

const val MAX_ZOOM = 5f
private const val DOUBLE_TAP_ZOOM = 2.5f
private const val DOWN_SHRINK = 0.45f
private const val SIDE_SHRINK = 0.32f
private const val BACK_TRAVEL = 0.3f

data class ViewerSession(val kind: GalleryKind, val token: Int)

/** Grid densities chosen by pinching; kept for as long as the app process lives. */
private val rememberedColumns = HashMap<GalleryKind, Int>()

/**
 * Everything the gallery zoom animates. Values that change every frame ([progress], drag, zoom,
 * [immersive]) are only read inside layer/draw lambdas, so animating never recomposes or relayouts.
 */
@Stable
class GalleryState(private val scope: CoroutineScope) {
    /** Non-null while the viewer is on screen, including while it closes. */
    var session by mutableStateOf<ViewerSession?>(null)
        private set

    /** The item on the current page; its grid cell is the zoom source. */
    var currentId by mutableStateOf("")
    var logoFilter by mutableStateOf(LogoFilter.All)
    var animFilter by mutableStateOf(AnimFilter.All)
    var sort by mutableStateOf(GallerySort.OldestFirst)

    private val columnStates = GalleryKind.entries.associateWith {
        mutableIntStateOf(rememberedColumns[it] ?: DEFAULT_COLUMNS)
    }

    fun columns(kind: GalleryKind): Int = columnStates.getValue(kind).intValue

    fun setColumns(kind: GalleryKind, columns: Int) {
        rememberedColumns[kind] = columns
        columnStates.getValue(kind).intValue = columns
    }

    /** The filter and order each grid was last scrolled to the newest end for. */
    val placedViews = HashMap<GalleryKind, Any>()

    /** What [kind] shows. The grid and the viewer both list their pictures from this. */
    fun view(kind: GalleryKind): GalleryView = GalleryView(
        logoFilter = logoFilter,
        animFilter = animFilter,
        sort = sort,
        // Turning the animation off in the viewer must not pull the page from under it.
        keep = if (kind == GalleryKind.Anim && animFilter == AnimFilter.Active && session?.kind == kind) {
            currentId
        } else {
            null
        },
    )

    var closing by mutableStateOf(false)
        private set

    /** True once the viewer has drawn over the source cell, which may then be hidden. */
    private var covering by mutableStateOf(false)

    /** True when the open animation has finished: time for hi-res pictures and playback. */
    var settled by mutableStateOf(false)
        private set

    /** 0 = in the grid cell, 1 = full viewer. The open spring overshoots 1 slightly. */
    val progress = Animatable(0f, PROGRESS_THRESHOLD)

    /** 0 = chrome shown, 1 = black full-screen. */
    val immersive = Animatable(0f, PROGRESS_THRESHOLD)
    var immersiveTarget by mutableStateOf(false)
        private set

    var dragOffset by mutableStateOf(Offset.Zero)
        private set
    private var dragAxis by mutableStateOf(DismissAxis.Down)
    var dragAnchor by mutableStateOf(Offset.Zero)
        private set
    var dragging by mutableStateOf(false)
        private set

    var zoom by mutableFloatStateOf(1f)
        private set
    var pan by mutableStateOf(Offset.Zero)
        private set

    var viewport = Size.Zero

    /** Where the current picture sits unzoomed, for clamping the pan. */
    var shownRect = Rect.Zero

    /** Root position of the viewer, so cell positions can be expressed in viewer coordinates. */
    var origin = Offset.Zero

    val gridStates = GalleryKind.entries.associateWith { LazyGridState() }

    /** Plain map: tiles register their coordinates; they are read during drawing. */
    private val cells = HashMap<String, LayoutCoordinates>()

    private var progressJob: Job? = null
    private var dragJob: Job? = null
    private var zoomJob: Job? = null
    private var tokens = 0

    val isOpen: Boolean get() = session != null && !closing

    fun registerCell(kind: GalleryKind, id: String, coordinates: LayoutCoordinates) {
        cells["$kind:$id"] = coordinates
    }

    fun unregisterCell(kind: GalleryKind, id: String, coordinates: LayoutCoordinates?) {
        val key = "$kind:$id"
        if (cells[key] === coordinates) cells.remove(key)
    }

    fun isCellHidden(kind: GalleryKind, id: String): Boolean =
        covering && session?.kind == kind && currentId == id

    /** Unclipped rect of the current item's grid cell, or null when that cell is not laid out. */
    fun sourceRect(): Rect? {
        val s = session ?: return null
        val c = cells["${s.kind}:$currentId"]?.takeIf { it.isAttached } ?: return null
        val topLeft = c.positionInRoot() - origin
        val size = c.size.toSize()
        return Rect(topLeft.x, topLeft.y, topLeft.x + size.width, topLeft.y + size.height)
    }

    /** Where to fly when there is no cell (opened after an import): a slightly smaller picture. */
    fun fallbackRect(target: Rect): Rect {
        val w = target.width * 0.86f
        val h = target.height * 0.86f
        val c = target.center
        return Rect(c.x - w / 2f, c.y - h / 2f, c.x + w / 2f, c.y + h / 2f)
    }

    fun open(kind: GalleryKind, id: String) {
        progressJob?.cancel()
        dragJob?.cancel()
        zoomJob?.cancel()
        resetTransforms()
        covering = false
        closing = false
        settled = false
        currentId = id
        session = ViewerSession(kind, ++tokens)
        progressJob = scope.launch {
            immersive.snapTo(0f)
            progress.snapTo(0f)
            // Let the viewer compose and draw once over the cell before the clock starts, so a slow
            // first composition cannot eat the start of the spring.
            withFrameNanos { }
            covering = true
            withFrameNanos { }
            progress.animateTo(1f, OpenSpring)
            settled = true
        }
    }

    /** Flies back to the cell. Interrupts an open; a new [open] interrupts this. */
    fun close(velocity: Float? = null) {
        if (session == null || closing) return
        closing = true
        settled = false
        dragging = false
        covering = true
        progressJob?.cancel()
        // Drag, zoom and immersive stay frozen: the picture flies from exactly where it is, and
        // their influence fades out as progress reaches 0.
        dragJob?.cancel()
        zoomJob?.cancel()
        progressJob = scope.launch {
            progress.animateTo(0f, CloseSpring, velocity ?: progress.velocity)
            dismissNow()
        }
    }

    fun dismissNow() {
        session = null
        covering = false
        closing = false
        settled = false
        resetTransforms()
    }

    private fun resetTransforms() {
        dragOffset = Offset.Zero
        dragging = false
        zoom = 1f
        pan = Offset.Zero
        immersiveTarget = false
    }

    // ---- dismiss drag ----

    /** 0..1 progress of the dismiss drag (0 when not dragged). */
    fun dragFraction(): Float = dismissFraction(dragAxis, dragOffset, viewport)

    fun dragScale(): Float =
        1f - (if (dragAxis == DismissAxis.Down) DOWN_SHRINK else SIDE_SHRINK) * dragFraction()

    fun beginDrag(axis: DismissAxis, anchor: Offset) {
        dragJob?.cancel()
        // Re-grabbing a picture that is still springing back keeps its anchor, so nothing jumps.
        if (dragOffset == Offset.Zero) {
            dragAnchor = anchor
            dragAxis = axis
        }
        dragging = true
    }

    fun dragBy(delta: Offset) {
        if (dragging) dragOffset += delta
    }

    fun endDrag(velocity: Offset) {
        if (!dragging) return
        dragging = false
        if (shouldDismiss(dragFraction(), along(dragAxis, velocity))) {
            val from = dragRect(shownRect, dragAnchor, dragOffset, dragScale()).center
            val to = sourceRect()?.center ?: shownRect.center
            close(progressVelocity(velocity, from, to))
        } else {
            returnDrag(velocity)
        }
    }

    fun cancelDrag() {
        if (!dragging) return
        dragging = false
        returnDrag(Offset.Zero)
    }

    private fun returnDrag(velocity: Offset) {
        dragJob?.cancel()
        dragJob = scope.launch {
            AnimationState(
                typeConverter = Offset.VectorConverter,
                initialValue = dragOffset,
                initialVelocityVector = AnimationVector2D(velocity.x, velocity.y),
            ).animateTo(Offset.Zero, ReturnSpring) { dragOffset = value }
        }
    }

    /** System predictive back (Android 14+): [fraction] 0..1, [fromLeft] edge, [dy] finger travel. */
    fun predictiveBack(fraction: Float, fromLeft: Boolean, dy: Float) {
        if (!dragging) return
        val x = fraction * viewport.width * BACK_TRAVEL
        dragOffset = Offset(if (fromLeft) x else -x, dy * BACK_TRAVEL * fraction)
    }

    // ---- zoom and immersive ----

    fun toggleImmersive() = animateImmersive(!immersiveTarget)

    private fun animateImmersive(on: Boolean) {
        immersiveTarget = on
        scope.launch { immersive.animateTo(if (on) 1f else 0f, ChromeSpring) }
    }

    /** Pinch step: scale about [centroid] (relative to the picture centre) and move by [move]. */
    fun transform(centroid: Offset, zoomChange: Float, move: Offset) {
        zoomJob?.cancel()
        val next = (zoom * zoomChange).coerceIn(0.8f, MAX_ZOOM)
        val factor = next / zoom
        pan = (pan - centroid) * factor + centroid + move
        zoom = next
        if (next > 1.01f && !immersiveTarget) animateImmersive(true)
    }

    fun panBy(move: Offset) {
        zoomJob?.cancel()
        pan = clampPan(pan + move, zoom, shownRect, viewport)
    }

    /** After a pinch or pan: return to legal zoom and pan. */
    fun settleZoom() {
        val z = zoom.coerceIn(1f, MAX_ZOOM)
        animateZoom(z, clampPan(pan * (z / zoom), z, shownRect, viewport))
    }

    /** Double tap at [point] (relative to the picture centre). */
    fun toggleZoom(point: Offset) {
        if (zoom > 1.01f) {
            animateZoom(1f, Offset.Zero)
        } else {
            val z = DOUBLE_TAP_ZOOM
            animateZoom(z, clampPan(point * (1f - z), z, shownRect, viewport))
            animateImmersive(true)
        }
    }

    fun resetZoom() {
        zoomJob?.cancel()
        zoom = 1f
        pan = Offset.Zero
    }

    private fun animateZoom(toZoom: Float, toPan: Offset) {
        zoomJob?.cancel()
        val fromZoom = zoom
        val fromPan = pan
        zoomJob = scope.launch {
            Animatable(0f, 0.001f).animateTo(1f, ZoomSpring) {
                zoom = fromZoom + (toZoom - fromZoom) * value
                pan = fromPan + (toPan - fromPan) * value
            }
        }
    }
}
