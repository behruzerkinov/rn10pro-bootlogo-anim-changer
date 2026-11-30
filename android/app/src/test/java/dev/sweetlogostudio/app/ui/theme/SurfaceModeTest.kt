package dev.sweetlogostudio.app.ui.theme

import dev.sweetlogostudio.app.data.model.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class SurfaceModeTest {
    @Test fun blurOnIsBlur() = assertEquals(SurfaceMode.Blur, resolveSurfaceMode(AppSettings(blurEffects = true)))

    @Test fun blurOffIsSolid() = assertEquals(SurfaceMode.Solid, resolveSurfaceMode(AppSettings(blurEffects = false)))
}
