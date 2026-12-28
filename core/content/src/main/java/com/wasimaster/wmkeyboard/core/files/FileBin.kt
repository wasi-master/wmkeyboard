package com.wasimaster.wmkeyboard.core.files

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The file manager's recycle bin (#1953): Android has none for files, so a
 * deleted one waits in a hidden folder until it is put back or the time in
 * settings is up.
 *
 * The folder, [DIR], is at the top of the volume the file was on, so a delete
 * there is a rename however big the file is, and nothing is copied to get
 * into the bin. In a folder added through Android's picker, which gives no
 * way above itself, it is at the top of that folder instead. Each deleted
 * thing has a folder of its own in it, so two of the same name never meet.
 *
 * Where each came from is kept on this phone, outside settings and backups.
 * A thing in the folder this list knows nothing of (the app was installed
 * again) still shows, and goes back to Downloads.
 *
 * Servers, clouds and folders another app offers have no bin here: a delete
 * there is that place's own.
 */
object FileBin {

    /** The hidden folder; a leading dot keeps its pictures out of galleries. */
    const val DIR = ".wmkeyboard-bin"

    private const val PREFS = "file_manager_bin"
    private const val KEY = "items"
    private const val DAY_MS = 24L * 60 * 60 * 1000
    private const val EXTERNAL_STORAGE = "com.android.externalstorage.documents"

    /** One deleted thing: where it is now, the folder it was in, and when it went. */
    data class Item(val path: String, val parent: String, val deletedMs: Long)

    private val lock = Any()

    /** Whether [path] is something in the bin, by its path or its document's id. */
    fun holds(path: String): Boolean = path.contains("$DIR/") || path.contains("$DIR%2F", ignoreCase = true)

    /** Whether deleting [path] can go through the bin; otherwise a delete is for good. */
    fun takes(path: String): Boolean = when {
        holds(path) || path.endsWith(DIR) -> false
        !DocFiles.isDoc(path) -> true
        else -> Uri.parse(path).authority == EXTERNAL_STORAGE
    }

    // ---- The list ----------------------------------------------------------

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun read(context: Context): List<Item> = runCatching {
        val all = JSONArray(prefs(context).getString(KEY, null) ?: "[]")
        List(all.length()) { at ->
            val one = all.getJSONObject(at)
            Item(one.getString("path"), one.getString("parent"), one.getLong("at"))
        }
    }.getOrDefault(emptyList())

    private fun change(context: Context, block: (List<Item>) -> List<Item>) = synchronized(lock) {
        val all = JSONArray()
        block(read(context)).forEach { item ->
            all.put(JSONObject().put("path", item.path).put("parent", item.parent).put("at", item.deletedMs))
        }
        prefs(context).edit().putString(KEY, all.toString()).apply()
    }

    /**
     * What is in the bin now, the last deleted first. One on a card or a
     * drive that is not plugged in is left out, and is back with it.
     */
    fun list(context: Context): List<Item> {
        val known = read(context)
        val volumes = if (FilePlaces.hasAccess(context)) FilePlaces.volumes(context) else emptyList()
        val gone = HashSet<String>()
        val here = known.filter { item ->
            if (DocFiles.isDoc(item.path)) {
                DocFiles.entry(context, item.path) != null
            } else {
                val mounted = volumes.any { item.path.startsWith(it.path + "/") }
                (mounted && File(item.path).exists()).also { if (mounted && !it) gone += item.path }
            }
        }
        if (gone.isNotEmpty()) change(context) { all -> all.filterNot { it.path in gone } }
        val paths = known.mapTo(HashSet()) { it.path }
        val downloads = FilePlaces.folderOf(FileShortcut.DOWNLOADS).path
        val unknown = volumes.flatMap { volume ->
            File(volume.path, DIR).listFiles { f -> f.isDirectory }.orEmpty().flatMap { folder ->
                folder.listFiles().orEmpty().filter { it.path !in paths }.map { Item(it.path, downloads, folder.lastModified()) }
            }
        }
        return (here + unknown + unknownInTrees(context, volumes.isEmpty(), paths)).sortedByDescending { it.deletedMs }
    }

