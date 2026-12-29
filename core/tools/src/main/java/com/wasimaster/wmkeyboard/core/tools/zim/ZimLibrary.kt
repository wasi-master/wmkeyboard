package com.wasimaster.wmkeyboard.core.tools.zim

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import androidx.annotation.StringRes
import androidx.core.content.edit
import com.wasimaster.wmkeyboard.core.tools.WikiExplore
import com.wasimaster.wmkeyboard.core.tools.WikiTopic
import com.wasimaster.wmkeyboard.tools.R
import java.io.FileNotFoundException
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** One article of one of the [ZimLibrary]'s files. */
data class ZimArticleRef(val file: String, val path: String)

/**
 * The ZIM files the Wikipedia tool reads offline (#1589), picked with the
 * system's file picker.
 *
 * A file stays where the user put it. They run to tens of gigabytes, so
 * nothing is copied: what is kept here is the picked document's address, the
 * lasting read access Android gives with it, and what the file said about
 * itself. The address means nothing on another phone, so the list is in plain
 * preferences of its own, outside the settings, their backups and sync.
 *
 * A file is opened for each search or article and closed straight after. One
 * on an SD card that stays open gets the keyboard killed when the card is
 * taken out. It is opened again from scratch each time too, so one that was
 * moved, deleted or replaced, or that the app may no longer read, is an error
 * in the panel ([messageOf]) and nothing worse.
 *
 * Everything here but [files], [setEnabled], [move] and [remove] reads the
 * file or asks its provider, so it goes off the main thread.
 */
object ZimLibrary {

    @Serializable
    data class File(
        /** This list's own name for it: the same through a move and a newer edition. */
        val id: String,
        val uri: String,
        /** Whether the lasting access was taken for this list, and so is this list's to give back. */
        val held: Boolean,
        val enabled: Boolean = true,
        val fileName: String = "",
        val uuid: String = "",
        val title: String = "",
        val description: String = "",
        val language: String = "",
        val date: String = "",
        val creator: String = "",
        val license: String = "",
        val articles: Long = 0,
        val size: Long = 0,
    ) {
        /** What to call it: its own title, or the name it was saved under. */
        val label: String get() = title.ifEmpty { fileName.removeSuffix(".zim") }

        /** [label] and the day the file was made, for where an article came from. */
        val source: String get() = if (date.isEmpty()) label else "$label, $date"
    }

    /** An article a search found, and the file it is in. */
    data class Found(val article: ZimArticleRef, val title: String, val matched: String?, val source: String)

    /** An article and the file it is from. */
    class Opened(
        val ref: ZimArticleRef,
        val article: ZimArticle,
        val source: String,
        /** What the file says it is in, an ISO 639-3 code; blank when it does not say. */
        val language: String,
    )

    /** The file is gone, or the app may no longer read it. */
    class UnavailableException(cause: Throwable? = null) : IOException("The file cannot be opened", cause)

    /** The app that holds the file gives no lasting access to it. */
    class NoLastingAccessException(cause: Throwable? = null) : IOException("No lasting access", cause)

    /** The app that holds the file only sends it from start to end, as a cloud drive may. */
    class NotSeekableException : IOException("The file can only be read in order")

    /** Every file is off, or there are none. */
    class NoFilesException : IOException("No files")

    private const val PREFS = "zim_library"
    private const val KEY = "files"

    /** How many articles a search gives, over every file. */
    private const val RESULTS = 40
    private const val RESULTS_EACH = 8

    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(File.serializer())

    private val mutableChanges = MutableStateFlow(0)

    /** Goes up whenever [files] would answer differently. */
    val changes: StateFlow<Int> = mutableChanges.asStateFlow()

    /** The list as it is stored, and read: [files] is asked as often as at every key. */
    @Volatile
    private var last: Pair<String, List<File>>? = null

    /** The files in the order they are searched. Empty before the phone's first unlock. */
    fun files(context: Context): List<File> = runCatching {
        val stored = prefs(context).getString(KEY, null) ?: return@runCatching emptyList()
        last?.takeIf { it.first == stored }?.second
            ?: json.decodeFromString(serializer, stored).also { last = stored to it }
    }.getOrDefault(emptyList())

    /** Whether any file is there to search. */
    fun hasEnabled(context: Context): Boolean = files(context).any { it.enabled }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    private fun change(context: Context, how: (List<File>) -> List<File>) {
        val before = files(context)
        val after = how(before)
        if (after == before) return
        prefs(context).edit { putString(KEY, json.encodeToString(serializer, after)) }
        mutableChanges.update { it + 1 }
    }

    // --------------------------------------------------------------- list

    /**
     * Adds the file picked as [uri]. A file that is on the list already (the
     * same document, or the same edition in another place) takes its old
     * place there rather than a second one. Throws [IOException] when it is
     * not a file this can read, and then nothing is kept.
     */
    fun add(context: Context, uri: Uri): File {
        val address = uri.toString()
        val picked = take(context, uri)
        val known = files(context).firstOrNull { it.uri == address } ?: files(context).firstOrNull { it.uuid == picked.uuid }
        return put(context, known, picked)
    }

