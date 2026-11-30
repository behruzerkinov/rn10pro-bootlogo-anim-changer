package dev.sweetlogostudio.app.ui.sound

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.graphics.scale
import androidx.core.view.WindowCompat
import dev.sweetlogostudio.app.data.audio.PlaybackState
import dev.sweetlogostudio.app.data.audio.SoundItem
import dev.sweetlogostudio.app.ui.component.dockBottomGap
import dev.sweetlogostudio.app.ui.component.DockHeight
import dev.sweetlogostudio.app.ui.component.kit.LocalBlurBackdrop
import dev.sweetlogostudio.app.ui.component.kit.appSurface
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.theme.LocalSurfaceMode
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon

/** Corner radius of the sheet while it travels. */
private val SheetCorner = 38.dp
private val CoverCorner = 8.dp

/** Where the thumbnail sits inside the capsule. */
internal val MiniArtStart = 18.dp
internal val MiniArtSize = 34.dp

/** Share of the page the cover fills when open. */
private const val COVER_HEIGHT = 0.66f

private const val PROGRESS_THRESHOLD = 0.0006f

/** Settles without bouncing past the screen edge. */
private val SettleSpring = spring(dampingRatio = 0.92f, stiffness = 320f, visibilityThreshold = PROGRESS_THRESHOLD)

/** The one number the whole player is placed from, driven by a finger or a spring, never both. */
@Stable
private class PlayerSheetState(private val scope: CoroutineScope, startOpen: Boolean) {
    var progress by mutableFloatStateOf(if (startOpen) 1f else 0f)
        private set
    var dismiss by mutableFloatStateOf(0f)
        private set

    /** Where the sheet is resting or heading. */
    var target = startOpen
        private set
    var settling by mutableStateOf(false)
        private set
    var dragging = false
        private set
    private var canDismiss = false

    /** The end this drag set out from; null when it caught the sheet on its way. */
    var startedOpen: Boolean? = null
        private set
    private var job: Job? = null

    /** A finger takes over, catching the sheet wherever it is. */
    fun dragStarted() {
        startedOpen = if (settling) null else target
        job?.cancel()
        settling = false
        dragging = true
        canDismiss = !target && progress <= 0.001f
    }

    fun dragBy(dy: Float, travel: Float) {
        val next = dragSheet(SheetPosition(progress, dismiss), dy, travel, canDismiss)
        progress = next.progress
        dismiss = next.dismiss
    }

    fun dragEnded() {
        dragging = false
    }

    /** [velocity] is the finger's, pixels per second, down positive. */
    fun settle(open: Boolean, velocity: Float = 0f, travel: Float = 1f) {
        job?.cancel()
        target = open
        settling = true
        job = scope.launch {
            coroutineScope {
                if (dismiss > 0f) {
                    launch { animate(dismiss, 0f, animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f)) { v, _ -> dismiss = v } }
                }
                Animatable(progress, PROGRESS_THRESHOLD)
                    .animateTo(if (open) 1f else 0f, SettleSpring, -velocity / travel.coerceAtLeast(1f)) { progress = value }
            }
            progress = if (open) 1f else 0f
            settling = false
        }
    }
}

/**
 * Apple Music's player: a capsule above the dock that grows, under the finger or on a tap, into Now
 * Playing, its cover rising from the thumbnail to fill the top. Drag up to open, drag down to close
 * it again from anywhere on the way; swiping the resting capsule down stops the sound.
 *
 * Everything that changes during the movement is read in layout and layer blocks, so a drag moves
 * the sheet without recomposing it.
 */
