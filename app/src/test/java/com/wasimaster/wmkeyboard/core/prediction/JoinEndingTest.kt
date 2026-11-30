package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * An ending left off before the space, joined back on (#679): `d`, `ed` and
 * `es` beside the lone `s` there already was.
 */
class JoinEndingTest {

    private fun engine(
        vararg more: Pair<String, Int>,
        lexicon: UserLexicon = UserLexicon(null),
    ): SuggestionEngine {
        val words = Trie().apply {
            insert("love", 6_547)
            insert("loved", 4_340)
            insert("loving", 2_000)
            insert("box", 4_063)
            insert("boxes", 2_396)
            insert("capital", 1_500)
            insert("capitals", 60)
            for ((word, count) in more) insert(word, count)
        }
        return SuggestionEngine(words, BengaliPhoneticIndex(emptyList()), lexicon).apply { primaryLanguageId = "en" }
    }

    @Test
    fun `d joins onto a verb that ends in e`() {
        assertEquals("loved", engine().joinCandidate("love", "d"))
        assertEquals("loved", engine().joinCandidate("Love", "d"))
    }

    @Test
    fun `d does not join into another word`() {
        val e = engine(
            "she" to 7_723, "shed" to 2_317, "see" to 7_290, "seed" to 1_799, "seeing" to 3_000,
            "fee" to 1_900, "feed" to 2_900, "feeing" to 100, "we" to 8_588, "wed" to 700, "wing" to 1_700,
            "name" to 5_962, "named" to 3_692,
        )
        for (word in listOf("she", "see", "fee", "we")) assertNull(word, e.joinCandidate(word, "d"))
        // Nothing here says *name* is a verb.
        assertNull(e.joinCandidate("name", "d"))
        // Any other lone letter still joins onto nothing.
        assertNull(e.joinCandidate("love", "r"))
    }

    /** Too rare for the general rule ([SuggestionEngine.joinCandidate] wants 50), so the ending's own decides. */
    @Test
    fun `ed joins only as the word's own ending`() {
        val e = engine(
            "walk" to 40, "walked" to 30, "walking" to 30,
            "car" to 40, "care" to 45, "cared" to 30, "caring" to 30, "carring" to 30,
            "bite" to 40, "bit" to 40, "bited" to 30, "biting" to 30,
            "begin" to 40, "begined" to 30, "beginning" to 30,
            "stop" to 40, "stoped" to 30, "stopping" to 30,
            "breath" to 40, "breathe" to 45, "breathed" to 30, "breathing" to 30,
        )
        assertEquals("walked", e.joinCandidate("walk", "ed"))
        for (word in listOf("car", "bit", "begin", "stop", "breath")) assertNull(word, e.joinCandidate(word, "ed"))
    }

    @Test
    fun `the name Ed wins over a rarer word`() {
        val words = arrayOf("rock" to 4_101, "rocked" to 482, "rocking" to 400)
        assertEquals("rocked", engine(*words, "ed" to 400).joinCandidate("rock", "ed"))
        assertNull(engine(*words, "ed" to 3_174).joinCandidate("rock", "ed"))
    }

    /** On a full list's scale the weighted count is too low for the general rule, so the ending's own decides. */
    @Test
    fun `es joins where English writes it`() {
        val e = engine(
            "the" to 28_787_591, "es" to 5_269, "watch" to 150_000, "watches" to 6_000,
            "hat" to 40_000, "hate" to 300_000, "hates" to 25_000, "hos" to 50, "hose" to 4_000, "hoses" to 900,
            "cloth" to 5_000, "clothes" to 90_000, "eggs" to 30_000, "eggses" to 200,
        )
        assertEquals("watches", e.joinCandidate("watch", "es"))
        for (word in listOf("hat", "hos", "cloth", "eggs")) assertNull(word, e.joinCandidate(word, "es"))
    }

    @Test
    fun `a full list's stray counts prove nothing`() {
        val e = engine(
            "the" to 28_787_591, "want" to 200_000, "wanted" to 40_000, "wanting" to 2_000, "wante" to 20,
            "cree" to 900, "creed" to 5_000, "creeing" to 2,
            "ed" to 26_011, "boss" to 100_000, "bosses" to 20,
        )
        assertEquals("wanted", e.joinCandidate("want", "ed"))
        assertNull(e.joinCandidate("cree", "d"))
        assertNull(e.joinCandidate("boss", "es"))
    }

    @Test
    fun `only where English is the one language`() {
        for (other in listOf("es", "de", "fr", "it", "ca")) {
            val e = engine().apply {
                secondaryDictionaries = listOf(SecondaryDictionary(other, PackedTrie.EMPTY))
            }
            assertNull(other, e.joinCandidate("love", "d"))
            // The lone s is as it was.
            assertEquals("capitals", e.joinCandidate("capital", "s"))
        }
        assertNull(engine().apply { primaryLanguageId = "es" }.joinCandidate("love", "d"))
        assertNull(engine().apply { phoneticSecondaries = listOf("mr") }.joinCandidate("love", "d"))
    }

    @Test
    fun `a capital, a word the user added and a blocked word are left alone`() {
        assertNull(engine().joinCandidate("love", "D"))
        assertNull(engine(lexicon = UserLexicon(null).apply { addWord("d") }).joinCandidate("love", "d"))
        assertNull(engine().apply { blacklist = setOf("loved") }.joinCandidate("love", "d"))
    }

    /** A slip typed now and then is learned like any word, and must not take the chip away (#1107). */
    @Test
    fun `an ending learned from typing still joins`() {
        val lexicon = UserLexicon(null).apply { learnWord("d", count = 5) }
        assertEquals("loved", engine(lexicon = lexicon).joinCandidate("love", "d"))
    }
}
