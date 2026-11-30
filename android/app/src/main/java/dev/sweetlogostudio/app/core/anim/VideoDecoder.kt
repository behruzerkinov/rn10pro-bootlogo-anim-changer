package dev.sweetlogostudio.app.core.anim

import android.content.Context
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import java.util.concurrent.ConcurrentLinkedQueue
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** This video needs the slower system frame reader (HDR, or a layout the fast path does not read). */
internal class FastDecodeUnsupported(reason: String, cause: Throwable? = null) : Exception(reason, cause)

/** Plane buffers handed back after conversion, so a long video does not allocate one per frame. */
internal class PlanePool {
    private val free = ConcurrentLinkedQueue<ByteArray>()

    fun take(size: Int): ByteArray = free.poll()?.takeIf { it.size == size } ?: ByteArray(size)

    fun give(frame: YuvFrame) {
        free.add(frame.y.data)
        free.add(frame.u.data)
        free.add(frame.v.data)
    }
}

private const val DEQUEUE_US = 5_000L
private const val STALL_MS = 10_000L

/**
 * Reads a video once, front to back, on the hardware decoder. Seeking to every frame separately (as
 * MediaMetadataRetriever does) decodes from the last key frame again each time; this decodes each
 * source frame at most once.
 */
internal class SequentialVideoDecoder(context: Context, uri: Uri) : AutoCloseable {
    private val extractor = MediaExtractor()
    private val trackFormat: MediaFormat

    /** Degrees to turn the decoded picture clockwise. */
    val rotation: Int

    /** The coded size, before turning. */
    val width: Int
    val height: Int

    /** Roughly what one copied frame takes in memory; used to bound how many are in flight. */
    val frameBytes: Long get() = width.toLong() * height * 2

    init {
        try {
            extractor.setDataSource(context, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: throw FastDecodeUnsupported("no video track")
            extractor.selectTrack(track)
            trackFormat = extractor.getTrackFormat(track)
            width = trackFormat.getInteger(MediaFormat.KEY_WIDTH)
            height = trackFormat.getInteger(MediaFormat.KEY_HEIGHT)
            rotation = (trackFormat.intOr(MediaFormat.KEY_ROTATION, 0) % 360 + 360) % 360
            rejectHdr(trackFormat)
        } catch (t: Throwable) {
            extractor.release()
            throw t
        }
    }

    /**
     * Calls [emit] in time order with each source frame that is closest to one or more of
     * [targetsUs] (which must not decrease), and the indices of those targets. The frame's buffers
     * come from [pool]; the receiver gives them back.
     */
    suspend fun decode(
        targetsUs: LongArray,
        pool: PlanePool,
        beforeCopy: suspend () -> Unit,
        emit: suspend (YuvFrame, YuvColor, IntRange) -> Unit,
    ) {
        if (targetsUs.isEmpty()) return
        val selector = FrameSelector(targetsUs)
        extractor.seekTo(targetsUs.first(), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val mime = trackFormat.getString(MediaFormat.KEY_MIME)!!
        val codec = MediaCodec.createDecoderByType(mime)
        try {
            trackFormat.setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible,
            )
            codec.configure(trackFormat, null, null, 0)
            codec.start()
            var color = colorOf(trackFormat, height)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            // The newest decoded frame: kept until the next one's time says which outputs are its.
            var held = -1
            var heldPts = 0L
            var lastProgress = SystemClock.elapsedRealtime()

            suspend fun hand(index: Int, range: IntRange) {
                if (range.isEmpty()) return
                beforeCopy()
                val image = codec.getOutputImage(index) ?: throw FastDecodeUnsupported("decoder gave no image")
                val frame = image.use { copyOf(it, pool) }
                emit(frame, color, range)
            }

            while (!selector.done) {
                currentCoroutineContext().ensureActive()
                if (!inputDone) {
                    val slot = codec.dequeueInputBuffer(0)
                    if (slot >= 0) {
                        val buffer = codec.getInputBuffer(slot)!!
                        val size = extractor.readSampleData(buffer, 0)
                        if (size < 0) {
                            codec.queueInputBuffer(slot, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(slot, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                        lastProgress = SystemClock.elapsedRealtime()
                    }
                }

                val out = codec.dequeueOutputBuffer(info, DEQUEUE_US)
                if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val format = codec.outputFormat
                    rejectHdr(format)
                    color = colorOf(format, height, color)
                } else if (out >= 0) {
                    lastProgress = SystemClock.elapsedRealtime()
                    val end = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    if (info.size > 0) {
                        if (held >= 0) {
                            hand(held, selector.claim(heldPts, info.presentationTimeUs))
                            codec.releaseOutputBuffer(held, false)
                        }
                        held = out
                        heldPts = info.presentationTimeUs
                    } else {
                        codec.releaseOutputBuffer(out, false)
                    }
                    if (end) {
                        if (held < 0) throw FastDecodeUnsupported("no frames decoded")
                        hand(held, selector.claim(heldPts, null))
                        break
                    }
                } else if (SystemClock.elapsedRealtime() - lastProgress > STALL_MS) {
                    throw FastDecodeUnsupported("decoder stalled")
                }
            }
        } finally {
            runCatching { codec.stop() }
            codec.release()
        }
    }

    override fun close() {
        extractor.release()
    }

    private fun copyOf(image: Image, pool: PlanePool): YuvFrame {
        if (image.planes.size != 3) throw FastDecodeUnsupported("unexpected image layout")
        val crop = image.cropRect
        fun plane(index: Int): YuvPlane {
            val source = image.planes[index]
            val buffer = source.buffer
            val bytes = pool.take(buffer.remaining())
            buffer.get(bytes)
            return YuvPlane(bytes, source.rowStride, source.pixelStride)
        }
        // The Y plane is one byte per pixel; anything else is a 10-bit layout.
        if (image.planes[0].pixelStride != 1) throw FastDecodeUnsupported("not an 8-bit picture")
        return YuvFrame(crop.width(), crop.height(), crop.left, crop.top, plane(0), plane(1), plane(2))
    }

    private fun rejectHdr(format: MediaFormat) {
        val transfer = format.intOr(MediaFormat.KEY_COLOR_TRANSFER, 0)
        if (transfer == MediaFormat.COLOR_TRANSFER_ST2084 || transfer == MediaFormat.COLOR_TRANSFER_HLG) {
            throw FastDecodeUnsupported("HDR video needs tone mapping")
        }
    }

    private fun colorOf(format: MediaFormat, height: Int, fallback: YuvColor? = null): YuvColor {
        val standard = when (format.intOr(MediaFormat.KEY_COLOR_STANDARD, 0)) {
            MediaFormat.COLOR_STANDARD_BT709 -> YuvStandard.Bt709
            MediaFormat.COLOR_STANDARD_BT601_PAL, MediaFormat.COLOR_STANDARD_BT601_NTSC -> YuvStandard.Bt601
            MediaFormat.COLOR_STANDARD_BT2020 -> YuvStandard.Bt2020
            // Untagged video: the usual rule is HD means BT.709.
            else -> fallback?.standard ?: if (height >= 720) YuvStandard.Bt709 else YuvStandard.Bt601
        }
        val full = when (format.intOr(MediaFormat.KEY_COLOR_RANGE, 0)) {
            MediaFormat.COLOR_RANGE_FULL -> true
            MediaFormat.COLOR_RANGE_LIMITED -> false
            else -> fallback?.fullRange ?: false
        }
        return YuvColor(standard, full)
    }

    private fun MediaFormat.intOr(key: String, missing: Int): Int =
        if (containsKey(key)) runCatching { getInteger(key) }.getOrDefault(missing) else missing
}
