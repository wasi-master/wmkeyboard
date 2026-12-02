package com.wasimaster.wmkeyboard.core.notes.rich

import com.wasimaster.wmkeyboard.core.notes.rich.NoteMarkup.Line
import com.wasimaster.wmkeyboard.core.notes.rich.NoteMarkup.LineKind

/**
 * The shape of a note (#1588): what is under each heading, and where its
 * lists start and end. The editors and the read view fold a heading's
 * section by it and keep the heading above a long section in view, and the
 * clipboard's search reads the links of a whole list or section by it.
 *
 * Folding is only ever a way of looking at the note. Nothing here, and
 * nothing that uses it, changes the text.
 *
 * Pure Kotlin, like [NoteMarkup], over the lines it reads.
 */
object NoteOutline {

    /**
     * A heading and the lines under it: [line] is the heading's own, and
     * [lastLine] the last one before the next heading of its [level] or
     * above, so a subheading's lines belong to the headings over it too.
     */
    data class Section(val line: Int, val lastLine: Int, val level: Int)

    /** Every heading's section with anything in it, in the note's order. */
    fun sections(lines: List<Line>): List<Section> =
        (lines.indices).mapNotNull { sectionAt(lines, it) }.filter { hasContent(lines, it) }

    /** The section of the heading on [line]; null when it is not a heading. */
    fun sectionAt(lines: List<Line>, line: Int): Section? {
        val heading = lines.getOrNull(line)?.takeIf { it.kind == LineKind.HEADING } ?: return null
        var last = line
        for (k in line + 1..lines.lastIndex) {
            val next = lines[k]
            if (next.kind == LineKind.HEADING && next.level <= heading.level) break
            last = k
        }
        return Section(line, last, heading.level)
    }

    /** Whether [section] holds more than blank lines: an empty one has nothing to fold. */
    fun hasContent(lines: List<Line>, section: Section): Boolean =
        (section.line + 1..section.lastLine).any { !blank(lines[it]) }

    /** The innermost section [line] is in, its own when it is a heading; null before the first heading. */
    fun sectionOf(sections: List<Section>, line: Int): Section? =
        sections.lastOrNull { line >= it.line && line <= it.lastLine }

    /**
     * Which lines the folded headings hide. [folded] holds headings by line;
     * one that has no section any more hides nothing. A section's trailing
     * blank lines stay, so the next heading keeps its gap above.
     */
    fun hidden(lines: List<Line>, folded: Set<Int>): BooleanArray {
        val out = BooleanArray(lines.size)
        if (folded.isEmpty()) return out
        for (section in sections(lines)) {
            if (section.line !in folded) continue
            var last = section.lastLine
            while (last > section.line && blank(lines[last])) last--
            for (k in section.line + 1..last) out[k] = true
        }
        return out
    }

    /** The [folded] headings that hide [line], so the caret going there can open them; empty when it shows. */
    fun hiding(lines: List<Line>, folded: Set<Int>, line: Int): Set<Int> {
        if (folded.isEmpty() || !hidden(lines, folded).getOrElse(line) { false }) return emptySet()
        return folded.filterTo(HashSet()) { at -> sectionAt(lines, at)?.let { line > it.line && line <= it.lastLine } == true }
    }

    /**
     * [folded], headings by line in [before], carried over an edit to
     * [after]: those before it stay, those after it move by how far the note
     * grew, and one in it stays while its line is still a heading, so its
     * words can be edited folded. One with a new line right under it opens,
     * as that line is where the writing goes on. [afterLines] are [after]'s
     * lines when the caller has read them already.
     */
    fun carry(before: String, after: String, folded: Set<Int>, afterLines: List<Line>? = null): Set<Int> {
        if (folded.isEmpty() || before == after) return folded
        val a = before.split('\n')
        val b = after.split('\n')
        val moved = b.size - a.size
        val max = minOf(a.size, b.size)
        var same = 0
        while (same < max && a[same] == b[same]) same++
        var tail = 0
        while (tail < max - same && a[a.size - 1 - tail] == b[b.size - 1 - tail]) tail++
        val lines = afterLines ?: NoteMarkup.lines(after)
        return folded.mapNotNullTo(HashSet()) { line ->
            val to = when {
                line < same -> line.takeUnless { moved > 0 && same == line + 1 }
                line >= a.size - tail -> line + moved
                moved == 0 || line == same -> line
                else -> null
            }
            to?.takeIf { lines.getOrNull(it)?.kind == LineKind.HEADING }
        }
    }

