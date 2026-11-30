package dev.sweetlogostudio.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.ui.theme.LocalFontFamily
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.SliderDefaults

private const val TEXT_MAX = 300
internal const val TEXT_SIZE_MIN = 0.3f
internal const val TEXT_SIZE_MAX = 3f

/** A text object being written. [size] is relative to the default size, as seen in the output. */
internal class TextDraft(val itemId: Long?, content: ItemContent.Text, size: Float) {
    var content by mutableStateOf(content)
    var size by mutableStateOf(size)
    val initialSize = size
}

/** iOS-style text entry over the dimmed picture. Tapping the backdrop or Done keeps the text. */
@Composable
internal fun TextEditorOverlay(draft: TextDraft, onDone: () -> Unit) {
    var field by remember(draft) {
        mutableStateOf(TextFieldValue(draft.content.text, TextRange(draft.content.text.length)))
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(draft) { focus.requestFocus() }
    val content = draft.content
    val color = Color(content.color)
    val contrast = Color(contrastOn(content.color))

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.78f))
            // Blocks the editor underneath.
            .pointerInput(Unit) {},
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EditorIconButton(
                    icon = when (content.align) {
                        TextAlignKind.Left -> Icons.AutoMirrored.Rounded.FormatAlignLeft
                        TextAlignKind.Center -> Icons.Rounded.FormatAlignCenter
                        TextAlignKind.Right -> Icons.AutoMirrored.Rounded.FormatAlignRight
                    },
                    description = "Alignment: ${content.align.name}",
                    onClick = {
                        val next = TextAlignKind.entries[(content.align.ordinal + 1) % TextAlignKind.entries.size]
                        draft.content = content.copy(align = next)
                    },
                )
                EditorIconButton(
                    icon = Icons.Rounded.FormatColorFill,
                    description = "Background: ${content.background.name}",
                    active = content.background != TextBackground.None,
                    onClick = {
                        val all = TextBackground.entries
                        draft.content = content.copy(background = all[(content.background.ordinal + 1) % all.size])
                    },
                )
                EditorIconButton(
                    icon = Icons.Rounded.FormatBold,
                    description = "Bold",
                    active = content.bold,
                    onClick = { draft.content = content.copy(bold = !content.bold) },
                )
                Spacer(Modifier.weight(1f))
                EditorPill("Done", onClick = onDone, filled = true)
            }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(draft) { detectTapGestures { onDone() } }
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                val fontSize = (28f * draft.size).coerceIn(14f, 64f)
                val boxColor = when (content.background) {
                    TextBackground.Filled -> color
                    TextBackground.Tint -> contrast.copy(alpha = 0.55f)
                    else -> Color.Transparent
                }
                BasicTextField(
                    value = field,
                    onValueChange = {
                        if (it.text.length <= TEXT_MAX) {
                            field = it
                            draft.content = draft.content.copy(text = it.text)
                        }
                    },
                    modifier = Modifier
                        .width(IntrinsicSize.Max)
                        .widthIn(min = 24.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(boxColor)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .focusRequester(focus),
                    textStyle = TextStyle(
                        color = if (content.background == TextBackground.Filled) contrast else color,
                        fontSize = fontSize.sp,
                        lineHeight = (fontSize * 1.22f).sp,
                        fontWeight = if (content.bold) FontWeight.Bold else FontWeight.Normal,
                        fontFamily = LocalFontFamily.current,
                        textAlign = when (content.align) {
                            TextAlignKind.Left -> TextAlign.Left
                            TextAlignKind.Center -> TextAlign.Center
                            TextAlignKind.Right -> TextAlign.Right
                        },
                        shadow = if (content.background == TextBackground.Outline) {
                            Shadow(color = contrast, blurRadius = 12f)
                        } else {
                            null
                        },
                    ),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    cursorBrush = SolidColor(if (content.background == TextBackground.Filled) contrast else color),
                )
            }
            Slider(
                value = draft.size.coerceIn(TEXT_SIZE_MIN, TEXT_SIZE_MAX),
                onValueChange = { draft.size = it },
                modifier = Modifier.padding(horizontal = 24.dp),
                valueRange = TEXT_SIZE_MIN..TEXT_SIZE_MAX,
                hapticEffect = SliderDefaults.SliderHapticEffect.None,
            )
            Spacer(Modifier.height(10.dp))
            SwatchRow(content.color, onSelect = { draft.content = draft.content.copy(color = it) })
            Spacer(Modifier.height(10.dp))
        }
    }
}
