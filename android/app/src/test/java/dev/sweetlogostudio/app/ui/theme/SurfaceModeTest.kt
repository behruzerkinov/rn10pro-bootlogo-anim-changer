package dev.sweetlogostudio.app.ui.theme

import dev.sweetlogostudio.app.data.model.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SurfaceModeTest {
    @Test fun glassOnWinsRegardlessOfBlur() {
        assertEquals(SurfaceMode.Glass, resolveSurfaceMode(AppSettings(liquidGlass = true, nativeBlur = true)))
        assertEquals(SurfaceMode.Glass, resolveSurfaceMode(AppSettings(liquidGlass = true, nativeBlur = false)))
    }

    @Test fun glassOffBlurOn() = assertEquals(SurfaceMode.Blur, resolveSurfaceMode(AppSettings(false, true)))

    @Test fun bothOffIsSolid() = assertEquals(SurfaceMode.Solid, resolveSurfaceMode(AppSettings(false, false)))

    @Test fun blurSwitchGreyedWhenGlassOn() {
        assertFalse(nativeBlurSwitchEnabled(AppSettings(liquidGlass = true)))
        assertTrue(nativeBlurSwitchEnabled(AppSettings(liquidGlass = false)))
    }
}
