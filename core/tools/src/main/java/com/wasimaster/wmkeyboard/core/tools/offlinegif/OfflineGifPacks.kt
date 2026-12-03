package com.wasimaster.wmkeyboard.core.tools.offlinegif

import android.database.DatabaseErrorHandler
import android.database.SQLException
import android.database.sqlite.SQLiteDatabase
import android.graphics.BitmapFactory
import android.os.StatFs
import com.wasimaster.wmkeyboard.core.tools.GifItem
import com.wasimaster.wmkeyboard.core.tools.GifItemJson
import com.wasimaster.wmkeyboard.core.tools.GifSaving
import com.wasimaster.wmkeyboard.core.tools.GifSource
import com.wasimaster.wmkeyboard.core.tools.GifSources
import com.wasimaster.wmkeyboard.core.tools.MediaCategory
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.zip.ZipFile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

/**
 * GIF packs kept on the device, for a GIF panel that works with no network at
 * all ([GifSource.OFFLINE]).
 *
 * The format is CleverKeys' offline GIF pack, so the packs published at
 * [PACKS_PAGE] import as they are: a zip holding `manifest.json`
 * (`pack_id`, `name`, `gif_count`), `pack.db` (SQLite: `gifs` with
 * `gif_id`, `width`, `height`, `search_text`, plus `categories` and
 * `gif_category_map`), and the images under `full/<id / 1000>/<id>.webp`
 * (animated) and `thumbs/…` (80 px stills). A `.gif` in `full/` is taken too.
 *
 * A pack can also be the user's own pictures ([importImages]): a zip, or a
 * pick of loose files, of plain `.gif` and animated `.webp` files. It gets a
 * `pack.db` of the same schema written here, the words of each file name as
 * its search text, and each sub-folder as a category. Every file keeps its
 * own extension, so a GIF is sent as `image/gif`. A GIF made from a video
 * joins such a pack one at a time ([addGif]).
 *
 * One pack is the keyboard's own ([SAVED_PACK_ID]): the online GIFs saved from
 * the panel's long-press menu or with a favourite (#1640). It is kept in the
 * same format, with a table more ([saveGif]) for where each GIF came from.
 *
 * Only a GIF with an animated file is kept. The thumbnail-only packs carry
 * nothing that can be sent, only an 80 px still of it, so a pack that is all
 * thumbnails is refused ([ImportResult.PreviewsOnly]) rather than installed
 * as a grid that does nothing when tapped. The stills are not kept either: the
 * grid previews with the animated file, as it does for the user's stickers.
 *
 * Each pack lives in `filesDir/gif_packs/<pack_id>/` with its `pack.db`
 * trimmed to the GIFs it really has, so a search never offers a file that is
 * not there. Process-wide: the keyboard searches and the settings page
 * imports, and they are one process.
 */
object OfflineGifPacks {

    /** CleverKeys' release of offline GIF packs. */
    const val PACKS_PAGE = "https://github.com/tribixbite/CleverKeys/releases/tag/CleverKeys-GIF"

    private const val DIR_NAME = "gif_packs"
    private const val MANIFEST = "manifest.json"
    private const val DATABASE = "pack.db"

    /** The two entries every pack has, for telling one from its entry names alone. */
    const val MANIFEST_NAME = MANIFEST
    const val DATABASE_NAME = DATABASE
    private const val ITEM_PREFIX = "offline:"
    private const val SPACE_MARGIN_BYTES = 32L * 1024 * 1024

    // Built on first use: each compiled Regex holds native ICU sets for the
    // life of the process, about 56 KB across this file's patterns.
    // No leading dot: `..` is the folder above the packs, which replacing a
    // pack of that name would delete, and `.<id>.part` is one being built.
    private val PACK_ID by lazy { Regex("[A-Za-z0-9_-][A-Za-z0-9._-]{0,63}") }
    private val FULL_ENTRY by lazy { Regex("""full/(?:\d+/)?(\d+)\.(webp|gif)""", RegexOption.IGNORE_CASE) }

    /** The extensions a picture of the user's own can come as, in the order a pack's file is looked for. */
    private val IMAGE_EXTENSIONS = listOf("webp", "gif")

    private val json = Json { ignoreUnknownKeys = true }

    data class Pack(val id: String, val name: String, val gifCount: Int, val sizeBytes: Long)

    sealed interface ImportResult {
        /** [added] is how many GIFs this import brought, which for a pack added to is fewer than it holds. */
        data class Imported(val pack: Pack, val added: Int = pack.gifCount) : ImportResult

        /** A thumbnail pack: stills to look at, nothing to send. */
        data class PreviewsOnly(val name: String) : ImportResult
        data object NoSpace : ImportResult
        data object NotAPack : ImportResult

        /** Pictures were offered, but none of them was a GIF or WebP that could be read. */
        data object NoPictures : ImportResult
    }

    @Volatile
    private var root: File? = null

    @Volatile
    private var cached: List<Pack>? = null

    /** The GIFs of the keyboard's own pack by [GifSaving.key], read on first use; null until then. */
    @Volatile
    private var saved: Map<String, Saved>? = null

    /**
     * A broken database is only an error. Android's own handler would delete
     * it, and opening it for writing would then go on with an empty one.
     */
    private val keepBroken = DatabaseErrorHandler { }

    /** Open read-only handles, one per pack, kept for the next search. */
    private val databases = HashMap<String, SQLiteDatabase>()

    /**
     * Points the store at the app's files. Idempotent; the keyboard and the
     * settings screen both call it, whichever comes first.
     */
    fun attach(filesDir: File) {
        val next = File(filesDir, DIR_NAME)
        if (next == root) return
        synchronized(databases) {
            if (next == root) return
            // Before anything can be added: every add attaches first, and waits here.
            removeCutShort(next)
            root = next
            cached = null
            saved = null
            databases.values.forEach { it.close() }
            databases.clear()
        }
    }

