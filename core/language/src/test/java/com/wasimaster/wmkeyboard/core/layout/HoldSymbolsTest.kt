package com.wasimaster.wmkeyboard.core.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** "No symbols on press and hold": what it takes out of a letter's popup, and what it leaves. */
class HoldSymbolsTest {

    private fun held(label: String, vararg entries: String): List<String> =
        Key(label, longPress = entries.toList()).withoutHoldSymbols().longPress

    @Test
    fun `the symbol goes and the accents stay in order`() {
        assertEquals(listOf("à", "á", "â"), held("a", "@", "à", "á", "â"))
        assertEquals(listOf("č", "ć"), held("c", "'", "č", "ć"))
    }

    @Test
    fun `a letter that held only a symbol holds nothing`() {
        assertEquals(emptyList<String>(), held("f", "_"))
        assertEquals(emptyList<String>(), held("d", "$"))
        assertEquals(emptyList<String>(), held("j", "+"))
    }

    @Test
    fun `digits are left to the top row setting`() {
        assertEquals(listOf("6", "ž"), held("z", "6", "ž"))
    }

    @Test
    fun `letters of more than one character stay`() {
        assertEquals(listOf("l·l", "oʻ"), held("l", ")", "l·l", "oʻ"))
    }

    @Test
    fun `combining marks and joiners stay`() {
        assertEquals(listOf("\u094D", "\u200C"), held("क", "@", "\u094D", "\u200C"))
    }

    @Test
    fun `a key of several letters is a letter key`() {
        assertEquals(listOf("a", "s"), held("AS", "@", "a", "s", "#"))
    }

    @Test
    fun `punctuation and digit keys keep their popups`() {
        for (key in listOf(
            Key(".", longPress = listOf("…", ",", "?")),
            Key(",", longPress = listOf("!", "?")),
            Key("1", longPress = listOf("!", "¹")),
        )) {
            assertSame(key, key.withoutHoldSymbols())
        }
    }

    @Test
    fun `a letter with no symbol is not copied`() {
        val key = Key("s", longPress = listOf("š", "ś"))
        assertSame(key, key.withoutHoldSymbols())
    }
}
