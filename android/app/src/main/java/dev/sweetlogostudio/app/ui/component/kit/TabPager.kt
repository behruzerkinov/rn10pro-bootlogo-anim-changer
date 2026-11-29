package dev.sweetlogostudio.app.ui.component.kit

import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import dev.sweetlogostudio.app.data.model.MainTab
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive

private const val REST_EPSILON = 0.001f
private const val MAX_SCROLL_RETRIES = 8

/** True unless the pager rests exactly on [target]. */
fun pagerNeedsScroll(target: Int, currentPage: Int, offsetFraction: Float): Boolean =
    currentPage != target || abs(offsetFraction) > REST_EPSILON

/**
 * Page to write into nav when the pager stops scrolling, or null. Only a user swipe that came to rest
 * on a different page writes; programmatic (tap-driven) scrolls never write back, so taps can't loop.
 */
fun settledTabWrite(currentPage: Int, offsetFraction: Float, navTab: Int, userDriven: Boolean): Int? =
    if (userDriven && abs(offsetFraction) <= REST_EPSILON && currentPage != navTab) currentPage else null

/** Dock pill position: [override] (a dock drag) blended into [source] (the pager), clamped to the tabs. */
fun dockPillPosition(source: Float, override: Float, overrideWeight: Float, maxIndex: Int = Int.MAX_VALUE): Float {
    val w = overrideWeight.coerceIn(0f, 1f)
    return (source + (override - source) * w).coerceIn(0f, maxIndex.toFloat())
}

/** Continuous pager position (page + offset), what the dock pill follows. */
fun PagerState.continuousPosition(): Float = currentPage + currentPageOffsetFraction

private val TabSpring = spring<Float>(dampingRatio = 1f, stiffness = 380f)

private class SyncFlags {
    var userDriven = false
    var dragSeq = 0
}

/**
 * Root tab pager (addendum A6). Single source of truth is [tab] (NavState.tab):
 * - [tab] / [tapGeneration] changes animate the pager with a spring (never an instant swap);
 * - a user swipe that settles on another page calls [onUserSettled] once;
 * - programmatic scrolls never write back, so rapid taps cannot desync or loop.
 * A tap that lands while a swipe/fling owns the pager waits for it and then still wins,
 * unless the user starts a new drag after the tap.
 */
@Composable
fun TabPager(
    state: PagerState,
    tab: MainTab,
    tapGeneration: Int,
    userScrollEnabled: Boolean,
    onUserSettled: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
    page: @Composable (MainTab) -> Unit,
) {
    val flags = remember { SyncFlags() }
    val latestTab by rememberUpdatedState(tab)
    val latestOnSettled by rememberUpdatedState(onUserSettled)

    LaunchedEffect(state) {
        state.interactionSource.interactions.collect {
            if (it is DragInteraction.Start) {
                flags.userDriven = true
                flags.dragSeq++
            }
        }
    }

    // nav -> pager. Also re-checked when user scrolling is switched off (a page pushed mid-swipe),
    // so the pager can never be left stuck half-way under the stack.
    LaunchedEffect(state, tab, tapGeneration, userScrollEnabled) {
        val target = tab.ordinal
        val seqAtStart = flags.dragSeq
        flags.userDriven = false
        var tries = 0
        while (pagerNeedsScroll(target, state.currentPage, state.currentPageOffsetFraction) && tries++ < MAX_SCROLL_RETRIES) {
            try {
                state.animateScrollToPage(target, animationSpec = TabSpring)
            } catch (e: CancellationException) {
                if (!currentCoroutineContext().isActive) throw e
                // A user gesture took the pager. A drag that started after this tap wins; otherwise
                // wait for the gesture to end and retry so the tap is never lost.
                if (flags.dragSeq != seqAtStart) return@LaunchedEffect
                snapshotFlow { state.isScrollInProgress }.first { !it }
                if (flags.dragSeq != seqAtStart) return@LaunchedEffect
                flags.userDriven = false
            }
        }
    }

    // pager -> nav (user swipes only)
    LaunchedEffect(state) {
        snapshotFlow { state.isScrollInProgress }.collect { scrolling ->
            if (scrolling) return@collect
            val offset = state.currentPageOffsetFraction
            val write = settledTabWrite(state.currentPage, offset, latestTab.ordinal, flags.userDriven)
            if (abs(offset) <= REST_EPSILON) flags.userDriven = false
            if (write != null) latestOnSettled(MainTab.entries[write])
        }
    }

    HorizontalPager(
        state = state,
        modifier = modifier,
        userScrollEnabled = userScrollEnabled,
        key = { it },
    ) { index ->
        page(MainTab.entries[index])
    }
}
