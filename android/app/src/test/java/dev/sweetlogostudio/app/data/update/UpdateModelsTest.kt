package dev.sweetlogostudio.app.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UpdateModelsTest {

    @Test
    fun parseSemver_handlesVariousFormats() {
        assertEquals(Triple(0, 0, 8), SemverHelper.parse("0.0.8"))
        assertEquals(Triple(0, 0, 8), SemverHelper.parse("v0.0.8"))
        assertEquals(Triple(1, 2, 3), SemverHelper.parse("V1.2.3"))
        assertEquals(Triple(1, 0, 0), SemverHelper.parse("1.0"))
        assertEquals(Triple(0, 0, 0), SemverHelper.parse(""))
        assertEquals(Triple(0, 0, 0), SemverHelper.parse(null))
        assertEquals(Triple(1, 2, 3), SemverHelper.parse("v1.2.3-beta1"))
    }

    @Test
    fun isNewer_comparesCorrectly() {
        assertTrue(SemverHelper.isNewer("0.0.9", "0.0.8"))
        assertTrue(SemverHelper.isNewer("v0.1.0", "0.0.8"))
        assertTrue(SemverHelper.isNewer("v1.0.0", "0.0.8"))
        assertFalse(SemverHelper.isNewer("0.0.8", "0.0.8"))
        assertFalse(SemverHelper.isNewer("v0.0.7", "0.0.8"))
        assertFalse(SemverHelper.isNewer("0.0.6", "0.0.8"))
    }

    @Test
    fun formatBytes_formatsHumanReadable() {
        assertEquals("0 B", SemverHelper.formatBytes(0L))
        assertEquals("500 KB", SemverHelper.formatBytes(500 * 1024L))
        assertEquals("12.4 MB", SemverHelper.formatBytes((12.41 * 1024 * 1024).toLong()))
        assertEquals("64.8 MB", SemverHelper.formatBytes((64.79 * 1024 * 1024).toLong()))
    }

    @Test
    fun releaseCatalogItem_instantiation() {
        val item = ReleaseCatalogItem(
            tagName = "v0.0.9",
            name = "v0.0.9 Release",
            body = "Fixed bugs and added update catalog.",
            publishedAt = "2026-11-30T07:00:00Z",
            apkName = "SweetLogoStudio-App-v0.0.9.apk",
            apkSize = 13_000_000L,
            downloadUrl = "https://example.com/download/app.apk",
            isNewer = true,
        )
        assertEquals("v0.0.9", item.tagName)
        assertTrue(item.isNewer)
        assertEquals("SweetLogoStudio-App-v0.0.9.apk", item.apkName)
    }

    @Test
    fun updateState_transitions() {
        val item = ReleaseCatalogItem(
            tagName = "v0.0.9",
            name = "v0.0.9",
            body = "Changelog",
            publishedAt = "2026-11-30",
            apkName = "app.apk",
            apkSize = 10_000_000L,
            downloadUrl = "https://example.com/app.apk",
            isNewer = true,
        )

        val idle: UpdateState = UpdateState.Idle
        val checking: UpdateState = UpdateState.Checking
        val available: UpdateState = UpdateState.Available(item, isDownloaded = false)
        val downloading: UpdateState = UpdateState.Downloading(
            item = item,
            progress = 0.5f,
            downloadedBytes = 5_000_000L,
            totalBytes = 10_000_000L,
        )
        val ready: UpdateState = UpdateState.ReadyToInstall(item, File("/tmp/app.apk"))

        assertTrue(idle is UpdateState.Idle)
        assertTrue(checking is UpdateState.Checking)
        assertTrue(available is UpdateState.Available)
        assertEquals(0.5f, (downloading as UpdateState.Downloading).progress, 0.001f)
        assertEquals(File("/tmp/app.apk"), (ready as UpdateState.ReadyToInstall).file)
    }
}
