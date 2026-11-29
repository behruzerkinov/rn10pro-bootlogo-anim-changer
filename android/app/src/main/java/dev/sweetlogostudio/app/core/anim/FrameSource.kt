package dev.sweetlogostudio.app.core.anim

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.github.penfeizhou.animation.decode.FrameSeqDecoder
import com.github.penfeizhou.animation.gif.decode.GifDecoder
import com.github.penfeizhou.animation.loader.ByteBufferLoader
import com.github.penfeizhou.animation.webp.decode.WebPDecoder
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.Locale

enum class MediaKind { Video, AnimatedGif, AnimatedWebp, Image }

/** Decides what a file really is from its header, falling back to MIME / extension for containers. */
fun sniffMediaKind(header: ByteArray, mime: String, ext: String): MediaKind {
    fun ascii(off: Int, len: Int): String =
        if (header.size >= off + len) String(header, off, len, StandardCharsets.US_ASCII) else ""
    if (ascii(0, 3) == "GIF") return MediaKind.AnimatedGif
    if (ascii(0, 4) == "RIFF" && ascii(8, 4) == "WEBP") {
        // VP8X flags byte (offset 20), animation bit = 0x02
        val animated = ascii(12, 4) == "VP8X" && header.size > 20 &&
            (header[20].toInt() and 0x02) != 0
        return if (animated) MediaKind.AnimatedWebp else MediaKind.Image
    }
    if (ascii(4, 4) == "ftyp") return MediaKind.Video
    if (header.size >= 4 && header[0] == 0x1A.toByte() && header[1] == 0x45.toByte() &&
        header[2] == 0xDF.toByte() && header[3] == 0xA3.toByte()
    ) return MediaKind.Video
    if (mime.startsWith("video/") || ext in VIDEO_EXTS) return MediaKind.Video
    return MediaKind.Image
}

private val VIDEO_EXTS = setOf("mp4", "m4v", "webm", "mkv", "mov", "3gp")

/** Produces frames at a time offset. Returned bitmaps are owned (and may be recycled) by the caller. */
sealed interface FrameSource : AutoCloseable {
    /** 0 for still images. */
    val durationMs: Long
    fun frameAt(timeMs: Long): Bitmap

    companion object {
        fun open(context: Context, uri: Uri, name: String? = null): FrameSource {
            val mime = context.contentResolver.getType(uri)?.lowercase(Locale.US).orEmpty()
            val ext = (name ?: uri.lastPathSegment).orEmpty().substringAfterLast('.', "").lowercase(Locale.US)
            val header = readHeader(context, uri)
            return when (sniffMediaKind(header, mime, ext)) {
                MediaKind.Video -> VideoFrameSource(context, uri)
                MediaKind.AnimatedGif, MediaKind.AnimatedWebp -> {
                    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: error("Cannot read $uri")
                    val kind = sniffMediaKind(header, mime, ext)
                    // A one-frame GIF is just a still image.
                    AnimatedImageFrameSource.tryOpen(bytes, kind == MediaKind.AnimatedWebp)
                        ?: StillFrameSource(context, uri)
                }
                MediaKind.Image -> StillFrameSource(context, uri)
            }
        }

        private fun readHeader(context: Context, uri: Uri): ByteArray =
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buf = ByteArray(32)
                var n = 0
                while (n < buf.size) {
                    val r = input.read(buf, n, buf.size - n)
                    if (r < 0) break
                    n += r
                }
                buf.copyOf(n)
            } ?: ByteArray(0)
    }
}

class VideoFrameSource(context: Context, uri: Uri) : FrameSource {
    private val retriever = MediaMetadataRetriever()

    override val durationMs: Long

    init {
        try {
            try {
                retriever.setDataSource(context, uri)
            } catch (first: Throwable) {
                val ok = runCatching {
                    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                        retriever.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    } ?: error("no descriptor")
                }.isSuccess
                if (!ok) throw first
            }
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        } catch (t: Throwable) {
            runCatching { retriever.release() }
            throw t
        }
    }

    override fun frameAt(timeMs: Long): Bitmap {
        val timeUs = timeMs.coerceAtLeast(0L) * 1000L
        val raw = retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST, 1080, 2400)
            ?: retriever.getScaledFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 1080, 2400)
            ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            ?: throw IllegalStateException("Could not read animation frames")
        return toSoftwareArgb(raw)
    }

    override fun close() {
        runCatching { retriever.release() }
    }
}

/** Forward-only frame stepping over the library decoder (its public getFrameBitmap replays from frame 0). */
internal interface SeqStepper {
    /** Per-frame delays in ms, available after construction. */
    val delays: List<Int>
    /** Composites frame [index] on top of the previously rendered one (index 0 starts fresh). Caller owns the bitmap. */
    fun render(index: Int): Bitmap
}

