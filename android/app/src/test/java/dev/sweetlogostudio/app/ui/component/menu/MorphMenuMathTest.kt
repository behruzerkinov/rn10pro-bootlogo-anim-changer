package dev.sweetlogostudio.app.ui.component.menu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MorphMenuMathTest {
    private val frames = (0..700 step 8).map { it / 1000f }

    private val button = MorphProgress(0f, 0f)
    private val menu = MorphProgress(1f, 1f)

    @Test
    fun openStartsAtTheButtonAndSettlesOpen() {
        assertEquals(0f, morphOpen(button, 0f).width, 1e-4f)
        assertEquals(0f, morphOpen(button, 0f).height, 1e-4f)
        assertEquals(menu, morphOpen(button, 0.71f))
    }

    @Test
    fun widthLeadsHeight() {
        val p = morphOpen(button, 0.08f)
        assertTrue(p.width > p.height)
    }

    @Test
    fun openOvershootsSlightly() {
        val peak = frames.maxOf { morphOpen(button, it).width }
        assertTrue("peak $peak", peak > 1.005f && peak < 1.04f)
    }

    @Test
    fun anInterruptedAnimationContinuesWithoutAJump() {
        // Width leads height, so mid-way the two differ; neither may snap to the other.
        val midway = MorphProgress(0.9f, 0.5f)
        assertEquals(midway.width, morphOpen(midway, 0f).width, 1e-4f)
        assertEquals(midway.height, morphOpen(midway, 0f).height, 1e-4f)
        assertEquals(midway, morphClose(midway, 0f))
    }

    @Test
    fun closeIsBackInTheButtonQuickly() {
        assertTrue(MorphCloseSeconds <= 0.16f)
        assertEquals(menu, morphClose(menu, 0f))
        assertEquals(button, morphClose(menu, MorphCloseSeconds))
        val mid = morphClose(menu, MorphCloseSeconds / 2f)
        assertTrue(mid.width < mid.height)
    }

    @Test
    fun surfaceHasTheButtonsColourWhenItIsTheButton() {
        assertEquals(0f, morphColorMix(0f), 0f)
        assertEquals(0f, morphColorMix(0.05f), 0f)
        assertEquals(1f, morphColorMix(0.7f), 0f)
        assertEquals(1f, morphColorMix(1.03f), 0f)
    }

    @Test
    fun rowsTakeTapsOnlyOnceTheyCanBeSeen() {
        assertFalse(morphRowsActive(0.1f, opening = true))
        assertTrue(morphRowsActive(0.7f, opening = true))
        assertFalse(morphRowsActive(1f, opening = false))
    }

    @Test
    fun buttonSquashStartsAtRestAndDiesOut() {
        assertEquals(0f, morphWobble(1f, 0f), 0f)
        assertTrue(morphWobble(1f, 0.04f) > 0.02f)
        assertTrue(kotlin.math.abs(morphWobble(1f, MorphWobbleSeconds)) < 0.003f)
    }

    @Test
    fun iconAndRowsCrossFade() {
        assertEquals(1f, morphIconAlpha(0f, opening = true), 0f)
        assertEquals(0f, morphIconAlpha(0.3f, opening = true), 0f)
        assertEquals(0f, morphContentAlpha(0.25f, opening = true), 0f)
        assertEquals(1f, morphContentAlpha(0.75f, opening = true), 0f)
        assertEquals(0f, morphContentAlpha(0.5f, opening = false), 0f)
    }

    @Test
    fun menuCoversTheButtonFromItsTopRightCorner() {
        val r = morphMenuBounds(900f, 100f, 1000f, 220f, 600f, 500f, 1080f, 2400f, 24f)
        assertEquals(1000f, r.right, 0f)
        assertEquals(100f, r.top, 0f)
        assertEquals(400f, r.left, 0f)
        assertEquals(600f, r.bottom, 0f)
    }

    @Test
    fun menuStaysOnScreen() {
        val low = morphMenuBounds(20f, 2300f, 140f, 2380f, 600f, 500f, 1080f, 2400f, 24f)
        assertEquals(24f, low.left, 0f)
        assertEquals(2400f - 24f, low.bottom, 0f)
    }
}
