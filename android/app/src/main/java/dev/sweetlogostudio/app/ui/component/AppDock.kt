package dev.sweetlogostudio.app.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.data.model.MainTab
import dev.sweetlogostudio.app.ui.component.kit.AppSurface
import dev.sweetlogostudio.app.ui.component.kit.PillCapsule
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import kotlin.math.abs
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
    MainTab.Sound -> Icons.Rounded.GraphicEq
    MainTab.Settings -> Icons.Rounded.Settings
}

internal val DockHeight = 60.dp
internal val DockGap = 10.dp
private const val UNSELECTED_ALPHA = 0.9f

/** Space between the dock and the bottom of the screen. */
internal fun dockBottomGap(navBottom: Dp): Dp = maxOf(navBottom + 8.dp, 20.dp)

/**
 * Apple Music's floating bar: a capsule with the five tabs and, apart from it on the right, a round
 * button of the same height. There the button adds to the library ("+"). The selected tab turns to
 * the tint colour on a soft inner pill.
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
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val tabs = MainTab.entries

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = AppDimens.DockMargin)
            .padding(bottom = dockBottomGap(navBottom)),
        horizontalArrangement = Arrangement.spacedBy(DockGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PillCapsule(
            labels = tabs.map { it.label },
            selectedIndex = selected.ordinal,
            position = position,
            onSelect = { onSelect(tabs[it]) },
            height = DockHeight,
            unselectedAlpha = UNSELECTED_ALPHA,
            solidColor = palette.card,
            modifier = Modifier.weight(1f),
            selectedItem = { DockItem(tabs[it], palette.tint) },
        ) { index -> DockItem(tabs[index], palette.ink) }

        val interaction = remember { MutableInteractionSource() }
        val pressed by interaction.collectIsPressedAsState()
        val scale by animateFloatAsState(
            targetValue = if (pressed) 0.9f else 1f,
            animationSpec = spring(stiffness = 450f, dampingRatio = 0.55f),
            label = "plusScale",
        )
        AppSurface(
            shape = CircleShape,
            modifier = Modifier
                .size(DockHeight)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onPlus),
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Add",
                tint = palette.ink,
                modifier = Modifier.align(Alignment.Center).size(28.dp),
            )
        }
    }
}

@Composable
private fun DockItem(tab: MainTab, color: Color) {
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(tab.icon(), contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
        Text(
            text = tab.label,
            color = color,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
        )
    }
}
