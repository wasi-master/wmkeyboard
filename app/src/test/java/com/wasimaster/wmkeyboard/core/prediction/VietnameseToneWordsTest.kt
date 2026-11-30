package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Vietnamese words whose tone can be written in two places: a list or a
 * personal dictionary in one style has to serve somebody typing the other,
 * and what is offered has to be in theirs.
 */
class VietnameseToneWordsTest {

    private val words = listOf(
        "hòa" to 3_490, "hoà" to 101, "thủy" to 697, "khoẻ" to 73, "hoa" to 2_600, "hoàn" to 4_000,
        "lũy" to 367, "luý" to 1, "bình" to 9_000, "quý" to 900, "tòa" to 2_230,
    )

    private fun engine(old: Boolean?, lexicon: UserLexicon = UserLexicon(null)) = SuggestionEngine(
        PackedTrie.EMPTY,
        BengaliPhoneticIndex(emptyList()),
        lexicon,
    ).apply {
        customDictionary = VietnameseToneWords.beside(VietnameseForms.LANGUAGE, PackedTrie.of(words))
        primaryLanguageId = VietnameseForms.LANGUAGE
        englishSources = false
        oldToneStyle = old
    }

    @Test
    fun `a list holds both spellings at the larger count`() {
        val list = VietnameseToneWords.beside("vi", PackedTrie.of(words))
        assertEquals(3_490, list.frequencyOf("hoà"))
        assertEquals(3_490, list.frequencyOf("hòa"))
        assertEquals(697, list.frequencyOf("thuỷ"))
        assertEquals(73, list.frequencyOf("khỏe"))
        // Written one way only, and never made up.
        assertEquals(0, list.frequencyOf("hòan"))
        assertEquals(0, list.frequencyOf("qúy"))
        assertEquals(0, list.frequencyOf("thúy"))
    }

    @Test
    fun `other languages and lists with nothing to add stay as they are`() {
        val list = PackedTrie.of(words)
        assertSame(list, VietnameseToneWords.beside("gl", list))
        val plain = PackedTrie.of(listOf("ban" to 5))
        assertSame(plain, VietnameseToneWords.beside("vi", plain))
        assertSame(PackedTrie.EMPTY, VietnameseToneWords.beside("vi", PackedTrie.EMPTY))
    }

    @Test
    fun `a word is known in the style its list does not use`() {
        for (old in listOf(false, true)) {
            val engine = engine(old)
            for (word in listOf("thủy", "thuỷ", "khoẻ", "khỏe", "Thuỷ")) assertTrue(word, engine.isKnownWord(word))
            assertFalse(engine.isKnownWord("thúy"))
        }
    }

    @Test
    fun `suggestions come once, in the chosen style`() {
        for ((old, shown, hidden) in listOf(
            Triple(false, listOf("hoà", "thuỷ", "khoẻ"), listOf("hòa", "thủy", "khỏe")),
            Triple(true, listOf("hòa", "thủy", "khỏe"), listOf("hoà", "thuỷ", "khoẻ")),
        )) {
            val engine = engine(old)
            for ((i, typed) in listOf("ho", "thu", "kho").withIndex()) {
                val strip = engine.suggest(typed, null, limit = 12)
                assertEquals("${shown[i]} for $typed in $strip", 1, strip.count { it == shown[i] })
                assertFalse("${hidden[i]} for $typed in $strip", hidden[i] in strip)
            }
            // The unmarked word's forms as well.
            val forms = engine.suggest("hoa", null, limit = 12)
            assertEquals("$forms", 1, forms.count { it == shown[0] })
            assertFalse("$forms", hidden[0] in forms)
        }
    }

    @Test
    fun `a word typed in the other style is not respelled`() {
        // Gone back into, or pasted: its own spelling leads its own strip.
        val strip = engine(old = false).suggest("hòa", null, limit = 8)
        assertEquals("$strip", "hòa", strip.first())
        assertFalse("$strip", "hoà" in strip)
        assertNull(engine(old = false).decideCorrection("hòa").apply)
        assertNull(engine(old = true).decideCorrection("hoà").apply)
    }

    @Test
    fun `the two spellings do not stand in each other's way`() {
        // `luy` is lũy far more often than anything else, however it is written.
        assertEquals("luỹ", engine(old = false).decideCorrection("luy").apply)
        assertEquals("lũy", engine(old = true).decideCorrection("luy").apply)
        assertEquals("Lũy", engine(old = true).decideCorrection("Luy").apply)
    }

    @Test
    fun `left alone, or on another language, words stay as listed`() {
        val unset = engine(old = null).suggest("hòa", null, limit = 8)
        assertEquals("hòa", unset.first())
        val galician = engine(old = false).apply { primaryLanguageId = "gl" }
        assertTrue("hòa" in galician.suggest("hòa", null, limit = 8))
    }

    @Test
    fun `a personal word is found and offered in the other style`() {
        val lexicon = UserLexicon(null).apply { addWord("Choé", caseEvidence = true) }
        val engine = engine(old = true, lexicon = lexicon)
        assertTrue(engine.isKnownWord("chóe"))
        assertTrue("${engine.suggest("chó", null)}", "Chóe" in engine.suggest("chó", null))
        assertFalse("Choé" in engine.suggest("cho", null, limit = 12))
        assertTrue("Choé" in engine(old = false, lexicon = lexicon).suggest("cho", null, limit = 12))
    }

    @Test
    fun `a word blocked in one style is blocked in both`() {
        for (blocked in listOf("hoà", "hòa")) {
            val engine = engine(old = false).apply { blacklist = setOf(blocked) }
            val strip = engine.suggest("ho", null, limit = 12)
            assertFalse("$strip", "hoà" in strip || "hòa" in strip)
        }
    }

    @Test
    fun `pairs learned in one style count in the other`() {
        val lexicon = UserLexicon(null).apply {
            repeat(3) { learnBigram("hòa", "bình") }
            repeat(3) { learnBigram("bình", "tòa") }
        }
        val engine = engine(old = false, lexicon = lexicon)
        assertTrue("bình" in engine.suggest("", "hoà"))
        val after = engine.suggest("", "bình")
        assertTrue("$after", "toà" in after && "tòa" !in after)
    }
}