    /**
     * The same in the folders added through the picker, for what is not among
     * [known]. A whole volume added that way was read by its path already,
     * unless [volumesToo] says paths cannot be read.
     */
    private fun unknownInTrees(context: Context, volumesToo: Boolean, known: Set<String>): List<Item> =
        FileTrees.list(context).filter { tree ->
            val root = Uri.parse(tree.root)
            root.authority == EXTERNAL_STORAGE && (volumesToo || !DocumentsContract.getDocumentId(root).endsWith(":"))
        }.flatMap { tree ->
            DocFiles.list(context, childOf(tree.root, DIR), showHidden = true).orEmpty().filter { it.isDirectory }.flatMap { folder ->
                // put() names the folder by when the delete was.
                val at = folder.name.substringBefore('-').toLongOrNull() ?: System.currentTimeMillis()
                DocFiles.list(context, folder.path, showHidden = true).orEmpty()
                    .filter { it.path !in known }
                    .map { Item(it.path, tree.root, at) }
            }
        }

    /** [list] as rows, each dated by when it was deleted. */
    fun entries(context: Context): List<FileEntry> = list(context).mapNotNull { item ->
        val entry = if (DocFiles.isDoc(item.path)) {
            DocFiles.entry(context, item.path)
        } else {
            FileStore.entryOf(File(item.path), FilePlaces::mimeOf)
        }
        entry?.copy(modifiedMs = item.deletedMs)
    }

    // ---- In, out and gone --------------------------------------------------

    /** Each of [paths] into the bin. [FileOpResult.moves] pairs each with where it is now. */
    suspend fun put(context: Context, paths: List<String>, onProgress: (FileOpProgress) -> Unit = {}): FileOpResult {
        val now = System.currentTimeMillis()
        val volumes = FilePlaces.volumes(context)
        val touched = ArrayList<String>()
        val moves = ArrayList<Pair<String, String>>()
        paths.forEachIndexed { index, path ->
            currentCoroutineContext().ensureActive()
            onProgress(FileOpProgress(index, paths.size, if (DocFiles.isDoc(path)) "" else File(path).name))
            val folder = "$now-$index"
            val to = if (DocFiles.isDoc(path)) putDocument(context, path, folder) else putFile(volumes, path, folder)
            if (to != null) {
                val parent = if (DocFiles.isDoc(path)) parentOf(path) else File(path).parent.orEmpty()
                change(context) { it + Item(to, parent, now) }
                moves += path to to
                touched += path
            }
        }
        onProgress(FileOpProgress(paths.size, paths.size, ""))
        return FileOpResult(moves.size, paths.size - moves.size, touched, moves)
    }

    private suspend fun putFile(volumes: List<FileVolume>, path: String, name: String): String? {
        val volume = volumes.firstOrNull { path.startsWith(it.path + "/") } ?: return null
        val folder = File(File(volume.path, DIR), name)
        if (!folder.mkdirs()) return null
        // Said twice: the dot hides the folder, and this keeps out the galleries that look anyway.
        runCatching { File(folder.parentFile, ".nomedia").createNewFile() }
        val to = FileOps.move(listOf(File(path)), folder).moves.firstOrNull()?.second
        if (to == null) folder.delete()
        return to
    }

    private suspend fun putDocument(context: Context, path: String, name: String): String? {
        val top = topOf(path)
        val bin = childOf(top, DIR).takeIf { DocFiles.entry(context, it) != null }
            ?: DocFiles.newFolder(context, top, DIR)
            ?: return null
        val folder = DocFiles.newFolder(context, bin, name) ?: return null
        val to = moveDocument(context, path, folder)
        if (to == null) DocFiles.delete(context, listOf(folder))
        return to
    }

