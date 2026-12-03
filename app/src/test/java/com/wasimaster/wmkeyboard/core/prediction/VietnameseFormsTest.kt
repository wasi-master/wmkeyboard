package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The toned and marked forms of a Vietnamese syllable on the strip (#1593). */
class VietnameseFormsTest {

    private val words = listOf(
        "bằng" to 27_739, "bản" to 6_381, "bán" to 5_756, "bảng" to 4_760, "bạn" to 3_944,
        "bắn" to 3_583, "bang" to 2_172, "bàn" to 2_124, "ban" to 1_574, "băng" to 1_475,
        "bánh" to 1_157, "bẩn" to 122, "bận" to 82, "nước" to 9_000, "đường" to 5_500, "đuông" to 2,
    )

    private fun engine(first: Boolean) = SuggestionEngine(
        PackedTrie.EMPTY,
        BengaliPhoneticIndex(emptyList()),
        UserLexicon(null),
    ).apply {
        customDictionary = PackedTrie.of(words)
        primaryLanguageId = VietnameseForms.LANGUAGE
        toneFormsFirst = first
    }

    @Test
    fun aBareSyllableOffersItsForms() {
        val strip = engine(first = false).suggest("ban", null, limit = 16)
        for (form in listOf("bản", "bán", "bạn", "bắn", "ban", "bàn", "bẩn", "bận")) {
            assertTrue("$form missing from $strip", form in strip)
        }
        // Ranked with everything else: the commonest word still leads.
        assertEquals("bằng", strip.first())
    }

    @Test
    fun formsFirstPutsThemAheadOfLongerWords() {
        val strip = engine(first = true).suggest("ban", null, limit = 12)
        assertEquals(listOf("bản", "bán", "bạn", "bắn"), strip.take(4))
        assertTrue(strip.indexOf("bằng") > strip.indexOf("bận"))
        // A word of one letter keeps its completions in front.
        assertEquals("bằng", engine(first = true).suggest("b", null, limit = 3).first())
    }

    @Test
    fun aMarkAlreadyTypedStays() {
        val strip = engine(first = false).suggest("bân", null, limit = 8)
        assertTrue("$strip", "bận" in strip && "bẩn" in strip)
    }

    @Test
    fun aToneAlreadyTypedLeavesOnlyTheHatsAndHorns() {
        val source = FuzzyBeamSearch.WalkSource(PackedTrie.of(words).walkers().first(), 0.0, FuzzyBeamSearch.Tier.DICTIONARY)
        assertEquals(setOf("nước"), VietnameseForms.of("nuóc", listOf(source)).keys)
        assertEquals(setOf("đường"), VietnameseForms.of("duòng", listOf(source)).keys)
        assertEquals(setOf("đường", "đuông"), VietnameseForms.of("duong", listOf(source)).keys)
        assertTrue(VietnameseForms.of("bcd", listOf(source)).isEmpty())
    }

    @Test
    fun theShapeOfAVietnameseSyllable() {
        for (word in listOf("vau", "vài", "người", "nghiêng", "khuya", "quốc", "gì", "đường", "Hà Nội", "ạ")) {
            assertTrue(word, VietnameseForms.spellsVietnamese(word))
        }
        for (word in listOf("vault", "Vaughan", "Vauban", "Vaux", "email", "Facebook", "OK", "Texas", "")) {
            assertFalse(word, VietnameseForms.spellsVietnamese(word))
        }
    }

    @Test
    fun theListsForeignWordsFallBehindVietnameseOnes() {
        // #1685: the downloaded list holds the names its web text quotes, so
        // `va` completed to Vaughan and Vauban ahead of vài.
        val e = SuggestionEngine(PackedTrie.EMPTY, BengaliPhoneticIndex(emptyList()), UserLexicon(null)).apply {
            customDictionary = PackedTrie.of(listOf("vaughan" to 50_000, "vauban" to 40_000, "vài" to 2_000, "vào" to 1_500))
            primaryLanguageId = VietnameseForms.LANGUAGE
        }
        val strip = e.suggest("va", null, limit = 8)
        assertTrue("$strip", "vài" in strip && "vaughan" in strip)
        assertTrue("$strip", strip.indexOf("vài") < strip.indexOf("vaughan"))
        assertTrue("$strip", strip.indexOf("vào") < strip.indexOf("vauban"))
        // Typed out whole, it is what was typed.
        assertEquals("vaughan", e.suggest("vaughan", null, limit = 3).first())
    }

    @Test
    fun anotherLanguageIsLeftAlone() {
        val e = engine(first = true).apply { primaryLanguageId = "fr" }
        assertEquals("bằng", e.suggest("ban", null, limit = 8).first())
    }

    @Test
    fun regionalWordsRideTheDownloadedListOnly() {
        assertNull(RegionalWords.beside("vi", null))
        val list = PackedTrie.of(words + ("mô" to 901))
        val vi = requireNotNull(RegionalWords.beside("vi", list))
        for (word in listOf("nác", "nầy", "mầy", "tê", "rứa")) assertTrue(word, vi.contains(word))
        // The list's own higher count stands.
        assertEquals(901, vi.frequencyOf("mô"))
        assertFalse(requireNotNull(RegionalWords.beside("fr", list)).contains("rứa"))
    }
}
