package dev.sweetlogostudio.app.data.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class BuiltInSoundsTest {
    private fun entry(id: String, file: String) =
        """{"id":"$id","title":"T $id","author":"A","file":"$file","durationMs":3000,"source":"x"}"""

    @Test
    fun readsEntriesInOrder() {
        val sounds = parseBuiltInSounds("[${entry("a", "a.ogg")},${entry("b", "b.wav")}]")
        assertEquals(listOf("a", "b"), sounds.map { it.id })
        assertEquals(BuiltInSound("a", "T a", "A", "a.ogg", 3000L), sounds.first())
    }

    @Test
    fun noIndexOrBrokenIndexMeansNoBuiltIns() {
        assertEquals(emptyList<BuiltInSound>(), parseBuiltInSounds(""))
        assertEquals(emptyList<BuiltInSound>(), parseBuiltInSounds("{not json"))
    }

    @Test
    fun skipsIncompleteEntriesAndPathsOutsideTheFolder() {
        val json = "[{\"id\":\"x\"},${entry("up", "../a.ogg")},${entry("sub", "d/a.ogg")},${entry("ok", "ok.mp3")}]"
        assertEquals(listOf("ok"), parseBuiltInSounds(json).map { it.id })
    }
}
