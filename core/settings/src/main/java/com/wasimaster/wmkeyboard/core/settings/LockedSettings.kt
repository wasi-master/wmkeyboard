package com.wasimaster.wmkeyboard.core.settings

import android.content.Context
import android.util.AtomicFile
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import com.wasimaster.wmkeyboard.core.debug.DebugLog
import com.wasimaster.wmkeyboard.core.directboot.DirectBoot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The keyboard's settings as they can be read *before the user unlocks the
 * device* — a mirror of the real DataStore kept in device-protected storage,
 * which is the only storage that exists during direct boot.
 *
 * Why a mirror rather than moving the settings there outright: device-protected
 * storage is not covered by the user's credential. Everything in it is
 * readable by anyone who can read the data partition of a locked phone, so it
 * gets the keyboard's *configuration* (layout, theme, sizing, sounds) and
 * nothing that belongs to the user. [SettingsBackup.SECRET_KEYS] — the API
 * keys and tokens — is dropped on the way in, and the personal stores
 * (learned words, clipboard, snippets, emoji history) are never mirrored at
 * all: they stay behind, and the keyboard runs without them while locked.
 *
 * Direction of travel is one-way. Unlocked, [write] republishes the real
 * settings here on every change. Locked, [edit] lets the keyboard's own
 * toggles (autocorrect, one-handed, theme) work against the mirror so the UI
 * still responds — those edits are deliberately transient, since the first
 * [write] after unlock overwrites them with the credential-encrypted truth.
 *
 * Stored as one typed-JSON file rather than key-per-preference: DataStore
 * preference keys carry a type that a flat store would lose (an Int read back
 * as a Long is an unreadable setting), and [SettingsBackup] already encodes
 * exactly that. Not SharedPreferences, which keeps the whole snapshot as one
 * string in memory for the life of the process.
 *
 * Everything that writes is shared by the process ([Mirror]). Dozens of
 * [SettingsRepository] instances live at once, each with one of these, and
 * when each encoded the store for itself a store with megabytes of themes in
 * it ran the heap out in seconds (#1622).
 */
class LockedSettings(context: Context) {

    private val device: Context = DirectBoot.deviceContext(context)

    private val mirror: Mirror by lazy {
        val file = File(device.filesDir, FILE_NAME)
        mirrors.getOrPut(file.path) { Mirror(AtomicFile(file)) }
    }

    /** Where builds before the file kept the mirror. Read until the first write. */
    private val legacyFile: File
        get() = File(device.dataDir, "shared_prefs/$LEGACY_PREFS.xml")

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * The mirrored preferences, or an empty set when nothing has been mirrored
     * yet (a first run that has never been unlocked, or an upgrade whose first
     * boot after install lands here). Empty means every setting falls back to
     * its default, which is a plain working keyboard.
     */
    @OptIn(ExperimentalSerializationApi::class)
    fun read(): Preferences {
        val stored = runCatching {
            mirror.file.openRead().buffered().use { json.decodeFromStream(JsonObject.serializer(), it) }
        }.getOrNull() ?: readLegacy() ?: return mutablePreferencesOf()
        return decode(stored)
    }

    private fun readLegacy(): JsonObject? {
        if (!legacyFile.exists()) return null
        val raw = device.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
            .getString(LEGACY_KEY, null) ?: return null
        return runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
    }

    /**
     * Republishes the real, credential-encrypted settings into the mirror,
     * minus the credentials. [source] is the snapshot the caller was handed,
     * which is how an already mirrored one is turned away for the price of a
     * map comparison; [latest] reads the store as it is when the write runs.
     *
     * Returns at once: the write happens on its own, and a burst of changes
     * queues one at most. It writes [latest] rather than [source] so a
     * collector that was slow to get here cannot put an older snapshot back
     * over a newer one.
     */
    fun write(source: Preferences, latest: suspend () -> Preferences) {
        val mirror = mirror
        if (source == mirror.lastWritten) return
        if (!mirror.queued.compareAndSet(false, true)) return
        writes.launch {
            mirror.lock.withLock {
                // Cleared before the read: a change landing after it queues
                // the next write.
                mirror.queued.set(false)
                val current = try {
                    latest()
                } catch (e: IOException) {
                    // The store's own collectors hear about this and deal
                    // with it; out here it would end the process.
                    DebugLog.e(LOG_TAG, "mirror could not read the store", e)
                    return@withLock
                }
                if (current == mirror.lastWritten) return@withLock
                // Noted even when it fails. Trying the same snapshot again on
                // the next emission would only fail the same way.
                mirror.lastWritten = current
                store(current)
            }
        }
    }

    /**
     * Applies [transform] to the mirror in place — the locked-mode stand-in for
     * `DataStore.edit`. Not atomic against what the real store holds; it does
     * not need to be, since a locked device has exactly one writer (the
     * keyboard) and the unlock that introduces the other one discards this copy
     * anyway.
     */
    suspend fun edit(transform: suspend (MutablePreferences) -> Unit) = mirror.lock.withLock {
        mirror.lastWritten = null
        val current = read().toMutablePreferences()
        transform(current)
        // Locked edits go through the same filter as [write]: a credential
        // typed into a tool panel on the lock screen must not be the thing
        // that lands it in unprotected storage.
        store(current)
    }

    /**
     * Drops the mirror, so a locked boot falls back to defaults. Only for a
     * deliberate wipe of every setting: the ordinary path back to an empty
     * mirror is a [write] of empty settings after unlock.
     */
    suspend fun clear() = mirror.lock.withLock {
        mirror.lastWritten = null
        mirror.file.delete()
        dropLegacy()
        mirror.revision.update { it + 1 }
    }

    /**
     * The mirror, re-emitted whenever it changes. Stands in for the DataStore
     * flow while locked so the keyboard's own toggles still move the UI.
     */
    fun snapshots(): Flow<Preferences> = mirror.revision.map { read() }.flowOn(Dispatchers.IO)

    /**
     * Writes [settings] to the file unless it already holds exactly that.
     * Called with the lock held.
     *
     * A mirror that cannot be written costs the next locked boot its latest
     * settings. That is never worth the keyboard the user is typing on, so a
     * full disk or a heap with no room left is logged and let go.
     */
    private fun store(settings: Preferences) {
        noteSize(settings)
        try {
            if (!holds(settings)) {
                val out = mirror.file.startWrite()
                var complete = false
                try {
                    encode(settings, out)
                    complete = true
                } finally {
                    if (complete) mirror.file.finishWrite(out) else mirror.file.failWrite(out)
                }
            }
            dropLegacy()
            mirror.revision.update { it + 1 }
        } catch (e: IOException) {
            DebugLog.e(LOG_TAG, "mirror not written", e)
        } catch (e: OutOfMemoryError) {
            DebugLog.e(LOG_TAG, "mirror not written", e)
        }
    }

    private fun encode(settings: Preferences, out: OutputStream) {
        val writer = out.bufferedWriter()
        SettingsBackup.writeSettings(settings, writer, includeSecrets = false)
        writer.flush()
    }

    /**
     * Whether the file already says what [settings] would. Every process start
     * asks this once, and rewriting the same file each time would wear the
     * flash for nothing.
     */
    private fun holds(settings: Preferences): Boolean = try {
        mirror.file.openRead().buffered().use { stored ->
            encode(settings, MatchingSink(stored))
            stored.read() == -1
        }
    } catch (_: IOException) {
        // No file yet, an unreadable one, or the first byte that differs.
        false
    }

    /**
     * Says once per process which settings make a large store large, by name
     * and length only, so a report of slowness or lost memory can name them.
     */
    private fun noteSize(settings: Preferences) {
        val sizes = settings.asMap().entries
            .mapNotNull { (key, value) -> (value as? String)?.let { key.name to it.length } }
            .sortedByDescending { it.second }
        val total = sizes.sumOf { it.second }
        if (total < LARGE_STORE_CHARS || !mirror.sizeNoted.compareAndSet(false, true)) return
        val largest = sizes.take(3).joinToString { (name, length) -> "$name ${length / 1024}K" }
        DebugLog.w(LOG_TAG, "large store, ${total / 1024}K chars: $largest")
    }

    private fun dropLegacy() {
        if (legacyFile.exists()) device.deleteSharedPreferences(LEGACY_PREFS)
    }

    private fun decode(obj: JsonObject): Preferences {
        val (entries, _) = SettingsBackup.decodeSettings(obj)
        val out = mutablePreferencesOf()
        entries.forEach { out.put(it) }
        return out
    }

    /** The process's one copy of what the mirror's writers have to agree on. */
    private class Mirror(val file: AtomicFile) {
        val lock = Mutex()

        /** Whether a write is waiting that has not read the store yet. */
        val queued = AtomicBoolean(false)

        /** Moves on every change to the file, so [snapshots] reads it again. */
        val revision = MutableStateFlow(0)

        /** Whether [noteSize] has had its say. */
        val sizeNoted = AtomicBoolean(false)

        /** The snapshot last mirrored, so the same one is not encoded again. */
        @Volatile
        var lastWritten: Preferences? = null
    }

    /** Checks what is written to it against [expected], and throws where they part. */
    private class MatchingSink(private val expected: InputStream) : OutputStream() {
        private val chunk = ByteArray(DEFAULT_BUFFER_SIZE)

        override fun write(b: Int) {
            if (expected.read() != (b and 0xFF)) throw Mismatch
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            var done = 0
            while (done < len) {
                val read = expected.read(chunk, 0, minOf(chunk.size, len - done))
                if (read < 0) throw Mismatch
                for (i in 0 until read) if (chunk[i] != b[off + done + i]) throw Mismatch
                done += read
            }
        }
    }

    private object Mismatch : IOException() {
        private fun readResolve(): Any = Mismatch

        override fun fillInStackTrace(): Throwable = this
    }

    companion object {
        /** File name under the device-protected `files` directory. */
        const val FILE_NAME = "locked_settings.json"

        /** The SharedPreferences the mirror used to live in, without `.xml`. */
        const val LEGACY_PREFS = "locked_settings"

        private const val LEGACY_KEY = "snapshot"

        private const val LOG_TAG = "settings"

        /** Characters of stored text past which [noteSize] speaks up. */
        private const val LARGE_STORE_CHARS = 1_000_000

        /** Keyed by path, so a test's own data directory gets its own mirror. */
        private val mirrors = ConcurrentHashMap<String, Mirror>()

        private val writes = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
