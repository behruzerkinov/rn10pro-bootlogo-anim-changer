package dev.sweetlogostudio.app.ui.gallery

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.sweetlogostudio.app.ui.theme.AppDimens
import dev.sweetlogostudio.app.ui.theme.LocalAppPalette
import dev.sweetlogostudio.app.ui.viewmodel.MainViewModel
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

internal val FilmstripHeight = 48.dp
private val ThumbWidth = 28.dp
private val ThumbGap = 2.dp
private val CurrentExtraWidth = 8.dp
private val CurrentExtraMargin = 6.dp
private val ThumbRadius = 4.dp

private const val POSITION_THRESHOLD = 0.002f
private const val EXPANSION_THRESHOLD = 0.002f
private const val SNAP_STIFFNESS = 260f
private val SnapSpring = spring(dampingRatio = 1f, stiffness = SNAP_STIFFNESS, visibilityThreshold = POSITION_THRESHOLD)
private val TapSpring = spring(dampingRatio = 1f, stiffness = 320f, visibilityThreshold = POSITION_THRESHOLD)
private val CollapseSpring = spring(dampingRatio = 1f, stiffness = 600f, visibilityThreshold = EXPANSION_THRESHOLD)
private val ExpandSpring = spring(dampingRatio = 1f, stiffness = 340f, visibilityThreshold = EXPANSION_THRESHOLD)

/** Items from the rest point at which a glide hands over to the snap spring and the strip opens up. */
private const val HANDOFF_DISTANCE = 0.2f
private const val DECAY_VELOCITY_THRESHOLD = 0.05f

/** Items per second; the second one bounds the bounce off an end. */
private const val MAX_FLING = 140f
private const val MAX_BOUNCE_VELOCITY = 14f

/** Thumbnails decoded to each side of the centre, and how far it may move before re-ordering. */
private const val PRELOAD_RADIUS = 14
private const val PRELOAD_DRIFT = 3

/** What the strip needs from the viewer it scrubs. */
internal interface FilmstripHost {
    val count: Int

    /** The main pager as a strip position (page plus offset fraction). */
    val pagerPosition: Float

    /** A scrub takes over, with [index] centred. */
    fun onBegin(index: Int)

    /** Another item crossed the centre (or was tapped). */
    fun onSelect(index: Int)

    /** The strip came to rest on [index]: move the pager there. */
    fun onCommit(index: Int)
}

/**
 * The scrubber's motion. It has two modes, which is what keeps strip and pager from feeding back
 * into each other: while [active] the strip owns the position and the pager is not touched until
 * [FilmstripHost.onCommit]; otherwise the strip only reads the pager.
 */
@Stable
internal class FilmstripState(private val scope: CoroutineScope, private val host: FilmstripHost) {
    /** A scrub or tap is in progress, from the first movement until the strip rests. */
    var active by mutableStateOf(false)
        private set

    /** A finger is on the strip: the main picture takes no drags meanwhile. */
    var fingerDown by mutableStateOf(false)
        private set

    private var position by mutableFloatStateOf(0f)

    /** The centred item during a scrub. */
    private var index = -1

    /** 0 = uniform thumbs (moving), 1 = room around the current one (resting). */
    val expansion = Animatable(1f, EXPANSION_THRESHOLD)

    private var raw = 0f
    private var motion: Job? = null

    /** The position to draw. Changes every frame: read it in layout, draw or flows only. */
    fun shownPosition(): Float = if (active) position else host.pagerPosition

    /** A finger landed. Returns true when it caught a scrub that was still moving. */
    fun press(): Boolean {
        fingerDown = true
        motion?.cancel()
        return active
    }

    fun dragStart() {
        begin()
        motion?.cancel()
        raw = unrubberBand(position, host.count)
        expandTo(0f)
    }

    /** [delta] in items; positive moves towards the end of the list. */
    fun dragBy(delta: Float) {
        if (!active) return
        raw += delta
        move(rubberBand(raw, host.count))
    }

    /** The finger lifted with [velocity] items per second: glide and snap. */
    fun release(velocity: Float) {
        fingerDown = false
        if (!active) return
        motion?.cancel()
        motion = scope.launch { glide(velocity.coerceIn(-MAX_FLING, MAX_FLING)) }
    }

