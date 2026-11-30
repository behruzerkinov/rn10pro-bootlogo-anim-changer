package dev.sweetlogostudio.app.ui.editor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal val StageSpring = spring<Float>(dampingRatio = 0.9f, stiffness = 320f, visibilityThreshold = 0.001f)

/** Room around the picture in crop mode, so the corner handles stay easy to reach. */
internal const val CROP_MARGIN_DP = 20f

/**
 * Screen-only state of the editor canvas: where the picture sits and everything that animates.
 * All of it is read in draw, layer or pointer code only.
 */
@Stable
internal class EditorStage(private val scope: CoroutineScope) {
    /** The picture's editing area, in the editor's own pixels. */
    var area by mutableStateOf(Rect.Zero)
    var root by mutableStateOf(Rect.Zero)

    /** 0 = picture full screen as in the viewer, 1 = in the editing frame with controls. */
    val enter = Animatable(0f)

    /** 0 = showing the result, 1 = showing the crop tool. */
    val crop = Animatable(0f)

    var closing by mutableStateOf(false)
    var showOriginal by mutableStateOf(false)
    var liveStroke by mutableStateOf<Stroke?>(null)

    /** Centre guides lit while a dragged object is snapped. */
    var guideX by mutableStateOf(false)
    var guideY by mutableStateOf(false)

    /** True while a crop handle is held: shows the thirds grid. */
    var cropDragging by mutableStateOf(false)

    /** The straighten zoom while it is held or settling; null = derived from the crop. */
    var zoom by mutableStateOf<Float?>(null)
        private set
    private var zoomJob: Job? = null

    fun holdZoom(value: Float) {
        zoomJob?.cancel()
        zoom = value
    }

    fun settleZoom(target: Float) {
        zoomJob?.cancel()
        val from = zoom ?: return
        zoomJob = scope.launch {
            animate(from, target, animationSpec = StageSpring) { v, _ -> zoom = v }
            zoom = null
        }
    }

    fun releaseZoom() {
        zoomJob?.cancel()
        zoom = null
    }

    /** Visual left-over of a quarter turn or flip, easing to rest. */
    val turn = Animatable(0f)
    val turnScale = Animatable(1f)
    val mirror = Animatable(1f)

    fun spin(fromScale: Float) {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            turn.snapTo(turn.value + 90f)
            turn.animateTo(0f, StageSpring)
        }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            turnScale.snapTo(turnScale.value * fromScale)
            turnScale.animateTo(1f, StageSpring)
        }
    }

    fun flip() {
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            mirror.snapTo(-mirror.value)
            mirror.animateTo(1f, StageSpring)
        }
    }

    fun areaRectN() = RectN(area.left, area.top, area.right, area.bottom)

    fun cropArea(marginPx: Float) = RectN(
        area.left + marginPx,
        area.top + marginPx,
        area.right - marginPx,
        area.bottom - marginPx,
    )

    /** Oriented picture pixels to editor pixels, following the enter and crop animations. */
    fun viewMap(geometry: EditGeometry, marginPx: Float): ViewMap {
        val result = fitMap(geometry.outW, geometry.outH, areaRectN()) * geometry.orientedToOutput
        val cropping = fitMap(geometry.orientedW, geometry.orientedH, cropArea(marginPx))
        val editing = lerpMap(result, cropping, crop.value)
        val rootRect = RectN(root.left, root.top, root.right, root.bottom)
        val full = fitMap(geometry.outW, geometry.outH, rootRect) * geometry.orientedToOutput
        return lerpMap(full, editing, enter.value)
    }

    /** Output picture pixels to editor pixels. */
    fun outputMap(geometry: EditGeometry, marginPx: Float): ViewMap =
        viewMap(geometry, marginPx) * geometry.orientedToOutput.inverse()
}
