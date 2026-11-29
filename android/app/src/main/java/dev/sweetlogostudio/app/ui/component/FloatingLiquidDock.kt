package dev.sweetlogostudio.app.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.data.model.MainTab
import dev.sweetlogostudio.app.ui.component.kit.AppSurface
import dev.sweetlogostudio.app.ui.component.kit.dockPillPosition
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import androidx.compose.ui.graphics.luminance
import kotlin.math.abs
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Tab index under [x] for a bar of [width] split into [count] equal slots; edges belong to the
 * next slot, the far edge to the last one, and anything outside is clamped.
 */
fun dockIndexAt(x: Float, width: Float, count: Int): Int {
    if (count <= 0 || width <= 0f || x.isNaN()) return 0
    return (x / (width / count)).toInt().coerceIn(0, count - 1)
}

private fun MainTab.icon(): ImageVector = when (this) {
    MainTab.Home -> Icons.Rounded.Home
    MainTab.Logo -> Icons.Rounded.GridView
    MainTab.Animation -> Icons.Rounded.PlayArrow
    MainTab.Settings -> Icons.Rounded.Settings
}

private val BarHeight = 64.dp
private val BarInset = 4.dp
private val PlusGap = 10.dp
private val PillFollow = spring<Float>(dampingRatio = 0.85f, stiffness = 900f)
private val PillSettle = spring<Float>(dampingRatio = 1f, stiffness = 500f)
private const val HANDOFF_MS = 180
private const val HANDOFF_WAIT_MS = 900L

/**
 * Stateless floating dock: a pill bar with the four tabs plus a separate 56 dp round + button.
 *
 * - The selection pill is derived only from [selected] (animated), or from [pillPosition] when given
 *   (root pager position, so the pill follows a swipe). Nothing else moves it except a live drag.
 * - Every tap calls [onSelect] unconditionally. A drag moves the pill locally (damped follow);
 *   release calls [onSelect] with the tab under the finger, a cancelled drag returns to [selected].
 * - The + is meant to be visible on every tab ([plusVisible] defaults to true; false scales it out
 *   and collapses its slot). [onPlus] receives its bounds on click and
 *   [onPlusBounds] reports them whenever it rests fully visible and in place (for the plus morph).
 * - [barOffsetFraction]: 0 in place, 1 slid fully off the bottom.
 * - Bar and + backgrounds are [AppSurface] (glass / blur / solid follows the setting). No haptics.
 */
