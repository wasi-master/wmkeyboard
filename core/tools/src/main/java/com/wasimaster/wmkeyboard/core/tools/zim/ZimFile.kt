package com.wasimaster.wmkeyboard.core.tools.zim

import com.wasimaster.wmkeyboard.core.vocab.Zstd
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.IOException
import java.io.OutputStream
import java.util.Locale
import kotlin.random.Random

/**
 * A ZIM file, the format Kiwix publishes Wikipedia and other sites in for
 * reading offline (#1589). Read-only, in place: nothing is copied, and what
 * is held in memory is a small cache and the article being opened.
 *
 * Written from openZIM's published description of the format. Their own
 * library is GPL, so neither it nor anything from it is used here, and that
 * is also why a search goes by title: the full-text index inside a ZIM file
 * is Xapian's, whose only reader is GPL too.
 *
 * How a file is laid out: a header; the list of MIME types; one *entry* per
 * page or picture, with its namespace, path, title and either a redirect or
 * the place of its content; a list of pointers to the entries, sorted by
 * namespace and path; a list of entry numbers sorted by title; and *clusters*,
 * each some items of content compressed together.
 *
 * The file is somebody else's bytes. Every offset, count and size in it is
 * checked against the file and against a limit before it is used, redirects
 * are followed [MAX_REDIRECTS] deep at most, and a compressed cluster may not
 * come out larger than [MAX_CLUSTER]. All of it throws [IOException].
 *
 * One call at a time: every public function holds the file's lock.
 */
