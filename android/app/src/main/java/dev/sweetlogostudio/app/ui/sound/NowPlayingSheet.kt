package dev.sweetlogostudio.app.ui.sound

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sweetlogostudio.app.data.audio.PlaybackState
import dev.sweetlogostudio.app.data.audio.SoundItem
import dev.sweetlogostudio.app.ui.component.kit.AppSheet
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text

/**
 * Full iOS / Apple Music-style Now Playing sheet.
 * Features large artwork with dynamic sound visualizer waves, interactive scrubber,
 * 5s jump controls, loop toggle, and "Set as Boot Sound" primary action.
 */
@Composable
fun NowPlayingSheet(
    visible: Boolean,
    playbackState: PlaybackState,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onJump: (Int) -> Unit,
    onToggleLoop: () -> Unit,
    onSetAsBootSound: (SoundItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val sound = playbackState.currentSound

    AppSheet(
        visible = visible && sound != null,
        onDismiss = onDismiss,
    ) {
        if (sound == null) return@AppSheet
        val palette = LocalAppPalette.current

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppDimens.PageMargin, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top Bar with Dismiss and Apply action
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onDismiss,
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "Close",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                    )
                }

                // Quick Apply / Save pill button at top right (matching Reference 3)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (sound.isActive) palette.card else palette.ink)
                        .border(
                            width = AppDimens.Hairline,
                            color = if (sound.isActive) palette.hairline else Color.Transparent,
                            shape = RoundedCornerShape(50),
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSetAsBootSound(sound) },
                        )
                        .padding(horizontal = 16.dp, vertical = 7.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (sound.isActive) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(14.dp))
                            Text("Active Sound", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                        } else {
                            Text("Set Boot Sound", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.onInk)
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Large Sound Showcase Card / Visualizer Canvas
            val cardShape = RoundedCornerShape(24.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.25f)
                    .clip(cardShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                palette.card,
                                palette.ink.copy(alpha = 0.06f),
                            )
                        )
                    )
                    .border(AppDimens.Hairline, palette.hairline, cardShape),
                contentAlignment = Alignment.Center,
            ) {
                // Audio Waveform Visualization
                SoundWaveformVisualizer(
                    peaks = sound.waveformPeaks,
                    progress = playbackState.progress,
                    isPlaying = playbackState.isPlaying,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .padding(horizontal = 24.dp),
                )
            }

            Spacer(Modifier.height(20.dp))

            // Title & Subtitle Info
            Text(
                text = sound.title,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = palette.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "${sound.author} • ${sound.format.label} • ${sound.sizeFormatted}",
                fontSize = 13.sp,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(20.dp))

            // Interactive Audio Scrubber (Elapsed / Scrubber / Remaining)
            InteractiveAudioScrubber(
                progress = playbackState.progress,
                positionFormatted = playbackState.positionFormatted,
                remainingFormatted = playbackState.remainingFormatted,
                onSeek = onSeek,
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(20.dp))

            // Playback Controls Row (Jump -5s, Center Play/Pause, Jump +5s, Loop)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Loop toggle
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onToggleLoop,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Repeat,
                        contentDescription = "Loop",
                        tint = if (playbackState.isLooping) palette.accent else palette.textSecondary,
                        modifier = Modifier.size(22.dp),
                    )
                }

                // Jump -5s
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onJump(-5) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FastRewind,
                        contentDescription = "Replay 5s",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(26.dp),
                    )
                }

                // Primary Large Play / Pause button with spring micro-interaction
                val playInteraction = remember { MutableInteractionSource() }
                val isPlayPressed by playInteraction.collectIsPressedAsState()
                val playButtonScale by animateFloatAsState(
                    targetValue = if (isPlayPressed) 0.92f else 1f,
                    animationSpec = spring(stiffness = 500f, dampingRatio = 0.65f),
                    label = "playBtnScale",
                )

                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .graphicsLayer {
                            scaleX = playButtonScale
                            scaleY = playButtonScale
                        }
                        .clip(CircleShape)
                        .background(palette.ink)
                        .clickable(
                            interactionSource = playInteraction,
                            indication = null,
                            onClick = onTogglePlay,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                        tint = palette.onInk,
                        modifier = Modifier.size(32.dp),
                    )
                }

                // Jump +5s
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onJump(5) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FastForward,
                        contentDescription = "Forward 5s",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(26.dp),
                    )
                }

                // Graphic Eq / Volume indicator
                Box(
                    modifier = Modifier.size(42.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * Interactive scrubber bar matching iOS native design.
 */
@Composable
private fun InteractiveAudioScrubber(
    progress: Float,
    positionFormatted: String,
    remainingFormatted: String,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppPalette.current
    var isDragging by remember { mutableStateOf(false) }
    var dragProgress by remember { mutableFloatStateOf(0f) }

    val activeProgress = if (isDragging) dragProgress else progress

    Column(modifier = modifier) {
        // Track & Thumb Container
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            dragProgress = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        },
                        onDragEnd = {
                            isDragging = false
                            onSeek(dragProgress)
                        },
                        onDragCancel = {
                            isDragging = false
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            dragProgress = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                        }
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            // Background track line
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(palette.hairline),
            )

            // Progress active line
            Box(
                modifier = Modifier
                    .fillMaxWidth(activeProgress.coerceIn(0f, 1f))
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(palette.ink),
            )

            // Circular thumb
            Box(
                modifier = Modifier
                    .fillMaxWidth(activeProgress.coerceIn(0f, 1f)),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isDragging) 18.dp else 12.dp)
                        .clip(CircleShape)
                        .background(palette.ink)
                        .border(1.5.dp, palette.card, CircleShape),
                )
            }
        }

        // Time labels
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = positionFormatted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textSecondary,
            )
            Text(
                text = remainingFormatted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textSecondary,
            )
        }
    }
}

/**
 * Animated audio waveform visualizer bars.
 */
@Composable
private fun SoundWaveformVisualizer(
    peaks: List<Float>,
    progress: Float,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalAppPalette.current
    val bars = if (peaks.isNotEmpty()) peaks else List(28) { 0.5f }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        bars.forEachIndexed { index, peak ->
            val barProgress = index.toFloat() / bars.size.toFloat()
            val isPassed = barProgress <= progress
            val barHeightFraction = peak.coerceIn(0.12f, 1f)

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 1.5.dp)
                    .fillMaxHeight(barHeightFraction)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (isPassed) palette.accent else palette.hairline),
            )
        }
    }
}
