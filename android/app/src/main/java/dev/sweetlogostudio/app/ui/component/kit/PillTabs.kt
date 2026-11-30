package dev.sweetlogostudio.app.ui.component.kit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import dev.sweetlogostudio.app.ui.component.dockFingerPosition
import dev.sweetlogostudio.app.ui.component.dockIndexAt
import dev.sweetlogostudio.app.ui.component.dockPillPosition
import dev.sweetlogostudio.app.ui.component.dockSelection
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.theme.LocalSurfaceMode
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import top.yukonga.miuix.kmp.basic.Text

/** The one gap between the resting pill and the capsule's outer edge: top, bottom and both ends. */
internal val PillInset = 4.dp

/** How far a dragged pill swells, equally on all four sides (stays inside [PillInset]). */
private val PressOutset = 2.dp
private val TabsHeight = 40.dp
private const val TEXT_UNSELECTED_ALPHA = 0.5f
private const val HANDOFF_MS = 160
private const val HANDOFF_WAIT_MS = 900L
private val PillSettle = spring<Float>(dampingRatio = 0.9f, stiffness = 500f)

/**
 * Pill rectangle, in pixels, in a capsule of [width] x [height] with [count] equal slots between the
 * two [inset]s. At position 0 / count-1 the left / right gap equals the top and bottom gap.
 * [outset] grows the pill evenly on every side.
 */
internal fun pillRect(
    width: Float,
    height: Float,
    inset: Float,
    count: Int,
    position: Float,
    outset: Float = 0f,
): Rect {
    val slot = (width - 2f * inset) / count.coerceAtLeast(1)
    val left = inset + position * slot
    return Rect(left - outset, inset - outset, left + slot + outset, height - inset + outset)
}

/**
 * Capsule tab bar with a sliding round pill. With [position] (e.g. a pager's live page) the pill and
 * the text emphasis follow it; without, they spring to [selectedIndex]. Dragging across the bar
 * slides the pill and release selects the tab under the finger. Blurs when there is a backdrop.
 * [containerColor] is the solid fill (card by default; pass elevated when sitting on a card).
 */
