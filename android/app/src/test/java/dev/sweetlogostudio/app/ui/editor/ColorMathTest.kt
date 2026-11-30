package dev.sweetlogostudio.app.ui.editor

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private val Samples = listOf(
    floatArrayOf(0f, 0f, 0f),
    floatArrayOf(1f, 1f, 1f),
    floatArrayOf(0.5f, 0.5f, 0.5f),
    floatArrayOf(0.9f, 0.2f, 0.1f),
    floatArrayOf(0.1f, 0.6f, 0.8f),
)

private fun graded(rgb: FloatArray, grade: Grade) = gradeColor(rgb.copyOf(), grade)

private fun dial(a: Adjustment, v: Float) = Adjustments().with(a, v).toGrade()

class ColorMathTest {
    @Test fun neutralGradeChangesNothing() {
        for (s in Samples) assertArrayEquals(s, graded(s, Grade()), 1e-4f)
    }

    @Test fun everyResultStaysInRange() {
        for (a in Adjustment.entries) {
            for (v in listOf(a.min, a.max)) {
                for (s in Samples) {
                    assertTrue("$a $v", graded(s, dial(a, v)).all { it >= 0f && it <= 1f })
                }
            }
        }
    }

    @Test fun blackBackgroundStaysBlackForLightAndColourDials() {
        val black = floatArrayOf(0f, 0f, 0f)
        val keepBlack = listOf(
            Adjustment.Exposure, Adjustment.Brilliance, Adjustment.Highlights, Adjustment.Shadows,
            Adjustment.Brightness, Adjustment.Saturation, Adjustment.Vibrance, Adjustment.Warmth, Adjustment.Tint,
        )
        for (a in keepBlack) {
            for (v in listOf(a.min, a.max)) assertArrayEquals("$a $v", black, graded(black, dial(a, v)), 0.002f)
        }
    }

    @Test fun toneCurveKeepsEndsAndOrder() {
        for (sh in listOf(-1f, 1f)) {
            for (hi in listOf(-1f, 1f)) {
                var last = -1f
                for (i in 0..200) {
                    val l = i / 200f
                    val out = l + toneDelta(l, sh, hi, 0f)
                    assertTrue("sh=$sh hi=$hi l=$l", out >= last - 1e-5f)
                    last = out
                }
                assertEquals(0f, toneDelta(0f, sh, hi, 0f), 1e-6f)
                assertEquals(0f, toneDelta(1f, sh, hi, 0f), 1e-6f)
            }
        }
    }

    @Test fun shadowsActOnDarksAndHighlightsOnLights() {
        assertTrue(toneDelta(0.25f, 1f, 0f, 0f) > toneDelta(0.75f, 1f, 0f, 0f) * 4)
        assertTrue(toneDelta(0.75f, 0f, 1f, 0f) > toneDelta(0.25f, 0f, 1f, 0f) * 4)
    }

    @Test fun dialDirections() {
        val grey = floatArrayOf(0.4f, 0.4f, 0.4f)
        assertTrue(graded(grey, dial(Adjustment.Exposure, 0.5f))[0] > 0.4f)
        assertTrue(graded(grey, dial(Adjustment.Brightness, -0.5f))[0] < 0.4f)
        assertTrue(graded(grey, dial(Adjustment.Contrast, 0.5f))[0] < 0.4f)
        assertTrue(graded(grey, dial(Adjustment.BlackPoint, 0.5f))[0] < 0.4f)
        val warm = graded(grey, dial(Adjustment.Warmth, 1f))
        assertTrue(warm[0] > warm[2])
        val magenta = graded(grey, dial(Adjustment.Tint, 1f))
        assertTrue(magenta[1] < magenta[0])
    }

    @Test fun fullDesaturationAndMonoAreGrey() {
        val red = floatArrayOf(0.9f, 0.2f, 0.1f)
        for (grade in listOf(dial(Adjustment.Saturation, -1f), FilterPreset.Mono.grade, FilterPreset.Noir.grade)) {
            val out = graded(red, grade)
            assertEquals(out[0], out[1], 0.001f)
            assertEquals(out[1], out[2], 0.001f)
        }
    }

    @Test fun vibranceMovesMutedColoursMost() {
        fun spread(c: FloatArray) = c.max() - c.min()
        val muted = floatArrayOf(0.55f, 0.45f, 0.45f)
        val vivid = floatArrayOf(0.9f, 0.1f, 0.1f)
        val grade = dial(Adjustment.Vibrance, 1f)
        assertTrue(spread(graded(muted, grade)) / spread(muted) > spread(graded(vivid, grade)) / spread(vivid))
    }

    @Test fun filterIntensityBlends() {
        val c = floatArrayOf(0.7f, 0.4f, 0.2f)
        val look = FilterPreset.Dramatic.grade
        assertArrayEquals(c, applyLook(c, Grade(), look, 0f), 1e-4f)
        val full = applyLook(c, Grade(), look, 1f)
        val half = applyLook(c, Grade(), look, 0.5f)
        for (i in 0..2) assertEquals((c[i] + full[i]) / 2f, half[i], 1e-4f)
    }

    @Test fun vignetteDarkensOnlyTowardsTheCorners() {
        assertEquals(1f, vignetteGain(0f, 0f, 1f), 0f)
        assertEquals(1f, vignetteGain(1f, 1f, 0f), 0f)
        assertEquals(0.2f, vignetteGain(1f, 1f, 1f), 0.001f)
        assertTrue(vignetteGain(0.5f, 0.5f, 1f) > vignetteGain(0.8f, 0.8f, 1f))
    }

    @Test fun vignetteAxesFollowTheCrop() {
        val crop = CropState(flip = true, quarterTurns = 1, rect = RectN(0.25f, 0.25f, 0.75f, 0.75f))
        val g = EditGeometry(1080f, 2400f, crop, 1080f, 2400f)
        val (u, v) = vignetteAxes(g)
        val corner = g.toNormalised(Pt(g.imageRect.right, g.imageRect.bottom))
        val x = corner.x * 1080f
        val y = corner.y * 2400f
        assertEquals(1f, u[0] * x + u[1] * y + u[2], 0.001f)
        assertEquals(1f, v[0] * x + v[1] * y + v[2], 0.001f)
    }

    @Test fun dialsAreClampedAndZerosAreNotStored() {
        assertEquals(0f, Adjustments().with(Adjustment.Sharpness, -1f)[Adjustment.Sharpness], 0f)
        assertEquals(1f, Adjustments().with(Adjustment.Exposure, 3f)[Adjustment.Exposure], 0f)
        assertEquals(Adjustments(), Adjustments().with(Adjustment.Tint, 0.4f).with(Adjustment.Tint, 0f))
    }
}
