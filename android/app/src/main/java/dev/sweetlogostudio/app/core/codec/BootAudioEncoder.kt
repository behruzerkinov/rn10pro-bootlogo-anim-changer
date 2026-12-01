package dev.sweetlogostudio.app.core.codec

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import dev.sweetlogostudio.app.core.log.StudioLog
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Decodes any audio file Android can play (MP3, OGG, M4A, WAV …) into the 16-bit PCM WAV the boot
 * animation needs. Long files are cut at [MAX_MS] with a short fade, since the clip only plays
 * while the animation is on screen.
 */
object BootAudioEncoder {
    const val MAX_MS = 20_000L
    private const val TIMEOUT_US = 10_000L

    data class Wav(val bytes: ByteArray, val sampleRate: Int, val channels: Int, val durationMs: Long)

    fun encode(input: File, maxMs: Long = MAX_MS): Wav {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(input.absolutePath)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("No audio track in ${input.name}")
            extractor.selectTrack(track)
            val inFormat = extractor.getTrackFormat(track)
            val mime = inFormat.getString(MediaFormat.KEY_MIME)!!
            inFormat.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inFormat, null, null, 0)
            codec.start()

            var sampleRate = inFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = inFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val pcm = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var maxBytes = Long.MAX_VALUE

            while (!outputDone) {
                if (!inputDone) {
                    val inIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                    if (inIndex >= 0) {
                        val buf = codec.getInputBuffer(inIndex)!!
                        val n = extractor.readSampleData(buf, 0)
                        if (n < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIndex, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIndex = codec.dequeueOutputBuffer(info, TIMEOUT_US)
                when {
                    outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = codec.outputFormat
                        sampleRate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        if (f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            f.getInteger(MediaFormat.KEY_PCM_ENCODING) != AudioFormat.ENCODING_PCM_16BIT
                        ) error("Decoder gives no 16-bit PCM for ${input.name}")
                    }
                    outIndex >= 0 -> {
                        val buf = codec.getOutputBuffer(outIndex)
                        if (buf != null && info.size > 0) {
                            val chunk = ByteArray(info.size)
                            buf.position(info.offset)
                            buf.get(chunk)
                            pcm.write(chunk)
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                        if (maxBytes == Long.MAX_VALUE && sampleRate > 0) {
                            maxBytes = sampleRate.toLong() * channels * 2 * maxMs / 1000
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0 || pcm.size() >= maxBytes) {
                            outputDone = true
                        }
                    }
                }
            }

            var data = pcm.toByteArray()
            val cut = data.size > maxBytes
            if (cut) data = data.copyOf(maxBytes.toInt())
            // The player only takes mono or stereo.
            if (channels > 2) {
                data = downmixToStereo(data, channels)
                channels = 2
            }
            val frameBytes = channels * 2
            data = data.copyOf(data.size - data.size % frameBytes)
            if (cut) WavFormat.fadeOutTail(data, sampleRate, channels)
            if (data.isEmpty()) error("${input.name} decoded to silence")
            val durationMs = data.size.toLong() * 1000 / (sampleRate.toLong() * frameBytes)
            StudioLog.i(
                "sound",
                "decoded ${input.name} ($mime) -> WAV ${sampleRate}Hz ${channels}ch ${durationMs}ms ${data.size / 1024}KB" +
                    if (cut) " (cut at ${maxMs}ms)" else "",
            )
            return Wav(WavFormat.header(sampleRate, channels, data.size) + data, sampleRate, channels, durationMs)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /** Keeps the first two channels of interleaved 16-bit PCM. */
    private fun downmixToStereo(data: ByteArray, channels: Int): ByteArray {
        val inFrame = channels * 2
        val frames = data.size / inFrame
        val out = ByteArray(frames * 4)
        for (f in 0 until frames) System.arraycopy(data, f * inFrame, out, f * 4, 4)
        return out
    }
}
