package dev.sweetlogostudio.app.core.anim

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** One plane of a YUV 4:2:0 picture as the decoder lays it out. */
internal class YuvPlane(val data: ByteArray, val rowStride: Int, val pixelStride: Int)

/** A decoded picture. [width] x [height] is the visible part, which starts at the crop corner. */
internal class YuvFrame(
    val width: Int,
    val height: Int,
    val cropLeft: Int,
    val cropTop: Int,
    val y: YuvPlane,
    val u: YuvPlane,
    val v: YuvPlane,
)

internal enum class YuvStandard(val kr: Float, val kb: Float) {
    Bt601(0.299f, 0.114f),
    Bt709(0.2126f, 0.0722f),
    Bt2020(0.2627f, 0.0593f),
}

internal data class YuvColor(val standard: YuvStandard, val fullRange: Boolean)

/** The largest size with the aspect of [w] x [h] that fits the box, never larger than the source. */
internal fun fitWithin(w: Int, h: Int, maxW: Int, maxH: Int): Pair<Int, Int> {
    val scale = min(1f, min(maxW.toFloat() / w, maxH.toFloat() / h))
    return max(1, (w * scale).roundToInt()) to max(1, (h * scale).roundToInt())
}

private const val SHIFT = 16
private const val HALF = 1 shl (SHIFT - 1)

/**
 * Converts [frame] to opaque ARGB, turned [rotation] degrees clockwise and scaled to [outW] x [outH]
 * (the size after turning). Shrinking blends neighbouring pixels. [out] holds at least outW * outH.
 */
internal fun yuvToArgb(frame: YuvFrame, color: YuvColor, rotation: Int, outW: Int, outH: Int, out: IntArray) {
    val turned = rotation == 90 || rotation == 270
    // The output size in the source's own orientation; rows are walked in that order.
    val w = if (turned) outH else outW
    val h = if (turned) outW else outH

    val kr = color.standard.kr
    val kb = color.standard.kb
    val kg = 1f - kr - kb
    val lumaScale = if (color.fullRange) 1f else 255f / 219f
    val chromaScale = if (color.fullRange) 1f else 255f / 224f
    val lumaOffset = if (color.fullRange) 0 else 16
    fun fixed(value: Float) = (value * (1 shl SHIFT)).roundToInt()
    val lumaK = fixed(lumaScale)
    val rv = fixed(chromaScale * 2f * (1f - kr))
    val bu = fixed(chromaScale * 2f * (1f - kb))
    val gu = fixed(chromaScale * 2f * kb * (1f - kb) / kg)
    val gv = fixed(chromaScale * 2f * kr * (1f - kr) / kg)

    // For each output column, the two source columns it blends and the weight (0..256) of the second.
    val x0 = IntArray(w)
    val x1 = IntArray(w)
    val xWeight = IntArray(w)
    sampleAxis(w, frame.width, x0, x1, xWeight)
    val y0 = IntArray(h)
    val y1 = IntArray(h)
    val yWeight = IntArray(h)
    sampleAxis(h, frame.height, y0, y1, yWeight)

    val yData = frame.y.data
    val uData = frame.u.data
    val vData = frame.v.data
    val yStep = frame.y.pixelStride

    for (row in 0 until h) {
        // Where this source row starts in the turned output, and how far apart its pixels are.
        var index: Int
        val step: Int
        when (rotation) {
            90 -> { index = outW - 1 - row; step = outW }
            180 -> { index = (outH - 1 - row) * outW + outW - 1; step = -1 }
            270 -> { index = (outH - 1) * outW + row; step = -outW }
            else -> { index = row * outW; step = 1 }
        }
        val top = (y0[row] + frame.cropTop) * frame.y.rowStride
        val bottom = (y1[row] + frame.cropTop) * frame.y.rowStride
        val down = yWeight[row]
        val chromaRow = (y0[row] + frame.cropTop) shr 1
        val uBase = chromaRow * frame.u.rowStride
        val vBase = chromaRow * frame.v.rowStride

        for (column in 0 until w) {
            val left = (x0[column] + frame.cropLeft) * yStep
            val right = (x1[column] + frame.cropLeft) * yStep
            val across = xWeight[column]
            val a = (yData[top + left].toInt() and 255) * (256 - across) + (yData[top + right].toInt() and 255) * across
            val b = (yData[bottom + left].toInt() and 255) * (256 - across) + (yData[bottom + right].toInt() and 255) * across
            val luma = ((a * (256 - down) + b * down + 32768) shr 16) - lumaOffset

            val chromaColumn = (x0[column] + frame.cropLeft) shr 1
            val cb = (uData[uBase + chromaColumn * frame.u.pixelStride].toInt() and 255) - 128
            val cr = (vData[vBase + chromaColumn * frame.v.pixelStride].toInt() and 255) - 128

            val base = luma * lumaK + HALF
            var r = (base + cr * rv) shr SHIFT
            var g = (base - cb * gu - cr * gv) shr SHIFT
            var bl = (base + cb * bu) shr SHIFT
            if (r < 0) r = 0 else if (r > 255) r = 255
            if (g < 0) g = 0 else if (g > 255) g = 255
            if (bl < 0) bl = 0 else if (bl > 255) bl = 255
            out[index] = -0x1000000 or (r shl 16) or (g shl 8) or bl
            index += step
        }
    }
}

private fun sampleAxis(outSize: Int, sourceSize: Int, first: IntArray, second: IntArray, weight: IntArray) {
    val ratio = sourceSize.toDouble() / outSize
    for (i in 0 until outSize) {
        val center = (i + 0.5) * ratio - 0.5
        if (ratio >= 2.0) {
            // Halving or more: an even blend of the two pixels around the centre.
            val a = center.toInt().coerceIn(0, sourceSize - 1)
            first[i] = a
            second[i] = min(a + 1, sourceSize - 1)
            weight[i] = 128
        } else {
            val clamped = center.coerceIn(0.0, (sourceSize - 1).toDouble())
            val a = clamped.toInt()
            first[i] = a
            second[i] = min(a + 1, sourceSize - 1)
            weight[i] = ((clamped - a) * 256).toInt()
        }
    }
}
