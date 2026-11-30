package dev.sweetlogostudio.app.ui.editor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private class DialRun {
    var fling: Job? = null
    var token: Int? = null
}

/**
 * Horizontal tick ruler under a fixed needle, like the iOS Photos dials. [value] is read only in
 * draw and gesture code. A drag (with its fling) is one gesture: [onStart] returns its token,
 * [onChange] returns false when the gesture was ended from outside, [onEnd] closes it.
 */
@Composable
internal fun EditDial(
    label: String,
    value: () -> Float,
    min: Float,
    max: Float,
    tickStep: Float,
    majorEvery: Int,
    perUnit: Dp,
    zeroCatch: Float,
    onStart: () -> Int,
    onChange: (Int, Float) -> Boolean,
    onEnd: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppPalette.current
    val scope = rememberCoroutineScope()
    val run = remember { DialRun() }
    val latestValue = rememberUpdatedState(value)
    val latestStart = rememberUpdatedState(onStart)
    val latestChange = rememberUpdatedState(onChange)
    val latestEnd = rememberUpdatedState(onEnd)

    DisposableEffect(Unit) {
        onDispose {
            run.fling?.cancel()
            run.token?.let { latestEnd.value(it) }
            run.token = null
        }
    }

    fun finish(token: Int) {
        latestEnd.value(token)
        if (run.token == token) run.token = null
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .semantics {
                contentDescription = label
                progressBarRangeInfo = ProgressBarRangeInfo(value(), min..max)
                setProgress { target ->
                    val token = latestStart.value()
                    latestChange.value(token, target.coerceIn(min, max))
                    latestEnd.value(token)
                    true
                }
            }
            .pointerInput(min, max, zeroCatch, perUnit) {
                val unitPx = perUnit.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    // A finger on a coasting dial stops it where it is.
                    run.fling?.cancel()
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var raw = dialRaw(latestValue.value(), zeroCatch)
                    var token: Int? = null
                    var travelled = 0f
                    var completed = false
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            tracker.addPosition(change.uptimeMillis, change.position)
                            if (!change.pressed) {
                                change.consume()
                                completed = true
                                break
                            }
                            var dx = change.positionChange().x
                            change.consume()
                            if (token == null) {
                                travelled += dx
                                if (abs(travelled) <= viewConfiguration.touchSlop / 2f) continue
                                token = latestStart.value()
                                run.token = token
                                dx = travelled
                            }
                            raw = dialClamp(raw - dx / unitPx, zeroCatch, min, max)
                            latestChange.value(token, dialValue(raw, zeroCatch, min, max))
                        }
                    } finally {
                        val open = token ?: run.token
                        if (open != null) {
                            val velocity = if (completed && token != null) -tracker.calculateVelocity().x / unitPx else 0f
                            if (abs(velocity) < 4f) {
                                finish(open)
                            } else {
                                run.fling = scope.launch {
                                    val coast = Animatable(raw)
                                    coast.updateBounds(dialClamp(-1e6f, zeroCatch, min, max), dialClamp(1e6f, zeroCatch, min, max))
                                    coast.animateDecay(velocity, exponentialDecay(frictionMultiplier = 2.2f)) {
                                        val shown = dialValue(this.value, zeroCatch, min, max)
                                        if (!latestChange.value(open, shown)) throw CancellationException("dial released")
                                    }
                                    finish(open)
                                }
                            }
                        }
                    }
                }
            },
    ) {
        val current = value()
        val unitPx = perUnit.toPx()
        val middle = size.width / 2f
        val reach = middle / unitPx
        val baseline = size.height - 8.dp.toPx()
        for (i in visibleTicks(current, reach, tickStep, min, max)) {
            val tick = i * tickStep
            val x = middle + (tick - current) * unitPx
            val fade = (1f - abs(x - middle) / middle).coerceIn(0f, 1f)
            val major = i % majorEvery == 0
            val tall = if (major) 16.dp.toPx() else 11.dp.toPx()
            drawLine(
                color = (if (major) palette.textPrimary else palette.textSecondary).copy(alpha = 0.25f + 0.75f * fade),
                start = Offset(x, baseline - tall),
                end = Offset(x, baseline),
                strokeWidth = 1.dp.toPx(),
            )
            if (i == 0) {
                drawCircle(Color.White.copy(alpha = fade), 2.dp.toPx(), Offset(x, baseline - 23.dp.toPx()))
            }
        }
        drawLine(
            color = palette.textPrimary,
            start = Offset(middle, baseline - 24.dp.toPx()),
            end = Offset(middle, baseline + 2.dp.toPx()),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}
