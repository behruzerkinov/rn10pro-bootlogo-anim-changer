package dev.sweetlogostudio.app.core.codec

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Android's boot animation plays a sound only when the zip carries one: a 16-bit PCM WAV named
 * `audio.wav` inside a part folder, which starts with that part. This builds the zip the phone
 * actually boots with from an animation (custom or the ROM's own) and an optional sound.
 */
object BootZipComposer {
    const val AUDIO_NAME = "audio.wav"

    /** The folder of the first part line in desc.txt (`p|c|f COUNT PAUSE FOLDER ...`). */
    fun firstPartFolder(desc: String): String? =
        desc.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .drop(1) // first line is "WIDTH HEIGHT FPS"
            .map { it.split(Regex("\\s+")) }
            .firstOrNull { it.size >= 4 && it[0] in setOf("p", "c", "f") }
            ?.get(3)
            ?.trim('/')
            ?.takeIf { it.isNotEmpty() && !it.contains("..") }

    data class Result(val partFolder: String?, val entries: Int, val droppedAudio: Int, val addedAudio: Boolean)

    /**
     * Copies [source] into [target] with every entry STORED (the boot animation can't read compressed
     * entries). With [wav], any `audio.wav` already in the zip is dropped and [wav] goes into the
     * first part, so exactly one sound plays.
     */
    fun compose(source: File, wav: ByteArray?, target: File): Result {
        target.parentFile?.mkdirs()
        ZipFile(source).use { zip ->
            val descEntry = zip.getEntry("desc.txt") ?: error("Not a boot animation: desc.txt is missing")
            val desc = zip.getInputStream(descEntry).use { it.readBytes() }.toString(Charsets.UTF_8)
            val folder = firstPartFolder(desc)
            if (wav != null && folder == null) error("desc.txt names no part to attach the sound to")
            var copied = 0
            var dropped = 0
            ZipOutputStream(BufferedOutputStream(FileOutputStream(target), 1 shl 16)).use { zos ->
                for (entry in zip.entries()) {
                    if (entry.isDirectory) continue
                    val isAudio = entry.name.substringAfterLast('/') == AUDIO_NAME
                    if (wav != null && isAudio) {
                        dropped++
                        continue
                    }
                    val bytes = zip.getInputStream(entry).use { it.readBytes() }
                    writeStored(zos, entry.name, bytes)
                    copied++
                }
                if (wav != null) writeStored(zos, "$folder/$AUDIO_NAME", wav)
            }
            return Result(folder, copied, dropped, wav != null)
        }
    }

    private fun writeStored(zos: ZipOutputStream, name: String, data: ByteArray) {
        val crc = CRC32().apply { update(data) }
        val entry = ZipEntry(name).apply {
            method = ZipEntry.STORED
            size = data.size.toLong()
            compressedSize = data.size.toLong()
            this.crc = crc.value
            time = 0L
        }
        zos.putNextEntry(entry)
        zos.write(data)
        zos.closeEntry()
    }
}

/** RIFF/WAVE writer for 16-bit PCM, the only kind the boot animation's player accepts. */
object WavFormat {
    const val HEADER_BYTES = 44

    fun header(sampleRate: Int, channels: Int, dataBytes: Int): ByteArray {
        require(channels == 1 || channels == 2) { "Boot audio must be mono or stereo" }
        val blockAlign = channels * 2
        return ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataBytes)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1) // PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(sampleRate * blockAlign)
            putShort(blockAlign.toShort())
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataBytes)
        }.array()
    }

    /** Reads back (sampleRate, channels, dataBytes) from a header this object wrote, or null. */
    fun parse(bytes: ByteArray): Triple<Int, Int, Int>? {
        if (bytes.size < HEADER_BYTES) return null
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        fun tag(at: Int) = String(bytes, at, 4, Charsets.US_ASCII)
        if (tag(0) != "RIFF" || tag(8) != "WAVE" || tag(12) != "fmt " || tag(36) != "data") return null
        if (b.getShort(20).toInt() != 1 || b.getShort(34).toInt() != 16) return null
        return Triple(b.getInt(24), b.getShort(22).toInt(), b.getInt(40))
    }

    /** Fades the last [fadeMs] of 16-bit PCM out to silence, in place, so a cut clip doesn't click. */
    fun fadeOutTail(pcm: ByteArray, sampleRate: Int, channels: Int, fadeMs: Int = 400) {
        val frameBytes = channels * 2
        val frames = pcm.size / frameBytes
        val fadeFrames = (sampleRate.toLong() * fadeMs / 1000).toInt().coerceAtMost(frames)
        if (fadeFrames <= 0) return
        val start = frames - fadeFrames
        for (f in start until frames) {
            val gain = (frames - f).toFloat() / fadeFrames
            for (c in 0 until channels) {
                val i = f * frameBytes + c * 2
                val s = ((pcm[i].toInt() and 0xFF) or (pcm[i + 1].toInt() shl 8)).toShort()
                val v = (s * gain).toInt()
                pcm[i] = (v and 0xFF).toByte()
                pcm[i + 1] = ((v shr 8) and 0xFF).toByte()
            }
        }
    }
}
