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
    fun readsTheCategoryAndDefaultsToStartup() {
        val json = """[{"id":"m","title":"M","author":"A","file":"m.ogg","durationMs":1,"category":"mechanical"},${entry("s", "s.ogg")}]"""
        assertEquals(listOf(SoundCategory.Mechanical, SoundCategory.Startup), parseBuiltInSounds(json).map { it.category })
    }

    @Test
    fun shippedIndexHasNoDuplicatesAndEveryFileExists() {
        val dir = java.io.File("src/main/assets/$BuiltInSoundsAssetDir")
        val raw = java.io.File(dir, "index.json").readText()
        val sounds = parseBuiltInSounds(raw)
        assertEquals(sounds.size, sounds.map { it.id }.toSet().size)
        assertEquals(sounds.size, sounds.map { it.file }.toSet().size)
        assertEquals(sounds.size, sounds.map { it.title }.toSet().size)
        val shas = Regex("\"sha256\": \"([0-9a-f]{64})\"").findAll(raw).map { it.groupValues[1] }.toList()
        assertEquals(sounds.size, shas.toSet().size)
        sounds.forEach { org.junit.Assert.assertTrue(it.file, java.io.File(dir, it.file).isFile) }
        org.junit.Assert.assertTrue(sounds.none { it.title.contains("Samsung", true) || it.title.contains("Huawei", true) })
        org.junit.Assert.assertTrue(sounds.count { it.category == SoundCategory.Game } >= 30)
        org.junit.Assert.assertTrue(sounds.count { it.category == SoundCategory.Mechanical } >= 10)
        // Nothing in the folder that the index doesn't list.
        assertEquals(sounds.map { it.file }.toSet() + "index.json", dir.list()!!.toSet())
    }

    @Test
    fun filtersSplitTheLibraryByShelf() {
        val items = listOf(
            SoundItem("a", "A", isBuiltIn = true, category = SoundCategory.Startup),
            SoundItem("b", "B", isBuiltIn = true, category = SoundCategory.Game),
            SoundItem("c", "C", isBuiltIn = true, category = SoundCategory.Mechanical, isActive = true),
            SoundItem("d", "D", isBuiltIn = false),
        )
        assertEquals(listOf("a"), items.filterBy(SoundFilter.Startup).map { it.id })
        assertEquals(listOf("b"), items.filterBy(SoundFilter.Game).map { it.id })
        assertEquals(listOf("c"), items.filterBy(SoundFilter.Mechanical).map { it.id })
        assertEquals(listOf("d"), items.filterBy(SoundFilter.Mine).map { it.id })
        assertEquals(listOf("c"), items.filterBy(SoundFilter.Active).map { it.id })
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
