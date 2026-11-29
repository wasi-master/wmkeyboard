package com.wasimaster.wmkeyboard.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
