package dev.sweetlogostudio.app.ui.screen

import dev.sweetlogostudio.app.data.model.BootAnimEntry
import dev.sweetlogostudio.app.data.model.LogoEntry
import dev.sweetlogostudio.app.data.model.MainUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeStateTest {
    private fun logo(id: String, source: String, current: Boolean) =
        LogoEntry(id = id, name = id, source = source, current = current)

    private fun anim(id: String) =
        BootAnimEntry(id = id, name = id, frames = 10, fps = 30, mode = "loop", size = 1L, created = 0L)

    @Test
    fun missingActiveAnimShowsStock() {
        val ui = MainUiState(anims = listOf(anim("a")), activeAnimId = "gone")
        val s = homeStateOf(ui)
        assertNull(s.anim)
        assertFalse(s.animActive)
    }

    @Test
    fun presentActiveAnimIsActive() {
        val ui = MainUiState(anims = listOf(anim("a"), anim("b")), activeAnimId = "b")
        val s = homeStateOf(ui)
        assertEquals("b", s.anim?.id)
        assertTrue(s.animActive)
    }

    @Test
    fun originalLogoIsNotActive() {
        val ui = MainUiState(entries = listOf(logo("o", "original", true)))
        val s = homeStateOf(ui)
        assertEquals("o", s.logo?.id)
        assertFalse(s.logoActive)
    }

    @Test
    fun customCurrentLogoIsActive() {
        val ui = MainUiState(entries = listOf(logo("o", "original", false), logo("c", "img", true)))
        val s = homeStateOf(ui)
        assertEquals("c", s.logo?.id)
        assertTrue(s.logoActive)
    }

    @Test
    fun noCurrentLogoIsNotActive() {
        val s = homeStateOf(MainUiState())
        assertNull(s.logo)
        assertFalse(s.logoActive)
    }
}
