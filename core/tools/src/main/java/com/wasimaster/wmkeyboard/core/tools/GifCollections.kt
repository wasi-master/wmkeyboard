package com.wasimaster.wmkeyboard.core.tools

import android.content.Context
import com.wasimaster.wmkeyboard.core.tools.offlinegif.OfflineGifPacks
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The GIF panel's two lists of its own (#597): the favourites the user starred
 * with a long press, and the GIFs they sent last.
 *
 * Both hold the provider's item as it came, so a favourite is the same GIF
 * the provider would send. A favourite can also carry a copy of its file on
 * the phone, when the tool's setting asks for one; the lists then hand the
 * panel that file instead of the provider's address, and the GIF shows and
 * sends with no connection. A recent GIF that is also a favourite borrows the
 * favourite's copy, so the two lists never keep two files for one GIF. A GIF
 * saved among the offline GIFs ([OfflineGifPacks.saveGif], #1640) lends both
 * lists its file the same way, through [savedCopy].
 *
 * KLIPY and GIPHY GIFs never get a copy ([GifSaving.mayKeepCopy]), and a
 * GIPHY one is kept by its id alone ([GifSaving.storable]): the panel asks
 * GIPHY for it again each time it shows the list. A list written before that
 * is put right as it is read ([migrate]).
 *
 * One process-wide instance, for the same reason as the sticker pack store:
 * the keyboard writes it and the settings app clears its copies, in one
 * process. Every method reads or writes a small file, so call them off the
 * main thread where it matters.
 */
class GifCollections internal constructor(
    private val dir: File,
    /** The file a GIF has among the offline GIFs, or null when it is not one of them. */
    private val savedCopy: (GifItem) -> File? = { null },
) {

    /**
     * A stored GIF: the provider's item, the name of its copy on the phone, if
     * any, and whether it still waits to go into the offline GIFs (#1640).
     */
    private data class Entry(val item: GifItem, val local: String? = null, val wanted: Boolean = false)

    private val manifest = File(dir, MANIFEST)
    private val filesDir = File(dir, FILES)

    private var loaded = false
    private var favourites = ArrayList<Entry>()
    private var recents = ArrayList<Entry>()

    /** The favourites, newest first, each pointing at its copy on the phone when it has one. */
    @Synchronized
    fun favourites(): List<GifItem> {
        load()
        return favourites.map(::display)
    }

    /** The GIFs sent last, newest first. */
    @Synchronized
    fun recents(): List<GifItem> {
        load()
        return recents.map { entry -> display(favourites.firstOrNull { it.item.id == entry.item.id } ?: entry) }
    }

    @Synchronized
    fun favouriteIds(): Set<String> {
        load()
        return favourites.mapTo(HashSet()) { it.item.id }
    }

    /**
     * Adds [item] to the favourites, or takes it out if it is there already.
     * True when it is a favourite afterwards. With [saveOffline], a new one
     * that may be saved and is not yet then waits in [wantedOffline]. Taking
     * one out never touches the offline GIFs.
     */
    @Synchronized
    fun toggleFavourite(item: GifItem, saveOffline: Boolean = false): Boolean {
        load()
        val index = favourites.indexOfFirst { it.item.id == item.id }
        if (index >= 0) {
            favourites.removeAt(index).local?.let { File(filesDir, it).delete() }
            save()
            return false
        }
        val stored = original(item)
        val wanted = saveOffline && GifSaving.allowed(stored) && savedCopy(stored) == null
        favourites.add(0, Entry(GifSaving.storable(stored), wanted = wanted))
        while (favourites.size > MAX_FAVOURITES) {
            favourites.removeAt(favourites.lastIndex).local?.let { File(filesDir, it).delete() }
        }
        save()
        return true
    }

    /** Puts [item] at the front of the recent GIFs. */
    @Synchronized
    fun recordSent(item: GifItem) {
        load()
        val stored = original(item)
        recents.removeAll { it.item.id == stored.id }
        recents.add(0, Entry(GifSaving.storable(stored)))
        while (recents.size > MAX_RECENTS) recents.removeAt(recents.lastIndex)
        save()
    }

    @Synchronized
    fun clearRecents() {
        load()
        if (recents.isEmpty()) return
        recents.clear()
        save()
    }

    /**
     * Favourites that a provider still serves and that have no copy on the
     * phone yet. One that is among the offline GIFs, or waits to be, gets its
     * file there, so it is not downloaded and kept twice.
     */
    @Synchronized
    fun missingCopies(): List<GifItem> {
        load()
        return favourites
            .filter {
                it.local == null && !it.wanted && !it.item.source.onDevice && GifSaving.mayKeepCopy(it.item.source) &&
                    savedCopy(it.item) == null
            }
            .map { it.item }
    }

    /** Favourites that wait for a connection to go into the offline GIFs, newest first. */
    @Synchronized
    fun wantedOffline(): List<GifItem> {
        load()
        return favourites.filter { it.wanted }.map { it.item }
    }

    /** Whether favourite [id] still waits to go into the offline GIFs. */
    @Synchronized
    fun isWantedOffline(id: String): Boolean {
        load()
        return favourites.any { it.wanted && it.item.id == id }
    }

    /** Favourite [id] no longer waits: it was saved, or it never can be. */
    @Synchronized
    fun doneOffline(id: String) {
        load()
        val index = favourites.indexOfFirst { it.wanted && it.item.id == id }
        if (index < 0) return
        favourites[index] = favourites[index].copy(wanted = false)
        save()
    }

    /** Nothing waits any more, for when the setting is turned off. */
    @Synchronized
    fun clearWantedOffline() {
        load()
        if (favourites.none { it.wanted }) return
        favourites = favourites.mapTo(ArrayList()) { it.copy(wanted = false) }
        save()
    }

    /**
     * [item] as its provider gave it. The panel can hold a favourite or a
     * recent GIF with a file's address in it ([display]), which is no use for
     * saying where the GIF came from.
     */
    @Synchronized
    fun provided(item: GifItem): GifItem {
        load()
        return original(item)
    }

    /**
     * An offline GIF [id] was removed, and [provider] is the GIF it had been
     * saved from. A favourite or recent GIF made from the offline one would
     * now point at no file, so it points at the provider's instead.
     */
    @Synchronized
    fun offlineRemoved(id: String, provider: GifItem) {
        load()
        fun moved(list: List<Entry>): ArrayList<Entry> =
            if (list.any { it.item.id == provider.id }) {
                // The provider's own entry stays, and the copy it may have with it.
                list.filterTo(ArrayList()) { it.item.id != id }
            } else {
                list.mapTo(ArrayList()) { if (it.item.id == id) it.copy(item = provider) else it }
            }
        if ((favourites + recents).none { it.item.id == id }) return
        favourites = moved(favourites)
        recents = moved(recents)
        save()
    }

    /**
     * Files [file] as the copy of favourite [id]. Copied, not moved: [file] is
     * usually the media cache's, which a send of the same GIF reads again.
     * False when [id] is no longer a favourite or the copy failed.
     */
    @Synchronized
    fun keepCopy(id: String, file: File): Boolean {
        load()
        val index = favourites.indexOfFirst { it.item.id == id }
        if (index < 0) return false
        val entry = favourites[index]
        if (!GifSaving.mayKeepCopy(entry.item.source)) return false
        val name = fileName(entry.item)
        val target = File(filesDir, name)
        val ok = runCatching {
            filesDir.mkdirs()
            file.copyTo(target, overwrite = true)
            true
        }.getOrDefault(false)
        if (!ok) {
            target.delete()
            return false
        }
        favourites[index] = entry.copy(local = name)
        save()
        return true
    }

    /** Deletes every copy kept on the phone; the favourites stay, pointing at their providers again. */
    @Synchronized
    fun dropCopies() {
        load()
        favourites = favourites.mapTo(ArrayList()) { it.copy(local = null) }
        filesDir.deleteRecursively()
        save()
    }

    /** Bytes the copies on the phone take. */
    @Synchronized
    fun copiesSize(): Long = filesDir.listFiles()?.sumOf { it.length() } ?: 0L

    /** The item the panel shows: the copy on the phone when there is one, here or among the offline GIFs. */
    private fun display(entry: Entry): GifItem {
        val copy = entry.local?.let { File(filesDir, it) }?.takeIf { it.isFile }
        if (copy != null) {
            val url = "file://" + copy.absolutePath
            return entry.item.copy(previewUrl = url, fullUrl = url)
        }
        val saved = savedCopy(entry.item) ?: return entry.item
        val url = "file://" + saved.absolutePath
        return entry.item.copy(previewUrl = url, fullUrl = url, mime = OfflineGifPacks.mimeOf(saved))
    }

    /**
     * The provider's form of [item]. A favourite or recent GIF shown from a
     * copy on the phone comes back to the panel with a file address; what gets
     * stored is always the one the provider gave.
     */
    private fun original(item: GifItem): GifItem {
        favourites.firstOrNull { it.item.id == item.id }?.let { return it.item }
        if (item.source.onDevice || !item.fullUrl.startsWith("file://")) return item
        return recents.firstOrNull { it.item.id == item.id }?.item ?: item
    }

    private fun fileName(item: GifItem): String {
        val safe = item.id.replace(Regex("[^A-Za-z0-9_.-]"), "_").take(MAX_NAME)
        val extension = when (item.mime) {
            "image/gif" -> "gif"
            "image/webp" -> "webp"
            "image/png" -> "png"
            else -> "bin"
        }
        return "$safe.$extension"
    }

    private fun load() {
        if (loaded) return
        loaded = true
        val text = runCatching { manifest.readText() }.getOrNull() ?: return
        val root = runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
        favourites = readList(root["favourites"])
        recents = readList(root["recent"])
        if (migrate()) save()
    }

    /**
     * Puts right what an older version kept and this one may not: the copy
     * of a KLIPY or GIPHY favourite is deleted, and a GIPHY GIF loses all but
     * its id. True when anything changed, for the caller to write it down.
     */
    private fun migrate(): Boolean {
        var changed = false
        fun fixed(list: List<Entry>): ArrayList<Entry> = list.mapTo(ArrayList()) { entry ->
            var next = entry
            if (entry.local != null && !GifSaving.mayKeepCopy(entry.item.source)) {
                File(filesDir, entry.local).delete()
                next = next.copy(local = null)
            }
            val bare = GifSaving.storable(entry.item)
            if (bare != entry.item) next = next.copy(item = bare)
            if (next != entry) changed = true
            next
        }
        favourites = fixed(favourites)
        recents = fixed(recents)
        return changed
    }

    private fun readList(element: kotlinx.serialization.json.JsonElement?): ArrayList<Entry> {
        val array = runCatching { element?.jsonArray }.getOrNull() ?: return ArrayList()
        val out = ArrayList<Entry>(array.size)
        for (value in array) {
            val obj = runCatching { value.jsonObject }.getOrNull() ?: continue
            val item = GifItemJson.read(obj) ?: continue
            out += Entry(
                item = item,
                local = obj["local"]?.jsonPrimitive?.contentOrNull,
                wanted = obj["wanted"]?.jsonPrimitive?.booleanOrNull ?: false,
            )
        }
        return out
    }

    private fun save() {
        val root = JsonObject(
            mapOf(
                "favourites" to JsonArray(favourites.map(::write)),
                "recent" to JsonArray(recents.map(::write)),
            ),
        )
        runCatching {
            dir.mkdirs()
            val temp = File(dir, "$MANIFEST.tmp")
            temp.writeText(root.toString())
            if (!temp.renameTo(manifest)) {
                manifest.writeText(root.toString())
                temp.delete()
            }
        }
    }

    private fun write(entry: Entry): JsonObject {
        val extra = buildMap {
            entry.local?.let { put("local", JsonPrimitive(it)) }
            if (entry.wanted) put("wanted", JsonPrimitive(true))
        }
        return JsonObject(GifItemJson.write(entry.item) + extra)
    }

    companion object {
        /** Under filesDir, not the cache: the user chose these, so the system must not reclaim them. */
        private const val DIR = "gif_collections"
        private const val MANIFEST = "collections.json"
        private const val FILES = "files"
        private const val MAX_NAME = 80

        /** Enough to never feel like a limit, few enough that the list stays one quick read. */
        const val MAX_FAVOURITES = 500

        /** About the emoji panel's history: a few screens of the GIFs in use this week. */
        const val MAX_RECENTS = 48

        @Volatile
        private var instance: GifCollections? = null

        fun get(context: Context): GifCollections =
            instance ?: synchronized(this) {
                instance ?: GifCollections(
                    File(context.applicationContext.filesDir, DIR),
                    savedCopy = OfflineGifPacks::savedFile,
                ).also { instance = it }
            }
    }
}
