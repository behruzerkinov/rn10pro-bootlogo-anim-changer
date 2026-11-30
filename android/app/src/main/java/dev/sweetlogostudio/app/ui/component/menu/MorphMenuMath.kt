package dev.sweetlogostudio.app.ui.component.menu

import androidx.compose.ui.geometry.Rect
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Timing of Telegram Android's header menu (DrKLO/Telegram, SimpleActionBarMenuOverlay): the glass of
 * the button stretches into the menu, the width leading and the height following, both with a small
 * spring overshoot; closing pours it back and the button settles with a small squash.
 * All times are in seconds.
 */

internal const val MorphOpenSeconds = 0.7f
internal const val MorphCloseSeconds = 0.15f

/** The button's squash after it has the menu back. It is the real button by then, ready for a tap. */
internal const val MorphWobbleSeconds = 0.3f

/** How far the shape is from the button (0) to the menu (1), per axis. */
internal data class MorphProgress(val width: Float, val height: Float)

private fun springStep(t: Float, damping: Double, period: Double): Float {
    if (t <= 0f) return 0f
    val w0 = 2 * PI / period
    val wd = w0 * sqrt(1 - damping * damping)
    val envelope = exp(-damping * w0 * t)
    return (1 - envelope * (cos(wd * t) + damping / sqrt(1 - damping * damping) * sin(wd * t))).toFloat()
}

private fun smooth(from: Float, to: Float, x: Float): Float {
    val u = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return u * u * (3f - 2f * u)
}

/** Opening [t] seconds after the tap, starting wherever the shape was ([from]). */
internal fun morphOpen(from: MorphProgress, t: Float): MorphProgress {
    if (t > MorphOpenSeconds) return MorphProgress(1f, 1f)
    val width = springStep(t, 0.78, 0.30)
    val height = springStep(t - 0.02f, 0.80, 0.34)
    return MorphProgress(
        width = from.width + (1f - from.width) * width,
        height = from.height + (1f - from.height) * height,
    )
}

/** Closing [t] seconds after the dismiss, starting wherever the shape was ([from]). */
internal fun morphClose(from: MorphProgress, t: Float): MorphProgress = MorphProgress(
    width = from.width * (1f - smooth(0f, MorphCloseSeconds * 0.85f, t)),
    height = from.height * (1f - smooth(0f, MorphCloseSeconds, t)),
)

/** The squash [t] seconds after the menu is back: wider by half of this, shorter by all of it. */
internal fun morphWobble(strength: Float, t: Float): Float =
    if (t <= 0f) 0f else 0.07f * strength * exp(-t / 0.07f) * sin((2 * PI).toFloat() * t / 0.16f)

/** From the button's colour (0) to the menu's (1). Reaches 0 before the button takes over again. */
internal fun morphColorMix(progress: Float): Float = smooth(0.08f, 0.6f, progress)

/**
 * Whether a tap on the rows picks one. Before they can be seen, a tap is the second of two quick
 * taps on the button, and closes the menu instead.
 */
internal fun morphRowsActive(progress: Float, opening: Boolean): Boolean = opening && progress >= 0.55f

/** The button's icon fades out in the first part of the way and comes back early on closing. */
internal fun morphIconAlpha(progress: Float, opening: Boolean): Float =
    1f - (progress / if (opening) 0.3f else 0.7f).coerceIn(0f, 1f)

/** The rows fade in once the shape has grown a bit; closing fades them out first. */
internal fun morphContentAlpha(progress: Float, opening: Boolean): Float =
    if (opening) smooth(0.25f, 0.75f, progress) else smooth(0.5f, 0.95f, progress)

/** Where the open menu rests: over the button, hung from its top-right corner, kept on screen. */
internal fun morphMenuBounds(
    anchorLeft: Float,
    anchorTop: Float,
    anchorRight: Float,
    anchorBottom: Float,
    menuWidth: Float,
    menuHeight: Float,
    hostWidth: Float,
    hostHeight: Float,
    margin: Float,
): Rect {
    val left = (anchorRight - menuWidth).coerceAtMost(hostWidth - margin - menuWidth).coerceAtLeast(margin)
    val top = anchorTop.coerceAtMost(hostHeight - margin - menuHeight).coerceAtLeast(margin)
    return Rect(left, top, left + menuWidth, top + menuHeight)
}
