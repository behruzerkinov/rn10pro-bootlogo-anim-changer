package dev.sweetlogostudio.app.ui.component.kit

import androidx.compose.foundation.background
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private val TopBarHeight = 52.dp
private const val TITLE_BLOCK_FRACTION = 0.36f
private const val EXPANDED_SP = 34f
private const val COLLAPSED_SP = 19f
private const val MIN_COLLAPSE_FRACTION = 0.4f
private const val SNAP_STIFFNESS = 300f

/**
 * Scroll distance over which the title collapses on a page that can scroll [maxScroll] px, when the
 * header is [fullRange] px tall. Pages that end a bit early finish the collapse exactly at their end
 * (never half-way); pages that barely scroll return 0: the title just moves along with the content.
 * Nothing is ever padded to make room.
 */
fun largeTitleRange(maxScroll: Float, fullRange: Float): Float = when {
    maxScroll >= fullRange -> fullRange
    maxScroll >= fullRange * MIN_COLLAPSE_FRACTION -> maxScroll
    else -> 0f
}

/** Title [collapse] (0..1) plus the [shift] of its expanded position in px (positive = down). */
data class LargeTitlePose(val collapse: Float, val shift: Float)

/**
 * Title pose for [scroll] px, a [range] from [largeTitleRange] and an overscroll [stretch]
 * (positive = pulled down at the top). The expanded title rides the stretch; a page too short to
 * collapse by scrolling still glides the title up while pulled past its end, and returns with it.
 */
fun largeTitlePose(scroll: Float, range: Float, stretch: Float, fullRange: Float): LargeTitlePose =
    if (range > 0f) {
        LargeTitlePose(largeTitleCollapse(scroll, range), stretch)
    } else {
        LargeTitlePose(largeTitleCollapse(0f - stretch, fullRange), stretch.coerceAtLeast(0f) - scroll)
    }

/** Where a scroll resting at [scroll] should glide so the title is never half collapsed; null = stay. */
fun largeTitleSnapTarget(scroll: Float, range: Float): Float? = when {
    range <= 0f || scroll <= 0f || scroll >= range -> null
    scroll >= range * 0.5f -> range
    else -> 0f
}

/**
 * Samsung One UI big-header page: at collapse 0 the 34 sp title sits centered in the expanded
 * header; scrolling smoothly glides and scales that same title into the top-left toolbar slot
 * (right of the circular back button when [onBack] is set). Like iOS Settings, the page rests with
 * its last row [bottomPadding] above the bottom edge (default: just clear of the navigation bar)
 * and only rubber-bands past that.
 */
@Composable
fun LargeTitleScaffold(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = Dp.Unspecified,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalAppPalette.current
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val restBottom = if (bottomPadding == Dp.Unspecified) navBottom + AppDimens.PageMargin else bottomPadding
    BoxWithConstraints(modifier.fillMaxSize().background(palette.page)) {
        val blockHeight = maxHeight * TITLE_BLOCK_FRACTION
        val maxWidthPx = with(density) { maxWidth.toPx() }
        val blockHeightPx = with(density) { blockHeight.toPx() }
        val statusTopPx = with(density) { statusTop.toPx() }
        val topBarHeightPx = with(density) { TopBarHeight.toPx() }
        val pageMarginPx = with(density) { AppDimens.PageMargin.toPx() }
        val backReservePx = with(density) { if (onBack != null) (AppDimens.IconButton + 12.dp).toPx() else 0f }
        val rangePx = (blockHeightPx - statusTopPx - topBarHeightPx).coerceAtLeast(1f)
        val scrollState = rememberScrollState()
        val overscroll = rememberOverscrollEffect()
        var titleSize by remember(title) { mutableStateOf(IntSize.Zero) }
        val maxTitleWidth = (maxWidth - AppDimens.PageMargin * 2).coerceAtLeast(120.dp)

        // Read from layer blocks only, so scrolling and stretching never recompose the page.
        fun pose(): LargeTitlePose {
            val range = largeTitleRange(scrollState.maxValue.toFloat(), rangePx)
            val stretch = (overscroll as? IosOverscrollEffect)?.offsetY ?: 0f
            return largeTitlePose(scrollState.value.toFloat(), range, stretch, rangePx)
        }

        // Snap the header smoothly either all the way up or all the way down (never mid-standing).
        LaunchedEffect(scrollState, rangePx) {
            // Collected rather than used as an effect key: the snap's own scrolling would cancel it.
            snapshotFlow { scrollState.isScrollInProgress }.collect { scrolling ->
                if (scrolling) return@collect
                val range = largeTitleRange(scrollState.maxValue.toFloat(), rangePx)
                val target = largeTitleSnapTarget(scrollState.value.toFloat(), range) ?: return@collect
                try {
                    scrollState.animateScrollTo(
                        target.roundToInt(),
                        spring(dampingRatio = 1f, stiffness = SNAP_STIFFNESS),
                    )
                } catch (e: CancellationException) {
                    // A finger took over the scroll; it will be re-checked when that one settles.
                    currentCoroutineContext().ensureActive()
                }
            }
        }

        BackdropHost(
            modifier = Modifier.fillMaxSize(),
            background = {
                Column(
                    Modifier
                        .fillMaxSize()
                        .iosAlwaysBounceVertical(overscroll)
                        .verticalScroll(scrollState, overscrollEffect = overscroll),
                ) {
                    Spacer(Modifier.fillMaxWidth().height(blockHeight))
                    content()
                    Spacer(Modifier.height(restBottom))
                }
            },
            overlay = {
                // Solid top bar background prevents scrolled content from bleeding behind the collapsed title.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(statusTop + TopBarHeight)
                        .graphicsLayer { alpha = pose().collapse }
                        .background(palette.page),
                ) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(AppDimens.Hairline)
                            .background(palette.hairline),
                    )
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
                            val current = pose()
                            val t = current.collapse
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
                            translationY = lerp(cy0 + current.shift, cy1, t).coerceAtLeast(cy1) - h / 2f
                        },
                )
            },
        )
    }
}
