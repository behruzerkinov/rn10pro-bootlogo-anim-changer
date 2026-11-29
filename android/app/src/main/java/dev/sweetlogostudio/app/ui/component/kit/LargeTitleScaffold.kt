package dev.sweetlogostudio.app.ui.component.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import dev.sweetlogostudio.app.ui.motion.largeTitleCollapse
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette

private val TopBarHeight = 52.dp
private const val TITLE_BLOCK_FRACTION = 0.36f
private const val EXPANDED_SP = 34f
private const val COLLAPSED_SP = 19f

/**
 * Samsung One UI big-header page: at collapse 0 the 34 sp title sits centered in the expanded
 * header; scrolling smoothly glides and scales that same title into the top-left toolbar slot
 * (right of the circular back button when [onBack] is set).
 */
@Composable
fun LargeTitleScaffold(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 120.dp,
    content: LazyListScope.() -> Unit,
) {
    val palette = LocalAppPalette.current
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    BoxWithConstraints(modifier.fillMaxSize().background(palette.page)) {
        val blockHeight = maxHeight * TITLE_BLOCK_FRACTION
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val blockHeightPx = with(density) { blockHeight.toPx() }
        val statusTopPx = with(density) { statusTop.toPx() }
        val topBarHeightPx = with(density) { TopBarHeight.toPx() }
        val pageMarginPx = with(density) { AppDimens.PageMargin.toPx() }
        val backReservePx = with(density) { if (onBack != null) (AppDimens.IconButton + 12.dp).toPx() else 0f }
        val rangePx = (blockHeightPx - statusTopPx - topBarHeightPx).coerceAtLeast(1f)
        val listState = rememberLazyListState()
        val collapse by remember(rangePx) {
            derivedStateOf {
                val scrolled = if (listState.firstVisibleItemIndex > 0) {
                    rangePx
                } else {
                    listState.firstVisibleItemScrollOffset.toFloat()
                }
                largeTitleCollapse(scrolled, rangePx)
            }
        }
        var titleSize by remember(title) { mutableStateOf(IntSize.Zero) }
        val maxTitleWidth = (maxWidth - AppDimens.PageMargin * 2).coerceAtLeast(120.dp)

        // Snap the header smoothly either all the way up or all the way down (never mid-standing).
        LaunchedEffect(listState.isScrollInProgress) {
            if (!listState.isScrollInProgress && collapse > 0f && collapse < 1f) {
                if (collapse >= 0.5f) {
                    listState.animateScrollToItem(1, 0)
                } else {
                    listState.animateScrollToItem(0, 0)
                }
            }
        }

        val minScrollTail = (blockHeight - statusTop - TopBarHeight).coerceAtLeast(0.dp)
        BackdropHost(
            modifier = Modifier.fillMaxSize(),
            background = {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomPadding + minScrollTail),
                ) {
                    item(key = "large-title") {
                        Spacer(Modifier.fillMaxWidth().height(blockHeight))
                    }
                    content()
                }
            },
            overlay = {
                // Top bar glass/blur surface fades in as the header collapses so scrolled list items pass behind it.
                if (collapse > 0.01f) {
                    AppSurface(
                        shape = RectangleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(statusTop + TopBarHeight)
                            .graphicsLayer { alpha = collapse },
                    ) {}
                }
                if (onBack != null) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = statusTop)
                            .height(TopBarHeight)
                            .padding(horizontal = AppDimens.PageMargin),
                    ) {
                        AppSurface(
                            shape = CircleShape,
                            modifier = Modifier
                                .size(AppDimens.IconButton)
                                .align(Alignment.CenterStart)
                                .clickable(onClick = onBack),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Back",
                                tint = palette.textPrimary,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                    }
                }
                // Single title that glides smoothly from centered expanded header into top-left toolbar.
                Text(
                    text = title,
                    fontSize = EXPANDED_SP.sp,
                    lineHeight = 41.sp,
                    letterSpacing = (-0.4).sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .widthIn(max = maxTitleWidth)
                        .onSizeChanged { titleSize = it }
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            val t = collapse
                            val scale = lerp(1f, COLLAPSED_SP / EXPANDED_SP, t)
                            scaleX = scale
                            scaleY = scale
                            val w = titleSize.width.toFloat()
                            val h = titleSize.height.toFloat()
                            val x0 = ((maxWidthPx - w) / 2f).coerceAtLeast(pageMarginPx)
                            val x1 = pageMarginPx + backReservePx
                            val cy0 = statusTopPx + (blockHeightPx - statusTopPx) * 0.52f
                            val cy1 = statusTopPx + topBarHeightPx * 0.5f
                            translationX = lerp(x0, x1, t)
                            translationY = lerp(cy0, cy1, t) - h / 2f
                        },
                )
            },
        )
    }
}
