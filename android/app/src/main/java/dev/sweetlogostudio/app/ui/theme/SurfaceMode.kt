package dev.sweetlogostudio.app.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import dev.sweetlogostudio.app.data.model.AppSettings
import dev.sweetlogostudio.app.data.model.ThemeMode

/** How floating chrome (bars, dock) is rendered. */
enum class SurfaceMode { Blur, Solid }

fun resolveSurfaceMode(s: AppSettings): SurfaceMode = if (s.blurEffects) SurfaceMode.Blur else SurfaceMode.Solid

/** Light/Dark are explicit; System follows the device's dark setting. */
fun resolveDarkTheme(mode: ThemeMode, systemDark: Boolean): Boolean = when (mode) {
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
    ThemeMode.System -> systemDark
}

/** Hold the splash until persisted settings are loaded so the first frame uses the saved theme. */
fun keepSplash(settingsLoaded: Boolean): Boolean = !settingsLoaded

val LocalSurfaceMode = staticCompositionLocalOf { SurfaceMode.Solid }
