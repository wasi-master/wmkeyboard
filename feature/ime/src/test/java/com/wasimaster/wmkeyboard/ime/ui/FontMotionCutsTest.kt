package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import com.wasimaster.wmkeyboard.core.fonts.FontAxis
import com.wasimaster.wmkeyboard.core.fonts.FontVariations
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** What a font motion's cuts leave behind once no board moves its font. */
@RunWith(RobolectricTestRunner::class)
class FontMotionCutsTest {

    private val font = FontVariations(axes = listOf(FontAxis("wght", "Weight", 100f, 400f, 900f)))
    private val rest = mapOf("wght" to 400f)
    private val step = mapOf("wght" to 650f)
    private val resolver = createFontFamilyResolver(RuntimeEnvironment.getApplication())

    private var built = 0
    private val fonts = BoardFonts(null, null, null, font, rest) { axes ->
        built++
        family(axes)
    }

    private fun family(axes: Map<String, Float>): FontFamily = KeyboardFonts.googleFamily("Motion test", axes, font)

    @After
    fun tearDown() {
        FontMotionDriver.layers = 0
        FontMotionDriver.releaseIfUnused()
    }

    @Test
    fun `the cuts go once no layer is up, and the resting face stays`() {
        val resting = family(rest)
        val cut = family(step)
        fonts.typefaceAt(rest, FontWeight.Medium, resolver)
        fonts.typefaceAt(step, FontWeight.Medium, resolver)
        // An axis the font has none of leaves the resting face, which is no cut.
        fonts.typefaceAt(rest + ("SLNT" to 1f), FontWeight.Medium, resolver)
        FontMotionDriver.fonts = fonts

        FontMotionDriver.releaseIfUnused()

        assertSame(BoardFonts.None, FontMotionDriver.fonts)
        assertSame(resting, family(rest))
        assertNotSame(cut, family(step))
        val before = built
        fonts.withAxes(step)
        assertEquals(before + 1, built)
    }

    @Test
    fun `the keyboard's cuts go too when a preview moved its font last`() {
        fonts.withAxes(step)
        FontMotionDriver.fonts = fonts
        FontMotionDriver.fonts = BoardFonts(null, null, null, font, rest) { axes -> family(axes) }

        FontMotionDriver.releaseIfUnused()

        val before = built
        fonts.withAxes(step)
        assertEquals(before + 1, built)
    }

    @Test
    fun `a motion on screen keeps its cuts`() {
        val cut = family(step)
        fonts.typefaceAt(step, FontWeight.Medium, resolver)
        FontMotionDriver.fonts = fonts
        FontMotionDriver.layers = 1

        FontMotionDriver.releaseIfUnused()

        assertSame(fonts, FontMotionDriver.fonts)
        assertSame(cut, family(step))
    }

    @Test
    fun `a tuned font no motion asked for is kept`() {
        val tuned = family(mapOf("wght" to 333f))
        FontMotionDriver.releaseIfUnused()
        assertSame(tuned, family(mapOf("wght" to 333f)))
    }
}
