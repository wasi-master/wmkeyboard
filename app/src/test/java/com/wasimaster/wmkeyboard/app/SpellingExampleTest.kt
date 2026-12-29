package com.wasimaster.wmkeyboard.app

import com.wasimaster.wmkeyboard.core.prediction.PhoneticSchemes
import com.wasimaster.wmkeyboard.core.prediction.SpellingMap
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** The example on a language's Spellings row is what that language's own list writes. */
class SpellingExampleTest {

    private val others = SpellingMap.LANGUAGES - PhoneticSchemes.BENGALI_LANGUAGE

    @Test
    fun `every language with the row has an example`() {
        assertEquals(emptyList<String>(), others.filter { phoneSpelling(it) == null })
    }

    @Test
    fun `the example is the first spelling on the language's list`() {
        for (langId in others) {
            val list = SpellingMap.load(File("src/main/assets/dictionaries/en_$langId.tsv").inputStream())
            assertEquals(langId, list.lookup(SPELLING_EXAMPLE_WORD).firstOrNull(), phoneSpelling(langId))
        }
    }
}
