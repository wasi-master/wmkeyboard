package com.wasimaster.wmkeyboard.ime.browser

import com.wasimaster.wmkeyboard.core.settings.BrowserBookmark

/** A page that was opened, and when it last was. */
data class HistoryEntry(val url: String, val title: String, val at: Long)

/** A tab as it is remembered between one use and the next: never an incognito one. */
data class SavedTab(val url: String, val title: String, val active: Boolean = false, val desktop: Boolean = false)

/** An address the bar offers while something is being typed in it. */
data class AddressOffer(val url: String, val title: String, val bookmarked: Boolean)

/**
 * The list of pages visited, newest first, and how it and the open tabs are
 * written to a file: plain functions over plain lists, so the file work in
 * [BrowserStore] is all that needs a phone.
 */
object BrowserHistory {

    /** [log] after [url] was opened: once in the list, at the top of it. */
    fun visited(log: List<HistoryEntry>, url: String, title: String, now: Long): List<HistoryEntry> {
        val clean = withoutLogin(url)
        if (BrowserAddress.hostOf(clean).isEmpty()) return log
        val named = title.ifBlank { log.firstOrNull { it.url == clean }?.title.orEmpty() }
        return (listOf(HistoryEntry(clean, flat(named), now)) + log.filterNot { it.url == clean }).take(MAX_ENTRIES)
    }

    /** The page's title, which comes after the page did. */
    fun titled(log: List<HistoryEntry>, url: String, title: String): List<HistoryEntry> {
        val clean = withoutLogin(url)
        val name = flat(title)
        if (name.isEmpty() || log.none { it.url == clean && it.title != name }) return log
        return log.map { if (it.url == clean) it.copy(title = name) else it }
    }

    /** The entries with every word of [query] in the title or the address. */
    fun search(log: List<HistoryEntry>, query: String): List<HistoryEntry> {
        val words = wordsOf(query)
        return if (words.isEmpty()) log else log.filter { matches(words, it.url, it.title) }
    }

    /**
     * What the address bar offers for [typed]: bookmarks first, then pages
     * visited, an address that starts with it ahead of one that holds it.
     */
    fun offers(typed: String, bookmarks: List<BrowserBookmark>, log: List<HistoryEntry>, limit: Int): List<AddressOffer> {
        val words = wordsOf(typed)
        if (words.isEmpty()) return emptyList()
        val kept = bookmarks.mapTo(HashSet(), BrowserBookmark::url)
        val all = bookmarks.map { AddressOffer(it.url, it.title, bookmarked = true) } +
            log.filterNot { it.url in kept }.map { AddressOffer(it.url, it.title, bookmarked = false) }
        val start = typed.trim().lowercase()
        return all.filter { matches(words, it.url, it.title) }
            .sortedByDescending { BrowserAddress.shown(it.url).lowercase().startsWith(start) }
            .take(limit)
    }

    fun encode(log: List<HistoryEntry>): String = log.joinToString("\n") { "${it.at}\t${it.url}\t${flat(it.title)}" }

    fun decode(text: String): List<HistoryEntry> = text.lineSequence().mapNotNull { line ->
        val parts = line.split('\t', limit = 3)
        val at = parts[0].toLongOrNull() ?: return@mapNotNull null
        val url = parts.getOrNull(1).orEmpty()
        if (BrowserAddress.hostOf(url).isEmpty()) null else HistoryEntry(url, parts.getOrNull(2).orEmpty(), at)
    }.take(MAX_ENTRIES).toList()

    fun encodeTabs(tabs: List<SavedTab>): String =
        tabs.joinToString("\n") { "${if (it.active) 1 else 0}${if (it.desktop) 1 else 0}\t${it.url}\t${flat(it.title)}" }

    fun decodeTabs(text: String): List<SavedTab> = text.lineSequence().mapNotNull { line ->
        val parts = line.split('\t', limit = 3)
        if (parts.size < 2 || parts[0].length != 2) return@mapNotNull null
        val url = parts[1]
        if (url.isNotEmpty() && BrowserAddress.hostOf(url).isEmpty()) return@mapNotNull null
        SavedTab(url, parts.getOrNull(2).orEmpty(), active = parts[0][0] == '1', desktop = parts[0][1] == '1')
    }.toList()

    /** [url] without the name and password an address can carry, which are nobody's to remember. */
    fun withoutLogin(url: String): String {
        val start = url.indexOf("://").takeIf { it >= 0 }?.plus(3) ?: return url
        val end = url.indexOfAny(charArrayOf('/', '?', '#'), start).let { if (it < 0) url.length else it }
        val at = url.lastIndexOf('@', end - 1)
        return if (at >= start) url.substring(0, start) + url.substring(at + 1) else url
    }

    private fun wordsOf(query: String): List<String> = query.lowercase().split(' ', '\t', '\n').filter(String::isNotEmpty)

    private fun matches(words: List<String>, url: String, title: String): Boolean {
        val text = "$url $title".lowercase()
        return words.all { it in text }
    }

    private fun flat(text: String): String = text.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ').trim().take(MAX_TITLE)

    const val MAX_ENTRIES = 1000
    private const val MAX_TITLE = 200
}
