package dev.sweetlogostudio.app.ui.launch

import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.util.lerp
import dev.sweetlogostudio.app.ui.component.motion.ProvideShimmerClock
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette

/** Settles fast and lands softly: the mark opening into the app. */
private val ExpandEasing: Easing = CubicBezierEasing(0.3f, 0f, 0.1f, 1f)

private const val CONTENT_START_SCALE = 0.98f

/** Fraction of the expand over which the centre dot fades away. */
private const val DOT_FADE_END = 0.35f

/** The launch motion plays once per process; a warm relaunch goes straight to the app. */
private object LaunchSession {
    @Volatile
    var played = false
}

/**
 * Launch motion: the ink mark draws itself ([LaunchPhase.Draw]), rests ([LaunchPhase.Hold]), then
 * opens into a rounded card that grows to the screen edges and fades while [content] fades in
 * behind it ([LaunchPhase.Expand]). Plays once per process and survives rotation.
 *
 * [content] is composed from the first frame, so loading runs in parallel with the motion. The
 * timing is fixed and never waits for [ready]: if data is still loading when the motion ends,
 * the content's own skeletons cover it. There is never a spinner or a blank screen.
 */
@Composable
fun LaunchMotion(
    @Suppress("UNUSED_PARAMETER") ready: Boolean,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    var played by rememberSaveable {
        mutableStateOf(LaunchSession.played || animationsDisabled(context))
    }
    val elapsed = remember { mutableLongStateOf(if (played) LaunchTiming.TOTAL_MS.toLong() else 0L) }

    if (!played) {
        LaunchedEffect(Unit) {
            val start = withFrameMillis { it }
            while (elapsed.longValue < LaunchTiming.TOTAL_MS) {
                elapsed.longValue = withFrameMillis { it } - start
            }
            LaunchSession.played = true
            played = true
        }
    }

    ProvideShimmerClock {
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val reveal = contentReveal(elapsed.longValue)
                        alpha = reveal
                        val s = lerp(CONTENT_START_SCALE, 1f, reveal)
                        scaleX = s
                        scaleY = s
                    }
            ) {
                content()
            }
            if (!played) {
                LaunchOverlay(elapsed)
            }
        }
    }
}

/** 0 until the expand starts, then eased to 1 by its end. */
private fun contentReveal(elapsedMs: Long): Float = when (launchPhase(elapsedMs)) {
    LaunchPhase.Draw, LaunchPhase.Hold -> 0f
    LaunchPhase.Expand -> ExpandEasing.transform(phaseProgress(elapsedMs))
    LaunchPhase.Done -> 1f
}

@Composable
private fun LaunchOverlay(elapsed: MutableLongState) {
    val palette = LocalAppPalette.current
    val ms = elapsed.longValue
    val phase = launchPhase(ms)
    Box(Modifier.fillMaxSize().clearAndSetSemantics { }) {
        if (phase == LaunchPhase.Draw || phase == LaunchPhase.Hold) {
            val drawProgress = if (phase == LaunchPhase.Draw) phaseProgress(ms) else 1f
            Spacer(Modifier.fillMaxSize().drawBehind { drawRect(palette.page) })
            LaunchMark(drawProgress = drawProgress, modifier = Modifier.align(Alignment.Center))
        } else {
            // Expand: the mark's rounded square grows into a screen-sized card and fades.
            Spacer(
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val e = ExpandEasing.transform(phaseProgress(elapsed.longValue))
                        val fade = 1f - e
                        drawRect(palette.page, alpha = fade)

                        val strokePx = MarkGeometry.Stroke.toPx()
                        val markSide = MarkGeometry.Side.toPx()
                        val start = Rect(center = center, radius = markSide / 2f)
                        val inset = strokePx / 2f
                        val end = Rect(Offset(inset, inset), Size(size.width - strokePx, size.height - strokePx))
                        val rect = Rect(
                            left = lerp(start.left, end.left, e),
                            top = lerp(start.top, end.top, e),
                            right = lerp(start.right, end.right, e),
                            bottom = lerp(start.bottom, end.bottom, e),
                        )
                        val corner = lerp(MarkGeometry.Corner.toPx(), AppDimens.CardRadius.toPx(), e)
                        drawRoundRect(
                            color = palette.ink,
                            topLeft = rect.topLeft,
                            size = rect.size,
                            cornerRadius = CornerRadius(corner, corner),
                            style = Stroke(width = strokePx),
                            alpha = fade,
                        )
                        val dot = 1f - (e / DOT_FADE_END).coerceIn(0f, 1f)
                        if (dot > 0f) {
                            drawCircle(
                                color = palette.ink,
                                radius = MarkGeometry.DotRadius.toPx() * dot,
                                center = center,
                                alpha = dot,
                            )
                        }
                    }
            )
        }
    }
}

/** Respect "Remove animations" / animator scale 0: skip straight to the app. */
private fun animationsDisabled(context: android.content.Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
