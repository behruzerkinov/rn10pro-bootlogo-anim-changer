package dev.sweetlogostudio.app.core.anim

import org.junit.Assert.assertEquals
import org.junit.Test

class FrameClockTest {
    @Test fun startIsZero() = assertEquals(0, loopFrameIndexAt(0, 30, 10, true))
    @Test fun loopsModuloCount() = assertEquals(0, loopFrameIndexAt(1000, 30, 10, true))
    @Test fun loopMidway() = assertEquals(5, loopFrameIndexAt(500, 10, 10, true))
    @Test fun holdsLastWhenNotLooping() = assertEquals(9, loopFrameIndexAt(1000, 30, 10, false))
    @Test fun zeroFpsIsZero() = assertEquals(0, loopFrameIndexAt(500, 0, 10, true))
    @Test fun zeroCountIsZero() = assertEquals(0, loopFrameIndexAt(500, 30, 0, true))
    @Test fun negativeElapsedIsZero() = assertEquals(0, loopFrameIndexAt(-5, 30, 10, true))
}
