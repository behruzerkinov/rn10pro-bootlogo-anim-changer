package dev.sweetlogostudio.app.ui.screen.library

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import dev.sweetlogostudio.app.data.model.LogoEntry
import dev.sweetlogostudio.app.data.model.MainUiState
import dev.sweetlogostudio.app.data.model.PillKind
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel

/** MIME types offered by the logo library's Add button. */
internal val LogoPickerMimeTypes = arrayOf("application/zip", "application/octet-stream", "image/*", "video/*")

/** Pictures and videos go to Studio; splash zips and logo.img go through the import path. */
internal fun logoPickGoesToStudio(mime: String?): Boolean =
    mime != null && (mime.startsWith("image/") || mime.startsWith("video/"))

/**
 * Logo library (pushed by the + on the Logo tab). Add opens the system picker: pictures/videos open
 * Studio (MainActivity pushes Route.Studio once the source loads), zip/img are validated and imported
 * (the ViewModel then opens the new logo's preview).
 */
@Composable
fun LogoLibrary(
    state: MainUiState,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val mime = context.contentResolver.getType(uri)
        if (logoPickGoesToStudio(mime)) {
            viewModel.openStudioSource(uri, null, makeBootAnim = false)
        } else {
            viewModel.importUri(uri)
        }
    }

    LibraryScreen(
        title = "Logos",
        items = state.entries,
        key = { it.id },
        selectable = ::isLogoSelectable,
        name = { it.name },
        subtitle = { entry ->
            val onPhone = entry.current || entry.id == state.deviceInfo.currentEntry
            if (onPhone) "${entry.sourceLabel} · On phone" else entry.sourceLabel
        },
        emptyTitle = "No logos yet",
        emptyHint = "Tap + to add a splash zip, logo.img, picture or video.",
        deleteNoun = { n -> if (n == 1) "logo" else "logos" },
        deleteNote = "They are removed from your library. The logo on your phone does not change.",
        onBack = onBack,
        onAdd = { picker.launch(LogoPickerMimeTypes) },
        onOpen = { onOpen(it.id) },
        onDelete = { ids -> ids.forEach(viewModel::deleteLogo) },
        onProtectedTap = { viewModel.showPill("Built-in & original logos are protected", PillKind.Info) },
    ) { entry ->
        LogoThumb(entry, viewModel)
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.LogoThumb(entry: LogoEntry, viewModel: MainViewModel) {
    val bitmap by produceState<Bitmap?>(null, entry.id, entry.imageSha) {
        value = viewModel.loadPreviewBitmap(entry)
    }
    // Exact 9:20 card, so Fit shows the whole screen with no bars.
    BitmapFill(bitmap, ContentScale.Fit)
}
