package com.wasimaster.wmkeyboard.core.voice.speech

import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KokoroPhonemesTest {

    private fun read(language: KokoroVoices.Language, text: String, locale: Locale = Locale.ROOT): String {
        val table = File("src/main/assets/speech/${language.table}").readText()
        return KokoroPhonemes(language, KokoroPhonemes.parse(table)).phonemes(text, locale)
    }

    @Test
    fun spanish() {
        val es = KokoroVoices.Language.ES
        assertEquals(
            "ˈola, kˈomo estˈas? ˈoɪ ˈaθe ˈun dˈia estupˈɛndo i kjˈeɾo ˈiɾ a la plˈaʝa kon mis amˈiɣos.",
            read(es, "Hola, ¿cómo estás? Hoy hace un día estupendo y quiero ir a la playa con mis amigos."),
        )
        // Spain's z, and Latin America's.
        assertTrue('θ' in read(es, "Zaragoza", Locale("es", "ES")))
        assertEquals(read(es, "Zaragoza").replace('θ', 's'), read(es, "Zaragoza", Locale("es", "MX")))
    }

    @Test
    fun french() {
        val fr = KokoroVoices.Language.FR
        assertEquals("lez ɑ̃fˈɑ̃", read(fr, "Les enfants"))
        assertEquals("oʒuʁdyˈi", read(fr, "aujourd’hui"))
        // The h of "héros" keeps the s silent.
        assertTrue(read(fr, "les héros").startsWith("le "))
    }

    @Test
    fun italianAndPortuguese() {
        assertEquals("dovˈɛ la staʦiˈone?", read(KokoroVoices.Language.IT, "Dov'è la stazione?"))
        assertEquals("az dˈɛz i trˈiŋtæ", read(KokoroVoices.Language.PT_BR, "às 10:30"))
    }

    @Test
    fun wordsReachTheLexiconOnePhonemeAtATime() {
        val keys = KokoroPhonemes.LEXICON.trimEnd().lines().associate { it.substringAfter(' ') to it.substringBefore(' ') }
        assertEquals(KokoroPhonemes.LEXICON.trimEnd().lines().size, keys.values.toSet().size)
        assertEquals("${keys["ˈ"]}-${keys["o"]}-${keys["l"]}-${keys["a"]}, ${keys["i"]}", KokoroPhonemes.spell("ˈola, i"))
    }

    @Test
    fun everySoundInTheTablesIsInTheLexicon() {
        val known = KokoroPhonemes.LEXICON.lines().mapTo(HashSet()) { it.substringAfter(' ') }
        for (language in KokoroVoices.Language.entries) {
            val file = language.table ?: continue
            for (line in File("src/main/assets/speech/$file").readLines()) {
                if (line.startsWith("#")) continue
                assertTrue(line, line.substringAfter('\t').all { it.toString() in known })
            }
        }
    }

    @Test
    fun numbers() {
        fun say(n: Long, language: KokoroVoices.Language) = KokoroNumbers.cardinal(n, language)
        assertEquals("treinta y cinco", say(35, KokoroVoices.Language.ES))
        assertEquals("veintiún mil ciento uno", say(21_101, KokoroVoices.Language.ES))
        assertEquals("ventotto", say(28, KokoroVoices.Language.IT))
        assertEquals("duemila ventisei", say(2026, KokoroVoices.Language.IT))
        assertEquals("mil quatrocentos e doze", say(1412, KokoroVoices.Language.PT_BR))
        assertEquals("soixante et onze", say(71, KokoroVoices.Language.FR))
        assertEquals("quatre-vingts", say(80, KokoroVoices.Language.FR))
        assertEquals("quatre-vingt-dix-neuf", say(99, KokoroVoices.Language.FR))
        assertEquals("deux cent mille", say(200_000, KokoroVoices.Language.FR))
    }

    @Test
    fun pricesAndDecimals() {
        fun words(text: String, language: KokoroVoices.Language) =
            KokoroNumbers.normalize(text, language).trim().replace(Regex(" +"), " ")
        assertEquals("mil ciento treinta y cuatro euros", words("1.134 €", KokoroVoices.Language.ES))
        assertEquals("tres coma cinco por ciento", words("3,5%", KokoroVoices.Language.ES))
        assertEquals("mil reais", words("R$ 1.000", KokoroVoices.Language.PT_BR))
        assertEquals("première", words("1re", KokoroVoices.Language.FR))
        assertEquals("dix heures trente", words("10:30", KokoroVoices.Language.FR))
        assertEquals("tercero", words("3º", KokoroVoices.Language.ES))
    }

    @Test
    fun portugalKeepsItsOwnVoice() {
        assertNull(KokoroVoices.languageFor(Locale("pt", "PT")))
        assertEquals(KokoroVoices.Language.PT_BR, KokoroVoices.languageFor(Locale("pt", "BR")))
        assertEquals(KokoroVoices.Language.ES, KokoroVoices.languageFor(Locale("es", "MX")))
    }

    @Test
    fun everyLanguageHasItsVoices() {
        for (language in KokoroVoices.Language.entries) {
            val name = KokoroVoices.DEFAULTS.getValue(language)
            assertTrue(name, KokoroVoices.SPEAKERS.any { it.name == name && it.language == language })
        }
    }
}