class ZimFile private constructor(
    private val bytes: ZimBytes,
    private val major: Int,
    private val minor: Int,
    private val entryCount: Long,
    private val clusterCount: Long,
    private val pathPointers: Long,
    private val titlePointers: Long,
    private val clusterPointers: Long,
    private val mimeListAt: Long,
    /** The file's own identifier: the same file moved or renamed keeps it, a newer edition has another. */
    val uuid: String,
) : Closeable {

    /** What a file says about itself. Every text may be blank. */
    data class Info(
        val uuid: String,
        val title: String,
        val description: String,
        /** ISO 639-3 codes, as the file writes them: `eng`, or `eng,fra`. */
        val language: String,
        /** The day it was made, `2026-10-15`. */
        val date: String,
        /** Which one it is across editions: `wikipedia_en_all_maxi`. */
        val name: String,
        val creator: String,
        val publisher: String,
        val license: String,
        val articles: Long,
        val size: Long,
    )

    /** An article a search found. [matched] is the title that matched, where it redirects to [title]. */
    data class Hit(val path: String, val title: String, val matched: String?)

    /** An article's HTML and where it was found after any redirect. */
    class Page(val path: String, val title: String, val html: String)

    private class Entry(
        val namespace: Int,
        val mime: Int,
        val cluster: Long,
        val blob: Long,
        val redirect: Long,
        val path: ByteArray,
        val title: ByteArray,
    ) {
        val isRedirect get() = mime == MIME_REDIRECT
        val pathText: String by lazy { String(path, Charsets.UTF_8) }
        val titleText: String by lazy { String(title, Charsets.UTF_8) }
    }

    /** A list of entry numbers: a run of the file, or the bytes of one that was compressed. */
    private inner class Listing(val count: Long, private val start: Long, private val held: ByteArray?) {
        operator fun get(index: Long): Long =
            if (held != null) uint32(held, (index * 4).toInt()) else uint32(cache.bytes(start + index * 4, 4), 0)
    }

    private val cache = ZimBlockCache(bytes)

    /** Since format 6.1, articles share one namespace with the pictures and styles. */
    private val newNamespaces = major >= 6 && minor >= 1
    private val articleNamespace = (if (newNamespaces) 'C' else 'A').code

    private val mimeTypes: List<String> by lazy(LazyThreadSafetyMode.NONE) { readMimeTypes() }

    /** Articles only, by title. Null in a file made before format 6.1. */
    private val articleListing: Listing? by lazy(LazyThreadSafetyMode.NONE) { listingEntry("listing/titleOrdered/v1") }

    /** Everything by title, the two ways older files have it. Null in a file with neither. */
    private val fullListing: Listing? by lazy(LazyThreadSafetyMode.NONE) {
        listingEntry("listing/titleOrdered/v0") ?: headerListing()
    }

    // ------------------------------------------------------------- public

    /** What the file says about itself, for the settings list. */
    @Synchronized
    fun info(): Info {
        val counter = metadata("Counter")
        return Info(
            uuid = uuid,
            title = metadata("Title"),
            description = metadata("Description"),
            language = metadata("Language"),
            date = metadata("Date"),
            name = metadata("Name"),
            creator = metadata("Creator"),
            publisher = metadata("Publisher"),
            license = metadata("License"),
            articles = articleListing?.count ?: htmlCount(counter) ?: entryCount,
            size = bytes.size,
        )
    }

    /**
     * Up to [limit] articles whose title starts with [query], upper and lower
     * case alike. An article the query names in full comes first.
     *
     * The lists are sorted by the bytes of the titles, capitals apart from
     * small letters, so each letter of the query that has another case is
     * looked for both ways. Most of those ways are empty within a letter or
     * two, and [MAX_LOOKUPS] bounds the ones that are not.
     *
     * Paths are looked through as well as titles: a wiki's redirects ("UK"
     * for "United Kingdom") are often only there.
     *
     * [alive] is asked between steps; a search nobody waits for any more ends
     * with what it has.
     */
    @Synchronized
    fun search(query: String, limit: Int, alive: () -> Boolean = { true }): List<Hit> {
        val wanted = query.trim().replace(Regex("\\s+"), " ").take(MAX_QUERY)
        if (wanted.isEmpty() || limit <= 0) return emptyList()
        val found = LinkedHashMap<String, Hit>()
        val exact = LinkedHashMap<String, Hit>()

        fun take(entry: Entry) {
            val matched = entry.titleText
            val target = runCatching { resolve(entry) }.getOrNull() ?: return
            if (target.namespace != articleNamespace || !isArticle(target)) return
            val title = target.titleText
            val hit = Hit(target.pathText, title, matched.takeIf { entry.isRedirect && !it.equals(title, ignoreCase = true) })
            if (matched.equals(wanted, ignoreCase = true)) exact.putIfAbsent(hit.path, hit)
            // The article under its own title is shown rather than under a redirect's.
            val known = found[hit.path]
            if (known == null || (known.matched != null && hit.matched == null)) found[hit.path] = hit
        }

        val titles = articleListing ?: fullListing
        if (titles != null) {
            prefixed(titles.count, { readEntry(titles[it]) }, { it.title }, wanted, limit, alive, ::take)
        }
        prefixed(entryCount, ::readEntry, { it.path }, wanted.replace(' ', '_'), limit, alive, ::take)

        return (exact.values + found.values.filter { it.path !in exact }).take(limit)
    }

    /** The article at [path] as HTML, after any redirects. */
    @Synchronized
    fun page(path: String): Page {
        val entry = find(articleNamespace, path) ?: throw ZimNotFoundException("No such article")
        val target = resolve(entry)
        if (!isArticle(target)) throw ZimNotFoundException("Not an article")
        val html = content(target, MAX_ARTICLE)
        return Page(target.pathText, target.titleText, String(html, Charsets.UTF_8))
    }

    /** Whether there is an article at [path], or a redirect. */
    @Synchronized
    fun has(path: String): Boolean = find(articleNamespace, path) != null

    /**
     * The path of an article picked at random among those whose path
     * [accept] takes, or null when none came up. A redirect is passed over
     * rather than followed: an article with many names would come up more.
     */
    @Synchronized
    fun random(random: Random, accept: (String) -> Boolean): String? {
        val titles = articleListing ?: fullListing
        val count = titles?.count ?: entryCount
        repeat(MAX_DRAWS) {
            val index = random.nextLong(count)
            val entry = readEntry(if (titles != null) titles[index] else index)
            val article = entry.namespace == articleNamespace && !entry.isRedirect && isArticle(entry)
            if (article && accept(entry.pathText)) return entry.pathText
        }
        return null
    }

    /**
     * The picture at [path], as [ZimArticle.picturePath] gives it, after any
     * redirects (#1775). Only a picture: anything else at that path is
     * [ZimNotFoundException], and so is a drawing in SVG, which Android
     * cannot draw by itself.
     */
    @Synchronized
    fun picture(path: String): ByteArray {
        val entry = if (newNamespaces) {
            find(articleNamespace, path)
        } else {
            val namespace = path.substringBefore('/', "")
            if (namespace.length == 1) find(namespace[0].code, path.substringAfter('/')) else null
        } ?: throw ZimNotFoundException("No such picture")
        val target = resolve(entry)
        val type = mimeTypes.getOrNull(target.mime).orEmpty()
        if (!type.startsWith("image/") || "svg" in type) throw ZimNotFoundException("Not a picture")
        return content(target, MAX_PICTURE)
    }

    /** Whether article paths here carry their namespace in links, as `../A/Cat` does. */
    val linksNameNamespace: Boolean get() = !newNamespaces

    /** Forgets the cached pieces of the file. */
    @Synchronized
    fun trim() = cache.clear()

    @Synchronized
    override fun close() {
        cache.clear()
        bytes.close()
    }

    // ------------------------------------------------------------- search

    private class OutOfLookups : RuntimeException() {
        override fun fillInStackTrace(): Throwable = this
    }

    /**
     * Hands [take] the entries whose [key] starts with [query] in any case,
     * up to a few times [limit] of them. [entryAt] reads a list of [count]
     * entries sorted by namespace and [key].
     */
    private fun prefixed(
        count: Long,
        entryAt: (Long) -> Entry,
        key: (Entry) -> ByteArray,
        query: String,
        limit: Int,
        alive: () -> Boolean,
        take: (Entry) -> Unit,
    ) {
        var lookups = 0
        val entries = { index: Long ->
            if (++lookups > MAX_LOOKUPS || !alive()) throw OutOfLookups()
            entryAt(index)
        }
        val letters = query.codePoints().toArray()
        var taken = 0

        /** The first place in `[low, high)` past every key under [prefix], or at the first one under it. */
        fun bound(low: Long, high: Long, prefix: ByteArray, past: Boolean): Long {
            var from = low
            var to = high
            while (from < to) {
                val middle = (from + to) ushr 1
                val order = compare(entries(middle), key, prefix)
                if (order < 0 || (past && order == 0)) from = middle + 1 else to = middle
            }
            return from
        }

        fun walk(low: Long, high: Long, prefix: ByteArray, at: Int) {
            if (low >= high || taken >= limit * SPARE) return
            // Few enough to read through, or nothing left to narrow by. One
            // spelling's titles may not fill the list by themselves ("Us…"
            // would leave no room for "US"), and the run can hold pictures and
            // styles between the articles.
            if (at == letters.size || high - low <= SCAN) {
                val full = taken + limit
                for (index in low until minOf(high, low + SCAN_MAX)) {
                    if (taken >= full) return
                    val entry = entries(index)
                    if (entry.namespace != articleNamespace) continue
                    if (!String(key(entry), Charsets.UTF_8).startsWith(query, ignoreCase = true)) continue
                    if (!entry.isRedirect && !isArticle(entry)) continue
                    taken++
                    take(entry)
                }
                return
            }
            for (letter in cases(letters[at], at == 0 || isGap(letters[at - 1]))) {
                val next = prefix + String(Character.toChars(letter)).toByteArray(Charsets.UTF_8)
                val from = bound(low, high, next, past = false)
                walk(from, bound(from, high, next, past = true), next, at + 1)
            }
        }

        try {
            walk(0, count, byteArrayOf(articleNamespace.toByte()), 0)
        } catch (_: OutOfLookups) {
            // What was found so far is the answer.
        }
    }

    private fun isGap(letter: Int): Boolean = !Character.isLetterOrDigit(letter)

    /** [letter] in each of its cases: as typed first, except that a word most likely starts with a capital. */
    private fun cases(letter: Int, startsWord: Boolean): Set<Int> {
        val upper = Character.toUpperCase(letter)
        val lower = Character.toLowerCase(letter)
        val ordered = if (startsWord) linkedSetOf(upper, letter, lower) else linkedSetOf(letter, lower, upper)
        // Turkish, whose capital of i is İ. Costs nothing in a file without one.
        if (letter == 'i'.code) ordered += 'İ'.code
        return ordered
    }

    /** Where [entry] sorts against [prefix], its namespace first: 0 when it starts with it. */
    private inline fun compare(entry: Entry, key: (Entry) -> ByteArray, prefix: ByteArray): Int {
        val first = entry.namespace - (prefix[0].toInt() and 0xFF)
        if (first != 0) return first
        val own = key(entry)
        for (i in 1 until prefix.size) {
            if (i > own.size) return -1
            val order = (own[i - 1].toInt() and 0xFF) - (prefix[i].toInt() and 0xFF)
            if (order != 0) return order
        }
        return 0
    }

    /** The entry at [path] in [namespace], found by the list sorted by path. */
    private fun find(namespace: Int, path: String): Entry? {
        val wanted = byteArrayOf(namespace.toByte()) + path.toByteArray(Charsets.UTF_8)
        var low = 0L
        var high = entryCount
        while (low < high) {
            val middle = (low + high) ushr 1
            val entry = readEntry(middle)
            val order = compare(entry, { it.path }, wanted)
            when {
                order == 0 && entry.path.size == wanted.size - 1 -> return entry
                order < 0 -> low = middle + 1
                else -> high = middle
            }
        }
        return null
    }

    // ------------------------------------------------------------ entries

    private fun resolve(entry: Entry): Entry {
        var current = entry
        repeat(MAX_REDIRECTS) {
            if (!current.isRedirect) return current
            current = readEntry(current.redirect)
        }
        if (current.isRedirect) throw ZimFormatException("Redirects that go nowhere")
        return current
    }

    private fun isArticle(entry: Entry): Boolean {
        val type = mimeTypes.getOrNull(entry.mime) ?: return false
        return type.startsWith("text/html") || type.startsWith("application/xhtml")
    }

    /** Entry number [index] of the list sorted by path. */
    private fun readEntry(index: Long): Entry {
        if (index < 0 || index >= entryCount) throw ZimFormatException("Entry outside the file")
        val at = uint64(cache.bytes(pathPointers + index * 8, 8), 0)
        if (at < HEADER || at >= bytes.size) throw ZimFormatException("Entry outside the file")
        // Almost every entry fits the first try; a very long address gets one more.
        return parseEntry(at, ENTRY_USUAL) ?: parseEntry(at, ENTRY_MAX) ?: throw ZimFormatException("Entry too long")
    }

    private fun parseEntry(at: Long, length: Int): Entry? {
        val data = ByteArray(length)
        val size = cache.available(at, data)
        if (size < 12) throw ZimFormatException("Entry cut short")
        val mime = uint16(data, 0)
        val textAt = when (mime) {
            MIME_REDIRECT -> 12
            // Neither is made any more, and neither leads anywhere.
            MIME_LINK_TARGET, MIME_DELETED -> 8
            else -> 16
        }
        if (size < textAt) throw ZimFormatException("Entry cut short")
        val pathEnd = zero(data, textAt, size) ?: return null
        val titleEnd = zero(data, pathEnd + 1, size) ?: return null
        val path = data.copyOfRange(textAt, pathEnd)
        return Entry(
            namespace = data[3].toInt() and 0xFF,
            mime = mime,
            cluster = if (textAt == 16) uint32(data, 8) else 0,
            blob = if (textAt == 16) uint32(data, 12) else 0,
            redirect = if (textAt == 12) uint32(data, 8) else 0,
            path = path,
            // No title of its own: the path is the title.
            title = if (titleEnd == pathEnd + 1) path else data.copyOfRange(pathEnd + 1, titleEnd),
        )
    }

    private fun zero(data: ByteArray, from: Int, size: Int): Int? {
        for (i in from until size) if (data[i].toInt() == 0) return i
        return null
    }

    private fun readMimeTypes(): List<String> {
        val data = ByteArray(MIME_LIST_MAX)
        val size = cache.available(mimeListAt, data)
        val types = ArrayList<String>()
        var at = 0
        while (true) {
            val end = zero(data, at, size) ?: throw ZimFormatException("The list of types does not end")
            if (end == at) return types
            types += String(data, at, end - at, Charsets.UTF_8).lowercase(Locale.ROOT)
            at = end + 1
        }
    }

    private fun metadata(name: String): String = try {
        find('M'.code, name)?.let { String(content(resolve(it), MAX_METADATA), Charsets.UTF_8).trim() }.orEmpty()
    } catch (_: IOException) {
        // One note about the file that cannot be read is no reason to refuse the file.
        ""
    }

    /** The pages in a `Counter` note: `image/png=12;text/html=340;text/html;raw=true=2`. */
    private fun htmlCount(counter: String): Long? =
        Regex("""(?:^|;)text/html=(\d{1,18})""").find(counter)?.groupValues?.get(1)?.toLongOrNull()?.takeIf { it in 1..entryCount }

    // ----------------------------------------------------------- listings

    private fun listingEntry(path: String): Listing? = try {
        find('X'.code, path)?.let { entry ->
            val target = resolve(entry)
            val run = plainRun(target)
            when {
                run == null -> {
                    val held = content(target, MAX_LISTING)
                    Listing((held.size / 4).toLong(), 0, held)
                        .takeIf { held.isNotEmpty() && held.size % 4 == 0 && it.count <= entryCount }
                }
                run.second <= 0 || run.second % 4 != 0L || run.second / 4 > entryCount -> null
                else -> Listing(run.second / 4, run.first, null)
            }
        }
    } catch (_: IOException) {
        // The next list is tried instead, and the paths when there is none.
        null
    }

    /** The list the header points at, which format 6.3 stopped writing and marks as absent. */
    private fun headerListing(): Listing? =
        if (titlePointers < HEADER || titlePointers > bytes.size - entryCount * 4) null else Listing(entryCount, titlePointers, null)

    // ----------------------------------------------------------- clusters

    /** The start of cluster [number]: the byte saying how it is stored. */
    private fun clusterAt(number: Long): Long {
        if (number < 0 || number >= clusterCount) throw ZimFormatException("Cluster outside the file")
        val at = uint64(cache.bytes(clusterPointers + number * 8, 8), 0)
        if (at < HEADER || at >= bytes.size) throw ZimFormatException("Cluster outside the file")
        return at
    }

    /** Where [entry]'s content lies in the file and how long it is, or null when it is compressed. */
    private fun plainRun(entry: Entry): Pair<Long, Long>? {
        val at = clusterAt(entry.cluster)
        val kind = cache.bytes(at, 1)[0].toInt() and 0xFF
        if (kind and COMPRESSION > 1) return null
        val width = if (kind and EXTENDED != 0) 8 else 4
        val table = at + 1
        val first = offset(cache.bytes(table, width), 0, width)
        checkBlob(first, entry.blob, width)
        val pair = cache.bytes(table + entry.blob * width, width * 2)
        val start = offset(pair, 0, width)
        val end = offset(pair, width, width)
        if (start < first || end < start || end > bytes.size - table) throw ZimFormatException("Content outside the file")
        return table + start to end - start
    }

    /** A cluster starts with where each of its items begins, and [first] is also the length of that table. */
    private fun checkBlob(first: Long, blob: Long, width: Int) {
        if (first < width * 2 || first % width != 0L || blob < 0 || blob >= first / width - 1) {
            throw ZimFormatException("Content outside its cluster")
        }
    }

    /** [entry]'s content, up to [limit] bytes of it; longer than that is refused. */
    private fun content(entry: Entry, limit: Int): ByteArray {
        if (entry.mime >= MIME_DELETED) throw ZimFormatException("An entry with no content")
        plainRun(entry)?.let { (start, length) ->
            if (length > limit) throw ZimTooLargeException("$length bytes")
            val out = ByteArray(length.toInt())
            val stream = ZimStream(bytes, start, length)
            var read = 0
            while (read < out.size) {
                val r = stream.read(out, read, out.size - read)
                if (r < 0) throw ZimFormatException("Content cut short")
                read += r
            }
            return out
        }
        val at = clusterAt(entry.cluster)
        val kind = cache.bytes(at, 1)[0].toInt() and 0xFF
        val sink = BlobSink(entry.blob, if (kind and EXTENDED != 0) 8 else 4, limit)
        // Compressed data this much longer than what may come out of it is not a cluster.
        val input = ZimStream(bytes, at + 1, MAX_CLUSTER + MAX_CLUSTER / 4L)
        try {
            when (kind and COMPRESSION) {
                COMPRESSION_XZ -> Xz.decompressStream(input, sink, MAX_CLUSTER)
                COMPRESSION_ZSTD -> Zstd.decompressFrame(input, sink, MAX_CLUSTER.toLong())
                // Zlib and bzip2 were only in early versions of the format.
                else -> throw ZimFormatException("Compression ${kind and COMPRESSION} is not supported")
            }
        } catch (_: BlobDone) {
            return sink.result()
        } catch (e: ZimFormatException) {
            throw e
        } catch (e: ZimTooLargeException) {
            throw e
        } catch (e: IOException) {
            // A read that failed is a missing file, not a damaged one.
            throw if (input.failure != null) e else ZimFormatException(e.message.orEmpty(), e)
        }
        return sink.result()
    }

    /** Ends a decompression that has given its article. */
    private class BlobDone : RuntimeException() {
        override fun fillInStackTrace(): Throwable = this
    }

    /**
     * Picks item number [blob] out of a cluster as it decompresses: reads the
     * table at its start as far as that item, passes over what comes before
     * it, keeps it and throws [BlobDone] at its end.
     */
    private inner class BlobSink(private val blob: Long, private val width: Int, private val limit: Int) : OutputStream() {
        private val table = ByteArrayOutputStream()
        private val kept = ByteArrayOutputStream()
        private var tableNeeds = width.toLong()
        private var position = 0L
        private var start = -1L
        private var end = -1L
        private var first = -1L

        override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

        override fun write(b: ByteArray, off: Int, len: Int) {
            var at = off
            val stop = off + len
            while (at < stop) {
                if (start < 0) {
                    val count = minOf(stop - at.toLong(), tableNeeds - table.size()).toInt()
                    table.write(b, at, count)
                    at += count
                    position += count
                    if (table.size() >= tableNeeds) readTable()
                    if (start >= 0 && start == end) throw BlobDone()
                } else {
                    val here = position + (stop - at)
                    if (here > start) {
                        val from = at + maxOf(0, start - position).toInt()
                        val to = minOf(stop.toLong(), at + (end - position)).toInt()
                        kept.write(b, from, to - from)
                    }
                    at = stop
                    position = here
                    if (here >= end) throw BlobDone()
                }
            }
        }

        private fun readTable() {
            val data = table.toByteArray()
            if (first < 0) {
                first = offset(data, 0, width)
                checkBlob(first, blob, width)
                tableNeeds = (blob + 2) * width
                if (tableNeeds > MAX_CLUSTER) throw ZimFormatException("Too many items in a cluster")
                return
            }
            val from = offset(data, (blob * width).toInt(), width)
            val to = offset(data, ((blob + 1) * width).toInt(), width)
            if (from < first || to < from) throw ZimFormatException("Content outside its cluster")
            if (to - from > limit) throw ZimTooLargeException("${to - from} bytes")
            start = from
            end = to
        }

        fun result(): ByteArray {
            if (start < 0 || kept.size().toLong() != end - start) throw ZimFormatException("Content outside its cluster")
            return kept.toByteArray()
        }
    }

    companion object {
        private const val MAGIC = 72173914L

        /** The shortest header. Newer files' is eight bytes longer, for the place of the checksum. */
        private const val HEADER = 72
        private const val HEADER_WITH_CHECKSUM = 80

        private const val MIME_REDIRECT = 0xFFFF
        private const val MIME_LINK_TARGET = 0xFFFE
        private const val MIME_DELETED = 0xFFFD

        private const val COMPRESSION = 0x0F
        private const val EXTENDED = 0x10
        private const val COMPRESSION_XZ = 4
        private const val COMPRESSION_ZSTD = 5

        private const val ENTRY_USUAL = 512
        private const val ENTRY_MAX = 8 * 1024
        private const val MIME_LIST_MAX = 64 * 1024

        /** Clusters are made about 2 MB long, or as long as their one item. */
        private const val MAX_CLUSTER = 32 * 1024 * 1024
        private const val MAX_ARTICLE = 8 * 1024 * 1024
        private const val MAX_PICTURE = 6 * 1024 * 1024
        private const val MAX_METADATA = 64 * 1024
        private const val MAX_LISTING = 16 * 1024 * 1024
        private const val MAX_REDIRECTS = 8

        private const val MAX_QUERY = 100
        private const val MAX_LOOKUPS = 4000

        /** An older file's list has its pictures, styles and redirects in it too. */
        private const val MAX_DRAWS = 500
        private const val SPARE = 3
        private const val SCAN = 24L
        private const val SCAN_MAX = 400L

        /**
         * Opens the ZIM file in [bytes], which it then owns; on a failure
         * [bytes] is closed. Throws [ZimFormatException] for anything that is
         * not one.
         */
        fun open(bytes: ZimBytes): ZimFile = try {
            read(bytes)
        } catch (e: Throwable) {
            runCatching { bytes.close() }
            throw e
        }

        private fun read(bytes: ZimBytes): ZimFile {
            if (bytes.size < HEADER_WITH_CHECKSUM) throw ZimFormatException("Too short")
            val header = ZimBlockCache(bytes).bytes(0, HEADER_WITH_CHECKSUM)
            if (uint32(header, 0) != MAGIC) throw ZimFormatException("Not a ZIM file")
            val major = uint16(header, 4)
            if (major != 5 && major != 6) throw ZimFormatException("Format version $major")
            val entryCount = uint32(header, 24)
            val clusterCount = uint32(header, 28)
            val pathPointers = uint64(header, 32)
            val clusterPointers = uint64(header, 48)
            val mimeListAt = uint64(header, 56)
            if (entryCount == 0L || clusterCount == 0L) throw ZimFormatException("Empty")
            checkRun(bytes, pathPointers, entryCount * 8)
            checkRun(bytes, clusterPointers, clusterCount * 8)
            checkRun(bytes, mimeListAt, 1)
            // The checksum is the file's last 16 bytes: one that starts past
            // what is here means a download or a copy that stopped early.
            val checksumAt = uint64(header, HEADER)
            if (mimeListAt >= HEADER_WITH_CHECKSUM && (checksumAt < 0 || checksumAt > bytes.size)) {
                throw ZimFormatException("Cut short")
            }
            return ZimFile(
                bytes = bytes,
                major = major,
                minor = uint16(header, 6),
                entryCount = entryCount,
                clusterCount = clusterCount,
                pathPointers = pathPointers,
                titlePointers = uint64(header, 40),
                clusterPointers = clusterPointers,
                mimeListAt = mimeListAt,
                uuid = (8 until 24).joinToString("") { "%02x".format(Locale.ROOT, header[it]) },
            )
        }

        private fun checkRun(bytes: ZimBytes, at: Long, length: Long) {
            if (at < HEADER || at > bytes.size - length) throw ZimFormatException("A list outside the file")
        }

        private fun uint16(data: ByteArray, at: Int): Int =
            (data[at].toInt() and 0xFF) or ((data[at + 1].toInt() and 0xFF) shl 8)

        private fun uint32(data: ByteArray, at: Int): Long = uint16(data, at).toLong() or (uint16(data, at + 2).toLong() shl 16)

        /** Past 2^63 comes out negative, which every check refuses. */
        private fun uint64(data: ByteArray, at: Int): Long = uint32(data, at) or (uint32(data, at + 4) shl 32)

        private fun offset(data: ByteArray, at: Int, width: Int): Long =
            if (width == 8) uint64(data, at) else uint32(data, at)
    }
}
