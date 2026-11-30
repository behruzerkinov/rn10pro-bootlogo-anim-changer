package dev.sweetlogostudio.app.ui.component.kit

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import kotlin.math.E
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.sqrt
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

// --- Pure maths -------------------------------------------------------------------------------

/** UIScrollView's rubber-band constant. */
const val RUBBER_BAND_COEFFICIENT = 0.55f

/** Critically damped return spring; settles in roughly 0.45 s. */
const val OVERSCROLL_STIFFNESS = 180f

/** A fling into an end never bounces further than this fraction of the viewport. */
const val MAX_BOUNCE_FRACTION = 0.12f

private const val MAX_STRETCH_FRACTION = 0.99f
private const val REST_THRESHOLD_PX = 0.5f
private const val LEFTOVER_EPSILON_PX = 0.01f

/**
 * Visual stretch for a finger that has pulled [pull] px past an end of a viewport [dimension] px long
 * (UIKit's curve): starts at [RUBBER_BAND_COEFFICIENT] of the finger, stiffens, never reaches
 * [dimension]. Odd in [pull].
 */
fun rubberBand(pull: Float, dimension: Float): Float {
    if (dimension <= 0f) return 0f
    val stretch = (1f - 1f / (abs(pull) * RUBBER_BAND_COEFFICIENT / dimension + 1f)) * dimension
    return sign(pull) * stretch
}

/** Inverse of [rubberBand]: the finger pull that shows [stretch], so a caught bounce does not jump. */
fun rubberBandPull(stretch: Float, dimension: Float): Float {
    if (dimension <= 0f) return 0f
    val y = abs(stretch).coerceAtMost(dimension * MAX_STRETCH_FRACTION)
    return sign(stretch) * y * dimension / (RUBBER_BAND_COEFFICIENT * (dimension - y))
}

/** Slope of [rubberBand] at [stretch]: turns finger velocity into on-screen velocity. */
fun rubberBandSlope(stretch: Float, dimension: Float): Float {
    if (dimension <= 0f) return 0f
    val remaining = 1f - (abs(stretch) / dimension).coerceAtMost(1f)
    return RUBBER_BAND_COEFFICIENT * remaining * remaining
}

/** Result of [unwindPull]: the pull that is left and how much of the delta it took. */
data class PullStep(val pull: Float, val consumed: Float)

/**
 * A drag [delta] while stretched by [pull]: moving back towards rest unwinds the stretch first and
 * only the part past rest is left for the list. A delta in the stretch direction is not taken here
 * (the list gets the first chance at it).
 */
fun unwindPull(pull: Float, delta: Float): PullStep {
    if (pull == 0f || delta == 0f || sign(pull) == sign(delta)) return PullStep(pull, 0f)
    val next = pull + delta
    return if (next == 0f || sign(next) != sign(pull)) PullStep(0f, -pull) else PullStep(next, delta)
}

/**
 * Caps a fling's [velocity] so a critically damped spring starting at rest (peak = v / (omega * e))
 * stays within [MAX_BOUNCE_FRACTION] of [dimension].
 */
fun bounceVelocity(velocity: Float, dimension: Float, stiffness: Float = OVERSCROLL_STIFFNESS): Float {
    val limit = (MAX_BOUNCE_FRACTION * dimension.coerceAtLeast(0f) * sqrt(stiffness) * E).toFloat()
    return velocity.coerceIn(-limit, limit)
}

// --- Effect -----------------------------------------------------------------------------------

private class StretchAxis {
    /** On-screen translation; read only in layer blocks. */
    var offset by mutableFloatStateOf(0f)
        private set
    /** Finger distance that produces [offset]; kept in step so a spring can be caught anywhere. */
    private var pull = 0f
    var dimension = 0f
    var job: Job? = null
    var hitEnd = false

    val stretched: Boolean get() = offset != 0f

