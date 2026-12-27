package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.script.LanguageRegistry
import com.wasimaster.wmkeyboard.core.transliteration.IndicProfiles
import com.wasimaster.wmkeyboard.core.transliteration.MinorPhonetic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Schemes are built one at a time, so what is asked for has to be what the whole list holds. */
class PhoneticSchemesTest {

    @Test
    fun `every language's scheme is the one the list holds`() {
        for (scheme in PhoneticSchemes.all) {
            assertSame(scheme.languageId, scheme, PhoneticSchemes.forLanguage(scheme.languageId))
        }
        assertSame(PhoneticSchemes.BENGALI, PhoneticSchemes.forLanguage(PhoneticSchemes.BENGALI_LANGUAGE))
        assertSame(PhoneticSchemes.HINDI, PhoneticSchemes.forLanguage(PhoneticSchemes.HINDI_LANGUAGE))
    }

    /** The list of ids is written out a second time in PhoneticSchemes, to answer for English without the tables. */
    @Test
    fun `every language with rules has a scheme, in order`() {
        val expected = listOf("bn", "hi", "ur") +
            (IndicProfiles.all + IndicProfiles.minor).map { it.languageId } +
            listOf("as", "fa", "ar", "el") +
            MinorPhonetic.languages.keys
        assertEquals(expected, PhoneticSchemes.all.map { it.languageId })
        assertEquals(expected.distinct(), expected)
    }

    @Test
    fun `a language typed as it is written has none`() {
        for (id in listOf(null, "", " ", "en", "fr", "mr gu", "Mr")) assertNull(id, PhoneticSchemes.forLanguage(id))
        val phonetic = PhoneticSchemes.all.mapTo(HashSet()) { it.languageId }
        for (language in LanguageRegistry.all) {
            if (language.id !in phonetic) assertNull(language.id, PhoneticSchemes.forLanguage(language.id))
        }
    }
}
