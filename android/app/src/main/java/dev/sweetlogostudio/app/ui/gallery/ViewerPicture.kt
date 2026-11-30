package dev.sweetlogostudio.app.ui.gallery

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Corner radius of the picture while the viewer chrome is showing. */
private val PictureRadius = 16.dp

/** Boot logos and animations are full-screen portrait assets. */
internal const val DEFAULT_ASPECT = 1080f / 2400f

/** Rounded-rect outline of only the visible part of the layer; hardware-clipped by the GPU. */
private class FrameShape(private val rect: Rect, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(rect, CornerRadius(radius)))
}

/** Rect the picture is laid out at: fitted in [area], on whole pixels so it is never resampled. */
internal fun baseRect(aspect: Float, area: Rect): Rect {
    val r = fitRect(aspect, area)
    val left = r.left.roundToInt().toFloat()
    val top = r.top.roundToInt().toFloat()
    return Rect(left, top, left + r.width.roundToInt(), top + r.height.roundToInt())
}

/**
 * Places [content] at [base] (viewer coordinates) and transforms it with one graphics layer per
 * frame. Layout never changes while animating; only [frameTransform] runs.
 */
@Composable
internal fun ViewerPicture(
    base: Rect,
    modifier: Modifier = Modifier,
    frameTransform: GraphicsLayerScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(Constraints.fixed(base.width.toInt(), base.height.toInt()))
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place(base.left.toInt(), base.top.toInt())
                }
            }
            .graphicsLayer(frameTransform),
        content = content,
    )
}

/**
 * The layer transform of a viewer picture. [isCurrent] pictures carry the zoom: grid cell at
 * progress 0, then immersive, pinch zoom and dismiss drag on top of the full-size rect.
 * Neighbouring pages only follow immersive and fade while the current one flies.
 */
internal fun GraphicsLayerScope.applyViewerTransform(
    gallery: GalleryState,
    base: Rect,
    full: Rect,
    isCurrent: Boolean,
) {
    val progress = gallery.progress.value
    val immersive = gallery.immersive.value
    var target = lerpRect(base, full, immersive)
    var visible = target
    var opacity = 1f

    if (isCurrent) {
        val zoom = gallery.zoom
        val pan = gallery.pan
        if (zoom != 1f || pan.x != 0f || pan.y != 0f) {
            target = dragRect(target, target.center, pan, zoom)
        }
        val drag = gallery.dragOffset
        if (drag.x != 0f || drag.y != 0f) {
            target = dragRect(target, gallery.dragAnchor, drag, gallery.dragScale())
        }
        visible = target
        if (progress != 1f) {
            val cell = gallery.sourceRect()
            if (cell == null) opacity = progress.coerceIn(0f, 1f)
            visible = lerpRect(cell ?: gallery.fallbackRect(target), target, progress)
        }
    } else {
        opacity = ((progress - 0.85f) / 0.15f).coerceIn(0f, 1f) *
            (1f - gallery.dragFraction() * 6f).coerceIn(0f, 1f)
    }

    val frame = layerFrame(base, visible)
    scaleX = frame.scale
    scaleY = frame.scale
    translationX = frame.translation.x
    translationY = frame.translation.y
    alpha = opacity
    // Square in the grid, rounded as a preview, square again full-screen. Divided by the scale so
    // the radius is constant on screen.
    val radius = PictureRadius.toPx() * (1f - immersive).coerceIn(0f, 1f) * progress.coerceIn(0f, 1f) / frame.scale
    shape = FrameShape(frame.clip, radius)
    clip = true
}

