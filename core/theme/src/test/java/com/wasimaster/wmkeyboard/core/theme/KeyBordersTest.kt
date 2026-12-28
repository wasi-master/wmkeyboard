package com.wasimaster.wmkeyboard.core.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every theme without key borders (#356): what goes, and which label colours are left readable. */
class KeyBordersTest {

    private val white = 0xFFFFFFFFL
    private val black = 0xFF000000L
    private val cream = 0xFFF5EBD0L

    /** White letters on grey keys over a black board, which read just as well with no keys. */
    private val dark = ThemeSpec(
        id = "custom_1",
        name = "Dark",
        boardBackground = black,
        keyBackground = 0xFF303030L,
        keyText = white,
        modifierKeyText = 0xFFDDDDDDL,
    )

    /** Black letters on cream keys over a black board, which vanish with the keys. */
    private val inkOnCream = dark.copy(keyBackground = cream, keyText = black, modifierKeyText = black)

    @Test
    fun `every single key loses its face with the rest`() {
        val theme = dark.copy(
            keyOverrides = mapOf(
                "ENTER" to KeyOverride(background = 0xFFFF0000L, text = black, border = white, labelScale = 1.5f),
                "a" to KeyOverride(text = 0xFFFFFF00L),
            ),
        )
        val bare = theme.withoutKeyFaces()
        assertEquals(KeyShapeKind.NONE, bare.keyShape)
        // Its text colour was picked for the red, and the size was not.
        assertEquals(KeyOverride(labelScale = 1.5f), bare.keyOverrides["ENTER"])
        assertEquals(KeyOverride(text = 0xFFFFFF00L), bare.keyOverrides["a"])
    }

    @Test
    fun `a theme that has no key shape comes back as it is`() {
        val theme = dark.copy(
            keyShape = KeyShapeKind.NONE,
            keyOverrides = mapOf("ENTER" to KeyOverride(background = 0xFFFF0000L)),
        )
        assertSame(theme, theme.withoutKeyFaces())
        assertSame(theme, theme.withBareKeys())
    }

    @Test
    fun `labels that read on the board keep their colour`() {
        assertEquals(BareLabels(white, 0xFFDDDDDDL, null), dark.bareLabels())
        assertEquals(dark.withoutKeyFaces(), dark.withBareKeys())
    }

    @Test
    fun `labels that would vanish take a colour that reads on the board`() {
        assertEquals(BareLabels(white, white, null), inkOnCream.bareLabels())
        assertEquals(cream, inkOnCream.copy(suggestionText = cream).bareLabels().key)
        assertNull(inkOnCream.copy(hintText = 0xFF101010L).bareLabels().hint)
        assertEquals(cream, inkOnCream.copy(hintText = cream).bareLabels().hint)
    }

    @Test
    fun `what borrowed the label colour keeps it`() {
        val bare = inkOnCream.withBareKeys()
        assertEquals(white, bare.keyText)
        assertEquals(white, bare.modifierKeyText)
        assertEquals(black, bare.chipText)
        assertEquals(black, bare.popupText)
    }

    @Test
    fun `a pressed key keeps the face and the label it had`() {
        val bare = inkOnCream.withBareKeys()
        assertEquals(black, bare.pressedKeyText)
        assertEquals(black, bare.pressedModifierKeyText)
        assertEquals(black, bare.pressedEnterKeyText)
        // Between the cream and the black, not between the cream and the new white.
        assertTrue((bare.pressedKeyBackground!! and 0xFFL) < (cream and 0xFFL))
        assertEquals(cream, inkOnCream.copy(pressedKeyBackground = cream).withBareKeys().pressedKeyBackground)
    }

    @Test
    fun `a hint that does not read goes even when the labels stay`() {
        assertNull(dark.copy(hintText = 0xFF101010L).withBareKeys().hintText)
    }

    @Test
    fun `labels over a picture take the colour of the suggestions`() {
        val photo = inkOnCream.copy(backgroundImage = "/photo.jpg", suggestionText = cream)
        assertEquals(cream, photo.bareLabels().key)
    }

    @Test
    fun `a picture cut to the keys goes back on the board`() {
        val cut = dark.copy(backgroundImage = "/photo.jpg").withPictureOnKeys(true)
        assertFalse(cut.withoutKeyFaces().pictureOnKeys)
    }
}
