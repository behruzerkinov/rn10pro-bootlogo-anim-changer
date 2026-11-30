package dev.sweetlogostudio.app.ui.screen.library

import dev.sweetlogostudio.app.data.model.LogoEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionStateTest {

    @Test
    fun lockedItemNotSelectable() {
        assertFalse(isLogoSelectable(LogoEntry(id = "a", name = "A", source = "zip", locked = true)))
        assertFalse(isLogoSelectable(LogoEntry(id = "p", name = "P", source = "pack")))
        assertFalse(isLogoSelectable(LogoEntry(id = "o", name = "O", source = "original")))
        assertTrue(isLogoSelectable(LogoEntry(id = "m", name = "M", source = "image")))

        val s = SelectionState().enter("m", selectable = true)
        val afterLocked = s.toggle("a", selectable = false)
        assertEquals(setOf("m"), afterLocked.ids)
        // Long-press on a locked tile enters selection mode but selects nothing.
        val enteredOnLocked = SelectionState().enter("a", selectable = false)
        assertTrue(enteredOnLocked.active)
        assertTrue(enteredOnLocked.ids.isEmpty())
    }

    @Test
    fun toggleAddsAndRemoves() {
        val s0 = SelectionState().enter("x", selectable = true)
        assertTrue(s0.active)
        assertEquals(setOf("x"), s0.ids)
        val s1 = s0.toggle("y", selectable = true)
        assertEquals(setOf("x", "y"), s1.ids)
        val s2 = s1.toggle("x", selectable = true).toggle("y", selectable = true)
        assertTrue(s2.ids.isEmpty())
        // Deselecting the last id keeps selection mode on until exit().
        assertTrue(s2.active)
    }

    @Test
    fun exitClears() {
        val s = SelectionState().enter("x", selectable = true).toggle("y", selectable = true).exit()
        assertFalse(s.active)
        assertTrue(s.ids.isEmpty())
    }

    @Test
    fun deletingActiveIdIsAllowedAndClears() {
        // Animations are always selectable, including the one set as the active boot animation.
        val s = SelectionState().enter("active-anim", selectable = true)
        assertEquals(setOf("active-anim"), s.ids)
        val pruned = s.retain(emptySet())
        assertTrue(pruned.ids.isEmpty())
        assertTrue(pruned.active)
        assertTrue(s.exit().ids.isEmpty())
    }

    @Test
    fun selectAllTakesEveryIdOfferedAndStaysInSelectionMode() {
        val all = SelectionState(active = true, ids = setOf("a")).selectAll(listOf("a", "b", "c"))
        assertEquals(SelectionState(active = true, ids = setOf("a", "b", "c")), all)
    }
}
