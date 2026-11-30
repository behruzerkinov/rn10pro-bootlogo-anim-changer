package dev.sweetlogostudio.app.ui.gallery

import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoneAll
import dev.sweetlogostudio.app.ui.component.kit.AppChipsTopBar
import dev.sweetlogostudio.app.ui.component.kit.FilterChips
import dev.sweetlogostudio.app.ui.component.kit.FilterOption
import dev.sweetlogostudio.app.ui.component.menu.MorphMenuButton
import dev.sweetlogostudio.app.ui.component.menu.MorphMenuItem
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import dev.sweetlogostudio.app.data.model.MainUiState
import dev.sweetlogostudio.app.data.model.PillKind
import dev.sweetlogostudio.app.ui.component.kit.AppHeaderTokens
import dev.sweetlogostudio.app.ui.component.kit.AppSurface
import dev.sweetlogostudio.app.ui.component.kit.BackdropHost
import dev.sweetlogostudio.app.ui.component.kit.PillTabs
import dev.sweetlogostudio.app.ui.component.motion.DrawCheck
import dev.sweetlogostudio.app.ui.component.motion.Skeleton
import dev.sweetlogostudio.app.ui.screen.library.DeleteConfirmSheet
import dev.sweetlogostudio.app.ui.screen.library.SelectionCheck
import dev.sweetlogostudio.app.ui.screen.library.SelectionState
import dev.sweetlogostudio.app.ui.screen.library.enter
import dev.sweetlogostudio.app.ui.screen.library.exit
import dev.sweetlogostudio.app.ui.screen.library.retain
import dev.sweetlogostudio.app.ui.screen.library.selectAll
import dev.sweetlogostudio.app.ui.screen.library.toggle
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel
import top.yukonga.miuix.kmp.basic.Text
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.filterNotNull

private val CellGap = 2.dp
private val CompactBarHeight = 48.dp

/** Room under the last row, above the dock clearance, for the floating tabs or the selection bar. */
private val FloatingBarRoom = 52.dp
private val TabsSideMargin = 44.dp

private val ItemFadeIn = spring<Float>(stiffness = 280f)
private val ItemFadeOut = spring<Float>(stiffness = 700f)
private val ItemPlacement = spring(
    dampingRatio = 0.86f,
    stiffness = 320f,
    visibilityThreshold = IntOffset.VisibilityThreshold,
)

/**
 * iOS Photos-style library tab: edge-to-edge square thumbnails, grouped by day, under a large title
 * that scrolls away beneath a compact bar. As in Photos the oldest are at the top and the grid opens
 * at the newest end. Categories are chips in the header; sort and select live in its "..." menu.
 * A pinch changes the number of columns. Tap zooms the picture open in [GalleryViewer]; long-press or "Select"
 * starts multi-select.
 */