    /**
     * Puts the file picked as [uri] in the place of [id], for a newer edition
     * or one that was moved. The old file is not touched. As [add] otherwise.
     */
    fun replace(context: Context, id: String, uri: Uri): File {
        val picked = take(context, uri)
        return put(context, files(context).firstOrNull { it.id == id }, picked)
    }

    /** Keeps [picked], in the place of [known] when there is one. */
    private fun put(context: Context, known: File?, picked: File): File {
        // Access this list took for the same document before is still its own.
        val taken = picked.held || files(context).any { it.uri == picked.uri && it.held }
        val file = picked.copy(id = known?.id ?: picked.id, enabled = known?.enabled ?: true, held = taken)
        var dropped: List<File> = emptyList()
        change(context) { all ->
            val (same, rest) = all.partition { it.id != file.id && it.uri == file.uri }
            dropped = same + all.filter { it.id == file.id }
            if (known == null || rest.none { it.id == file.id }) rest + file else rest.map { if (it.id == file.id) file else it }
        }
        dropped.filter { it.uri != file.uri }.forEach { release(context, it) }
        return file
    }

    /** Takes [id] off the list and gives back the access to it. The file itself stays where it is. */
    fun remove(context: Context, id: String) {
        val file = files(context).firstOrNull { it.id == id } ?: return
        change(context) { all -> all.filterNot { it.id == id } }
        release(context, file)
    }

    fun setEnabled(context: Context, id: String, enabled: Boolean) =
        change(context) { all -> all.map { if (it.id == id) it.copy(enabled = enabled) else it } }

    /** Moves [id] up the list, or down it for a positive [by]. */
    fun move(context: Context, id: String, by: Int) = change(context) { all ->
        val from = all.indexOfFirst { it.id == id }
        if (from < 0) return@change all
        all.toMutableList().apply { add((from + by).coerceIn(0, lastIndex), removeAt(from)) }
    }

    /**
     * What is wrong with each file that cannot be read, by its id. A file
     * that was replaced where it lies (a sync app or a downloader wrote the
     * newer one over it) has its details read again on the way.
     */
    fun check(context: Context): Map<String, Throwable> {
        val problems = HashMap<String, Throwable>()
        for (file in files(context)) {
            try {
                reading(context, Uri.parse(file.uri)) { zim, size ->
                    if (zim.uuid != file.uuid || size != file.size) {
                        val now = zim.info()
                        change(context) { all -> all.map { if (it.id == file.id) it.describedBy(now) else it } }
                    }
                }
            } catch (e: IOException) {
                problems[file.id] = e
            }
        }
        return problems
    }

    /** Takes lasting access to [uri] and reads what the file says about itself; on a failure gives the access back. */
    private fun take(context: Context, uri: Uri): File {
        val resolver = context.contentResolver
        val had = runCatching { resolver.persistedUriPermissions.any { it.uri == uri && it.isReadPermission } }.getOrDefault(false)
        if (!had) {
            try {
                resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: SecurityException) {
                throw NoLastingAccessException(e)
            }
        }
        val file = File(id = UUID.randomUUID().toString(), uri = uri.toString(), held = !had, fileName = nameOf(context, uri))
        return try {
            file.describedBy(reading(context, uri) { zim, _ -> zim.info() })
        } catch (e: IOException) {
            release(context, file)
            throw e
        }
    }

    private fun File.describedBy(info: ZimFile.Info) = copy(
        uuid = info.uuid,
        title = info.title.take(MAX_TEXT),
        description = info.description.take(MAX_TEXT),
        language = info.language.take(MAX_TEXT),
        date = info.date.take(MAX_TEXT),
        creator = info.creator.take(MAX_TEXT),
        license = info.license.take(MAX_TEXT),
        articles = info.articles,
        size = info.size,
    )

