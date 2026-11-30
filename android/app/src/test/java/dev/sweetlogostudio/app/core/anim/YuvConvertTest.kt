package dev.sweetlogostudio.app.core.anim

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class YuvConvertTest {
    private val limited709 = YuvColor(YuvStandard.Bt709, fullRange = false)

    /** Planar 4:2:0 with the given luma per pixel and one flat chroma. */
    private fun planar(w: Int, h: Int, u: Int = 128, v: Int = 128, luma: (Int, Int) -> Int) = YuvFrame(
        width = w, height = h, cropLeft = 0, cropTop = 0,
        y = YuvPlane(ByteArray(w * h) { luma(it % w, it / w).toByte() }, w, 1),
        u = YuvPlane(ByteArray((w + 1) / 2 * ((h + 1) / 2)) { u.toByte() }, (w + 1) / 2, 1),
        v = YuvPlane(ByteArray((w + 1) / 2 * ((h + 1) / 2)) { v.toByte() }, (w + 1) / 2, 1),
    )

    private fun convert(f: YuvFrame, color: YuvColor, rotation: Int, outW: Int, outH: Int) =
        IntArray(outW * outH).also { yuvToArgb(f, color, rotation, outW, outH, it) }

    private fun rgb(p: Int) = Triple(p shr 16 and 255, p shr 8 and 255, p and 255)

    private fun assertNear(expected: Triple<Int, Int, Int>, pixel: Int) {
        val (r, g, b) = rgb(pixel)
        assertTrue("expected $expected got ${rgb(pixel)}", abs(r - expected.first) <= 2 && abs(g - expected.second) <= 2 && abs(b - expected.third) <= 2)
        assertEquals(255, pixel ushr 24)
    }

    @Test
    fun limitedRangeBlackAndWhite() {
        assertNear(Triple(0, 0, 0), convert(planar(2, 2) { _, _ -> 16 }, limited709, 0, 2, 2)[0])
        assertNear(Triple(255, 255, 255), convert(planar(2, 2) { _, _ -> 235 }, limited709, 0, 2, 2)[0])
    }

    @Test
    fun fullRangeKeepsGreyLevels() {
        val full = YuvColor(YuvStandard.Bt601, fullRange = true)
        assertNear(Triple(100, 100, 100), convert(planar(2, 2) { _, _ -> 100 }, full, 0, 2, 2)[3])
    }

    @Test
    fun red709And601() {
        // Pure red encoded with each matrix, limited range.
        assertNear(Triple(255, 0, 0), convert(planar(2, 2, u = 102, v = 240) { _, _ -> 63 }, limited709, 0, 2, 2)[0])
        val limited601 = YuvColor(YuvStandard.Bt601, fullRange = false)
        assertNear(Triple(255, 0, 0), convert(planar(2, 2, u = 90, v = 240) { _, _ -> 81 }, limited601, 0, 2, 2)[0])
    }

    @Test
    fun rotatesClockwise() {
        // 4x2 source, grey level = 20 * index, full range so values survive.
        val full = YuvColor(YuvStandard.Bt709, fullRange = true)
        val f = planar(4, 2) { x, y -> 20 * (y * 4 + x) }
        fun greys(rotation: Int, w: Int, h: Int) =
            convert(f, full, rotation, w, h).map { (it and 255) / 20 }.toIntArray()
        assertArrayEquals(intArrayOf(0, 1, 2, 3, 4, 5, 6, 7), greys(0, 4, 2))
        assertArrayEquals(intArrayOf(4, 0, 5, 1, 6, 2, 7, 3), greys(90, 2, 4))
        assertArrayEquals(intArrayOf(7, 6, 5, 4, 3, 2, 1, 0), greys(180, 4, 2))
        assertArrayEquals(intArrayOf(3, 7, 2, 6, 1, 5, 0, 4), greys(270, 2, 4))
    }

    @Test
    fun readsInterleavedChromaWithStridesAndCrop() {
        val w = 4
        val h = 4
        val stride = 8
        val y = ByteArray(stride * (h + 2)) { 63 }
        // Semi-planar: U V U V ..., the V plane starting one byte later.
        val uv = ByteArray(stride * 4) { if (it % 2 == 0) 102.toByte() else 240.toByte() }
        val frame = YuvFrame(
            width = w, height = h, cropLeft = 2, cropTop = 2,
            y = YuvPlane(y, stride, 1),
            u = YuvPlane(uv, stride, 2),
            v = YuvPlane(uv.copyOfRange(1, uv.size), stride, 2),
        )
        convert(frame, limited709, 0, w, h).forEach { assertNear(Triple(255, 0, 0), it) }
    }

    @Test
    fun downscaleAveragesInsteadOfDropping() {
        val full = YuvColor(YuvStandard.Bt709, fullRange = true)
        // One-pixel checkerboard must come out mid grey at quarter size.
        val f = planar(16, 16) { x, y -> if ((x + y) % 2 == 0) 0 else 200 }
        convert(f, full, 0, 4, 4).forEach { assertNear(Triple(100, 100, 100), it) }
    }

    @Test
    fun fitNeverUpscalesAndKeepsAspect() {
        assertEquals(720 to 1280, fitWithin(720, 1280, 1080, 2400))
        assertEquals(1080 to 608, fitWithin(3840, 2160, 1080, 2400))
        assertEquals(1080 to 1920, fitWithin(2160, 3840, 1080, 2400))
    }
}
