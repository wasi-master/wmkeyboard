package com.wasimaster.wmkeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** The GIF and sticker panels' recent searches, as they are stored (#1659). */
class RecentMediaSearchesTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var file: File
    private lateinit var store: RecentMediaSearches

    @Before
    fun setUp() {
        file = File(temp.root, "kept/searches.json")
        store = RecentMediaSearches { file }
    }

    private fun gifs() = store.load().gifs

    @Test
    fun `off until it is turned on`() {
        assertEquals(RecentMediaSearches.Searches(), store.load())
        store.record("cats", sticker = false)
        assertTrue(gifs().isEmpty())
        assertFalse(file.exists())
    }

    @Test
    fun `keeps the newest three first`() {
        store.setOn(true)
        for (search in listOf("one", "two", "three", "four")) store.record(search, sticker = false)
        assertEquals(3, RecentMediaSearches.MAX_ENTRIES)
        assertEquals(listOf("four", "three", "two"), gifs())
    }

    @Test
    fun `a repeat moves to the front in its newest form, whatever its case`() {
        store.setOn(true)
        for (search in listOf("happy", "cats", "Happy")) store.record(search, sticker = false)
        assertEquals(listOf("Happy", "cats"), gifs())
    }

    @Test
    fun `spaces are tidied, and blank searches are not kept`() {
        store.setOn(true)
        for (search in listOf("  good   morning ", "", "   ")) store.record(search, sticker = false)
        assertEquals(listOf("good morning"), gifs())
        store.record("good\nmorning", sticker = false)
        assertEquals(listOf("good morning"), gifs())
    }

    @Test
    fun `a search that is too long is not kept, or cut short`() {
        store.setOn(true)
        val longest = "a".repeat(RecentMediaSearches.MAX_LENGTH)
        store.record(longest, sticker = false)
        store.record(longest + "a", sticker = false)
        assertEquals(listOf(longest), gifs())
        assertNull(RecentMediaSearches.tidy(longest + "a"))
    }

    @Test
    fun `each panel has its own list`() {
        store.setOn(true)
        store.record("cats", sticker = false)
        store.record("hearts", sticker = true)
        assertEquals(RecentMediaSearches.Searches(on = true, gifs = listOf("cats"), stickers = listOf("hearts")), store.load())
    }

    @Test
    fun `one search can be removed from its panel`() {
        store.setOn(true)
        for (search in listOf("cats", "dogs")) store.record(search, sticker = false)
        store.record("cats", sticker = true)
        store.remove("cats", sticker = false)
        assertEquals(listOf("dogs"), gifs())
        assertEquals(listOf("cats"), store.load().stickers)
    }

    @Test
    fun `clearing empties both panels and leaves it on`() {
        store.setOn(true)
        store.record("cats", sticker = false)
        store.record("hearts", sticker = true)
        store.clear()
        assertEquals(RecentMediaSearches.Searches(on = true), store.load())
        assertFalse("cats" in file.readText() || "hearts" in file.readText())
    }

    @Test
    fun `turning it off deletes them, and turning it on again brings none back`() {
        store.setOn(true)
        store.record("cats", sticker = false)
        store.setOn(false)
        assertFalse(file.exists())
        assertEquals(RecentMediaSearches.Searches(), store.state.value)
        // A search on its way when it was turned off.
        store.record("dogs", sticker = false)
        assertFalse(file.exists())
        store.setOn(true)
        assertTrue(gifs().isEmpty())
    }

    @Test
    fun `turning it on twice keeps what there is`() {
        store.setOn(true)
        store.record("cats", sticker = false)
        store.setOn(true)
        assertEquals(listOf("cats"), gifs())
    }

    @Test
    fun `they are still there after a restart, and the state follows each change`() {
        store.setOn(true)
        store.record("cats", sticker = false)
        assertEquals(listOf("cats"), store.state.value.gifs)
        val again = RecentMediaSearches { file }
        assertTrue(again.state.value.gifs.isEmpty())
        assertEquals(listOf("cats"), again.load().gifs)
        assertEquals(listOf("cats"), again.state.value.gifs)
    }

    @Test
    fun `before the first unlock nothing is read or written`() {
        store.setOn(true)
        store.record("cats", sticker = false)
        val before = file.readText()
        var unlocked = false
        val locked = RecentMediaSearches { file.takeIf { unlocked } }
        assertEquals(RecentMediaSearches.Searches(), locked.load())
        locked.record("dogs", sticker = false)
        locked.clear()
        assertEquals(before, file.readText())
        unlocked = true
        assertEquals(listOf("cats"), locked.load().gifs)
    }

    @Test
    fun `a damaged file reads as off, and a longer list is cut to size`() {
        file.parentFile?.mkdirs()
        file.writeText("{ nonsense")
        assertEquals(RecentMediaSearches.Searches(), store.load())
        file.writeText("""{"on":true,"gifs":["a","A","b","c","d"],"later":1}""")
        assertEquals(listOf("a", "b", "c"), gifs())
    }
}
