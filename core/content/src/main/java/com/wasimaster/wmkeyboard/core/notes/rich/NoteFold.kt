package com.wasimaster.wmkeyboard.core.notes.rich

/**
 * A note's text, or a run of its lines, with the folded lines left out
 * (#1588): what an editor draws, and the way between the offsets of the two.
 *
 * The editor still edits [source]. Only what it draws, and the offsets a
 * finger or the caret has there, are [text]'s. An offset in folded text is
 * shown at the end of the line above it, and the end of that line is its own
 * offset, so typing there goes on the heading and never into what is folded.
 */
class NoteFold private constructor(
    val source: String,
    val text: String,
    /** For each line of [text], the line of [source] it is. */
    val lines: List<Int>,
    private val cuts: List<Cut>,
) {
    /**
     * `[start, end)` of the source left out; it is at [at] in the text. At
     * the [top] there is no line above it to be on the end of.
     */
    private class Cut(val start: Int, val end: Int, val at: Int, val top: Boolean = false)

    /** Whether anything is left out; when not, [text] is [source] and the offsets are the same. */
    val any: Boolean get() = cuts.isNotEmpty()

    /** Whether nothing is left to draw. */
    val all: Boolean get() = lines.isEmpty()

    /** Where the source's [offset] is in [text]. */
    fun shown(offset: Int): Int {
        var out = offset.coerceIn(0, source.length)
        for (cut in cuts) {
            if (offset <= cut.start) break
            out -= minOf(offset, cut.end) - cut.start
        }
        return out.coerceIn(0, text.length)
    }

    /** Where [text]'s [offset] is in the source. */
    fun source(offset: Int): Int {
        var out = offset.coerceIn(0, text.length)
        for (cut in cuts) {
            if (offset < cut.at || (offset == cut.at && !cut.top)) break
            out += cut.end - cut.start
        }
        return out.coerceIn(0, source.length)
    }

    /** Whether the source's [offset] is in text left out. */
    fun hides(offset: Int): Boolean =
        cuts.any { if (it.top) offset < it.end else offset > it.start && offset <= it.end }

    companion object {
        /** [source] without the lines [hidden] says, by line. */
        fun of(source: String, hidden: (Int) -> Boolean): NoteFold {
            val starts = ArrayList<Int>()
            var next = 0
            while (true) {
                starts += next
                val nl = source.indexOf('\n', next)
                if (nl < 0) break
                next = nl + 1
            }
            fun end(line: Int) = if (line + 1 < starts.size) starts[line + 1] - 1 else source.length
            val shown = starts.indices.filterNot(hidden)
            if (shown.size == starts.size) return NoteFold(source, source, shown, emptyList())
            if (shown.isEmpty()) return NoteFold(source, "", emptyList(), listOf(Cut(0, source.length, 0, top = true)))
            val cuts = ArrayList<Cut>()
            val text = StringBuilder()
            var line = 0
            while (line < starts.size) {
                if (!hidden(line)) {
                    if (line != shown.first()) text.append('\n')
                    text.append(source, starts[line], end(line))
                    line++
                    continue
                }
                var last = line
                while (last + 1 < starts.size && hidden(last + 1)) last++
                // The line break before the hidden lines goes with them; at the top, the one after.
                cuts += if (line == 0) Cut(0, starts[last + 1], 0, top = true) else Cut(end(line - 1), end(last), text.length)
                line = last + 1
            }
            return NoteFold(source, text.toString(), shown, cuts)
        }
    }
}
