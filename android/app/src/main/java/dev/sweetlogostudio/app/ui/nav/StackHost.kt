package dev.sweetlogostudio.app.ui.nav

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.dp
import dev.sweetlogostudio.app.ui.motion.DecelerateEasing
import dev.sweetlogostudio.app.ui.motion.PLUS_COLLAPSE_MS
import dev.sweetlogostudio.app.ui.motion.PLUS_EXPAND_MS
import dev.sweetlogostudio.app.ui.motion.plusCircleAlpha
import dev.sweetlogostudio.app.ui.motion.plusPageAlpha
import dev.sweetlogostudio.app.ui.motion.plusPageScale
import dev.sweetlogostudio.app.ui.motion.swipeBackShouldComplete
import dev.sweetlogostudio.app.ui.motion.swipeBackUnderlayOffsetFraction
import dev.sweetlogostudio.app.ui.motion.tabExitOffsetFraction
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** How a stack page enters and leaves. */
enum class StackTransition { Slide, PlusMorph }

/** Library pages pushed from the "+" (bottom of the stack) morph; everything else slides. */
fun transitionFor(stack: List<Route>, index: Int): StackTransition {
    val route = stack.getOrNull(index) ?: return StackTransition.Slide
    val isLibrary = route == Route.LogoLibrary || route == Route.AnimLibrary
    return if (index == 0 && isLibrary) StackTransition.PlusMorph else StackTransition.Slide
}

/** Relationship between the rendered stack and a new target stack. */
enum class StackChange { Same, Push, Pop, Replace }

fun classifyStackChange(shown: List<Route>, target: List<Route>): StackChange = when {
    shown == target -> StackChange.Same
    target.size == shown.size + 1 && target.subList(0, shown.size) == shown -> StackChange.Push
    target.size < shown.size && shown.subList(0, target.size) == target -> StackChange.Pop
    else -> StackChange.Replace
}

/** Pages ignore input while an animation runs or the drawn stack has not caught up with nav. */
fun stackInputBlocked(animating: Boolean, shown: List<Route>, navStack: List<Route>): Boolean =
    animating || shown != navStack

/** Share of a back gesture that turns into morph collapse; the rest is completed on release. */
const val MORPH_GESTURE_K = 0.8f

/**
 * Dismiss progress (0 = page fully shown, 1 = page gone) for a back gesture that started at
 * [start] and has travelled [fraction] (0..1). Morph pages map it with [MORPH_GESTURE_K], i.e.
 * morph t = 1 − progress·k when the gesture starts on a settled page.
 */
fun gestureDismissProgress(start: Float, fraction: Float, transition: StackTransition): Float {
    val k = if (transition == StackTransition.PlusMorph) MORPH_GESTURE_K else 1f
    return (start + fraction.coerceIn(0f, 1f) * k).coerceIn(0f, 1f)
}

private const val SLIDE_MS = 350
private const val UNDERLAY_DIM = 0.12f

// ---- Plus container transform (the single implementation of the "+" morph) ----

/** Monochrome iOS colours from design/ios-design-system.md (no Material tints). Accent = links only. */
@Immutable
data class StackNeutrals(
    val background: Color,
    val card: Color,
    val hairline: Color,
    val elevated: Color,
    val text: Color,
    val secondaryText: Color,
    val accent: Color,
)

private val DarkNeutrals = StackNeutrals(
    background = Color(0xFF000000), card = Color(0xFF1C1C1E), hairline = Color(0xFF38383A), elevated = Color(0xFF2C2C2E),
    text = Color(0xFFFFFFFF), secondaryText = Color(0xFF8E8E93), accent = Color(0xFF0A84FF),
)
private val LightNeutrals = StackNeutrals(
    background = Color(0xFFFFFFFF), card = Color(0xFFF2F2F7), hairline = Color(0xFFC6C6C8), elevated = Color(0xFFE5E5EA),
    text = Color(0xFF000000), secondaryText = Color(0xFF8E8E93), accent = Color(0xFF007AFF),
)

/** Picks the dark or light neutral set from the current theme background. */
@Composable
fun stackNeutrals(): StackNeutrals =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) DarkNeutrals else LightNeutrals

/** How far the tab page / dock has exited (0..1); follows the tab exit curve, done by t = 160/350. */
fun plusBarOffsetFraction(t: Float): Float = tabExitOffsetFraction(t) / tabExitOffsetFraction(1f)

/** Opacity of the exiting tab page: fades out together with its slide. */
fun plusTabAlpha(t: Float): Float = 1f - plusBarOffsetFraction(t)

/**
 * Normalised position (0 = at the + button, 1 = at screen centre / full size) shared by
 * the circle and the page; it is the progress of the page scale curve, so both move together.
 */
