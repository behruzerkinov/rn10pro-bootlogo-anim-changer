package dev.sweetlogostudio.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.core.view.WindowCompat
import dev.sweetlogostudio.app.ui.component.kit.IosOverscrollFactory
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.TextStyles
import top.yukonga.miuix.kmp.theme.defaultTextStyles

/** Back-compat accessor for old call sites; resolves from the active [AppPalette]. */
object AppColors {
    val Accent: Color
        @Composable get() = LocalAppPalette.current.accent
}

/** Active iOS design-system palette, provided by [SweetTheme]. */
val LocalAppPalette = staticCompositionLocalOf { LightPalette }

/** Active UI font family, provided by [SweetTheme]. */
val LocalFontFamily = staticCompositionLocalOf<FontFamily> { FontFamily.Default }

/** Ubuntu Mono font family for terminal and log UIs. */
val LocalMonoFontFamily = staticCompositionLocalOf<FontFamily> { FontFamily.Monospace }

private fun TextStyles.with(family: FontFamily): TextStyles {
    fun TextStyle.f() = copy(fontFamily = family, fontFeatureSettings = "tnum")
    return copy(
        main = main.f(), paragraph = paragraph.f(), body1 = body1.f(), body2 = body2.f(),
        button = button.f(), footnote1 = footnote1.f(), footnote2 = footnote2.f(),
        headline1 = headline1.f(), headline2 = headline2.f(), subtitle = subtitle.f(),
        title1 = title1.f(), title2 = title2.f(), title3 = title3.f(), title4 = title4.f(),
    )
}

/** Miuix theme carrying the iOS monochrome palette and the Inter UI font. */
@Composable
fun SweetTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkPalette else LightPalette
    val assets = LocalContext.current.assets
    val fontFamily = remember(assets) { interFontFamily(assets) }
    val monoFontFamily = remember(assets) { ubuntuMonoFontFamily(assets) }
    val textStyles = remember(fontFamily) { defaultTextStyles().with(fontFamily) }
    val colors = remember(darkTheme) { miuixColorsOf(palette, darkTheme) }
    SystemBarAppearanceEffect(darkTheme = darkTheme, windowBackground = palette.page)
    CompositionLocalProvider(
        LocalAppPalette provides palette,
        LocalFontFamily provides fontFamily,
        LocalMonoFontFamily provides monoFontFamily,
    ) {
        MiuixTheme(colors = colors, textStyles = textStyles) {
            // Replaces the overscroll factory MiuixTheme just provided: one effect for every
            // scrollable in the app, so two rubber bands can never stack.
            CompositionLocalProvider(
                LocalContentColor provides palette.textPrimary,
                LocalOverscrollFactory provides IosOverscrollFactory,
                content = content,
            )
        }
    }
}

@Composable
private fun SystemBarAppearanceEffect(darkTheme: Boolean, windowBackground: Color) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        // Bar style follows the resolved (not system) theme so a manual Light/Dark choice stays legible.
        LaunchedEffect(darkTheme) {
            val barStyle = if (darkTheme) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            }
            (view.context.findActivity() as? ComponentActivity)
                ?.enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
        }
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            // Applied in the first composition's apply phase, before the first themed frame draws.
            window.decorView.setBackgroundColor(windowBackground.toArgb())
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
