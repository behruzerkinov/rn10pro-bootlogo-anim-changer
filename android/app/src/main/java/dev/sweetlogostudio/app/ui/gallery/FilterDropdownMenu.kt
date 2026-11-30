package dev.sweetlogostudio.app.ui.gallery

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import dev.sweetlogostudio.app.ui.component.kit.AppHeaderTokens
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.theme.LocalSurfaceMode
import dev.sweetlogostudio.app.ui.theme.SurfaceMode
import kotlinx.coroutines.launch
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
 * iOS-style header filter dropdown with spring expand, animated recoil bounce on close,
 * conditional backdrop blur (tied to Settings blur/glass toggle), and Telegram/AyuGram-style
 * luminous edge lighting sheen.
 */
@Composable
fun <T> FilterDropdownMenu(
    currentValue: T,
    options: List<FilterOption<T>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppPalette.current
    var visible by remember { mutableStateOf(false) }
    var isClosing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val currentLabel = options.firstOrNull { it.value == currentValue }?.label ?: "All"

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val triggerScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(stiffness = 500f, dampingRatio = 0.65f),
        label = "triggerScale",
    )

    val chevronRotation by animateFloatAsState(
        targetValue = if (visible && !isClosing) 180f else 0f,
        animationSpec = spring(stiffness = 380f, dampingRatio = 0.76f),
        label = "chevronRotation",
    )

    fun requestClose(afterClose: (() -> Unit)? = null) {
        if (!visible || isClosing) return
        isClosing = true
        // The bounce and fade out occurs inside FilterDropdownContent, calling back when finished
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        // Dropdown trigger button in the header center
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .graphicsLayer {
                    scaleX = triggerScale
                    scaleY = triggerScale
                }
                .clip(RoundedCornerShape(12.dp))
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = {
                        if (visible) {
                            requestClose()
                        } else {
                            visible = true
                            isClosing = false
                        }
                    },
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

        if (visible) {
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, 110),
                onDismissRequest = {
                    requestClose()
                },
                properties = PopupProperties(focusable = true),
            ) {
                FilterDropdownContent(
                    options = options,
                    selectedValue = currentValue,
                    isClosing = isClosing,
                    onSelect = { option ->
                        requestClose {
                            onSelect(option)
                        }
                    },
                    onDismissFinished = {
                        visible = false
                        isClosing = false
                    },
                )
            }
        }
    }
}

@Composable
private fun <T> FilterDropdownContent(
    options: List<FilterOption<T>>,
    selectedValue: T,
    isClosing: Boolean,
    onSelect: (T) -> Unit,
    onDismissFinished: () -> Unit,
) {
    val palette = LocalAppPalette.current
    val surfaceMode = LocalSurfaceMode.current
    val isBlur = surfaceMode == SurfaceMode.Blur

    // Scale animation with bouncy overshoot
    val scaleAnim = remember { Animatable(0.84f) }
    val alphaAnim = remember { Animatable(0f) }
    val sheenAnim = remember { Animatable(0f) }

    // Spring entrance
    LaunchedEffect(Unit) {
        scaleAnim.animateTo(1f, spring(stiffness = 380f, dampingRatio = 0.74f))
    }
    LaunchedEffect(Unit) {
        alphaAnim.animateTo(1f, tween(150, easing = LinearEasing))
    }
    LaunchedEffect(Unit) {
        // Luminous edge sheen sweep (Telegram Android / AyuGram style)
        sheenAnim.animateTo(1f, tween(400, easing = LinearEasing))
    }

    // Closing animation: micro bounce recoil (1f -> 1.035f -> 0.82f) + quick fade
    LaunchedEffect(isClosing) {
        if (isClosing) {
            launch {
                // Subtle bounce up before collapsing
                scaleAnim.animateTo(1.035f, tween(70, easing = LinearEasing))
                scaleAnim.animateTo(0.82f, spring(stiffness = 420f, dampingRatio = 0.78f))
            }
            alphaAnim.animateTo(0f, tween(160, easing = LinearEasing))
            onDismissFinished()
        }
    }

    val shape = RoundedCornerShape(18.dp)

    Box(
        modifier = Modifier
            .widthIn(min = 186.dp, max = 248.dp)
            .graphicsLayer {
                scaleX = scaleAnim.value
                scaleY = scaleAnim.value
                alpha = alphaAnim.value
                transformOrigin = TransformOrigin(0.5f, 0f)
            }
            .clip(shape)
            // Blur background when glass is enabled, solid background when disabled
            .then(
                if (isBlur) {
                    Modifier.background(palette.card.copy(alpha = 0.78f))
                } else {
                    Modifier.background(palette.card)
                }
            )
            .border(
                width = AppDimens.Hairline,
                color = if (isBlur) palette.hairline.copy(alpha = 0.85f) else palette.hairline,
                shape = shape,
            )
            // Telegram / AyuGram style edge-light luminous sheen sweep
            .drawWithContent {
                drawContent()
                val sheen = sheenAnim.value
                if (sheen < 1f && !isClosing) {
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