internal fun plusTravel(t: Float): Float = (plusPageScale(t) - plusPageScale(0f)) / (1f - plusPageScale(0f))

private val CircleEndDiameter = 200.dp
private val CircleFallbackDiameter = 56.dp
private val PageMaxCorner = 28.dp
private val HairlineWidth = 0.5.dp

/** Never fully transparent while expanding, so the page is rendered (and warmed up) before it shows. */
private const val MIN_DRAW_ALPHA = 0.004f

/** Tab content transform for morph progress [t]. */
internal fun GraphicsLayerScope.applyPlusTab(t: Float) {
    translationX = tabExitOffsetFraction(t) * size.width
    alpha = plusTabAlpha(t)
}

/** Expanding page transform: drawn at the circle's centre, scaled by plusPageScale, faded by plusPageAlpha. */
internal fun GraphicsLayerScope.applyPlusPage(t: Float, buttonBounds: Rect) {
    val travel = plusTravel(t)
    val start = startCenter(buttonBounds, size.width, size.height)
    val cx = start.x + (size.width / 2f - start.x) * travel
    val cy = start.y + (size.height / 2f - start.y) * travel
    val s = plusPageScale(t)
    scaleX = s
    scaleY = s
    translationX = cx - size.width / 2f
    translationY = cy - size.height / 2f
    alpha = max(plusPageAlpha(t), MIN_DRAW_ALPHA)
    val corner = PageMaxCorner.toPx() * (1f - travel) / s
    if (corner > 0.5f) {
        shape = RoundedCornerShape(corner)
        clip = true
    }
}

private fun startCenter(bounds: Rect, w: Float, h: Float): Offset =
    if (bounds.isEmpty) Offset(w / 2f, h * 0.9f) else bounds.center

/** The button-coloured circle that grows from the + toward screen centre while fading out. */
@Composable
internal fun PlusMorphCircle(
    t: () -> Float,
    buttonBounds: () -> Rect,
    color: Color,
    glyphColor: Color,
    hairlineColor: Color,
) {
    Canvas(Modifier.fillMaxSize()) {
        val v = t()
        val a = plusCircleAlpha(v)
        if (a <= 0f) return@Canvas
        val bounds = buttonBounds()
        val travel = plusTravel(v)
        val startD = if (bounds.isEmpty) CircleFallbackDiameter.toPx() else bounds.minDimension
        val d = startD + (CircleEndDiameter.toPx() - startD) * travel
        val start = startCenter(bounds, size.width, size.height)
        val c = Offset(
            start.x + (size.width / 2f - start.x) * travel,
            start.y + (size.height / 2f - start.y) * travel
        )
        drawCircle(color = color, radius = d / 2f, center = c, alpha = a)
        drawCircle(color = hairlineColor, radius = d / 2f, center = c, alpha = a, style = Stroke(HairlineWidth.toPx()))
        val arm = d * 0.18f
        val stroke = d * 0.035f
        drawLine(glyphColor, Offset(c.x - arm, c.y), Offset(c.x + arm, c.y), stroke, StrokeCap.Round, alpha = a)
        drawLine(glyphColor, Offset(c.x, c.y - arm), Offset(c.x, c.y + arm), stroke, StrokeCap.Round, alpha = a)
    }
}

// ---- Stack controller ----

@Stable
internal class StackHostController(initial: List<Route>, private val scope: CoroutineScope) {
    var shown by mutableStateOf(initial)
        private set

    /** Dismiss progress of the top page: 0 = settled, 1 = off-screen / collapsed into the +. */
    var progress by mutableFloatStateOf(0f)
        private set

    private var job: Job? = null
    private var gestureStart = 0f
    private var gestureActive = false

    private val topTransition: StackTransition
        get() = transitionFor(shown, shown.lastIndex)

    /** True while a push/pop/morph/settle animation job is running. */
    var animating by mutableStateOf(false)
        private set

    private fun run(block: suspend CoroutineScope.() -> Unit) {
        job?.cancel()
        animating = true
        val launched = scope.launch(block = block)
        job = launched
        launched.invokeOnCompletion { if (job === launched) animating = false }
    }

    fun onStackChanged(target: List<Route>) {
        gestureActive = false
        when (classifyStackChange(shown, target)) {
            StackChange.Same -> run { animateTo(0f) }
            StackChange.Push -> {
                job?.cancel()
                shown = target
                progress = 1f
                run {
                    // Let the new page compose and draw once (hidden) before the clock starts,
                    // so a slow first composition cannot eat the start of the animation.
                    withFrameNanos { }
                    animateTo(0f)
                }
            }
            // One page at a time: the top leaves, then the next one, so only two pages are ever drawn.
            StackChange.Pop -> run {
                while (shown.size > target.size) {
                    animateTo(1f)
                    shown = shown.dropLast(1)
                    progress = 0f
                }
            }
            StackChange.Replace -> {
                job?.cancel()
                shown = target
                progress = 0f
            }
        }
    }

