package dev.sweetlogostudio.app.ui.screen.library

import dev.sweetlogostudio.app.data.model.ApplyProgress
import dev.sweetlogostudio.app.ui.viewmodel.AnimApplyState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryLogicTest {

    @Test
    fun picturesAndVideosGoToStudioZipAndImgImport() {
        assertTrue(logoPickGoesToStudio("image/png"))
        assertTrue(logoPickGoesToStudio("video/mp4"))
        assertFalse(logoPickGoesToStudio("application/zip"))
        assertFalse(logoPickGoesToStudio("application/octet-stream"))
        assertFalse(logoPickGoesToStudio(null))
    }

    @Test
    fun logoApplyPhaseIgnoresStaleProgressUntilStarted() {
        val done = ApplyProgress(running = false, progress = 1f, isSuccess = true)
        assertEquals(ApplyPhase.Idle, logoApplyPhase(started = false, progress = done))
        assertEquals(ApplyPhase.Success, logoApplyPhase(started = true, progress = done))
        assertEquals(ApplyPhase.Running, logoApplyPhase(true, ApplyProgress(running = true)))
        assertEquals(ApplyPhase.Failed, logoApplyPhase(true, ApplyProgress(running = false, isSuccess = false)))
        assertEquals(ApplyPhase.Idle, logoApplyPhase(true, null))
    }

    @Test
    fun animApplyPhaseOnlyTracksThisAnimation() {
        val other = AnimApplyState(animId = "b", running = true)
        assertEquals(ApplyPhase.Idle, animApplyPhase(true, "a", other))
        assertEquals(ApplyPhase.Running, animApplyPhase(true, "b", other))
        assertEquals(ApplyPhase.Success, animApplyPhase(true, "b", AnimApplyState("b", running = false, success = true)))
        assertEquals(ApplyPhase.Failed, animApplyPhase(true, "b", AnimApplyState("b", running = false)))
    }
}