@Composable
fun GalleryScreen(
    kind: GalleryKind,
    state: MainUiState,
    viewModel: MainViewModel,
    gallery: GalleryState,
    thumbs: ThumbStore,
    contentPadding: PaddingValues,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppPalette.current
    val view by remember(gallery, kind) { derivedStateOf { gallery.view(kind) } }
    val items = remember(kind, state.entries, state.anims, state.activeAnimId, state.deviceInfo, view) {
        galleryItems(kind, state, view)
    }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val sections = remember(items, today, zone) { gallerySections(items, today, zone) }
    val offeredAnimFilters = remember(state.anims) { animFilters(state.anims) }
    val animFilter = view.animFilter.takeIf { it in offeredAnimFilters } ?: AnimFilter.All
    var selection by remember { mutableStateOf(SelectionState()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val ids = remember(items) { items.mapTo(HashSet()) { it.id } }
    LaunchedEffect(ids) { selection = selection.retain(ids) }
    LaunchedEffect(active) { if (!active) selection = selection.exit() }
    BackHandler(enabled = active && selection.active && !confirmDelete && gallery.session == null) {
        selection = selection.exit()
    }

    val gridState = gallery.gridStates.getValue(kind)
    val columns = gallery.columns(kind)
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomClearance = contentPadding.calculateBottomPadding()
    val topHeaderHeight = AppHeaderTokens.Height + statusTop
    val gridPadding = PaddingValues(top = topHeaderHeight + 6.dp, bottom = bottomClearance + 16.dp)
    val headerScrolled by remember(gridState) {
        derivedStateOf { gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 20 }
    }

    // On first show, go to the newest end if requested.
    val shownFilter: Any = if (kind == GalleryKind.Logo) view.logoFilter else animFilter
    val lastGridIndex = GALLERY_HEADER_ITEMS + sections.size + items.size - 1
    SideEffect {
        val previous = gallery.placedViews[kind]
        val key = shownFilter to view.sort
        if (!state.loading && previous != key) {
            gallery.placedViews[kind] = key
            if (previous == null && items.isNotEmpty() && view.sort == GallerySort.OldestFirst) {
                gridState.requestScrollToItem(lastGridIndex)
            }
        }
    }

    // A viewer opened without a tap (after an import) needs its cell on screen to close into.
    LaunchedEffect(gallery, sections) {
        snapshotFlow { gallery.session?.takeIf { it.kind == kind }?.token }
            .filterNotNull()
            .collect {
                withFrameNanos { }
                withFrameNanos { }
                val page = items.indexOfFirst { it.id == gallery.currentId }
                if (!gallery.isOpen || page < 0) return@collect
                val index = gridIndexOfPage(sections.map { it.items.size }, page)
                val info = gridState.layoutInfo
                if (info.visibleItemsInfo.none { it.index == index }) {
                    gridState.scrollToItem(index, -(info.viewportSize.height * 0.35f).toInt())
                }
            }
    }

    val scope = rememberCoroutineScope()
    val gapPx = with(LocalDensity.current) { CellGap.roundToPx().toFloat() }
    val zoom = remember(gallery, kind, gridState) {
        GridZoomState(scope, gridState, { gallery.columns(kind) }, { gallery.setColumns(kind, it) })
    }
    SideEffect {
        zoom.gapPx = gapPx
        zoom.isTile = { it is String && it in ids }
    }
    LaunchedEffect(zoom, sections, active) { zoom.cancel() }
    val canZoom by rememberUpdatedState(!state.loading && items.isNotEmpty())

    fun toggleSelectMode() {
        selection = if (selection.active) selection.exit() else selection.copy(active = true)
    }

    BackdropHost(
        modifier = modifier.fillMaxSize().background(palette.page),
        background = {
            // Clipped: a zoomed-in layer must not spill onto the neighbouring tab.
            Box(Modifier.fillMaxSize().clipToBounds().gridPinch(zoom) { canZoom && !gallery.isOpen }) {
                Box(
                    Modifier
                        .zIndex(if (zoom.targetOnTop) 0f else 1f)
                        .fillMaxSize()
                        .graphicsLayer { zoom.applyResting(this) }
                        .background(palette.page),
                ) {
                    GalleryGrid(
                        state = gridState,
                        columns = columns,
                        sections = sections,
                        loading = state.loading,
                        contentPadding = gridPadding,
                        animate = !zoom.running,
                        userScrollEnabled = true,
                        empty = { EmptyGallery(kind, kind == GalleryKind.Anim && animFilter == AnimFilter.Active && state.anims.isNotEmpty()) },
                    ) { item, itemModifier ->
                        GalleryTile(
                            item = item,
                            kind = kind,
                            viewModel = viewModel,
                            gallery = gallery,
                            thumbs = thumbs,
                            selecting = selection.active,
                            selected = item.id in selection.ids,
                            interactive = true,
                            modifier = itemModifier,
                            onClick = {
                                when {
                                    !selection.active -> gallery.open(kind, item.id)
                                    item.deletable -> selection = selection.toggle(item.id, true)
                                    else -> viewModel.showPill("Built-in & original logos are protected", PillKind.Info)
                                }
                            },
                            onLongClick = {
                                selection = if (selection.active) {
                                    selection.toggle(item.id, item.deletable)
                                } else {
                                    selection.enter(item.id, item.deletable)
                                }
                            },
                        )
                    }
                }
                zoom.target?.let { target ->
                    key(target) {
                        Box(
                            Modifier
                                .zIndex(if (zoom.targetOnTop) 1f else 0f)
                                .fillMaxSize()
                                .graphicsLayer { zoom.applyTarget(this, target) }
                                .background(palette.page)
                                .clearAndSetSemantics { },
                        ) {
                            GalleryGrid(
                                state = target.state,
                                columns = target.columns,
                                sections = sections,
                                loading = false,
                                contentPadding = gridPadding,
                                animate = false,
                                userScrollEnabled = false,
                                empty = { },
                            ) { item, itemModifier ->
                                GalleryTile(
                                    item = item,
                                    kind = kind,
                                    viewModel = viewModel,
                                    gallery = gallery,
                                    thumbs = thumbs,
                                    selecting = selection.active,
                                    selected = item.id in selection.ids,
                                    interactive = false,
                                    modifier = itemModifier,
                                    onClick = { },
                                    onLongClick = { },
                                )
                            }
                        }
                    }
                }
            }
        },
        overlay = {
            AppChipsTopBar(
                chips = {
                    val inset = PaddingValues(start = AppDimens.PageMargin)
                    if (kind == GalleryKind.Logo) {
                        FilterChips(
                            options = listOf(
                                FilterOption(LogoFilter.All, "All Logos"),
                                FilterOption(LogoFilter.BuiltIn, "Built-in"),
                                FilterOption(LogoFilter.Mine, "Mine"),
                            ),
                            selected = view.logoFilter,
                            onSelect = { gallery.logoFilter = it },
                            contentPadding = inset,
                        )
                    } else {
                        FilterChips(
                            options = offeredAnimFilters.map { FilterOption(it, it.label) },
                            selected = animFilter,
                            onSelect = { gallery.animFilter = it },
                            contentPadding = inset,
                        )
                    }
                },
                // One button in both modes: its menu is sort and "Select", then what to do with the selection.
                trailing = {
                    MorphMenuButton(
                        items = {
                            if (selection.active) {
                                selectionMenu(
                                    selected = selection.ids.size,
                                    selectable = items.filter { it.deletable }.map { it.id },
                                    onSelectAll = { selection = selection.selectAll(it) },
                                    onDelete = { confirmDelete = true },
                                    onCancel = ::toggleSelectMode,
                                )
                            } else {
                                buildList {
                                    GallerySort.entries.forEach { order ->
                                        add(
                                            MorphMenuItem(order.label, checked = gallery.sort == order) {
                                                gallery.sort = order
                                            },
                                        )
                                    }
                                    if (items.isNotEmpty()) {
                                        add(
                                            MorphMenuItem(
                                                "Select",
                                                Icons.Rounded.CheckCircleOutline,
                                                startsSection = true,
                                                onClick = ::toggleSelectMode,
                                            ),
                                        )
                                    }
                                }
                            }
                        },
                        contentDescription = if (selection.active) "Selection options" else "Sort and select",
                    )
                },
                showHairline = headerScrolled,
            )

            AnimatedVisibility(
                visible = selection.active,
                enter = slideInVertically(tween(260)) { it / 2 } + fadeIn(tween(200)),
                exit = slideOutVertically(tween(220)) { it / 2 } + fadeOut(tween(160)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                SelectionBar(
                    count = selection.ids.size,
                    onDelete = { confirmDelete = true },
                    modifier = Modifier.padding(bottom = bottomClearance - 8.dp),
                )
            }

            DeleteConfirmSheet(
                visible = confirmDelete,
                count = selection.ids.size,
                noun = { n -> deleteNoun(kind, n) },
                note = deleteNote(kind),
                onConfirm = {
                    val doomed = selection.ids
                    confirmDelete = false
                    selection = selection.exit()
                    doomed.forEach(if (kind == GalleryKind.Logo) viewModel::deleteLogo else viewModel::deleteBootAnim)
                },
                onDismiss = { confirmDelete = false },
            )
        },
    )
}

/** The header menu while selecting. */
private fun selectionMenu(
    selected: Int,
    selectable: List<String>,
    onSelectAll: (List<String>) -> Unit,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
): List<MorphMenuItem> = buildList {
    if (selected < selectable.size) {
        add(MorphMenuItem("Select all", Icons.Rounded.DoneAll) { onSelectAll(selectable) })
    }
    if (selected > 0) {
        add(MorphMenuItem("Delete ($selected)", Icons.Rounded.DeleteOutline, destructive = true, onClick = onDelete))
    }
    add(MorphMenuItem("Cancel", Icons.Rounded.Close, startsSection = true, onClick = onCancel))
}

/** The grid itself; the pinch zoom composes a second, inert one in another density. */
@Composable
private fun GalleryGrid(
    state: LazyGridState,
    columns: Int,
    sections: List<GallerySection>,
    loading: Boolean,
    contentPadding: PaddingValues,
    animate: Boolean,
    userScrollEnabled: Boolean,
    empty: @Composable () -> Unit,
    tile: @Composable (GalleryItem, Modifier) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(CellGap),
        verticalArrangement = Arrangement.spacedBy(CellGap),
        userScrollEnabled = userScrollEnabled,
    ) {
        when {
            loading -> items(columns * 4, key = { "skeleton-$it" }, contentType = { "skeleton" }) {
                Skeleton(Modifier.fillMaxWidth().aspectRatio(1f), shape = RoundedCornerShape(0.dp))
            }
            sections.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
                Box(itemMotion(animate)) { empty() }
            }
            else -> sections.forEach { section ->
                item(key = "section:${section.key}", span = { GridItemSpan(maxLineSpan) }, contentType = "section") {
                    SectionHeader(section.title, itemMotion(animate))
                }
                items(section.items, key = { it.id }, contentType = { "tile" }) { item ->
                    tile(item, itemMotion(animate))
                }
            }
        }
    }
}

/**
 * Filtering and sorting: tiles that stay travel to their new places, new ones fade in and removed
 * ones fade out. Off while a pinch changes the columns, which has its own animation.
 */
private fun LazyGridItemScope.itemMotion(animate: Boolean): Modifier = Modifier.animateItem(
    fadeInSpec = if (animate) ItemFadeIn else null,
    placementSpec = if (animate) ItemPlacement else null,
    fadeOutSpec = if (animate) ItemFadeOut else null,
)

@Composable
private fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        title,
        fontSize = 17.sp,
        fontWeight = FontWeight.SemiBold,
        color = LocalAppPalette.current.textPrimary,
        maxLines = 1,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = AppDimens.PageMargin, end = AppDimens.PageMargin, top = 18.dp, bottom = 8.dp),
    )
}

