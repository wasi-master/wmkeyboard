package com.wasimaster.wmkeyboard.core.settings

/**
 * The Browser tool's settings (#1783), and its bookmarks, which are kept with
 * them so they travel in a backup. The pages visited are not here: those are
 * a file of the browser's own, left out of every backup.
 */
data class BrowserSettings(
    /** Remember the pages that were opened. Never the ones of a private tab, or any in incognito. */
    val keepHistory: Boolean = true,
    /** Open the panel up to the height of the screen rather than at the keyboard's. */
    val tall: Boolean = true,
    /** How big pages write, in percent of their own size. */
    val textZoom: Int = DEFAULT_ZOOM,
    /** A web search result's Open goes to this tool instead of the phone's browser. */
    val openSearchResults: Boolean = false,
    /** And in an incognito tab, which keeps nothing of the page. Only with [openSearchResults]. */
    val searchResultsIncognito: Boolean = false,
    /** The address bar and the bottom bar fold away while the page scrolls down, and come back when it scrolls up. */
    val hideBarsOnScroll: Boolean = false,
    val bookmarks: List<BrowserBookmark> = emptyList(),
) {
    companion object {
        const val DEFAULT_ZOOM = 100
        const val MIN_ZOOM = 50
        const val MAX_ZOOM = 200
        const val ZOOM_STEP = 10

        /** More than anybody scrolls through, and still a few tens of KB of preferences. */
        const val MAX_BOOKMARKS = 300
    }
}

/** A page kept on purpose. [title] is the page's own, or empty. */
data class BrowserBookmark(val url: String, val title: String)

/** The bookmarks as one settings value: a line each, address and title a tab apart. */
object BrowserBookmarks {

    fun encode(bookmarks: List<BrowserBookmark>): String =
        bookmarks.take(BrowserSettings.MAX_BOOKMARKS).joinToString("\n") { "${flat(it.url)}\t${flat(it.title)}" }

    fun decode(value: String?): List<BrowserBookmark> {
        if (value.isNullOrEmpty()) return emptyList()
        return value.split('\n')
            .mapNotNull { line ->
                val url = line.substringBefore('\t').trim()
                url.takeIf(String::isNotEmpty)?.let { BrowserBookmark(it, line.substringAfter('\t', "").trim()) }
            }
            .distinctBy(BrowserBookmark::url)
            .take(BrowserSettings.MAX_BOOKMARKS)
    }

    /** [bookmarks] with the page added on top, or taken out when it was there. */
    fun toggled(bookmarks: List<BrowserBookmark>, url: String, title: String): List<BrowserBookmark> =
        if (bookmarks.any { it.url == url }) {
            bookmarks.filterNot { it.url == url }
        } else {
            (listOf(BrowserBookmark(flat(url), flat(title))) + bookmarks).take(BrowserSettings.MAX_BOOKMARKS)
        }

    private fun flat(text: String): String = text.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ').trim()
}
