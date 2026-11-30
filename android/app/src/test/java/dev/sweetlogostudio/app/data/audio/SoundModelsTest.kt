package dev.sweetlogostudio.app.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundModelsTest {

    @Test
    fun formatDuration_handlesZeroAndNegative() {
        assertEquals("0:00", formatDuration(0L))
        assertEquals("0:00", formatDuration(-500L))
    }

    @Test
    fun formatDuration_formatsSecondsAndMinutes() {
        assertEquals("0:05", formatDuration(5000L))
        assertEquals("0:45", formatDuration(45000L))
        assertEquals("1:00", formatDuration(60000L))
        assertEquals("2:34", formatDuration(154000L))
        assertEquals("10:05", formatDuration(605000L))
    }

    @Test
    fun formatAudioSize_formatsBytesCorrectly() {
        assertEquals("0 KB", formatAudioSize(0L))
        assertEquals("0 KB", formatAudioSize(-10L))
        assertEquals("500.0 KB", formatAudioSize(512000L))
        assertEquals("1.0 MB", formatAudioSize(1048576L))
        assertEquals("3.5 MB", formatAudioSize((3.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun soundFormat_detectsExtensionsProperly() {
        assertEquals(SoundFormat.Mp3, SoundFormat.fromFileName("test.mp3"))
        assertEquals(SoundFormat.Wav, SoundFormat.fromFileName("startup.wav"))
        assertEquals(SoundFormat.M4a, SoundFormat.fromFileName("jingle.m4a"))
        assertEquals(SoundFormat.M4a, SoundFormat.fromFileName("audio.aac"))
        assertEquals(SoundFormat.Ogg, SoundFormat.fromFileName("poweron.ogg"))
        assertEquals(SoundFormat.Mp3, SoundFormat.fromFileName("unknown.bin"))
    }

    @Test
    fun playbackState_computesRemainingTime() {
        val state = PlaybackState(
            currentPositionMs = 15000L,
            durationMs = 45000L,
            isPlaying = true,
        )
        assertEquals("0:15", state.positionFormatted)
        assertEquals("-0:30", state.remainingFormatted)
    }

    @Test
    fun soundItem_formattedProperties() {
        val item = SoundItem(
            id = "test_1",
            title = "Pixel Chord",
            format = SoundFormat.Wav,
            durationMs = 2800L,
            fileSize = 256 * 1024L,
        )
        assertEquals("0:02", item.durationFormatted)
        assertEquals("256.0 KB", item.sizeFormatted)
    }
}
