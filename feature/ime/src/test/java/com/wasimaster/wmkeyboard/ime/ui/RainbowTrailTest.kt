package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import com.wasimaster.wmkeyboard.core.settings.AccessibilitySettings
import com.wasimaster.wmkeyboard.core.settings.ColorVisionFilter
import com.wasimaster.wmkeyboard.core.settings.GlideTrailColor
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.PowerSavingSettings
import com.wasimaster.wmkeyboard.core.settings.underPowerSaving
import com.wasimaster.wmkeyboard.core.theme.TouchRingMode
import com.wasimaster.wmkeyboard.core.theme.TrailPalette
import com.wasimaster.wmkeyboard.core.theme.TrailSparkleKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The glide trail's rainbow, laid over whatever the theme gives the trail. */
class RainbowTrailTest {

    private val plain = defaultKbTheme(
        scheme = darkColorScheme(),
        dark = true,
        amoled = false,
        settings = KeyboardSettings(),
    ).copy(trail = KbTrail.Plain)

    private val themed = plain.copy(
        trail = KbTrail(
            colors = listOf(Color.Red, Color.Blue),
            flow = 0.5f,
            glow = 0.5f,
            sparkles = TrailSparkleKind.SPARKS,
            ring = TouchRingMode.BOTH,
        ),
    )

    private val rainbow = TrailPalette.RAINBOW.colors.map { Color(it.toInt()) }

    @Test
    fun `the theme's own colours are the default and change nothing`() {
        assertEquals(GlideTrailColor.THEME, KeyboardSettings().gesture.trailColor)
        assertSame(themed, themed.withTrailColor(GlideTrailColor.THEME))
        assertTrue(themed.trailBandColors.isEmpty())
        assertEquals(Color.Blue, themed.trailHead)
    }

    @Test
    fun `a rainbow colours the comet and the straight line over any theme`() {
        for (kb in listOf(plain, themed)) {
            val shown = kb.withTrailColor(GlideTrailColor.RAINBOW)
            assertEquals(rainbow, shown.trail.colors)
            assertEquals(rainbow, shown.trailBandColors)
            assertEquals("the rings keep the theme's colour", kb.trailHead, shown.trailHead)
            assertEquals(
                "everything else of the trail stays",
                kb.trail,
                shown.trail.copy(colors = kb.trail.colors, themeHead = null, bandInColors = false),
            )
        }
    }

    @Test
    fun `a rainbow holds still with the rest of a still theme`() {
        val saving = KeyboardSettings(powerSaving = PowerSavingSettings(dropMovingThemes = true)).underPowerSaving()
        val still = themed.withTrailColor(GlideTrailColor.RAINBOW).accessibilityAdjusted(saving)
        assertEquals(0f, still.trail.flow)
        assertNull(still.trail.sparkles)
        assertEquals(rainbow, still.trailBandColors)
    }

    @Test
    fun `high contrast keeps the trail in one colour`() {
        val shown = themed.withTrailColor(GlideTrailColor.RAINBOW)
            .accessibilityAdjusted(KeyboardSettings(accessibility = AccessibilitySettings(highContrast = true)))
        assertEquals(KbTrail.Plain, shown.trail)
    }

    @Test
    fun `colour vision correction reaches the rainbow`() {
        val settings = KeyboardSettings(
            accessibility = AccessibilitySettings(
                colorVision = ColorVisionFilter.entries.first { it != ColorVisionFilter.NONE },
            ),
        )
        val shown = themed.withTrailColor(GlideTrailColor.RAINBOW).accessibilityAdjusted(settings)
        assertEquals(rainbow.size, shown.trailBandColors.size)
        assertNotEquals(rainbow, shown.trailBandColors)
    }

    @Test
    fun `the colours run from the tail to the finger`() {
        assertEquals(rainbow.first(), trailColorAt(rainbow, 0f, Float.NaN, Color.White))
        assertEquals(rainbow.last(), trailColorAt(rainbow, 1f, Float.NaN, Color.White))
    }
}
