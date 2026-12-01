package com.wasimaster.wmkeyboard.core.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * The Expressive family is drawn in whatever colours the wallpaper gives, so
 * its contrast is checked on palettes grown from very different colours as
 * well as on the ones it ships with.
 */
class ExpressiveWidgetThemeTest {

    private val looks = BuiltInThemes.first { it.id == "builtin_expressive" }.selfAndVariants()

    private fun luminance(argb: Long): Double {
        fun lin(shift: Int): Double {
            val v = ((argb ushr shift) and 0xFF) / 255.0
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * lin(16) + 0.7152 * lin(8) + 0.0722 * lin(0)
    }

    private fun assertReads(what: String, text: Long, fill: Long, atLeast: Double) {
        val a = luminance(text) + 0.05
        val b = luminance(fill) + 0.05
        val ratio = maxOf(a, b) / minOf(a, b)
        assertTrue("$what: %.2f:1".format(ratio), ratio >= atLeast)
    }

    private fun check(theme: ThemeSpec, on: String) {
        val where = "${theme.id} on $on"
        val modifierText = requireNotNull(theme.modifierKeyText)
        val pressed = requireNotNull(theme.pressedKeyBackground)
        val delete = theme.keyOverrides.getValue("DELETE")
        assertReads("$where, letter", theme.keyText, theme.keyBackground, 4.5)
        assertReads("$where, function key", modifierText, theme.modifierKeyBackground, 4.5)
        assertReads("$where, enter", theme.enterKeyText, theme.enterKeyBackground, 4.5)
        assertReads("$where, delete", requireNotNull(delete.text), requireNotNull(delete.background), 4.5)
        assertReads("$where, pressed or armed", theme.keyText, pressed, 4.5)
        assertReads("$where, popup", requireNotNull(theme.popupText), requireNotNull(theme.popupBackground), 4.5)
        assertReads("$where, suggestions", requireNotNull(theme.suggestionText), theme.boardBackground, 4.5)
        // Shift on is drawn in the accent: an icon, so 3:1.
        assertReads("$where, Shift on", theme.accent, theme.modifierKeyBackground, 3.0)
    }

    @Test
    fun `labels read in the stored colours`() {
        looks.forEach { check(it, "its own colours") }
    }

    @Test
    fun `labels read on any wallpaper`() {
        val seeds = listOf(0xFF3B82C4, 0xFF3E8E5A, 0xFFE07B39, 0xFFCE4257, 0xFFF9A825, 0xFF7A8699)
        for (look in looks) {
            for (seed in seeds) {
                for (style in PaletteStyle.entries) {
                    check(look.recoloredBy(appPalette(seed, style)), "%08X %s".format(seed, style))
                }
            }
        }
    }

    @Test
    fun `every colour follows the wallpaper, each to its own shade`() {
        for (look in looks) {
            assertTrue(look.followWallpaper)
            val recorded = look.wallpaperRoles.values
            assertEquals("${look.id} records one value twice", recorded.size, recorded.toSet().size)
            for (key in look.wallpaperRoles.keys) {
                assertNotNull("$key is no shade", toneKeyValue(key, WallpaperTones.Baseline))
            }
            val drawn = listOfNotNull(
                look.boardBackground, look.keyBackground, look.keyText, look.modifierKeyBackground,
                look.modifierKeyText, look.enterKeyBackground, look.enterKeyText, look.pressedKeyBackground,
                look.accent, look.popupBackground, look.popupText, look.toolCircleBackground,
            ) + look.keyOverrides.values.flatMap { listOfNotNull(it.background, it.text) } +
                requireNotNull(look.glideTrail).colors
            for (color in drawn) assertTrue("%08X follows nothing".format(color), color in recorded)

            val green = look.recoloredBy(appPalette(0xFF3E8E5A, PaletteStyle.VIBRANT))
            assertNotEquals(look.boardBackground, green.boardBackground)
            assertNotEquals(look.keyOverrides["DELETE"], green.keyOverrides["DELETE"])
        }
    }

    @Test
    fun `every shaped key names a shape this build has`() {
        for (look in looks) {
            for ((key, style) in look.keyOverrides) assertNotNull(key, keyShapeKindOrNull(style.shape))
        }
    }

    @Test
    fun `the family is one light look and one dark one`() {
        assertEquals(listOf(false, true), looks.map { it.dark })
    }
}