    private fun release(context: Context, file: File) {
        if (!file.held) return
        runCatching {
            context.contentResolver.releasePersistableUriPermission(Uri.parse(file.uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun nameOf(context: Context, uri: Uri): String = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { row ->
            if (row.moveToFirst()) row.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')

    // ------------------------------------------------------------ reading

    /**
     * The articles whose title starts with [query], the files in their order.
     * A file that cannot be read is passed over while another can be; when
     * none can, the first one's error is thrown. Throws [NoFilesException]
     * with no file to look in.
     */
    fun search(context: Context, query: String, alive: () -> Boolean): List<Found> {
        val files = files(context).filter { it.enabled }
        if (files.isEmpty()) throw NoFilesException()
        val each = maxOf(RESULTS / files.size, RESULTS_EACH)
        val found = ArrayList<Found>()
        val problems = ArrayList<IOException>()
        for (file in files) {
            if (!alive()) break
            try {
                found += reading(context, Uri.parse(file.uri)) { zim, _ -> zim.search(query, each, alive) }
                    .map { Found(ZimArticleRef(file.id, it.path), it.title, it.matched, file.source) }
            } catch (e: IOException) {
                problems += e
            }
        }
        if (problems.size == files.size) throw problems.first()
        return found
    }

    /** Reads [ref], with up to [maxLinks] of its links. */
    fun open(context: Context, ref: ZimArticleRef, maxLinks: Int): Opened {
        val file = files(context).firstOrNull { it.id == ref.file } ?: throw UnavailableException()
        return reading(context, Uri.parse(file.uri)) { zim, _ ->
            val page = zim.page(ref.path)
            Opened(ZimArticleRef(file.id, page.path), ZimArticle.read(page, zim.linksNameNamespace, maxLinks), file.source, file.language)
        }
    }

    /** What the file [id] can be asked for in Explore (#2023). */
    fun topics(context: Context, id: String): List<WikiTopic> {
        val file = files(context).firstOrNull { it.id == id } ?: throw UnavailableException()
        return reading(context, Uri.parse(file.uri)) { zim, _ -> ZimExplore(zim).topics() }
    }

    /** An article of the file [id] at random, about [topic]. */
    fun random(context: Context, id: String, topic: WikiTopic): ZimArticleRef {
        val file = files(context).firstOrNull { it.id == id } ?: throw UnavailableException()
        val path = reading(context, Uri.parse(file.uri)) { zim, _ -> ZimExplore(zim).random(topic) }
        return ZimArticleRef(id, path ?: throw WikiExplore.NothingException())
    }

    /** The bytes of the picture at [path] in the file [file], for an article's pictures (#1775). */
    fun picture(context: Context, file: String, path: String): ByteArray {
        val known = files(context).firstOrNull { it.id == file } ?: throw UnavailableException()
        return reading(context, Uri.parse(known.uri)) { zim, _ -> zim.picture(path) }
    }

    /**
     * What to tell the user about [error], or null when it is not one of
     * this library's.
     */
    @StringRes
    fun messageOf(error: Throwable): Int? = when (error) {
        is NoFilesException -> R.string.core_tools_zim_none
        is NoLastingAccessException -> R.string.core_tools_zim_no_lasting_access
        is NotSeekableException -> R.string.core_tools_zim_not_seekable
        is ZimNotFoundException -> R.string.core_tools_zim_not_found
        is ZimTooLargeException -> R.string.core_tools_zim_too_large
        is ZimFormatException -> R.string.core_tools_zim_damaged
        is UnavailableException -> R.string.core_tools_zim_unavailable
        else -> null
    }

    /**
     * Opens [uri], hands it and its length to [block] and closes it. Every
     * failure comes out as one of the [IOException]s [messageOf] knows,
     * running out of memory and a fault in the reader included: the file is
     * somebody else's, and the keyboard has to outlive whatever is in it.
     */
    private fun <T> reading(context: Context, uri: Uri, block: (ZimFile, Long) -> T): T {
        val bytes = openBytes(context, uri)
        return try {
            ZimFile.open(bytes).use { block(it, bytes.size) }
        } catch (e: OutOfMemoryError) {
            throw ZimTooLargeException("Out of memory: ${e.message}")
        } catch (e: RuntimeException) {
            throw ZimFormatException("Unreadable", e)
        }
    }

    private fun openBytes(context: Context, uri: Uri): DescriptorBytes {
        val descriptor = try {
            context.contentResolver.openFileDescriptor(uri, "r")
        } catch (e: FileNotFoundException) {
            throw UnavailableException(e)
        } catch (e: RuntimeException) {
            // The access is gone (a SecurityException), or whatever else the app holding the file threw.
            throw UnavailableException(e)
        } ?: throw UnavailableException()
        return try {
            val stat = Os.fstat(descriptor.fileDescriptor)
            if (!OsConstants.S_ISREG(stat.st_mode)) throw NotSeekableException()
            DescriptorBytes(descriptor, stat.st_size)
        } catch (e: ErrnoException) {
            runCatching { descriptor.close() }
            throw UnavailableException(e)
        } catch (e: IOException) {
            runCatching { descriptor.close() }
            throw e
        }
    }

    /**
     * An open file, read with `pread`: from any place, without a position of
     * its own. A `FileChannel` would close itself under a thread that was
     * interrupted.
     */
    private class DescriptorBytes(private val descriptor: ParcelFileDescriptor, override val size: Long) : ZimBytes {
        override fun read(position: Long, into: ByteArray, offset: Int, length: Int): Int = try {
            Os.pread(descriptor.fileDescriptor, into, offset, length, position)
        } catch (e: ErrnoException) {
            throw if (e.errno == OsConstants.ESPIPE) NotSeekableException() else UnavailableException(e)
        }

        override fun close() = descriptor.close()
    }

    private const val MAX_TEXT = 200
}
