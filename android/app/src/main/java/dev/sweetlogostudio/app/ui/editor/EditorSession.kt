package dev.sweetlogostudio.app.ui.editor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.Deferred

enum class EditorMode(val label: String) {
    Adjust("Adjust"),
    Filters("Filters"),
    Crop("Crop"),
    Markup("Markup"),
}

/**
 * The edit in progress. A ViewModel so it survives activity recreation (rotation, theme change);
 * [clear] empties it when the editor closes. History itself is the pure [EditHistory].
 */
class EditorSession : ViewModel() {
    private var entryId: String? = null

    var history by mutableStateOf(EditHistory(EditDoc()))
        private set
    val doc: EditDoc get() = history.present

    var mode by mutableStateOf(EditorMode.Adjust)
    var adjustment by mutableStateOf(Adjustment.Exposure)

    /** The drawing tool; null = fingers only move objects. */
    var tool by mutableStateOf<BrushKind?>(BrushKind.Pen)
    var penColor by mutableStateOf(0xFFFFFFFF.toInt())
    var markerColor by mutableStateOf(0xFFFFCC00.toInt())
    var penWidth by mutableStateOf(0.012f)
    var markerWidth by mutableStateOf(0.045f)
    var eraserWidth by mutableStateOf(0.05f)

    var selectedId by mutableStateOf<Long?>(null)

    /** A save in flight; kept here so a recreated screen cannot save twice. */
    var saving by mutableStateOf<Deferred<Boolean>?>(null)

    private var token = 0

    fun bind(id: String) {
        if (entryId == id) return
        clear()
        entryId = id
    }

    fun clear() {
        entryId = null
        token++
        history = EditHistory(EditDoc())
        mode = EditorMode.Adjust
        adjustment = Adjustment.Exposure
        tool = BrushKind.Pen
        selectedId = null
        saving = null
    }

    /** Starts (or takes over) a continuous change; the returned token drives [amend] and [end]. */
    fun begin(): Int {
        history = history.begin()
        return ++token
    }

    /** False once the gesture was ended from outside (undo, another control). */
    fun amend(gesture: Int, change: (EditDoc) -> EditDoc): Boolean {
        if (gesture != token || !history.inGesture) return false
        history = history.amend(change(doc))
        return true
    }

    fun end(gesture: Int) {
        if (gesture != token) return
        token++
        history = history.commit()
    }

    /** One atomic, undoable change. */
    fun edit(change: (EditDoc) -> EditDoc) {
        token++
        val settled = history.commit()
        history = settled.push(change(settled.present))
    }

    fun undo() {
        token++
        history = history.undo()
        dropStaleSelection()
    }

    fun redo() {
        token++
        history = history.redo()
        dropStaleSelection()
    }

    fun revert() {
        token++
        history = EditHistory(EditDoc())
        selectedId = null
    }

    private fun dropStaleSelection() {
        if (doc.item(selectedId) == null) selectedId = null
    }

    val brushColor: Int get() = if (tool == BrushKind.Marker) markerColor else penColor

    val brushWidth: Float
        get() = when (tool) {
            BrushKind.Marker -> markerWidth
            BrushKind.Eraser -> eraserWidth
            else -> penWidth
        }
}
