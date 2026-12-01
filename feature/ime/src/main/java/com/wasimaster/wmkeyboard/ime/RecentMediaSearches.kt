package com.wasimaster.wmkeyboard.ime

import android.content.Context
import com.wasimaster.wmkeyboard.core.directboot.DirectBoot
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * The last searches typed into the GIF and sticker panels (#1659), newest
 * first, a list for each. Only text the user typed into the search box, never
 * anything a provider sent; [MediaSearchKeeper] decides what may be kept.
 *
 * Off until the user turns it on. The switch is kept with the searches, as
 * [FindHistoryPrefs] does it, so there is no way to turn it off that leaves
 * them behind. The file is under `noBackupFilesDir`: what someone searched for
 * is in none of the app's backups, in no sync and in no copy Android makes.
 * Before the first unlock there is no file, so nothing is read or kept.
 *
 * One process-wide instance, since the settings app has the switch. Every call
 * reads the file again, which is never more than a few hundred bytes.
 */
class RecentMediaSearches internal constructor(private val file: () -> File?) {

    @Serializable
    data class Searches(
        val on: Boolean = false,
        val gifs: List<String> = emptyList(),
        val stickers: List<String> = emptyList(),
    ) {
        fun of(sticker: Boolean): List<String> = if (sticker) stickers else gifs

        internal fun with(sticker: Boolean, list: List<String>): Searches =
            if (sticker) copy(stickers = list) else copy(gifs = list)
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val _state = MutableStateFlow(Searches())

    /** The searches as last read; off and empty until [load]. */
    val state: StateFlow<Searches> = _state.asStateFlow()

    @Synchronized
    fun load(): Searches {
        val stored = file()?.takeIf { it.isFile }
            ?.let { runCatching { json.decodeFromString<Searches>(it.readText()) }.getOrNull() }
            ?.takeIf { it.on }
            ?: Searches()
        val searches = stored.copy(gifs = tidied(stored.gifs), stickers = tidied(stored.stickers))
        _state.value = searches
        return searches
    }

    /** Turns the list on, or off, which deletes every search. */
    @Synchronized
    fun setOn(on: Boolean) {
        if (!on) save(Searches(), forget = true) else if (!load().on) save(Searches(on = true))
    }

    /** Puts [query] at the front of its panel's list, where [tidy] keeps it and the list is on. */
    @Synchronized
    fun record(query: String, sticker: Boolean) {
        val now = load()
        if (!now.on) return
        val text = tidy(query) ?: return
        save(now.with(sticker, tidied(listOf(text) + now.of(sticker))))
    }

    @Synchronized
    fun remove(query: String, sticker: Boolean) {
        val now = load()
        if (now.on) save(now.with(sticker, now.of(sticker).filterNot { it.equals(query, ignoreCase = true) }), forget = true)
    }

    /** Deletes every search of both panels, and leaves the list on. */
    @Synchronized
    fun clear() {
        if (load().on) save(Searches(on = true), forget = true)
    }

    /**
     * Writes [next], or with the list off deletes the file. Where that cannot
     * be written, on a full phone, a search the user asked to [forget] still
     * goes, and the rest and the switch go with it.
     */
    private fun save(next: Searches, forget: Boolean = false) {
        val target = file() ?: return
        val part = File(target.path + ".tmp")
        val written = next.on && runCatching {
            target.parentFile?.mkdirs()
            part.writeText(json.encodeToString(Searches.serializer(), next))
            part.renameTo(target)
        }.getOrDefault(false)
        if (!written) {
            part.delete()
            if (forget) target.delete()
        }
        // What the panel shows is what is on the phone, written or not.
        load()
    }

    companion object {
        private const val FILE = "recent_media_searches.json"

        /** In each panel's list: what one row of chips over the keys shows. */
        const val MAX_ENTRIES = 3

        /** A longer search is a paste rather than something to run again, and is not kept. Cut short it would find something else. */
        const val MAX_LENGTH = 60

        private val SPACES = Regex("\\s+")

        /** [query] as it is kept, or null when it is not: blank, or longer than [MAX_LENGTH]. */
        fun tidy(query: String): String? =
            query.trim().replace(SPACES, " ").takeIf { it.isNotEmpty() && it.length <= MAX_LENGTH }

        /** [list] as it is kept: each search once whatever its case, the first of them, and no more than [MAX_ENTRIES]. */
        private fun tidied(list: List<String>): List<String> {
            val out = ArrayList<String>(MAX_ENTRIES)
            for (entry in list) {
                val text = tidy(entry) ?: continue
                if (out.none { it.equals(text, ignoreCase = true) }) out += text
                if (out.size == MAX_ENTRIES) break
            }
            return out
        }

        @Volatile
        private var instance: RecentMediaSearches? = null

        fun get(context: Context): RecentMediaSearches = instance ?: synchronized(this) {
            instance ?: context.applicationContext.let { app ->
                RecentMediaSearches { if (DirectBoot.isUserUnlocked(app)) File(app.noBackupFilesDir, FILE) else null }
            }.also { instance = it }
        }
    }
}
