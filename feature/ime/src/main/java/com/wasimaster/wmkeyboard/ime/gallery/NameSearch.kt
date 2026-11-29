package com.wasimaster.wmkeyboard.ime.gallery

import com.wasimaster.wmkeyboard.core.media.gallery.GalleryFilter
import com.wasimaster.wmkeyboard.core.media.gallery.GalleryItem
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One search by file name (#1638): the words, and the album (by its key) and the kind of file they look in. */
internal data class NameQuery(val words: String, val album: String, val filter: GalleryFilter)

/** A page of what a search found, and whether it was the last. */
internal data class NamePage(val items: List<GalleryItem>, val end: Boolean)

/** What a search found, read from the start, a page at a time. Blocks, and is called off the main thread, one call at a time. */
internal fun interface NameResults {
    /** The next [limit] files, or all that are left. */
    fun next(limit: Int): NamePage
}

/**
 * The phone's files a search found: [ids] are all of them, in order, and
 * [read] fetches their rows. A file deleted since is left out, and the page
 * is filled from the ones after it, so a short page is always the last.
 */
internal class PhoneNames(private val ids: List<Long>, private val read: (List<Long>) -> List<GalleryItem>) : NameResults {
    private var at = 0

    override fun next(limit: Int): NamePage {
        val out = ArrayList<GalleryItem>()
        while (out.size < limit && at < ids.size) {
            val to = minOf(at + minOf(limit - out.size, MAX_READ), ids.size)
            out += read(ids.subList(at, to))
            at = to
        }
        return NamePage(out, end = at >= ids.size)
    }

    private companion object {
        /** The most rows read by id in one query. */
        const val MAX_READ = 500
    }
}

/**
 * A server's files a search found. [fetch] answers the page of that number,
 * from 1, with the number of the next, or null at the end. A file the server
 * lists again, because one added meanwhile moved it onto the next page, is
 * left out: the grid can show each only once.
 */
internal class ServerNames(private val fetch: (Int) -> Pair<List<GalleryItem>, Int?>) : NameResults {
    private var page: Int? = 1
    private val waiting = ArrayDeque<GalleryItem>()
    private val seen = HashSet<Long>()

    override fun next(limit: Int): NamePage {
        while (waiting.size < limit) {
            val number = page ?: break
            val (items, next) = fetch(number)
            items.filterTo(waiting) { seen.add(it.id) }
            page = next?.takeIf { it > number }
        }
        val out = List(minOf(limit, waiting.size)) { waiting.removeFirst() }
        return NamePage(out, end = page == null && waiting.isEmpty())
    }
}

/**
 * Runs the gallery's searches by file name, one at a time, off the main
 * thread. A newer search cancels the one before it, whose answer is then
 * dropped however late it comes. Main thread only.
 */
internal class NameSearch(
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    /** The search being run, or the one [more] carries on; null when there is none. */
    var asked: NameQuery? = null
        private set

    private var results: NameResults? = null
    private var job: Job? = null

    /**
     * Runs [query] after [wait] milliseconds, unless another search or [stop]
     * comes first. [find] answers it, off the main thread; what it is handed
     * says whether the answer is still wanted. [onPage] gets the first
     * [limit] files, or what went wrong, once [ready] lets it.
     */
    fun start(
        query: NameQuery,
        wait: Long,
        limit: Int,
        find: (wanted: () -> Boolean) -> NameResults,
        ready: suspend () -> Unit,
        onPage: (Result<NamePage>) -> Unit,
    ) {
        stop()
        asked = query
        job = scope.launch {
            delay(wait)
            val answer = withContext(io) {
                runCatching {
                    val found = find { isActive }
                    found to found.next(limit)
                }
            }
            ready()
            results = answer.getOrNull()?.first
            // One that failed is asked again by the next key.
            if (answer.isFailure) asked = null
            onPage(answer.map { it.second })
        }
    }

    /** The next [limit] files to [onPage]. False, and nothing happens, with no results to read or a read under way. */
    fun more(limit: Int, onPage: (Result<NamePage>) -> Unit): Boolean {
        val from = results ?: return false
        if (job?.isActive == true) return false
        job = scope.launch {
            onPage(withContext(io) { runCatching { from.next(limit) } })
        }
        return true
    }

    /** Ends the search: nothing more of it is shown. */
    fun stop() {
        job?.cancel()
        job = null
        results = null
        asked = null
    }
}
