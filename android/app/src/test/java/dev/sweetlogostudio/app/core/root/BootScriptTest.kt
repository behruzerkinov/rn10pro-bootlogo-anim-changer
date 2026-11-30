package dev.sweetlogostudio.app.core.root

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BootScriptTest {
    @Test
    fun isASingleScriptOutsideTheModulesFolder() {
        assertTrue(BootScript.PATH.startsWith("/data/adb/post-fs-data.d/"))
        assertFalse(BootScript.text.contains("/data/adb/modules"))
    }

    @Test
    fun usesUnixLineEndingsAndAShebang() {
        assertTrue(BootScript.text.startsWith("#!/system/bin/sh\n"))
        assertFalse(BootScript.text.contains('\r'))
    }

    @Test
    fun resetsTheFailedBootCounterEvenWhenItSkipsTheMount() {
        assertTrue(BootScript.text.indexOf("sys.boot_completed") < BootScript.text.indexOf("-gt 2"))
    }
}
