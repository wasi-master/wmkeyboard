package com.wasimaster.wmkeyboard.core.settings

import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlin.io.encoding.Base64

/**
 * The pictures a backup carries: the `files` map of a section, name to
 * base64, written out of the files and read into files one at a time.
 *
 * A sticker collection is tens or hundreds of megabytes. As one tree of
 * strings it has to fit in the heap, so a backup used to leave the sticker
 * packs out once they were over a share of it. One file at a time, the size of
 * the collection costs nothing.
 */
internal object BackupFiles {

    /** The sections whose `files` go through here. Their shape in the file is what it always was. */
    val SECTIONS = setOf(
        ConfigBackup.Section.STICKERS,
        ConfigBackup.Section.ICONS,
        ConfigBackup.Section.DYNAMIC_STICKERS,
    )

    const val KEY = "files"

    /** A multiple of three, so only the last piece is padded. */
    private const val CHUNK = 48 * 1024

    /** [input] as base64, written to [out] a piece at a time. */
    fun writeBase64(input: InputStream, out: OutputStream) {
        val buffer = ByteArray(CHUNK)
        while (true) {
            var filled = 0
            while (filled < CHUNK) {
                val n = input.read(buffer, filled, CHUNK - filled)
                if (n < 0) break
                filled += n
            }
            if (filled > 0) out.write(Base64.encodeToByteArray(buffer, 0, filled))
            if (filled < CHUNK) return
        }
    }
}

/**
 * What a reader of a backup keeps of each entry of a `files` map: gets the
 * entry's name and its base64, answers the string that stands for it in the
 * section handed on.
 */
fun interface BackupFileValues {
    fun keep(path: String, base64: String): String

    companion object {
        /** For listing a backup: the names, and of the contents only a pack's own description. */
        val NAMES_ONLY = BackupFileValues { path, base64 -> if (path.endsWith("/pack.json")) base64 else "" }
    }
}

/**
 * The files of a backup being restored, each put under [root] as it is read
 * and stood for by a marker the restore looks up with [find]. [close] deletes
 * what the restore did not take.
 */
class RestoredFiles(root: File) : BackupFileValues, Closeable {
    private val dir = File(root, "r" + System.nanoTime())
    private var count = 0

    override fun keep(path: String, base64: String): String {
        // Mime skips line breaks, as the decoder here before it did.
        val bytes = runCatching { Base64.Mime.decode(base64) }.getOrNull() ?: return ""
        dir.mkdirs()
        val name = (count++).toString()
        File(dir, name).writeBytes(bytes)
        return "$MARK${dir.name}/$name"
    }

    override fun close() {
        dir.deleteRecursively()
    }

    companion object {
        private const val MARK = "wmkb-file:"
        private val SHAPE = Regex("""r\d+/\d+""")

        /**
         * The file [value] stands for, or null when it is not a marker. A
         * marker written into a backup by hand names nothing but a file that
         * a restore itself put under [root].
         */
        fun find(root: File, value: String): File? {
            if (!value.startsWith(MARK)) return null
            val relative = value.removePrefix(MARK)
            return if (SHAPE.matches(relative)) File(root, relative).takeIf { it.isFile } else null
        }
    }
}
