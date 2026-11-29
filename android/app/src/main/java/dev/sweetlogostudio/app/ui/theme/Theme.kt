package dev.sweetlogostudio.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import dev.sweetlogostudio.app.data.model.FontChoice
import top.yukonga.miuix.kmp.blur.Backdrop

/** Shared [Backdrop] captured by the root screen container for Liquid Glass blur surfaces. */
val LocalBlurBackdrop = staticCompositionLocalOf<Backdrop?> { null }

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

private fun typographyFor(family: FontFamily) = Typography(
    displayLarge = TextStyle(fontFamily = family, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, lineHeight = 41.sp, fontFeatureSettings = "tnum"),
    displayMedium = TextStyle(fontFamily = family, fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp, lineHeight = 34.sp, fontFeatureSettings = "tnum"),
    displaySmall = TextStyle(fontFamily = family, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp, lineHeight = 30.sp, fontFeatureSettings = "tnum"),
    headlineLarge = TextStyle(fontFamily = family, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp, lineHeight = 41.sp, fontFeatureSettings = "tnum"),
    headlineMedium = TextStyle(fontFamily = family, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp, lineHeight = 25.sp, fontFeatureSettings = "tnum"),
    headlineSmall = TextStyle(fontFamily = family, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.15).sp, lineHeight = 24.sp, fontFeatureSettings = "tnum"),
    titleLarge = TextStyle(fontFamily = family, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp, lineHeight = 25.sp, fontFeatureSettings = "tnum"),
    titleMedium = TextStyle(fontFamily = family, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp, lineHeight = 22.sp, fontFeatureSettings = "tnum"),
    titleSmall = TextStyle(fontFamily = family, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.1).sp, lineHeight = 20.sp, fontFeatureSettings = "tnum"),
    bodyLarge = TextStyle(fontFamily = family, fontSize = 16.sp, fontWeight = FontWeight.Normal, lineHeight = 22.sp, fontFeatureSettings = "tnum"),
    bodyMedium = TextStyle(fontFamily = family, fontSize = 16.sp, fontWeight = FontWeight.Normal, lineHeight = 22.sp, fontFeatureSettings = "tnum"),
    bodySmall = TextStyle(fontFamily = family, fontSize = 13.sp, fontWeight = FontWeight.Normal, lineHeight = 18.sp, fontFeatureSettings = "tnum"),
    labelLarge = TextStyle(fontFamily = family, fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 22.sp, fontFeatureSettings = "tnum"),
    labelMedium = TextStyle(fontFamily = family, fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp, fontFeatureSettings = "tnum"),
    labelSmall = TextStyle(fontFamily = family, fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp, fontFeatureSettings = "tnum"),
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(28.dp),
)

/** iOS + Linear design-system theme; follows theme mode and selected [FontChoice], no dynamic colour. */
@Composable
fun SweetTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    fontChoice: FontChoice = FontChoice.Inter,
    content: @Composable () -> Unit,
) {
    val palette = if (darkTheme) DarkPalette else LightPalette
    val fontFamily = remember(fontChoice) { fontFamilyFor(fontChoice) }
    val typography = remember(fontFamily) { typographyFor(fontFamily) }
    SystemBarAppearanceEffect(darkTheme = darkTheme, windowBackground = palette.page)
    CompositionLocalProvider(
        LocalAppPalette provides palette,
        LocalFontFamily provides fontFamily,
        LocalMonoFontFamily provides UbuntuMonoFontFamily,
    ) {
        MaterialTheme(
            colorScheme = materialSchemeOf(palette, darkTheme),
            typography = typography,
            shapes = AppShapes,
        ) {
            ProvideTextStyle(
                value = LocalTextStyle.current.copy(
                    fontFamily = fontFamily,
                    fontFeatureSettings = "tnum",
                ),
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