    /** Centres [target]; the main picture changes to it at once, not through the ones between. */
    fun tap(target: Int) {
        fingerDown = false
        if (target !in 0 until host.count) return
        if (!active && abs(target - host.pagerPosition) < 0.01f) return
        begin()
        motion?.cancel()
        select(target)
        expandTo(1f)
        motion = scope.launch {
            animate(position, target.toFloat(), animationSpec = TapSpring) { value, _ -> position = value }
            commit()
        }
    }

    /** The main picture was touched while the strip was still coasting: rest where it is now. */
    fun interrupt() {
        if (!fingerDown) finish()
    }

    /** Ends a scrub at once on the centred item. */
    fun finish() {
        if (!active) return
        motion?.cancel()
        expandTo(1f)
        commit()
    }

    /** The list changed under the strip: forget the scrub without moving the pager. */
    fun cancel() {
        motion?.cancel()
        active = false
        fingerDown = false
        expandTo(1f)
    }

    private fun begin() {
        if (active) return
        position = host.pagerPosition
        index = centredIndex(position, -1, host.count)
        active = true
        host.onBegin(index)
    }

    private fun move(to: Float) {
        position = to
        select(centredIndex(to, index, host.count))
    }

    private fun select(next: Int) {
        if (next == index) return
        index = next
        host.onSelect(next)
    }

    private fun commit() {
        if (!active) return
        position = index.toFloat()
        host.onCommit(index)
        active = false
    }

    private fun expandTo(target: Float) {
        scope.launch { expansion.animateTo(target, if (target > 0.5f) ExpandSpring else CollapseSpring) }
    }

    private suspend fun glide(velocity: Float) {
        val plan = flingPlan(position, velocity, host.count)
        val target = plan.target.toFloat()
        var speed = velocity
        val tau = plan.decayTau
        if (tau != null) {
            // Compose's exponential decay has time constant 1 / (4.2 * friction multiplier).
            val decay = exponentialDecay<Float>(1f / (4.2f * tau), DECAY_VELOCITY_THRESHOLD)
            AnimationState(initialValue = position, initialVelocity = velocity).animateDecay(decay) {
                move(value)
                speed = this.velocity
                if (abs(target - value) < HANDOFF_DISTANCE) cancelAnimation()
            }
        }
        expandTo(1f)
        animate(
            initialValue = position,
            targetValue = target,
            initialVelocity = snapVelocity(speed, target - position, sqrt(SNAP_STIFFNESS), MAX_BOUNCE_VELOCITY),
            animationSpec = SnapSpring,
        ) { value, _ -> move(value) }
        select(plan.target)
        commit()
    }
}

/**
 * iOS Photos scrubber strip. It follows the pager while resting, and dragging it moves it 1:1 with
 * a fling and a magnetic snap. Self-contained, so the viewer chrome can place it anywhere. All of
 * it is one draw node: scrolling never recomposes or relayouts.
 */
