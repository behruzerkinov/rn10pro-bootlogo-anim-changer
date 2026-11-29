package dev.sweetlogostudio.app.ui.component.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.sweetlogostudio.app.ui.motion.DecelerateEasing

const val APPEAR_MS = 220
const val APPEAR_STAGGER_MS = 30
const val APPEAR_MAX_ITEMS = 8
private val AppearRise = 8.dp

/**
 * First-appearance motion for list items: fade in and rise 8 dp over 220 ms, staggered 30 ms per
 * [index]. Only the first 8 items animate; the rest appear at rest. Plays once per item key
 * (state is saved per lazy-list key), never on recomposition. Transforms run in a graphics layer.
 */
fun Modifier.appearOnce(index: Int): Modifier =
    if (index !in 0 until APPEAR_MAX_ITEMS) this else this.composed {
        var played by rememberSaveable { mutableStateOf(false) }
        val progress = remember { Animatable(if (played) 1f else 0f) }
        LaunchedEffect(Unit) {
            if (!played) {
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = APPEAR_MS,
                        delayMillis = APPEAR_STAGGER_MS * index,
                        easing = DecelerateEasing,
                    ),
                )
                played = true
            }
        }
        val risePx = with(LocalDensity.current) { AppearRise.toPx() }
        Modifier.graphicsLayer {
            val p = progress.value
            alpha = p
            translationY = (1f - p) * risePx
        }
    }