    /**
     * Deletes what adding a single GIF left half done when the app was closed
     * in the middle of it. A folder that isn't a pack yet starts with a dot,
     * which no pack's id can ([PACK_ID]), so a pack from "cats.new.part.zip"
     * is not taken for one.
     */
    private fun removeCutShort(base: File) {
        for (dir in base.listFiles().orEmpty()) {
            if (!dir.isDirectory) continue
            if (dir.name.startsWith('.') && dir.name.endsWith(NEW_PACK_SUFFIX)) {
                dir.deleteRecursively()
            } else {
                File(dir, PENDING_PICTURE).delete()
                File(dir, "$MANIFEST.part").delete()
            }
        }
    }

    /** Whether any pack is installed, for the GIF panel's source list. */
    val hasPacks: Boolean get() = packs().isNotEmpty()

    fun packs(): List<Pack> {
        cached?.let { return it }
        val dir = root ?: return emptyList()
        return scan(dir).also { cached = it }
    }

    private fun scan(dir: File): List<Pack> =
        dir.listFiles { file -> file.isDirectory && PACK_ID.matches(file.name) }
            .orEmpty()
            .mapNotNull { readPack(it) }
            .sortedBy { it.name.lowercase() }

    private fun readPack(dir: File): Pack? {
        val db = File(dir, DATABASE)
        val manifest = runCatching { json.parseToJsonElement(File(dir, MANIFEST).readText()) as JsonObject }
            .getOrNull() ?: return null
        if (!db.isFile) return null
        val name = manifest["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: dir.name
        val count = manifest["gif_count"]?.jsonPrimitive?.intOrNull ?: 0
        val size = dir.walkBottomUp().filter { it.isFile }.sumOf { it.length() }
        return Pack(dir.name, name, count, size)
    }

    /**
     * Whether [zip] is a GIF pack at all — its manifest names a pack and a
     * database sits beside it — so an importer that sees many kinds of zip can
     * ask before handing it over.
     */
    fun isPack(zip: ZipFile): Boolean = zip.getEntry(MANIFEST) != null && zip.getEntry(DATABASE) != null &&
        runCatching { manifestOf(zip)["pack_id"] }.getOrNull() != null

    private fun manifestOf(zip: ZipFile): JsonObject =
        zip.getInputStream(zip.getEntry(MANIFEST)).use { input ->
            json.parseToJsonElement(input.readBytes().decodeToString()) as JsonObject
        }

    /**
     * Installs the pack in [zipFile], replacing one with the same `pack_id`.
     * Nothing is visible until the whole pack is in place: it is unpacked
     * beside the others and renamed in at the end.
     */
    @Synchronized
    fun import(filesDir: File, zipFile: File): ImportResult {
        attach(filesDir)
        val base = root!!.apply { mkdirs() }
        ZipFile(zipFile).use { zip ->
            if (!isPack(zip)) return ImportResult.NotAPack
            val manifest = manifestOf(zip)
            // The keyboard's own pack is never replaced by one from a file.
            val id = manifest["pack_id"]?.jsonPrimitive?.content?.takeIf { PACK_ID.matches(it) && it != SAVED_PACK_ID }
                ?: return ImportResult.NotAPack
            val name = manifest["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: id
            val animated = zip.entries().asSequence().filter { !it.isDirectory && FULL_ENTRY.matches(it.name) }.toList()
            if (animated.isEmpty()) return ImportResult.PreviewsOnly(name)
            val needed = animated.sumOf { it.size.coerceAtLeast(0) } + zip.getEntry(DATABASE).size
            if (StatFs(base.path).availableBytes < needed + SPACE_MARGIN_BYTES) return ImportResult.NoSpace

            val staging = File(base, ".$id.part").apply { deleteRecursively() }
            try {
                staging.mkdirs()
                copyEntry(zip, MANIFEST, File(staging, MANIFEST))
                copyEntry(zip, DATABASE, File(staging, DATABASE))
                val ids = HashSet<Long>(animated.size)
                for (entry in animated) {
                    val match = FULL_ENTRY.matchEntire(entry.name)!!.groupValues
                    val gifId = match[1].toLong()
                    // Our own path from the id, never the entry's name: a
                    // crafted `full/../../x.webp` cannot match FULL_ENTRY, but
                    // the file lands where fileOf() will look regardless.
                    zip.getInputStream(entry).use { input ->
                        fullFile(staging, gifId, match[2].lowercase()).apply { parentFile?.mkdirs() }
                            .outputStream().use { input.copyTo(it) }
                    }
                    ids += gifId
                }
                val kept = trimTo(File(staging, DATABASE), ids)
                if (kept == 0) return ImportResult.PreviewsOnly(name)
                // The count the panel shows is what is really here.
                File(staging, MANIFEST).writeText(JsonObject(manifest + ("gif_count" to JsonPrimitive(kept))).toString())
                close(id)
                val target = File(base, id)
                target.deleteRecursively()
                if (!staging.renameTo(target)) throw IOException("could not move the pack into place")
                cached = null
                return ImportResult.Imported(readPack(target)!!)
            } finally {
                staging.deleteRecursively()
            }
        }
    }

    /** One picture offered for a pack of the user's own: where it sits in the zip or the pick, and how to read it. */
    class ImageSource(val path: String, val size: Long, val open: () -> InputStream)

    /** Files any zip of pictures may carry beside them, passed over without making it something else. */
    private val IGNORABLE_LEAF by lazy {
        Regex("""(?i)^(\..*|thumbs\.db|desktop\.ini|(readme|license|licence|credits|notice)([._-].*)?)$""")
    }

    private fun ignorable(path: String): Boolean =
        path.startsWith("__MACOSX/") || IGNORABLE_LEAF.matches(path.substringAfterLast('/'))

    /** Whether [path] is a picture a pack of the user's own can hold: a `.gif` or a `.webp`. */
    fun isImageName(path: String): Boolean =
        path.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS && !ignorable(path)

    /**
     * Whether a zip with these entries is a pack of the user's own pictures.
     * [lenient] is the GIF pack screen's import, which takes a zip holding any
     * GIF or WebP and passes over its other files. Anywhere else only a zip of
     * nothing but `.gif` files counts: a zip of WebP pictures is as likely a
     * sticker pack's, and one with other files in it is not clearly a GIF pack.
     */
    fun isImageArchive(entryNames: List<String>, lenient: Boolean): Boolean {
        val files = entryNames.filter { !it.endsWith('/') && !ignorable(it) }
        if (files.isEmpty()) return false
        return if (lenient) files.any(::isImageName) else files.all { it.endsWith(".gif", ignoreCase = true) }
    }

    /**
     * The id a pack of the user's own named [name] is kept under. Prefixed so
     * it never replaces a CleverKeys pack; a name with no Latin letters or
     * digits in it is told apart by its hash.
     */
    fun ownPackId(name: String): String {
        val slug = name.lowercase().replace(Regex("[^a-z0-9._-]+"), "-").trim('-', '.').take(OWN_SLUG_LENGTH)
        return OWN_PREFIX + slug.ifEmpty { Integer.toHexString(name.hashCode()) }
    }

    /** [importImages] for a zip of pictures, the pack named [name] (the zip's own name, as a rule). */
    fun importImageZip(filesDir: File, zipFile: File, name: String): ImportResult = ZipFile(zipFile).use { zip ->
        val sources = zip.entries().asSequence()
            .filter { !it.isDirectory && isImageName(it.name) }
            .map { entry -> ImageSource(entry.name, entry.size) { zip.getInputStream(entry) } }
            .toList()
        importImages(filesDir, ownPackId(name), name, sources)
    }

    /**
     * Makes a pack named [name] of [images], the user's own GIF and WebP
     * files. A pack already kept as [id] is replaced, or with [append] added
     * to, which is how loose files picked on their own gather in one pack.
     * Each file's name gives its search words, and its first folder its
     * category (below one folder every file shares, which is what zipping a
     * folder adds). A file that does not read as a picture is left out.
     * Nothing is visible until a new pack is whole: it is built beside the
     * others and renamed in at the end, as [import] does.
     */
    @Synchronized
    fun importImages(
        filesDir: File,
        id: String,
        name: String,
        images: List<ImageSource>,
        append: Boolean = false,
    ): ImportResult {
        attach(filesDir)
        val base = root!!.apply { mkdirs() }
        if (!PACK_ID.matches(id) || id == SAVED_PACK_ID) return ImportResult.NotAPack
        val pictures = images.filter { isImageName(it.path) }.sortedBy { it.path.lowercase() }
        if (pictures.isEmpty()) return ImportResult.NoPictures
        val needed = pictures.sumOf { it.size.coerceAtLeast(0) }
        if (StatFs(base.path).availableBytes < needed + SPACE_MARGIN_BYTES) return ImportResult.NoSpace
        val target = File(base, id)
        val adding = append && File(target, DATABASE).isFile && File(target, MANIFEST).isFile
        close(id)
        val dir = if (adding) target else File(base, ".$id.part").apply { deleteRecursively(); mkdirs() }
        val written = ArrayList<File>()
        var finished = false
        try {
            val (added, total) = SQLiteDatabase.openOrCreateDatabase(File(dir, DATABASE), null).use { db ->
                if (!adding) createTables(db)
                val added = writePictures(db, dir, pictures, written)
                added to db.rawQuery("SELECT COUNT(*) FROM gifs", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
            }
            if (added == 0) return ImportResult.NoPictures
            val manifest = mapOf(
                "pack_id" to JsonPrimitive(id),
                "name" to JsonPrimitive(name),
                "gif_count" to JsonPrimitive(total),
                "own" to JsonPrimitive(true),
            )
            File(dir, MANIFEST).writeText(JsonObject(manifest).toString())
            if (!adding) {
                target.deleteRecursively()
                if (!dir.renameTo(target)) throw IOException("could not move the pack into place")
            }
            cached = null
            finished = true
            return ImportResult.Imported(readPack(target)!!, added)
        } finally {
            // A pack added to keeps what it had; only this import's files go.
            if (!adding) dir.deleteRecursively() else if (!finished) written.forEach { it.delete() }
        }
    }

    /**
     * A finished GIF, or animated WebP, for [addGif]. [title] gives its search
     * words, and [write] writes the whole file, which is [bytes] long.
     */
    class NewGif(val title: String, val bytes: Long, val durationMs: Int, val write: (OutputStream) -> Unit)

    /**
     * Adds [gif] to the pack of the user's own kept as [id], which is made,
     * called [name], when there is none yet (#1652).
     *
     * All of it or none: the file is written under another name and takes its
     * place inside the database's own transaction, so a GIF is listed only
     * once its whole file is there. If writing or the database fails, or
     * [NewGif.write] throws to stop it, nothing is added and what the pack had
     * is as it was. Throws an [IOException] or [SQLException] when it fails,
     * and whatever [NewGif.write] does.
     */
    @Synchronized
    fun addGif(filesDir: File, id: String, name: String, gif: NewGif): ImportResult {
        attach(filesDir)
        val base = root!!.apply { mkdirs() }
        if (!PACK_ID.matches(id) || id == SAVED_PACK_ID) return ImportResult.NotAPack
        if (StatFs(base.path).availableBytes < gif.bytes + SPACE_MARGIN_BYTES) return ImportResult.NoSpace
        close(id)
        val target = File(base, id)
        // The database alone says there is a pack: a lost manifest is written again here.
        val adding = File(target, DATABASE).isFile
        val dir = if (adding) target else File(base, ".$id$NEW_PACK_SUFFIX").apply { deleteRecursively(); mkdirs() }
        val pending = File(dir, PENDING_PICTURE)
        val nextManifest = File(dir, "$MANIFEST.part")
        var placed: File? = null
        var listed = false
        try {
            writeSynced(pending, gif.write)
            // A GIF, or an animated WebP made in its place (#1652), each kept under its own extension.
            val type = pictureType(pending)
            if (pending.length() != gif.bytes || type == null) return ImportResult.NoPictures
            val size = sizeOf(pending) ?: return ImportResult.NoPictures
            SQLiteDatabase.openOrCreateDatabase(File(dir, DATABASE).path, null, keepBroken).use { db ->
                db.beginTransaction()
                try {
                    createTables(db)
                    val gifId = numberFrom(db, "SELECT COALESCE(MAX(gif_id), 0) FROM gifs") + 1
                    db.execSQL(
                        "INSERT INTO gifs (gif_id, width, height, duration_ms, file_size, search_text) VALUES (?, ?, ?, ?, ?, ?)",
                        arrayOf<Any>(gifId, size.first, size.second, gif.durationMs, gif.bytes, searchWords(gif.title)),
                    )
                    val total = numberFrom(db, "SELECT COUNT(*) FROM gifs")
                    val manifest = mapOf(
                        "pack_id" to JsonPrimitive(id),
                        "name" to JsonPrimitive(name),
                        "gif_count" to JsonPrimitive(total),
                        "own" to JsonPrimitive(true),
                    )
                    writeSynced(nextManifest) { it.write(JsonObject(manifest).toString().encodeToByteArray()) }
                    // An add or import cut short may have left a file here, as either type.
                    IMAGE_EXTENSIONS.forEach { fullFile(dir, gifId, it).delete() }
                    val picture = fullFile(dir, gifId, type)
                    picture.parentFile?.mkdirs()
                    placed = picture
                    move(pending, picture)
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                // Committed, so from here on the file stays.
                listed = true
            }
            if (adding) {
                // Only the count and the name are at stake now, and the next add puts them right.
                nextManifest.renameTo(File(dir, MANIFEST))
            } else {
                move(nextManifest, File(dir, MANIFEST))
                target.deleteRecursively()
                move(dir, target)
            }
            return ImportResult.Imported(readPack(target) ?: throw IOException("the pack cannot be read"), added = 1)
        } finally {
            pending.delete()
            nextManifest.delete()
            if (!listed) placed?.delete()
            if (!adding) dir.deleteRecursively()
            cached = null
        }
    }

    private fun numberFrom(db: SQLiteDatabase, query: String): Long =
        db.rawQuery(query, null).use { if (it.moveToFirst()) it.getLong(0) else 0L }

    /** CleverKeys' three tables, with the columns its packs have. */
    private fun createTables(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS categories (category_id INTEGER PRIMARY KEY, name TEXT, icon TEXT, sort_order INTEGER)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS gifs (gif_id INTEGER PRIMARY KEY, width INTEGER, height INTEGER, " +
                "duration_ms INTEGER, file_size INTEGER, pack_id INTEGER, search_text TEXT, created_at INTEGER)",
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS gif_category_map (category_id INTEGER, gif_id INTEGER, " +
                "PRIMARY KEY (category_id, gif_id))",
        )
    }

    /**
     * Copies [pictures] into [dir] under the next free ids and adds a row for
     * each that reads as a picture. Every file written goes into [written], for
     * the caller to take away again if the import fails. Returns how many were added.
     */
    private fun writePictures(
        db: SQLiteDatabase,
        dir: File,
        pictures: List<ImageSource>,
        written: MutableList<File>,
    ): Int {
        val shared = sharedFolder(pictures.map { it.path })
        val categories = HashMap<String, Long>()
        db.rawQuery("SELECT category_id, name FROM categories", null).use { cursor ->
            while (cursor.moveToNext()) categories[cursor.getString(1).orEmpty().lowercase()] = cursor.getLong(0)
        }
        var nextCategory = (categories.values.maxOrNull() ?: 0L) + 1
        var nextId = db.rawQuery("SELECT COALESCE(MAX(gif_id), 0) FROM gifs", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        } + 1
        var added = 0
        db.beginTransaction()
        try {
            for (picture in pictures) {
                val extension = picture.path.substringAfterLast('.').lowercase()
                // Our own path from the id, never the entry's name.
                val file = fullFile(dir, nextId, extension).apply { parentFile?.mkdirs() }
                picture.open().use { input -> file.outputStream().use { input.copyTo(it) } }
                written += file
                val size = sizeOf(file)
                if (size == null) {
                    file.delete()
                    continue
                }
                val relative = picture.path.removePrefix(shared)
                val folder = relative.substringBeforeLast('/', "").substringBefore('/').trim()
                val text = listOf(searchWords(relative.substringAfterLast('/').substringBeforeLast('.')), searchWords(folder))
                    .filter { it.isNotEmpty() }
                    .joinToString(" ")
                db.execSQL(
                    "INSERT INTO gifs (gif_id, width, height, file_size, search_text) VALUES (?, ?, ?, ?, ?)",
                    arrayOf<Any>(nextId, size.first, size.second, file.length(), text),
                )
                if (folder.isNotEmpty()) {
                    val categoryId = categories.getOrPut(folder.lowercase()) {
                        val newId = nextCategory++
                        db.execSQL(
                            "INSERT INTO categories (category_id, name, sort_order) VALUES (?, ?, ?)",
                            arrayOf<Any>(newId, folder, newId),
                        )
                        newId
                    }
                    db.execSQL(
                        "INSERT OR IGNORE INTO gif_category_map (category_id, gif_id) VALUES (?, ?)",
                        arrayOf<Any>(categoryId, nextId),
                    )
                }
                nextId++
                added++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return added
    }

    /** The one folder every path sits in, with its slash, or "" when they do not share one. */
    private fun sharedFolder(paths: List<String>): String {
        val first = paths.firstOrNull()?.substringBefore('/', "").orEmpty()
        if (first.isEmpty()) return ""
        return if (paths.all { it.startsWith("$first/") }) "$first/" else ""
    }

    /** A file or folder name as search words: `catDance_02` reads `cat dance 02`. */
    internal fun searchWords(name: String): String =
        name.replace(CAMEL_HUMP, "$1 $2").lowercase()
            .split(NOT_A_WORD)
            .filter { it.isNotEmpty() }
            .joinToString(" ")

    private val CAMEL_HUMP by lazy { Regex("([a-z])([A-Z])") }
    private val NOT_A_WORD by lazy { Regex("[^\\p{L}\\p{N}]+") }

    /** A picture's width and height, read from its header without decoding it; null when it is not one. */
    private fun sizeOf(file: File): Pair<Int, Int>? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeFile(file.path, options) }
        if (options.outWidth > 0 && options.outHeight > 0) return options.outWidth to options.outHeight
        return headerSize(file)
    }

    /**
     * The size a GIF or an extended WebP states in its header, for a decoder
     * that says nothing (an animated WebP on an older Android): a GIF's logical
     * screen, a `VP8X` chunk's canvas.
     */
    private fun headerSize(file: File): Pair<Int, Int>? {
        val head = ByteArray(HEADER_BYTES)
        val read = file.inputStream().use { it.read(head) }
        fun byte(at: Int) = head[at].toInt() and 0xFF
        fun ascii(from: Int, length: Int) = String(head, from, length, Charsets.US_ASCII)
        val size = when {
            read >= 10 && ascii(0, 4) == "GIF8" -> (byte(6) or (byte(7) shl 8)) to (byte(8) or (byte(9) shl 8))
            read >= 30 && ascii(0, 4) == "RIFF" && ascii(8, 8) == "WEBPVP8X" ->
                (1 + (byte(24) or (byte(25) shl 8) or (byte(26) shl 16))) to
                    (1 + (byte(27) or (byte(28) shl 8) or (byte(29) shl 16)))
            else -> return null
        }
        return size.takeIf { it.first > 0 && it.second > 0 }
    }

    private const val HEADER_BYTES = 30
    private const val OWN_PREFIX = "own-"
    private const val OWN_SLUG_LENGTH = 60

    private fun copyEntry(zip: ZipFile, name: String, target: File) {
        zip.getInputStream(zip.getEntry(name)).use { input -> target.outputStream().use { input.copyTo(it) } }
    }

    /** Drops every row in [db] that has no animated file, and returns how many remain. */
    private fun trimTo(db: File, ids: Set<Long>): Int {
        val database = SQLiteDatabase.openDatabase(db.path, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            val missing = ArrayList<Long>()
            database.rawQuery("SELECT gif_id FROM gifs", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val gifId = cursor.getLong(0)
                    if (gifId !in ids) missing += gifId
                }
            }
            database.beginTransaction()
            try {
                for (gifId in missing) {
                    val args = arrayOf<Any>(gifId)
                    database.execSQL("DELETE FROM gifs WHERE gif_id = ?", args)
                    runCatching { database.execSQL("DELETE FROM gif_category_map WHERE gif_id = ?", args) }
                }
                database.setTransactionSuccessful()
            } finally {
                database.endTransaction()
            }
            return database.rawQuery("SELECT COUNT(*) FROM gifs", null).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }
        } finally {
            database.close()
        }
    }

    @Synchronized
    fun delete(id: String) {
        val base = root ?: return
        if (!PACK_ID.matches(id)) return
        close(id)
        File(base, id).deleteRecursively()
        cached = null
        if (id == SAVED_PACK_ID) forgetSaved()
    }

    // ---- GIFs saved one at a time ----

    /** The keyboard's own pack. The imports refuse this id, so none can make or replace it. */
    const val SAVED_PACK_ID = "saved-gifs"

    private const val SAVED_ITEM_PREFIX = "$ITEM_PREFIX$SAVED_PACK_ID:"

    /**
     * One GIF of the keyboard's own pack: its id there, and the online GIF it
     * was saved from. Null for one this version cannot read, such as a source
     * a newer one added. It still counts, shows and can be removed.
     */
    private class Saved(val gifId: Long, val item: GifItem?)

    /** What [saveGif] did. */
    enum class SaveResult {
        SAVED,

        /** It is there already, and was left as it is. */
        ALREADY_SAVED,
        NO_SPACE,

        /** The file's own bytes say it is neither a GIF nor a WebP, whatever its name or type said. */
        NOT_A_GIF,

        /** It may not be saved ([GifSaving]), or the download or the writing went wrong. */
        FAILED,
    }

    /** Whether [itemId] is the panel's id for a GIF of the keyboard's own pack. */
    fun isSavedItem(itemId: String): Boolean = itemId.startsWith(SAVED_ITEM_PREFIX)

    /** The [GifSaving.key] of every GIF saved. */
    fun savedKeys(): Set<String> = savedGifs().keys

    /** The file [item], an online GIF, is saved in, or null when it is not saved. */
    fun savedFile(item: GifItem): File? {
        val base = root ?: return null
        val gif = GifSaving.key(item)?.let { savedGifs()[it] } ?: return null
        return fileOf(File(base, SAVED_PACK_ID), gif.gifId).takeIf { it.isFile }
    }

    /** How many bytes another GIF may take before [saveGif] answers [SaveResult.NO_SPACE]; 0 when none fits. */
    fun roomForGif(filesDir: File): Long {
        attach(filesDir)
        val base = root!!.apply { mkdirs() }
        return (StatFs(base.path).availableBytes - SPACE_MARGIN_BYTES).coerceAtLeast(0)
    }

    /**
     * Saves [item], an online GIF whose whole file is [source], in the
     * keyboard's own pack, made as [name] when there is none yet. A GIF saved
     * already is left alone, by its [GifSaving.key]. What the file is comes
     * from its bytes, and it keeps the GIF's title for the search and the
     * provider's item, its credit included, beside it.
     *
     * What is there already cannot be harmed by a save that fails or is cut
     * short ([editSaved]). A new pack is built beside the others and renamed
     * in, as [import] does.
     */
    @Synchronized
    fun saveGif(filesDir: File, item: GifItem, source: File, name: String): SaveResult {
        attach(filesDir)
        val base = root!!.apply { mkdirs() }
        val key = GifSaving.key(item) ?: return SaveResult.FAILED
        if (savedFile(item) != null) return SaveResult.ALREADY_SAVED
        val extension = pictureType(source) ?: return SaveResult.NOT_A_GIF
        val size = sizeOf(source) ?: return SaveResult.NOT_A_GIF
        val target = File(base, SAVED_PACK_ID)
        val adding = File(target, DATABASE).isFile
        val needed = source.length() + File(target, DATABASE).length()
        if (StatFs(base.path).availableBytes < needed + SPACE_MARGIN_BYTES) return SaveResult.NO_SPACE
        val dir = if (adding) target else File(base, ".$SAVED_PACK_ID.part").apply { deleteRecursively(); mkdirs() }
        val gifId = gifIdOf(key)
        val picture = fullFile(dir, gifId, extension)
        val pending = File(dir, PENDING_PICTURE)
        var placed = false
        var finished = false
        try {
            writeSynced(pending) { out -> source.inputStream().use { it.copyTo(out) } }
            val place = {
                // A save cut short may have left its picture, as the other type.
                IMAGE_EXTENSIONS.forEach { fullFile(dir, gifId, it).delete() }
                picture.parentFile?.mkdirs()
                placed = true
                move(pending, picture)
            }
            val added = editSaved(dir, name, place) { db ->
                val there = db.rawQuery("SELECT 1 FROM saved WHERE origin = ?", arrayOf(key)).use { it.moveToFirst() }
                if (there && fileOf(dir, gifId).isFile) return@editSaved false
                // A row whose picture went missing is written again.
                deleteRows(db, gifId)
                db.execSQL(
                    "INSERT INTO gifs (gif_id, width, height, file_size, search_text, created_at) VALUES (?, ?, ?, ?, ?, ?)",
                    arrayOf<Any>(
                        gifId, size.first, size.second, pending.length(), searchWords(item.title), System.currentTimeMillis(),
                    ),
                )
                db.execSQL(
                    "INSERT INTO saved (gif_id, origin, item) VALUES (?, ?, ?)",
                    arrayOf<Any>(gifId, key, JsonObject(GifItemJson.write(item)).toString()),
                )
                true
            }
            if (!added) return SaveResult.ALREADY_SAVED
            if (!adding) {
                target.deleteRecursively()
                move(dir, target)
            }
            finished = true
        } catch (_: IOException) {
            return SaveResult.FAILED
        } catch (_: SQLException) {
            return SaveResult.FAILED
        } finally {
            pending.delete()
            if (placed && !finished) picture.delete()
            if (!adding) dir.deleteRecursively()
            savedChanged(base)
        }
        return SaveResult.SAVED
    }

    /** A GIF taken out of the keyboard's own pack: the id the panel had for it, and the online GIF it was saved from. */
    class Removed(val itemId: String, val item: GifItem?)

    /**
     * Removes a GIF from the keyboard's own pack. [item] is the pack's own, or
     * the online GIF it was saved from. The pack goes with its last GIF. Null
     * when there was nothing to remove, or it could not be.
     */
    @Synchronized
    fun removeSaved(item: GifItem): Removed? {
        val base = root ?: return null
        val all = savedGifs()
        val dir = File(base, SAVED_PACK_ID)
        val gif = if (isSavedItem(item.id)) {
            val gifId = item.id.removePrefix(SAVED_ITEM_PREFIX).toLongOrNull()
            all.values.firstOrNull { it.gifId == gifId }
        } else {
            GifSaving.key(item)?.let { all[it] }
        } ?: return null
        try {
            editSaved(dir, name = null) { db ->
                deleteRows(db, gif.gifId)
                true
            }
            // Once no row names it.
            fileOf(dir, gif.gifId).delete()
            // By the count just read from the database, so it is really the last.
            if (readPack(dir)?.gifCount == 0) delete(SAVED_PACK_ID)
        } catch (_: IOException) {
            return null
        } catch (_: SQLException) {
            return null
        } finally {
            savedChanged(base)
        }
        return Removed(SAVED_ITEM_PREFIX + gif.gifId, gif.item)
    }

    private fun deleteRows(db: SQLiteDatabase, gifId: Long) {
        val row = arrayOf<Any>(gifId)
        db.execSQL("DELETE FROM saved WHERE gif_id = ?", row)
        db.execSQL("DELETE FROM gifs WHERE gif_id = ?", row)
    }

    /** The keyboard's own pack changed: its rows and its size are read again here, not by the panel on the main thread. */
    private fun savedChanged(base: File) {
        forgetSaved()
        cached = scan(base)
        savedGifs()
    }

    /** Under the lock [readSaved] reads under, so a slow read cannot put back what it read before a change. */
    private fun forgetSaved() {
        synchronized(databases) {
            close(SAVED_PACK_ID)
            saved = null
        }
    }

    private fun savedGifs(): Map<String, Saved> =
        saved ?: synchronized(databases) { saved ?: readSaved()?.also { saved = it } }.orEmpty()

    /** Null when the pack is there but cannot be read, which is worth trying again. */
    private fun readSaved(): Map<String, Saved>? {
        val base = root ?: return null
        if (!File(File(base, SAVED_PACK_ID), DATABASE).isFile) return emptyMap()
        val db = database(SAVED_PACK_ID) ?: return null
        return runCatching {
            val rows = LinkedHashMap<String, Saved>()
            db.rawQuery("SELECT gif_id, origin, item FROM saved", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val item = runCatching {
                        GifItemJson.read(json.parseToJsonElement(cursor.getString(2)) as JsonObject)
                    }.getOrNull()
                    rows[cursor.getString(1)] = Saved(cursor.getLong(0), item)
                }
            }
            rows
        }.getOrNull()
    }

    /**
     * Changes the database in [dir] with [edit], all of it or none. [edit]
     * works on a copy, and answers false to leave everything as it is. Once
     * the copy and a manifest with the new count are written out in full,
     * [place] puts the picture in, and then each takes its place in one
     * rename. The database's comes last: until then, nothing uses the new
     * picture. [name] is what to call the pack; null keeps what it is called.
     * Returns what [edit] answered.
     */
    private fun editSaved(
        dir: File,
        name: String?,
        place: () -> Unit = {},
        edit: (SQLiteDatabase) -> Boolean,
    ): Boolean {
        val current = File(dir, DATABASE)
        val work = File(dir, "$DATABASE.part")
        SQLiteDatabase.deleteDatabase(work)
        try {
            if (current.isFile) current.copyTo(work, overwrite = true)
            val total = SQLiteDatabase.openOrCreateDatabase(work.path, null, keepBroken).use { db ->
                // No -wal file that would have to move with the database.
                db.disableWriteAheadLogging()
                db.beginTransaction()
                try {
                    createTables(db)
                    db.execSQL("CREATE TABLE IF NOT EXISTS saved (gif_id INTEGER PRIMARY KEY, origin TEXT NOT NULL UNIQUE, item TEXT)")
                    if (!edit(db)) return false
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                db.rawQuery("SELECT COUNT(*) FROM gifs", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
            }
            val manifest = mapOf(
                "pack_id" to JsonPrimitive(SAVED_PACK_ID),
                "name" to JsonPrimitive(name ?: readPack(dir)?.name ?: SAVED_PACK_ID),
                "gif_count" to JsonPrimitive(total),
                "own" to JsonPrimitive(true),
            )
            val nextManifest = File(dir, "$MANIFEST.part")
            writeSynced(nextManifest) { it.write(JsonObject(manifest).toString().encodeToByteArray()) }
            place()
            move(nextManifest, File(dir, MANIFEST))
            move(work, current)
            return true
        } finally {
            SQLiteDatabase.deleteDatabase(work)
        }
    }

    /** Writes [file] and waits until it is on the disk, so a rename after it can't leave half a file behind. */
    private fun writeSynced(file: File, write: (OutputStream) -> Unit) {
        file.outputStream().use { out ->
            write(out)
            out.fd.sync()
        }
    }

    private fun move(from: File, to: File) {
        if (!from.renameTo(to)) throw IOException("could not move ${from.name} into place")
    }

    /**
     * The id a GIF known by [key] has in the keyboard's own pack. It comes
     * from the key, so an id never passes to another GIF after a removal, and
     * a favourite of the old one cannot turn into the new one.
     */
    private fun gifIdOf(key: String): Long =
        MessageDigest.getInstance("SHA-256").digest(key.encodeToByteArray())
            .take(GIF_ID_BYTES)
            .fold(0L) { id, byte -> (id shl Byte.SIZE_BITS) or (byte.toLong() and 0xFF) }

    /** The extension for [file] by its first bytes, `gif` or `webp`, or null when it is neither. */
    private fun pictureType(file: File): String? {
        val head = ByteArray(TYPE_BYTES)
        val read = runCatching { file.inputStream().use { it.read(head) } }.getOrDefault(0)
        fun ascii(from: Int, length: Int) = String(head, from, length, Charsets.US_ASCII)
        return when {
            read < TYPE_BYTES -> null
            ascii(0, 6) == "GIF89a" || ascii(0, 6) == "GIF87a" -> "gif"
            ascii(0, 4) == "RIFF" && ascii(8, 4) == "WEBP" -> "webp"
            else -> null
        }
    }

    /** The type a pack's [file] is sent as. */
    fun mimeOf(file: File): String = if (file.extension == "gif") "image/gif" else "image/webp"

    /** Where a GIF being saved is written before it has its place. */
    private const val PENDING_PICTURE = "picture.part"

    /** How the name of the folder [addGif] makes a new pack in ends. */
    private const val NEW_PACK_SUFFIX = ".new.part"
    private const val GIF_ID_BYTES = 6
    private const val TYPE_BYTES = 12

    private fun close(id: String) {
        synchronized(databases) { databases.remove(id)?.close() }
    }

    /**
     * Closes every open pack handle. Each one is a live SQLite connection with
     * a page cache behind it, held for the next search — worth it while the
     * GIF panel is in use and not worth it for the rest of the process's life,
     * which is how long they lasted before. [database] reopens on demand, so
     * the only cost of being wrong is one open on the next search.
     */
    fun releaseDatabases() {
        synchronized(databases) {
            databases.values.forEach { it.close() }
            databases.clear()
        }
    }

    private fun database(id: String): SQLiteDatabase? {
        val base = root ?: return null
        synchronized(databases) {
            databases[id]?.let { return it }
            val file = File(File(base, id), DATABASE)
            if (!file.isFile) return null
            return runCatching {
                SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY, keepBroken)
            }.getOrNull()?.also { databases[id] = it }
        }
    }

    // In plain digits: a name in the phone's own would not be found again
    // once its language changed.
    private fun fullFile(packDir: File, gifId: Long, extension: String): File {
        val folder = (gifId / 1000).toString().padStart(3, '0')
        return File(File(File(packDir, "full"), folder), gifId.toString().padStart(6, '0') + "." + extension)
    }

    /** Where [fullFile] used to put it: in the digits of the phone's language. */
    private fun localisedFile(packDir: File, gifId: Long, extension: String): File =
        File(File(File(packDir, "full"), "%03d".format(gifId / 1000)), "%06d.%s".format(gifId, extension))

    /** The file a GIF of a pack is kept in, whichever extension it came with. */
    private fun fileOf(packDir: File, gifId: Long): File {
        for (extension in IMAGE_EXTENSIONS) {
            val file = fullFile(packDir, gifId, extension)
            if (file.isFile) return file
        }
        return IMAGE_EXTENSIONS.map { localisedFile(packDir, gifId, it) }.firstOrNull { it.isFile }
            ?: fullFile(packDir, gifId, IMAGE_EXTENSIONS.first())
    }

    /**
     * Up to [limit] GIFs for [query], taken from the packs in turn so one large
     * pack cannot fill the grid on its own; a blank query lists each pack in
     * its own order. Every word of the query has to appear in a GIF's search
     * text, or the whole query has to name one of its categories, which is how
     * a category chip (a search for its name) finds its GIFs.
     */
    fun search(query: String, limit: Int): List<GifItem> {
        val base = root ?: return emptyList()
        val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val perPack = ArrayList<List<GifItem>>()
        for (pack in packs()) {
            val results = ArrayList<GifItem>()
            perPack += results
            val db = database(pack.id) ?: continue
            val own = pack.id == SAVED_PACK_ID
            val online = if (own) savedGifs().values.associate { it.gifId to it.item } else emptyMap()
            val sql = StringBuilder("SELECT gif_id, width, height, search_text FROM gifs")
            val args = ArrayList<String>()
            if (words.isNotEmpty()) {
                sql.append(" WHERE (")
                words.forEachIndexed { index, word ->
                    if (index > 0) sql.append(" AND ")
                    sql.append("lower(search_text) LIKE ? ESCAPE '\\'")
                    args += "%" + escapeLike(word) + "%"
                }
                sql.append(") OR gif_id IN (SELECT m.gif_id FROM gif_category_map m")
                sql.append(" JOIN categories c ON c.category_id = m.category_id WHERE lower(c.name) = ?)")
                args += words.joinToString(" ")
            }
            // The keyboard's own pack shows the GIF saved last first.
            sql.append(if (own) " ORDER BY created_at DESC, rowid LIMIT " else " ORDER BY rowid LIMIT ").append(limit)
            runCatching {
                db.rawQuery(sql.toString(), args.toTypedArray()).use { cursor ->
                    while (cursor.moveToNext()) {
                        val gifId = cursor.getLong(0)
                        val width = cursor.getInt(1)
                        val height = cursor.getInt(2)
                        val file = fileOf(File(base, pack.id), gifId)
                        val url = "file://" + file.absolutePath
                        val from = online[gifId]
                        results += GifItem(
                            id = "$ITEM_PREFIX${pack.id}:$gifId",
                            previewUrl = url,
                            fullUrl = url,
                            mime = mimeOf(file),
                            aspectRatio = if (width > 0 && height > 0) width.toFloat() / height else 1f,
                            source = GifSource.OFFLINE,
                            title = from?.title?.takeIf { it.isNotBlank() }
                                ?: cursor.getString(3).orEmpty().split(' ').take(TITLE_WORDS).joinToString(" "),
                            credit = from?.credit,
                        )
                    }
                }
            }
        }
        return GifSources.interleave(perPack).take(limit)
    }

    /** Categories that hold at least one GIF, across every pack, in the packs' own order. */
    fun categories(): List<MediaCategory> {
        val seen = LinkedHashMap<String, MediaCategory>()
        for (pack in packs()) {
            val db = database(pack.id) ?: continue
            runCatching {
                db.rawQuery(
                    "SELECT c.name FROM categories c WHERE EXISTS " +
                        "(SELECT 1 FROM gif_category_map m WHERE m.category_id = c.category_id) " +
                        "ORDER BY c.sort_order",
                    null,
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val label = cursor.getString(0) ?: continue
                        seen.getOrPut(label.lowercase()) { MediaCategory(term = label.lowercase(), label = label) }
                    }
                }
            }
        }
        return seen.values.toList()
    }

    private fun escapeLike(word: String): String =
        word.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")

    private const val TITLE_WORDS = 4
}
