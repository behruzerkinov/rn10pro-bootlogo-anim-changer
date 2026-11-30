package dev.sweetlogostudio.app.ui.gallery

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private val EdgeZone = 56.dp

private enum class Mode { Undecided, Pager, Dismiss, Pinch, Pan }

/**
 * One-finger dismiss (pull down, or swipe in from a screen edge), pinch zoom and zoomed panning.
 *
 * Runs in the Initial pass, so it decides at touch slop before the pager under it sees the move:
 * once it claims a gesture it consumes the changes, otherwise it leaves them all to the pager.
 */
internal fun Modifier.viewerGestures(
    gallery: GalleryState,
    page: () -> Int,
    pageCount: () -> Int,
    enabled: () -> Boolean,
): Modifier = pointerInput(gallery) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (!enabled()) return@awaitEachGesture
        val edge = EdgeZone.toPx()
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var mode = Mode.Undecided
        var tracked: PointerId = down.id
        var released = false
        try {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) {
                    released = true
                    break
                }
                if (pressed.size >= 2 && (mode == Mode.Undecided || mode == Mode.Pan || mode == Mode.Pinch)) {
                    mode = Mode.Pinch
                }
                val change = pressed.firstOrNull { it.id == tracked }
                    ?: pressed.first().also {
                        // Velocity must not jump when the tracked finger lifts.
                        tracked = it.id
                        tracker.resetTracking()
                    }
                tracker.addPosition(change.uptimeMillis, change.position)

                if (mode == Mode.Undecided) {
                    val total = change.position - down.position
                    if (total.getDistance() <= viewConfiguration.touchSlop) continue
                    val horizontal = abs(total.x) > abs(total.y)
                    val axis = when {
                        gallery.zoom > 1.01f -> null
                        horizontal && total.x > 0f && (down.position.x <= edge || page() == 0) -> DismissAxis.FromLeft
                        horizontal && total.x < 0f && down.position.x >= size.width - edge && page() == pageCount() - 1 ->
                            DismissAxis.FromRight
                        !horizontal && total.y > 0f -> DismissAxis.Down
                        else -> null
                    }
                    mode = when {
                        gallery.zoom > 1.01f -> Mode.Pan
                        axis != null -> {
                            gallery.beginDrag(axis, down.position)
                            Mode.Dismiss
                        }
                        else -> Mode.Pager
                    }
                }

                when (mode) {
                    Mode.Dismiss -> {
                        gallery.dragBy(change.positionChange())
                        event.changes.forEach { it.consume() }
                    }
                    Mode.Pinch -> {
                        if (pressed.size >= 2) {
                            val centroid = event.calculateCentroid()
                            if (centroid != Offset.Unspecified) {
                                gallery.transform(
                                    centroid = centroid - gallery.shownRect.center,
                                    zoomChange = event.calculateZoom(),
                                    move = event.calculatePan(),
                                )
                            }
                        }
                        event.changes.forEach { it.consume() }
                    }
                    Mode.Pan -> {
                        gallery.panBy(change.positionChange())
                        event.changes.forEach { it.consume() }
                    }
                    else -> Unit
                }
            }
        } finally {
            when (mode) {
                Mode.Dismiss -> if (released) {
                    val v = tracker.calculateVelocity()
                    gallery.endDrag(Offset(v.x, v.y))
                } else {
                    gallery.cancelDrag()
                }
                Mode.Pinch, Mode.Pan -> gallery.settleZoom()
                else -> Unit
            }
        }
    }
}

/** Left-edge band excluded from the system back gesture (Android allows at most 200 dp). */
internal val EdgeBandWidth = 48.dp
internal val EdgeBandHeight = 200.dp
