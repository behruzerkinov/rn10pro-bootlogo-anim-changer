package dev.sweetlogostudio.app.ui.component.kit

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import dev.sweetlogostudio.app.ui.motion.DecelerateEasing
import dev.sweetlogostudio.app.ui.motion.sheetShouldDismiss
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

private const val SHEET_ENTER_MS = 380
private const val SHEET_EXIT_MS = 260
private const val HIDDEN = Float.MAX_VALUE

/**
 * Bottom sheet drawn in-layout: place it last inside a full-screen Box. For glass, put it in a
 * [BackdropHost] overlay (it then samples the host's background); otherwise it renders Solid/elevated.
 *
 * Finger-following drag anywhere on the sheet; release uses [sheetShouldDismiss]. Scrollable content
 * scrolls first: the sheet only moves down once the content is at its top, and moves back up before
 * the content scrolls again (nested-scroll hand-off). Grabber 36×5 dp, top corners 28 dp.
 * Back press, scrim tap or drag dismiss call [onDismiss]; the caller then sets [visible] = false.
 */
@Composable
fun AppSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalAppPalette.current
    val scope = rememberCoroutineScope()
    val latestDismiss by rememberUpdatedState(onDismiss)
    val latestVisible by rememberUpdatedState(visible)

    val height = remember { mutableFloatStateOf(0f) }
    // 0 = fully shown; height = hidden below the screen.
    val offset = remember { Animatable(HIDDEN) }
    var composed by remember { mutableStateOf(visible) }
    val heightKnown = height.floatValue > 0f

    LaunchedEffect(visible, heightKnown) {
        val h = height.floatValue
        if (visible) {
            composed = true
            if (h <= 0f) return@LaunchedEffect
            if (offset.value > h) offset.snapTo(h)
            offset.animateTo(0f, tween(SHEET_ENTER_MS, easing = DecelerateEasing))
        } else if (composed) {
            if (h > 0f && offset.value < h) offset.animateTo(h, tween(SHEET_EXIT_MS, easing = DecelerateEasing))
            composed = false
            offset.snapTo(HIDDEN)
        }
    }

    BackHandler(enabled = visible) { latestDismiss() }
    if (!composed) return

    val controller = remember(scope) { SheetDragController(scope, offset, height) { if (latestVisible) latestDismiss() } }

    Box(Modifier.fillMaxSize()) {
        // Scrim: tap outside dismisses.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = controller.shownFraction() }
                .background(Color.Black.copy(alpha = 0.28f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    if (latestVisible) controller.dismiss()
                },
        )
        val shape = RoundedCornerShape(topStart = AppDimens.SheetRadius, topEnd = AppDimens.SheetRadius)
        AppSurface(
            shape = shape,
            solidColor = palette.elevated,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { height.floatValue = it.height.toFloat() }
                .graphicsLayer {
                    val h = height.floatValue
                    translationY = offset.value.coerceAtMost(if (h > 0f) h else size.height)
                }
                .nestedScroll(controller.connection)
                .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { delta -> controller.dragBy(delta) },
                    onDragStopped = { velocity -> controller.settle(velocity) },
                )
                // Swallow taps so they don't reach the scrim.
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp)) {
                Box(
                    Modifier
                        .padding(top = 6.dp, bottom = 10.dp)
                        .size(36.dp, 5.dp)
                        .background(palette.textSecondary.copy(alpha = 0.45f), CircleShape)
                        .align(Alignment.CenterHorizontally),
                )
                content()
            }
        }
    }
}

private class SheetDragController(
    private val scope: CoroutineScope,
    private val offset: Animatable<Float, *>,
    private val height: androidx.compose.runtime.MutableFloatState,
    private val onDismissed: () -> Unit,
) {
    fun shownFraction(): Float {
        val h = height.floatValue
        return if (h > 0f) 1f - offset.value.coerceIn(0f, h) / h else 0f
    }

    private fun current(): Float = offset.value.let { if (it == HIDDEN) 0f else it }

    /** Moves the sheet by [delta] px (positive = down); returns the part actually applied. */
    fun dragBy(delta: Float): Float {
        val from = current()
        val to = (from + delta).coerceAtLeast(0f)
        if (to == from) return 0f
        scope.launch(start = CoroutineStart.UNDISPATCHED) { offset.snapTo(to) }
        return to - from
    }

    fun settle(velocity: Float) {
        if (sheetShouldDismiss(current(), height.floatValue, velocity)) {
            dismiss()
        } else {
            scope.launch { offset.animateTo(0f, tween(SHEET_EXIT_MS, easing = DecelerateEasing)) }
        }
    }

    fun dismiss() {
        scope.launch {
            offset.animateTo(height.floatValue, tween(SHEET_EXIT_MS, easing = DecelerateEasing))
            onDismissed()
        }
    }

    val connection = object : NestedScrollConnection {
        // Finger moving up while the sheet is pulled down: raise the sheet before the content scrolls.
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
            if (available.y < 0f && current() > 0f && source == NestedScrollSource.UserInput) {
                Offset(0f, dragBy(available.y))
            } else {
                Offset.Zero
            }

        // Content is at its top and the finger keeps pulling down: move the sheet.
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
            if (available.y > 0f && source == NestedScrollSource.UserInput) Offset(0f, dragBy(available.y)) else Offset.Zero

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (current() <= 0f) return Velocity.Zero
            settle(available.y)
            return available
        }
    }
}
