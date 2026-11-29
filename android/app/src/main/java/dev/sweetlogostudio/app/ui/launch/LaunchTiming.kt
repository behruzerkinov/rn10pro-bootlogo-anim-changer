package dev.sweetlogostudio.app.ui.launch

/** Durations of the launch motion: the mark draws, holds briefly, then expands into the app. */
object LaunchTiming {
    const val MARK_DRAW_MS = 450
    const val MARK_HOLD_MS = 120
    const val EXPAND_MS = 320
    const val TOTAL_MS = MARK_DRAW_MS + MARK_HOLD_MS + EXPAND_MS
}

enum class LaunchPhase { Draw, Hold, Expand, Done }

private const val HOLD_START = LaunchTiming.MARK_DRAW_MS.toLong()
private const val EXPAND_START = (LaunchTiming.MARK_DRAW_MS + LaunchTiming.MARK_HOLD_MS).toLong()
private const val DONE_START = LaunchTiming.TOTAL_MS.toLong()

/** Phase of the launch motion at [elapsedMs] since it started. Negative time counts as the start. */
fun launchPhase(elapsedMs: Long): LaunchPhase = when {
    elapsedMs < HOLD_START -> LaunchPhase.Draw
    elapsedMs < EXPAND_START -> LaunchPhase.Hold
    elapsedMs < DONE_START -> LaunchPhase.Expand
    else -> LaunchPhase.Done
}

/** Linear progress 0..1 within the current phase; 1 once the motion is done. */
fun phaseProgress(elapsedMs: Long): Float {
    val t = elapsedMs.coerceAtLeast(0L)
    return when (launchPhase(t)) {
        LaunchPhase.Draw -> t.toFloat() / LaunchTiming.MARK_DRAW_MS
        LaunchPhase.Hold -> (t - HOLD_START).toFloat() / LaunchTiming.MARK_HOLD_MS
        LaunchPhase.Expand -> (t - EXPAND_START).toFloat() / LaunchTiming.EXPAND_MS
        LaunchPhase.Done -> 1f
    }.coerceIn(0f, 1f)
}
