package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.util.SnapshotFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Which word follows which, app by app (#1961): after "good", a game wants
 * "game" and a mail wants "morning".
 *
 * The personal lexicon counts pairs over everything the user writes, so the
 * app they write most in speaks for the rest. This keeps a small count of its
 * own per app, and the next words an app has taught go in front of the others
 * there. A pair counts once it was typed [MIN_COUNT] times in that app; until
 * then nothing changes.
 *
 * Only while the user has asked for it: package names beside word pairs say
 * more about somebody than either does alone.
 *
 * Personal-store contract, as [AppLanguageMix]: nullable file for a locked
 * device, dirty-flag save on dismissal, [reload] for the Storage screen's
 * delete.
 */
class AppNextWords(private val storageFile: File? = null) {

    @Serializable
    private data class Snapshot(
        /** package -> "word next" -> times, the least recently typed first. */
        val apps: Map<String, Map<String, Int>> = emptyMap(),
    )

    private val apps = object : LinkedHashMap<String, LinkedHashMap<String, Int>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LinkedHashMap<String, Int>>): Boolean =
            size > MAX_APPS
    }
    private val json = Json { ignoreUnknownKeys = true }
    private var dirty = false
    private val snapshotFile = storageFile?.let(::SnapshotFile)

    init {
        load()
    }

    /** [next] was typed after [previous] in [packageName]; [previous] may be a sentence start. */
    @Synchronized
    fun record(packageName: String, previous: String, next: String) {
        val key = keyOf(previous, next) ?: return
        if (packageName.isEmpty()) return
        val pairs = apps.getOrPut(packageName) { LinkedHashMap() }
        // Taken out and put back, so the oldest pair is the first one.
        val count = (pairs.remove(key) ?: 0) + 1
        pairs[key] = count.coerceAtMost(MAX_COUNT)
        while (pairs.size > MAX_PAIRS) pairs.remove(pairs.keys.first())
        dirty = true
    }

    /** What usually follows [previous] in [packageName], commonest first and at most [limit]. */
    @Synchronized
    fun after(packageName: String, previous: String, limit: Int = MAX_ANSWERS): List<String> {
        val pairs = apps[packageName] ?: return emptyList()
        val head = previous.lowercase() + SEPARATOR
        return pairs.entries
            .filter { it.value >= MIN_COUNT && it.key.startsWith(head) }
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key.substring(head.length) }
    }

    /** Drops every pair [word] is in: the user deleted it. */
    @Synchronized
    fun forget(word: String) {
        val key = word.trim().lowercase()
        if (key.isEmpty()) return
        for (pairs in apps.values) {
            if (pairs.keys.removeAll { it.substringBefore(SEPARATOR) == key || it.substringAfter(SEPARATOR) == key }) dirty = true
        }
    }

    fun save() {
        val file = snapshotFile ?: return
        val (ticket, snapshot) = synchronized(this) {
            if (!dirty) return
            dirty = false
            file.ticket() to Snapshot(apps.mapValues { LinkedHashMap(it.value) })
        }
        if (!file.write(ticket) { json.encodeToString(snapshot) }) markUnsaved()
    }

    @Synchronized
    private fun markUnsaved() {
        dirty = true
    }

    @Synchronized
    fun reload() {
        snapshotFile?.supersede()
        apps.clear()
        load()
        dirty = false
    }

    @Synchronized
    fun clear() {
        apps.clear()
        dirty = snapshotFile?.delete() == false
    }

    @Synchronized
    fun isEmpty(): Boolean = apps.isEmpty()

    private fun load() {
        val file = storageFile ?: return
        if (!file.exists()) return
        runCatching {
            for ((pkg, pairs) in json.decodeFromString<Snapshot>(file.readText()).apps) {
                val clean = pairs.filter { (key, count) -> count > 0 && SEPARATOR in key }
                if (clean.isNotEmpty()) apps[pkg] = LinkedHashMap(clean)
            }
        }
    }

    private fun keyOf(previous: String, next: String): String? {
        val a = previous.lowercase()
        val b = next.lowercase()
        if (a.isEmpty() || b.isEmpty() || SEPARATOR in a || SEPARATOR in b) return null
        return a + SEPARATOR + b
    }

    companion object {
        /** Times a pair is typed in an app before that app offers it first. */
        const val MIN_COUNT = 2

        /** Words of one app put in front of the others. The strip shows about three. */
        const val MAX_ANSWERS = 3

        /** Pairs kept for one app; the ones not typed for longest go first. */
        const val MAX_PAIRS = 600

        /** Apps kept before the one least recently typed in is dropped. */
        const val MAX_APPS = 40

        /** Past this a count says nothing more, and a changed habit must be able to catch up. */
        private const val MAX_COUNT = 50

        private const val SEPARATOR = ' '
    }
}
