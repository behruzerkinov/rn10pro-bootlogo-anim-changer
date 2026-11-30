package dev.sweetlogostudio.app.ui.gallery

import dev.sweetlogostudio.app.data.model.BootAnimEntry
import dev.sweetlogostudio.app.data.model.LogoEntry
import dev.sweetlogostudio.app.data.model.MainUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GalleryItemTest {
    private fun logo(id: String, source: String) = LogoEntry(id = id, name = id, source = source)

    private fun anim(id: String, created: Long) =
        BootAnimEntry(id = id, name = id, frames = 90, fps = 30, mode = "loop", size = 1L, created = created)

    @Test fun logoFiltersMatchTheTabs() {
        val ui = MainUiState(entries = listOf(logo("o", "original"), logo("p", "pack"), logo("m", "img")))
        assertEquals(listOf("o", "p", "m"), logoItems(ui, LogoFilter.All).map { it.id })
        assertEquals(listOf("p"), logoItems(ui, LogoFilter.BuiltIn).map { it.id })
        assertEquals(listOf("o", "m"), logoItems(ui, LogoFilter.Mine).map { it.id })
    }

    @Test fun animationsAreOrderedByDateAndMarkTheActiveOne() {
        val ui = MainUiState(anims = listOf(anim("new", 2), anim("old", 1)), activeAnimId = "old")
        val items = animItems(ui)
        assertEquals(listOf("old", "new"), items.map { it.id })
        assertTrue(items[0].isCurrent)
        assertEquals("0:03", items[0].duration)
        assertEquals(
            listOf("new", "old"),
            animItems(ui, sort = GallerySort.NewestFirst).map { it.id },
        )
    }

    @Test fun holdTabNeedsBothPlaybackModes() {
        val loop = anim("l", 1)
        val hold = anim("h", 2).copy(mode = "hold")
        assertEquals(listOf(AnimFilter.All, AnimFilter.Active), animFilters(listOf(loop)))
        assertEquals(listOf(AnimFilter.All, AnimFilter.Active), animFilters(listOf(hold)))
        assertEquals(AnimFilter.entries.toList(), animFilters(listOf(loop, hold)))
        assertEquals(
            listOf("h"),
            animItems(MainUiState(anims = listOf(loop, hold)), AnimFilter.Hold).map { it.id },
        )
    }

    @Test fun aHoldTabThatDisappearedShowsEverything() {
        val ui = MainUiState(anims = listOf(anim("l", 1)))
        assertEquals(listOf("l"), animItems(ui, AnimFilter.Hold).map { it.id })
    }

    @Test fun activeFilterKeepsTheViewedAnimation() {
        val ui = MainUiState(anims = listOf(anim("a", 1), anim("b", 2)), activeAnimId = "b")
        assertEquals(listOf("b"), animItems(ui, AnimFilter.Active).map { it.id })
        assertEquals(listOf("a", "b"), animItems(ui, AnimFilter.Active, keep = "a").map { it.id })
        assertEquals(emptyList<String>(), animItems(ui.copy(activeAnimId = ""), AnimFilter.Active).map { it.id })
    }

    @Test fun builtInAndOriginalLogosAreMarkedBuiltIn() {
        val ui = MainUiState(entries = listOf(logo("o", "original"), logo("p", "pack"), logo("m", "img")))
        assertEquals(listOf(true, true, false), logoItems(ui, LogoFilter.All).map { it.builtIn })
    }

    @Test fun durationLabels() {
        assertEquals("0:00", clipDuration(0f))
        assertEquals("0:01", clipDuration(0.3f))
        assertEquals("1:05", clipDuration(65f))
    }

    @Test fun deletingTheCurrentPageShowsItsNeighbour() {
        val old = listOf("a", "b", "c")
        assertEquals("c", neighbourAfterRemoval(old, listOf("a", "c"), "b"))
        assertEquals("b", neighbourAfterRemoval(old, listOf("a", "b"), "c"))
        assertEquals("a", neighbourAfterRemoval(old, listOf("a"), "a"))
        assertNull(neighbourAfterRemoval(old, emptyList(), "a"))
    }
}
