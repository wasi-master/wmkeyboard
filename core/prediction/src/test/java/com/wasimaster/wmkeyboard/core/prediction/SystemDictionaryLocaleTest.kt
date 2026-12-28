package com.wasimaster.wmkeyboard.core.prediction

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The language column of a row written to Android's personal dictionary (#2014). */
class SystemDictionaryLocaleTest {

    private fun row(tag: String?, vararg phone: String) =
        SystemUserDictionary.rowLocale(tag, phone.map(Locale::forLanguageTag))?.toString()

    @Test fun thePhonesOwnLocaleOfTheLanguageWins() {
        assertEquals("en_GB", row("en-US", "de-DE", "en-GB"))
    }

    @Test fun aLanguageThePhoneLacksKeepsItsOwnCountry() {
        assertEquals("fr_FR", row("fr-FR", "en-GB"))
        assertEquals("eo", row("eo", "en-GB"))
    }

    @Test fun noScriptGoesIntoTheColumn() {
        assertEquals("sr_RS", row("sr-Latn-RS", "en-GB"))
    }

    @Test fun noLanguageIsForAllLanguages() {
        assertNull(row(null, "en-GB"))
    }
}
