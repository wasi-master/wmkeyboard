package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.script.RomanizedSpeech
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.FileNotFoundException

/** Dictation in a romanized language, heard as the language and written in Latin letters (#948). */
class RomanizedDictationTest {

    private val assets = mapOf(
        "dictionaries/en_ta.tsv" to "meeting\tமீட்டிங்\n",
        "dictionaries/ta_rom.tsv" to "romba\tரொம்ப\n",
        "dictionaries/en_hi.tsv" to "phone\tफ़ोन\n",
        "dictionaries/hi_rom.tsv" to "zindagi\tज़िंदगी\njindagi\tज़िंदगी\nzaroorat\tज़रूरत\njarurat\tज़रूरत\n",
    )

    private val dictation = RomanizedDictation { name ->
        assets[name]?.byteInputStream(Charsets.UTF_8) ?: throw FileNotFoundException(name)
    }

    @Test
    fun `a romanized language is heard as the language itself`() {
        assertEquals("hi", RomanizedSpeech.spokenAs("hi_rom"))
        assertEquals("ta", RomanizedSpeech.spokenAs("ta_rom"))
        assertNull(RomanizedSpeech.spokenAs("hi"))
        assertNull(RomanizedSpeech.spokenAs("en"))
        // Romi is Konkani's own spelling, not a transliteration.
        assertNull(RomanizedSpeech.spokenAs("kok_rom"))
        assertEquals(listOf("hi", "en"), RomanizedSpeech.heard(listOf("hi_rom", "en", "hi")))
    }

    @Test
    fun `a language picked in both scripts is left as heard`() {
        assertEquals(listOf("hi_rom"), RomanizedSpeech.targets(listOf("hi_rom", "en")))
        assertEquals(emptyList<String>(), RomanizedSpeech.targets(listOf("hi_rom", "hi")))
    }

    @Test
    fun `the maps spell a loanword in english and a common word as people chat it`() {
        dictation.prepare(listOf("ta_rom"))
        assertEquals("Romba nalla meeting", dictation.romanize("ரொம்ப நல்ல மீட்டிங்", listOf("ta_rom")))
    }

    @Test
    fun `before the maps are loaded the romanizer still writes every word`() {
        assertEquals("Romba nalla", dictation.romanize("ரொம்ப நல்ல", listOf("ta_rom")))
    }

    @Test
    fun `a model spells a long word the maps do not know, and a short one stays with the rules`() {
        dictation.prepare(listOf("ta_rom"))
        val heard = "ரொம்ப நல்ல வணக்கம்"
        // ரொம்ப is in the map; நல்ல is four characters, too short to ask about.
        assertEquals(mapOf("ta" to listOf("வணக்கம்")), dictation.unmapped(heard, listOf("ta_rom")))
        val readings = mapOf("ta" to mapOf("வணக்கம்" to listOf("vanakam", "vanakkam")))
        assertEquals("Romba nalla vanakam", dictation.romanize(heard, listOf("ta_rom"), readings))
        assertEquals("Romba nalla vanakkam", dictation.romanize(heard, listOf("ta_rom")))
    }

    @Test
    fun `latin already in the phrase, and a language not picked, are left alone`() {
        assertEquals("meeting nalla", dictation.romanize("meeting நல்ல", listOf("ta_rom")))
        assertEquals("नमस्ते", dictation.romanize("नमस्ते", listOf("ta_rom")))
        assertEquals("ரொம்ப", dictation.romanize("ரொம்ப", emptyList()))
    }

    @Test
    fun `digits come out in ascii and a sinhala stop stays a stop`() {
        assertEquals("Mama 4 ta enawaa.", dictation.romanize("මම 4 ට එනවා.", listOf("si_rom")))
        assertEquals("Privet, 5", dictation.romanize("Привет, 5", listOf("ru_rom")))
    }

    @Test
    fun `hindi heard without its nuktas is still written with z and f`() {
        dictation.prepare(listOf("hi_rom"))
        // Google's recogniser leaves the dot out: जिंदगी, not ज़िंदगी (#1621).
        assertEquals("Zindagi zaroorat", dictation.romanize("जिंदगी जरूरत", listOf("hi_rom")))
        assertEquals("Phone saaf", dictation.romanize("फोन साफ", listOf("hi_rom")))
        // A long one is not asked of the model either: its z is known.
        assertEquals(emptyMap<String, List<String>>(), dictation.unmapped("जिम्मेदारी", listOf("hi_rom")))
        // Nepali says it with a j, and shares the maps.
        assertEquals("Jaruri", dictation.romanize("जरुरी", listOf("ne_rom")))
    }

    @Test
    fun `a native j or ph keeps its letter`() {
        for (word in listOf("जाना", "जीवन", "गुजरात", "राजीव", "मेजर", "मजबूर", "फिर", "सफल", "विस्फोट", "ज़रूर", "काम")) {
            assertEquals(word, HindiNukta.restored(word))
        }
        assertEquals("मज़ेदार", HindiNukta.restored("मजेदार"))
        assertEquals("फ़र्ज़", HindiNukta.restored("फर्ज"))
        assertEquals("सज़ा", HindiNukta.restored("सजा"))
        assertEquals("सजाना", HindiNukta.restored("सजाना"))
    }

    @Test
    fun `hinglish a recognizer wrote in latin with a j gets its z`() {
        // Google can hand the words back in Latin letters already (#1621).
        assertEquals("Zindagi zaroorat, Kamzor", dictation.romanize("Jindagi jarurat, Kamjor", listOf("hi_rom")))
        assertEquals("ZABARDAST zahir izhaar", dictation.romanize("JABARDAST jahir ijhaar", listOf("hi_rom")))
        // Words said with a j keep it, and so does a word inside another.
        assertEquals("jaana jaldi baji majboor", dictation.romanize("jaana jaldi baji majboor", listOf("hi_rom")))
        assertEquals("Jindagiyaan", dictation.romanize("Jindagiyaan", listOf("hi_rom")))
        // Nepali says them with a j, and English is not touched.
        assertEquals("jindagi", dictation.romanize("jindagi", listOf("ne_rom")))
        assertEquals("jindagi", dictation.romanize("jindagi", emptyList()))
    }

    @Test
    fun `a z word of the user's own list mends its j spellings in hinglish`() {
        val own = listOf("Jazbaat", "Zoya", "kal")
        assertEquals("Jazbaat aur jazbaat", dictation.romanize("Jajbaat aur jajbat", listOf("hi_rom"), ownWords = own))
        assertEquals("zoya", dictation.romanize("joya", listOf("hi_rom"), ownWords = own))
        // Words of the list without a z, and other languages, are left alone.
        assertEquals("jal", dictation.romanize("jal", listOf("hi_rom"), ownWords = own))
        assertEquals("jajbaat", dictation.romanize("jajbaat", listOf("ne_rom"), ownWords = own))
        // The shipped list has the common ones without any list.
        assertEquals("Jazbaat zyada", dictation.romanize("Jajbaat jyada", listOf("hi_rom")))
    }
}
