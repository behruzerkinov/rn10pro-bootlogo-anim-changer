package dev.sweetlogostudio.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.ui.component.kit.AppRow
import dev.sweetlogostudio.app.ui.component.kit.AppSheet
import dev.sweetlogostudio.app.ui.screen.library.SecondaryPillButton
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField

/*
 * The editor's bottom sheets. They are declared outside the editor's dark theme: sheets follow
 * the app theme, like every other sheet.
 */

private val ShapeKind.icon: ImageVector
    get() = when (this) {
        ShapeKind.Line -> Icons.Rounded.HorizontalRule
        ShapeKind.Arrow -> Icons.Rounded.NorthEast
        ShapeKind.Rectangle -> Icons.Rounded.CropSquare
        ShapeKind.Ellipse -> Icons.Rounded.RadioButtonUnchecked
        ShapeKind.Bubble -> Icons.Rounded.ChatBubbleOutline
    }

private val ShapeKind.label: String
    get() = if (this == ShapeKind.Rectangle) "Box" else if (this == ShapeKind.Ellipse) "Oval" else name

@Composable
private fun SheetTitle(text: String) {
    Text(
        text = text,
        fontSize = 20.sp,
        fontWeight = FontWeight.SemiBold,
        color = LocalAppPalette.current.textPrimary,
        modifier = Modifier.padding(horizontal = AppDimens.PageMargin, vertical = 8.dp),
    )
}

/** The "+" menu: text, sticker, shapes. */
@Composable
internal fun AddMarkupSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    onText: () -> Unit,
    onSticker: () -> Unit,
    onShape: (ShapeKind) -> Unit,
) {
    AppSheet(visible = visible, onDismiss = onDismiss) {
        val palette = LocalAppPalette.current
        SheetTitle("Add")
        AppRow(
            title = "Add Text",
            onClick = onText,
            leading = { Icon(Icons.Rounded.TextFields, contentDescription = null, tint = palette.textPrimary) },
        )
        AppRow(
            title = "Add Sticker",
            onClick = onSticker,
            leading = { Icon(Icons.Rounded.EmojiEmotions, contentDescription = null, tint = palette.textPrimary) },
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.PageMargin, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            ShapeKind.entries.forEach { kind ->
                Column(
                    Modifier.pressable { onShape(kind) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(palette.elevated)
                            .border(AppDimens.Hairline, palette.hairline, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(kind.icon, contentDescription = null, tint = palette.textPrimary)
                    }
                    Text(kind.label, fontSize = 12.sp, color = palette.textSecondary)
                }
            }
        }
    }
}

/** Emoji grid by category, plus a field for anything the keyboard can type. */
@Composable
internal fun StickerSheet(visible: Boolean, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var category by remember { mutableIntStateOf(0) }
    var typed by remember { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    AppSheet(visible = visible, onDismiss = onDismiss) {
        val palette = LocalAppPalette.current
        SheetTitle("Stickers")
        Row(
            Modifier.fillMaxWidth().padding(horizontal = AppDimens.PageMargin),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            TextField(
                value = typed,
                onValueChange = { value: String -> typed = value },
                label = "Type any emoji",
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            SecondaryPillButton(
                text = "Add",
                onClick = {
                    val sticker = cleanSticker(typed)
                    if (sticker.isNotEmpty()) {
                        typed = ""
                        keyboard?.hide()
                        onPick(sticker)
                    }
                },
                modifier = Modifier.weight(0.35f),
            )
        }
        LazyRow(
            Modifier.padding(vertical = 10.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = AppDimens.PageMargin),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(EmojiCategories) { index, entry ->
                val chosen = index == category
                Box(
                    Modifier
                        .height(AppDimens.ChipHeight)
                        .pressable { category = index }
                        .clip(RoundedCornerShape(50))
                        .background(if (chosen) palette.ink else palette.elevated)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        entry.name,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (chosen) palette.onInk else palette.textPrimary,
                    )
                }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(48.dp),
            modifier = Modifier.fillMaxWidth().height(264.dp).padding(horizontal = 8.dp),
        ) {
            items(EmojiCategories[category].emoji) { emoji ->
                Box(
                    Modifier.size(48.dp).pressable { onPick(emoji) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(emoji, fontSize = 28.sp)
                }
            }
        }
    }
}

/** Cancel on a dirty edit. */
@Composable
internal fun DiscardSheet(visible: Boolean, onDismiss: () -> Unit, onDiscard: () -> Unit) {
    AppSheet(visible = visible, onDismiss = onDismiss) {
        val palette = LocalAppPalette.current
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.PageMargin)
                .padding(top = 8.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
        ) {
            Text("Discard changes?", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
            Text("Your picture stays as it was.", fontSize = 13.sp, color = palette.textSecondary)
            SecondaryPillButton(text = "Discard changes", textColor = palette.destructive, onClick = onDiscard)
            SecondaryPillButton(text = "Keep editing", onClick = onDismiss)
        }
    }
}
