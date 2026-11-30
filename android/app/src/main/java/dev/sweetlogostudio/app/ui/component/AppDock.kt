package dev.sweetlogostudio.app.ui.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.data.model.MainTab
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

private val BarHeight = 58.dp
private const val UNSELECTED_ALPHA = 0.45f

/**
 * Floating capsule dock with all 5 main tabs (Home, Logo, Animation, Sound, Settings)
 * and the floating "+" action button positioned on the right bottom side above the bottom bar.
 */
@Composable
fun AppDock(
    selected: MainTab,
    position: () -> Float,
    onSelect: (MainTab) -> Unit,
    onPlus: () -> Unit,
    modifier: Modifier = Modifier,
    hasMiniPlayer: Boolean = false,
) {
    val palette = LocalAppPalette.current
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomGap = if (navBottom > 0.dp) 26.dp + navBottom else 36.dp
    val tabs = MainTab.entries

    val plusBottomOffset by animateDpAsState(
        targetValue = bottomGap + BarHeight + 12.dp + (if (hasMiniPlayer) 66.dp else 0.dp),
        animationSpec = spring(stiffness = 380f, dampingRatio = 0.78f),
        label = "plusBottomOffset",
    )

    Box(modifier = modifier.fillMaxWidth()) {
        // Floating 5-tab capsule bar
        PillCapsule(
            labels = tabs.map { it.label },
            selectedIndex = selected.ordinal,
            position = position,
            onSelect = { onSelect(tabs[it]) },
            height = BarHeight,
            unselectedAlpha = UNSELECTED_ALPHA,
            solidColor = palette.card,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.PageMargin)
                .padding(bottom = bottomGap)
                .align(Alignment.BottomCenter),
        ) { index ->
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(tabs[index].icon(), contentDescription = null, tint = palette.ink, modifier = Modifier.size(22.dp))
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

        // Floating plus button at right bottom side above the bottom bar with spring press micro-animation
        val plusInteraction = remember { MutableInteractionSource() }
        val isPlusPressed by plusInteraction.collectIsPressedAsState()
        val plusScale by animateFloatAsState(
            targetValue = if (isPlusPressed) 0.92f else 1f,
            animationSpec = spring(stiffness = 450f, dampingRatio = 0.65f),
            label = "plusScale",
        )

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = AppDimens.PageMargin, bottom = plusBottomOffset)
                .size(AppDimens.PlusButton)
                .graphicsLayer {
                    scaleX = plusScale
                    scaleY = plusScale
                }
                .clip(CircleShape)
                .background(palette.ink)
                .clickable(
                    interactionSource = plusInteraction,
                    indication = null,
                    onClick = onPlus,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Add",
                tint = palette.onInk,
                modifier = Modifier.size(26.dp),
            )
        }
    }
}
