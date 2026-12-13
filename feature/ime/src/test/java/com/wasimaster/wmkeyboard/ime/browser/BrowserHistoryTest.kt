package com.wasimaster.wmkeyboard.ime.browser

import com.wasimaster.wmkeyboard.core.settings.BrowserBookmark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** The browser's list of pages visited and its open tabs, as they are kept and written (#1783). */
class BrowserHistoryTest {

    private val log = listOf(
        HistoryEntry("https://example.com/git", "Notes on git", 30),
        HistoryEntry("https://github.com", "GitHub", 20),
        HistoryEntry("https://wikipedia.org", "Wikipedia", 10),
    )

    @Test
    fun `a page opened again moves to the top and keeps its title`() {
        val after = BrowserHistory.visited(log, "https://github.com", "", 40)
        assertEquals(HistoryEntry("https://github.com", "GitHub", 40), after.first())
        assertEquals(log.size, after.size)
    }

    @Test
    fun `a login in an address is not remembered`() {
        val after = BrowserHistory.visited(emptyList(), "https://me:secret@example.com/a@b", "A", 1)
        assertEquals("https://example.com/a@b", after.single().url)
    }

    @Test
    fun `only web pages are remembered, and only so many`() {
        assertSame(log, BrowserHistory.visited(log, "about:blank", "", 40))
        var many = emptyList<HistoryEntry>()
        repeat(BrowserHistory.MAX_ENTRIES + 5) { many = BrowserHistory.visited(many, "https://example.com/$it", "", it.toLong()) }
        assertEquals(BrowserHistory.MAX_ENTRIES, many.size)
        assertEquals("https://example.com/${BrowserHistory.MAX_ENTRIES + 4}", many.first().url)
    }

    @Test
    fun `a title comes after the page`() {
        val untitled = BrowserHistory.visited(emptyList(), "https://example.com", "", 1)
        assertEquals("Example", BrowserHistory.titled(untitled, "https://example.com", "Example").single().title)
        assertSame(log, BrowserHistory.titled(log, "https://nowhere.example", "Nowhere"))
    }

    @Test
    fun `search wants every word, in the title or the address`() {
        assertEquals(listOf("https://example.com/git"), BrowserHistory.search(log, "GIT example").map(HistoryEntry::url))
        assertEquals(log, BrowserHistory.search(log, "  "))
    }

    @Test
    fun `the bar offers bookmarks and pages, those starting with the words first, each once`() {
        val bookmarks = listOf(BrowserBookmark("https://github.com", "GitHub"))
        val offers = BrowserHistory.offers("git", bookmarks, log, 5)
        assertEquals(listOf("https://github.com", "https://example.com/git"), offers.map(AddressOffer::url))
        assertEquals(listOf(true, false), offers.map(AddressOffer::bookmarked))
        assertEquals(emptyList<AddressOffer>(), BrowserHistory.offers(" ", bookmarks, log, 5))
    }

    @Test
    fun `history survives being written and read, and a damaged line is dropped`() {
        assertEquals(log, BrowserHistory.decode(BrowserHistory.encode(log)))
        assertEquals(log.take(1), BrowserHistory.decode("x\ty\n" + BrowserHistory.encode(log.take(1)) + "\n5\tfile:///a\tA"))
        val messy = listOf(HistoryEntry("https://example.com", "A\tB\nC", 1))
        assertEquals("A B C", BrowserHistory.decode(BrowserHistory.encode(messy)).single().title)
    }

    @Test
    fun `tabs survive being written and read, an empty one too`() {
        val tabs = listOf(
            SavedTab("https://example.com", "Example", active = true),
            SavedTab("", "", desktop = true),
        )
        assertEquals(tabs, BrowserHistory.decodeTabs(BrowserHistory.encodeTabs(tabs)))
        assertEquals(emptyList<SavedTab>(), BrowserHistory.decodeTabs("10\tfile:///a\tA\n\nnonsense"))
    }
}
