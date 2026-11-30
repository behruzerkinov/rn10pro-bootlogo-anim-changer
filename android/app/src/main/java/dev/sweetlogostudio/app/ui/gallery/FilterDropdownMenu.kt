package dev.sweetlogostudio.app.ui.gallery

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import dev.sweetlogostudio.app.ui.component.kit.AppHeaderTokens
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.theme.LocalSurfaceMode
import dev.sweetlogostudio.app.ui.theme.SurfaceMode
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text

/**
 * Filter item definition for the dropdown menu.
 */
data class FilterOption<T>(
    val value: T,
    val label: String,
)

/**
 * iOS-style header filter dropdown with spring expand/collapse, conditional backdrop blur,
 * and Telegram/AyuGram-style luminous edge lighting sheen.
 */
@Composable
fun <T> FilterDropdownMenu(
    currentValue: T,
    options: List<FilterOption<T>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppPalette.current
    var expanded by remember { mutableStateOf(false) }

    val currentLabel = options.firstOrNull { it.value == currentValue }?.label ?: "All"

    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(stiffness = 380f, dampingRatio = 0.78f),
        label = "chevronRotation",
    )

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        // Dropdown trigger button in the header center
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { expanded = !expanded },
                )
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text(
                text = currentLabel,
                fontSize = AppHeaderTokens.TitleSize,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
            )
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = "Filter",
                tint = palette.textSecondary,
                modifier = Modifier
                    .size(18.dp)
                    .graphicsLayer { rotationZ = chevronRotation },
            )
        }

        if (expanded) {
            Popup(
                alignment = Alignment.TopCenter,
                offset = androidx.compose.ui.unit.IntOffset(0, 110),
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true),
            ) {
                FilterDropdownContent(
                    options = options,
                    selectedValue = currentValue,
                    onSelect = {
                        onSelect(it)
                        expanded = false
                    },
                    onDismiss = { expanded = false },
                )
            }
        }
    }
}

@Composable
private fun <T> FilterDropdownContent(
    options: List<FilterOption<T>>,
    selectedValue: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalAppPalette.current
    val surfaceMode = LocalSurfaceMode.current
    val isBlur = surfaceMode == SurfaceMode.Blur

    // iOS spring animation for scale and alpha
    val scaleAnim = remember { Animatable(0.86f) }
    val alphaAnim = remember { Animatable(0f) }
    val sheenAnim = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        // Spring entrance
        scaleAnim.animateTo(1f, spring(stiffness = 400f, dampingRatio = 0.78f))
    }
    LaunchedEffect(Unit) {
        alphaAnim.animateTo(1f, tween(160, easing = LinearEasing))
    }
    LaunchedEffect(Unit) {
        // Luminous edge sheen sweep (Telegram Android / AyuGram style)
        sheenAnim.animateTo(1f, tween(420, easing = LinearEasing))
    }

    val shape = RoundedCornerShape(18.dp)

    Box(
        modifier = Modifier
            .widthIn(min = 180.dp, max = 240.dp)
            .graphicsLayer {
                scaleX = scaleAnim.value
                scaleY = scaleAnim.value
                alpha = alphaAnim.value
                transformOrigin = TransformOrigin(0.5f, 0f)
            }
            .clip(shape)
            .background(if (isBlur) palette.card.copy(alpha = 0.88f) else palette.card)
            .border(AppDimens.Hairline, palette.hairline, shape)
            // Telegram / AyuGram style edge-light luminous sheen sweep
            .drawWithContent {
                drawContent()
                val sheen = sheenAnim.value
                if (sheen < 1f) {
                    val sweepProgress = sheen * 2.2f - 0.6f
                    val startX = size.width * sweepProgress
                    val startY = size.height * sweepProgress
                    val highlightBrush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.38f),
                            Color.Transparent,
                        ),
                        start = Offset(startX - 60f, startY - 60f),
                        end = Offset(startX + 60f, startY + 60f),
                    )
                    drawRect(highlightBrush)
                }
            }
            .padding(vertical = 6.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, option ->
                val isSelected = option.value == selectedValue

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelect(option.value) },
                        )
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = option.label,
                        fontSize = 15.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) palette.textPrimary else palette.textSecondary,
                    )
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected",
                            tint = palette.ink,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                if (index < options.lastIndex) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .height(AppDimens.Hairline)
                            .background(palette.hairline),
                    )
                }
            }
        }
    }
}