@Composable
fun PlayerSheet(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    /** The capsule is shown only over the tabs; the open page covers anything. */
    miniAllowed: Boolean,
    playbackState: PlaybackState,
    activeSoundId: String?,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onSkip: (Int) -> Unit,
    onToggleLoop: () -> Unit,
    onSetAsBootSound: (SoundItem) -> Unit,
    onDelete: (SoundItem) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val sheet = remember { PlayerSheetState(scope, expanded) }
    LaunchedEffect(expanded) {
        if (expanded != sheet.target && !sheet.dragging) sheet.settle(expanded)
    }

    // The last track stays on the sheet while it leaves after a stop or delete.
    val last = remember { arrayOfNulls<PlaybackState>(1) }
    if (playbackState.currentSound != null) last[0] = playbackState

    val inUse by remember { derivedStateOf { sheet.progress > 0.001f } }
    BackHandler(enabled = expanded && playbackState.currentSound != null) { onExpandedChange(false) }

    AnimatedVisibility(
        visible = playbackState.currentSound != null && (miniAllowed || expanded || inUse),
        enter = fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 12 },
        exit = fadeOut(tween(180)) + slideOutVertically(tween(220)) { it / 12 },
        modifier = modifier,
    ) {
        val state = last[0] ?: return@AnimatedVisibility
        val sound = state.currentSound ?: return@AnimatedVisibility
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = LocalDensity.current
            val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val fullWidth = constraints.maxWidth.toFloat()
            val fullHeight = constraints.maxHeight.toFloat()
            val mini: Rect
            val miniArt: Rect
            with(density) {
                val side = AppDimens.DockMargin.toPx()
                val bottom = fullHeight - (dockBottomGap(navBottom) + DockHeight + MiniPlayerGap).toPx()
                mini = Rect(side, bottom - MiniPlayerHeight.toPx(), fullWidth - side, bottom)
                val left = mini.left + MiniArtStart.toPx()
                val top = mini.top + (mini.height - MiniArtSize.toPx()) / 2f
                miniArt = Rect(left, top, left + MiniArtSize.toPx(), top + MiniArtSize.toPx())
            }
            val fullArt = Rect(0f, 0f, fullWidth, fullHeight * COVER_HEIGHT)
            val travel = mini.top

            val art = rememberArtwork(sound)
            val ambientTarget = remember(sound.id, art) { ambientColor(sound.id, art) }
            val ambient by animateColorAsState(ambientTarget, tween(450), label = "ambient")
            val base = lerp(ambient, Color.Black, 0.35f)

            SheetBody(
                sheet = sheet,
                mini = mini,
                miniArt = miniArt,
                fullArt = fullArt,
                fullWidth = fullWidth,
                fullHeight = fullHeight,
                travel = travel,
                density = density,
                state = state,
                sound = sound,
                art = art,
                ambient = ambient,
                base = base,
                activeSoundId = activeSoundId,
                onExpandedChange = onExpandedChange,
                onTogglePlay = onTogglePlay,
                onSeek = onSeek,
                onSkip = onSkip,
                onToggleLoop = onToggleLoop,
                onSetAsBootSound = onSetAsBootSound,
                onDelete = onDelete,
                onClose = onClose,
            )
        }
    }
}