    fun moveTo(value: Float) {
        offset = value
        pull = rubberBandPull(value, dimension)
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    fun unwind(delta: Float): Float {
        if (delta == 0f) return 0f
        stop()
        val step = unwindPull(pull, delta)
        if (step.consumed != 0f) {
            pull = step.pull
            offset = rubberBand(pull, dimension)
        }
        return step.consumed
    }

    fun stretch(leftover: Float) {
        if (abs(leftover) <= LEFTOVER_EPSILON_PX) return
        stop()
        pull += leftover
        offset = rubberBand(pull, dimension)
    }

    /**
     * Springs back to rest starting at [velocity] px/s, replacing any running spring. With
     * [stopAtRest] it ends where it first reaches rest and returns the speed left over there, so a
     * flick back towards the content carries on as a scroll. A new drag cancels it at any point.
     */
    suspend fun springBack(velocity: Float, stopAtRest: Boolean = false): Float {
        var leftover = 0f
        val start = offset
        coroutineScope {
            job?.cancel()
            job = launch {
                AnimationState(initialValue = start, initialVelocity = velocity).animateTo(
                    targetValue = 0f,
                    animationSpec = spring(
                        dampingRatio = 1f,
                        stiffness = OVERSCROLL_STIFFNESS,
                        visibilityThreshold = REST_THRESHOLD_PX,
                    ),
                ) {
                    if (stopAtRest && value * start <= 0f) {
                        leftover = this.velocity
                        cancelAnimation()
                    } else {
                        moveTo(value)
                    }
                }
                moveTo(0f)
            }
        }
        return leftover
    }
}

/**
 * iOS rubber-band overscroll for any Compose scrollable: resisted stretch while the finger is down,
 * critically damped velocity-carrying return on release, and a bounce when a fling hits an end.
 * Only a layer translation changes per frame.
 */
class IosOverscrollEffect : OverscrollEffect {
    private val x = StretchAxis()
    private val y = StretchAxis()

    // Set while this effect is driving a scroll/fling itself, so [bounceConnection] stays out of it.
    private var drivingScroll = false
    private var drivingFlings = 0
    // Bumped by every new touch, so a release still in flight never springs under a new finger.
    private var touches = 0

    internal val offsetX: Float get() = x.offset

    /** Current vertical stretch in px (positive = pulled down at the top). Read in layer blocks. */
    val offsetY: Float get() = y.offset

    override val isInProgress: Boolean
        get() = abs(x.offset) > REST_THRESHOLD_PX || abs(y.offset) > REST_THRESHOLD_PX

    override val node: DelegatableNode = IosOverscrollNode(this)

    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset,
    ): Offset {
        if (source != NestedScrollSource.UserInput) {
            // Fling frames pass straight through; the list ends the fling when it stops consuming.
            val consumed = drive(delta, performScroll)
            if (abs(delta.x - consumed.x) > REST_THRESHOLD_PX) x.hitEnd = true
            if (abs(delta.y - consumed.y) > REST_THRESHOLD_PX) y.hitEnd = true
            return consumed
        }
        val remaining = delta - Offset(x.unwind(delta.x), y.unwind(delta.y))
        // Nested parents (pager, sheet) get their turn inside performScroll; we only stretch with
        // what nobody wanted.
        val leftover = remaining - drive(remaining, performScroll)
        x.stretch(leftover.x)
        y.stretch(leftover.y)
        return delta
    }

    private fun drive(delta: Offset, performScroll: (Offset) -> Offset): Offset {
        val was = drivingScroll
        drivingScroll = true
        try {
            return performScroll(delta)
        } finally {
            drivingScroll = was
        }
    }

