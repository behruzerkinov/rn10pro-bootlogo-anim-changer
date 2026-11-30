package dev.sweetlogostudio.app.ui.sound

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.util.lerp

/*
 * The player is one sheet between the capsule above the dock (progress 0) and the whole screen
 * (progress 1). Everything on it is placed from that one number, so a finger can stop or turn round
 * anywhere. Lengths are pixels.
 */

/** [dismiss] is how far the collapsed capsule has been pushed down, towards closing the player. */
internal data class SheetPosition(val progress: Float, val dismiss: Float = 0f)

/** Linear in [progress], so the top edge moves exactly as far as the finger that drags it. */
internal fun sheetRect(progress: Float, mini: Rect, width: Float, height: Float): Rect {
    val p = progress.coerceIn(0f, 1f)
    return Rect(lerp(mini.left, 0f, p), lerp(mini.top, 0f, p), lerp(mini.right, width, p), lerp(mini.bottom, height, p))
}

/**
 * [position] after the finger moves [dy] (down is positive). [travel] is the distance between the
 * two top edges. A drag may push the capsule down only if it began on the capsule at rest.
 */
internal fun dragSheet(position: SheetPosition, dy: Float, travel: Float, canDismiss: Boolean): SheetPosition {
    if (travel <= 0f) return position
    // One number along the finger's path: above zero the capsule is pushed down, below it is opening.
    val along = position.dismiss - position.progress * travel + dy
    return if (along > 0f) {
        SheetPosition(0f, if (canDismiss) along else 0f)
    } else {
        SheetPosition((-along / travel).coerceAtMost(1f))
    }
}

/** A release faster than this, in pixels per second, goes the way it was moving. */
private const val FLICK_VELOCITY = 900f

/** How far a slow drag must go to change state. */
private const val COMMIT_FRACTION = 0.25f

/**
 * Where a release at [progress] lands; [velocity] is the finger's, down positive. [startedOpen] is
 * null when the finger caught the sheet in mid-air, between its two ends.
 */
internal fun settlesOpen(progress: Float, velocity: Float, startedOpen: Boolean?): Boolean = when {
    velocity < -FLICK_VELOCITY -> true
    velocity > FLICK_VELOCITY -> false
    startedOpen == null -> progress > 0.5f
    startedOpen -> progress > 1f - COMMIT_FRACTION
    else -> progress > COMMIT_FRACTION
}

/** Share of the way by which the cover's centre has reached the middle. */
private const val CENTRED_BY = 0.5f

/**
 * The cover on its way from the thumbnail to the top of the page: it grows and rises with the sheet,
 * and its centre is in the middle by half way, so it reads as centring and then filling the top.
 */
internal fun coverRect(progress: Float, from: Rect, to: Rect, sheet: Rect): Rect {
    val p = progress.coerceIn(0f, 1f)
    val toMiddle = (p / CENTRED_BY).coerceAtMost(1f)
    val early = toMiddle * (2f - toMiddle)
    val width = lerp(from.width, to.width, p)
    val height = lerp(from.height, to.height, p)
    // Centring early must not carry a side of the cover past the sheet's.
    val centre = lerp(from.center.x, to.center.x, early)
    val lowest = sheet.left + width / 2f
    val highest = sheet.right - width / 2f
    val x = centre.coerceIn(minOf(lowest, highest), maxOf(lowest, highest))
    val top = lerp(from.top, to.top, p)
    return Rect(x - width / 2f, top, x + width / 2f, top + height)
}

/** Share of the way at which the corners start to square off to meet the screen. */
private const val SQUARING_FROM = 0.9f

/** Corner radius of the sheet when it is [height] tall: a capsule, then [large], then square. */
internal fun sheetCorner(height: Float, miniHeight: Float, fullHeight: Float, large: Float): Float {
    val range = fullHeight - miniHeight
    val f = if (range <= 0f) 1f else ((height - miniHeight) / range).coerceIn(0f, 1f)
    return if (f <= SQUARING_FROM) {
        lerp(miniHeight / 2f, large, f / SQUARING_FROM)
    } else {
        large * (1f - (f - SQUARING_FROM) / (1f - SQUARING_FROM))
    }
}