@Composable
private fun SheetBody(
    sheet: PlayerSheetState,
    mini: Rect,
    miniArt: Rect,
    fullArt: Rect,
    fullWidth: Float,
    fullHeight: Float,
    travel: Float,
    density: Density,
    state: PlaybackState,
    sound: SoundItem,
    art: ImageBitmap?,
    ambient: Color,
    base: Color,
    activeSoundId: String?,
    onExpandedChange: (Boolean) -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onSkip: (Int) -> Unit,
    onToggleLoop: () -> Unit,
    onSetAsBootSound: (SoundItem) -> Unit,
    onDelete: (SoundItem) -> Unit,
    onClose: () -> Unit,
) {
    val palette = LocalAppPalette.current
    val mode = LocalSurfaceMode.current
    val backdrop = LocalBlurBackdrop.current
    val close by rememberUpdatedState(onClose)
    val change by rememberUpdatedState(onExpandedChange)

    // Each of these flips at most twice during a whole drag.
    val collapsed by remember { derivedStateOf { sheet.progress <= 0.001f } }
    var touched by remember { mutableStateOf(false) }
    // The page is laid out as soon as a finger lands, so the first dragged frame has nothing to build.
    val showPage by remember { derivedStateOf { touched || sheet.progress > 0.001f } }
    val showCapsule by remember { derivedStateOf { sheet.progress < 0.24f } }
    val showGlass by remember { derivedStateOf { sheet.progress < 0.34f } }
    val showWaveform by remember { derivedStateOf { sheet.progress > 0.45f } }
    val showThumbMark by remember { derivedStateOf { sheet.progress < 0.5f } }
    val darkPage by remember { derivedStateOf { sheet.progress > 0.6f } }
    if (darkPage) LightStatusBarIcons()

    fun bounds(): Rect = sheetRect(sheet.progress, mini, fullWidth, fullHeight)
    val shape = remember(mini, fullHeight, density) {
        object : Shape {
            override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
                val radius = sheetCorner(size.height, mini.height, fullHeight, with(density) { SheetCorner.toPx() })
                return RoundedCornerShape(radius.coerceAtLeast(0f)).createOutline(size, layoutDirection, density)
            }
        }
    }

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = spring(stiffness = 500f, dampingRatio = 0.72f),
        label = "miniPlayerScale",
    )
    val dragState = rememberDraggableState { sheet.dragBy(it, travel) }

    Box(
        Modifier
            .layout { measurable, _ ->
                val rect = bounds()
                val width = rect.width.roundToInt()
                val height = rect.height.roundToInt()
                val placeable = measurable.measure(Constraints.fixed(width, height))
                layout(width, height) { placeable.place(IntOffset(rect.left.roundToInt(), rect.top.roundToInt())) }
            }
            .graphicsLayer {
                val press = if (sheet.progress <= 0.001f) pressScale else 1f
                scaleX = press
                scaleY = press
                translationY = sheet.dismiss
                alpha = 1f - (sheet.dismiss / mini.height).coerceIn(0f, 1f) * 0.6f
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    touched = true
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                    } while (event.changes.any { it.pressed })
                    touched = false
                }
            }
            .draggable(
                state = dragState,
                orientation = Orientation.Vertical,
                // A finger on a moving sheet holds it at once, without first having to travel.
                startDragImmediately = sheet.settling,
                onDragStarted = { sheet.dragStarted() },
                onDragStopped = { velocity ->
                    sheet.dragEnded()
                    if (sheet.dismiss > mini.height * 0.4f) {
                        close()
                    } else {
                        val open = settlesOpen(sheet.progress, velocity, sheet.startedOpen)
                        sheet.settle(open, velocity, travel)
                        change(open)
                    }
                },
            )
            .then(
                if (collapsed) {
                    Modifier
                        .semantics {
                            customActions = listOf(
                                CustomAccessibilityAction("Close player") {
                                    close()
                                    true
                                },
                            )
                        }
                        .clickable(interactionSource = interaction, indication = null) { change(true) }
                } else {
                    // Nothing behind the sheet may be touched through it.
                    Modifier.pointerInput(Unit) { detectTapGestures { } }
                },
            )
            .then(
                if (showGlass) {
                    Modifier.appSurface(shape, mode, palette, backdrop, palette.card)
                } else {
                    Modifier
                },
            )
            .graphicsLayer {
                // A new Shape object each time makes the layer rebuild its outline.
                this.shape = shape
                clip = true
            },
    ) {
        Box(Modifier.fillMaxSize().drawBehind { drawRect(base, alpha = ramp(sheet.progress, 0f, 0.3f)) })

        // The cover: one picture from the thumbnail to the top of the page.
        Box(
            Modifier
                .layout { measurable, incoming ->
                    val sheetAt = bounds()
                    val cover = coverRect(sheet.progress, miniArt, fullArt, sheetAt)
                    val width = cover.width.roundToInt()
                    val height = cover.height.roundToInt()
                    val placeable = measurable.measure(Constraints.fixed(width, height))
                    layout(incoming.maxWidth, incoming.maxHeight) {
                        placeable.place(
                            IntOffset((cover.left - sheetAt.left).roundToInt(), (cover.top - sheetAt.top).roundToInt()),
                        )
                    }
                }
                .graphicsLayer {
                    this.shape = RoundedCornerShape(CoverCorner.toPx() * (1f - sheet.progress.coerceIn(0f, 1f)))
                    clip = true
                },
            contentAlignment = Alignment.Center,
        ) {
            if (art != null) {
                Image(art, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                val fill = Brush.verticalGradient(listOf(lerp(ambient, Color.White, 0.12f), ambient))
                Box(Modifier.fillMaxSize().drawBehind { drawRect(fill, alpha = ramp(sheet.progress, 0f, 0.3f)) })
                if (showThumbMark) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = 1f - ramp(sheet.progress, 0.12f, 0.45f) }
                            .background(palette.elevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.isPlaying) {
                            AnimatedEqualizerBars(color = palette.tint, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(19.dp))
                        }
                    }
                }
                if (showWaveform) {
                    Waveform(
                        peaks = sound.waveformPeaks,
                        progress = state.progress,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .padding(horizontal = 36.dp)
                            .graphicsLayer { fade(ramp(sheet.progress, 0.55f, 0.95f)) },
                    )
                }
            }
            // The picture melts into the page's colour at the bottom.
            val melt = Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.12f), 0.4f to Color.Transparent, 1f to base)
            Box(Modifier.fillMaxSize().drawBehind { drawRect(melt, alpha = ramp(sheet.progress, 0.2f, 0.85f)) })
        }

        if (showPage) {
            // Laid out at full size once; it rides the sheet's top edge and fades in on the way.
            Box(
                Modifier
                    .layout { measurable, incoming ->
                        val placeable = measurable.measure(Constraints.fixed(fullWidth.roundToInt(), fullHeight.roundToInt()))
                        layout(incoming.maxWidth, incoming.maxHeight) {
                            placeable.place(IntOffset(-bounds().left.roundToInt(), 0))
                        }
                    }
                    .graphicsLayer { fade(ramp(sheet.progress, 0.4f, 0.9f)) },
            ) {
                // At rest on the capsule the page is only prepared, never placed where it could be touched.
                Box(
                    Modifier.layout { measurable, incoming ->
                        val placeable = measurable.measure(incoming)
                        layout(placeable.width, placeable.height) {
                            if (sheet.progress > 0.001f) placeable.place(0, 0)
                        }
                    },
                ) {
                    NowPlayingContent(
                        state = state,
                        sound = sound,
                        activeSoundId = activeSoundId,
                        onTogglePlay = onTogglePlay,
                        onSeek = onSeek,
                        onSkip = onSkip,
                        onToggleLoop = onToggleLoop,
                        onSetAsBootSound = onSetAsBootSound,
                        onDelete = onDelete,
                        onDismiss = { change(false) },
                    )
                }
            }
        }

        if (showCapsule) {
            MiniPlayerRow(
                state = state,
                sound = sound,
                onTogglePlay = onTogglePlay,
                onNext = { onSkip(1) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(MiniPlayerHeight)
                    .graphicsLayer { fade(1f - ramp(sheet.progress, 0f, 0.2f)) },
            )
        }
    }
}

/**
 * Fades a layer by fading each thing it draws, instead of drawing it all off screen first and
 * blending that: the off-screen pass costs a screenful of work every frame of a drag.
 */
private fun GraphicsLayerScope.fade(opacity: Float) {
    alpha = opacity
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

/** 0 up to [from], 1 from [to], smooth between. */
private fun ramp(value: Float, from: Float, to: Float): Float {
    val t = ((value - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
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
