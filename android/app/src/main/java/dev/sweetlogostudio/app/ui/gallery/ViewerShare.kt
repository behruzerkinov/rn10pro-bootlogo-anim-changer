package dev.sweetlogostudio.app.ui.gallery

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.content.FileProvider
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Inside cacheDir, which res/xml/file_paths.xml lets the FileProvider serve. */
private const val SHARE_DIR = "share"

/** Older exports are removed; newer ones may still be being read by the app they went to. */
private const val SHARE_KEEP_MS = 60L * 60L * 1000L

/**
 * Writes what [item] shows as a PNG in the cache: the full logo picture, or frame [frame] of an
 * animation. Null when there is no picture to read.
 */
internal suspend fun exportPicture(
    context: Context,
    item: GalleryItem,
    frame: Int,
    viewModel: MainViewModel,
): File? {
    // The slot and preview bitmaps are shared caches: never recycled here.
    val still: Bitmap? = item.logo?.let { logo ->
        logo.slots.firstOrNull()?.takeIf { it.isNotBlank() }?.let { viewModel.loadSlotBitmap(it) }
            ?: viewModel.loadPreviewBitmap(logo)
    }
    val frameFile = item.anim?.let { viewModel.loadAnimFrames(it).getOrNull(frame) }
    if (still == null && frameFile == null) return null
    return withContext(Dispatchers.IO) {
        // A frame is decoded afresh at full size; the player's copies are scaled down.
        val bitmap = still ?: frameFile?.let { BitmapFactory.decodeFile(it.absolutePath) }
            ?: return@withContext null
        val dir = File(context.cacheDir, SHARE_DIR).apply { mkdirs() }
        val stale = System.currentTimeMillis() - SHARE_KEEP_MS
        dir.listFiles()?.forEach { if (it.lastModified() < stale) it.delete() }
        val out = File(dir, shareFileName(item.title, if (frameFile != null) frame else null))
        val written = out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (bitmap !== still) bitmap.recycle()
        if (written) out else null
    }
}

/** Opens the system share sheet for a PNG made by [exportPicture]. */
internal fun sharePicture(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND)
        .setType("image/png")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The clip carries the read grant to the chooser, so it can show a preview.
    send.clipData = ClipData.newRawUri(file.name, uri)
    context.startActivity(Intent.createChooser(send, null))
}
