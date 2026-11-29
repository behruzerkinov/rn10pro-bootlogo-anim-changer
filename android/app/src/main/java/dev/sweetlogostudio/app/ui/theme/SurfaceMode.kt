package dev.sweetlogostudio.app.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import dev.sweetlogostudio.app.data.model.AppSettings
import dev.sweetlogostudio.app.data.model.ThemeMode

/** How translucent chrome (bars, sheets, dock) is rendered. */
enum class SurfaceMode { Glass, Blur, Solid }

/** Liquid glass wins over native blur; with both off, surfaces are opaque. */
fun resolveSurfaceMode(s: AppSettings): SurfaceMode = when {
    s.liquidGlass -> SurfaceMode.Glass
    s.nativeBlur -> SurfaceMode.Blur
    else -> SurfaceMode.Solid
}

/** Light/Dark are explicit; System follows the device's dark setting. */
fun resolveDarkTheme(mode: ThemeMode, systemDark: Boolean): Boolean = when (mode) {
    ThemeMode.Light -> false
    ThemeMode.Dark -> true
    ThemeMode.System -> systemDark
}

/** Hold the splash until persisted settings are loaded so the first frame uses the saved theme. */
fun keepSplash(settingsLoaded: Boolean): Boolean = !settingsLoaded

/** The native-blur switch is only meaningful (enabled) while liquid glass is off. */
fun nativeBlurSwitchEnabled(s: AppSettings): Boolean = !s.liquidGlass

val LocalSurfaceMode = staticCompositionLocalOf { SurfaceMode.Solid }
