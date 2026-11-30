package dev.sweetlogostudio.app.ui.editor

/** Oldest undo steps are dropped past this. */
const val HISTORY_LIMIT = 100

/**
 * Immutable undo / redo stack. A continuous gesture is one step: [begin] remembers where it
 * started, [amend] moves [present] without recording, [commit] records the whole gesture.
 */
data class EditHistory<T>(
    val present: T,
    val past: List<T> = emptyList(),
    val future: List<T> = emptyList(),
    private val pending: Pending<T>? = null,
) {
    data class Pending<T>(val base: T)

    val inGesture: Boolean get() = pending != null
    val canUndo: Boolean get() = past.isNotEmpty() || (pending != null && pending.base != present)
    val canRedo: Boolean get() = future.isNotEmpty()

    /** One atomic change. A gesture still open is recorded first. */
    fun push(next: T): EditHistory<T> {
        val base = commit()
        if (next == base.present) return base
        return EditHistory(next, (base.past + base.present).takeLast(HISTORY_LIMIT))
    }

    fun begin(): EditHistory<T> = if (pending != null) this else copy(pending = Pending(present))

    /** Live change inside a gesture; ignored when no gesture is open. */
    fun amend(next: T): EditHistory<T> = if (pending == null) this else copy(present = next)

    fun commit(): EditHistory<T> {
        val open = pending ?: return this
        return if (open.base == present) {
            copy(pending = null)
        } else {
            EditHistory(present, (past + open.base).takeLast(HISTORY_LIMIT))
        }
    }

    /** Drops an open gesture and everything it changed. */
    fun cancel(): EditHistory<T> {
        val open = pending ?: return this
        return copy(present = open.base, pending = null)
    }

    fun undo(): EditHistory<T> {
        val base = commit()
        if (base.past.isEmpty()) return base
        return EditHistory(base.past.last(), base.past.dropLast(1), listOf(base.present) + base.future)
    }

    fun redo(): EditHistory<T> {
        val base = commit()
        if (base.future.isEmpty()) return base
        return EditHistory(base.future.first(), base.past + base.present, base.future.drop(1))
    }
}
