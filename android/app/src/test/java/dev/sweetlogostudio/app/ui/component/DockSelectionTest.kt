package dev.sweetlogostudio.app.ui.component

import org.junit.Assert.assertEquals
import org.junit.Test

class DockSelectionTest {

    @Test
    fun mapsEachQuarterToItsTab() {
        assertEquals(0, dockIndexAt(10f, 400f, 4))
        assertEquals(1, dockIndexAt(150f, 400f, 4))
        assertEquals(2, dockIndexAt(250f, 400f, 4))
        assertEquals(3, dockIndexAt(390f, 400f, 4))
    }

    @Test
    fun edgesBelongToTheNextTabAndLastEdgeIsLastTab() {
        assertEquals(0, dockIndexAt(0f, 400f, 4))
        assertEquals(1, dockIndexAt(100f, 400f, 4))
        assertEquals(2, dockIndexAt(200f, 400f, 4))
        assertEquals(3, dockIndexAt(300f, 400f, 4))
        assertEquals(3, dockIndexAt(400f, 400f, 4))
    }

    @Test
    fun clampsOutsideTheBar() {
        assertEquals(0, dockIndexAt(-50f, 400f, 4))
        assertEquals(3, dockIndexAt(9999f, 400f, 4))
    }

    @Test
    fun degenerateInputsReturnZero() {
        assertEquals(0, dockIndexAt(50f, 0f, 4))
        assertEquals(0, dockIndexAt(50f, 400f, 0))
        assertEquals(0, dockIndexAt(Float.NaN, 400f, 4))
    }
}
