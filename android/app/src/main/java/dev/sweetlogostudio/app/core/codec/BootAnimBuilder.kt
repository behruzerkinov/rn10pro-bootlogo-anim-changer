package dev.sweetlogostudio.app.core.codec

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import dev.sweetlogostudio.app.core.anim.AnimatedImageFrameSource
import dev.sweetlogostudio.app.core.anim.FrameSource
import dev.sweetlogostudio.app.core.anim.StillFrameSource
import dev.sweetlogostudio.app.core.anim.VideoFrameSource
import dev.sweetlogostudio.app.data.model.AnimEndMode
import dev.sweetlogostudio.app.data.model.FitMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class SourceInfo(
    val isAnimated: Boolean,
    val isVideo: Boolean,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val previewFrame: Bitmap?
)

data class BootAnimBuildResult(
    val zipFile: File,
    val previewJpeg: ByteArray,
    val frameCount: Int,
    val fps: Int,
    val mode: AnimEndMode,
    val sizeBytes: Long,
    val sha256: String
)

object BootAnimBuilder {
    const val TARGET_WIDTH = LogoFormat.BMP_WIDTH
    const val TARGET_HEIGHT = LogoFormat.BMP_HEIGHT
    const val JPEG_QUALITY = 85
    const val MAX_FRAMES = 1800
    const val MAX_VIDEO_DURATION_MS = 60_000L
    const val MAX_SAFE_ZIP_BYTES = 80L * 1024L * 1024L

    fun renderComposite(
        source: Bitmap,
        width: Int,
        height: Int,
        fit: FitMode,
        scalePct: Float,
        offXPct: Float,
        offYPct: Float,
        bgColor: Int,
        showFooter: Boolean,
        showGuides: Boolean
    ): Bitmap {
        val out = Bitmap.createBitmap(max(1, width), max(1, height), Bitmap.Config.ARGB_8888)
        renderCompositeInto(
            target = out,
            source = source,
            fit = fit,
            scalePct = scalePct,
            offXPct = offXPct,
            offYPct = offYPct,
            bgColor = bgColor,
            showFooter = showFooter,
            showGuides = showGuides
        )
        return out
    }

    fun renderCompositeInto(
        target: Bitmap,
        source: Bitmap,
        fit: FitMode,
        scalePct: Float,
        offXPct: Float,
        offYPct: Float,
        bgColor: Int,
        showFooter: Boolean,
        showGuides: Boolean
    ) {
        val width = target.width
        val height = target.height
        val canvas = Canvas(target)
        canvas.drawColor(bgColor)

        val kx = width.toFloat() / TARGET_WIDTH.toFloat()
        val ky = height.toFloat() / TARGET_HEIGHT.toFloat()
        val k = kx

        val sw = source.width.toFloat().coerceAtLeast(1f)
        val sh = source.height.toFloat().coerceAtLeast(1f)
        val baseScale = when (fit) {
            FitMode.Contain -> min(TARGET_WIDTH / sw, TARGET_HEIGHT / sh)
            FitMode.Cover -> max(TARGET_WIDTH / sw, TARGET_HEIGHT / sh)
            FitMode.Original -> 1f
        }
        val s = baseScale * (scalePct / 100f)
        val dw = sw * s
        val dh = sh * s
        val dx = (TARGET_WIDTH - dw) / 2f + (offXPct / 100f) * (TARGET_WIDTH / 2f)
        val dy = (TARGET_HEIGHT - dh) / 2f + (offYPct / 100f) * (TARGET_HEIGHT / 2f)

        val dstRect = RectF(dx * kx, dy * ky, (dx + dw) * kx, (dy + dh) * ky)
        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, null, dstRect, bmpPaint)

        if (showFooter) {
            drawFooter(canvas, width.toFloat(), k)
        }

