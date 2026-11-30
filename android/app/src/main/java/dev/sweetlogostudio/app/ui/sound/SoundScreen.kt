package dev.sweetlogostudio.app.ui.sound

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.data.audio.PlaybackState
import dev.sweetlogostudio.app.data.audio.SoundFilter
import dev.sweetlogostudio.app.data.audio.SoundFormat
import dev.sweetlogostudio.app.data.audio.SoundItem
import dev.sweetlogostudio.app.data.audio.SoundSort
import dev.sweetlogostudio.app.ui.component.kit.AppHeaderTokens
import dev.sweetlogostudio.app.ui.component.kit.AppSheet
import dev.sweetlogostudio.app.ui.component.kit.AppUnifiedTopBar
import dev.sweetlogostudio.app.ui.gallery.FilterDropdownMenu
import dev.sweetlogostudio.app.ui.gallery.FilterOption
import dev.sweetlogostudio.app.ui.screen.library.CircleIconButton
import dev.sweetlogostudio.app.ui.screen.library.PillTextButton
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text

/**
 * Dedicated Sound Library screen matching Apple Music / iOS native standards.
 * Supports browsing, sorting, playback, custom audio import, and boot sound management.
 */
@Composable
fun SoundScreen(
    sounds: List<SoundItem>,
    activeSoundId: String?,
    playbackState: PlaybackState,
    contentPadding: PaddingValues,
    onTogglePlay: (SoundItem) -> Unit,
    onSelectSoundForNowPlaying: (SoundItem) -> Unit,
    onSetAsBootSound: (SoundItem) -> Unit,
    onDeleteSound: (SoundItem) -> Unit,
    onImportAudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppPalette.current
    var currentFilter by remember { mutableStateOf(SoundFilter.All) }
    var currentSort by remember { mutableStateOf(SoundSort.Newest) }
    var sortRotationTarget by remember { mutableFloatStateOf(0f) }

    val sortRotation by animateFloatAsState(
        targetValue = sortRotationTarget,
        animationSpec = spring(stiffness = 380f, dampingRatio = 0.72f),
        label = "soundSortRotation",
    )

    fun toggleSort() {
        sortRotationTarget += 180f
        currentSort = when (currentSort) {
            SoundSort.Newest -> SoundSort.Title
            SoundSort.Title -> SoundSort.Duration
            SoundSort.Duration -> SoundSort.Newest
        }
    }

    // Filter sounds based on selection
    val filteredSounds = remember(sounds, currentFilter, activeSoundId) {
        when (currentFilter) {
            SoundFilter.All -> sounds
            SoundFilter.BuiltIn -> sounds.filter { it.isBuiltIn }
            SoundFilter.Mine -> sounds.filter { !it.isBuiltIn }
            SoundFilter.Active -> sounds.filter { it.isActive }
        }
    }

    // Sort sounds
    val sortedSounds = remember(filteredSounds, currentSort) {
        when (currentSort) {
            SoundSort.Newest -> filteredSounds.sortedByDescending { it.createdAt }
            SoundSort.Title -> filteredSounds.sortedBy { it.title.lowercase() }
            SoundSort.Duration -> filteredSounds.sortedByDescending { it.durationMs }
        }
    }

    val activeSound = remember(sounds, activeSoundId) {
        sounds.firstOrNull { it.id == activeSoundId } ?: sounds.firstOrNull { it.isActive }
    }

    val listState = rememberLazyListState()
    val isScrolled by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 20 }
    }

    var selectedForOptions by remember { mutableStateOf<SoundItem?>(null) }

    Box(modifier = modifier.fillMaxSize().background(palette.page)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = AppDimens.PageMargin,
                end = AppDimens.PageMargin,
                top = contentPadding.calculateTopPadding(),
                bottom = contentPadding.calculateBottomPadding() + 40.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Hero Spotlight: Active Boot Sound Card
            if (activeSound != null && (currentFilter == SoundFilter.All || currentFilter == SoundFilter.Active)) {
                item(key = "hero_active_sound") {
                    ActiveSoundHeroCard(
                        sound = activeSound,
                        playbackState = playbackState,
                        onTogglePlay = { onTogglePlay(activeSound) },
                        onOpen = { onSelectSoundForNowPlaying(activeSound) },
                    )
                }
            }

            // Sounds List Header
            item(key = "sound_list_header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${currentFilter.label} (${sortedSounds.size})",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary,
                    )
                    Text(
                        text = currentSort.label,
                        fontSize = 12.sp,
                        color = palette.textSecondary,
                    )
                }
            }

            // Empty state
            if (sortedSounds.isEmpty()) {
                item(key = "empty_sounds") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(48.dp))
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = if (currentFilter == SoundFilter.Mine) "No custom sounds yet" else "No sounds found",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textPrimary,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Import your own MP3, WAV, M4A or OGG tracks",
                                fontSize = 13.sp,
                                color = palette.textSecondary,
                            )
                            if (currentFilter == SoundFilter.Mine) {
                                Spacer(Modifier.height(16.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(palette.ink)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = onImportAudio,
                                        )
                                        .padding(horizontal = 20.dp, vertical = 10.dp),
                                ) {
                                    Text("Import Audio", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.onInk)
                                }
                            }
                        }
                    }
                }
            } else {
                items(sortedSounds, key = { it.id }) { sound ->
                    SoundRowItem(
                        sound = sound,
                        playbackState = playbackState,
                        onTogglePlay = { onTogglePlay(sound) },
                        onOpen = { onSelectSoundForNowPlaying(sound) },
                        onOptions = { selectedForOptions = sound },
                    )
                }
            }
        }

        // Unified Top Bar with Filter Dropdown and Sort
        AppUnifiedTopBar(
            leading = {
                CircleIconButton(
                    icon = Icons.Rounded.SwapVert,
                    contentDescription = "Sort sounds",
                    iconModifier = Modifier.graphicsLayer { rotationZ = sortRotation },
                    onClick = ::toggleSort,
                )
            },
            title = {
                FilterDropdownMenu(
                    currentValue = currentFilter,
                    options = listOf(
                        FilterOption(SoundFilter.All, "All Sounds"),
                        FilterOption(SoundFilter.BuiltIn, "Built-in"),
                        FilterOption(SoundFilter.Mine, "Mine"),
                        FilterOption(SoundFilter.Active, "Active"),
                    ),
                    onSelect = { currentFilter = it },
                )
            },
            trailing = {
                PillTextButton(text = "+ Import", onClick = onImportAudio)
            },
            showHairline = isScrolled,
            modifier = Modifier.align(Alignment.TopCenter),
        )

        // Options bottom sheet for selected sound
        selectedForOptions?.let { sound ->
            SoundOptionsSheet(
                sound = sound,
                onDismiss = { selectedForOptions = null },
                onSetAsBootSound = {
                    onSetAsBootSound(sound)
                    selectedForOptions = null
                },
                onDelete = {
                    onDeleteSound(sound)
                    selectedForOptions = null
                },
            )
        }
    }
}

