package dev.sweetlogostudio.app.ui.gallery

import androidx.compose.runtime.Immutable
import dev.sweetlogostudio.app.data.model.AnimEndMode
import dev.sweetlogostudio.app.data.model.BootAnimEntry
import dev.sweetlogostudio.app.data.model.LogoEntry
import dev.sweetlogostudio.app.data.model.MainUiState
import dev.sweetlogostudio.app.ui.screen.library.animSubtitle
import dev.sweetlogostudio.app.ui.screen.library.isLogoSelectable
import java.util.Locale

enum class GalleryKind(val title: String) { Logo("Logos"), Anim("Animations") }

enum class LogoFilter(val label: String) { All("All"), BuiltIn("Built-in"), Mine("Mine") }

/** [Hold] is "hold last frame"; it is offered only while the library has both playback modes. */
enum class AnimFilter(val label: String) { All("All"), Active("Active"), Hold("Hold") }

/** Everything that decides which pictures a gallery shows, and in what order. */
@Immutable
data class GalleryView(
    val logoFilter: LogoFilter = LogoFilter.All,
    val animFilter: AnimFilter = AnimFilter.All,
    val sort: GallerySort = GallerySort.OldestFirst,
    /** Stays listed even if it stops matching: the animation being viewed under "Active". */
    val keep: String? = null,
)

/** One picture in a gallery: a logo or a boot animation. */
@Immutable
data class GalleryItem(
    val id: String,
    /** Changes when the picture behind [id] changes; keys the thumbnail cache. */
    val stamp: String,
    val title: String,
    val subtitle: String,
    /** The logo on the phone / the boot animation that plays. */
    val isCurrent: Boolean,
    val deletable: Boolean,
    /** "0:03" on animation tiles, like iOS video durations. */
    val duration: String? = null,
    val logo: LogoEntry? = null,
    val anim: BootAnimEntry? = null,
    /** When it was added, epoch seconds; 0 = unknown. */
    val created: Long = 0L,
    /** Shipped with the app or read from the phone: its [created] is only when it was set up. */
    val builtIn: Boolean = false,
)

internal fun clipDuration(seconds: Float): String {
    val total = if (seconds <= 0f) 0 else maxOf(1, Math.round(seconds))
    return String.format(Locale.US, "%d:%02d", total / 60, total % 60)
}

internal fun logoItems(
    state: MainUiState,
    filter: LogoFilter,
    sort: GallerySort = GallerySort.OldestFirst,
): List<GalleryItem> = orderForGallery(
    state.entries
        .filter {
            when (filter) {
                LogoFilter.All -> true
                LogoFilter.BuiltIn -> it.source == "pack"
                LogoFilter.Mine -> it.isMine || it.source == "original"
            }
        }
        .map { e ->
            val onPhone = e.current || e.id == state.deviceInfo.currentEntry
            GalleryItem(
                id = e.id,
                stamp = "logo:${e.id}:${e.imageSha}:${e.slots.firstOrNull().orEmpty()}",
                title = e.name,
                subtitle = if (onPhone) "${e.sourceLabel} · On phone" else e.sourceLabel,
                isCurrent = onPhone,
                deletable = isLogoSelectable(e),
                logo = e,
                created = e.created,
                builtIn = e.source == "pack" || e.source == "original",
            )
        },
    sort,
)

private fun isHold(anim: BootAnimEntry): Boolean = anim.mode == AnimEndMode.Hold.value

/** The tabs the animation gallery offers for [anims]. */
internal fun animFilters(anims: List<BootAnimEntry>): List<AnimFilter> =
    if (anims.any(::isHold) && !anims.all(::isHold)) {
        AnimFilter.entries
    } else {
        listOf(AnimFilter.All, AnimFilter.Active)
    }

internal fun animItems(
    state: MainUiState,
    filter: AnimFilter = AnimFilter.All,
    sort: GallerySort = GallerySort.OldestFirst,
    keep: String? = null,
): List<GalleryItem> {
    // A tab that has disappeared (its last animation was deleted) behaves like "All".
    val shown = if (filter in animFilters(state.anims)) filter else AnimFilter.All
    val items = state.anims.mapNotNull { a ->
        val active = a.active || a.id == state.activeAnimId
        val matches = when (shown) {
            AnimFilter.All -> true
            AnimFilter.Active -> active
            AnimFilter.Hold -> isHold(a)
        }
        if (!matches && a.id != keep) return@mapNotNull null
        GalleryItem(
            id = a.id,
            stamp = "anim:${a.id}:${a.sha256}",
            title = a.name,
            subtitle = animSubtitle(a, active),
            isCurrent = active,
            deletable = true,
            duration = clipDuration(a.durationSec),
            anim = a,
            created = a.created,
        )
    }
    return orderForGallery(items, sort)
}

/** The pictures of one gallery, in the order both the grid and the viewer show them. */
internal fun galleryItems(kind: GalleryKind, state: MainUiState, view: GalleryView): List<GalleryItem> =
    when (kind) {
        GalleryKind.Logo -> logoItems(state, view.logoFilter, view.sort)
        GalleryKind.Anim -> animItems(state, view.animFilter, view.sort, view.keep)
    }

/** Page to show after the current one disappears (deleted): same slot, or the new last one. */
internal fun neighbourAfterRemoval(oldIds: List<String>, newIds: List<String>, current: String): String? {
    if (newIds.isEmpty()) return null
    if (current in newIds) return current
    val at = oldIds.indexOf(current).coerceAtLeast(0)
    return newIds[at.coerceAtMost(newIds.lastIndex)]
}
