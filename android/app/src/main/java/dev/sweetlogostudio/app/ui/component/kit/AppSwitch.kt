package dev.sweetlogostudio.app.ui.component.kit

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.sweetlogostudio.app.ui.component.liquid.lens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.theme.LocalSurfaceMode
import dev.sweetlogostudio.app.ui.theme.SurfaceMode
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

private val ThumbSpring = spring<Float>(dampingRatio = 0.82f, stiffness = 520f)
private val PressSpring = spring<Float>(dampingRatio = 1f, stiffness = 900f)

/** If the owner hasn't adopted a released value by then, the thumb returns to `checked`. */
private const val REJECT_TIMEOUT_MS = 600L

/**
 * Glass mode: iOS 26 liquid-glass switch (51×31 dp, glass thumb stretching ~1.3× while pressed,
 * green track when on). Blur / Solid: Samsung One UI switch (flat track, solid thumb with a thin
 * ring, accent track when on).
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
    val style = if (LocalSurfaceMode.current == SurfaceMode.Glass) SwitchStyle.Ios else SwitchStyle.OneUi
    SwitchCore(checked, onCheckedChange, enabled, modifier, style)
}

private enum class SwitchStyle(val trackW: Dp, val trackH: Dp, val thumb: Dp, val inset: Dp, val stretch: Float) {
    Ios(51.dp, 31.dp, 27.dp, 2.dp, 1.3f),
    OneUi(46.dp, 26.dp, 20.dp, 3.dp, 1f),
}

@Composable
private fun SwitchCore(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean,
    modifier: Modifier,
    style: SwitchStyle,
) {
    val palette = LocalAppPalette.current
    val dark = palette.isDark
    val density = LocalDensity.current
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

    val thumbPx = with(density) { style.thumb.toPx() }
    val insetPx = with(density) { style.inset.toPx() }
    val travelPx = with(density) { (style.trackW - style.thumb - style.inset * 2).toPx() }

    val onColor = if (style == SwitchStyle.Ios) palette.switchOn else palette.accent
    val offColor = if (style == SwitchStyle.Ios) palette.elevated else palette.textSecondary.copy(alpha = 0.38f)
    // States (not delegates): read only inside draw lambdas.
    val trackColor = animateColorAsState(if (checked) onColor else offColor, label = "switchTrack")
    val ringColor = animateColorAsState(if (checked) onColor else palette.textSecondary, label = "switchRing")

    val trackBackdrop = rememberLayerBackdrop()
    val glassThumb = style == SwitchStyle.Ios && isRuntimeShaderSupported()

    Box(
        modifier
            .size(style.trackW, style.trackH)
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
            .pointerInput(enabled, travelPx) {
                if (!enabled) return@pointerInput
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
                            val v = (startPos + moved / travelPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                            scope.launch { position.snapTo(v) }
                        }
                        change.consume()
                    }
                    val wasDragging = dragging
                    val target = if (wasDragging) position.value > 0.5f else !latestChecked
                    dragging = false
                    scope.launch { press.animateTo(0f, PressSpring) }
                    if (released) {
                        commit(target)
                    } else {
                        scope.launch { position.animateTo(if (latestChecked) 1f else 0f, ThumbSpring) }
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        // Track (also the refraction source of the glass thumb).
        Box(
            Modifier
                .size(style.trackW, style.trackH)
                .then(if (glassThumb) Modifier.layerBackdrop(trackBackdrop) else Modifier)
                .drawBehind { drawRoundRect(trackColor.value, cornerRadius = CornerRadius(size.height / 2f)) },
        )
        // Thumb: width / position are read in the layout phase, press in the draw phase.
        val thumbModifier = Modifier.layout { measurable, _ ->
            val w = (thumbPx * lerp(1f, style.stretch, press.value)).roundToInt()
            val h = thumbPx.roundToInt()
            val placeable = measurable.measure(Constraints.fixed(w, h))
            layout(w, h) {
                val extra = w - thumbPx
                // The stretched thumb grows toward the centre of the track.
                val x = insetPx + position.value * (travelPx - extra)
                placeable.place(x.roundToInt(), 0)
            }
        }
        if (style == SwitchStyle.Ios) {
            Box(
                thumbModifier
                    .then(if (dark) Modifier else Modifier.dropShadow(CircleShape, Shadow(radius = 6.dp, color = Color.Black, alpha = 0.12f)))
                    .then(
                        if (glassThumb) {
                            Modifier.drawBackdrop(
                                backdrop = trackBackdrop,
                                shape = { CircleShape },
                                effects = {
                                    val p = press.value
                                    lens(
                                        refractionHeight = 8.dp.toPx() * p,
                                        refractionAmount = 10.dp.toPx() * p,
                                        chromaticAberration = 0.4f,
                                    )
                                },
                                onDrawSurface = { drawRect(Color.White.copy(alpha = lerp(1f, 0.22f, press.value))) },
                            )
                        } else {
                            Modifier.background(Color.White, CircleShape)
                        },
                    )
                    .border(0.5.dp, glassRim(palette), CircleShape),
            )
        } else {
            Box(
                thumbModifier
                    .background(Color.White, CircleShape)
                    .drawBehind {
                        val stroke = 1.5.dp.toPx()
                        drawCircle(ringColor.value, radius = size.minDimension / 2f - stroke / 2f, style = Stroke(stroke))
                    },
            )
        }
    }
}
