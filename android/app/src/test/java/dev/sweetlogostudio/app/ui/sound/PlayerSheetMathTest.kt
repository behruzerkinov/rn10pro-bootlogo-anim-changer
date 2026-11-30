package dev.sweetlogostudio.app.ui.sound

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PlayerSheetMathTest {
    private val width = 1080f
    private val height = 2400f
    private val mini = Rect(44f, 1900f, 1036f, 2048f)
    private val travel = mini.top
    private val miniArt = Rect(94f, 1928f, 186f, 2020f)
    private val fullArt = Rect(0f, 0f, 1080f, 1584f)

    @Test
    fun sheetRunsFromTheCapsuleToTheWholeScreen() {
        assertEquals(mini, sheetRect(0f, mini, width, height))
        assertEquals(Rect(0f, 0f, width, height), sheetRect(1f, mini, width, height))
    }

    @Test
    fun topEdgeStaysUnderTheFinger() {
        var at = SheetPosition(0f)
        var moved = 0f
        for (dy in listOf(-3f, -40f, -200f, 55f, -12f, 300f, -700f)) {
            at = dragSheet(at, dy, travel, canDismiss = true)
            moved += dy
            assertEquals(mini.top + moved, sheetRect(at.progress, mini, width, height).top + at.dismiss, 0.01f)
        }
    }

    @Test
    fun reversingADragRetracesIt() {
        val up = dragSheet(SheetPosition(0f), -640f, travel, canDismiss = true)
        val back = dragSheet(up, 640f, travel, canDismiss = true)
        assertEquals(0f, back.progress, 1e-5f)
        assertEquals(0f, back.dismiss, 1e-3f)
    }

    @Test
    fun draggingStopsAtFullScreen() {
        val over = dragSheet(SheetPosition(0.9f), -2000f, travel, canDismiss = false)
        assertEquals(SheetPosition(1f), over)
    }

    @Test
    fun onlyADragStartedOnTheCapsuleCanPushItAway() {
        assertEquals(SheetPosition(0f, 80f), dragSheet(SheetPosition(0f), 80f, travel, canDismiss = true))
        assertEquals(SheetPosition(0f, 0f), dragSheet(SheetPosition(0.01f), 500f, travel, canDismiss = false))
    }

    @Test
    fun pushingBackUpFirstBringsTheCapsuleHomeThenOpens() {
        val away = SheetPosition(0f, 100f)
        assertEquals(SheetPosition(0f, 40f), dragSheet(away, -60f, travel, canDismiss = true))
        val opening = dragSheet(away, -100f - travel / 2f, travel, canDismiss = true)
        assertEquals(0.5f, opening.progress, 1e-4f)
        assertEquals(0f, opening.dismiss, 0f)
    }

    @Test
    fun aFlickDecidesByItsDirection() {
        assertTrue(settlesOpen(0.05f, velocity = -2500f, startedOpen = false))
        assertTrue(!settlesOpen(0.95f, velocity = 2500f, startedOpen = true))
    }

    @Test
    fun aSlowReleaseGoesBackUnlessDraggedAQuarterOfTheWay() {
        assertTrue(!settlesOpen(0.2f, 0f, startedOpen = false))
        assertTrue(settlesOpen(0.3f, 0f, startedOpen = false))
        assertTrue(settlesOpen(0.8f, 0f, startedOpen = true))
        assertTrue(!settlesOpen(0.7f, 0f, startedOpen = true))
    }

    private fun cover(p: Float) = coverRect(p, miniArt, fullArt, sheetRect(p, mini, width, height))

    @Test
    fun coverIsCentredFromHalfWayOn() {
        for (p in listOf(0.5f, 0.6f, 0.75f, 0.9f)) {
            assertEquals("at $p", width / 2f, cover(p).center.x, 0.5f)
        }
    }

    @Test
    fun aSheetCaughtInMidAirGoesToTheNearerEnd() {
        assertTrue(settlesOpen(0.6f, 0f, startedOpen = null))
        assertTrue(!settlesOpen(0.4f, 0f, startedOpen = null))
        assertTrue(settlesOpen(0.2f, velocity = -2500f, startedOpen = null))
    }

    @Test
    fun coverStartsAsTheThumbnailAndEndsAcrossTheTop() {
        assertEquals(miniArt, cover(0f))
        assertEquals(fullArt, cover(1f))
    }

    @Test
    fun coverNeverJumpsAndStaysInsideTheSheet() {
        var previous = cover(0f)
        for (i in 1..500) {
            val p = i / 500f
            val cover = cover(p)
            val sheet = sheetRect(p, mini, width, height)
            assertTrue("jump at $p", abs(cover.left - previous.left) < 12f && abs(cover.top - previous.top) < 12f)
            assertTrue("grows and rises at $p", cover.width >= previous.width && cover.top <= previous.top)
            assertTrue("inside at $p", cover.left >= sheet.left - 0.5f && cover.right <= sheet.right + 0.5f && cover.top >= sheet.top - 0.5f && cover.bottom <= sheet.bottom + 0.5f)
            previous = cover
        }
    }

    @Test
    fun cornersAreACapsuleThenSquareAtFullScreen() {
        assertEquals(74f, sheetCorner(mini.height, mini.height, height, 100f), 0.01f)
        assertEquals(0f, sheetCorner(height, mini.height, height, 100f), 0.01f)
        assertEquals(100f, sheetCorner(mini.height + (height - mini.height) * 0.9f, mini.height, height, 100f), 0.01f)
    }
}
