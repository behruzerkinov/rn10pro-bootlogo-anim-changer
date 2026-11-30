package dev.sweetlogostudio.app.ui.screen.library

import androidx.compose.runtime.Immutable
import dev.sweetlogostudio.app.data.model.LogoEntry

/**
 * iOS Photos-style multi-select state for a library grid. [active] is selection mode (top bar shows
 * "Cancel", tiles show checkmark circles); it stays on with zero ids until [exit] is called.
 */
@Immutable
data class SelectionState(val active: Boolean = false, val ids: Set<String> = emptySet())

/** Adds or removes [id]; non-selectable items are ignored. Never leaves selection mode by itself. */
fun SelectionState.toggle(id: String, selectable: Boolean): SelectionState {
    if (!selectable) return this
    return copy(active = true, ids = if (id in ids) ids - id else ids + id)
}

/** "Select all": [selectable] are the ids that may be chosen. */
fun SelectionState.selectAll(selectable: List<String>): SelectionState =
    copy(active = true, ids = selectable.toSet())

/** Long-press: enters selection mode, selecting [id] when it is selectable. */
fun SelectionState.enter(id: String, selectable: Boolean): SelectionState =
    copy(active = true, ids = if (selectable) ids + id else ids)

/** Leaves selection mode and clears every id. */
fun SelectionState.exit(): SelectionState = SelectionState()

/** Drops ids that are no longer in the library (e.g. just deleted); keeps the mode as is. */
fun SelectionState.retain(existing: Set<String>): SelectionState {
    val kept = ids.intersect(existing)
    return if (kept.size == ids.size) this else copy(ids = kept)
}

/** User logos can be deleted; built-in packs, the original backup and locked entries cannot. */
fun isLogoSelectable(entry: LogoEntry): Boolean =
    !entry.locked && entry.source != "pack" && entry.source != "original"