@Composable
internal fun Filmstrip(
    state: FilmstripState,
    items: List<GalleryItem>,
    thumbs: ThumbStore,
    viewModel: MainViewModel,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    if (items.size < 2) {
        Spacer(modifier.height(FilmstripHeight))
        return
    }
    val palette = LocalAppPalette.current
    val density = LocalDensity.current
    val metrics = remember(density) {
        with(density) {
            FilmstripMetrics(ThumbWidth.toPx(), ThumbGap.toPx(), CurrentExtraWidth.toPx(), CurrentExtraMargin.toPx())
        }
    }
    val latestItems by rememberUpdatedState(items)
    val centre by remember(state) {
        derivedStateOf { state.shownPosition().roundToInt().coerceIn(0, (latestItems.size - 1).coerceAtLeast(0)) }
    }

    // Decode around the centre ahead of time, so the main picture has something to change to.
    LaunchedEffect(state, items) {
        snapshotFlow { centre }.distinctUntilChanged().conflate().collect { from ->
            for (i in preloadOrder(from, items.size, PRELOAD_RADIUS)) {
                if (abs(centre - from) > PRELOAD_DRIFT) break
                thumbs.load(items[i], viewModel)
            }
        }
    }

    val path = remember { Path() }
    val description = items.getOrNull(centre)?.title.orEmpty()
    Box(
        modifier
            .fillMaxWidth()
            .height(FilmstripHeight)
            .then(
                if (enabled) {
                    // A scrub that starts at a screen edge belongs to the strip, not to system back.
                    Modifier.systemGestureExclusion().filmstripGestures(state, metrics) { latestItems.size }
                } else {
                    Modifier
                },
            )
            .semantics {
                contentDescription = "Filmstrip. $description, ${centre + 1} of ${items.size}"
                customActions = listOf(
                    CustomAccessibilityAction("Next") {
                        state.tap(centre + 1)
                        true
                    },
                    CustomAccessibilityAction("Previous") {
                        state.tap(centre - 1)
                        true
                    },
                )
            }
            .clipToBounds()
            .drawBehind {
                val position = state.shownPosition()
                val expansion = state.expansion.value
                val half = size.width / 2f
                val radius = CornerRadius(ThumbRadius.toPx())
                val hairline = AppDimens.Hairline.toPx()
                for (i in visibleThumbs(position, half, metrics, items.size)) {
                    val width = thumbWidth(i, position, expansion, metrics)
                    val left = half + thumbOffset(i, position, expansion, metrics) - width / 2f
                    if (left > size.width || left + width < 0f) continue
                    val image = thumbs.mini(items[i].stamp)
                    // Translating keeps sub-pixel positions, so slow scrubs do not shimmer.
                    translate(left = left) {
                        val box = Size(width, size.height)
                        path.rewind()
                        path.addRoundRect(RoundRect(0f, 0f, box.width, box.height, radius))
                        clipPath(path) {
                            drawRect(palette.elevated, size = box)
                            if (image != null) {
                                val crop = cropSource(image.width, image.height, box.width, box.height)
                                drawImage(
                                    image = image,
                                    srcOffset = IntOffset(crop[0], crop[1]),
                                    srcSize = IntSize(crop[2], crop[3]),
                                    dstSize = IntSize(box.width.roundToInt(), box.height.roundToInt()),
                                )
                            }
                        }
                        // Boot logos are mostly black: a hairline keeps each edge visible.
                        drawRoundRect(
                            color = palette.hairline,
                            topLeft = Offset(hairline / 2f, hairline / 2f),
                            size = Size(box.width - hairline, box.height - hairline),
                            cornerRadius = radius,
                            style = Stroke(hairline),
                        )
                    }
                }
            },
    )
}

/**
 * One finger: a tap centres a thumb, a horizontal drag scrubs, and touching a coasting strip stops
 * it. The strip lies above the pager, so none of this reaches the viewer's dismiss gestures.
 */
private fun Modifier.filmstripGestures(
    state: FilmstripState,
    metrics: FilmstripMetrics,
    count: () -> Int,
): Modifier = pointerInput(state, metrics) {
    val tracker = VelocityTracker()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        down.consume()
        val caught = state.press()
        tracker.resetTracking()
        tracker.addPointerInputChange(down)
        var released = false
        try {
            var pastSlop = 0f
            val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                change.consume()
                pastSlop = over
            }
            if (start != null) {
                tracker.addPointerInputChange(start)
                state.dragStart()
                state.dragBy(-pastSlop / metrics.pitch)
                val lifted = horizontalDrag(start.id) { change ->
                    tracker.addPointerInputChange(change)
                    state.dragBy(-change.positionChange().x / metrics.pitch)
                    change.consume()
                }
                released = true
                state.release(if (lifted) -tracker.calculateVelocity().x / metrics.pitch else 0f)
            } else {
                val up = currentEvent.changes.firstOrNull { it.id == down.id }
                val tapped = up != null && !up.pressed &&
                    (up.position - down.position).getDistance() <= viewConfiguration.touchSlop
                val hit = if (tapped && !caught) {
                    thumbAt(down.position.x - size.width / 2f, state.shownPosition(), state.expansion.value, metrics, count())
                } else {
                    null
                }
                released = true
                if (hit != null) state.tap(hit) else state.release(0f)
            }
        } finally {
            // The strip left the screen mid-gesture.
            if (!released) state.release(0f)
        }
    }
}