    override suspend fun applyToFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) {
        drivingFlings++
        val touch = touches
        try {
            coroutineScope {
                var flingX = velocity.x
                var flingY = velocity.y
                val returningX = x.offset * velocity.x < 0f
                val returningY = y.offset * velocity.y < 0f
                // A flick back towards the content springs first, then scrolls on with what is left.
                if (returningX) flingX = x.springBack(x.onScreen(velocity.x), stopAtRest = true)
                if (returningY) flingY = y.springBack(y.onScreen(velocity.y), stopAtRest = true)
                if (touch != touches) return@coroutineScope

                x.hitEnd = false
                y.hitEnd = false
                val fling = Velocity(flingX, flingY)
                val remaining = fling - performFling(fling)
                if (touch != touches) return@coroutineScope
                launch { settle(x, remaining.x) }
                launch { settle(y, remaining.y) }
            }
        } finally {
            drivingFlings--
        }
    }

    private fun StretchAxis.onScreen(fingerVelocity: Float): Float =
        fingerVelocity * rubberBandSlope(offset, dimension)

    /** After a fling: return from a stretch, or bounce if the fling ran into an end. */
    private suspend fun settle(axis: StretchAxis, remaining: Float) {
        when {
            axis.stretched -> axis.springBack(bounceVelocity(axis.onScreen(remaining), axis.dimension))
            axis.hitEnd && remaining != 0f -> axis.springBack(bounceVelocity(remaining, axis.dimension))
        }
    }

    internal fun setViewport(width: Int, height: Int) {
        x.dimension = width.toFloat()
        y.dimension = height.toFloat()
    }

    /** A finger landed: freeze a running bounce where it is. */
    internal fun catchBounce() {
        touches++
        x.stop()
        y.stop()
    }

    /** All fingers lifted: never leave a stretch behind, even if no fling follows. */
    internal suspend fun releaseIfIdle() {
        val touch = touches
        // Give the drag's own fling, which carries the velocity, a frame to arrive first.
        withFrameNanos { }
        withFrameNanos { }
        if (touch != touches || drivingFlings > 0) return
        coroutineScope {
            for (axis in listOf(x, y)) {
                if (axis.stretched && axis.job?.isActive != true) launch { axis.springBack(0f) }
            }
        }
    }

    /**
     * Compose skips overscroll for content that cannot scroll at all. This parent connection starts
     * the stretch from the unconsumed drag so short pages still bounce; once stretched, the
     * scrollable routes through the effect itself.
     */
    internal val bounceConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (drivingScroll || source != NestedScrollSource.UserInput) return Offset.Zero
            return Offset(0f, y.unwind(available.y))
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (drivingScroll || source != NestedScrollSource.UserInput) return Offset.Zero
            y.stretch(available.y)
            return Offset(0f, available.y)
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            if (drivingFlings > 0 || !y.stretched) return Velocity.Zero
            settle(y, available.y)
            return Velocity(0f, available.y)
        }
    }
}

/**
 * Keeps vertical rubber-banding alive when the content is too short to scroll. Place it before the
 * scroll modifier (or on the lazy list) that was given the same [effect].
 */
fun Modifier.iosAlwaysBounceVertical(effect: OverscrollEffect?): Modifier =
    if (effect is IosOverscrollEffect) nestedScroll(effect.bounceConnection) else this

/** App-wide factory, provided once by SweetTheme in place of Miuix's own so effects never stack. */
object IosOverscrollFactory : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = IosOverscrollEffect()

    override fun hashCode(): Int = 0x105

    override fun equals(other: Any?): Boolean = other === this
}

private class IosOverscrollNode(private val effect: IosOverscrollEffect) : DelegatingNode(), LayoutModifierNode {
    init {
        // Observes only, consumes nothing.
        delegate(
            SuspendingPointerInputModifierNode {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    effect.catchBounce()
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                    } while (event.changes.any { it.pressed })
                    this@IosOverscrollNode.coroutineScope.launch { effect.releaseIfIdle() }
                }
            },
        )
    }

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        effect.setViewport(placeable.width, placeable.height)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                translationX = effect.offsetX
                translationY = effect.offsetY
            }
        }
    }
}
