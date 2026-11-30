package dev.sweetlogostudio.app.ui.component.kit

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ThumbSpring = spring<Float>(dampingRatio = 0.82f, stiffness = 600f)
private val PressSpring = spring<Float>(dampingRatio = 1f, stiffness = 900f)

/** If the owner hasn't adopted a released value by then, the thumb returns to `checked`. */
private const val REJECT_TIMEOUT_MS = 600L

private val TrackWidth = 42.dp
private val TrackHeight = 24.dp
private val ThumbSize = 20.dp
private val ThumbInset = 2.dp
private const val PRESS_STRETCH = 1.18f

/**
 * Samsung One UI switch: flat pill track (One UI blue when on), plain white thumb that squashes a
 * little while pressed. (Miuix ships its own Xiaomi-style switch; this app keeps Samsung's.)
 *
 * Stateless: the thumb follows [checked]. Tap toggles, drag moves the thumb and release picks the
 * nearer side; [onCheckedChange] is called only with a different value. If the owner does not apply
 * it, the thumb snaps back to [checked]. Accessible as a Switch (toggle action, disabled state).
 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val dark = LocalAppPalette.current.isDark
    val scope = rememberCoroutineScope()
    val latestChecked by rememberUpdatedState(checked)
    val latestOnChange by rememberUpdatedState(onCheckedChange)

    // 0 = off, 1 = on. Follows `checked`; a drag writes it directly until release.
    val position = remember { Animatable(if (checked) 1f else 0f) }
    val press = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(checked) { if (!dragging) position.animateTo(if (checked) 1f else 0f, ThumbSpring) }

    fun commit(target: Boolean) {
        if (target != latestChecked) latestOnChange(target)
        scope.launch {
            position.animateTo(if (target) 1f else 0f, ThumbSpring)
            delay(REJECT_TIMEOUT_MS)
            if (!dragging) position.animateTo(if (latestChecked) 1f else 0f, ThumbSpring)
        }
    }

    val onTrack = if (dark) Color(0xFF3E91FF) else Color(0xFF387AFF)
    val offTrack = if (dark) Color(0xFF5A5A5F) else Color(0xFFBEBEC4)
    // State (not a delegate): read only inside the draw lambda.
    val trackColor = animateColorAsState(if (checked) onTrack else offTrack, tween(180), label = "switchTrack")

    Box(
        modifier
            .size(TrackWidth, TrackHeight)
            .alpha(if (enabled) 1f else 0.4f)
            .semantics {
                role = Role.Switch
                toggleableState = ToggleableState(checked)
                if (enabled) {
                    onClick { commit(!latestChecked); true }
                } else {
                    disabled()
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val travelPx = (TrackWidth - ThumbSize - ThumbInset * 2).toPx()
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    scope.launch { press.animateTo(1f, PressSpring) }
                    var moved = 0f
                    var startPos = position.value
                    var released = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            released = true
                            change.consume()
                            break
                        }
                        val dx = change.positionChange().x
                        moved += dx
                        if (dragging || abs(moved) > viewConfiguration.touchSlop / 2) {
                            if (!dragging) {
                                dragging = true
                                startPos = position.value
                                moved = dx
                            }
                            val v = (startPos + moved / travelPx).coerceIn(0f, 1f)
                            scope.launch { position.snapTo(v) }
                        }
                        change.consume()
                    }
                    val target = if (dragging) position.value > 0.5f else !latestChecked
                    dragging = false
                    scope.launch { press.animateTo(0f, PressSpring) }
                    if (released) {
                        commit(target)
                    } else {
                        scope.launch { position.animateTo(if (latestChecked) 1f else 0f, ThumbSpring) }
                    }
                }
            }
            .drawBehind {
                drawRoundRect(trackColor.value, cornerRadius = CornerRadius(size.height / 2f))
                val d = ThumbSize.toPx()
                val inset = ThumbInset.toPx()
                val travel = size.width - d - inset * 2
                val w = d * lerp(1f, PRESS_STRETCH, press.value)
                // The squashed thumb grows toward the centre of the track.
                val x = inset + position.value.coerceIn(0f, 1f) * (travel - (w - d))
                drawRoundRect(Color.White, Offset(x, inset), Size(w, d), CornerRadius(d / 2f))
            },
    )
}
