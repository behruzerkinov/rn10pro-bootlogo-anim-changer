package dev.sweetlogostudio.app.ui.sound

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.scale
import androidx.core.view.WindowCompat
import dev.sweetlogostudio.app.data.audio.PlaybackState
import dev.sweetlogostudio.app.data.audio.SoundItem
import dev.sweetlogostudio.app.data.audio.formatDuration
import dev.sweetlogostudio.app.ui.component.menu.MorphMenuButton
import dev.sweetlogostudio.app.ui.component.menu.MorphMenuItem
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text

private val Glass = Color.White.copy(alpha = 0.14f)
private val Dim = Color.White.copy(alpha = 0.62f)
private val SlideSpring = spring(
    dampingRatio = 0.9f,
    stiffness = 320f,
    visibilityThreshold = IntOffset.VisibilityThreshold,
)

/**
 * Apple Music's Now Playing: the artwork fills the top and melts into the background, with the
 * title, a thumbless scrubber, bare transport controls and the volume below. Only the actions a boot
 * sound needs: set it as the boot sound (top right), loop, and delete for imported ones.
 * Pull it down, or press back, to close.
 */
@Composable
fun NowPlayingScreen(
    visible: Boolean,
    playbackState: PlaybackState,
    activeSoundId: String?,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onSkip: (Int) -> Unit,
    onToggleLoop: () -> Unit,
    onSetAsBootSound: (SoundItem) -> Unit,
    onDelete: (SoundItem) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // The last track stays on screen while the page slides away after a stop or delete.
    val last = remember { arrayOfNulls<PlaybackState>(1) }
    if (playbackState.currentSound != null) last[0] = playbackState

    AnimatedVisibility(
        visible = visible && playbackState.currentSound != null,
        enter = slideInVertically(SlideSpring) { it },
        exit = slideOutVertically(SlideSpring) { it },
        modifier = modifier,
    ) {
        val state = last[0] ?: return@AnimatedVisibility
        val sound = state.currentSound ?: return@AnimatedVisibility
        BackHandler(enabled = visible) { onDismiss() }
        LightStatusBarIcons()

        val pull = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        val dismiss by rememberUpdatedState(onDismiss)
        val art = rememberArtwork(sound)
        val target = remember(sound.id, art) { ambientColor(sound.id, art) }
        val ambient by animateColorAsState(target, tween(450), label = "ambient")
        val base = lerp(ambient, Color.Black, 0.35f)

        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = pull.value }
                .background(base)
                // Nothing behind the page may be touched through it.
                .pointerInput(Unit) { detectTapGestures { } }
                .pointerInput(Unit) {
                    val tracker = VelocityTracker()
                    detectVerticalDragGestures(
                        onDragStart = { tracker.resetTracking() },
                        onDragEnd = {
                            val velocity = tracker.calculateVelocity().y
                            if (pull.value > size.height * 0.22f || velocity > 1800f) {
                                dismiss()
                            } else {
                                scope.launch { pull.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 400f)) }
                            }
                        },
                        onDragCancel = { scope.launch { pull.animateTo(0f) } },
                    ) { change, amount ->
                        change.consume()
                        tracker.addPosition(change.uptimeMillis, change.position)
                        scope.launch { pull.snapTo((pull.value + amount).coerceAtLeast(0f)) }
                    }
                },
        ) {
            // Artwork: the file's own cover, otherwise the waveform over the ambient colour.
            Box(Modifier.fillMaxWidth().fillMaxHeight(0.66f)) {
                if (art != null) {
                    Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(lerp(ambient, Color.White, 0.12f), ambient))))
                    Waveform(
                        peaks = sound.waveformPeaks,
                        progress = state.progress,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth()
                            .height(150.dp)
                            .padding(horizontal = 36.dp),
                    )
                }
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.12f), 0.4f to Color.Transparent, 1f to base),
                    ),
                )
            }

            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    // The grabber; also the tap and screen-reader way to close.
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .size(width = 72.dp, height = 32.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClickLabel = "Close Now Playing",
                                onClick = onDismiss,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.size(width = 40.dp, height = 5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.45f)))
                    }
                    // The live id: the playing item's own flag goes stale once another sound is applied.
                    val active = sound.id == activeSoundId
                    SavePill(
                        label = if (active) "Boot sound" else "Set boot sound",
                        checked = active,
                        onClick = { if (!active) onSetAsBootSound(sound) },
                        modifier = Modifier.align(Alignment.TopEnd).padding(top = 28.dp),
                    )
                }

                Spacer(Modifier.weight(1f))

                Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(sound.title, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${sound.author} · ${sound.format.label}", fontSize = 17.sp, color = Dim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (!sound.isBuiltIn) {
                            Spacer(Modifier.width(12.dp))
                            MorphMenuButton(
                                items = {
                                    listOf(
                                        MorphMenuItem("Delete sound", Icons.Rounded.DeleteOutline, destructive = true) { onDelete(sound) },
                                    )
                                },
                                contentDescription = "More options",
                                size = 34.dp,
                                fill = Glass,
                                tint = Color.White,
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    var scrub by remember(sound.id) { mutableStateOf<Float?>(null) }
                    GlideSlider(
                        value = state.progress,
                        label = "Playback position",
                        onChangeFinished = onSeek,
                        onDragValue = { scrub = it },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val position = scrub?.let { (it * state.durationMs).toLong() } ?: state.currentPositionMs
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatDuration(position), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Dim)
                        Text("-" + formatDuration((state.durationMs - position).coerceAtLeast(0L)), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Dim)
                    }

                    Spacer(Modifier.height(22.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TransportButton(Icons.Rounded.FastRewind, "Previous sound", 52.dp) { onSkip(-1) }
                        TransportButton(
                            if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            if (state.isPlaying) "Pause" else "Play",
                            64.dp,
                            onTogglePlay,
                        )
                        TransportButton(Icons.Rounded.FastForward, "Next sound", 52.dp) { onSkip(1) }
                    }

                    Spacer(Modifier.height(26.dp))
                    val (volume, setVolume) = rememberMediaVolume()
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Rounded.VolumeDown, contentDescription = null, tint = Dim, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(12.dp))
                        GlideSlider(
                            value = volume,
                            label = "Volume",
                            onChange = setVolume,
                            onChangeFinished = setVolume,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(12.dp))
                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, tint = Dim, modifier = Modifier.size(20.dp))
                    }

                    Spacer(Modifier.height(18.dp))
                    LoopButton(state.isLooping, onToggleLoop, Modifier.align(Alignment.CenterHorizontally))
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
    }
}

