package com.wasimaster.wmkeyboard.core.clipboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The word before a code's keyword that says it is no code ("zip code"), read backwards from the keyword (#1588). */
class ClipDeniedKeywordTest {

    private fun denied(before: String) = ClipEntities.isDeniedKeyword(before + "code 90210", before.length)

    @Test
    fun `the word before the keyword decides, past any space between`() {
        assertTrue(denied("zip "))
        assertTrue(denied("Your ZIP \n\t"))
        assertTrue(denied("(postal\u00A0"))
        assertTrue(denied("country"))
        assertFalse(denied("login "))
        assertFalse(denied("zip, "))
        assertFalse(denied("9zip1 "))
        assertTrue(denied("9zip "))
    }

    @Test
    fun `nothing before the keyword denies nothing`() {
        assertFalse(denied(""))
        assertFalse(denied(" \n "))
        assertFalse(ClipEntities.isDeniedKeyword("", 0))
        // Past the end counts as the end, as it always has.
        assertTrue(ClipEntities.isDeniedKeyword("zip", 99))
    }

    @Test
    fun `a longer word that ends in a denied one is not denied`() {
        assertFalse(denied("unzip "))
        assertFalse(denied("a".repeat(10_000) + "zip "))
        assertFalse(denied("countrys "))
    }

    @Test
    fun `it answers as it did when it copied everything before the keyword`() {
        val deny = listOf("zip", "country", "IBAN", "Colour", "barcode", "\u0130ban", "login", "\u9A8C\u8BC1")
        val gaps = listOf("", " ", "\n", "\u00A0", "\u2003 ", ".", "- ", "1")
        for (word in deny) {
            for (gap in gaps) {
                for (lead in listOf("", "x", " ", "x ", "\uD83D\uDE00")) {
                    val text = lead + word + gap
                    val old = text.trimEnd().takeLastWhile { it.isLetter() }.lowercase()
                    val listed = old in setOf("zip", "country", "iban", "colour")
                    assertEquals(text, listed, denied(text))
                }
            }
        }
    }
}