    /**
     * [folded] as keys that outlast an edit made elsewhere, for keeping the
     * folds of a note between visits. A key is a number made from the
     * heading's text, with its place among those with the same one: nothing
     * the heading says can be read from it.
     */
    fun foldKeys(source: String, lines: List<Line>, folded: Set<Int>): Set<String> =
        headingKeys(source, lines).filterKeys { it in folded }.values.toSet()

    /** The headings of [source] that [keys] name; see [foldKeys]. */
    fun foldedBy(source: String, lines: List<Line>, keys: Set<String>): Set<Int> =
        if (keys.isEmpty()) emptySet() else headingKeys(source, lines).filterValues { it in keys }.keys.toSet()

    private fun headingKeys(source: String, lines: List<Line>): Map<Int, String> {
        val seen = HashMap<Int, Int>()
        val out = HashMap<Int, String>()
        for ((k, line) in lines.withIndex()) {
            if (line.kind != LineKind.HEADING) continue
            val hash = source.substring(line.start, line.end).trim().hashCode()
            val nth = seen.getOrDefault(hash, 0)
            seen[hash] = nth + 1
            out[k] = "$hash.$nth"
        }
        return out
    }

    /** While a line in [from]..[to] is at the top of the screen, the heading on [heading] stays above it. */
    data class Sticky(val heading: Int, val from: Int, val to: Int)

    /**
     * Where a heading stays in view while what is under it scrolls: the lines
     * up to the next heading of any level, or with [listsOnly] each list
     * among them. None overlap, and they are in the note's order.
     */
    fun stickies(source: String, lines: List<Line>, listsOnly: Boolean): List<Sticky> {
        val out = ArrayList<Sticky>()
        var k = 0
        while (k < lines.size) {
            if (lines[k].kind != LineKind.HEADING) {
                k++
                continue
            }
            var end = k
            while (end + 1 < lines.size && lines[end + 1].kind != LineKind.HEADING) end++
            if (!listsOnly) {
                if (end > k) out += Sticky(k, k + 1, end)
            } else {
                for (list in lists(source, lines, k + 1, end)) out += Sticky(k, list.first, list.last)
            }
            k = end + 1
        }
        return out
    }

    private fun lists(source: String, lines: List<Line>, from: Int, to: Int): List<IntRange> {
        val out = ArrayList<IntRange>()
        var k = from
        while (k <= to) {
            val list = if (lines[k].isItem) listAround(source, lines.subList(0, to + 1), k) else null
            if (list == null) {
                k++
            } else {
                out += maxOf(list.first, from)..list.last
                k = list.last + 1
            }
        }
        return out
    }

    /**
     * The list [line] is in, as its first and last lines, or null when it is
     * in none. A list is its items, the lines that carry on an item's text,
     * and a blank line between two items of the same kind or under an item.
     */
    fun listAround(source: String, lines: List<Line>, line: Int): IntRange? {
        var first = -1
        var last = -1
        var gap = false
        for ((k, at) in lines.withIndex()) {
            val item = at.isItem
            when {
                item && first >= 0 && (!gap || at.indent > 0 || at.kind == lines[first].kind) -> last = k
                item -> {
                    if (first >= 0 && line in first..last) return first..last
                    first = k
                    last = k
                }
                first < 0 -> Unit
                blank(source, at) -> {
                    gap = true
                    continue
                }
                carriesOn(source, at, gap) -> last = k
                else -> {
                    if (line in first..last) return first..last
                    first = -1
                }
            }
            gap = false
            if (first > line) return null
        }
        return if (first >= 0 && line in first..last) first..last else null
    }

    private val Line.isItem: Boolean
        get() = kind == LineKind.BULLET || kind == LineKind.NUMBERED || kind == LineKind.TODO

    /** Whether a line that is not an item belongs to the item above: indented under it, or its text run on. */
    private fun carriesOn(source: String, line: Line, afterGap: Boolean): Boolean {
        val indented = source.startsWith("  ", line.start) || source.startsWith("\t", line.start)
        return indented || (!afterGap && line.kind == LineKind.PARAGRAPH)
    }

    /** A line with nothing on it. Only an empty one: the lines alone cannot say what is on a paragraph. */
    private fun blank(line: Line): Boolean = line.end == line.start

    private fun blank(source: String, line: Line): Boolean =
        line.kind == LineKind.PARAGRAPH && (line.start until line.end).all { source[it].isWhitespace() }
}
