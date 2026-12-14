package com.wasimaster.wmkeyboard.core.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The held key's own look, and the popup blur switch (#1855): what an old theme means, what travels, what keeps it. */
class PressedKeyTest {

    private val plain = ThemeSpec(id = "t", name = "T")

    @Test
    fun `a theme from before the fields only changes colour, and blurs behind popups`() {
        val glass = ThemeCodec.decode("""{"id":"t","name":"T","frost":{"rim":0.7}}""")!!
        assertNull(glass.pressedKeyLook)
        assertTrue(glass.frost!!.blurBehindPopups)
        assertNull(ThemeCodec.decode("""{"id":"t","name":"T"}""")!!.pressedKeyLook)
    }

    @Test
    fun `a shape turns no glass on, and clearing it gives the theme back`() {
        val pill = plain.withPressedKey { it.copy(shape = KeyShapeKind.PILL.name) }
        assertEquals(KeyShapeKind.PILL, pill.pressedKeyLook!!.shapeKind)
        assertFalse(pill.frost!!.enabled)
        assertEquals(plain, pill.withPressedKey { it.copy(shape = null) })
        assertSame(plain, plain.withPressedKey { it.copy(highlightWidthDp = 5f) })
    }

    @Test
    fun `a highlight alone keeps the key's own shape`() {
        val lit = plain.withPressedKey { it.copy(highlight = 0x80FFFFFF) }
        assertNull(lit.pressedKeyLook!!.shapeKind)
        assertEquals(0x80FFFFFF, lit.pressedKeyLook!!.highlight)
    }

    @Test
    fun `a shape this build does not know is the key's own`() {
        assertNull(plain.withPressedKey { it.copy(shape = "BLOB") }.pressedKeyLook)
        assertNull(PressedKeySpec(shape = KeyShapeKind.NONE.name).shapeKind)
    }

    @Test
    fun `it round-trips, and outlasts a glass preset and the picture on the keys`() {
        val look = plain.copy(backgroundImage = "/data/files/theme_images/t.img", frost = FrostSpec(blurBehindPopups = false))
            .withPressedKey { it.copy(shape = KeyShapeKind.PILL.name, highlight = 0xFFFFFFFF) }
        assertEquals(look.frost, ThemeCodec.decode(ThemeCodec.encode(look))!!.frost)

        val dressed = look.dressedForGlass(FrostPreset.FROSTED)
        assertEquals(look.pressedKeyLook, dressed.pressedKeyLook)
        assertFalse(dressed.frost!!.blurBehindPopups)

        val cut = look.withPictureOnKeys(true)
        assertEquals(look.pressedKeyLook, cut.pressedKeyLook)
        assertNull(cut.frost!!.beforeCutout!!.glass?.pressedKey)
        val back = cut.withPictureOnKeys(false)
        assertEquals(look.pressedKeyLook, back.pressedKeyLook)
        assertFalse(back.frost!!.blurBehindPopups)
    }
}
