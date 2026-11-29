package dev.sweetlogostudio.app.ui.screen.library

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.ui.component.kit.AppSheet
import dev.sweetlogostudio.app.ui.component.kit.AppSurface
import dev.sweetlogostudio.app.ui.component.kit.BackdropHost
import dev.sweetlogostudio.app.ui.component.motion.DrawCheck
import dev.sweetlogostudio.app.ui.component.motion.appearOnce
import dev.sweetlogostudio.app.ui.motion.iosEaseInOut
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LightPalette
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette

/** Logos and boot animations are full-screen portrait assets (1080×2400): tiles are phone-screen cards. */
private const val TILE_ASPECT = 9f / 20f

/**
 * Generic 2-column library grid with iOS Photos-style selection.
 * - Tap opens [onOpen]; long-press enters selection mode (top bar shows "Cancel", tiles show
 *   round checkmarks bottom-right, a glass/blur action bar slides up with "Delete (n)").
 * - "Delete (n)" opens a confirm [AppSheet]; confirming calls [onDelete] with the selected ids.
 * - Non-selectable items (built-in / locked) dim in selection mode and ignore taps.
 */
@Composable
fun <T> LibraryScreen(
    title: String,
    items: List<T>,
    key: (T) -> String,
    selectable: (T) -> Boolean,
    name: (T) -> String,
    subtitle: (T) -> String,
    emptyTitle: String,
    emptyHint: String,
    deleteNoun: (Int) -> String,
    deleteNote: String,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onOpen: (T) -> Unit,
    onDelete: (Set<String>) -> Unit,
    onProtectedTap: (() -> Unit)? = null,
    thumbnail: @Composable BoxScope.(T) -> Unit,
) {
    val palette = LocalAppPalette.current
    var selection by remember { mutableStateOf(SelectionState()) }
    var confirmVisible by remember { mutableStateOf(false) }

    val existingIds = remember(items) { items.mapTo(HashSet(), key) }
    LaunchedEffect(existingIds) { selection = selection.retain(existingIds) }

    BackHandler(enabled = selection.active && !confirmVisible) { selection = selection.exit() }

    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    BackdropHost(
        modifier = Modifier.fillMaxSize().background(palette.page),
        background = {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = AppDimens.PageMargin,
                    end = AppDimens.PageMargin,
                    top = statusTop + 64.dp,
                    bottom = navBottom + 104.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
                verticalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
            ) {
                item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.padding(bottom = 8.dp)) {
                        Text(
                            text = title,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                            color = palette.textPrimary,
                            maxLines = 1,
                        )
                        Text(
                            text = if (selection.active) {
                                if (selection.ids.isEmpty()) "Select items" else "${selection.ids.size} selected"
                            } else {
                                "${items.size} ${if (items.size == 1) "item" else "items"}"
                            },
                            fontSize = 13.sp,
                            color = palette.textSecondary,
                        )
                    }
                }
                if (items.isEmpty()) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            Modifier.fillMaxWidth().padding(top = 96.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(emptyTitle, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                emptyHint,
                                fontSize = 13.sp,
                                color = palette.textSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(horizontal = 32.dp),
                            )
                        }
                    }
                }
                itemsIndexed(items, key = { _, item -> key(item) }) { index, item ->
                    val id = key(item)
                    val canSelect = selectable(item)
                    LibraryTile(
                        name = name(item),
                        subtitle = subtitle(item),
                        selectionActive = selection.active,
                        selected = id in selection.ids,
                        selectable = canSelect,
                        onTap = {
                            if (selection.active) {
                                if (canSelect) selection = selection.toggle(id, true) else onProtectedTap?.invoke()
                            } else {
                                onOpen(item)
                            }
                        },
                        onLongPress = {
                            selection = if (selection.active) selection.toggle(id, canSelect) else selection.enter(id, canSelect)
                        },
                        modifier = Modifier.appearOnce(index),
                        thumbnail = { thumbnail(item) },
                    )
                }
            }
        },
        overlay = {
            // Top bar: back, then Select/Cancel and the round Add button.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = AppDimens.PageMargin, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleIconButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Back", onClick = {
                    if (selection.active) selection = selection.exit() else onBack()
                })
                Spacer(Modifier.weight(1f))
                if (items.isNotEmpty() || selection.active) {
                    Box(Modifier.animateContentSize(iosEaseInOut(220))) {
                        AnimatedContent(
                            targetState = selection.active,
                            transitionSpec = {
                                (fadeIn(iosEaseInOut(200)) + scaleIn(iosEaseInOut(220), initialScale = 0.92f)) togetherWith
                                    (fadeOut(iosEaseInOut(150)) + scaleOut(iosEaseInOut(150), targetScale = 0.92f))
                            },
                            label = "select-cancel",
                        ) { active ->
                            PillTextButton(
                                text = if (active) "Cancel" else "Select",
                                onClick = { selection = if (active) selection.exit() else selection.copy(active = true) },
                            )
                        }
                    }
                }
                AnimatedVisibility(
                    visible = !selection.active,
                    enter = fadeIn(iosEaseInOut(200)) + scaleIn(iosEaseInOut(220), initialScale = 0.7f),
                    exit = fadeOut(iosEaseInOut(150)) + scaleOut(iosEaseInOut(160), targetScale = 0.7f),
                ) {
                    Row {
                        Spacer(Modifier.width(8.dp))
                        CircleIconButton(Icons.Rounded.Add, "Add", onClick = onAdd)
                    }
                }
            }

            // Bottom selection action bar (glass/blur over the grid, per surface setting).
            AnimatedVisibility(
                visible = selection.active,
                enter = slideInVertically(tween(260)) { it } + fadeIn(tween(200)),
                exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(180)),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                val count = selection.ids.size
                AppSurface(
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = AppDimens.PageMargin, vertical = 12.dp)
                        .fillMaxWidth()
                        .height(56.dp),
                ) {
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (count == 0) "Select items" else "$count selected",
                            fontSize = 15.sp,
                            color = palette.textSecondary,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                        )
                        Text(
                            text = "Delete ($count)",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (count > 0) palette.destructive else palette.textSecondary,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable(enabled = count > 0, role = Role.Button) { confirmVisible = true }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }

            DeleteConfirmSheet(
                visible = confirmVisible,
                count = selection.ids.size,
                noun = deleteNoun,
                note = deleteNote,
                onConfirm = {
                    val ids = selection.ids
                    confirmVisible = false
                    selection = selection.exit()
                    if (ids.isNotEmpty()) onDelete(ids)
                },
                onDismiss = { confirmVisible = false },
            )
        },
    )
}

