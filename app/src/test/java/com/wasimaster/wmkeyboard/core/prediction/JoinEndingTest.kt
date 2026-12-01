package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * An ending left off before the space, joined back on (#679): `d`, `ed`,
 * `es`, `ing` and `ly` beside the lone `s` there already was.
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

    /** Too rare for the general rule, as above. */
    @Test
    fun `ing joins spelled the way English spells it`() {
        val e = engine(
            "run" to 45, "running" to 40,
            "hope" to 45, "hoped" to 40, "hoping" to 40,
            "stop" to 45, "stopped" to 40, "stopping" to 40,
            "begin" to 45, "beginning" to 40, "begining" to 2,
            "visit" to 45, "visited" to 40, "visiting" to 40, "visitting" to 2,
            "quit" to 45, "quitting" to 40,
            "die" to 45, "died" to 40, "dying" to 40,
            "try" to 45, "tried" to 40, "trying" to 40,
            "see" to 45, "seeing" to 40,
            "agree" to 45, "agreed" to 40, "agreeing" to 40,
        )
        val forms = listOf(
            "love" to "loving", "run" to "running", "hope" to "hoping", "stop" to "stopping",
            "begin" to "beginning", "visit" to "visiting", "quit" to "quitting", "die" to "dying",
            "try" to "trying", "see" to "seeing", "agree" to "agreeing",
        )
        for ((stem, form) in forms) assertEquals(form, e.joinCandidate(stem, "ing"))
        // No verb, and a typed capital is the bank.
        assertNull(e.joinCandidate("capital", "ing"))
        assertNull(e.joinCandidate("love", "ING"))
    }

    @Test
    fun `ing does not join into another word's form`() {
        val e = engine(
            "hop" to 45, "hopped" to 40, "hopping" to 40, "hoping" to 45,
            "bath" to 45, "bathed" to 40, "bathing" to 40, "bathe" to 40,
            "but" to 45, "butt" to 40, "butted" to 40, "butting" to 40,
            "caste" to 20, "casted" to 20, "cast" to 45, "casting" to 40,
            "tripp" to 10, "trip" to 45, "tripped" to 40, "tripping" to 40,
            "carrie" to 20, "carried" to 40, "carry" to 45, "carrying" to 40,
            "the" to 45, "thing" to 45, "morn" to 20, "morning" to 45, "her" to 45, "herring" to 20,
        )
        for (word in listOf("hop", "bath", "but", "caste", "tripp", "carrie", "the", "morn", "her")) {
            assertNull(word, e.joinCandidate(word, "ing"))
        }
    }

    @Test
    fun `ly joins spelled the way English spells it`() {
        val forms = listOf(
            "regular" to "regularly", "happy" to "happily", "nice" to "nicely", "possible" to "possibly",
            "gentle" to "gently", "basic" to "basically", "public" to "publicly", "true" to "truly",
            "full" to "fully", "shy" to "shyly", "usual" to "usually", "sad" to "sadly",
        )
        val words = forms.flatMap { (stem, form) -> listOf(stem to 45, form to 40) }
        val e = engine(*words.toTypedArray(), "publically" to 2, "shily" to 2)
        for ((stem, form) in forms) assertEquals(form, e.joinCandidate(stem, "ly"))
        assertNull(e.joinCandidate("sad", "Ly"))
    }

    @Test
    fun `ly does not join into a word it did not make`() {
        val e = engine(
            "ear" to 45, "early" to 45, "app" to 45, "apple" to 45, "apply" to 40, "comp" to 10, "comply" to 40,
            "rep" to 45, "reply" to 40, "assemble" to 40, "assembly" to 40, "supple" to 20, "supply" to 40,
            "bull" to 45, "bully" to 40, "shel" to 5, "shell" to 45, "shelly" to 40,
            "medic" to 30, "medical" to 45, "medically" to 30,
            // "Good night, love you."
            "night" to 45, "nightly" to 40,
        )
        for (word in listOf("ear", "app", "apple", "comp", "rep", "assemble", "supple", "bull", "shel", "medic", "night")) {
            assertNull(word, e.joinCandidate(word, "ly"))
        }
        assertEquals("medically", e.joinCandidate("medical", "ly"))
    }

    @Test
    fun `ing and ly on their own win over a rarer word`() {
        val e = engine(
            "the" to 28_787_591, "ing" to 1_834, "ly" to 760,
            "yodel" to 900, "yodeled" to 300, "yodeling" to 500,
            "want" to 200_000, "wanted" to 40_000, "wanting" to 2_000,
            "regular" to 21_961, "regularly" to 3_674, "meek" to 900, "meekly" to 200,
        )
        assertEquals("wanting", e.joinCandidate("want", "ing"))
        assertEquals("regularly", e.joinCandidate("regular", "ly"))
        assertNull(e.joinCandidate("yodel", "ing"))
        assertNull(e.joinCandidate("meek", "ly"))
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
            assertNull(other, e.joinCandidate("love", "ing"))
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
        // The word the chip would show, not the two pieces side by side.
        assertNull(engine().apply { blacklist = setOf("loving") }.joinCandidate("love", "ing"))
    }

    /** Letters after the caret, as opposed to ones typed after a space: `regu⌶ly`. */
    @Test
    fun `an ending already there finishes a picked word`() {
        val e = engine(
            "regular" to 3_009, "regularly" to 1_268, "in" to 8_669, "to" to 9_493, "into" to 7_000,
            "the" to 9_771, "therapist" to 2_100, "a" to 9_331, "bout" to 2_202, "about" to 8_500, "help" to 7_000,
            "helpless" to 1_500,
        )
        assertTrue(e.finishesWord("regular", "ly"))
        assertTrue(e.finishesWord("Regular", "LY"))
        assertTrue(e.finishesWord("love", "d"))
        for ((pick, rest) in listOf("in" to "to", "the" to "rapist", "a" to "bout", "help" to "less", "box" to "ly")) {
            assertFalse("$pick$rest", e.finishesWord(pick, rest))
        }
        assertFalse(e.finishesWord("as regular", "ly"))
        assertFalse(e.apply { blacklist = setOf("regularly") }.finishesWord("regular", "ly"))
        // Only where English is the one language, and only an ending that is no word of the user's.
        assertFalse(engine("regularly" to 1_268).apply { primaryLanguageId = "de" }.finishesWord("regular", "ly"))
        val taught = engine("regularly" to 1_268, lexicon = UserLexicon(null).apply { addWord("ly") })
        assertFalse(taught.finishesWord("regular", "ly"))
        // A full list's stray count next to a very common word is no word.
        assertFalse(engine("that" to 10_203_742, "thats" to 900).finishesWord("that", "s"))
        // A word the user added is one.
        val added = UserLexicon(null).apply { addWord("boxly") }
        assertTrue(engine(lexicon = added).finishesWord("box", "ly"))
    }

    /** A slip typed now and then is learned like any word, and must not take the chip away (#1107). */
    @Test
    fun `an ending learned from typing still joins`() {
        val lexicon = UserLexicon(null).apply { learnWord("d", count = 5) }
        assertEquals("loved", engine(lexicon = lexicon).joinCandidate("love", "d"))
    }
}
