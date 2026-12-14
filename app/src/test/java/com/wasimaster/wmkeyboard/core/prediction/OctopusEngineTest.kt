package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The octopus (discussion #102) end to end through the engine: which words come
 * back for a buffer, and which key each is hung off.
 *
 * [OctopusAssignmentTest] pins the assignment on candidates handed to it; this
 * pins that the engine actually produces those candidates, sparse and dense,
 * which is the half a pure test cannot see.
 */
class OctopusEngineTest {

    /** Every letter its own key, which is every Latin board. */
    private val everyLetter: (Int) -> Int = { it }

    private fun engine(): SuggestionEngine {
        val dictionary = Trie().apply {
            insert("hello", 100)
            insert("help", 90)
            insert("held", 80)
            insert("hellish", 10)
            insert("heavy", 70)
            insert("her", 60)
            insert("world", 50)
            insert("wonder", 40)
        }
        return SuggestionEngine(dictionary, BengaliPhoneticIndex(emptyList()), UserLexicon(null))
    }

    private fun words(
        typed: String,
        limit: Int = 4,
        dense: Boolean = false,
        kinds: Set<OctopusKind> = OctopusKind.entries.toSet(),
        pool: List<String> = emptyList(),
        engine: SuggestionEngine = engine(),
    ) = engine.octopusWords(
        composing = typed,
        previousWord = null,
        limit = limit,
        kinds = kinds,
        dense = dense,
        pool = pool,
        keyOf = everyLetter,
    )

    /** What the strip would show for this buffer, which is the octopus's pool. */
    private fun strip(engine: SuggestionEngine, typed: String) =
        engine.suggest(typed, previousWord = null)

    @Test
    fun `completions hang off the letters that reach them`() {
        val e = engine()
        val floated = words("hel", pool = strip(e, "hel"), engine = e)
            .associate { it.keyCodePoint.toChar() to it.word }
        assertEquals("hello", floated['l'])
        assertEquals("help", floated['p'])
        assertEquals("held", floated['d'])
    }

    @Test
    fun `the drawn head is what has already been typed`() {
        val e = engine()
        val hello = words("hel", pool = strip(e, "hel"), engine = e).single { it.word == "hello" }
        assertEquals(3, hello.typedChars)
        assertEquals(OctopusKind.COMPLETION, hello.kind)
    }

    @Test
    fun `a board with several letters to a key floats its completions`() {
        // #1572: the buffer is the anchors `h`, `d`, `j` of hel on a compact
        // grid, which start no word, so every word counted as a correction.
        val e = engine()
        val keys = KeySets.of(listOf("gh", "de", "kl"))!!
        val anchor = mapOf('p' to 'o', 'l' to 'k', 'e' to 'd', 'h' to 'g')
        val floated = e.octopusWords(
            composing = "gdk",
            previousWord = null,
            keys = keys,
            kinds = setOf(OctopusKind.COMPLETION),
            // The words the keys spell whole lead the strip and have no next key.
            pool = listOf("gel", "hdk", "gek", "hel", "gel", "hek", "del", "ghl", "gdl", "hello", "help"),
            keyOf = { code -> (anchor[code.toChar()] ?: code.toChar()).code },
        )
        assertEquals(setOf("hello", "help"), floated.map { it.word }.toSet())
        assertTrue(floated.all { it.kind == OctopusKind.COMPLETION && it.typedChars == 3 })
        assertEquals('o'.code, floated.single { it.word == "help" }.keyCodePoint)
    }

    @Test
    fun `dense reaches every key the prefix can be carried on with`() {
        // Sparse is a few good words; dense is "fill the board". After "he"
        // this dictionary can be carried on with l, a or r, and dense finds all
        // three where a sparse board of two shows two.
        val e = engine()
        val pool = strip(e, "he")
        val sparse = words("he", limit = 2, pool = pool, engine = e).map { it.keyCodePoint }.toSet()
        val dense = words("he", limit = 26, dense = true, pool = pool, engine = e)
            .map { it.keyCodePoint }.toSet()
        assertEquals(2, sparse.size)
        assertEquals(setOf('l'.code, 'a'.code, 'r'.code), dense)
        assertTrue("and it keeps everything sparse found", dense.containsAll(sparse))
    }

    @Test
    fun `dense still gives one word per key`() {
        val floated = words("he", limit = 26, dense = true)
        assertEquals(floated.map { it.keyCodePoint }.distinct().size, floated.size)
        assertEquals(floated.map { it.word.lowercase() }.distinct().size, floated.size)
    }

    @Test
    fun `a single letter floats nothing`() {
        // After one letter the completions are the unigram list and every key
        // would light up with a word that says nothing about what is meant.
        assertTrue(words("h").isEmpty())
    }

    @Test
    fun `an empty buffer with no previous word floats nothing`() {
        assertTrue(words("").isEmpty())
    }

    @Test
    fun `turning completions off leaves the keys bare`() {
        assertTrue(words("hel", kinds = setOf(OctopusKind.NEXT_WORD)).isEmpty())
    }

    @Test
    fun `the density limit is honoured`() {
        assertTrue(words("hel", limit = 2).size <= 2)
    }

    @Test
    fun `the keys say what the strip says`() {
        // The bug this pins: the octopus used to rank off the raw fuzzy walk,
        // which is only the engine's first half — no context boosts, no
        // personal ranks, no contacts, no rerank. The board then disagreed with
        // the strip beside it, and the strip was the one that was right.
        val e = engine()
        val pool = strip(e, "hel")
        val floated = words("hel", limit = 26, pool = pool, engine = e).map { it.word }
        // Every strip word reaches a key, except where two of them want the
        // same one: "hello" and "hellish" both carry on with an l, and a key
        // can only say one word. The strip's order decides which.
        assertEquals(listOf("hello", "help", "held", "her", "hellish"), pool)
        assertTrue(floated.containsAll(listOf("hello", "help", "held", "her")))
        assertFalse(
            "hellish wants the l that hello is already on",
            floated.contains("hellish"),
        )
    }

    @Test
    fun `a strip word keeps its key against anything the walk finds`() {
        val e = engine()
        // "hellish" is what the walk would put on the l; the strip's own answer
        // for that key is "hello", and the strip wins.
        val floated = words("hel", limit = 26, pool = listOf("hello"), engine = e)
        assertEquals("hello", floated.single { it.keyCodePoint == 'l'.code }.word)
    }

    @Test
    fun `nothing floats that the ranking did not choose`() {
        // The board goes quiet rather than inventing words for the free keys.
        // Filling them from the raw trie walk is what made this feel useless:
        // beside "help" and "held" it hung "helen" and "helmet", words the
        // ranking had already decided against. The density is a cap, never a
        // quota — a pool of one word floats one word, however many keys are
        // free.
        val e = engine()
        val floated = words("hel", limit = 26, pool = listOf("hello"), engine = e)
        assertEquals(listOf("hello"), floated.map { it.word })
    }

    @Test
    fun `a deeper pool is what fills more keys`() {
        // And the way to fill them is more of the same ranked list, not a
        // different worse one.
        val e = engine()
        val shallow = words("hel", limit = 26, pool = strip(e, "hel").take(1), engine = e)
        val deep = words("hel", limit = 26, pool = strip(e, "hel"), engine = e)
        assertTrue(deep.size > shallow.size)
        assertTrue(deep.map { it.word }.containsAll(shallow.map { it.word }))
    }

    @Test
    fun `a word past the ninth place still reaches its key`() {
        // The first nine all carry on with the same letter, so one of them
        // floats; the tenth has a key of its own and nothing else wants it.
        val pool = listOf(
            "hello", "hells", "helluva", "hellish", "hellion", "helling", "helled", "hellbent", "hellcat",
            "help",
        )
        val floated = words("hel", limit = 6, pool = pool).associate { it.keyCodePoint.toChar() to it.word }
        assertEquals(mapOf('l' to "hello", 'p' to "help"), floated)
    }

    @Test
    fun `a next word past the ninth place still reaches its key`() {
        val pool = List(9) { "the" + "abcdefghi"[it] } + "world"
        val floated = words("", limit = 6, pool = pool).map { it.word }
        assertEquals(listOf("thea", "world"), floated)
    }

    @Test
    fun `a correction deep in the list does not float`() {
        // A completion is a completion however far down it sits. A correction
        // that far down is the engine's next-best guess at what was meant, and
        // it reads as noise beside real completions — this is where "cop"
        // floated next to four good completions of "comp".
        val e = engine()
        val pool = List(6) { "hello" } .toMutableList()
        pool[5] = "world" // a correction of "hel", sixth in the list
        val floated = words("hel", limit = 26, pool = pool, engine = e)
        assertFalse("world", floated.any { it.word == "world" })
        val head = words("hel", limit = 26, pool = listOf("world"), engine = e)
        assertTrue("but the same word at the head does", head.any { it.word == "world" })
    }

    @Test
    fun `the word floated is the word that would be committed`() {
        // Cased the way the strip cases it, so the two-tone split lands on the
        // right glyph and the flick writes what the eye read.
        val floated = words("Hel", pool = listOf("hello")).single { it.word.lowercase() == "hello" }
        assertEquals("Hello", floated.word)
        assertEquals(3, floated.typedChars)
    }
}
