package dev.sweetlogostudio.app.ui.component

import dev.sweetlogostudio.app.ui.component.kit.headerSurface
import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Smartphone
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.data.model.DeviceInfo
import dev.sweetlogostudio.app.data.model.PillKind
import dev.sweetlogostudio.app.data.model.PillMessage
import dev.sweetlogostudio.app.ui.component.kit.PillTabs
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.shadow.Shadow
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val StatusGreen = Color(0xFF6DD58C)
private val StatusAmber = Color(0xFFFCD34D)
private val StatusRed = Color(0xFFF28B82)

/**
 * Clean solid top bar with the bare brush icon and animated screen title (zero text bleed).
 */
@Composable
fun StudioTopBar(
    title: String,
    deviceInfo: DeviceInfo,
    modifier: Modifier = Modifier,
) {
    val palette = dev.sweetlogostudio.app.ui.theme.LocalAppPalette.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .headerSurface()
            .padding(top = statusTop),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(dev.sweetlogostudio.app.ui.component.kit.AppHeaderTokens.Height)
                .padding(horizontal = dev.sweetlogostudio.app.ui.component.kit.AppHeaderTokens.HorizontalPadding),
            contentAlignment = Alignment.Center,
        ) {
            val titleFadeSpec = dev.sweetlogostudio.app.ui.motion.iosEaseInOut<Float>(200)
            AnimatedContent(
                targetState = title,
                transitionSpec = { fadeIn(titleFadeSpec) togetherWith fadeOut(titleFadeSpec) },
                label = "topBarTitle",
                modifier = Modifier.align(Alignment.CenterStart),
            ) { targetTitle ->
                Text(
                    text = targetTitle,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box(
                modifier = Modifier
                    .size(dev.sweetlogostudio.app.ui.component.kit.AppHeaderTokens.ActionSize)
                    .align(Alignment.CenterEnd),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Brush,
                    contentDescription = "Sweet Logo Studio",
                    tint = palette.ink,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        HorizontalDivider(thickness = dev.sweetlogostudio.app.ui.theme.AppDimens.Hairline, color = palette.hairline)
    }
}

/**
 * Pure `#000000` AMOLED 9:20 bezel frame rendering a logo/animation [bitmap] with an optional
 * specular border and top-left status badge.
 */
@Composable
fun PhoneFramePreview(
    bitmap: Bitmap?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    showBorder: Boolean = true,
    badgeText: String? = null,
) {
    val frameShape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }

    Box(
        modifier = modifier
            .aspectRatio(9f / 20f)
            .clip(frameShape)
            .background(Color.Black)
            .then(
                if (showBorder) {
                    Modifier.border(
                        width = 1.25.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.24f),
                                Color.White.copy(alpha = 0.06f),
                                Color.White.copy(alpha = 0.16f),
                            ),
                        ),
                        shape = frameShape,
                    )
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Smartphone,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.22f),
                modifier = Modifier.size(24.dp),
            )
        }

        if (!badgeText.isNullOrBlank()) {
            Text(
                text = badgeText,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = StatusGreen,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(Color(0xD90C1610))
                    .border(0.75.dp, StatusGreen.copy(alpha = 0.45f), CircleShape)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
    }
}

/** Round toggle drawn over the black preview canvas (Miuix icon button). */
@Composable
fun CanvasIconButton(
    onClick: () -> Unit,
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = false,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier,
        backgroundColor = if (active) Color.White else Color(0xFF1C1C1E),
        cornerRadius = 21.dp,
        minHeight = 42.dp,
        minWidth = 42.dp,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) Color.Black else Color.White,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Capsule sliding-pill selector (see [PillTabs]); sits on a card, hence the elevated track. */
@Composable
fun SegmentedBar(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (options.isEmpty()) return
    val safeIndex = selectedIndex.coerceIn(0, options.lastIndex)
    PillTabs(
        labels = options,
        selectedIndex = safeIndex,
        onSelect = { if (it != safeIndex) onSelect(it) },
        modifier = modifier,
        containerColor = LocalAppPalette.current.elevated,
    )
}

/**
 * Floating top status pill sliding in with expressive spring physics and supporting swipe-up dismissal.
 */
@Composable
fun ActivityStatusPill(
    pill: PillMessage?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var latestPill by remember { mutableStateOf(pill) }
    if (pill != null) {
        latestPill = pill
    }

    val dragOffsetY = remember { Animatable(0f) }
    val dismissThresholdPx = with(density) { 28.dp.toPx() }

    LaunchedEffect(pill?.id) {
        dragOffsetY.snapTo(0f)
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.TopCenter,
    ) {
        AnimatedVisibility(
            visible = pill != null,
            enter = slideInVertically(animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f)) { -it * 2 } +
                fadeIn(tween(160)) + scaleIn(initialScale = 0.92f),
            exit = slideOutVertically(animationSpec = tween(220)) { -it * 2 } +
                fadeOut(tween(160)) + scaleOut(targetScale = 0.92f),
        ) {
            val activePill = latestPill ?: return@AnimatedVisibility
            val palette = LocalAppPalette.current
            val badgeBg: Color
            val badgeFg: Color
            when (activePill.kind) {
                PillKind.Success -> {
                    badgeBg = StatusGreen
                    badgeFg = Color(0xFF05210F)
                }
                PillKind.Error -> {
                    badgeBg = StatusRed
                    badgeFg = Color(0xFF2D0505)
                }
                PillKind.Busy -> {
                    badgeBg = palette.elevated
                    badgeFg = palette.ink
                }
                PillKind.Info -> {
                    badgeBg = palette.ink
                    badgeFg = palette.onInk
                }
            }

            Box(
                modifier = Modifier
                    .widthIn(max = 440.dp)
                    .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { delta ->
                            scope.launch {
                                val next = dragOffsetY.value + delta
                                dragOffsetY.snapTo(next.coerceAtMost(12f))
                            }
                        },
                        onDragStopped = { velocity ->
                            if (dragOffsetY.value <= -dismissThresholdPx || velocity < -600f) {
                                onDismiss()
                            } else {
                                scope.launch {
                                    dragOffsetY.animateTo(
                                        0f,
                                        spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium,
                                        ),
                                    )
                                }
                            }
                        },
                    )
                    .dropShadow(CircleShape, Shadow(radius = 14.dp, color = Color.Black, alpha = 0.16f))
                    .clip(CircleShape)
                    .background(palette.card)
                    .border(0.5.dp, palette.hairline, CircleShape),
            ) {
                Row(
                    modifier = Modifier.padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(badgeBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (activePill.kind) {
                            PillKind.Busy -> InfiniteProgressIndicator(color = badgeFg, size = 18.dp)
                            PillKind.Success -> Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = badgeFg,
                                modifier = Modifier.size(17.dp),
                            )
                            PillKind.Error -> Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = badgeFg,
                                modifier = Modifier.size(17.dp),
                            )
                            PillKind.Info -> Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = badgeFg,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                    }

                    Text(
                        text = activePill.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
