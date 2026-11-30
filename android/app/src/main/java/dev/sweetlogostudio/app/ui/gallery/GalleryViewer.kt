package dev.sweetlogostudio.app.ui.gallery

import android.app.Activity
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import dev.sweetlogostudio.app.data.model.MainUiState
import dev.sweetlogostudio.app.ui.component.kit.LocalBlurBackdrop
import dev.sweetlogostudio.app.ui.component.kit.isDark
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.withContext

private val PageSpacing = 20.dp
private val TopChromeHeight = 64.dp
/** Filmstrip, apply area and toolbar; a video's controls come on top of those. */
private val LogoBottomChromeHeight = 172.dp
private val AnimBottomChromeHeight = 252.dp
private val SideMargin = 20.dp

/** How long the stage waits for a thumbnail that never comes before showing the pager again. */
private const val STAGE_TIMEOUT_MS = 600L

/** Everything that decides what the scrub stage does next. */
private data class StageFeed(
    val covering: Boolean,
    val scrubbing: Boolean,
    val swiping: Boolean,
    val item: GalleryItem?,
    val ready: Boolean,
    val landed: Boolean,
)

/**
 * Full-screen iOS Photos-style viewer drawn above the tabs and dock. [interactive] is false while a
 * page is pushed on top (Compare): the viewer stays underneath but takes no input.
 */
@Composable
fun GalleryViewer(
    gallery: GalleryState,
    thumbs: ThumbStore,
    state: MainUiState,
    viewModel: MainViewModel,
    interactive: Boolean,
    onCompare: (String) -> Unit,
    onEdit: (String) -> Unit = {},
) {
    val session = gallery.session ?: return
    // Chrome never blurs the layer behind the viewer (that would show the grid through it), and no
    // backdrop is recorded here: nothing extra is rendered per frame while zooming.
    CompositionLocalProvider(LocalBlurBackdrop provides null) {
        key(session.token) {
            ViewerContent(session, gallery, thumbs, state, viewModel, interactive, onCompare, onEdit)
        }
    }
}

