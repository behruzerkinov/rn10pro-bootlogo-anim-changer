package dev.sweetlogostudio.app.ui.component

import dev.sweetlogostudio.app.ui.component.kit.pillRect
import org.junit.Assert.assertEquals
import org.junit.Test

class DockMathTest {
    @Test fun indexFollowsTheSlotUnderTheFingerAndClamps() {
        assertEquals(0, dockIndexAt(10f, 400f, 4))
        assertEquals(1, dockIndexAt(100f, 400f, 4))
        assertEquals(3, dockIndexAt(400f, 400f, 4))
        assertEquals(0, dockIndexAt(-50f, 400f, 4))
        assertEquals(0, dockIndexAt(Float.NaN, 400f, 4))
    }

    @Test fun fingerPositionCentresThePillUnderTheFinger() {
        assertEquals(0f, dockFingerPosition(50f, 400f, 4), 1e-4f)
        assertEquals(1.5f, dockFingerPosition(200f, 400f, 4), 1e-4f)
        assertEquals(0f, dockFingerPosition(0f, 400f, 4), 1e-4f)
        assertEquals(3f, dockFingerPosition(900f, 400f, 4), 1e-4f)
        assertEquals(0f, dockFingerPosition(50f, 0f, 4), 1e-4f)
    }

    @Test fun pillBlendsDragOverrideIntoThePagerPosition() {
        assertEquals(1f, dockPillPosition(1f, 2.5f, 0f, 3), 1e-4f)
        assertEquals(2.5f, dockPillPosition(1f, 2.5f, 1f, 3), 1e-4f)
        assertEquals(1.75f, dockPillPosition(1f, 2.5f, 0.5f, 3), 1e-4f)
        assertEquals(3f, dockPillPosition(3.4f, 0f, 0f, 3), 1e-4f)
    }

    @Test fun selectionFadesLinearlyWithDistanceFromThePill() {
        assertEquals(1f, dockSelection(2f, 2), 1e-4f)
        assertEquals(0.75f, dockSelection(1.75f, 2), 1e-4f)
        assertEquals(0.25f, dockSelection(1.75f, 1), 1e-4f)
        assertEquals(0f, dockSelection(0f, 2), 1e-4f)
    }

    @Test fun restingPillHasTheSameGapOnEverySideAtBothEnds() {
        // 1080 x 2400 at 440 dpi: 4 dp = 11 px, 58 dp bar = 160 px.
        val first = pillRect(width = 811f, height = 160f, inset = 11f, count = 4, position = 0f)
        assertEquals(11f, first.left, 1e-3f)
        assertEquals(11f, first.top, 1e-3f)
        assertEquals(11f, 160f - first.bottom, 1e-3f)
        val last = pillRect(width = 811f, height = 160f, inset = 11f, count = 4, position = 3f)
        assertEquals(11f, 811f - last.right, 1e-3f)
        assertEquals(11f, last.top, 1e-3f)
        assertEquals(11f, 160f - last.bottom, 1e-3f)
        assertEquals(first.width, last.width, 1e-3f)
    }

    @Test fun pressedPillGrowsEquallyOnAllSides() {
        val rect = pillRect(width = 408f, height = 40f, inset = 4f, count = 4, position = 0f, outset = 2f)
        assertEquals(2f, rect.left, 1e-3f)
        assertEquals(2f, rect.top, 1e-3f)
        assertEquals(38f, rect.bottom, 1e-3f)
        assertEquals(104f, rect.width, 1e-3f)
    }
}
