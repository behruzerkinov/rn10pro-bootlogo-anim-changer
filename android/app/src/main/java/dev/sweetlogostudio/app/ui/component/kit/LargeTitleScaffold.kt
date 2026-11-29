package dev.sweetlogostudio.app.ui.component.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.ui.motion.largeTitleCollapse
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette

private val TopBarHeight = 52.dp
private const val TITLE_BLOCK_FRACTION = 0.45f

/**
 * Big-header page: at collapse 0 the title block takes ≈45 % of the screen with a 34 sp title at its
 * bottom; scrolling collapses it into a small 17 sp top-left title (next to the blurred circular
 * back button when [onBack] is set), using [largeTitleCollapse].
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
        val rangePx = with(density) { (blockHeight - statusTop - TopBarHeight).toPx() }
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
        BackdropHost(
            modifier = Modifier.fillMaxSize(),
            background = {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = bottomPadding),
                ) {
                    item(key = "large-title") {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(blockHeight)
                                .padding(horizontal = AppDimens.PageMargin, vertical = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = title,
                                fontSize = 34.sp,
                                lineHeight = 41.sp,
                                letterSpacing = (-0.4).sp,
                                fontWeight = FontWeight.Normal,
                                color = palette.textPrimary,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.graphicsLayer { alpha = 1f - collapse },
                            )
                        }
                    }
                    content()
                }
            },
            overlay = {
                // Top bar: page-coloured veil and centered small title fade in smoothly as the header collapses.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(statusTop + TopBarHeight)
                        .graphicsLayer { alpha = collapse }
                        .background(palette.page.copy(alpha = 0.94f)),
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = statusTop)
                        .height(TopBarHeight)
                        .padding(horizontal = AppDimens.PageMargin),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (onBack != null) {
                        AppSurface(
                            shape = CircleShape,
                            modifier = Modifier
                                .size(AppDimens.IconButton)
                                .clickable(onClick = onBack),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Back",
                                tint = palette.textPrimary,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                    }
                    Text(
                        text = title,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.graphicsLayer {
                            alpha = collapse
                            translationY = (1f - collapse) * 6.dp.toPx()
                        },
                    )
                }
            },
        )
    }
}