@Composable
private fun ViewerContent(
    session: ViewerSession,
    gallery: GalleryState,
    thumbs: ThumbStore,
    state: MainUiState,
    viewModel: MainViewModel,
    interactive: Boolean,
    onCompare: (String) -> Unit,
    onEdit: (String) -> Unit,
) {
    val view = gallery.view(session.kind)
    val items = remember(state.entries, state.anims, state.activeAnimId, state.deviceInfo, view) {
        galleryItems(session.kind, state, view)
    }
    val ids = remember(items) { items.map { it.id } }
    val latestIds by rememberUpdatedState(ids)
    val latestItems by rememberUpdatedState(items)

    // An item opened right after an import may not be in the list yet; only a vanished one counts.
    val knownIds = remember { arrayOf<List<String>>(emptyList()) }
    if (gallery.currentId !in ids && gallery.currentId !in knownIds[0]) return

    val pager = rememberPagerState(initialPage = ids.indexOf(gallery.currentId).coerceAtLeast(0)) { latestIds.size }

    // Decoded full-resolution logo pictures, loaded after the zoom has settled.
    val sharp = remember { mutableStateMapOf<String, ImageBitmap>() }

    // The filmstrip scrubber. While it is active the stage stands in for the pager, which stays put
    // until the strip comes to rest, so neither can drive the other in a loop.
    val scope = rememberCoroutineScope()
    val stage = remember { ScrubStage(scope) }
    val filmstrip = remember(pager) {
        FilmstripState(
            scope,
            object : FilmstripHost {
                override val count: Int get() = latestItems.size
                override val pagerPosition: Float get() = pager.currentPage + pager.currentPageOffsetFraction

                override fun onBegin(index: Int) {
                    pager.requestScrollToPage(pager.currentPage) // stops and squares up a moving pager
                    gallery.resetZoom()
                    onSelect(index)
                }

                override fun onSelect(index: Int) {
                    val next = latestItems.getOrNull(index) ?: return
                    if (next.id == gallery.currentId) return
                    latestItems.firstOrNull { it.id == gallery.currentId }
                        ?.let { stage.begin(it, thumbs[it.stamp], sharp[it.id]) }
                    // Title, actions and the grid cell to close into follow the strip live.
                    gallery.currentId = next.id
                    thumbs[next.stamp]?.let { stage.push(next, it, sharp[next.id]) }
                }

                override fun onCommit(index: Int) {
                    // Also while closing: the fading strip reads its resting place from the pager.
                    pager.requestScrollToPage(index)
                }
            },
        )
    }

    // Keeps the stage up to date, and hands back to the pager once the scrub is over.
    LaunchedEffect(stage, filmstrip) {
        snapshotFlow {
            val id = gallery.currentId
            val item = latestItems.firstOrNull { it.id == id }
            StageFeed(
                covering = stage.covering,
                scrubbing = filmstrip.active,
                swiping = pager.isScrollInProgress,
                item = item,
                ready = item != null && thumbs[item.stamp] != null,
                landed = stage.landedOn(id),
            )
        }.collectLatest { feed ->
            if (!feed.covering) return@collectLatest
            val item = feed.item
            if (!feed.scrubbing && feed.swiping) {
                stage.clear()
            } else if (item != null && feed.ready) {
                thumbs[item.stamp]?.let { stage.push(item, it, sharp[item.id]) }
                if (!feed.scrubbing && feed.landed) {
                    withFrameNanos { } // the pager page is laid out underneath by now
                    stage.clear()
                }
            } else if (!feed.scrubbing) {
                delay(STAGE_TIMEOUT_MS)
                stage.clear()
            }
        }
    }

    LaunchedEffect(ids) {
        val next = neighbourAfterRemoval(knownIds[0], ids, gallery.currentId)
        knownIds[0] = ids
        // A scrub that the new list cuts off leaves the pager behind.
        val scrubbed = filmstrip.active
        filmstrip.cancel()
        stage.clear()
        if (next == null) {
            gallery.dismissNow()
        } else if (scrubbed || next != gallery.currentId) {
            gallery.currentId = next
            pager.scrollToPage(ids.indexOf(next))
        }
    }
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.drop(1).collect { page ->
            if (!filmstrip.active) latestIds.getOrNull(page)?.let { gallery.currentId = it }
        }
    }

    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var sheetOpen by remember { mutableStateOf(false) }
    val current = items.firstOrNull { it.id == gallery.currentId }
    val bottomChrome = if (session.kind == GalleryKind.Anim) AnimBottomChromeHeight else LogoBottomChromeHeight
    // The playing video, published by the live picture for the controls in the chrome.
    val video = remember { mutableStateOf<VideoClip?>(null) }

    // Keep the current picture's grid cell on screen (done while it is covered), so closing always
    // has somewhere to land. A scrub waits until it is over: scrolling the grid is not free.
    val revealedId = remember { arrayOf(gallery.currentId) }
    suspend fun reveal(page: Int) {
        revealedId[0] = latestIds.getOrNull(page) ?: return
        // The grid has date headers between the pictures; only the section sizes matter here.
        val zone = ZoneId.systemDefault()
        val sizes = gallerySections(latestItems, LocalDate.now(zone), zone).map { it.items.size }
        revealCell(gallery, session.kind, gridIndexOfPage(sizes, page), with(density) { statusTop.toPx() + 48.dp.toPx() }, with(density) { (bottomChrome + 8.dp + navBottom).toPx() })
    }
    LaunchedEffect(pager) {
        snapshotFlow { if (filmstrip.active) -1 else pager.settledPage }
            .filter { it >= 0 }
            .distinctUntilChanged()
            .drop(1)
            .collect { page ->
                if (gallery.closing) return@collect
                gallery.resetZoom()
                reveal(page)
            }
    }
    // Dismissing ends a scrub at once; closing straight after one still lands in the right cell.
    LaunchedEffect(filmstrip) {
        snapshotFlow { gallery.dragging to gallery.closing }.collect { (dragging, closing) ->
            if (dragging || closing) filmstrip.finish()
            if (closing) {
                stage.clear()
                if (gallery.currentId != revealedId[0]) reveal(latestIds.indexOf(gallery.currentId))
            }
        }
    }

    ViewerBackHandler(gallery, enabled = interactive && !gallery.closing && !sheetOpen)
    ViewerSystemBars(gallery)

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onPlaced { gallery.origin = it.positionInRoot() },
    ) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()
        val viewport = Rect(0f, 0f, width, height)
        gallery.viewport = Size(width, height)
        val area = with(density) {
            Rect(
                SideMargin.toPx(),
                (statusTop + TopChromeHeight).toPx(),
                width - SideMargin.toPx(),
                height - (navBottom + bottomChrome).toPx(),
            )
        }
        val spacingPx = with(density) { PageSpacing.toPx() }

        LaunchedEffect(gallery.currentId, gallery.settled, filmstrip.active) {
            val logo = current?.logo ?: return@LaunchedEffect
            if (!gallery.settled || filmstrip.active || sharp.containsKey(logo.id)) return@LaunchedEffect
            val hash = logo.slots.firstOrNull().orEmpty()
            if (hash.isBlank()) return@LaunchedEffect
            val bitmap = viewModel.loadSlotBitmap(hash) ?: return@LaunchedEffect
            val image = withContext(Dispatchers.Default) { bitmap.asImageBitmap().also { it.prepareToDraw() } }
            if (sharp.size >= 3) sharp.clear()
            sharp[logo.id] = image
        }

        // Backdrop of the viewer: fades with the zoom and with the dismiss drag.
        val pageColor = LocalAppPalette.current.page
        Box(
            Modifier.fillMaxSize().drawBehind {
                val alpha = gallery.progress.value.coerceIn(0f, 1f) * (1f - 0.92f * gallery.dragFraction())
                drawRect(lerp(pageColor, Color.Black, gallery.immersive.value.coerceIn(0f, 1f)), alpha = alpha)
            },
        )

        if (!gallery.closing) {
            val pagerEnabled by remember { derivedStateOf { gallery.zoom <= 1.01f && !gallery.dragging } }
            val interactiveNow by rememberUpdatedState(interactive)
            var hasSettled by remember { mutableStateOf(false) }
            if (gallery.settled) hasSettled = true
            HorizontalPager(
                state = pager,
                pageSpacing = PageSpacing,
                // Neighbours are composed once the zoom has landed, so they never delay its start.
                beyondViewportPageCount = if (hasSettled) 1 else 0,
                userScrollEnabled = interactive && pagerEnabled && !filmstrip.fingerDown,
                key = { latestIds.getOrElse(it) { index -> "gone-$index" } },
                modifier = Modifier
                    .fillMaxSize()
                    // Hidden, but still taking touches, while the scrub stage stands in for it.
                    .graphicsLayer { alpha = if (stage.covering) 0f else 1f }
                    .then(if (interactive) Modifier.edgeBackExclusion() else Modifier)
                    .pointerInput(filmstrip) {
                        // Touching the picture stops a strip that is still coasting.
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            filmstrip.interrupt()
                        }
                    }
                    .pointerInput(gallery) {
                        detectTapGestures(
                            onTap = { if (interactiveNow) gallery.toggleImmersive() },
                            onDoubleTap = { if (interactiveNow) gallery.toggleZoom(it - gallery.shownRect.center) },
                        )
                    }
                    .viewerGestures(
                        gallery = gallery,
                        page = { pager.currentPage },
                        pageCount = { pager.pageCount },
                        enabled = { interactiveNow && !filmstrip.fingerDown },
                    ),
            ) { page ->
                val item = items.getOrNull(page) ?: return@HorizontalPager
                PagePicture(item, gallery, thumbs, sharp[item.id], viewModel, area, viewport)
            }
        } else if (current != null) {
            // While closing only the flying picture remains, with no pointer input, so the grid
            // underneath can already be touched and another picture opened.
            PagePicture(current, gallery, thumbs, sharp[current.id], viewModel, area, viewport)
        }

        if (!gallery.closing) {
            ScrubStageLayers(stage, gallery, area, viewport)
        }

        // While the stage covers, the animation that was playing fades out with its still picture.
        val staged = stage.covering && !gallery.closing
        val live = if (staged) stage.origin()?.item else current
        if (live != null) {
            key(live.id) {
                LivePicture(
                    item = live,
                    gallery = gallery,
                    thumbs = thumbs,
                    viewModel = viewModel,
                    video = video,
                    pager = pager,
                    area = area,
                    viewport = viewport,
                    spacingPx = spacingPx,
                    mayStart = { !filmstrip.active && !stage.covering },
                    opacity = { if (stage.covering && !gallery.closing) stage.originAlpha() else 1f },
                )
            }
        }

        if (current != null) {
            ViewerChrome(
                gallery = gallery,
                items = items,
                current = current,
                filmstrip = filmstrip,
                thumbs = thumbs,
                state = state,
                viewModel = viewModel,
                onSheetOpen = { sheetOpen = it },
                video = video,
                onCompare = onCompare,
                onEdit = onEdit,
            )
        }
    }
}

