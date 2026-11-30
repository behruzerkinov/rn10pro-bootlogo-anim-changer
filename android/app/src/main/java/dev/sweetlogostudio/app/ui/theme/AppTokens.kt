package dev.sweetlogostudio.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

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
    /** The one chrome colour: selected tab, selected category chip, menu checkmark. */
    val tint: Color,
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
    tint = Color(0xFFFA2D48),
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
    tint = Color(0xFFFF375F),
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
    /** Side margin of the floating dock and the mini player above it. */
    val DockMargin = 12.dp
}

/** Maps the Miuix colour roles onto the monochrome palette (no tint; accent is for links only). */
fun miuixColorsOf(p: AppPalette, dark: Boolean): Colors =
    (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = p.ink,
        onPrimary = p.onInk,
        primaryVariant = p.ink,
        onPrimaryVariant = p.onInk,
        primaryContainer = p.elevated,
        onPrimaryContainer = p.textPrimary,
        error = p.destructive,
        errorContainer = p.elevated,
        onErrorContainer = p.destructive,
        secondary = p.elevated,
        secondaryVariant = p.elevated,
        onSecondaryVariant = p.textPrimary,
        secondaryContainer = p.elevated,
        onSecondaryContainer = p.textSecondary,
        tertiaryContainer = p.elevated,
        onTertiaryContainer = p.textPrimary,
        tertiaryContainerVariant = p.elevated,
        background = p.page,
        onBackground = p.textPrimary,
        onBackgroundVariant = p.textSecondary,
        surface = p.page,
        onSurface = p.textPrimary,
        surfaceVariant = p.card,
        onSurfaceSecondary = p.textPrimary,
        onSurfaceVariantSummary = p.textSecondary,
        onSurfaceVariantActions = p.textSecondary,
        surfaceContainer = p.card,
        onSurfaceContainer = p.textPrimary,
        onSurfaceContainerVariant = p.textSecondary,
        surfaceContainerHigh = p.elevated,
        onSurfaceContainerHigh = p.textSecondary,
        surfaceContainerHighest = p.elevated,
        onSurfaceContainerHighest = p.textPrimary,
        outline = p.hairline,
        dividerLine = p.hairline,
    )
