package dev.sweetlogostudio.app.ui.component

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.withFrameMillis
import dev.sweetlogostudio.app.core.anim.loopFrameIndexAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Smooth looping frame-sequence player. Decodes frames on [Dispatchers.IO] at a reduced size
 * and keeps at most 3 decoded bitmaps alive (previous / current / next); evicted ones are
 * recycled only once they are no longer on screen.
 */
@Composable
fun AnimLoopPlayer(
    frames: List<File>,
    fps: Int,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val started = rememberIsStarted()
    val holder = remember(frames) { FrameRing() }
    var shown by remember(holder) { mutableStateOf<ImageBitmap?>(null) }

    // Free everything only when leaving composition (or when the frame list changes);
    // pausing keeps the last bitmap on screen.
    DisposableEffect(holder) { onDispose { holder.releaseAll() } }

    LaunchedEffect(holder, fps, started) {
        if (!started || frames.isEmpty()) return@LaunchedEffect
        val t0 = withFrameMillis { it }
        var lastIdx = -1
        while (true) {
            val now = withFrameMillis { it }
            holder.drainGraveyard()
            val idx = loopFrameIndexAt(now - t0, fps, frames.size, true)
            if (idx == lastIdx) continue
            val bmp = holder.ring[idx] ?: withContext(Dispatchers.IO) { decodeFrame(frames[idx]) }
                ?.also { holder.ring[idx] = it }
            if (bmp != null) {
                holder.current = bmp
                shown = bmp.asImageBitmap()
                lastIdx = idx
            }
            // Decode the next frame ahead so the following tick is a cache hit.
            val next = (idx + 1) % frames.size
            if (next != idx && holder.ring[next] == null) {
                withContext(Dispatchers.IO) { decodeFrame(frames[next]) }?.let { holder.ring[next] = it }
            }
            holder.evict()
        }
    }

    shown?.let { Image(bitmap = it, contentDescription = null, modifier = modifier, contentScale = contentScale) }
}

/**
 * Which ring keys to evict so that at most [max] remain, never evicting the entry whose value is
 * [protectedValue] (compared by identity: that bitmap is the one currently on screen).
 */
internal fun <T : Any> evictionVictims(entries: List<Pair<Int, T>>, protectedValue: T?, max: Int): List<Int> {
    val victims = ArrayList<Int>()
    var size = entries.size
    for ((key, value) in entries) {
        if (size <= max) break
        if (value === protectedValue) continue
        victims.add(key)
        size--
    }
    return victims
}

/** Decoded-frame ring (<= 3) plus a graveyard recycled one tick after eviction. */
internal class FrameRing {
    val ring = LinkedHashMap<Int, Bitmap>()
    var current: Bitmap? = null
    private val graveyard = ArrayList<Bitmap>()

    fun evict() {
        evictionVictims(ring.entries.map { it.key to it.value }, current, 3).forEach { k ->
            ring.remove(k)?.let { graveyard.add(it) }
        }
    }

    fun drainGraveyard() {
        graveyard.forEach { if (it !== current && !it.isRecycled) it.recycle() }
        graveyard.clear()
    }

    fun releaseAll() {
        graveyard.forEach { if (!it.isRecycled) it.recycle() }
        ring.values.forEach { if (!it.isRecycled) it.recycle() }
        graveyard.clear()
        ring.clear()
        current = null
    }
}

/** True while the host lifecycle is at least STARTED (playback pauses otherwise). */
@Composable
fun rememberIsStarted(): Boolean {
    val owner = LocalLifecycleOwner.current
    var started by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, _ ->
            started = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return started
}

private const val TARGET_DECODE_PX = 720

/** [file] sampled down while its longest side stays at least [targetPx]. Blocking. */
internal fun decodeFrame(file: File, targetPx: Int = TARGET_DECODE_PX): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    var sample = 1
    val longest = maxOf(bounds.outWidth, bounds.outHeight)
    while (longest / (sample * 2) >= targetPx) sample *= 2
    return BitmapFactory.decodeFile(
        file.absolutePath,
        BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888 }
    )
}
