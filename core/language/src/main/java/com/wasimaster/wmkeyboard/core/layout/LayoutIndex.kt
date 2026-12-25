package com.wasimaster.wmkeyboard.core.layout

/**
 * The shipped layouts' index as the build writes it (see
 * `generateLayoutIndex`), searched where it lies: [bytes] is the file itself,
 * and an [AssetLayouts.Entry] is read out of its line when one is asked for.
 *
 * One entry per layout, held for the life of the process, was 580 KB of small
 * strings over 4,125 layouts, in the keyboard's process, which looks up the
 * handful that are switched on. The file and one number a line are 235 KB, and
 * a lookup is twelve comparisons over them, with nothing read from storage, so
 * it is safe on the main thread.
 *
 * A line is tab-separated: id, name, language, Keyman keyboard, its version,
 * and `1` for a desktop grid. One with fewer than three fields or no id is
 * skipped. The ids are plain ASCII (they are asset file names), which is what
 * lets one be compared with a String byte by byte; the names are UTF-8.
 */
internal class LayoutIndex(private val bytes: ByteArray) {

    /**
     * Where each line starts, in the order of the lines' ids.
     *
     * Sorted here rather than trusted to the file's order, which is by file
     * name and not quite the same (`a-b.wmlayout.json` sorts before
     * `a.wmlayout.json`). Nearly the same, though, so an insertion sort moves
     * almost nothing. A repeated id keeps its last line; the build writes each
     * id once.
     */
    private val starts: IntArray

    init {
        var sorted = IntArray(bytes.count { it == NEWLINE } + 1)
        var count = 0
        forEachLine { line ->
            var at = count
            while (at > 0 && compareIds(sorted[at - 1], line) > 0) at--
            if (at > 0 && compareIds(sorted[at - 1], line) == 0) {
                sorted[at - 1] = line
            } else {
                sorted.copyInto(sorted, at + 1, at, count)
                sorted[at] = line
                count++
            }
        }
        if (count != sorted.size) sorted = sorted.copyOf(count)
        starts = sorted
    }

    /** Where [id]'s line starts, or -1 when the index does not list it. */
    fun find(id: String): Int {
        var low = 0
        var high = starts.size - 1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val cmp = compareId(starts[mid], id)
            when {
                cmp < 0 -> low = mid + 1
                cmp > 0 -> high = mid - 1
                else -> return starts[mid]
            }
        }
        return -1
    }

    /** [id]'s entry, named or not; null when the index does not list it. */
    fun entry(id: String): AssetLayouts.Entry? = find(id).takeIf { it >= 0 }?.let(::entryAt)

    /** How many layouts the file lists before [id]'s, or -1 when it does not list [id]. */
    fun positionOf(id: String): Int {
        val line = find(id)
        return if (line < 0) -1 else starts.count { it < line }
    }

    /** Every line's entry, in file order. */
    fun entries(): List<AssetLayouts.Entry> = buildList(starts.size) { forEachLine { add(entryAt(it)) } }

    private fun entryAt(line: Int): AssetLayouts.Entry {
        val parts = String(bytes, line, endOf(line) - line, Charsets.UTF_8).split('\t')
        val keyman = parts.getOrNull(3)?.takeIf { it.isNotEmpty() }
            ?.let { KeymanBinding(it, parts.getOrNull(4).orEmpty()) }
        return AssetLayouts.Entry(parts[0], parts[1], parts[2], keyman, desktop = parts.getOrNull(5) == "1")
    }

    /** Hands [action] the start of each usable line, in file order. */
    private inline fun forEachLine(action: (Int) -> Unit) {
        var line = 0
        while (line < bytes.size) {
            val end = endOf(line)
            var tabs = 0
            for (i in line until end) if (bytes[i] == TAB) tabs++
            if (tabs >= 2 && bytes[line] != TAB) action(line)
            line = end + 1
        }
    }

    /** The newline that ends the line starting at [line], or the end of the file. */
    private fun endOf(line: Int): Int {
        var end = line
        while (end < bytes.size && bytes[end] != NEWLINE) end++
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

    /** The ids of two lines, in the same order as [compareId]. */
    private fun compareIds(a: Int, b: Int): Int {
        var i = 0
        // A tab sorts before every character an id has, so a shorter id comes first.
        while (bytes[a + i] == bytes[b + i] && bytes[a + i] != TAB) i++
        return bytes[a + i] - bytes[b + i]
    }

    private companion object {
        const val TAB = '\t'.code.toByte()
        const val NEWLINE = '\n'.code.toByte()
    }
}
