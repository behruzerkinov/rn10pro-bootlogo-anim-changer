package dev.sweetlogostudio.app.ui.component.kit

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.delay

/** Sheet content; receives a `dismiss` callback that closes this sheet with its exit animation. */
typealias RootSheetContent = @Composable ColumnScope.(dismiss: () -> Unit) -> Unit

/**
 * Shows [AppSheet]s at the app root, above the dock, so they cover it like iOS sheets.
 * Screens call `LocalRootSheets.current.show(key) { dismiss -> ... }`; calling `show` again with
 * the same key replaces the content (and re-opens it), `dismiss(key)` closes it.
 */
@Stable
interface RootSheets {
    fun show(key: String, content: RootSheetContent)
    fun dismiss(key: String)
}

val LocalRootSheets = staticCompositionLocalOf<RootSheets> {
    object : RootSheets {
        override fun show(key: String, content: RootSheetContent) = Unit
        override fun dismiss(key: String) = Unit
    }
}

private class SheetSlot(val content: RootSheetContent, val visible: Boolean)

@Stable
class RootSheetsState : RootSheets {
    private val slots = mutableStateMapOf<String, SheetSlot>()

    override fun show(key: String, content: RootSheetContent) {
        slots[key] = SheetSlot(content, visible = true)
    }

    override fun dismiss(key: String) {
        slots[key]?.let { slots[key] = SheetSlot(it.content, visible = false) }
    }

    @Composable
    fun Host() {
        for ((key, slot) in slots.entries.toList()) {
            AppSheet(visible = slot.visible, onDismiss = { dismiss(key) }) {
                slot.content(this) { dismiss(key) }
            }
            if (!slot.visible) {
                // Drop the slot once the exit animation has played.
                LaunchedEffect(key, slot) {
                    delay(500)
                    if (slots[key] === slot) slots.remove(key)
                }
            }
        }
    }
}