    /**
     * Each of [paths], which are in the bin, back to the folder it was in,
     * made again if it is gone. A name taken there since gets a number, so
     * nothing is written over.
     */
    suspend fun restore(context: Context, paths: List<String>, onProgress: (FileOpProgress) -> Unit = {}): FileOpResult {
        val items = list(context).associateBy { it.path }
        val touched = ArrayList<String>()
        var done = 0
        paths.forEachIndexed { index, path ->
            currentCoroutineContext().ensureActive()
            onProgress(FileOpProgress(index, paths.size, if (DocFiles.isDoc(path)) "" else File(path).name))
            val item = items[path] ?: return@forEachIndexed
            val to = if (DocFiles.isDoc(path)) {
                val parent = item.parent.takeIf { DocFiles.entry(context, it)?.isDirectory == true } ?: topOf(path)
                moveDocument(context, path, parent)
            } else {
                val parent = File(item.parent)
                parent.mkdirs()
                FileOps.move(listOf(File(path)), parent).moves.firstOrNull()?.second
            }
            if (to != null) {
                done++
                touched += to
                forget(context, path)
            }
        }
        onProgress(FileOpProgress(paths.size, paths.size, ""))
        return FileOpResult(done, paths.size - done, touched)
    }

    /** Each of [paths], which are in the bin, gone for good. */
    suspend fun remove(context: Context, paths: List<String>, onProgress: (FileOpProgress) -> Unit = {}): FileOpResult {
        val result = DocFiles.delete(context, paths, onProgress)
        val known = read(context).mapTo(HashSet()) { it.path }
        paths.forEach { path ->
            val still = if (DocFiles.isDoc(path)) DocFiles.entry(context, path) != null else File(path).exists()
            if (!still && (path in known || !DocFiles.isDoc(path))) forget(context, path)
        }
        return result
    }

    /** Whatever has been in the bin longer than [days], gone for good. */
    suspend fun sweep(context: Context, days: Int) {
        val before = System.currentTimeMillis() - days * DAY_MS
        val old = list(context).filter { it.deletedMs < before }.map { it.path }
        if (old.isNotEmpty()) remove(context, old)
    }

    /** [path] has left the bin: off the list, and the folder it had there goes, if it is empty. */
    private suspend fun forget(context: Context, path: String) {
        change(context) { all -> all.filterNot { it.path == path } }
        if (DocFiles.isDoc(path)) {
            val folder = parentOf(path)
            // Only a folder that put() made, and only once nothing is left in it.
            if (holds(folder) && DocFiles.list(context, folder, showHidden = true)?.isEmpty() == true) {
                DocFiles.delete(context, listOf(folder))
            }
        } else {
            val folder = File(path).parentFile ?: return
            // delete() leaves a folder that still holds something.
            if (folder.parentFile?.name == DIR) folder.delete()
        }
    }

    // ---- Documents ---------------------------------------------------------

    /**
     * [path] into the folder [to]: a rename by the phone's own provider, or
     * where that is refused (a name already taken, say) a copy that deletes
     * the original once it is whole.
     */
    private suspend fun moveDocument(context: Context, path: String, to: String): String? {
        val moved = runCatching {
            DocumentsContract.moveDocument(context.contentResolver, Uri.parse(path), Uri.parse(parentOf(path)), Uri.parse(to))
        }.getOrNull()
        return moved?.toString() ?: DocFiles.transfer(context, listOf(path), to, move = true).moves.firstOrNull()?.second
    }

    /** The folder the user added, which [path] is somewhere under. */
    private fun topOf(path: String): String {
        val uri = Uri.parse(path)
        return DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri)).toString()
    }

    /** The folder [path] is in. The phone's own provider names a document by its path: `primary:DCIM/Camera`. */
    private fun parentOf(path: String): String {
        val uri = Uri.parse(path)
        val id = DocumentsContract.getDocumentId(uri)
        val parent = if ('/' in id) id.substringBeforeLast('/') else id.substringBefore(':') + ":"
        return DocumentsContract.buildDocumentUriUsingTree(uri, parent).toString()
    }

    private fun childOf(folder: String, name: String): String {
        val uri = Uri.parse(folder)
        val id = DocumentsContract.getDocumentId(uri)
        return DocumentsContract.buildDocumentUriUsingTree(uri, if (id.endsWith(":")) id + name else "$id/$name").toString()
    }
}
