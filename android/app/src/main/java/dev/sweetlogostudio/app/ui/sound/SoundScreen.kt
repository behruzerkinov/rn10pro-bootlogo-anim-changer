package dev.sweetlogostudio.app.ui.sound

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import dev.sweetlogostudio.app.ui.component.kit.AppChipsTopBar
import dev.sweetlogostudio.app.ui.component.kit.BackdropHost
import dev.sweetlogostudio.app.ui.component.kit.FilterChips
import dev.sweetlogostudio.app.ui.component.kit.FilterOption
import dev.sweetlogostudio.app.ui.component.menu.MorphMenuButton
import dev.sweetlogostudio.app.ui.component.menu.MorphMenuItem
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
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.data.audio.PlaybackState
import dev.sweetlogostudio.app.data.audio.SoundFilter
import dev.sweetlogostudio.app.data.audio.filterBy
import dev.sweetlogostudio.app.data.audio.SoundFormat
import dev.sweetlogostudio.app.data.audio.SoundItem
import dev.sweetlogostudio.app.data.audio.SoundSort
import dev.sweetlogostudio.app.ui.component.kit.AppHeaderTokens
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
    onTurnOffBootSound: () -> Unit = {},
    onDeleteSound: (SoundItem) -> Unit,
    onImportAudio: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppPalette.current
    var currentFilter by remember { mutableStateOf(SoundFilter.All) }
    var currentSort by remember { mutableStateOf(SoundSort.Newest) }

    // Filter sounds based on selection
    val filteredSounds = remember(sounds, currentFilter, activeSoundId) {
        sounds.filterBy(currentFilter)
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

    BackdropHost(
        modifier = modifier.fillMaxSize().background(palette.page),
        background = {
        LazyColumn(
            state = listState,
            // The page colour must be inside the recorded layer, or the header's blur has holes.
            modifier = Modifier.fillMaxSize().background(palette.page),
            contentPadding = PaddingValues(
                start = AppDimens.PageMargin,
                end = AppDimens.PageMargin,
                top = contentPadding.calculateTopPadding(),
                bottom = contentPadding.calculateBottomPadding() + 40.dp,
            ),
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

            item(key = "sound_list_header") {
                Text(
                    text = "${currentFilter.label} (${sortedSounds.size}) · ${currentSort.label}",
                    fontSize = 13.sp,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(top = 18.dp, bottom = 6.dp),
                )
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
                        isActive = sound.id == activeSound?.id,
                        playbackState = playbackState,
                        onTogglePlay = { onTogglePlay(sound) },
                        onOpen = { onSelectSoundForNowPlaying(sound) },
                        onSetAsBootSound = { onSetAsBootSound(sound) },
                        onTurnOffBootSound = onTurnOffBootSound,
                        onDelete = { onDeleteSound(sound) },
                    )
                }
            }
        }

        },
        overlay = {
            AppChipsTopBar(
                chips = {
                    FilterChips(
                        options = SoundFilter.entries.map { FilterOption(it, it.label) },
                        selected = currentFilter,
                        onSelect = { currentFilter = it },
                        contentPadding = PaddingValues(start = AppDimens.PageMargin),
                    )
                },
                trailing = {
                    MorphMenuButton(
                        items = {
                            SoundSort.entries.map { order ->
                                MorphMenuItem(order.label, checked = currentSort == order) { currentSort = order }
                            }
                        },
                        contentDescription = "Sort sounds",
                    )
                },
                showHairline = isScrolled,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        },
    )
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
            .background(palette.card)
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
                        .background(palette.tint),
                )
                Text(
                    text = "Active boot sound",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.tint,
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
 * An Apple Music search row: square artwork, title, a grey line, and a bare "..." that stretches into
 * its menu. A tap plays or pauses; an inset hairline separates rows.
 */
@Composable
private fun SoundRowItem(
    sound: SoundItem,
    isActive: Boolean,
    playbackState: PlaybackState,
    onTogglePlay: () -> Unit,
    onOpen: () -> Unit,
    onSetAsBootSound: () -> Unit,
    onTurnOffBootSound: () -> Unit,
    onDelete: () -> Unit,
) {
    val palette = LocalAppPalette.current
    val isCurrent = playbackState.currentSound?.id == sound.id
    val isThisPlaying = playbackState.isPlaying && isCurrent
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(if (pressed) palette.card else Color.Transparent)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClickLabel = if (isThisPlaying) "Pause" else "Play",
                    onClick = onTogglePlay,
                )
                .padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)).background(palette.card),
                contentAlignment = Alignment.Center,
            ) {
                if (isThisPlaying) {
                    AnimatedEqualizerBars(color = palette.tint, modifier = Modifier.size(22.dp))
                } else {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(24.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sound.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isCurrent) palette.tint else palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = (if (isActive) "Boot sound · " else "") + "${sound.author} · ${sound.format.label} · ${sound.durationFormatted}",
                    fontSize = 13.sp,
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            MorphMenuButton(
                items = {
                    buildList {
                        add(MorphMenuItem("Now Playing", Icons.Rounded.PlayArrow, onClick = onOpen))
                        add(
                            MorphMenuItem(
                                if (isActive) "Re-apply boot sound" else "Set as boot sound",
                                Icons.Rounded.VolumeUp,
                                onClick = onSetAsBootSound,
                            ),
                        )
                        if (isActive) {
                            add(MorphMenuItem("Turn off boot sound", Icons.Rounded.VolumeUp, onClick = onTurnOffBootSound))
                        }
                        if (!sound.isBuiltIn) {
                            add(MorphMenuItem("Delete sound", Icons.Rounded.DeleteOutline, destructive = true, startsSection = true, onClick = onDelete))
                        }
                    }
                },
                contentDescription = "Options for ${sound.title}",
                surface = false,
                tint = palette.textPrimary,
            )
        }
        Box(Modifier.fillMaxWidth().padding(start = 64.dp).height(AppDimens.Hairline).background(palette.hairline))
    }
}
