package com.wasimaster.wmkeyboard.core.prediction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactNamesTest {

    @Test fun exposesWordKeysAndDisplayCase() {
        val contacts = ContactNames.fromNames(listOf("Wasi Mollik"))
        assertEquals(setOf("wasi", "mollik"), contacts.wordKeys)
        assertEquals("Wasi", contacts.displayOf("wasi"))
        assertEquals("Mollik", contacts.displayOf("mollik"))
        assertNull(contacts.displayOf("unknown"))
    }

    @Test fun splitsNamesAndCountsRepeats() {
        val contacts = ContactNames.fromNames(
            listOf("Md. Rakib Islam", "Md. Karim Islam", "রাহিম আহমেদ")
        )
        assertTrue(contacts.contains("rakib"))
        assertTrue(contacts.contains("islam"))
        assertTrue(contacts.contains("রাহিম"))
        assertTrue(contacts.contains("md")) // "Md." loses the dot, keeps the word
        // "Islam" appears twice, so it outranks single-occurrence words.
        assertEquals("Islam", contacts.complete("is", limit = 3).first().word)
    }

    @Test fun keepsDisplayCapitalization() {
        val contacts = ContactNames.fromNames(listOf("Wasi Mollik"))
        assertEquals("Wasi", contacts.complete("wa", limit = 1).first().word)
        assertEquals(listOf("Mollik"), contacts.nextWords("wasi"))
    }

    @Test fun ignoresShortAndEmptyParts() {
        val contacts = ContactNames.fromNames(listOf("A B", "  ", "X (work)"))
        assertTrue(contacts.complete("a", limit = 5).isEmpty())
        assertTrue(contacts.contains("work"))
    }

    @Test fun onlySpellingsThatShowTheirCapitalsAreKept() {
        val contacts = ContactNames.fromNames(
            listOf("Zayd McKay", "OMAR ali", "R2D2 Droid", "o'brien", "Siân O'Brien"),
            withCapitals = true,
        )
        assertEquals(listOf("Zayd"), contacts.capitalsOf("zayd"))
        assertEquals(listOf("McKay"), contacts.capitalsOf("mckay"))
        assertEquals(listOf("O'Brien"), contacts.capitalsOf("o'brien"))
        assertEquals(listOf("Siân"), contacts.capitalsOf("siân"))
        assertTrue(contacts.capitalsOf("omar").isEmpty())
        assertTrue(contacts.capitalsOf("ali").isEmpty())
        assertTrue(contacts.capitalsOf("r2d2").isEmpty())
        assertTrue(contacts.capitalsOf("nobody").isEmpty())
    }

    @Test fun aNameFirstSeenInCapitalsStillAnswersWithTheOtherSpelling() {
        val names = listOf("OMAR Khan", "Omar Ali", "zayd", "Zayd")
        val contacts = ContactNames.fromNames(names, withCapitals = true)
        assertEquals(listOf("Omar"), contacts.capitalsOf("omar"))
        assertEquals("OMAR", contacts.displayOf("omar"))
        assertEquals(listOf("Zayd"), contacts.capitalsOf("zayd"))
        assertEquals("zayd", contacts.displayOf("zayd"))
        assertEquals(listOf("Khan"), contacts.capitalsOf("khan"))
    }

    @Test fun anIndexBuiltWithoutCapitalsHasNone() {
        assertTrue(ContactNames.fromNames(listOf("Zayd McKay")).capitalsOf("mckay").isEmpty())
    }

    @Test fun aNameSavedTwoWaysReadsTheSameInAnyOrder() {
        val names = listOf("Ann McKay", "Bob Mckay", "Cy Mckay", "Dee MCKAY", "Eve mckay")
        assertEquals(
            listOf("Mckay", "McKay"),
            ContactNames.fromNames(names, withCapitals = true).capitalsOf("mckay"),
        )
        val tied = listOf("Ann McKay", "Bob Mckay")
        val forward = ContactNames.fromNames(tied, withCapitals = true).capitalsOf("mckay")
        val backward = ContactNames.fromNames(tied.reversed(), withCapitals = true).capitalsOf("mckay")
        assertEquals(listOf("McKay", "Mckay"), forward)
        assertEquals(forward, backward)
    }
}
