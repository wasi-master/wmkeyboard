package com.wasimaster.wmkeyboard.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What a key's corner says, with Shift off and on (#1591). */
class ShiftHintsTest {

    private fun Key.corner(mode: ShiftHintMode, cased: Boolean = false) = cornerText(mode, cased)?.text

    @Test
    fun `a hint that repeats the shifted key hides, moves on or stays`() {
        val key = Key("ด", shiftLabel = "ฎ", longPress = listOf("ฎ", ";", ":"))
        assertEquals("ฎ", key.corner(ShiftHintMode.KEEP))
        assertNull(key.corner(ShiftHintMode.HIDE))
        assertEquals(";", key.corner(ShiftHintMode.NEXT_OR_HIDE))
    }

    @Test
    fun `with nothing to move on to the corner is empty`() {
        val key = Key("ค", shiftLabel = "ฒ", longPress = listOf("ฒ"))
        assertNull(key.corner(ShiftHintMode.NEXT_OR_HIDE))
    }

    @Test
    fun `a hint the shifted key does not show stays in every mode`() {
        val key = Key("q", longPress = listOf("1", "Q"))
        for (mode in ShiftHintMode.entries) assertEquals("1", key.corner(mode, cased = true))
    }

    @Test
    fun `a capital counts as the key's own letter only where Shift cases`() {
        val key = Key("a", longPress = listOf("a", "à"))
        assertEquals("à", key.corner(ShiftHintMode.NEXT_OR_HIDE, cased = true))
        // Shift changes nothing on this key, so neither does its corner.
        assertEquals("a", key.corner(ShiftHintMode.HIDE, cased = false))
        assertNull(Key("a", longPress = listOf("A")).corner(ShiftHintMode.HIDE, cased = true))
    }

    @Test
    fun `labels and typed text both count`() {
        val typed = Key("ة", shiftLabel = "‍ۃ", shiftText = "ۃ", longPress = listOf("ۃ", "ت"))
        assertEquals("ت", typed.corner(ShiftHintMode.NEXT_OR_HIDE))
        val drawn = Key("ه", shiftLabel = "X", shiftText = "x1", longPress = listOf("y")).withTextLabel("y", "X")
        assertNull(drawn.corner(ShiftHintMode.HIDE))
    }

    @Test
    fun `the author's own corner text is held to the same rule`() {
        val key = Key("1", shiftLabel = "!", hint = "!", longPress = listOf("¹", "½"))
        assertEquals(CornerText("!", authored = true), key.cornerText())
        assertNull(key.corner(ShiftHintMode.HIDE))
        assertEquals(CornerText("¹", authored = false), key.cornerText(ShiftHintMode.NEXT_OR_HIDE))
        assertEquals(",?!", Key(".", shiftLabel = ":", hint = ",?!").corner(ShiftHintMode.HIDE))
    }

    @Test
    fun `a key with its hint off has no corner text`() {
        assertNull(Key("a", hint = "b", longPress = listOf("c"), hideHint = true).cornerText())
        assertNull(Key("a").cornerText())
    }

    @Test
    fun `a board can take its corners from Shift`() {
        val shift = CornerHintSource.SHIFT
        val thai = Key("ด", shiftLabel = "ฎ", longPress = listOf(";"))
        assertEquals(CornerText("ฎ", authored = false, fromShift = true), thai.cornerText(source = shift))
        assertEquals(";", thai.cornerText()?.text)
        assertEquals(";", thai.copy(hintSource = CornerHintSource.LONG_PRESS).cornerText(source = shift)?.text)
        assertEquals("ฎ", thai.copy(hintSource = shift).cornerText()?.text)
        // Shift on: the key shows it, so the corner does what a repeat does.
        assertNull(thai.cornerText(ShiftHintMode.HIDE, source = shift))
        assertEquals(";", thai.cornerText(ShiftHintMode.NEXT_OR_HIDE, source = shift)?.text)
        assertEquals("ฎ", thai.cornerText(ShiftHintMode.KEEP, source = shift)?.text)
        // A capital is no news, and the author's own text still leads.
        assertEquals("@", Key("a", longPress = listOf("@")).cornerText(source = shift)?.text)
        assertEquals("@", Key("a", shiftLabel = "A", longPress = listOf("@")).cornerText(source = shift)?.text)
        assertEquals(CornerText("x", authored = true), thai.copy(hint = "x").cornerText(source = shift))
    }

    @Test
    fun `a Shift corner does not wait for the press and hold hints`() {
        val shift = CornerHintSource.SHIFT
        val hold = CornerHintSource.LONG_PRESS
        val thai = Key("ด", shiftLabel = "ฎ", longPress = listOf(";"))
        assertTrue(thai.drawsCorner(thai.cornerText(source = shift)!!, hintsOn = false, source = shift))
        assertFalse(thai.drawsCorner(thai.cornerText()!!, hintsOn = false, source = hold))
        val authored = thai.copy(hint = "x")
        assertTrue(authored.drawsCorner(authored.cornerText(source = shift)!!, hintsOn = false, source = shift))
        assertFalse(authored.drawsCorner(authored.cornerText()!!, hintsOn = false, source = hold))
        val latin = Key("a", longPress = listOf("@"))
        assertFalse(latin.drawsCorner(latin.cornerText(source = shift)!!, hintsOn = false, source = shift))
    }

    @Test
    fun `a layer's corners beat its layout's`() {
        val spec = LayoutCodec.decode(
            """{"id":"corner-hints-test","name":"X","langId":"th","cornerHints":true,"cornerHintSource":"shift","layers":{
                "letters":{"rows":[[{"label":"a","hintSource":"long_press"}]]},
                "symbols":{"rows":[[{"label":"1"}]],"cornerHints":false,"cornerHintSource":"long_press"}}}""",
        )!!
        val letters = spec.compile(LayoutLayer.LETTERS)
        assertEquals(true, letters.cornerHints)
        assertEquals(CornerHintSource.SHIFT, letters.cornerHintSource)
        assertEquals(CornerHintSource.LONG_PRESS, letters.rows[0][0].hintSource)
        val symbols = spec.compile(LayoutLayer.SYMBOLS)
        assertEquals(false, symbols.cornerHints)
        assertEquals(CornerHintSource.LONG_PRESS, symbols.cornerHintSource)
        assertEquals(spec, LayoutCodec.decode(LayoutCodec.encodeForEditing(spec)))
    }

    @Test
    fun `a layer's mode beats its layout's, and both read by name`() {
        val spec = LayoutCodec.decode(
            """{"id":"shift-hints-test","name":"X","langId":"th","shiftCornerHintMode":"next_or_hide","layers":{
                "letters":{"rows":[[{"label":"a"}]]},
                "symbols":{"rows":[[{"label":"1"}]],"shiftCornerHintMode":"keep"}}}""",
        )!!
        assertEquals(ShiftHintMode.NEXT_OR_HIDE, spec.compile(LayoutLayer.LETTERS).shiftCornerHintMode)
        assertEquals(ShiftHintMode.KEEP, spec.compile(LayoutLayer.SYMBOLS).shiftCornerHintMode)
        assertEquals(spec, LayoutCodec.decode(LayoutCodec.encodeForEditing(spec)))
        val unknown = LayoutCodec.decode("""{"id":"y","name":"Y","langId":"th","shiftCornerHintMode":"blink"}""")!!
        assertNull(unknown.shiftCornerHintMode)
    }
}