/** What a picture looks like: black, its thumbnail, and the full-resolution one fading in over it. */
@Composable
internal fun PictureContent(item: GalleryItem, thumb: ImageBitmap?, sharp: ImageBitmap?) {
    // Opaque from the first frame when the sharp picture is already there.
    val sharpFade = remember(item.id) { Animatable(if (sharp != null) 1f else 0f) }
    LaunchedEffect(sharpFade, sharp != null) {
        if (sharp != null) sharpFade.animateTo(1f, tween(SHARP_FADE_MS))
    }
    Box(Modifier.fillMaxSize().background(Color.Black))
    if (thumb != null) {
        Image(thumb, contentDescription = item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
    if (sharp != null) {
        Image(
            sharp,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer { alpha = sharpFade.value },
        )
    }
}

// ---- mini transition of the main picture while the filmstrip scrubs ----

private const val SHARP_FADE_MS = 180
private const val MINI_FADE_MS = 140
private const val MAX_LAYERS = 3
private val MiniFade = tween<Float>(MINI_FADE_MS, easing = LinearOutSlowInEasing)

/** One picture of the crossfade, with the bitmaps it had when it arrived, so it cannot change. */
internal class StageLayer(
    val item: GalleryItem,
    val thumb: ImageBitmap?,
    val sharp: ImageBitmap?,
    /** The picture that was on screen when the scrub began. */
    val isOrigin: Boolean,
) {
    val fade = Animatable(if (isOrigin) 1f else 0f)
    val aspect: Float = thumb?.let { it.width.toFloat() / it.height } ?: DEFAULT_ASPECT
}

/**
 * While the filmstrip scrubs, the main picture is this short stack drawn over the (hidden, unmoved)
 * pager: each new item fades and grows very slightly into place on top of the last. A newer one can
 * arrive at any moment and simply goes on top, so nothing ever slides, restarts or jumps.
 */
@Stable
internal class ScrubStage(private val scope: CoroutineScope) {
    val layers = mutableStateListOf<StageLayer>()

    /** True while the stage stands in for the pager. */
    val covering: Boolean by derivedStateOf { layers.isNotEmpty() }

    /** Starts covering with the picture that is on screen now. */
    fun begin(item: GalleryItem, thumb: ImageBitmap?, sharp: ImageBitmap?) {
        if (layers.isEmpty()) layers.add(StageLayer(item, thumb, sharp, isOrigin = true))
    }

    /** Only call with a decoded [thumb]: until then the previous picture stays, never a black one. */
    fun push(item: GalleryItem, thumb: ImageBitmap, sharp: ImageBitmap?) {
        val top = layers.lastOrNull() ?: return
        if (top.item.id == item.id) return
        val layer = StageLayer(item, thumb, sharp, isOrigin = false)
        layers.pushLayer(layer, MAX_LAYERS)
        scope.launch {
            layer.fade.animateTo(1f, MiniFade)
            layers.dropBelow(layer)
        }
    }

    /** The transition has finished on [id]. */
    fun landedOn(id: String): Boolean = layers.singleOrNull()?.item?.id == id

    fun clear() = layers.clear()

    /** The starting picture while any of it can still be seen. */
    fun origin(): StageLayer? = layers.firstOrNull()?.takeIf { it.isOrigin }

    /** How much of the starting picture is still uncovered. Read in layer blocks. */
    fun originAlpha(): Float = if (origin() == null) 0f else 1f - (layers.getOrNull(1)?.fade?.value ?: 0f)

    /** Applies [layer]'s share of the crossfade on top of the viewer transform. */
    fun GraphicsLayerScope.mix(layer: StageLayer) {
        val top = layers.lastOrNull() ?: return
        val isBottom = layers.firstOrNull() === layer
        val fade = layer.fade.value
        alpha *= layerAlpha(isBottom, fade, abs(layer.aspect - top.aspect) < 0.01f, top.fade.value)
        val scale = layerScale(isBottom, fade)
        scaleX *= scale
        scaleY *= scale
    }
}

/** Draws the stage. It takes no input, so the pager underneath keeps getting every touch. */
@Composable
internal fun ScrubStageLayers(stage: ScrubStage, gallery: GalleryState, area: Rect, viewport: Rect) {
    stage.layers.forEach { layer ->
        key(layer) {
            val base = baseRect(layer.aspect, area)
            val full = fitRect(layer.aspect, viewport)
            if (layer.item.id == gallery.currentId) {
                gallery.shownRect = if (gallery.immersiveTarget) full else base
            }
            ViewerPicture(
                base = base,
                frameTransform = {
                    applyViewerTransform(gallery, base, full, isCurrent = true)
                    with(stage) { mix(layer) }
                },
            ) {
                PictureContent(layer.item, layer.thumb, layer.sharp)
            }
        }
    }
}
