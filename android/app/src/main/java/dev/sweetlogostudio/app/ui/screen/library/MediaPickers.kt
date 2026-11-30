package dev.sweetlogostudio.app.ui.screen.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import dev.sweetlogostudio.app.data.model.BootAnimEntry
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel
import java.util.Locale

/** MIME types offered when adding a logo. */
internal val LogoPickerMimeTypes = arrayOf("application/zip", "application/octet-stream", "image/*", "video/*")

/** MIME types offered when adding a boot animation. */
internal val AnimPickerMimeTypes = arrayOf("video/*", "image/gif", "image/webp")

/** Pictures and videos go to Studio; splash zips and logo.img go through the import path. */
internal fun logoPickGoesToStudio(mime: String?): Boolean =
    mime != null && (mime.startsWith("image/") || mime.startsWith("video/"))

internal fun animSubtitle(anim: BootAnimEntry, active: Boolean): String {
    val base = String.format(Locale.US, "%.1fs · %d fps", anim.durationSec, anim.fps)
    return if (active) "$base · Current" else base
}

/**
 * Opens the system picker for a new logo: pictures/videos open Studio (MainActivity pushes
 * Route.Studio once the source loads), zip/img are validated and imported.
 */
@Composable
fun rememberLogoPicker(viewModel: MainViewModel): () -> Unit {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (logoPickGoesToStudio(context.contentResolver.getType(uri))) {
            viewModel.openStudioSource(uri, null, makeBootAnim = false)
        } else {
            viewModel.importUri(uri)
        }
    }
    return { picker.launch(LogoPickerMimeTypes) }
}

/** Opens the system picker and loads the source into Studio as a boot animation. */
@Composable
fun rememberAnimPicker(viewModel: MainViewModel): () -> Unit {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.openStudioSource(uri, null, makeBootAnim = true)
    }
    return { picker.launch(AnimPickerMimeTypes) }
}