/**
 * Destructive confirm sheet for the selection bar. Self-contained so it can move to the shared
 * root sheet host (above the dock) at merge.
 */
@Composable
internal fun DeleteConfirmSheet(
    visible: Boolean,
    count: Int,
    noun: (Int) -> String,
    note: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = LocalAppPalette.current
    AppSheet(visible = visible, onDismiss = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.PageMargin)
                .padding(top = 8.dp, bottom = 16.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(AppDimens.CardGap),
        ) {
            Text(
                text = "Delete $count ${noun(count)}?",
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
            )
            Text(note, fontSize = 13.sp, color = palette.textSecondary)
            Spacer(Modifier.height(4.dp))
            SecondaryPillButton(text = "Delete $count ${noun(count)}", textColor = palette.destructive, onClick = onConfirm)
            SecondaryPillButton(text = "Cancel", onClick = onDismiss)
        }
    }
}

@Composable
private fun LibraryTile(
    name: String,
    subtitle: String,
    selectionActive: Boolean,
    selected: Boolean,
    selectable: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    thumbnail: @Composable BoxScope.() -> Unit,
) {
    val palette = LocalAppPalette.current
    val shape = RoundedCornerShape(AppDimens.CardRadius)
    var pressed by remember { mutableStateOf(false) }
    val latestTap by rememberUpdatedState(onTap)
    val latestLong by rememberUpdatedState(onLongPress)
    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.97f
            selected -> 0.95f
            else -> 1f
        },
        animationSpec = tween(160),
        label = "tileScale",
    )
    val dimmed = selectionActive && !selectable
    Column(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (dimmed) 0.45f else if (pressed) 0.9f else 1f
            }
            .clip(shape)
            .background(palette.card, shape)
            .border(AppDimens.Hairline, palette.hairline, shape)
            .semantics(mergeDescendants = true) {
                contentDescription = name
                this.selected = selected
                onClick { latestTap(); true }
                onLongClick { latestLong(); true }
            }
            // No haptics: plain tap/long-press detection instead of combinedClickable.
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { latestTap() },
                    onLongPress = { latestLong() },
                )
            },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(TILE_ASPECT)
                .background(palette.elevated),
        ) {
            thumbnail()
            if (selectionActive && selectable) {
                SelectionCheck(selected, Modifier.align(Alignment.BottomEnd).padding(8.dp))
            }
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = name,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Round 24 dp checkmark: white ring over content; ink fill with a drawn check when selected. */
@Composable
private fun SelectionCheck(selected: Boolean, modifier: Modifier = Modifier) {
    val palette = LocalAppPalette.current
    val ring = LightPalette.page // always white over user content, like iOS Photos
    Box(
        modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (selected) palette.ink else LightPalette.ink.copy(alpha = 0.18f), CircleShape)
            .border(1.5.dp, ring, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        DrawCheck(visible = selected, color = palette.onInk, modifier = Modifier.size(14.dp))
    }
}

// ------------------------------------------------------------------ shared page parts

/** 40 dp round icon button (glass/blur/solid per surface setting). Press: scale 0.97 + dim. */
@Composable
internal fun CircleIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    val palette = LocalAppPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    AppSurface(
        shape = CircleShape,
        modifier = Modifier
            .size(AppDimens.IconButton)
            .graphicsLayer {
                val s = if (pressed) 0.97f else 1f
                scaleX = s
                scaleY = s
                alpha = if (pressed) 0.85f else 1f
            }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
    ) {
        Icon(icon, contentDescription = contentDescription, tint = palette.textPrimary, modifier = Modifier.align(Alignment.Center))
    }
}

