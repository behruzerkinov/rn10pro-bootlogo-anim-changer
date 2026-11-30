package dev.sweetlogostudio.app.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.data.model.MainTab
import dev.sweetlogostudio.app.ui.component.kit.PillCapsule
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import kotlin.math.abs
import top.yukonga.miuix.kmp.basic.FloatingActionButton
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text

/** Tab slot under [x] in a bar of [width] split into [count] equal slots, clamped. */
internal fun dockIndexAt(x: Float, width: Float, count: Int): Int {
    if (count <= 0 || width <= 0f || x.isNaN()) return 0
    return (x / (width / count)).toInt().coerceIn(0, count - 1)
}

/** Fractional pill position that puts the pill's centre under [x]. */
internal fun dockFingerPosition(x: Float, width: Float, count: Int): Float {
    if (count <= 0 || width <= 0f || x.isNaN()) return 0f
    return (x / (width / count) - 0.5f).coerceIn(0f, (count - 1).toFloat())
}

/** Pill position: a dock drag ([override]) blended by [weight] into the pager position ([source]). */
internal fun dockPillPosition(source: Float, override: Float, weight: Float, maxIndex: Int): Float =
    (source + (override - source) * weight.coerceIn(0f, 1f)).coerceIn(0f, maxIndex.toFloat())

/** How selected tab [index] looks (0..1) while the pill is at [pill]. */
internal fun dockSelection(pill: Float, index: Int): Float = (1f - abs(pill - index)).coerceIn(0f, 1f)

private fun MainTab.icon(): ImageVector = when (this) {
    MainTab.Home -> Icons.Rounded.Home
    MainTab.Logo -> Icons.Rounded.GridView
    MainTab.Animation -> Icons.Rounded.PlayArrow
    MainTab.Settings -> Icons.Rounded.Settings
}

private val BarHeight = 58.dp
private val PlusGap = 10.dp
private const val UNSELECTED_ALPHA = 0.45f

/**
 * Floating capsule dock (icon over label) with the round "+" beside it.
 *
 * Geometry and gestures are [PillCapsule]'s, so the pill sits [dev.sweetlogostudio.app.ui.component.kit.PillInset]
 * from the bar's edge on every side. It follows [position], the root pager's live position, in the
 * layer phase only: swiping between pages moves it with the finger and never recomposes the bar.
 * Sliding along the bar drags the pill; release selects the tab under it.
 */
@Composable
fun AppDock(
    selected: MainTab,
    position: () -> Float,
    onSelect: (MainTab) -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppPalette.current
    // 26 dp above the navigation bar inset (36 dp without one); the "+" shares it, so they line up.
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomGap = if (navBottom > 0.dp) 26.dp + navBottom else 36.dp
    val tabs = MainTab.entries

    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        PillCapsule(
            labels = tabs.map { it.label },
            selectedIndex = selected.ordinal,
            position = position,
            onSelect = { onSelect(tabs[it]) },
            height = BarHeight,
            unselectedAlpha = UNSELECTED_ALPHA,
            solidColor = palette.card,
            modifier = Modifier
                .weight(1f)
                .padding(start = AppDimens.PageMargin, end = PlusGap, bottom = bottomGap),
        ) { index ->
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(tabs[index].icon(), contentDescription = null, tint = palette.ink, modifier = Modifier.size(23.dp))
                Text(
                    text = tabs[index].label,
                    color = palette.ink,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        FloatingActionButton(
            onClick = onPlus,
            modifier = Modifier
                .padding(end = AppDimens.PageMargin, bottom = bottomGap + 1.dp)
                .size(AppDimens.PlusButton),
            containerColor = palette.ink,
            shadowElevation = 0.dp,
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add", tint = palette.onInk, modifier = Modifier.size(26.dp))
        }
    }
}
