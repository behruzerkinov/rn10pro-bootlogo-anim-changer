package dev.sweetlogostudio.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text

/** Content colours offered for drawing, text and shapes. */
internal val MarkupColors: List<Int> = listOf(
    0xFFFFFFFF, 0xFF000000, 0xFF8E8E93, 0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759,
    0xFF3DDC84, 0xFF5AC8FA, 0xFF007AFF, 0xFF5856D6, 0xFFAF52DE, 0xFFFF2D55, 0xFFA2845E,
).map { it.toInt() }

/** Press feedback shared by the editor's buttons: a small dip and dim, no ripple. */
@Composable
internal fun Modifier.pressable(enabled: Boolean = true, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    return graphicsLayer {
        val s = if (pressed) 0.95f else 1f
        scaleX = s
        scaleY = s
        alpha = if (!enabled) 0.35f else if (pressed) 0.75f else 1f
    }.clickable(
        interactionSource = interaction,
        indication = null,
        enabled = enabled,
        role = Role.Button,
        onClick = onClick,
    )
}

/** 40 dp round icon button; [active] inverts it. */
@Composable
internal fun EditorIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
) {
    val palette = LocalAppPalette.current
    Box(
        modifier
            .size(AppDimens.IconButton)
            .pressable(enabled, onClick)
            .clip(CircleShape)
            .background(if (active) palette.ink else palette.card)
            .semantics { selected = active },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (active) palette.onInk else palette.textPrimary,
            modifier = Modifier.size(21.dp),
        )
    }
}

/** Small capsule: [filled] is the primary (white on black) look. */
@Composable
internal fun EditorPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    enabled: Boolean = true,
    textColor: Color = Color.Unspecified,
) {
    val palette = LocalAppPalette.current
    Box(
        modifier
            .height(36.dp)
            .widthIn(min = 64.dp)
            .pressable(enabled, onClick)
            .clip(CircleShape)
            .background(if (filled) palette.ink else palette.card)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = when {
                textColor != Color.Unspecified -> textColor
                filled -> palette.onInk
                else -> palette.textPrimary
            },
            maxLines = 1,
        )
    }
}

/** An icon button with its name underneath. */
@Composable
internal fun LabeledTool(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
) {
    val palette = LocalAppPalette.current
    Column(
        modifier.widthIn(min = 52.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        EditorIconButton(icon, label, onClick, active = active, enabled = enabled)
        Text(
            text = label,
            fontSize = 11.sp,
            color = if (active) palette.textPrimary else palette.textSecondary,
            maxLines = 1,
        )
    }
}

/** Scrollable row of colour dots; the chosen one wears a ring. */
@Composable
internal fun SwatchRow(selected: Int?, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalAppPalette.current
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MarkupColors.forEachIndexed { index, color ->
            val isSelected = color == selected
            Box(
                Modifier
                    .size(36.dp)
                    .semantics {
                        contentDescription = "Colour ${index + 1}"
                        this.selected = isSelected
                    }
                    .pressable { onSelect(color) },
                contentAlignment = Alignment.Center,
            ) {
                if (isSelected) Box(Modifier.size(34.dp).border(2.dp, palette.textPrimary, CircleShape))
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(Color(color))
                        .border(AppDimens.Hairline, palette.hairline, CircleShape),
                )
            }
        }
    }
}
