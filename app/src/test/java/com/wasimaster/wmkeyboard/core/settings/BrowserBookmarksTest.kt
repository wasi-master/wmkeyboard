package com.wasimaster.wmkeyboard.core.settings

import org.junit.Assert.assertEquals
import org.junit.Test

/** The Browser tool's bookmarks as the one settings value that carries them in a backup (#1783). */
class BrowserBookmarksTest {

    private val two = listOf(BrowserBookmark("https://example.com", "Example"), BrowserBookmark("https://example.org", ""))

    @Test
    fun `bookmarks survive being written and read`() {
        assertEquals(two, BrowserBookmarks.decode(BrowserBookmarks.encode(two)))
        assertEquals(emptyList<BrowserBookmark>(), BrowserBookmarks.decode(null))
        assertEquals(emptyList<BrowserBookmark>(), BrowserBookmarks.decode(BrowserBookmarks.encode(emptyList())))
    }

    @Test
    fun `a title with a tab or a line break in it stays one bookmark`() {
        val odd = listOf(BrowserBookmark("https://example.com", "A\tB\nC"))
        assertEquals(listOf(BrowserBookmark("https://example.com", "A B C")), BrowserBookmarks.decode(BrowserBookmarks.encode(odd)))
    }

    @Test
    fun `the star adds on top and takes out`() {
        val added = BrowserBookmarks.toggled(two, "https://example.net", "Net")
        assertEquals("https://example.net", added.first().url)
        assertEquals(two, BrowserBookmarks.toggled(added, "https://example.net", "Net"))
    }

    @Test
    fun `there is an end to them`() {
        var all = emptyList<BrowserBookmark>()
        repeat(BrowserSettings.MAX_BOOKMARKS + 5) { all = BrowserBookmarks.toggled(all, "https://example.com/$it", "") }
        assertEquals(BrowserSettings.MAX_BOOKMARKS, all.size)
    }
}
