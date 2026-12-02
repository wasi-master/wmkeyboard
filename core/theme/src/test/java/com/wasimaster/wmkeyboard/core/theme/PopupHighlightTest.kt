package com.wasimaster.wmkeyboard.core.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** The long-press highlight's shape (Telegram 11089): what an old theme means, what travels, what keeps it. */
class PopupHighlightTest {

    private val plain = ThemeSpec(id = "t", name = "T")

    @Test
    fun `a theme from before the field keeps the circle`() {
        val old = ThemeCodec.decode("""{"id":"t","name":"T"}""")!!
        assertEquals(PopupHighlight.CIRCLE, old.popupHighlightShape)
        val glass = ThemeCodec.decode("""{"id":"t","name":"T","frost":{"rim":0.7}}""")!!
        assertEquals(PopupHighlight.CIRCLE, glass.popupHighlightShape)
    }

    @Test
    fun `a name this build does not know is the circle`() {
        assertEquals(PopupHighlight.CIRCLE, PopupHighlight.of("HEXAGON"))
        assertEquals(PopupHighlight.CIRCLE, PopupHighlight.of(null))
        assertEquals(PopupHighlight.BORDER, PopupHighlight.of("border"))
    }

    @Test
    fun `picking a shape turns no glass on, and the circle gives the theme back`() {
        val square = plain.withPopupHighlight(PopupHighlight.SQUARE)
        assertEquals(PopupHighlight.SQUARE, square.popupHighlightShape)
        assertFalse(square.frost!!.enabled)

        assertEquals(plain, square.withPopupHighlight(PopupHighlight.CIRCLE))
        assertSame(plain, plain.withPopupHighlight(PopupHighlight.CIRCLE))
    }

    @Test
    fun `a glass theme keeps its glass`() {
        val glass = plain.copy(frost = FrostSpec(rim = 0.7f))
        val border = glass.withPopupHighlight(PopupHighlight.BORDER)
        assertEquals(glass.frost!!.copy(popupHighlight = "BORDER"), border.frost)
        assertEquals(glass, border.withPopupHighlight(PopupHighlight.CIRCLE))
    }

    @Test
    fun `it round-trips through the codec`() {
        val border = plain.withPopupHighlight(PopupHighlight.BORDER)
        assertEquals(PopupHighlight.BORDER, ThemeCodec.decode(ThemeCodec.encode(border))!!.popupHighlightShape)
    }

    @Test
    fun `it outlasts a glass preset and the picture on the keys`() {
        val square = plain.copy(backgroundImage = "/data/files/theme_images/t.img")
            .withPopupHighlight(PopupHighlight.SQUARE)
        assertEquals(PopupHighlight.SQUARE, square.dressedForGlass(FrostPreset.FROSTED).popupHighlightShape)

        val cut = square.withPictureOnKeys(true)
        assertEquals(PopupHighlight.SQUARE, cut.popupHighlightShape)
        // Kept once: the glass put aside for later has none of its own.
        assertNull(cut.frost!!.beforeCutout!!.glass?.popupHighlight)
        assertEquals(PopupHighlight.SQUARE, cut.withPictureOnKeys(false).popupHighlightShape)
    }
}
