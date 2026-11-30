package dev.sweetlogostudio.app.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SoundNavigationTest {
    private val list = listOf("a", "b", "c").map { SoundItem(id = it, title = it) }

    @Test
    fun nextAndPreviousWrapAround() {
        assertEquals("b", neighbourSound(list, "a", 1)?.id)
        assertEquals("a", neighbourSound(list, "c", 1)?.id)
        assertEquals("c", neighbourSound(list, "a", -1)?.id)
    }

    @Test
    fun nothingToSkipTo() {
        assertNull(neighbourSound(emptyList(), "a", 1))
        assertNull(neighbourSound(list.take(1), "a", 1))
        assertNull(neighbourSound(list, "gone", 1))
    }

    @Test
    fun previousRestartsATrackThatHasBeenPlayingAWhile() {
        assertEquals(true, previousRestarts(3_001L))
        assertEquals(false, previousRestarts(3_000L))
    }
}
