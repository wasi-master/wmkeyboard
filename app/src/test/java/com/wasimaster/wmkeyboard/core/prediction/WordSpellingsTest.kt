package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.transliteration.BengaliPhoneticIndex
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Several capitalisations of one word, told apart by the word before (#1823). */
class WordSpellingsTest {

    @get:Rule
    val dir = TemporaryFolder()

    private fun WordSpellings.write(previous: String?, word: String, times: Int = 1) = repeat(times) { note(previous, word) }

    @Test
    fun `the word before decides once it has been written that way twice`() {
        val store = WordSpellings(null)
        store.write("WM", "Keyboard")
        assertNull(store.after("WM", "keyboard"))
        store.write("WM", "Keyboard")
        assertEquals("Keyboard", store.after("WM", "keyboard"))
        assertEquals("Keyboard", store.after("wm", "keyboard"))
        assertNull(store.after("my", "keyboard"))
        store.write("my", "keyboard", times = 2)
        assertEquals("keyboard", store.after("my", "Keyboard"))
    }

    @Test
    fun `a tie decides nothing, and a changed habit is followed`() {
        val store = WordSpellings(null)
        store.write("WM", "Keyboard", times = 2)
        store.write("WM", "keyboard", times = 2)
        assertNull(store.after("WM", "keyboard"))
        store.write("WM", "Keyboard", times = 20)
        assertEquals("Keyboard", store.after("WM", "keyboard"))
        store.write("WM", "keyboard", times = 5)
        assertEquals("keyboard", store.after("WM", "keyboard"))
    }

    @Test
    fun `the other spelling is offered beside the one shown`() {
        val store = WordSpellings(null)
        store.write("WM", "Keyboard")
        // Written after this word before, if only once.
        assertEquals("Keyboard", store.other("WM", "keyboard"))
        // Elsewhere only once it is more than a slip.
        assertNull(store.other("my", "keyboard"))
        store.write("WM", "Keyboard")
        assertEquals("Keyboard", store.other("my", "keyboard"))
        store.write("my", "keyboard", times = 9)
        assertNull(store.other("a", "keyboard"))
        assertEquals("keyboard", store.other("WM", "Keyboard"))
    }

    @Test
    fun `sentence starts and words nobody capitalises are not kept`() {
        val store = WordSpellings(null)
        assertFalse(store.note(null, "Keyboard"))
        assertFalse(store.note(WordContext.SENTENCE_START, "Keyboard"))
        assertFalse(store.note("my", "keyboard"))
        assertFalse(store.holds("keyboard"))
    }

    @Test
    fun `it is read back from its file, and a word can be forgotten`() {
        val file = File(dir.root, "word_spellings.tsv")
        WordSpellings(file).apply {
            write("WM", "Keyboard", times = 3)
            write("my", "keyboard", times = 2)
            save()
        }
        val store = WordSpellings(file)
        assertEquals("Keyboard", store.after("WM", "keyboard"))
        assertEquals("keyboard", store.after("my", "keyboard"))
        assertTrue(store.holds("Keyboard"))
        assertTrue(store.forget("KEYBOARD"))
        assertNull(store.after("WM", "keyboard"))
        store.reload()
        assertEquals("Keyboard", store.after("WM", "keyboard"))
        assertFalse(store.retain { it == "keyboard" })
        assertTrue(store.retain { false })
        assertFalse(store.holds("Keyboard"))
    }

    @Test
    fun `a save with nothing new leaves the file alone`() {
        val file = File(dir.root, "word_spellings.tsv")
        val store = WordSpellings(file)
        store.save()
        assertFalse(file.exists())
        store.write("WM", "Keyboard")
        store.save()
        assertTrue(file.exists())
        // Gone behind its back: only a change is worth writing it again for.
        file.delete()
        store.save()
        assertFalse(file.exists())
        // Nothing that was not kept counts as one.
        store.note("my", "table")
        store.forget("table")
        store.save()
        assertFalse(file.exists())
        store.forget("keyboard")
        store.save()
        assertTrue(file.exists())
    }

    @Test
    fun `what it read back again is not a change`() {
        val file = File(dir.root, "word_spellings.tsv")
        val store = WordSpellings(file)
        store.write("WM", "Keyboard", times = 2)
        store.reload()
        assertNull(store.after("WM", "keyboard"))
        store.save()
        assertFalse(file.exists())
    }

    @Test
    fun `the words before that are longest unseen go first, and a round trip changes nothing`() {
        val file = File(dir.root, "word_spellings.tsv")
        val store = WordSpellings(file)
        for (i in 1..23) store.write("w$i", "Keyboard")
        // Seen again, so it is the newest and the ones after it go before it.
        store.write("w1", "Keyboard", times = 2)
        for (i in 24..26) store.write("w$i", "Keyboard")
        store.write("w9", "keyboard")
        store.save()
        val written = file.readText()
        val kept = ((4..23) + 1 + (24..26)).joinToString("") { "\tw$it\t${if (it == 1) 3 else 1}" }
        assertEquals("Keyboard\t28$kept\nkeyboard\t1\tw9\t1\n", written)

        val again = WordSpellings(file)
        assertEquals("Keyboard", again.after("w1", "keyboard"))
        assertNull(again.after("w4", "keyboard"))
        // A change elsewhere, so the file is written, and the first line with it.
        again.write("my", "Table")
        again.save()
        assertEquals(written + "Table\t1\tmy\t1\n", file.readText())
    }

    @Test
    fun `a line longer than the store writes is still read whole`() {
        val file = File(dir.root, "word_spellings.tsv")
        val line = "Keyboard\t200" + (1..60).joinToString("") { "\tw$it\t2" }
        file.writeText("$line\n")
        val store = WordSpellings(file)
        for (i in 1..60) assertEquals("Keyboard", store.after("w$i", "keyboard"))
        store.write("my", "Table")
        store.save()
        assertEquals("$line\nTable\t1\tmy\t1\n", file.readText())
    }

    private fun engine(lexicon: UserLexicon = UserLexicon(null)) = SuggestionEngine(
        PackedTrie.of(listOf("keyboard" to 100, "the" to 100)),
        BengaliPhoneticIndex(emptyList()),
        lexicon,
    ).apply {
        wordSpellings = WordSpellings(null).apply {
            write("WM", "Keyboard", times = 2)
            write("my", "keyboard", times = 2)
        }
    }

    @Test
    fun `the strip leads with the spelling that fits and offers the other`() {
        val engine = engine()
        assertEquals(listOf("Keyboard", "keyboard"), engine.suggest("keyb", "WM").take(2))
        assertEquals(listOf("keyboard", "Keyboard"), engine.suggest("keyb", "my").take(2))
        assertEquals(listOf("keyboard", "Keyboard"), engine.suggest("keyb", "a").take(2))
    }

    @Test
    fun `a capital typed in the word leaves one spelling`() {
        val words = engine().suggest("Keyb", "my")
        assertEquals("Keyboard", words.first())
        assertFalse("keyboard" in words)
    }

    @Test
    fun `a pinned spelling and an app without automatic capitals have only their own`() {
        val lexicon = UserLexicon(null)
        lexicon.addWord("keyboard", caseEvidence = true, pinCase = true)
        assertFalse("Keyboard" in engine(lexicon).suggest("keyb", "WM"))
        val plain = engine().apply { automaticCapitals = false }
        assertFalse("Keyboard" in plain.suggest("keyb", "WM"))
    }

    @Test
    fun `a word written in caps lock is never its spelling (Telegram 17387)`() {
        val engine = engine().apply {
            wordSpellings = WordSpellings(null).apply {
                write("eles", "KEYBOARD", times = 3)
                write("my", "keyboard", times = 1)
            }
        }
        assertEquals("keyboard", engine.spellingAfter("eles", "keyboard"))
        assertFalse("KEYBOARD" in engine.suggest("keyb", "eles"))
        assertFalse(engine.writesAs("KEYBOARD"))
        assertTrue(engine.shoutsEverydayWord("KEYBOARD"))
        assertFalse(engine.shoutsEverydayWord("Keyboard"))
    }
}
