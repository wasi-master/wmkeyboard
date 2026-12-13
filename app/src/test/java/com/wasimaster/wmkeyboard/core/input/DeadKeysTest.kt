package com.wasimaster.wmkeyboard.core.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeadKeysTest {

    private val acute = '́'
    private val grave = '̀'
    private val tilde = '̃'

    @Test fun combiningMarksAreDeadKeys() {
        assertTrue(DeadKeys.isDeadKey("́"))
        assertTrue(DeadKeys.isDeadKey("̧"))
    }

    @Test fun spacingAccentsAndLettersAreNotDeadKeys() {
        // These are characters people type literally — `a^2`, a shell
        // backtick — so they must never arm an accent.
        assertFalse(DeadKeys.isDeadKey("´"))
        assertFalse(DeadKeys.isDeadKey("^"))
        assertFalse(DeadKeys.isDeadKey("~"))
        assertFalse(DeadKeys.isDeadKey("`"))
        assertFalse(DeadKeys.isDeadKey("e"))
        assertFalse(DeadKeys.isDeadKey(""))
        assertFalse(DeadKeys.isDeadKey("ab"))
    }

    @Test fun combinesIntoPrecomposedCharacters() {
        assertEquals("é", DeadKeys.combine('e', acute))
        assertEquals("à", DeadKeys.combine('a', grave))
        assertEquals("ñ", DeadKeys.combine('n', tilde))
        assertEquals("Ü", DeadKeys.combine('U', '̈'))
        assertEquals("ç", DeadKeys.combine('c', '̧'))
    }

    @Test fun combineRefusesPairsUnicodeHasNoCharacterFor() {
        assertNull(DeadKeys.combine('q', tilde))
        assertNull(DeadKeys.combine('7', acute))
    }

    @Test fun applyFallsBackToSpacingAccentPlusText() {
        assertEquals("é", DeadKeys.apply(acute, "e"))
        // No precomposed "q with tilde": keep both, losing nothing.
        assertEquals("~q", DeadKeys.apply(tilde, "q"))
        // Multi-character input can never combine.
        assertEquals("´ab", DeadKeys.apply(acute, "ab"))
    }

    @Test fun standaloneUsesSpacingFormWhereOneExists() {
        assertEquals("´", DeadKeys.standalone(acute))
        assertEquals("`", DeadKeys.standalone(grave))
        // A mark with no spacing form stays visible on a dotted circle
        // rather than silently attaching to the previous character.
        assertEquals("◌̖", DeadKeys.standalone('̖'))
    }

    @Test fun stackedAccentsComposeInPressOrder() {
        assertEquals("ấ", DeadKeys.applyAll("\u0302\u0301", "a"))
        assertEquals("ǭ", DeadKeys.applyAll("\u0328\u0304", "o"))
        // No precomposed letter: the letter keeps its marks, composed as far as Unicode goes.
        assertEquals("q\u0302\u0301", DeadKeys.applyAll("\u0302\u0301", "q"))
        // A non-letter takes no accents.
        assertEquals("^´1", DeadKeys.applyAll("\u0302\u0301", "1"))
        // One mark behaves as before.
        assertEquals("~q", DeadKeys.applyAll("\u0303", "q"))
        assertEquals("^´", DeadKeys.standaloneAll("\u0302\u0301"))
    }

    @Test fun physicalDeadKeysArmTheSameMarks() {
        // What KeyCharacterMap reports for ´ ` ^ ~ ¨, in its old and new spellings.
        assertEquals(acute, DeadKeys.fromKeyCharacterMap(0x00B4))
        assertEquals(grave, DeadKeys.fromKeyCharacterMap(0x02CB))
        assertEquals(grave, DeadKeys.fromKeyCharacterMap('`'.code))
        assertEquals('\u0302', DeadKeys.fromKeyCharacterMap(0x02C6))
        assertEquals('\u0302', DeadKeys.fromKeyCharacterMap('^'.code))
        assertEquals(tilde, DeadKeys.fromKeyCharacterMap(0x02DC))
        assertEquals('\u0308', DeadKeys.fromKeyCharacterMap(0x00A8))
        assertNull(DeadKeys.fromKeyCharacterMap('x'.code))
        assertNull(DeadKeys.fromKeyCharacterMap(0))
    }

    @Test fun usInternationalQuotesStayQuotesBeforeConsonants() {
        val quote = DeadKeys.fromKeyCharacterMap('\''.code)!!
        assertEquals("á", DeadKeys.applyAll(quote.toString(), "a"))
        assertEquals("'t", DeadKeys.applyAll(quote.toString(), "t"))
        assertEquals("'", DeadKeys.standalone(quote))
        val double = DeadKeys.fromKeyCharacterMap('"'.code)!!
        assertEquals("ü", DeadKeys.applyAll(double.toString(), "u"))
        assertEquals("\"", DeadKeys.standaloneAll(double.toString()))
    }

    @Test fun strokeGivesTheStrokedLetters() {
        val stroke = DeadKeys.fromKeyCharacterMap('-'.code)!!
        assertEquals("ø", DeadKeys.applyAll(stroke.toString(), "o"))
        assertEquals("Đ", DeadKeys.applyAll(stroke.toString(), "D"))
        assertEquals("-x", DeadKeys.applyAll(stroke.toString(), "x"))
    }
}
