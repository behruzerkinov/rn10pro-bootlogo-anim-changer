package dev.sweetlogostudio.app.ui.launch

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.sweetlogostudio.app.ui.motion.DecelerateEasing
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette

/** Geometry of the launch mark, shared with the expand morph in [LaunchMotion]. */
internal object MarkGeometry {
    val BoxSize: Dp = 64.dp
    val Side: Dp = 52.dp
    val Corner: Dp = 16.dp
    val Stroke: Dp = 3.5.dp
    val DotRadius: Dp = 4.5.dp

    /** Fraction of the draw after which the centre dot settles in. */
    const val DOT_START = 0.62f
}

/** Calm symmetric ease for the stroke drawing itself (no overshoot). */
internal val MarkDrawEasing: Easing = CubicBezierEasing(0.45f, 0f, 0.25f, 1f)

/**
 * Minimal ink mark: one rounded stroke that draws itself clockwise from the top centre into a soft
 * rounded square, then a small ink dot settles into its centre. No icon, text, gradient or glow.
 *
 * [drawProgress] is the linear 0..1 progress of the draw phase.
 */
@Composable
fun LaunchMark(drawProgress: Float, modifier: Modifier = Modifier) {
    val ink = LocalAppPalette.current.ink
    val p = drawProgress.coerceIn(0f, 1f)
    Spacer(
        modifier
            .size(MarkGeometry.BoxSize)
            .drawWithCache {
                val side = MarkGeometry.Side.toPx()
                val corner = MarkGeometry.Corner.toPx()
                val strokePx = MarkGeometry.Stroke.toPx()
                val rect = Rect(center = size.center, radius = side / 2f)
                val outline = roundedSquareFromTopCentre(rect, corner)
                val measure = PathMeasure().apply { setPath(outline, false) }
                val length = measure.length
                val segment = Path()
                val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)
                val dotRadius = MarkGeometry.DotRadius.toPx()
                onDrawBehind {
                    val drawn = MarkDrawEasing.transform(p)
                    if (drawn > 0f) {
                        segment.reset()
                        measure.getSegment(0f, length * drawn, segment, true)
                        drawPath(segment, ink, style = stroke)
                    }
                    val dotT = ((p - MarkGeometry.DOT_START) / (1f - MarkGeometry.DOT_START)).coerceIn(0f, 1f)
                    if (dotT > 0f) {
                        val d = DecelerateEasing.transform(dotT)
                        drawCircle(ink, radius = dotRadius * d, center = center, alpha = d)
                    }
                }
            }
    )
}

/** Closed rounded-square path that starts at the top centre and runs clockwise. */
internal fun roundedSquareFromTopCentre(rect: Rect, corner: Float): Path = Path().apply {
    val r = corner.coerceAtMost(minOf(rect.width, rect.height) / 2f)
    moveTo(rect.center.x, rect.top)
    lineTo(rect.right - r, rect.top)
    arcTo(Rect(Offset(rect.right - 2 * r, rect.top), Size(2 * r, 2 * r)), -90f, 90f, false)
    lineTo(rect.right, rect.bottom - r)
    arcTo(Rect(Offset(rect.right - 2 * r, rect.bottom - 2 * r), Size(2 * r, 2 * r)), 0f, 90f, false)
    lineTo(rect.left + r, rect.bottom)
    arcTo(Rect(Offset(rect.left, rect.bottom - 2 * r), Size(2 * r, 2 * r)), 90f, 90f, false)
    lineTo(rect.left, rect.top + r)
    arcTo(Rect(Offset(rect.left, rect.top), Size(2 * r, 2 * r)), 180f, 90f, false)
    close()
}
