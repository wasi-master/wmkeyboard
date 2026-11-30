package com.wasimaster.wmkeyboard.core.prediction

import org.junit.Assert.assertEquals
import org.junit.Test

/** Which of its two languages a shared context model reads a sentence as. */
class ReadingLanguageTest {

    private val both = listOf("en", "bn_rom")

    private fun reading(primary: String, vararg words: Set<String>, languages: List<String> = both): String {
        val mix = FieldLanguageMix()
        words.forEach(mix::record)
        return FieldLanguageMix.readingLanguage(languages, primary, mix.shares(), 0.34)
    }

    private val english = setOf("en")
    private val banglish = setOf("bn_rom")

    @Test
    fun englishOnAnEnglishLayoutIsReadAsEnglish() {
        // Banglish under "Also suggest from" had it read as Banglish.
        assertEquals("en", reading("en", english, english, english))
    }

    @Test
    fun banglishOnAnEnglishLayoutIsReadAsBanglish() {
        assertEquals("bn_rom", reading("en", banglish, banglish))
    }

    @Test
    fun englishOnTheBanglishLayoutIsReadAsEnglish() {
        assertEquals("en", reading("bn_rom", english, english))
    }

    @Test
    fun nothingToGoOnIsTheLayoutsLanguage() {
        assertEquals("en", reading("en"))
        assertEquals("bn_rom", reading("bn_rom"))
        assertEquals("en", reading("en", english + banglish, english + banglish))
    }

    @Test
    fun theLastWordsDecide() {
        assertEquals("bn_rom", reading("en", english, english, banglish, banglish, banglish))
    }

    @Test
    fun aModelForOneLanguageKeepsTheLayouts() {
        assertEquals("en", reading("en", banglish, banglish, languages = listOf("en")))
    }
}
