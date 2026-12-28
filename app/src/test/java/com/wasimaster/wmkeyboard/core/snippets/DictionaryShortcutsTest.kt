package com.wasimaster.wmkeyboard.core.snippets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A shortcut given to a personal-dictionary word (#931). */
class DictionaryShortcutsTest {

    @Test
    fun `a shortcut becomes a suggesting snippet in its own folder`() {
        val store = SnippetStore(null)
        val added = DictionaryShortcuts.add(store, " asaik ", "as far as I know")!!
        assertEquals("asaik", added.trigger)
        assertEquals("as far as I know", added.text)
        assertTrue(added.confirm)
        val folder = store.folders().single { it.name == DictionaryShortcuts.FOLDER_NAME }
        assertEquals(folder.id, added.folderId)

        DictionaryShortcuts.add(store, "dnt", "don't")
        DictionaryShortcuts.add(store, "asaik", "as far as I know")
        assertEquals(1, store.folders().count { it.name == DictionaryShortcuts.FOLDER_NAME })
        assertEquals(2, store.items().size)
    }

    @Test
    fun `deleting a word takes its shortcuts and nothing else`() {
        val store = SnippetStore(null)
        DictionaryShortcuts.add(store, "asaik", "as far as I know")
        DictionaryShortcuts.add(store, "afaik", "as far as I know")
        DictionaryShortcuts.add(store, "us", "US")
        // The same text outside the folder is the user's own snippet.
        store.add(Snippet(id = 0, label = "mine", text = "as far as I know", trigger = "fk"))
        assertEquals(2, DictionaryShortcuts.removeFor(store, setOf("as far as I know", "us")))
        assertEquals(listOf("us", "fk"), store.items().map { it.trigger })
        assertEquals(0, DictionaryShortcuts.removeFor(SnippetStore(null), setOf("word")))
    }

    @Test
    fun `respelling a word moves its shortcut to the new spelling`() {
        val store = SnippetStore(null)
        DictionaryShortcuts.add(store, "tmrw", "tomorow")
        DictionaryShortcuts.add(store, "tmr", "tomorow")
        DictionaryShortcuts.add(store, "tmr", "tomorrow")
        assertEquals(2, DictionaryShortcuts.respell(store, "tomorow", "tomorrow"))
        // The repeat of a shortcut the new spelling had already goes.
        assertEquals(listOf("tmrw" to "tomorrow", "tmr" to "tomorrow"), store.items().map { it.trigger to it.text })
        assertEquals(listOf("tomorrow", "tomorrow"), store.items().map { it.label })
    }

    @Test
    fun `the pairs are the folder's plain words, and none with it off`() {
        val store = SnippetStore(null)
        DictionaryShortcuts.add(store, "おけ", "おk")
        DictionaryShortcuts.add(store, "きょう", "{date}")
        store.add(Snippet(id = 0, label = "mine", text = "うち", trigger = "うち"))
        assertEquals(listOf("おけ" to "おk"), DictionaryShortcuts.pairs(store))
        store.setFolderEnabled(store.folders().single().id, false)
        assertTrue(DictionaryShortcuts.pairs(store).isEmpty())
    }

    @Test
    fun `a shortcut that cannot be matched is refused`() {
        assertNull(DictionaryShortcuts.add(SnippetStore(null), "   ", "word"))
    }
}