        if (showGuides) {
            drawGuides(canvas, width.toFloat(), k)
        }
    }

    private fun drawFooter(canvas: Canvas, canvasWidth: Float, k: Float) {
        val y = 2265f * k
        val textSize = 40f * k
        val text = "Powered by android"

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFD6D6D6.toInt()
            this.textSize = textSize
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }

        val textWidth = textPaint.measureText(text)
        val headWidth = 52f * k
        val gap = 16f * k
        val x0 = (canvasWidth - (headWidth + gap + textWidth)) / 2f

        drawRobotHead(
            canvas = canvas,
            cx = x0 + headWidth / 2f,
            cy = y + headWidth * 0.28f,
            headWidth = headWidth
        )

        val baselineY = y - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(text, x0 + headWidth + gap, baselineY, textPaint)
    }

    private fun drawRobotHead(canvas: Canvas, cx: Float, cy: Float, headWidth: Float) {
        val r = headWidth / 2f
        val androidGreen = 0xFF3DDC84.toInt()

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = androidGreen
            style = Paint.Style.FILL
        }
        val domeRect = RectF(cx - r, cy - r, cx + r, cy + r)
        canvas.drawArc(domeRect, 180f, 180f, true, fillPaint)

        val antennaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = androidGreen
            style = Paint.Style.STROKE
            strokeWidth = max(2f, headWidth * 0.06f)
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(cx - r * 0.5f, cy - r * 0.86f, cx - r * 0.75f, cy - r * 1.25f, antennaPaint)
        canvas.drawLine(cx + r * 0.5f, cy - r * 0.86f, cx + r * 0.75f, cy - r * 1.25f, antennaPaint)

        val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.FILL
        }
        val eyeRadius = r * 0.11f
        canvas.drawCircle(cx - r * 0.42f, cy - r * 0.45f, eyeRadius, eyePaint)
        canvas.drawCircle(cx + r * 0.42f, cy - r * 0.45f, eyeRadius, eyePaint)
    }

    private fun drawGuides(canvas: Canvas, canvasWidth: Float, k: Float) {
        val statusBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x1AFFFFFF
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, 0f, canvasWidth, 96f * k, statusBarPaint)

        val punchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x8CFFFFFF.toInt()
            style = Paint.Style.STROKE
            strokeWidth = max(1.5f, 2f * k)
        }
        canvas.drawCircle(540f * k, 52f * k, 26f * k, punchPaint)
    }

    suspend fun loadSourceInfo(
        context: Context,
        uri: Uri,
        name: String
    ): SourceInfo = withContext(Dispatchers.IO) {
        FrameSource.open(context, uri, name).use { src ->
            val frame0 = src.frameAt(0L)
            when (src) {
                is VideoFrameSource -> SourceInfo(
                    isAnimated = src.durationMs > 0L,
                    isVideo = true,
                    width = frame0.width,
                    height = frame0.height,
                    durationMs = src.durationMs,
                    previewFrame = frame0
                )
                is AnimatedImageFrameSource -> SourceInfo(
                    isAnimated = true,
                    isVideo = false,
                    width = frame0.width,
                    height = frame0.height,
                    durationMs = src.durationMs,
                    previewFrame = frame0
                )
                is StillFrameSource -> SourceInfo(
                    isAnimated = false,
                    isVideo = false,
                    width = frame0.width,
                    height = frame0.height,
                    durationMs = 0L,
                    previewFrame = frame0
                )
            }
        }
    }

    suspend fun extractFrameAt(
        context: Context,
        uri: Uri,
        timeMs: Long
    ): Bitmap = withContext(Dispatchers.IO) {
        FrameSource.open(context, uri).use { it.frameAt(timeMs) }
    }

    suspend fun buildBootAnimationZip(
        context: Context,
        sourceUri: Uri,
        startMs: Long,
        durationSec: Float,
        fps: Int,
        endMode: AnimEndMode,
        fit: FitMode,
        scalePct: Float,
        offXPct: Float,
        offYPct: Float,
        bgColor: Int,
        showFooter: Boolean,
        outZipFile: File,
        onProgress: (Float, Bitmap?) -> Unit = { _, _ -> }
    ): BootAnimBuildResult = withContext(Dispatchers.IO) {
        val safeFps = fps.coerceIn(1, 120)
        val totalFrames = max(1, (durationSec * safeFps).roundToInt()).coerceAtMost(MAX_FRAMES)

        var openedSource: FrameSource? = null

        outZipFile.parentFile?.mkdirs()
        val tmpZip = File(outZipFile.parentFile, "${outZipFile.name}.tmp.${System.nanoTime()}")
        val batchSize = 4
        val compositePool = Array(batchSize) {
            Bitmap.createBitmap(TARGET_WIDTH, TARGET_HEIGHT, Bitmap.Config.ARGB_8888)
        }
        var firstPreviewJpeg: ByteArray? = null
        var lastFrameJpeg: ByteArray? = null

        try {
            val frameSource = FrameSource.open(context, sourceUri).also { openedSource = it }
            if (frameSource is StillFrameSource || frameSource.durationMs <= 0L) {
                throw IllegalStateException("Could not read animation frames")
            }
            val descText = when (endMode) {
                AnimEndMode.Loop -> "$TARGET_WIDTH $TARGET_HEIGHT $safeFps\np 0 0 part0\n"
                AnimEndMode.Hold -> "$TARGET_WIDTH $TARGET_HEIGHT $safeFps\nc 1 0 part0\np 0 0 part1\n"
            }.toByteArray(StandardCharsets.UTF_8)

            ZipOutputStream(BufferedOutputStream(FileOutputStream(tmpZip), 65536)).use { zos ->
                writeStoredZipEntry(zos, "desc.txt", descText)
                var writtenBytes = descText.size.toLong()
                val previewStep = max(1, totalFrames / 60)

                var base = 0
                while (base < totalFrames) {
                    coroutineContext.ensureActive()
                    val count = min(batchSize, totalFrames - base)
                    val rawFrames = ArrayList<Bitmap>(count)
                    for (k in 0 until count) {
                        val frameTimeMs = startMs + (((base + k) * 1000.0) / safeFps).toLong()
                        rawFrames.add(frameSource.frameAt(frameTimeMs))
                    }

                    val encodedBatch = (0 until count).map { k ->
                        async(Dispatchers.Default) {
                            val bmp = compositePool[k]
                            val raw = rawFrames[k]
                            try {
                                renderCompositeInto(
                                    target = bmp,
                                    source = raw,
                                    fit = fit,
                                    scalePct = scalePct,
                                    offXPct = offXPct,
                                    offYPct = offYPct,
                                    bgColor = bgColor,
                                    showFooter = showFooter,
                                    showGuides = false
                                )
                            } finally {
                                if (!raw.isRecycled) raw.recycle()
                            }
                            val baos = ByteArrayOutputStream(256 * 1024)
                            bmp.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, baos)
                            val bytes = baos.toByteArray()
                            val idx = base + k
                            val uiThumb = if (idx == 0 || idx == totalFrames - 1 || idx % previewStep == 0) {
                                Bitmap.createScaledBitmap(bmp, 270, 600, true)
                            } else {
                                null
                            }
                            bytes to uiThumb
                        }
                    }.awaitAll()

                    for (k in 0 until count) {
                        val i = base + k
                        val (frameBytes, uiThumb) = encodedBatch[k]
                        writtenBytes += frameBytes.size
                        if (writtenBytes > MAX_SAFE_ZIP_BYTES) {
                            uiThumb?.recycle()
                            throw IllegalStateException(
                                "Animation exceeds 80 MB safe RAM limit — shorten duration or lower FPS"
                            )
                        }

                        if (i == 0) {
                            val thumb = Bitmap.createScaledBitmap(compositePool[0], 270, 600, true)
                            val thumbOut = ByteArrayOutputStream(32 * 1024)
                            thumb.compress(Bitmap.CompressFormat.JPEG, 86, thumbOut)
                            firstPreviewJpeg = thumbOut.toByteArray()
                            if (thumb !== compositePool[0]) thumb.recycle()
                        }
                        lastFrameJpeg = frameBytes

                        val entryName = String.format(Locale.US, "part0/%05d.jpg", i)
                        writeStoredZipEntry(zos, entryName, frameBytes)

                        val fraction = (i + 1).toFloat() / totalFrames.toFloat()
                        onProgress(fraction, uiThumb)
                    }
                    base += count
                }

                if (endMode == AnimEndMode.Hold && lastFrameJpeg != null) {
                    writeStoredZipEntry(zos, "part1/00000.jpg", lastFrameJpeg)
                }
                zos.finish()
            }

            if (outZipFile.exists() && !outZipFile.delete()) {
                throw IllegalStateException("Cannot overwrite ${outZipFile.absolutePath}")
            }
            if (!tmpZip.renameTo(outZipFile)) {
                tmpZip.copyTo(outZipFile, overwrite = true)
                tmpZip.delete()
            }

            val sha = LogoFormat.sha256Hex(outZipFile)
            BootAnimBuildResult(
                zipFile = outZipFile,
                previewJpeg = firstPreviewJpeg ?: lastFrameJpeg ?: ByteArray(0),
                frameCount = totalFrames,
                fps = safeFps,
                mode = endMode,
                sizeBytes = outZipFile.length(),
                sha256 = sha
            )
        } catch (t: Throwable) {
            tmpZip.delete()
            throw t
        } finally {
            runCatching { openedSource?.close() }
            compositePool.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    private fun writeStoredZipEntry(zos: ZipOutputStream, name: String, data: ByteArray) {
        val crc = CRC32().apply { update(data) }.value
        val entry = ZipEntry(name).apply {
            method = ZipEntry.STORED
            size = data.size.toLong()
            compressedSize = data.size.toLong()
            this.crc = crc
        }
        zos.putNextEntry(entry)
        zos.write(data)
        zos.closeEntry()
    }
}
