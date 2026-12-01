package dev.sweetlogostudio.app.core.codec

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class BootZipComposerTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun zip(file: File, entries: Map<String, ByteArray>, method: Int = ZipEntry.DEFLATED): File {
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            zos.setMethod(method)
            entries.forEach { (name, data) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(data)
                zos.closeEntry()
            }
        }
        return file
    }

    @Test
    fun findsTheFirstPartFolder() {
        assertEquals("part0", BootZipComposer.firstPartFolder("1080 2400 30\np 1 0 part0\np 0 0 part1\n"))
        assertEquals("intro", BootZipComposer.firstPartFolder("1080 2400 60\n\n# c\nc 1 15 intro #000000\nc 0 0 loop"))
        assertEquals("a", BootZipComposer.firstPartFolder("720 1280 24\r\nf 1 0 a/ 10\r\n"))
        assertNull(BootZipComposer.firstPartFolder("1080 2400 30\n"))
        assertNull(BootZipComposer.firstPartFolder("1080 2400 30\np 1 0 ../x\n"))
    }

    @Test
    fun addsTheSoundToTheFirstPartAndStoresEverything() {
        val src = zip(
            tmp.newFile("src.zip"),
            linkedMapOf(
                "desc.txt" to "1080 2400 30\np 1 0 part0\np 0 0 part1\n".toByteArray(),
                "part0/00000.jpg" to ByteArray(500) { 7 },
                "part1/00000.jpg" to ByteArray(300) { 9 },
                "part1/audio.wav" to ByteArray(10),
            ),
        )
        val wav = WavFormat.header(44100, 1, 4) + byteArrayOf(1, 2, 3, 4)
        val out = tmp.newFile("out.zip")
        val result = BootZipComposer.compose(src, wav, out)

        assertEquals("part0", result.partFolder)
        assertEquals(1, result.droppedAudio)
        ZipFile(out).use { z ->
            val names = z.entries().toList().map { it.name }
            assertEquals(listOf("desc.txt", "part0/00000.jpg", "part1/00000.jpg", "part0/audio.wav"), names)
            assertTrue(z.entries().toList().all { it.method == ZipEntry.STORED })
            assertArrayEquals(wav, z.getInputStream(z.getEntry("part0/audio.wav")).readBytes())
            assertArrayEquals(ByteArray(500) { 7 }, z.getInputStream(z.getEntry("part0/00000.jpg")).readBytes())
        }
    }

    @Test
    fun withoutASoundKeepsTheZipsOwnAudio() {
        val src = zip(
            tmp.newFile("src.zip"),
            linkedMapOf("desc.txt" to "1 1 1\np 0 0 part0\n".toByteArray(), "part0/audio.wav" to ByteArray(10)),
        )
        val out = tmp.newFile("out.zip")
        val result = BootZipComposer.compose(src, null, out)
        assertEquals(0, result.droppedAudio)
        ZipFile(out).use { assertTrue(it.getEntry("part0/audio.wav") != null) }
    }

    @Test(expected = IllegalStateException::class)
    fun refusesAZipWithoutDescTxt() {
        val src = zip(tmp.newFile("src.zip"), mapOf("part0/1.png" to ByteArray(3)))
        BootZipComposer.compose(src, null, tmp.newFile("out.zip"))
    }

    @Test
    fun wavHeaderRoundTrips() {
        val h = WavFormat.header(48000, 2, 1000)
        assertEquals(44, h.size)
        assertEquals(Triple(48000, 2, 1000), WavFormat.parse(h))
        assertNull(WavFormat.parse(ByteArray(44)))
    }

    @Test
    fun fadeEndsInSilenceAndLeavesTheStartAlone() {
        val frames = 1000
        val pcm = ByteArray(frames * 2)
        for (i in 0 until frames) { pcm[i * 2] = 0x00; pcm[i * 2 + 1] = 0x40 } // 16384
        WavFormat.fadeOutTail(pcm, sampleRate = 1000, channels = 1, fadeMs = 100)
        fun sample(f: Int) = ((pcm[f * 2].toInt() and 0xFF) or (pcm[f * 2 + 1].toInt() shl 8)).toShort().toInt()
        assertEquals(16384, sample(0))
        assertEquals(16384, sample(899))
        assertTrue(sample(999) in 0..200)
        assertTrue(sample(950) in 7000..9000)
    }
}