    private suspend fun animateTo(target: Float) {
        val from = progress
        if (from == target) return
        val dist = abs(target - from)
        val spec = if (topTransition == StackTransition.PlusMorph) {
            val total = if (target < from) PLUS_EXPAND_MS else PLUS_COLLAPSE_MS
            tween<Float>(max(1, (total * dist).roundToInt()), easing = LinearEasing)
        } else {
            tween(max(1, (SLIDE_MS * dist).roundToInt()), easing = DecelerateEasing)
        }
        animate(from, target, animationSpec = spec) { v, _ -> progress = v }
    }

    fun beginGesture() {
        job?.cancel()
        gestureStart = progress
        gestureActive = true
    }

    fun updateGesture(fraction: Float) {
        if (!gestureActive) return
        progress = gestureDismissProgress(gestureStart, fraction, topTransition)
    }

    /**
     * Gesture released without committing. If nav moved on meanwhile (e.g. the gesture interrupted a
     * running pop), reconcile with [navStack] instead of sliding a page back in that nav no longer has.
     */
    fun cancelGesture(navStack: List<Route>) {
        if (!gestureActive) return
        gestureActive = false
        if (navStack != shown) onStackChanged(navStack) else run { animateTo(0f) }
    }

    /** The pop itself is animated by [onStackChanged] from the current progress. */
    fun commitGesture(onPop: () -> Unit) {
        gestureActive = false
        onPop()
    }
}

/**
 * Own screen stack: draws [root] (tabs) plus the pushed pages of [nav]. Library pages pushed
 * from the "+" use the plus container transform; other pages use the iOS horizontal slide.
 * Back = drag right anywhere on the page (horizontally scrolling children consume first),
 * system predictive back, or a plain back press — all drive the same dismiss progress.
 *
 * [bar] is drawn above [root] (below pages) and gets the dock offset (0 in place, 1 off-screen).
 * [plusButtonBounds] is the + button rect in this host's coordinates (Rect.Zero = bottom centre).
 */
@Composable
fun StackHost(
    nav: NavState,
    onPop: () -> Unit,
    modifier: Modifier = Modifier,
    plusButtonBounds: () -> Rect = { Rect.Zero },
    plusCircleColor: Color = stackNeutrals().card,
    plusGlyphColor: Color = stackNeutrals().text,
    plusHairlineColor: Color = stackNeutrals().hairline,
    bar: @Composable (barOffsetFraction: () -> Float) -> Unit = {},
    root: @Composable () -> Unit,
    page: @Composable (Route) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val ctl = remember { StackHostController(nav.stack, scope) }
    LaunchedEffect(nav.stack) { ctl.onStackChanged(nav.stack) }

    val latestOnPop by rememberUpdatedState(onPop)
    val latestNav by rememberUpdatedState(nav)
    val latestBounds by rememberUpdatedState(plusButtonBounds)
    val holder = rememberSaveableStateHolder()
    // Drop saved page state once a route is neither in the target stack nor still being drawn.
    val savedKeys = remember { mutableSetOf<String>() }
    LaunchedEffect(nav.stack, ctl.shown) {
        val live = (nav.stack + ctl.shown).map { it.toString() }.toSet()
        savedKeys.filter { it !in live }.forEach { holder.removeState(it); savedKeys.remove(it) }
        savedKeys += live
    }

    PredictiveBackHandler(enabled = nav.canPop) { events ->
        if (latestNav.stack != ctl.shown) {
            // A transition is still catching up with nav: don't grab (and cancel) it. A committed
            // back just pops nav once more; the running Pop loop then animates the extra level.
            events.collect { } // a cancelled gesture throws here and changes nothing
            latestOnPop()
            return@PredictiveBackHandler
        }
        ctl.beginGesture()
        try {
            events.collect { e -> ctl.updateGesture(e.progress) }
            ctl.commitGesture { latestOnPop() }
        } catch (e: CancellationException) {
            ctl.cancelGesture(latestNav.stack)
            throw e
        }
    }

    val shown = ctl.shown
    val n = shown.size
    val rootMorphs = n > 0 && transitionFor(shown, 0) == StackTransition.PlusMorph
    val neutrals = stackNeutrals()
    val background = neutrals.background
    val onBackground = neutrals.text

    // Every layer keeps one stable graphicsLayer + drawWithContent chain; only the role read inside
    // the lambdas changes, so transitions never create or drop render layers mid-animation.
    val baseRole = when {
        n == 0 -> LayerRole.Identity
        n == 1 && !rootMorphs -> LayerRole.Underlay
        n == 1 -> LayerRole.Identity
        else -> LayerRole.Hidden
    }
    val rootRole = if (n == 1 && rootMorphs) LayerRole.PlusTab else LayerRole.Identity

    Box(modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().roleLayer(baseRole, ctl, latestBounds)) {
            Box(Modifier.fillMaxSize().roleLayer(rootRole, ctl, latestBounds)) { root() }
            bar {
                when {
                    !rootMorphs -> 0f
                    n == 1 -> plusBarOffsetFraction(1f - ctl.progress)
                    else -> 1f
                }
            }
        }

        for (i in max(0, n - 2) until n) {
            val route = shown[i]
            key(route) {
                val isTop = i == n - 1
                val morph = transitionFor(shown, i) == StackTransition.PlusMorph
                val gestureEnabled = rememberUpdatedState(isTop)
                val role = when {
                    !isTop -> LayerRole.Underlay
                    morph -> LayerRole.PlusPage
                    else -> LayerRole.SlideTop
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .swipeBackInput(
                            ctl = ctl,
                            enabled = gestureEnabled,
                            navMatches = { latestNav.canPop && latestNav.stack == ctl.shown },
                            navStack = { latestNav.stack },
                            onCommit = { latestOnPop() }
                        )
                ) {
                    if (isTop && morph) {
                        PlusMorphCircle({ 1f - ctl.progress }, { latestBounds() }, plusCircleColor, plusGlyphColor, plusHairlineColor)
                    }
                    Box(Modifier.fillMaxSize().roleLayer(role, ctl, latestBounds).background(background)) {
                        CompositionLocalProvider(LocalContentColor provides onBackground) {
                            holder.SaveableStateProvider(route.toString()) { page(route) }
                        }
                    }
                }
            }
        }

        // While a transition runs (or the drawn stack lags nav) neither visible page takes input,
        // so taps on the exiting page or on the underlay showing through cannot navigate again.
        if (stackInputBlocked(ctl.animating, shown, nav.stack)) {
            Box(Modifier.fillMaxSize().swallowPointerInput())
        }
    }
}

