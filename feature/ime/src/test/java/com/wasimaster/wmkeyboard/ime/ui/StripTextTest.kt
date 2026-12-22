package com.wasimaster.wmkeyboard.ime.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** A strip word is laid out once, however many times its width is asked for. */
@RunWith(RobolectricTestRunner::class)
class StripTextTest {

    private val density = Density(2f)
    private val measurer = TextMeasurer(
        createFontFamilyResolver(RuntimeEnvironment.getApplication()),
        density,
        LayoutDirection.Ltr,
        cacheSize = 8,
    )
    private val base = TextStyle(fontSize = 14.sp)

    private fun line(style: TextStyle) =
        measurer.naturalLine(AnnotatedString("keyboard"), style, density, LayoutDirection.Ltr)

    @Test
    fun `fitting and drawing find the layout the first asked for`() {
        val measured = line(stripWordStyle(base, 18.sp, null, stripWordWeight(primary = true)))
        val drawn = line(stripWordStyle(base, 18.sp * 1f, null, stripWordWeight(primary = true)).copy(color = Color.Red))
        assertSame(measured.multiParagraph, drawn.multiParagraph)
    }

    @Test
    fun `nothing to draw needs no room`() {
        val ruler = StripWordRuler(measurer, density, LayoutDirection.Ltr, base, bold = 18.sp, plain = 16.sp)
        assertEquals(0f, ruler.widthDp("", primary = true), 0f)
    }
}
