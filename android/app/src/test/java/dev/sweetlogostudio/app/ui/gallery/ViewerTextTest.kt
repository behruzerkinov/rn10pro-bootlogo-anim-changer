package dev.sweetlogostudio.app.ui.gallery

import dev.sweetlogostudio.app.data.model.BootAnimEntry
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class ViewerTextTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 11, 30)

    /** 30 November 2026, 14:05 UTC. */
    private val created = today.atTime(14, 5).toEpochSecond(ZoneOffset.UTC)

    private fun item(created: Long, builtIn: Boolean = false) =
        GalleryItem("a", "a", "Name", "Subtitle", false, true, created = created, builtIn = builtIn)

    @Test fun dateLineFallsBackToTheSubtitle() {
        assertEquals("Today, 14:05", viewerDateLine(item(created), today, zone))
        assertEquals("Yesterday, 14:05", viewerDateLine(item(created - 86_400), today, zone))
        assertEquals("Subtitle", viewerDateLine(item(0L), today, zone))
        assertEquals("Subtitle", viewerDateLine(item(created, builtIn = true), today, zone))
    }

    @Test fun videoInfoListsItsTiming() {
        val anim = BootAnimEntry("a", "Name", frames = 90, fps = 30, mode = "loop", size = 3_145_728L, created = created)
        val rows = infoRows(item(created).copy(anim = anim), 1080 to 2400, zone).toMap()
        assertEquals("30 November 2026, 14:05", rows["Added"])
        assertEquals("1080 × 2400", rows["Dimensions"])
        assertEquals("3.0 s", rows["Duration"])
        assertEquals("30 fps", rows["Frame rate"])
        assertEquals("90", rows["Frames"])
        assertEquals("3.0 MB", rows["Size"])
    }

    @Test fun sharedFilesGetSafeNames() {
        assertEquals("My_logo.png", shareFileName("My logo", null))
        assertEquals("a_b_frame_1.png", shareFileName("../a/b", 0))
        assertEquals("picture.png", shareFileName("///", null))
    }
}
