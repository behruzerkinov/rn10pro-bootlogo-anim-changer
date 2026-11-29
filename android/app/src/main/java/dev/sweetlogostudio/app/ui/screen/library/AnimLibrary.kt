package dev.sweetlogostudio.app.ui.screen.library

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import dev.sweetlogostudio.app.data.model.BootAnimEntry
import dev.sweetlogostudio.app.data.model.MainUiState
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel
import java.util.Locale

/** MIME types offered by the animation library's Add button. */
internal val AnimPickerMimeTypes = arrayOf("video/*", "image/gif", "image/webp")

internal fun animSubtitle(anim: BootAnimEntry, active: Boolean): String {
    val base = String.format(Locale.US, "%.1fs · %d fps", anim.durationSec, anim.fps)
    return if (active) "$base · Current" else base
}

/**
 * Animation library (pushed by the + on the Animation tab): the history of added videos, newest
 * first. Add opens the system picker and loads the source into Studio as a boot animation.
 * Every animation is selectable, including the active one.
 */
@Composable
fun AnimLibrary(
    state: MainUiState,
    viewModel: MainViewModel,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.openStudioSource(uri, null, makeBootAnim = true)
    }
    val anims = remember(state.anims) { state.anims.sortedByDescending { it.created } }

    LibraryScreen(
        title = "Animations",
        items = anims,
        key = { it.id },
        selectable = { true },
        name = { it.name },
        subtitle = { animSubtitle(it, it.active || it.id == state.activeAnimId) },
        emptyTitle = "No animations yet",
        emptyHint = "Tap + to turn a video, GIF or WebP into a boot animation.",
        deleteNoun = { n -> if (n == 1) "animation" else "animations" },
        deleteNote = "They are removed from your library. If one is set as the boot animation, the ROM animation plays instead.",
        onBack = onBack,
        onAdd = { picker.launch(AnimPickerMimeTypes) },
        onOpen = { onOpen(it.id) },
        onDelete = { ids -> ids.forEach(viewModel::deleteBootAnim) },
    ) { anim ->
        AnimThumb(anim, viewModel)
    }
}

@Composable
private fun BoxScope.AnimThumb(anim: BootAnimEntry, viewModel: MainViewModel) {
    val bitmap by produceState<Bitmap?>(null, anim.id, anim.sha256) {
        value = viewModel.loadAnimPreviewBitmap(anim)
    }
    BitmapFill(bitmap)
}