internal fun deleteNoun(kind: GalleryKind, n: Int): String = when (kind) {
    GalleryKind.Logo -> if (n == 1) "logo" else "logos"
    GalleryKind.Anim -> if (n == 1) "animation" else "animations"
}

internal fun deleteNote(kind: GalleryKind): String = when (kind) {
    GalleryKind.Logo -> "They are removed from your library. The logo on your phone does not change."
    GalleryKind.Anim -> "They are removed from your library. If one is set as the boot animation, the ROM animation plays instead."
}

@Composable
private fun EmptyGallery(kind: GalleryKind, noneActive: Boolean) {
    val palette = LocalAppPalette.current
    Column(Modifier.fillMaxWidth().padding(top = 96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            when {
                noneActive -> "No active animation"
                kind == GalleryKind.Logo -> "No logos here"
                else -> "No animations yet"
            },
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            when {
                noneActive -> "Your phone plays the ROM animation."
                kind == GalleryKind.Logo -> "Tap + to add a splash zip, logo.img, picture or video."
                else -> "Tap + to turn a video, GIF or WebP into a boot animation."
            },
            fontSize = 13.sp,
            color = palette.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GalleryTile(
    item: GalleryItem,
    kind: GalleryKind,
    viewModel: MainViewModel,
    gallery: GalleryState,
    thumbs: ThumbStore,
    selecting: Boolean,
    selected: Boolean,
    /** False in the pinch zoom's second grid: no input, and it is never the viewer's source cell. */
    interactive: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppPalette.current
    val image = rememberThumb(thumbs, item, viewModel)
    val holder = remember { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(kind, item.id) { onDispose { gallery.unregisterCell(kind, item.id, holder[0]) } }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val dim by animateFloatAsState(if (pressed) 0.75f else 1f, tween(if (pressed) 60 else 200), label = "tilePress")

    val cellInput = if (interactive) {
        Modifier
            .onPlaced {
                holder[0] = it
                gallery.registerCell(kind, item.id, it)
            }
            // Read in the layer block: hiding the zoom source never recomposes the grid.
            .graphicsLayer { alpha = if (gallery.isCellHidden(kind, item.id)) 0f else 1f }
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick,
                hapticFeedbackEnabled = false,
            )
            .semantics {
                contentDescription = "${item.title}. ${item.subtitle}"
                this.selected = selected
            }
    } else {
        Modifier
    }

    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .then(cellInput)
            .background(palette.elevated),
    ) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = dim },
            )
        }
        // Boot logos are mostly black: a hairline keeps each cell's edge visible on a dark page.
        Box(Modifier.fillMaxSize().border(AppDimens.Hairline, palette.hairline))
        if (selected) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.28f)))
        if (item.duration != null) {
            Text(
                item.duration,
                style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.7f), blurRadius = 6f)),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
        if (item.isCurrent && !selecting) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .border(0.5.dp, Color.Black.copy(alpha = 0.2f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                DrawCheck(visible = true, color = Color.Black, modifier = Modifier.size(11.dp))
            }
        }
        if (selecting && item.deletable) {
            SelectionCheck(selected, Modifier.align(Alignment.BottomEnd).padding(6.dp))
        }
    }
}

@Composable
private fun SelectionBar(count: Int, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalAppPalette.current
    AppSurface(
        shape = RoundedCornerShape(50),
        modifier = modifier.padding(horizontal = AppDimens.PageMargin).fillMaxWidth().height(52.dp),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (count == 0) "Select items" else "$count selected",
                fontSize = 15.sp,
                color = palette.textSecondary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            Text(
                "Delete ($count)",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (count > 0) palette.destructive else palette.textSecondary,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(enabled = count > 0, role = Role.Button, onClick = onDelete)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}
