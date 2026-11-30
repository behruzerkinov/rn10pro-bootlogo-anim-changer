package dev.sweetlogostudio.app.ui.component.motion

import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.core.ExperimentalTransitionApi
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.util.lerp
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette

const val SKELETON_SWEEP_MS = 1200
const val SKELETON_CROSSFADE_MS = 200

private const val HIGHLIGHT_LIGHT = 0.04f
private const val HIGHLIGHT_DARK = 0.06f

/** Width of the soft highlight band, as a fraction of the block width. */
private const val BAND_FRACTION = 0.6f

/**
 * One shimmer clock shared by every [Skeleton] under [ProvideShimmerClock]. Its infinite
 * transition only exists while at least one skeleton is on screen, so nothing ticks once
 * content has loaded.
 */
@Stable
class ShimmerClock internal constructor() {
    internal var users by mutableIntStateOf(0)
    internal var progress: State<Float>? by mutableStateOf(null)
}

private val LocalShimmerClock = staticCompositionLocalOf<ShimmerClock?> { null }

/** Provides the shared shimmer clock to all skeletons in [content]. */
@Composable
fun ProvideShimmerClock(content: @Composable () -> Unit) {
    val clock = remember { ShimmerClock() }
    ShimmerDriver(clock)
    CompositionLocalProvider(LocalShimmerClock provides clock, content = content)
}

@Composable
private fun ShimmerDriver(clock: ShimmerClock) {
    if (clock.users > 0) {
        val sweep = rememberShimmerSweep()
        DisposableEffect(clock, sweep) {
            clock.progress = sweep
            onDispose { clock.progress = null }
        }
    }
}

@Composable
private fun rememberShimmerSweep(): State<Float> =
    rememberInfiniteTransition(label = "skeleton-shimmer").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(SKELETON_SWEEP_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "skeleton-sweep",
    )

/**
 * Card-coloured placeholder block with a soft diagonal shimmer sweep (1.2 s per sweep).
 * The sweep is read only in the draw phase, so it never recomposes per frame.
 */
@Composable
fun Skeleton(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(AppDimens.CardRadius),
) {
    val palette = LocalAppPalette.current
    val base = palette.card
    val dark = palette.page.luminance() < 0.5f
    val highlight = lerp(base, Color.White, if (dark) HIGHLIGHT_DARK else HIGHLIGHT_LIGHT)

    val clock = LocalShimmerClock.current
    val sweep: () -> Float = if (clock != null) {
        DisposableEffect(clock) {
            clock.users++
            onDispose { clock.users-- }
        }
        remember(clock) { { clock.progress?.value ?: 0f } }
    } else {
        val own = rememberShimmerSweep()
        remember(own) { { own.value } }
    }

    Spacer(
        modifier
            .clearAndSetSemantics { }
            .clip(shape)
            .drawWithCache {
                val band = size.width * BAND_FRACTION
                val brush = Brush.linearGradient(
                    colors = listOf(base, highlight, base),
                    start = Offset.Zero,
                    end = Offset(band, size.height),
                )
                val travelStart = -(band + size.height)
                val travelEnd = size.width + size.height
                onDrawBehind {
                    drawRect(base)
                    val dx = lerp(travelStart, travelEnd, sweep())
                    translate(left = dx) {
                        drawRect(brush, topLeft = Offset(-dx, 0f), size = size)
                    }
                }
            }
    )
}

/**
 * Shows [skeleton] while [value] is null and cross-fades (200 ms) to [content] once it arrives.
 * Later value updates swap in place without another fade.
 */
@OptIn(ExperimentalTransitionApi::class, ExperimentalAnimationApi::class)
@Composable
fun <T> SkeletonCrossfade(
    value: T?,
    skeleton: @Composable () -> Unit,
    content: @Composable (T) -> Unit,
) {
    updateTransition(targetState = value, label = "skeleton-crossfade").Crossfade(
        animationSpec = tween(SKELETON_CROSSFADE_MS),
        contentKey = { it != null },
    ) { shown ->
        if (shown != null) content(shown) else skeleton()
    }
}
