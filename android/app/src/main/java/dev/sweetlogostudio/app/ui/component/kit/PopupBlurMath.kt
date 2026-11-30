package dev.sweetlogostudio.app.ui.component.kit

/** Radii below this are invisible, so no RenderEffect is made for them. */
internal const val MinPopupBlurPx = 0.5f

/**
 * Fraction (0..1) of a bottom sheet that is on screen. [contentTop] is the top of the sheet's content
 * in the host's coordinates, including the sheet's slide and drag offsets; [handleHeight] is the
 * sheet chrome above that content. It follows the enter spring, a finger drag and the exit alike.
 * Lifting above the resting place (overscroll, keyboard) stays 1.
 */
internal fun sheetCoverage(hostHeight: Float, contentTop: Float, contentHeight: Float, handleHeight: Float): Float {
    val sheetHeight = contentHeight + handleHeight
    if (hostHeight <= 0f || contentHeight <= 0f || sheetHeight <= 0f) return 0f
    val covered = (hostHeight - (contentTop - handleHeight)) / sheetHeight
    return if (covered.isNaN()) 0f else covered.coerceIn(0f, 1f)
}

/** Where a popup with [zOrder] goes in a list kept sorted bottom-most first. */
internal inline fun zOrderInsertIndex(count: Int, zOrder: Long, zOrderAt: (Int) -> Long): Int {
    var index = count
    while (index > 0 && zOrderAt(index - 1) > zOrder) index--
    return index
}

/**
 * Popups share one blur: the most visible one at [from] or higher wins. Values are never summed, so
 * stacking does not over-blur and closing one of two keeps the blur of the other.
 */
internal inline fun topPopupProgress(count: Int, from: Int, progressAt: (Int) -> Float): Float {
    var top = 0f
    for (i in from.coerceAtLeast(0) until count) top = maxOf(top, progressAt(i))
    return top.coerceAtMost(1f)
}

/** Blur radius in px for a popup [progress]; 0 means "no RenderEffect". Springs may overshoot 0..1. */
internal fun popupBlurRadius(progress: Float, maxRadiusPx: Float): Float {
    val radius = progress.coerceIn(0f, 1f) * maxRadiusPx
    return if (radius >= MinPopupBlurPx) radius else 0f
}