@Composable
fun FloatingDock(
    selected: MainTab,
    onSelect: (MainTab) -> Unit,
    plusVisible: Boolean = true,
    onPlus: (Rect) -> Unit,
    barOffsetFraction: () -> Float,
    modifier: Modifier = Modifier,
    pillPosition: (() -> Float)? = null,
    onPlusBounds: (Rect) -> Unit = {},
) {
    val palette = LocalAppPalette.current
    val dark = palette.page.luminance() < 0.5f
    val density = LocalDensity.current
    val tabs = MainTab.entries
    val maxIndex = tabs.lastIndex
    val scope = rememberCoroutineScope()

    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestSelected by rememberUpdatedState(selected)
    // State object, read only inside graphicsLayer / gesture code (no per-frame recomposition).
    val animatedSelected = animateFloatAsState(selected.ordinal.toFloat(), PillSettle, label = "dockPill")
    val latestPillPosition by rememberUpdatedState(pillPosition)
    val source: () -> Float = { latestPillPosition?.invoke() ?: animatedSelected.value }

    // Local drag override, blended in/out by `weight` so hand-offs never jump.
    val override = remember { Animatable(0f) }
    val weight = remember { Animatable(0f) }
    val dragScale = remember { Animatable(0f) }
    val handoff = remember { arrayOfNulls<Job>(1) }
    fun pill(): Float = dockPillPosition(source(), override.value, weight.value, maxIndex)

    fun releaseOverride(target: Int?) {
        handoff[0]?.cancel()
        handoff[0] = scope.launch {
            launch { dragScale.animateTo(0f, PillSettle) }
            if (target != null) {
                override.animateTo(target.toFloat(), PillSettle)
                withTimeoutOrNull(HANDOFF_WAIT_MS) {
                    snapshotFlow { abs(source() - target) < 0.01f }.first { it }
                }
            }
            weight.animateTo(0f, tween(HANDOFF_MS))
        }
    }

    var barWidthPx by remember { mutableFloatStateOf(0f) }
    val insetPx = with(density) { BarInset.toPx() }
    fun innerWidth() = (barWidthPx - 2 * insetPx).coerceAtLeast(1f)
    fun indexAt(x: Float) = dockIndexAt(x - insetPx, innerWidth(), tabs.size)
    fun fingerPosition(x: Float) =
        ((x - insetPx) / (innerWidth() / tabs.size) - 0.5f).coerceIn(0f, maxIndex.toFloat())

    val plusProgress by animateFloatAsState(
        targetValue = if (plusVisible) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.9f, stiffness = 520f),
        label = "dockPlus",
    )
    val latestBarOffset by rememberUpdatedState(barOffsetFraction)

    Row(
        modifier
            .graphicsLayer { translationY = latestBarOffset() * size.height }
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = AppDimens.PageMargin, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppSurface(
            shape = CircleShape,
            modifier = Modifier
                .weight(1f)
                .height(BarHeight)
                .onSizeChanged { barWidthPx = it.width.toFloat() }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val slop = viewConfiguration.touchSlop
                        var dragging = false
                        var movedVertically = false
                        var upX: Float? = null
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                upX = change.position.x
                                break
                            }
                            if (change.isConsumed && !dragging) break
                            val dx = change.position.x - down.position.x
                            val dy = change.position.y - down.position.y
                            if (!dragging && abs(dy) > slop && abs(dy) > abs(dx)) movedVertically = true
                            if (!dragging && !movedVertically && abs(dx) > slop) {
                                dragging = true
                                handoff[0]?.cancel()
                                val from = pill()
                                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                    override.snapTo(from)
                                    weight.snapTo(1f)
                                }
                                scope.launch { dragScale.animateTo(1f, PillSettle) }
                            }
                            if (dragging) {
                                change.consume()
                                val target = fingerPosition(change.position.x)
                                scope.launch(start = CoroutineStart.UNDISPATCHED) { override.animateTo(target, PillFollow) }
                            }
                        }
                        val x = upX
                        when {
                            dragging && x != null -> {
                                val index = indexAt(x)
                                latestOnSelect(tabs[index])
                                releaseOverride(index)
                            }
                            dragging -> releaseOverride(latestSelected.ordinal) // cancelled drag
                            x != null && !movedVertically -> {
                                latestOnSelect(tabs[indexAt(x)])
                                if (weight.value > 0f) releaseOverride(null)
                            }
                        }
                    }
                },
        ) {
            // Selection pill.
            if (barWidthPx > 0f) {
                val tabWidthPx = innerWidth() / tabs.size
                val tabWidthDp = with(density) { tabWidthPx.toDp() }
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .graphicsLayer {
                            translationX = insetPx + pill() * tabWidthPx
                            val s = 1f + 0.10f * dragScale.value
                            scaleX = s
                            scaleY = s
                        }
                        .size(tabWidthDp, BarHeight - BarInset * 2)
                        .background(
                            if (dark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.06f),
                            CircleShape,
                        ),
                )
            }
            Row(Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = BarInset)) {
                tabs.forEach { tab ->
                    val isSelected = tab == selected
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clearAndSetSemantics {
                                role = Role.Tab
                                this.selected = isSelected
                                contentDescription = tab.label
                                onClick {
                                    latestOnSelect(tab)
                                    true
                                }
                            },
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(tab.icon(), contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(22.dp))
                        Text(
                            text = tab.label,
                            color = palette.textPrimary,
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }

        // + slot: gap + 56 dp button. It only collapses if a caller hides the + (the app shows it on
        // every tab); width and scale are read in the layout / draw phase.
        Box(
            Modifier.layout { measurable, constraints ->
                val p = plusProgress.coerceIn(0f, 1f)
                val w = ((PlusGap + AppDimens.PlusButton).toPx() * p).roundToInt()
                val placeable = measurable.measure(Constraints.fixed(AppDimens.PlusButton.roundToPx(), AppDimens.PlusButton.roundToPx()))
                layout(w, placeable.height) { placeable.place(w - placeable.width, 0) }
            },
        ) {
            PlusButton(
                enabled = plusVisible,
                modifier = Modifier.graphicsLayer {
                    scaleX = plusProgress
                    scaleY = plusProgress
                    alpha = plusProgress.coerceIn(0f, 1f)
                },
                onBounds = { rect ->
                    if (plusVisible && plusProgress >= 0.999f && latestBarOffset() == 0f) onPlusBounds(rect)
                },
                onClick = onPlus,
            )
        }
    }
}

@Composable
private fun PlusButton(
    enabled: Boolean,
    modifier: Modifier,
    onBounds: (Rect) -> Unit,
    onClick: (Rect) -> Unit,
) {
    val palette = LocalAppPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(if (pressed) 0.94f else 1f, label = "plusPress")
    val bounds = remember { arrayOf(Rect.Zero) }
    AppSurface(
        shape = CircleShape,
        modifier = modifier
            .size(AppDimens.PlusButton)
            .onGloballyPositioned {
                bounds[0] = it.boundsInRoot()
                onBounds(bounds[0])
            }
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClickLabel = "Create",
            ) { onClick(bounds[0]) }
            .semantics { contentDescription = "Create" },
    ) {
        Icon(
            Icons.Rounded.Add,
            contentDescription = null,
            tint = palette.textPrimary,
            modifier = Modifier.size(28.dp).align(Alignment.Center),
        )
    }
}