/**
 * Top Spotlight Card highlighting the current active boot audio.
 */
@Composable
private fun ActiveSoundHeroCard(
    sound: SoundItem,
    playbackState: PlaybackState,
    onTogglePlay: () -> Unit,
    onOpen: () -> Unit,
) {
    val palette = LocalAppPalette.current
    val shape = RoundedCornerShape(24.dp)
    val isThisPlaying = playbackState.isPlaying && playbackState.currentSound?.id == sound.id

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(
                        palette.card,
                        palette.ink.copy(alpha = 0.05f),
                    )
                )
            )
            .border(AppDimens.Hairline, palette.hairline, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onOpen,
            )
            .padding(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(palette.accent),
                )
                Text(
                    text = "ACTIVE BOOT SOUND",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    color = palette.accent,
                )
            }

            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(palette.ink)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onTogglePlay,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isThisPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isThisPlaying) "Pause" else "Play",
                    tint = palette.onInk,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = sound.title,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = "${sound.author} • ${sound.format.label} • ${sound.durationFormatted}",
            fontSize = 13.sp,
            color = palette.textSecondary,
        )
    }
}

/**
 * Standard sound row item with artwork icon, details, inline playback, and options.
 */
@Composable
private fun SoundRowItem(
    sound: SoundItem,
    playbackState: PlaybackState,
    onTogglePlay: () -> Unit,
    onOpen: () -> Unit,
    onOptions: () -> Unit,
) {
    val palette = LocalAppPalette.current
    val isThisPlaying = playbackState.isPlaying && playbackState.currentSound?.id == sound.id
    val shape = RoundedCornerShape(16.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.card)
            .border(AppDimens.Hairline, palette.hairline, shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onOpen,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Thumbnail with audio icon or playing equalizer
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (isThisPlaying) palette.accent else palette.ink),
            contentAlignment = Alignment.Center,
        ) {
            if (isThisPlaying) {
                AnimatedEqualizerBars(color = Color.White, modifier = Modifier.size(22.dp))
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = palette.onInk,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        // Title and info
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = sound.title,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (sound.isActive) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(palette.accent.copy(alpha = 0.15f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text("Active", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = palette.accent)
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${sound.author} • ${sound.format.label} • ${sound.durationFormatted}",
                fontSize = 12.sp,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Quick play/pause inline button
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(palette.ink.copy(alpha = 0.08f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onTogglePlay,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (isThisPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isThisPlaying) "Pause" else "Play",
                tint = palette.textPrimary,
                modifier = Modifier.size(19.dp),
            )
        }

        // Options 3-dot button
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onOptions,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Options",
                tint = palette.textSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Options bottom sheet for setting boot sound or deleting custom sound.
 */
@Composable
private fun SoundOptionsSheet(
    sound: SoundItem,
    onDismiss: () -> Unit,
    onSetAsBootSound: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalAppPalette.current

    AppSheet(
        visible = true,
        onDismiss = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.PageMargin, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = sound.title,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
            )
            Text(
                text = "${sound.format.label} • ${sound.durationFormatted} • ${sound.sizeFormatted}",
                fontSize = 13.sp,
                color = palette.textSecondary,
            )

            Spacer(Modifier.height(18.dp))

            // Option 1: Set as boot sound
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(50))
                    .background(palette.ink)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onSetAsBootSound,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (sound.isActive) "Re-apply Boot Sound" else "Set as Boot Sound",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.onInk,
                )
            }

            // Option 2: Delete (if custom)
            if (!sound.isBuiltIn) {
                Spacer(Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(50))
                        .border(AppDimens.Hairline, palette.destructive.copy(alpha = 0.4f), RoundedCornerShape(50))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDelete,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Delete Custom Sound",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.destructive,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(50))
                    .border(AppDimens.Hairline, palette.hairline, RoundedCornerShape(50))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Cancel",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = palette.textPrimary,
                )
            }
        }
    }
}
