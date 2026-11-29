package dev.sweetlogostudio.app.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.ui.component.kit.AppRow
import dev.sweetlogostudio.app.ui.component.kit.AppRowMetrics
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette

/** Small grey sentence-case section header above an inset-grouped card (no tracked caps). */
@Composable
internal fun GroupHeader(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        color = LocalAppPalette.current.textSecondary,
        modifier = Modifier.padding(start = AppDimens.PageMargin + 16.dp, end = AppDimens.PageMargin, top = 20.dp, bottom = 6.dp),
    )
}

/** iOS inset-grouped card: card colour, 22 dp radius, 0.5 dp hairline border, no shadow. */
@Composable
internal fun GroupCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val palette = LocalAppPalette.current
    val shape = RoundedCornerShape(AppDimens.CardRadius)
    Column(
        modifier
            .padding(horizontal = AppDimens.PageMargin)
            .fillMaxWidth()
            .clip(shape)
            .background(palette.card)
            .border(AppDimens.Hairline, palette.hairline, shape),
    ) { content() }
}

/** Hairline between rows, inset so it starts under the title (past the icon tile). */
@Composable
internal fun RowSeparator() {
    Box(
        Modifier
            .padding(start = AppRowMetrics.SeparatorInsetWithLeading)
            .fillMaxWidth()
            .height(AppDimens.Hairline)
            .background(LocalAppPalette.current.hairline),
    )
}

/** 36 dp rounded-square neutral tile with a monochrome glyph. */
@Composable
internal fun IconTile(icon: ImageVector) {
    val palette = LocalAppPalette.current
    Box(
        Modifier
            .size(AppRowMetrics.LeadingTile)
            .clip(RoundedCornerShape(9.dp))
            .background(palette.elevated),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = palette.ink, modifier = Modifier.size(20.dp))
    }
}

/** Settings row: [AppRow] with an icon-tile leading slot. */
@Composable
internal fun SettingsRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    destructive: Boolean = false,
    trailing: @Composable (() -> Unit)? = null,
) {
    SettingsRow(
        leading = { IconTile(icon) },
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        onClick = onClick,
        destructive = destructive,
        trailing = trailing,
    )
}

@Composable
internal fun SettingsRow(
    leading: @Composable () -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    destructive: Boolean = false,
    trailing: @Composable (() -> Unit)? = null,
) {
    val palette = LocalAppPalette.current
    AppRow(
        title = title,
        trailing = trailing,
        onClick = onClick,
        modifier = modifier,
        leading = leading,
        subtitle = subtitle,
        titleColor = if (destructive) palette.destructive else Color.Unspecified,
    )
}

@Composable
internal fun ChevronTrailing(value: String? = null) {
    val palette = LocalAppPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (value != null) {
            Text(value, fontSize = 16.sp, color = palette.textSecondary, maxLines = 1)
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.textSecondary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
internal fun ValueTrailing(value: String) {
    Text(value, fontSize = 16.sp, color = LocalAppPalette.current.textSecondary, maxLines = 1)
}

/** iOS segmented control; the selected segment is an ink-filled pill (ink / on-ink text). */
@Composable
internal fun <T> SegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppPalette.current
    val outer = RoundedCornerShape(10.dp)
    Row(
        modifier
            .clip(outer)
            .background(palette.elevated)
            .padding(2.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isSelected) palette.ink else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onSelect(value) }
                    .semantics { this.selected = isSelected; contentDescription = label },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isSelected) palette.onInk else palette.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}