/** 40 dp pill text button for top bars ("Select" / "Cancel"). */
@Composable
internal fun PillTextButton(text: String, onClick: () -> Unit) {
    val palette = LocalAppPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    AppSurface(
        shape = RoundedCornerShape(50),
        modifier = Modifier
            .height(AppDimens.IconButton)
            .graphicsLayer { alpha = if (pressed) 0.85f else 1f }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
    ) {
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            maxLines = 1,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 16.dp),
        )
    }
}

/** Full-width 52 dp ink pill. */
@Composable
internal fun PrimaryPillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val palette = LocalAppPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        modifier
            .fillMaxWidth()
            .height(AppDimens.PrimaryButtonHeight)
            .graphicsLayer {
                val s = if (pressed) 0.97f else 1f
                scaleX = s
                scaleY = s
                alpha = if (!enabled) 0.4f else if (pressed) 0.85f else 1f
            }
            .clip(RoundedCornerShape(50))
            .background(palette.ink)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = palette.onInk, maxLines = 1)
    }
}

/** Full-width 52 dp card pill with hairline. */
@Composable
internal fun SecondaryPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    textColor: androidx.compose.ui.graphics.Color? = null,
) {
    val palette = LocalAppPalette.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .fillMaxWidth()
            .height(AppDimens.PrimaryButtonHeight)
            .graphicsLayer {
                val s = if (pressed) 0.97f else 1f
                scaleX = s
                scaleY = s
            }
            .clip(shape)
            .background(if (pressed) palette.elevated else palette.card, shape)
            .border(AppDimens.Hairline, palette.hairline, shape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = textColor ?: palette.textPrimary, maxLines = 1)
    }
}

/** Centre-cropped bitmap filling its parent (placeholder colour shows until it loads). */
@Composable
internal fun BoxScope.BitmapFill(bitmap: Bitmap?, contentScale: ContentScale = ContentScale.Crop) {
    val image = remember(bitmap) { bitmap?.asImageBitmap() }
    if (image != null) {
        Image(bitmap = image, contentDescription = null, contentScale = contentScale, modifier = Modifier.matchParentSize())
    }
}

/** 9:20 phone-screen frame for previews: 22 dp radius, hairline, elevated placeholder. */
@Composable
internal fun PreviewFrame(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val palette = LocalAppPalette.current
    val shape = RoundedCornerShape(AppDimens.CardRadius)
    Box(
        modifier
            .aspectRatio(9f / 20f)
            .clip(shape)
            .background(palette.elevated, shape)
            .border(AppDimens.Hairline, palette.hairline, shape),
        content = content,
    )
}

/** Detail top bar: round back button left, centred 17 sp title. */
@Composable
internal fun PageTopBar(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val palette = LocalAppPalette.current
    Box(
        modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = AppDimens.PageMargin, vertical = 8.dp),
    ) {
        Box(Modifier.align(Alignment.CenterStart)) {
            CircleIconButton(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Back", onClick = onBack)
        }
        Text(
            text = title,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 56.dp),
        )
    }
}
