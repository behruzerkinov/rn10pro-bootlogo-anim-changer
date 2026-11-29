package dev.sweetlogostudio.app.ui.component.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import dev.sweetlogostudio.app.ui.motion.DecelerateEasing

const val DRAW_CHECK_MS = 260

/** Stroke width as a fraction of the check's box. */
private const val CHECK_STROKE_FRACTION = 0.1f

/**
 * Checkmark that draws itself over 260 ms (DecelerateEasing) when [visible] becomes true and
 * clears instantly when it becomes false. Defaults to 24 dp unless sized by [modifier].
 */
@Composable
fun DrawCheck(visible: Boolean, modifier: Modifier = Modifier, color: Color) {
    val progress = remember { Animatable(if (visible) 1f else 0f) }
    LaunchedEffect(visible) {
        if (visible) {
            progress.animateTo(1f, tween(DRAW_CHECK_MS, easing = DecelerateEasing))
        } else {
            progress.snapTo(0f)
        }
    }
    Spacer(
        modifier
            .size(24.dp)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val check = Path().apply {
                    moveTo(w * 0.22f, h * 0.53f)
                    lineTo(w * 0.42f, h * 0.72f)
                    lineTo(w * 0.79f, h * 0.30f)
                }
                val measure = PathMeasure().apply { setPath(check, false) }
                val length = measure.length
                val segment = Path()
                val stroke = Stroke(
                    width = size.minDimension * CHECK_STROKE_FRACTION,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )
                onDrawBehind {
                    val p = progress.value
                    if (p > 0f) {
                        segment.reset()
                        measure.getSegment(0f, length * p, segment, true)
                        drawPath(segment, color, style = stroke)
                    }
                }
            }
    )
}