@Composable
private fun PagePicture(
    item: GalleryItem,
    gallery: GalleryState,
    thumbs: ThumbStore,
    sharp: ImageBitmap?,
    viewModel: MainViewModel,
    area: Rect,
    viewport: Rect,
) {
    val thumb = rememberThumb(thumbs, item, viewModel)
    // The layout comes from the thumbnail alone, so a sharper picture can never move anything.
    val aspect = thumb?.let { it.width.toFloat() / it.height } ?: DEFAULT_ASPECT
    val base = baseRect(aspect, area)
    val full = fitRect(aspect, viewport)
    if (item.id == gallery.currentId) {
        gallery.shownRect = if (gallery.immersiveTarget) full else base
    }
    ViewerPicture(
        base = base,
        frameTransform = { applyViewerTransform(gallery, base, full, isCurrent = item.id == gallery.currentId) },
    ) {
        PictureContent(item, thumb, sharp)
    }
}

/**
 * The video of an animation, drawn over the current page with the same transform. It lives outside
 * the pager so that closing keeps its current frame (the clock stops) instead of restarting it. It
 * takes no input; the chrome drives it through [video].
 */
@Composable
private fun LivePicture(
    item: GalleryItem,
    gallery: GalleryState,
    thumbs: ThumbStore,
    viewModel: MainViewModel,
    video: MutableState<VideoClip?>,
    pager: PagerState,
    area: Rect,
    viewport: Rect,
    spacingPx: Float,
    mayStart: () -> Boolean,
    opacity: () -> Float,
) {
    val anim = item.anim ?: return
    // Starts only once the zoom has settled and any scrub is over: extracting and decoding must not
    // drop their frames.
    var wanted by remember(item.id) { mutableStateOf(false) }
    if (gallery.settled && !pager.isScrollInProgress && mayStart()) wanted = true
    if (!wanted) return
    val frames by produceState(emptyList<File>(), anim.id, anim.sha256) { value = viewModel.loadAnimFrames(anim) }
    if (frames.isEmpty()) return
    val clip = remember(frames) { VideoClip(item.id, frames, anim.fps) }
    DisposableEffect(clip) {
        video.value = clip
        onDispose { if (video.value === clip) video.value = null }
    }
    val thumb = thumbs[item.stamp]
    val aspect = thumb?.let { it.width.toFloat() / it.height } ?: DEFAULT_ASPECT
    val base = baseRect(aspect, area)
    val full = fitRect(aspect, viewport)
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            // Follows its page while the pager scrolls.
            translationX = -pager.currentPageOffsetFraction * (size.width + spacingPx)
            alpha = opacity()
        },
    ) {
        ViewerPicture(
            base = base,
            frameTransform = { applyViewerTransform(gallery, base, full, isCurrent = true) },
        ) {
            VideoFramePlayer(clip, frozen = { gallery.closing }, modifier = Modifier.fillMaxSize())
        }
    }
}

