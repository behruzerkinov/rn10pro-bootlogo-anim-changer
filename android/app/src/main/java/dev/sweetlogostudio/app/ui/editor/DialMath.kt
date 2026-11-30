package dev.sweetlogostudio.app.ui.editor

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sign

/*
 * The tick dial. The finger moves in "raw" units; a dead zone around zero turns them into the
 * shown value, so a dial catches on 0 like in iOS Photos without ever jumping.
 */

/** The shown value for [raw]; |raw| <= [catch] reads as 0. */
fun dialValue(raw: Float, catch: Float, min: Float, max: Float): Float {
    val v = if (abs(raw) <= catch) 0f else raw - sign(raw) * catch
    return v.coerceIn(min, max)
}

/** Inverse of [dialValue]: where the finger position rests for [value]. */
fun dialRaw(value: Float, catch: Float): Float = if (value == 0f) 0f else value + sign(value) * catch

/** [raw] kept within the travel of a dial running [min]..[max]. */
fun dialClamp(raw: Float, catch: Float, min: Float, max: Float): Float =
    raw.coerceIn(if (min < 0f) min - catch else -catch, max + catch)

/** Tick indices (multiples of [step]) inside [min]..[max] that fall within [reach] of [value]. */
fun visibleTicks(value: Float, reach: Float, step: Float, min: Float, max: Float): IntRange {
    val from = ceil(maxOf(min, value - reach) / step).toInt()
    val to = floor(minOf(max, value + reach) / step).toInt()
    return from..to
}
