package dev.sweetlogostudio.app.ui.component.kit

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette

/** Thin 4 dp rounded progress bar (shimmer when [progress] is null) plus one line of text. */
@Composable
fun IosProgress(progress: Float?, label: String, modifier: Modifier = Modifier) {
    val palette = LocalAppPalette.current
    val animated by animateFloatAsState((progress ?: 0f).coerceIn(0f, 1f), label = "iosProgress")
    // States/delegates are only read inside the Canvas draw lambda (no per-frame recomposition).
    val shimmer = rememberInfiniteTransition(label = "iosProgressShimmer").let { t ->
        if (progress == null) {
            t.animateFloat(0f, 1f, infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart), label = "x")
        } else {
            null
        }
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.fillMaxWidth().height(4.dp)) {
            val r = CornerRadius(size.height / 2f)
            drawRoundRect(palette.elevated, cornerRadius = r)
            if (progress != null) {
                if (animated > 0f) drawRoundRect(palette.ink, size = Size(size.width * animated, size.height), cornerRadius = r)
            } else {
                val segment = size.width * 0.35f
                val x = -segment + (size.width + segment) * (shimmer?.value ?: 0f)
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        listOf(Color.Transparent, palette.ink, Color.Transparent),
                        startX = x,
                        endX = x + segment,
                    ),
                    topLeft = Offset(x.coerceAtLeast(0f), 0f),
                    size = Size((x + segment).coerceAtMost(size.width) - x.coerceAtLeast(0f), size.height),
                    cornerRadius = r,
                )
            }
        }
        Text(
            text = label,
            fontSize = 13.sp,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
