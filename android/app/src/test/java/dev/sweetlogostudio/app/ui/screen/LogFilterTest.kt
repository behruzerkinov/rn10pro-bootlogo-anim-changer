package dev.sweetlogostudio.app.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Test

class LogFilterTest {
    private val lines = listOf(
        "2026-12-01 21:30:05.123 +0500 I/boot   [up 4.1s] ==== boot start",
        "2026-12-01 21:30:05.000 +0500 D/root   su exit=0 3ms $ cat x",
        "2026-12-01 21:30:06.000 +0500 E/sound  failed",
        "2026-12-01 21:30:07.000 +0500 W/root   su exit=1 !! nope",
        "garbage",
    )

    private fun count(f: LogFilter) = lines.count(f::matches)

    @Test
    fun filtersBySourceAndLevel() {
        assertEquals(5, count(LogFilter.All))
        assertEquals(1, count(LogFilter.Boot))
        assertEquals(2, count(LogFilter.Root))
        assertEquals(1, count(LogFilter.App))
        assertEquals(2, count(LogFilter.Problems))
    }
}
