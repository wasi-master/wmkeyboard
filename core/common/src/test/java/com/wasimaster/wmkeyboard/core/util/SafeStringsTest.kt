package com.wasimaster.wmkeyboard.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

/** Formats the way Play's automatic translation has broken them. */
class SafeStringsTest {

    private fun format(text: String, vararg args: Any?) = formatLeniently(text, args)

    @Test
    fun `a whole format reads as it always did`() {
        assertEquals("3 of 10, 45%", format("%1\$d of %2\$d, %3\$d%%", 3, 10, 45))
        assertEquals("10x20", format("%1\$dx%2\$d", 10, 20))
        assertEquals("1.50 and 07", format("%.2f and %02d", 1.5, 7).replace(',', '.'))
    }

    @Test
    fun `a per cent sign that lost its second half stays`() {
        assertEquals("160% des Textes, Deutsch", format("160% des Textes, %1\$s", "Deutsch"))
        assertEquals("100%, 4", format("100%, %1\$d", 4))
    }

    @Test
    fun `a value that does not fit its placeholder is shown as it is`() {
        assertEquals("2 variants, down", format("%1\$d, %2\$s", "2 variants", "down"))
    }

    @Test
    fun `a placeholder without a value is left out`() {
        assertEquals("one ", format("%1\$s %2\$s", "one"))
    }

    @Test
    fun `spaces inside a placeholder are passed over`() {
        assertEquals("a b", format("% 1\$ s %2 \$s", "a", "b"))
    }
}