private enum class LayerRole { Identity, Hidden, Underlay, SlideTop, PlusTab, PlusPage }

private fun Modifier.roleLayer(
    role: LayerRole,
    ctl: StackHostController,
    bounds: () -> Rect,
): Modifier = graphicsLayer {
    val p = ctl.progress
    when (role) {
        LayerRole.Identity -> Unit
        LayerRole.Hidden -> alpha = 0f
        // Page under a sliding top page: parallax from -30%, invisible while fully covered.
        LayerRole.Underlay -> if (p <= 0f) {
            alpha = 0f
        } else {
            translationX = swipeBackUnderlayOffsetFraction(p) * size.width
        }
        LayerRole.SlideTop -> translationX = p * size.width
        LayerRole.PlusTab -> applyPlusTab(1f - p)
        LayerRole.PlusPage -> applyPlusPage(1f - p, bounds())
    }
}.drawWithContent {
    drawContent()
    if (role == LayerRole.Underlay) {
        val dim = UNDERLAY_DIM * (1f - ctl.progress)
        if (dim > 0f) drawRect(Color.Black, alpha = dim)
    }
}

private fun Modifier.swallowPointerInput(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false).consume()
        do {
            val event = awaitPointerEvent()
            event.changes.forEach { it.consume() }
        } while (event.changes.any { it.pressed })
    }
}

/**
 * Right-drag anywhere on the page drives the back progress. Runs in the Main pass after children,
 * so a horizontally scrolling child that consumes the drag wins and this detector bails out.
 */
private fun Modifier.swipeBackInput(
    ctl: StackHostController,
    enabled: State<Boolean>,
    navMatches: () -> Boolean,
    navStack: () -> List<Route>,
    onCommit: () -> Unit,
): Modifier = pointerInput(ctl) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (!enabled.value || !navMatches()) return@awaitEachGesture
        var overSlop = 0f
        val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
            if (over > 0f) {
                change.consume()
                overSlop = over
            }
        } ?: return@awaitEachGesture
        val width = size.width.toFloat().coerceAtLeast(1f)
        val tracker = VelocityTracker()
        tracker.addPosition(start.uptimeMillis, start.position)
        var dx = overSlop
        ctl.beginGesture()
        ctl.updateGesture(dx / width)
        val finished = horizontalDrag(start.id) { change ->
            dx += change.positionChange().x
            change.consume()
            tracker.addPosition(change.uptimeMillis, change.position)
            ctl.updateGesture(dx.coerceAtLeast(0f) / width)
        }
        val velocity = tracker.calculateVelocity().x
        if (finished && swipeBackShouldComplete(dx / width, velocity, width)) {
            ctl.commitGesture(onCommit)
        } else {
            ctl.cancelGesture(navStack())
        }
    }
}
