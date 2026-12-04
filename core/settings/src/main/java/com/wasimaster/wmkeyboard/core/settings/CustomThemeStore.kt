package com.wasimaster.wmkeyboard.core.settings

import android.content.Context
import android.util.AtomicFile
import com.wasimaster.wmkeyboard.core.debug.DebugLog
import com.wasimaster.wmkeyboard.core.directboot.DirectBoot
import com.wasimaster.wmkeyboard.core.theme.ThemeCodec
import com.wasimaster.wmkeyboard.core.theme.ThemeSpec
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * The user's own themes, in a file of their own rather than as one string in
 * the settings store (#1622).
 *
 * Imported key art is paths of thousands of points, and a few hundred themes
 * came to seventeen million characters. As a preference that was decoded
 * whole, encoded whole into a string and then into bytes on every theme edit,
 * and the bytes again on every other setting written, which ran a 256 MB heap
 * out. Here the list is written and read as a stream, and the settings hold
 * only a token naming the write, so a write still reaches every collector.
 *
 * Device-protected storage, like [LockedSettings]: the keyboard draws a
 * custom theme before the first unlock, and the mirror carries only the token.
 * Themes are configuration, which the mirror already kept there.
 *
 * One instance per file for the process, shared by every repository, so the
 * list decoded last is shared too and an unchanged token costs nothing.
 */
internal class CustomThemeStore private constructor(private val file: AtomicFile) {

    private val lock = Any()

    /** The token last written or read, and the list it stands for. */
    @Volatile
    private var cached: Pair<String, List<ThemeSpec>>? = null

    private var sizeNoted = false

    /** The themes [token] stands for: the file, which always holds the newest write. */
    fun read(token: String): List<ThemeSpec> {
        cached?.let { (held, themes) -> if (held == token) return themes }
        synchronized(lock) {
            cached?.let { (held, themes) -> if (held == token) return themes }
            val themes = load()
            cached = token to themes
            return themes
        }
    }

    /** Writes [themes] and returns the token for the settings to hold. */
    fun save(themes: List<ThemeSpec>): String = synchronized(lock) {
        val token = TOKEN_PREFIX + System.currentTimeMillis() + "-" + writes.incrementAndGet()
        val out = file.startWrite()
        try {
            val buffered = out.buffered()
            ThemeCodec.encodeListTo(themes, buffered)
            buffered.flush()
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
        cached = token to themes
        token
    }

    /** Deletes the file, for a reset of every setting. */
    fun clear() = synchronized(lock) {
        file.delete()
        cached = null
    }

    private fun load(): List<ThemeSpec> {
        val base = file.baseFile
        return try {
            val themes = file.openRead().buffered().use { ThemeCodec.decodeListFrom(it) }
            noteSize(base, themes.size)
            themes
        } catch (_: FileNotFoundException) {
            emptyList()
        } catch (e: Exception) {
            // Set aside rather than left to be overwritten by the next edit,
            // which would start from the empty list answered here.
            DebugLog.e(LOG_TAG, "custom themes did not read, kept as ${CORRUPT_SUFFIX.drop(1)}", e)
            base.renameTo(File(base.path + CORRUPT_SUFFIX))
            emptyList()
        }
    }

    private fun noteSize(base: File, count: Int) {
        val bytes = base.length()
        if (bytes < LARGE_FILE_BYTES || sizeNoted) return
        sizeNoted = true
        DebugLog.w(LOG_TAG, "custom themes: $count in ${bytes / 1024}K")
    }

    companion object {
        /** File name under the device-protected `files` directory. */
        const val FILE_NAME = "custom_themes.json"

        /** What a token starts with; anything else in the preference is themes stored inline by an older build. */
        private const val TOKEN_PREFIX = "@file:"

        private const val CORRUPT_SUFFIX = ".corrupt"

        private const val LOG_TAG = "settings"

        private const val LARGE_FILE_BYTES = 1_000_000L

        private val writes = AtomicLong()

        /** Keyed by path, so a test's own data directory gets its own store. */
        private val stores = ConcurrentHashMap<String, CustomThemeStore>()

        fun get(context: Context): CustomThemeStore {
            val file = File(DirectBoot.deviceContext(context).filesDir, FILE_NAME)
            return stores.getOrPut(file.path) { CustomThemeStore(AtomicFile(file)) }
        }

        /** Whether a stored value is a token for the file rather than inline themes. */
        fun isToken(stored: String): Boolean = stored.startsWith(TOKEN_PREFIX)
    }
}
