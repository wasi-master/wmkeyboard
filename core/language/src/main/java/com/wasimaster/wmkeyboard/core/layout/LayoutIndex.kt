package com.wasimaster.wmkeyboard.core.layout

import java.nio.ByteBuffer
import java.util.TreeMap

/**
 * The shipped layouts' index as the build writes it (see
 * `generateLayoutIndex`), searched where it lies: [bytes] is the file itself,
 * mapped out of the APK, and an [AssetLayouts.Entry] is read out of its line
 * when one is asked for.
 *
 * One entry per layout, held for the life of the process, was 580 KB of small
 * strings over 4,125 layouts, in the keyboard's process, which looks up the
 * handful that are switched on. The file on the heap with a number a line was
 * still 235 KB of that process's own memory. Mapped, it is file pages the
 * kernel can drop, of which a lookup touches a few: a dozen comparisons, each
 * at the start of a line. A page that is not in memory costs one small read
 * from storage, which the main thread may meet; nothing else here does.
 *
 * A line is tab-separated: id, name, language, Keyman keyboard, its version,
 * and `1` for a desktop grid. The ids are plain ASCII (they are asset file
 * names), which is what lets one be compared with a String byte by byte; the
 * names are UTF-8. The lines are in the order of their ids, each id once,
 * which is what the search stands on: the build writes them so, and [of] puts
 * any other text into that form.
 *
 * Reads are absolute, so one instance is safe to share across threads.
 */
internal class LayoutIndex private constructor(private val bytes: ByteBuffer) {

    private val length = bytes.limit()

    /**
     * Where [id]'s line starts, in bytes, or -1 when the index does not list
     * it. It grows in the order of [entries], so it ranks two layouts too.
     */
    fun find(id: String): Int {
        // Both are always the start of a line, or the end of the file.
        var low = 0
        var high = length
        while (low < high) {
            var line = (low + high) ushr 1
            while (line > low && bytes[line - 1] != NEWLINE) line--
            val cmp = compareId(line, id)
            when {
                cmp < 0 -> low = endOf(line) + 1
                cmp > 0 -> high = line
                else -> return line
            }
        }
        return -1
    }

    /** [id]'s entry, named or not; null when the index does not list it. */
    fun entry(id: String): AssetLayouts.Entry? = find(id).takeIf { it >= 0 }?.let(::entryAt)

    /** Every line's entry, in file order. */
    fun entries(): List<AssetLayouts.Entry> = buildList {
        var line = 0
        while (line < length) {
            add(entryAt(line))
            line = endOf(line) + 1
        }
    }

    private fun entryAt(line: Int): AssetLayouts.Entry {
        val text = ByteArray(endOf(line) - line) { bytes[line + it] }
        val parts = text.decodeToString().split('\t')
        val keyman = parts.getOrNull(3)?.takeIf { it.isNotEmpty() }
            ?.let { KeymanBinding(it, parts.getOrNull(4).orEmpty()) }
        return AssetLayouts.Entry(parts[0], parts[1], parts[2], keyman, desktop = parts.getOrNull(5) == "1")
    }

    /** The newline that ends the line starting at [line], or the end of the file. */
    private fun endOf(line: Int): Int {
        var end = line
        while (end < length && bytes[end] != NEWLINE) end++
        return end
    }

    /** The id of the line at [line] against [id], in String's own order. */
    private fun compareId(line: Int, id: String): Int {
        var i = 0
        while (true) {
            val b = bytes[line + i]
            if (b == TAB) return if (i == id.length) 0 else -1
            if (i == id.length) return 1
            val diff = b.toInt() - id[i].code
            if (diff != 0) return diff
            i++
        }
    }

    companion object {
        private const val TAB = '\t'.code.toByte()
        private const val NEWLINE = '\n'.code.toByte()

        val EMPTY = LayoutIndex(ByteBuffer.allocate(0))

        /**
         * The build's own file, taken at its word that it is in order. The APK
         * that carries it carries this class, so the two cannot disagree, and
         * checking would read in the very pages a lookup leaves alone.
         */
        fun ofBuilt(file: ByteBuffer): LayoutIndex = LayoutIndex(file)

        /**
         * [text]'s lines, in any order, on the heap: for a build whose index
         * cannot be mapped, or that has none. A line with fewer than three
         * fields or no id is skipped, and a repeated id keeps its last line.
         */
        fun of(text: String): LayoutIndex {
            val byId = TreeMap<String, String>()
            for (line in text.split('\n')) {
                val tab = line.indexOf('\t')
                if (tab > 0 && line.indexOf('\t', tab + 1) >= 0) byId[line.substring(0, tab)] = line
            }
            val sorted = buildString { for (line in byId.values) append(line).append('\n') }
            return LayoutIndex(ByteBuffer.wrap(sorted.encodeToByteArray()))
        }
    }
}
