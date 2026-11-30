package dev.sweetlogostudio.app.ui.theme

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
            val s = miuixColorsOf(p, dark)
            assertEquals(p.ink, s.primary)
            assertEquals(p.onInk, s.onPrimary)
            assertEquals(p.card, s.surfaceContainer)
            assertEquals(p.elevated, s.surfaceContainerHighest)
            assertEquals(p.hairline, s.outline)
            assertEquals(p.hairline, s.dividerLine)
            assertEquals(p.page, s.background)
            assertEquals(p.destructive, s.error)
        }
    }

    @Test
    fun noPurpleInTheRolesWeUse() {
        for ((p, dark) in listOf(LightPalette to false, DarkPalette to true)) {
            val s = miuixColorsOf(p, dark)
            val roles = listOf(
                "primary" to s.primary, "primaryContainer" to s.primaryContainer,
                "secondary" to s.secondary, "secondaryVariant" to s.secondaryVariant,
                "tertiaryContainer" to s.tertiaryContainer, "background" to s.background,
                "surface" to s.surface, "surfaceContainer" to s.surfaceContainer,
                "surfaceContainerHigh" to s.surfaceContainerHigh, "outline" to s.outline,
            )
            for ((name, c) in roles) {
                val (h, sat) = hueSat(c)
                assertFalse(
                    "role $name (dark=$dark) is purple/blue: hue=$h sat=$sat",
                    h in 240f..320f && sat > 0.15f,
                )
            }
        }
    }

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
