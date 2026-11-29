package dev.sweetlogostudio.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** iOS design-system colour tokens (see design/ios-design-system.md). */
@Immutable
data class AppPalette(
    val page: Color,
    val card: Color,
    val elevated: Color,
    val hairline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val ink: Color,
    val onInk: Color,
    val accent: Color,
    val switchOn: Color,
    val destructive: Color,
)

val LightPalette = AppPalette(
    page = Color(0xFFFFFFFF),
    card = Color(0xFFF2F2F7),
    elevated = Color(0xFFE5E5EA),
    hairline = Color(0xFFC6C6C8),
    textPrimary = Color(0xFF000000),
    textSecondary = Color(0xFF8E8E93),
    ink = Color(0xFF000000),
    onInk = Color(0xFFFFFFFF),
    accent = Color(0xFF007AFF),
    switchOn = Color(0xFF34C759),
    destructive = Color(0xFFFF3B30),
)

val DarkPalette = AppPalette(
    page = Color(0xFF000000),
    card = Color(0xFF1C1C1E),
    elevated = Color(0xFF2C2C2E),
    hairline = Color(0xFF38383A),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFF8E8E93),
    ink = Color(0xFFFFFFFF),
    onInk = Color(0xFF000000),
    accent = Color(0xFF0A84FF),
    switchOn = Color(0xFF30D158),
    destructive = Color(0xFFFF453A),
)

/** Layout constants from the design system. */
object AppDimens {
    val CardRadius = 22.dp
    val SheetRadius = 28.dp
    val Hairline = 0.5.dp
    val PageMargin = 16.dp
    val CardGap = 12.dp
    val CardPadding = 16.dp
    val IconButton = 40.dp
    val PrimaryButtonHeight = 52.dp
    val ChipHeight = 32.dp
    val PlusButton = 56.dp
}

/** Maps every Material3 colour role onto the monochrome palette (no tint, no purple). */
fun materialSchemeOf(p: AppPalette, dark: Boolean): ColorScheme = ColorScheme(
    primary = p.ink,
    onPrimary = p.onInk,
    primaryContainer = p.elevated,
    onPrimaryContainer = p.textPrimary,
    inversePrimary = p.onInk,
    secondary = p.ink,
    onSecondary = p.onInk,
    secondaryContainer = p.elevated,
    onSecondaryContainer = p.textPrimary,
    tertiary = p.ink,
    onTertiary = p.onInk,
    tertiaryContainer = p.elevated,
    onTertiaryContainer = p.textPrimary,
    background = p.page,
    onBackground = p.textPrimary,
    surface = p.page,
    onSurface = p.textPrimary,
    surfaceVariant = p.card,
    onSurfaceVariant = p.textSecondary,
    surfaceTint = Color.Transparent,
    inverseSurface = p.textPrimary,
    inverseOnSurface = p.page,
    error = p.destructive,
    onError = Color.White,
    errorContainer = p.elevated,
    onErrorContainer = p.destructive,
    outline = p.hairline,
    outlineVariant = p.hairline,
    scrim = Color.Black,
    surfaceBright = p.card,
    surfaceDim = p.page,
    surfaceContainerLowest = p.page,
    surfaceContainerLow = p.card,
    surfaceContainer = p.card,
    surfaceContainerHigh = p.elevated,
    surfaceContainerHighest = p.elevated,
)
