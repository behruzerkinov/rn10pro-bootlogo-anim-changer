package dev.sweetlogostudio.app.core.log

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioLogFormatTest {
    @Test
    fun lineHasStampLevelPaddedTagAndOneLineMessage() {
        val line = formatLine("2026-12-01 21:30:05.123 +0500", StudioLog.Level.Warn, "root", "a\nb")
        assertEquals("2026-12-01 21:30:05.123 +0500 W/root   a b", line)
    }

    @Test
    fun scriptsAreShortenedToTheirFirstLine() {
        assertEquals("cat x ; echo y", summarizeCommand(listOf("cat x", "echo y")))
        assertEquals("p() { x; } (+2 lines)", summarizeCommand(listOf("p() { x; }\n\necho 1\necho 2")))
        assertTrue(summarizeCommand(listOf("x".repeat(500))).length < 260)
    }

    @Test
    fun logPathsAreTheOnesShownToUsers() {
        assertEquals("/data/adb/sweet_logo_studio/logs/studio.log", StudioLog.ROOT_LOG_PATH)
        assertEquals("/sdcard/SweetLogoStudio/logs/studio.log", StudioLog.SD_LOG_PATH)
        assertEquals(dev.sweetlogostudio.app.core.root.RootEngine.DATA_DIR, StudioLog.DATA_DIR)
    }
}