/** System back: on Android 14+ the gesture drives the zoom; on 13 it plays the close animation. */
@Composable
private fun ViewerBackHandler(gallery: GalleryState, enabled: Boolean) {
    PredictiveBackHandler(enabled = enabled) { events ->
        var started = false
        var startY = 0f
        try {
            events.collect { event ->
                val fromLeft = event.swipeEdge == androidx.activity.BackEventCompat.EDGE_LEFT
                if (!started) {
                    started = true
                    startY = event.touchY
                    gallery.beginDrag(
                        if (fromLeft) DismissAxis.FromLeft else DismissAxis.FromRight,
                        Offset(if (fromLeft) 0f else gallery.viewport.width, event.touchY),
                    )
                }
                gallery.predictiveBack(event.progress, fromLeft, event.touchY - startY)
            }
            gallery.close()
        } catch (e: CancellationException) {
            gallery.cancelDrag()
            throw e
        }
    }
}

/**
 * Android 13 sends apps no back-gesture progress, so a 200 dp band on the left edge is taken back
 * from the system and handled by [viewerGestures] as a finger-following dismiss.
 */
@Composable
private fun Modifier.edgeBackExclusion(): Modifier {
    val density = LocalDensity.current
    val width = with(density) { EdgeBandWidth.toPx() }
    val height = with(density) { EdgeBandHeight.toPx() }
    return systemGestureExclusion { coordinates ->
        val top = coordinates.size.height * 0.45f
        Rect(0f, top, width, top + height)
    }
}

/** Light status-bar icons over the black full-screen picture; the theme's own otherwise. */
@Composable
private fun ViewerSystemBars(gallery: GalleryState) {
    val view = LocalView.current
    val lightTheme = !LocalAppPalette.current.isDark
    val black = gallery.immersiveTarget && !gallery.closing
    DisposableEffect(black, lightTheme) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = lightTheme && !black
        controller?.isAppearanceLightNavigationBars = lightTheme && !black
        onDispose {
            controller?.isAppearanceLightStatusBars = lightTheme
            controller?.isAppearanceLightNavigationBars = lightTheme
        }
    }
}

private suspend fun revealCell(
    gallery: GalleryState,
    kind: GalleryKind,
    index: Int,
    topInset: Float,
    bottomInset: Float,
) {
    val grid = gallery.gridStates.getValue(kind)
    val info = grid.layoutInfo
    val cell = info.visibleItemsInfo.firstOrNull { it.index == index }
    val height = info.viewportSize.height
    val top = cell?.let { it.offset.y - info.viewportStartOffset }
    val fits = cell != null && top != null && top >= topInset && top + cell.size.height <= height - bottomInset
    if (!fits) grid.scrollToItem(index, -(height * 0.35f).toInt())
}