@Composable
private fun SavePill(label: String, checked: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.93f else 1f, spring(dampingRatio = 0.6f, stiffness = 500f), label = "savePill")
    Row(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(40.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (checked) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
    }
}

/** A bare transport icon; pressing shows a soft disc behind it and squeezes the icon. */
@Composable
private fun TransportButton(icon: ImageVector, label: String, iconSize: Dp, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.84f else 1f, spring(dampingRatio = 0.55f, stiffness = 550f), label = "transport")
    val disc by animateFloatAsState(if (pressed) 0.14f else 0f, tween(if (pressed) 60 else 260), label = "transportDisc")
    Box(
        Modifier
            .size(80.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = disc))
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(iconSize).graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        )
    }
}

@Composable
private fun LoopButton(looping: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val fill by animateColorAsState(if (looping) Color.White.copy(alpha = 0.85f) else Color.Transparent, tween(200), label = "loopFill")
    Box(
        modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(fill)
            .clickable(role = Role.Switch, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.Repeat,
            contentDescription = if (looping) "Loop on" else "Loop off",
            tint = if (looping) Color.Black.copy(alpha = 0.75f) else Dim,
            modifier = Modifier.size(24.dp),
        )
    }
}

@Composable
private fun Waveform(peaks: List<Float>, progress: Float, modifier: Modifier = Modifier) {
    val bars = peaks.ifEmpty { List(28) { 0.5f } }
    Row(modifier, horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        bars.forEachIndexed { index, peak ->
            val passed = index.toFloat() / bars.size <= progress
            Box(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 1.5.dp)
                    .fillMaxHeight(peak.coerceIn(0.1f, 1f))
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = if (passed) 0.92f else 0.28f)),
            )
        }
    }
}

/** The page's colour: the cover's average, or a muted colour that is always the same for a track. */
private fun ambientColor(id: String, art: ImageBitmap?): Color {
    if (art == null) return Color.hsv(id.hashCode().mod(360).toFloat(), 0.34f, 0.36f)
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(art.asAndroidBitmap().scale(1, 1).getPixel(0, 0), hsv)
    // Dark enough for white text on any cover.
    return Color.hsv(hsv[0], hsv[1].coerceAtMost(0.6f), hsv[2].coerceAtMost(0.36f))
}

/** White status bar icons while the dark page is up; restores the theme's own on leaving. */
@Composable
private fun LightStatusBarIcons() {
    val view = LocalView.current
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val wasLight = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = false
        onDispose { if (wasLight != null) controller.isAppearanceLightStatusBars = wasLight }
    }
}
