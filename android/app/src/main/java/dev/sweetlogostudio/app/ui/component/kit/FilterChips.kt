package dev.sweetlogostudio.app.ui.component.kit

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import top.yukonga.miuix.kmp.basic.Text

/** Short enough that quick taps along the row never wait on the colour. */
private const val ChipColorMillis = 90

/** One category of a [FilterChips] row. */
data class FilterOption<T>(val value: T, val label: String)

/**
 * Apple Music's search categories: the chosen one is a filled pill in the tint colour, the others
 * are plain text. The row scrolls when it does not fit.
 */
@Composable
fun <T> FilterChips(
    options: List<FilterOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    val palette = LocalAppPalette.current
    Row(
        modifier
            .horizontalScroll(rememberScrollState())
            .selectableGroup()
            .padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { option ->
            val chosen = option.value == selected
            val fill by animateColorAsState(
                if (chosen) palette.tint else palette.tint.copy(alpha = 0f),
                tween(ChipColorMillis),
                label = "chipFill",
            )
            val ink by animateColorAsState(
                if (chosen) Color.White else palette.textPrimary,
                tween(ChipColorMillis),
                label = "chipInk",
            )
            val interaction = remember { MutableInteractionSource() }
            val pressed by interaction.collectIsPressedAsState()
            val scale by animateFloatAsState(
                if (pressed) 0.94f else 1f,
                spring(dampingRatio = 0.7f, stiffness = 600f),
                label = "chipPress",
            )
            Box(
                Modifier
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .height(36.dp)
                    .clip(CircleShape)
                    .background(fill)
                    .selectable(
                        selected = chosen,
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(option.value) },
                    )
                    .padding(horizontal = 15.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(option.label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1, softWrap = false)
            }
        }
    }
}
