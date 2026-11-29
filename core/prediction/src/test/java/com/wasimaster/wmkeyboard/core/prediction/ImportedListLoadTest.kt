package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.prediction.CustomDictionaries.NotLoaded
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * "Use only my word lists" goes by what loaded, not by which files are there
 * (#1630). Running out of memory is played by the build handed to
 * [CustomDictionaries.trie]; every word here is made up for the test.
 */
class ImportedListLoadTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val chosen = setOf("en")

    private fun list(name: String, text: String): File {
        val dir = CustomDictionaries.languageDir(temp.root, "en").apply { mkdirs() }
        return File(dir, name).apply { writeText(text) }
    }

    private fun onlyMine() = CustomDictionaries.readsImportedOnly(temp.root, "en", chosen)

    private fun notLoaded() = CustomDictionaries.notLoaded(temp.root, "en")

    /** Which lists each build was asked for. */
    private val asked = ArrayList<List<String>>()

    private fun load(
        unread: Set<String> = emptySet(),
        complete: Boolean = true,
        fits: (List<File>) -> Boolean = { true },
    ): WordSource = CustomDictionaries.trie(temp.root, "en") { lists, _ ->
        asked += lists.map { it.name }
        if (!fits(lists)) throw OutOfMemoryError("made up")
        val words = lists.filter { it.name !in unread }.flatMap { CustomDictionaries.wordsOf(it) }
        CustomDictionaries.Built(PackedTrie.of(words), unread, complete)
    }

    @Test
    fun listsNotLoadedYetCountAsTheOnesToRead() {
        // So a start does not read the language's own list while they load.
        list("mine.txt", "river 5\n")
        assertTrue(onlyMine())
        assertTrue(notLoaded().isEmpty())
        var during = false
        load { during = onlyMine(); true }
        assertTrue(during)
        assertTrue(onlyMine())
    }

    @Test
    fun aListThatDoesNotFitStandsTheOptionDown() {
        list("huge.txt", "river 5\nstone 4\n")
        assertFalse(load { false }.contains("river"))
        assertFalse(onlyMine())
        assertEquals(mapOf("huge.txt" to NotLoaded.TOO_BIG), notLoaded())
        // Nothing is read of it as pairs either, which takes more memory still.
        assertTrue(CustomDictionaries.entries(temp.root, "en").isEmpty())
        // Its row still says how big it is.
        assertEquals(2, CustomDictionaries.wordCount(CustomDictionaries.lists(temp.root, "en").single()))
    }

    @Test
    fun oneListThatFitsKeepsTheOption() {
        list("huge.txt", "river 5\nstone 4\nmeadow 3\n")
        list("small.txt", "cloud 5\n")
        val source = load { lists -> lists.none { it.name == "huge.txt" } }
        assertTrue(source.contains("cloud"))
        assertFalse(source.contains("river"))
        assertTrue(onlyMine())
        assertEquals(mapOf("huge.txt" to NotLoaded.TOO_BIG), notLoaded())
        assertEquals(listOf("cloud" to 5), CustomDictionaries.entries(temp.root, "en"))
    }

    @Test
    fun theBiggestListIsLeftOutFirstAndOnlyAsManyAsItTakes() {
        list("a.txt", "river 5\nstone 4\n")
        list("b.txt", "cloud 5\nmeadow 4\nharbour 3\n")
        list("c.txt", "lamp 5\n")
        val source = load { it.size < 3 }
        assertEquals(listOf(listOf("a.txt", "b.txt", "c.txt"), listOf("a.txt", "c.txt")), asked)
        assertEquals(mapOf("b.txt" to NotLoaded.TOO_BIG), notLoaded())
        assertTrue(source.contains("river") && source.contains("lamp"))
    }

    @Test
    fun aListThatDidNotFitIsTriedAgainOnlyWhenTheListsChange() {
        list("huge.txt", "river 5\n")
        load { false }
        asked.clear()
        load()
        assertTrue(asked.isEmpty())
        assertFalse(onlyMine())
        // A smaller copy in its place: until it loads it counts as one that
        // will, and then it has.
        list("huge.txt", "lamp 5\ncloud 4\n")
        assertTrue(onlyMine())
        assertTrue(notLoaded().isEmpty())
        assertTrue(load().contains("lamp"))
        assertTrue(onlyMine())
        assertTrue(notLoaded().isEmpty())
    }

    @Test
    fun switchingTheOneThatLoadedOffLeavesNothingToRead() {
        list("huge.txt", "river 5\nstone 4\n")
        val small = list("small.txt", "cloud 5\n")
        val fits = { lists: List<File> -> lists.none { it.name == "huge.txt" } }
        load(fits = fits)
        assertTrue(onlyMine())
        CustomDictionaries.setEnabled(small, false)
        load(fits = fits)
        assertFalse(onlyMine())
    }

    @Test
    fun aListThatCannotBeReadIsNamedAndNotKeptAsItsCompiledCopy() {
        list("mine.txt", "river 5\n")
        load(unread = setOf("mine.txt"), complete = false)
        assertFalse(onlyMine())
        assertEquals(mapOf("mine.txt" to NotLoaded.UNREADABLE), notLoaded())
        // The next load reads it again and finds it.
        assertTrue(load().contains("river"))
        assertTrue(onlyMine())
        assertTrue(notLoaded().isEmpty())
    }

    @Test
    fun aListCutShortKeepsItsWordsButIsReadAgain() {
        list("mine.txt", "river 5\n")
        assertTrue(load(complete = false).contains("river"))
        assertTrue(onlyMine())
        asked.clear()
        load()
        assertEquals(listOf(listOf("mine.txt")), asked)
        // Read to its end, it is compiled, and not built again.
        asked.clear()
        assertTrue(load().contains("river"))
        assertTrue(asked.isEmpty())
    }

    @Test
    fun aFileThatIsNotTextIsNamedBesideAListThatIs() {
        list("other.txt", "\u0000\u0001\u0002")
        list("mine.txt", "river 5\n")
        // The real build, and then its compiled copy.
        repeat(2) {
            assertTrue(CustomDictionaries.trie(temp.root, "en").contains("river"))
            assertEquals(mapOf("other.txt" to NotLoaded.UNREADABLE), notLoaded())
            assertTrue(onlyMine())
        }
    }

    @Test
    fun wordsTheEngineFindsNothingInAreNotWordsToReadAlone() {
        // The engine passes over a source whose every word counts for nothing.
        list("mine.txt", "river 0\nstone 0\n")
        assertTrue(onlyMine())
        CustomDictionaries.trie(temp.root, "en")
        assertFalse(onlyMine())
    }

    @Test
    fun aChangedOutcomeIsAnnouncedAndARepeatedOneIsNot() {
        list("huge.txt", "river 5\n")
        val before = CustomDictionaries.loadChanges.value
        load { false }
        val after = CustomDictionaries.loadChanges.value
        assertNotEquals(before, after)
        load { false }
        assertEquals(after, CustomDictionaries.loadChanges.value)
    }
}