@Composable
fun PillTabs(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    position: (() -> Float)? = null,
    containerColor: Color = Color.Unspecified,
) {
    if (labels.isEmpty()) return
    val palette = LocalAppPalette.current
    val selected = selectedIndex.coerceIn(0, labels.lastIndex)

    val own = remember { Animatable(selected.toFloat()) }
    LaunchedEffect(selected, position == null) {
        if (position == null) own.animateTo(selected.toFloat(), PillSettle) else own.snapTo(selected.toFloat())
    }

    PillCapsule(
        labels = labels,
        selectedIndex = selected,
        position = position ?: { own.value },
        onSelect = onSelect,
        height = TabsHeight,
        unselectedAlpha = TEXT_UNSELECTED_ALPHA,
        solidColor = containerColor.takeOrElse { palette.card },
        modifier = modifier,
    ) { index ->
        Text(
            text = labels[index],
            color = palette.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

/**
 * The shared body of [PillTabs] and the bottom dock: surface, pill, gesture and tab semantics.
 *
 * The pill and each item's emphasis are read from [position] in the draw / layer phase only, so
 * moving the pill never recomposes the bar.
 */
@Composable
internal fun PillCapsule(
    labels: List<String>,
    selectedIndex: Int,
    position: () -> Float,
    onSelect: (Int) -> Unit,
    height: Dp,
    unselectedAlpha: Float,
    solidColor: Color,
    modifier: Modifier = Modifier,
    /** Drawn over [item] and cross-faded in as the pill arrives (a tinted version of the item). */
    selectedItem: (@Composable (Int) -> Unit)? = null,
    item: @Composable (Int) -> Unit,
) {
    val palette = LocalAppPalette.current
    val mode = LocalSurfaceMode.current
    val backdrop = LocalBlurBackdrop.current
    val pillColor = if (palette.isDark) Color.White.copy(alpha = 0.13f) else Color.Black.copy(alpha = 0.07f)
    val count = labels.size

    val scope = rememberCoroutineScope()
    val latestPosition by rememberUpdatedState(position)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestSelected by rememberUpdatedState(selectedIndex)

    // A drag on the bar overrides [position], blended in and out so hand-offs never jump.
    val override = remember { Animatable(0f) }
    val weight = remember { Animatable(0f) }
    val press = remember { Animatable(0f) }
    val handoff = remember { arrayOfNulls<Job>(1) }
    fun pill() = dockPillPosition(latestPosition(), override.value, weight.value, count - 1)

    /** Settles the pill on [target], then lets go once [position] has caught up with it. */
    fun release(target: Int, velocity: Float) {
        handoff[0]?.cancel()
        scope.launch { press.animateTo(0f, PillSettle) }
        handoff[0] = scope.launch {
            override.animateTo(target.toFloat(), PillSettle, initialVelocity = velocity)
            withTimeoutOrNull(HANDOFF_WAIT_MS) {
                snapshotFlow { abs(latestPosition() - target) < 0.01f }.first { it }
            }
            weight.animateTo(0f, tween(HANDOFF_MS))
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .appSurface(CircleShape, mode, palette, backdrop, solidColor)
            .pointerInput(count) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val inset = PillInset.roundToPx().toFloat()
                    val track = size.width - 2f * inset
                    val slop = viewConfiguration.touchSlop
                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, down.position)
                    var dragging = false
                    var cancelled = false
                    var upX: Float? = null
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        tracker.addPosition(change.uptimeMillis, change.position)
                        if (!change.pressed) {
                            if (dragging || !change.isConsumed) upX = change.position.x - inset
                            change.consume()
                            break
                        }
                        val dx = change.position.x - down.position.x
                        val dy = change.position.y - down.position.y
                        // A vertical move or someone else's consume means this is a scroll, not ours.
                        if (!dragging && (change.isConsumed || (abs(dy) > slop && abs(dy) > abs(dx)))) {
                            cancelled = true
                        }
                        if (!dragging && !cancelled && abs(dx) > slop) {
                            dragging = true
                            handoff[0]?.cancel()
                            val from = pill()
                            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                override.snapTo(from)
                                weight.snapTo(1f)
                            }
                            scope.launch { press.animateTo(1f, PillSettle) }
                        }
                        if (dragging) {
                            change.consume()
                            val to = dockFingerPosition(change.position.x - inset, track, count)
                            scope.launch(start = CoroutineStart.UNDISPATCHED) { override.snapTo(to) }
                        }
                    }
                    val x = upX
                    when {
                        dragging && x != null -> {
                            val index = dockIndexAt(x, track, count)
                            // Slots per second; none while the pill is pinned against an end.
                            val pinned = override.value <= 0f || override.value >= count - 1f
                            val velocity = if (pinned || track <= 0f) 0f else tracker.calculateVelocity().x / (track / count)
                            latestOnSelect(index)
                            release(index, velocity)
                        }
                        dragging -> release(latestSelected, 0f) // cancelled drag
                        x != null && !cancelled -> {
                            if (weight.value > 0f) {
                                handoff[0]?.cancel()
                                scope.launch { press.animateTo(0f, PillSettle) }
                                scope.launch { weight.animateTo(0f, tween(HANDOFF_MS)) }
                            }
                            latestOnSelect(dockIndexAt(x, track, count))
                        }
                    }
                }
            }
            .drawBehind {
                val rect = pillRect(
                    width = size.width,
                    height = size.height,
                    inset = PillInset.roundToPx().toFloat(),
                    count = count,
                    position = pill(),
                    outset = PressOutset.toPx() * press.value,
                )
                if (rect.width > 0f && rect.height > 0f) {
                    drawRoundRect(
                        color = pillColor,
                        topLeft = rect.topLeft,
                        size = rect.size,
                        cornerRadius = CornerRadius(min(rect.width, rect.height) / 2f),
                    )
                }
            }
            .padding(horizontal = PillInset),
    ) {
        Row(Modifier.fillMaxSize()) {
            labels.forEachIndexed { index, label ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clearAndSetSemantics {
                            role = Role.Tab
                            selected = index == latestSelected
                            contentDescription = label
                            onClick {
                                latestOnSelect(index)
                                true
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.graphicsLayer {
                            val chosen = dockSelection(pill(), index)
                            alpha = if (selectedItem == null) {
                                lerp(unselectedAlpha, 1f, chosen)
                            } else {
                                unselectedAlpha * (1f - chosen)
                            }
                        },
                    ) { item(index) }
                    if (selectedItem != null) {
                        Box(Modifier.graphicsLayer { alpha = dockSelection(pill(), index) }) { selectedItem(index) }
                    }
                }
            }
        }
    }
}
