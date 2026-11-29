package dev.sweetlogostudio.app.ui.theme

import dev.sweetlogostudio.app.data.model.AppSettings
import dev.sweetlogostudio.app.data.model.ThemeMode
import dev.sweetlogostudio.app.data.model.themeModeFromStored
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeModeTest {
    @Test fun lightIgnoresSystem() {
        assertFalse(resolveDarkTheme(ThemeMode.Light, systemDark = true))
        assertFalse(resolveDarkTheme(ThemeMode.Light, systemDark = false))
    }

    @Test fun darkIgnoresSystem() {
        assertTrue(resolveDarkTheme(ThemeMode.Dark, systemDark = true))
        assertTrue(resolveDarkTheme(ThemeMode.Dark, systemDark = false))
    }

    @Test fun systemFollowsSystem() {
        assertTrue(resolveDarkTheme(ThemeMode.System, systemDark = true))
        assertFalse(resolveDarkTheme(ThemeMode.System, systemDark = false))
    }

    @Test fun splashHeldUntilSettingsLoaded() {
        assertTrue(keepSplash(settingsLoaded = false))
        assertFalse(keepSplash(settingsLoaded = true))
    }

    @Test fun defaultIsSystem() {
        assertEquals(ThemeMode.System, AppSettings().themeMode)
    }

    @Test fun storedNameMapping() {
        assertEquals(ThemeMode.Light, themeModeFromStored("Light"))
        assertEquals(ThemeMode.Dark, themeModeFromStored("Dark"))
        assertEquals(ThemeMode.System, themeModeFromStored("System"))
        assertEquals(ThemeMode.System, themeModeFromStored(null))
        assertEquals(ThemeMode.System, themeModeFromStored("garbage"))
    }
}
