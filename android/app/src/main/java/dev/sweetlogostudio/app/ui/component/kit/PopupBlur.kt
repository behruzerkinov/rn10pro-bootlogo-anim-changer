package dev.sweetlogostudio.app.ui.component.kit

import android.view.ViewTreeObserver
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp

/** Blur behind a fully open popup. */
private val PopupBlurRadius = 20.dp

/** Height of the Miuix sheet's drag handle area, which sits above the sheet content. */
private val SheetHandleHeight = 24.dp

/** The Miuix sheet spring (damping 0.9, response 0.38 s), for popups that are not Miuix sheets. */
internal val PopupSpring = spring<Float>(dampingRatio = 0.9f, stiffness = 273f, visibilityThreshold = 0.001f)

private var nextZOrder = 0L

/**
 * One popup: how much of it is on screen, 0..1. Create it where the sheet is declared, not in its
 * content: Miuix fixes a sheet's z-order when the sheet is first composed (not when it opens), and
 * [zOrder] has to be handed out in that same order.
 */
@Stable
class PopupBlurSource {
    internal val zOrder = nextZOrder++
    var progress by mutableFloatStateOf(0f)
}

/**
 * The open popups, bottom-most first. A popup registers only while its content is composed (open or
 * still animating out). Read the progress values only inside layer blocks, so a moving sheet never
 * recomposes anything.
 */
@Stable
class PopupBlurState {
    private val sources = mutableStateListOf<PopupBlurSource>()

    /** How strongly the app below the popup host must be blurred. */
    val progress: Float get() = topPopupProgress(sources.size, 0) { sources[it].progress }

    /** How strongly [source] must be blurred because of the popups stacked on top of it. */
    fun progressAbove(source: PopupBlurSource): Float {
        val index = sources.indexOf(source)
        return if (index < 0) 0f else topPopupProgress(sources.size, index + 1) { sources[it].progress }
    }

    internal fun add(source: PopupBlurSource) {
        sources.add(zOrderInsertIndex(sources.size, source.zOrder) { sources[it].zOrder }, source)
    }

    internal fun remove(source: PopupBlurSource) {
        sources.remove(source)
    }
}

/** Provided at the app root, above the Miuix `Scaffold`; null = popups only dim. */
val LocalPopupBlur = staticCompositionLocalOf<PopupBlurState?> { null }

/**
 * Blurs everything this node draws by [progress] (0..1). [progress] is read in the layer block only,
 * and there is no RenderEffect at all while it is 0.
 */
fun Modifier.popupBlur(enabled: Boolean, progress: () -> Float): Modifier =
    if (!enabled) {
        this
    } else {
        graphicsLayer {
            val radius = popupBlurRadius(progress(), PopupBlurRadius.toPx())
            renderEffect = if (radius > 0f) BlurEffect(radius, radius, TileMode.Clamp) else null
            clip = radius > 0f
        }
    }

/**
 * For the content of a bottom sheet: registers [source] with [state] while composed and keeps its
 * progress equal to the part of the sheet on screen. Miuix does not expose its animation, but the
 * content moves with it, so the position is read just before each frame is drawn. That costs nothing
 * while nothing moves.
 */
@Composable
internal fun Modifier.popupBlurSource(state: PopupBlurState?, source: PopupBlurSource): Modifier {
    if (state == null) return this
    val view = LocalView.current
    val handlePx = with(LocalDensity.current) { SheetHandleHeight.toPx() }
    // Plain holder: placement must not invalidate composition.
    val placed = remember { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(state, source, view, handlePx) {
        val listener = ViewTreeObserver.OnPreDrawListener {
            val coordinates = placed[0]
            if (coordinates != null && coordinates.isAttached) {
                source.progress = sheetCoverage(
                    hostHeight = coordinates.findRootCoordinates().size.height.toFloat(),
                    contentTop = coordinates.positionInRoot().y,
                    contentHeight = coordinates.size.height.toFloat(),
                    handleHeight = handlePx,
                )
            }
            true
        }
        state.add(source)
        view.viewTreeObserver.addOnPreDrawListener(listener)
        onDispose {
            view.viewTreeObserver.removeOnPreDrawListener(listener)
            state.remove(source)
            source.progress = 0f
        }
    }
    return onPlaced { placed[0] = it }
}
