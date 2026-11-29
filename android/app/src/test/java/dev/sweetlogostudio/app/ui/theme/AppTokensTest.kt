package dev.sweetlogostudio.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class AppTokensTest {
    @Test
    fun lightPaletteMatchesDesignSystem() {
        val p = LightPalette
        assertEquals(Color(0xFFFFFFFF), p.page)
        assertEquals(Color(0xFFF2F2F7), p.card)
        assertEquals(Color(0xFFE5E5EA), p.elevated)
        assertEquals(Color(0xFFC6C6C8), p.hairline)
        assertEquals(Color(0xFF000000), p.textPrimary)
        assertEquals(Color(0xFF8E8E93), p.textSecondary)
        assertEquals(Color(0xFF000000), p.ink)
        assertEquals(Color(0xFFFFFFFF), p.onInk)
        assertEquals(Color(0xFF007AFF), p.accent)
        assertEquals(Color(0xFF34C759), p.switchOn)
        assertEquals(Color(0xFFFF3B30), p.destructive)
    }

    @Test
    fun darkPaletteMatchesDesignSystem() {
        val p = DarkPalette
        assertEquals(Color(0xFF000000), p.page)
        assertEquals(Color(0xFF1C1C1E), p.card)
        assertEquals(Color(0xFF2C2C2E), p.elevated)
        assertEquals(Color(0xFF38383A), p.hairline)
        assertEquals(Color(0xFFFFFFFF), p.textPrimary)
        assertEquals(Color(0xFF8E8E93), p.textSecondary)
        assertEquals(Color(0xFFFFFFFF), p.ink)
        assertEquals(Color(0xFF000000), p.onInk)
        assertEquals(Color(0xFF0A84FF), p.accent)
        assertEquals(Color(0xFF30D158), p.switchOn)
        assertEquals(Color(0xFFFF453A), p.destructive)
    }

    @Test
    fun schemeMapsRoles() {
        for ((p, dark) in listOf(LightPalette to false, DarkPalette to true)) {
            val s = materialSchemeOf(p, dark)
            assertEquals(Color.Transparent, s.surfaceTint)
            assertEquals(p.ink, s.primary)
            assertEquals(p.onInk, s.onPrimary)
            assertEquals(p.card, s.surfaceContainer)
            assertEquals(p.elevated, s.surfaceContainerHighest)
            assertEquals(p.hairline, s.outline)
            assertEquals(p.hairline, s.outlineVariant)
            assertEquals(p.page, s.background)
            assertEquals(p.destructive, s.error)
        }
    }

    @Test
    fun noPurpleInAnyRole() {
        for ((p, dark) in listOf(LightPalette to false, DarkPalette to true)) {
            val s = materialSchemeOf(p, dark)
            for ((name, c) in roles(s)) {
                val (h, sat) = hueSat(c)
                assertFalse(
                    "role $name (dark=$dark) is purple/blue: hue=$h sat=$sat",
                    h in 240f..320f && sat > 0.15f,
                )
            }
        }
    }

    private fun roles(s: ColorScheme): List<Pair<String, Color>> = listOf(
        "primary" to s.primary, "onPrimary" to s.onPrimary,
        "primaryContainer" to s.primaryContainer, "onPrimaryContainer" to s.onPrimaryContainer,
        "inversePrimary" to s.inversePrimary,
        "secondary" to s.secondary, "onSecondary" to s.onSecondary,
        "secondaryContainer" to s.secondaryContainer, "onSecondaryContainer" to s.onSecondaryContainer,
        "tertiary" to s.tertiary, "onTertiary" to s.onTertiary,
        "tertiaryContainer" to s.tertiaryContainer, "onTertiaryContainer" to s.onTertiaryContainer,
        "background" to s.background, "onBackground" to s.onBackground,
        "surface" to s.surface, "onSurface" to s.onSurface,
        "surfaceVariant" to s.surfaceVariant, "onSurfaceVariant" to s.onSurfaceVariant,
        "surfaceTint" to s.surfaceTint,
        "inverseSurface" to s.inverseSurface, "inverseOnSurface" to s.inverseOnSurface,
        "error" to s.error, "onError" to s.onError,
        "errorContainer" to s.errorContainer, "onErrorContainer" to s.onErrorContainer,
        "outline" to s.outline, "outlineVariant" to s.outlineVariant, "scrim" to s.scrim,
        "surfaceBright" to s.surfaceBright, "surfaceDim" to s.surfaceDim,
        "surfaceContainerLowest" to s.surfaceContainerLowest,
        "surfaceContainerLow" to s.surfaceContainerLow,
        "surfaceContainer" to s.surfaceContainer,
        "surfaceContainerHigh" to s.surfaceContainerHigh,
        "surfaceContainerHighest" to s.surfaceContainerHighest,
    )

    private fun hueSat(c: Color): Pair<Float, Float> {
        val mx = max(c.red, max(c.green, c.blue))
        val mn = min(c.red, min(c.green, c.blue))
        val d = mx - mn
        if (d == 0f) return 0f to 0f
        val h = when (mx) {
            c.red -> ((c.green - c.blue) / d) % 6f
            c.green -> (c.blue - c.red) / d + 2f
            else -> (c.red - c.green) / d + 4f
        } * 60f
        return (if (h < 0) h + 360f else h) to d / mx
    }
}
