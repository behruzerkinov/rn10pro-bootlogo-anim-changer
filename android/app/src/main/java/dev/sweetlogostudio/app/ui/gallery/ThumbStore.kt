package dev.sweetlogostudio.app.ui.gallery

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_THUMB_HEIGHT = 960

/** Enough for a 48 dp filmstrip thumb on the densest screens. */
private const val MINI_HEIGHT = 192

private fun Bitmap.scaledToHeight(target: Int): Bitmap =
    if (height <= target) {
        this
    } else {
        Bitmap.createScaledBitmap(this, (width * target / height).coerceAtLeast(1), target, true)
    }

/** Halves down to [MINI_HEIGHT] first: one big bilinear step would alias. */
private fun Bitmap.mini(): Bitmap {
    var out = this
    while (out.height >= MINI_HEIGHT * 2) out = out.scaledToHeight(out.height / 2)
    return out.scaledToHeight(MINI_HEIGHT)
}

/**
 * Decoded previews shared by the grid, the viewer and its filmstrip. The viewer reads the very
 * bitmap the tapped tile shows, synchronously, so the first frame of the zoom is never blank.
 */
@Stable
class ThumbStore {
    private val images = mutableStateMapOf<String, ImageBitmap>()
    private val minis = mutableStateMapOf<String, ImageBitmap>()

    /** Decodes under way, so the grid, the viewer and preloading never do the same one twice. */
    private val loading = HashMap<String, CompletableDeferred<Unit>>()

    operator fun get(stamp: String): ImageBitmap? = images[stamp]

    /** The filmstrip's small copy. */
    fun mini(stamp: String): ImageBitmap? = minis[stamp]

    /** Main thread only. */
    suspend fun load(item: GalleryItem, viewModel: MainViewModel) {
        while (!images.containsKey(item.stamp)) {
            val running = loading[item.stamp]
            if (running != null) {
                // If that caller is cancelled, the loop takes the decode over.
                running.await()
                continue
            }
            val done = CompletableDeferred<Unit>()
            loading[item.stamp] = done
            try {
                if (!decode(item, viewModel)) return
            } finally {
                loading.remove(item.stamp)
                done.complete(Unit)
            }
        }
    }

    private suspend fun decode(item: GalleryItem, viewModel: MainViewModel): Boolean {
        val source = when {
            item.logo != null -> viewModel.loadPreviewBitmap(item.logo)
            item.anim != null -> viewModel.loadAnimPreviewBitmap(item.anim)
            else -> null
        } ?: return false
        val (image, mini) = withContext(Dispatchers.Default) {
            val small = source.scaledToHeight(MAX_THUMB_HEIGHT)
            // Uploaded to the GPU off the UI thread.
            small.asImageBitmap().also { it.prepareToDraw() } to
                small.mini().asImageBitmap().also { it.prepareToDraw() }
        }
        minis[item.stamp] = mini
        images[item.stamp] = image
        return true
    }
}

/** The thumbnail for [item], loading it on first use. */
@Composable
fun rememberThumb(store: ThumbStore, item: GalleryItem, viewModel: MainViewModel): ImageBitmap? {
    LaunchedEffect(store, item.stamp) { store.load(item, viewModel) }
    // Derived, so another picture arriving (preloading) does not recompose this one.
    val image by remember(store, item.stamp) { derivedStateOf { store[item.stamp] } }
    return image
}
