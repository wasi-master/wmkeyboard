package com.wasimaster.wmkeyboard.core.emoji

import com.wasimaster.wmkeyboard.core.util.SnapshotFile
import java.io.File
import java.security.MessageDigest

/**
 * The emoji [EmojiRenderCheck] found the phone cannot draw, kept from one
 * start of the keyboard to the next.
 *
 * Asking the font about the whole catalog lays out some 1,700 emoji, and the
 * platform keeps those layouts for the life of the process. The answer only
 * moves with the fonts and the catalog, so [key] names both, and a start
 * that finds its own key asks again only about the emoji that were missing.
 * One of them drawing means the phone's font has been updated underneath the
 * key (Android 12 and later do that without a system update), and everything
 * is asked again.
 */
internal object HiddenEmojiFile {

    /** Raise when [EmojiRenderCheck] itself would answer differently. */
    private const val VERSION = 1

    /**
     * What the answer for [emojis] depends on. [fonts] is whatever tells one
     * state of the phone's fonts from another: the system build, and the
     * font files with their sizes and dates.
     */
    fun key(emojis: List<String>, fonts: List<String>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        for (part in listOf(VERSION.toString()) + fonts + emojis) {
            digest.update(part.toByteArray())
            digest.update(0)
        }
        return digest.digest().joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }
    }

    /** [file] by its path, size and date, for [key]; one that cannot be read is told by its path alone. */
    fun stamp(file: File): String = "${file.path}:${file.length()}:${file.lastModified()}"

    /**
     * Which of [emojis] cannot be drawn: what [file] says when it was written
     * under [key] and [sweep] still cannot draw any of those, else [sweep]
     * over all of them, written down for next time. [file] null, unreadable
     * or unwritable is a sweep each time and nothing worse. One at a time: a
     * sweep the settings have overtaken still runs to its end, and both
     * would write the same file.
     */
    @Synchronized
    fun resolve(
        file: File?,
        key: String,
        emojis: List<String>,
        sweep: (Collection<String>) -> Set<String>,
    ): Set<String> {
        val known = file?.let { read(it, key) }
        if (known != null && sweep(known).size == known.size) return known
        val found = sweep(emojis)
        if (file != null) {
            runCatching { SnapshotFile.writeAtomically(file, (listOf(key) + found).joinToString("\n").toByteArray()) }
        }
        return found
    }

    /** The emoji in [file], or null unless it was written under [key]. */
    private fun read(file: File, key: String): Set<String>? {
        val lines = runCatching { file.takeIf { it.isFile }?.readLines() }.getOrNull() ?: return null
        if (lines.firstOrNull() != key) return null
        return lines.drop(1).filterTo(HashSet()) { it.isNotEmpty() }
    }
}
