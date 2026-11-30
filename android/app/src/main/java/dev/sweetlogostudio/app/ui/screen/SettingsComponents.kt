package dev.sweetlogostudio.app.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.ui.component.kit.AppRow
import dev.sweetlogostudio.app.ui.component.kit.AppRowMetrics
import dev.sweetlogostudio.app.ui.component.kit.PillTabs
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

@Composable
internal fun ActionPillTrailing(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val palette = LocalAppPalette.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.elevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
            color = palette.ink,
        )
    }
}

/** Value-typed [PillTabs] for use inside a [GroupCard]. */
@Composable
internal fun <T> SegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    PillTabs(
        labels = options.map { it.second },
        selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0),
        onSelect = { onSelect(options[it].first) },
        modifier = modifier,
        containerColor = LocalAppPalette.current.elevated,
    )
}