private class WebPStepper(loader: ByteBufferLoader, listener: FrameSeqDecoder.RenderListener) :
    WebPDecoder(loader, listener), SeqStepper {
    override var delays: List<Int> = emptyList()
    fun prepare(loader: ByteBufferLoader) {
        // First call initialises canvas/buffers, then the library clears its frame list; re-read it.
        getFrameBitmap(0)?.recycle() ?: throw IllegalStateException("Could not read animation frames")
        read(getReader(loader.obtain()))
        delays = frames.map { it.frameDuration }
    }
    override fun render(index: Int): Bitmap {
        frameIndex = index
        renderFrame(frames[index])
        frameBuffer.rewind()
        val bmp = Bitmap.createBitmap(bounds.width() / sampleSize, bounds.height() / sampleSize, Bitmap.Config.ARGB_8888)
        bmp.copyPixelsFromBuffer(frameBuffer)
        return bmp
    }
}

private class GifStepper(loader: ByteBufferLoader, listener: FrameSeqDecoder.RenderListener) :
    GifDecoder(loader, listener), SeqStepper {
    override var delays: List<Int> = emptyList()
    fun prepare(loader: ByteBufferLoader) {
        getFrameBitmap(0)?.recycle() ?: throw IllegalStateException("Could not read animation frames")
        read(getReader(loader.obtain()))
        delays = frames.map { it.frameDuration }
    }
    override fun render(index: Int): Bitmap {
        frameIndex = index
        renderFrame(frames[index])
        frameBuffer.rewind()
        val bmp = Bitmap.createBitmap(bounds.width() / sampleSize, bounds.height() / sampleSize, Bitmap.Config.ARGB_8888)
        bmp.copyPixelsFromBuffer(frameBuffer)
        return bmp
    }
}

class AnimatedImageFrameSource private constructor(
    private val stepper: SeqStepper
) : FrameSource {
    private val delays = stepper.delays
    /** Cumulative end time (ms) of each frame, using browser-style delay flooring. */
    private val ends: LongArray = LongArray(delays.size).also { arr ->
        var t = 0L
        delays.forEachIndexed { i, d -> t += effectiveFrameDelayMs(d); arr[i] = t }
    }
    override val durationMs: Long = ends.last()
    val frameCount: Int get() = delays.size

    private var current = -1
    /** Cached render of [current]; owned by this source. Callers receive one copy per frameAt. */
    private var cache: Bitmap? = null

    override fun frameAt(timeMs: Long): Bitmap {
        val target = frameIndexAt(timeMs, ends)
        if (target != current || cache == null) {
            var last: Bitmap? = null
            for (i in framesToRender(current, target)) {
                last?.recycle()
                last = stepper.render(i)
            }
            cache?.recycle()
            cache = last ?: throw IllegalStateException("Could not read animation frames")
            current = target
        }
        return cache!!.copy(Bitmap.Config.ARGB_8888, false)
    }

    override fun close() {
        cache?.recycle()
        cache = null
    }

    companion object {
        /** Null when the file decodes to fewer than 2 frames (a still). Throws when it cannot be decoded at all. */
        fun tryOpen(bytes: ByteArray, isWebp: Boolean): AnimatedImageFrameSource? {
            val loader = object : ByteBufferLoader() {
                override fun getByteBuffer(): ByteBuffer = ByteBuffer.wrap(bytes)
            }
            val noop = object : FrameSeqDecoder.RenderListener {
                override fun onStart() {}
                override fun onRender(byteBuffer: ByteBuffer) {}
                override fun onEnd() {}
            }
            val stepper: SeqStepper = if (isWebp) {
                WebPStepper(loader, noop).also { it.prepare(loader) }
            } else {
                GifStepper(loader, noop).also { it.prepare(loader) }
            }
            if (stepper.delays.size < 2) return null
            return AnimatedImageFrameSource(stepper)
        }
    }
}

class StillFrameSource(context: Context, uri: Uri) : FrameSource {
    private val bitmap: Bitmap = decodeStill(context, uri)
    override val durationMs: Long = 0L
    override fun frameAt(timeMs: Long): Bitmap = bitmap.copy(Bitmap.Config.ARGB_8888, false)
    override fun close() {
        if (!bitmap.isRecycled) bitmap.recycle()
    }

    private companion object {
        fun decodeStill(context: Context, uri: Uri): Bitmap {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val src = ImageDecoder.createSource(context.contentResolver, uri)
                return toSoftwareArgb(ImageDecoder.decodeBitmap(src) { d, _, _ ->
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                })
            }
            val raw = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                ?: error("Cannot decode image")
            return toSoftwareArgb(raw)
        }
    }
}

internal fun toSoftwareArgb(bitmap: Bitmap): Bitmap {
    val hardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE
    if (!hardware && bitmap.config == Bitmap.Config.ARGB_8888) return bitmap
    val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false)
    bitmap.recycle()
    return copy
}
