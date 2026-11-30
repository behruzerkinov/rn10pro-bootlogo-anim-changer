package dev.sweetlogostudio.app.ui.gallery

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import dev.sweetlogostudio.app.ui.component.FrameRing
import dev.sweetlogostudio.app.ui.component.decodeFrame
import dev.sweetlogostudio.app.ui.component.rememberIsStarted
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/**
 * Draws the frame [clip] is on, cropped to fill. The clock and the decoder run apart: a slow decode
 * skips frames instead of slowing time, and a fast scrub always decodes the latest one. A new frame
 * only redraws; nothing recomposes. While [frozen] the clock stands still. Draws nothing until the
 * first frame is decoded, so the still picture underneath shows through.
 */
@Composable
internal fun VideoFramePlayer(clip: VideoClip, frozen: () -> Boolean, modifier: Modifier = Modifier) {
    val state = clip.state
    val started = rememberIsStarted()
    val ring = remember(clip) { FrameRing() }
    var shown by remember(clip) { mutableStateOf<ImageBitmap?>(null) }
    var ready by remember(clip) { mutableStateOf(false) }
    val latestFrozen by rememberUpdatedState(frozen)

    DisposableEffect(ring) {
        onDispose {
            shown = null
            ring.releaseAll()
        }
    }

    LaunchedEffect(ring, started) {
        if (!started) return@LaunchedEffect

        suspend fun decoded(index: Int) = ring.ring[index]
            ?: withContext(Dispatchers.IO) { runCatching { decodeFrame(clip.frames[index]) }.getOrNull() }
                ?.also { ring.ring[index] = it }

        snapshotFlow { state.frame }.conflate().collect { index ->
            val bitmap = decoded(index)
            if (bitmap != null) {
                ring.current = bitmap
                shown = bitmap.asImageBitmap()
            }
            ready = true
            // One new picture per display frame at most. What was evicted last time round has been
            // off screen since before this frame, so only now is it safe to recycle.
            withFrameNanos { }
            ring.drainGraveyard()
            if (state.advancing) decoded((index + 1) % state.count)
            ring.evict()
        }
    }

    LaunchedEffect(clip, started) {
        if (!started) return@LaunchedEffect
        snapshotFlow { ready && state.advancing && !latestFrozen() }.distinctUntilChanged().collectLatest { run ->
            if (!run) return@collectLatest
            var last = withFrameNanos { it }
            while (true) {
                val now = withFrameNanos { it }
                state.tick(now - last)
                last = now
            }
        }
    }

    Canvas(modifier) {
        val image = shown ?: return@Canvas
        val crop = cropSource(image.width, image.height, size.width, size.height)
        drawImage(
            image = image,
            srcOffset = IntOffset(crop[0], crop[1]),
            srcSize = IntSize(crop[2], crop[3]),
            dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
        )
    }
}
