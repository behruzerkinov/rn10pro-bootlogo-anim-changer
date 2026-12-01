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

class BootScriptShellTest {
    private val sh = listOf("/bin/sh", "/usr/bin/dash", "/bin/bash").firstOrNull { java.io.File(it).canExecute() }

    @Test
    fun parsesAsAShellScript() {
        if (sh == null) return
        val f = java.io.File.createTempFile("bootscript", ".sh").apply { writeText(BootScript.text); deleteOnExit() }
        val p = ProcessBuilder(sh, "-n", f.absolutePath).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        org.junit.Assert.assertEquals("sh -n: $out", 0, p.waitFor())
    }

    @Test
    fun mountsEveryKnownTargetAndLogsToTheStudioLog() {
        BootScript.TARGETS.forEach { assertTrue(it, BootScript.text.contains(it)) }
        assertTrue(BootScript.text.contains("L=\$D/logs/studio.log"))
        assertTrue(BootScript.text.contains("/sys/fs/pstore"))
        assertTrue(BootScript.text.contains("boot script v${BootScript.VERSION}"))
        assertFalse(BootScript.text.contains('§'))
        // libsu-style `exit` is fine here: this runs as its own process, never in the app's shell.
        assertTrue(BootScript.text.contains("\$D/active/bootanimation.zip"))
    }
}
