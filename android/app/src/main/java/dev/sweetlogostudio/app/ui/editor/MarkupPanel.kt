package dev.sweetlogostudio.app.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixOff
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.Text

/** What the panel needs of the selected object; unchanged while the object is only moved. */
private data class SelectionInfo(
    val id: Long,
    val color: Int?,
    val isText: Boolean,
    val shape: ShapeKind?,
    val filled: Boolean,
    val stroke: Float,
)

private fun MarkItem.info(): SelectionInfo = when (val c = content) {
    is ItemContent.Text -> SelectionInfo(id, c.color, true, null, false, 0f)
    is ItemContent.Emoji -> SelectionInfo(id, null, false, null, false, 0f)
    is ItemContent.Shape -> SelectionInfo(id, c.color, false, c.kind, c.filled, c.stroke)
}

private fun ItemContent.withColor(color: Int): ItemContent = when (this) {
    is ItemContent.Text -> copy(color = color)
    is ItemContent.Shape -> copy(color = color)
    is ItemContent.Emoji -> this
}

private fun EditorSession.changeSelected(change: (MarkItem) -> MarkItem) {
    val id = selectedId ?: return
    edit { doc -> doc.item(id)?.let { doc.replaceItem(change(it)) } ?: doc }
}

/** A copy of the selected object, nudged down and right on screen, takes the selection. */
private fun EditorSession.duplicateSelected(renderer: EditRenderer) {
    val item = doc.item(selectedId) ?: return
    val geometry = renderer.geometry(doc.crop, OUTPUT_W, OUTPUT_H)
    val pose = geometry.poseOf(item)
    val id = doc.nextItemId()
    val copy = geometry.withPose(
        item.copy(id = id),
        pose.copy(center = Pt(pose.center.x + OUTPUT_W * 0.05f, pose.center.y + OUTPUT_W * 0.05f)),
    )
    edit { it.copy(items = it.items + copy) }
    selectedId = id
}

/** Drawing tools and the "+" button, or the actions of the selected object. */
@Composable
internal fun MarkupPanel(
    session: EditorSession,
    renderer: EditRenderer?,
    onAdd: () -> Unit,
    onEditText: (MarkItem) -> Unit,
) {
    val selection by remember { derivedStateOf { session.doc.item(session.selectedId)?.info() } }
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val current = selection
        if (current != null) {
            SelectionControls(session, renderer, current, onEditText)
        } else {
            ToolControls(session, onAdd)
        }
    }
}

@Composable
private fun SelectionControls(
    session: EditorSession,
    renderer: EditRenderer?,
    selection: SelectionInfo,
    onEditText: (MarkItem) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        if (selection.isText) {
            LabeledTool(Icons.Rounded.Edit, "Edit", onClick = {
                session.doc.item(selection.id)?.let(onEditText)
            })
        }
        if (selection.shape != null && selection.shape != ShapeKind.Line && selection.shape != ShapeKind.Arrow) {
            LabeledTool(
                Icons.Rounded.FormatColorFill,
                "Fill",
                active = selection.filled,
                onClick = {
                    session.changeSelected { item ->
                        val shape = item.content as? ItemContent.Shape ?: return@changeSelected item
                        item.copy(content = shape.copy(filled = !shape.filled))
                    }
                },
            )
        }
        LabeledTool(Icons.Rounded.ContentCopy, "Duplicate", onClick = {
            renderer?.let { session.duplicateSelected(it) }
        })
        LabeledTool(Icons.Rounded.DeleteOutline, "Delete", onClick = {
            val id = selection.id
            session.selectedId = null
            session.edit { it.removeItem(id) }
        })
        LabeledTool(Icons.Rounded.Check, "Deselect", onClick = { session.selectedId = null })
    }
    Spacer(Modifier.height(10.dp))
    if (selection.color != null) {
        SwatchRow(selection.color, onSelect = { color ->
            session.changeSelected { it.copy(content = it.content.withColor(color)) }
        })
    }
    Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
        if (selection.shape != null) {
            // One slider drag is one undo step.
            val run = remember(selection.id) { IntArray(1) { -1 } }
            fun restroke(width: Float): Boolean = session.amend(run[0]) { doc ->
                val item = doc.item(selection.id) ?: return@amend doc
                val shape = item.content as? ItemContent.Shape ?: return@amend doc
                doc.replaceItem(item.copy(content = shape.copy(stroke = width)))
            }
            Slider(
                value = selection.stroke.coerceIn(0.004f, 0.06f),
                onValueChange = { width ->
                    if (!restroke(width)) {
                        run[0] = session.begin()
                        restroke(width)
                    }
                },
                modifier = Modifier.padding(horizontal = 24.dp),
                valueRange = 0.004f..0.06f,
                onValueChangeFinished = { session.end(run[0]) },
                hapticEffect = SliderDefaults.SliderHapticEffect.None,
            )
        } else {
            Hint("Drag to move. Pinch or use the handle to resize and turn.")
        }
    }
}

@Composable
private fun ToolControls(session: EditorSession, onAdd: () -> Unit) {
    val tool = session.tool
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        LabeledTool(Icons.Rounded.PanTool, "Move", onClick = { session.tool = null }, active = tool == null)
        LabeledTool(Icons.Rounded.Brush, "Pen", onClick = { session.tool = BrushKind.Pen }, active = tool == BrushKind.Pen)
        LabeledTool(
            Icons.Rounded.Highlight,
            "Marker",
            onClick = { session.tool = BrushKind.Marker },
            active = tool == BrushKind.Marker,
        )
        LabeledTool(
            Icons.Rounded.AutoFixOff,
            "Eraser",
            onClick = { session.tool = BrushKind.Eraser },
            active = tool == BrushKind.Eraser,
        )
        LabeledTool(Icons.Rounded.Add, "Add", onClick = onAdd)
    }
    Spacer(Modifier.height(10.dp))
    if (tool == BrushKind.Pen || tool == BrushKind.Marker) {
        SwatchRow(session.brushColor, onSelect = { color ->
            if (tool == BrushKind.Marker) session.markerColor = color else session.penColor = color
        })
    }
    Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
        if (tool == null) {
            Hint("Tap an object to select it. Drag it to move.")
        } else {
            val range = when (tool) {
                BrushKind.Pen -> 0.003f..0.05f
                BrushKind.Marker -> 0.02f..0.12f
                BrushKind.Eraser -> 0.015f..0.15f
            }
            Slider(
                value = session.brushWidth.coerceIn(range.start, range.endInclusive),
                onValueChange = { width ->
                    when (tool) {
                        BrushKind.Pen -> session.penWidth = width
                        BrushKind.Marker -> session.markerWidth = width
                        BrushKind.Eraser -> session.eraserWidth = width
                    }
                },
                modifier = Modifier.padding(horizontal = 24.dp),
                valueRange = range,
                hapticEffect = SliderDefaults.SliderHapticEffect.None,
            )
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text = text,
        fontSize = 12.sp,
        color = LocalAppPalette.current.textSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(horizontal = 24.dp),
    )
}
