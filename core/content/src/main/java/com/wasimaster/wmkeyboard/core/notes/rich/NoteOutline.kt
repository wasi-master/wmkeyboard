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

    /**
     * [folded], headings by line in [before], carried over an edit to
     * [after]: each heading is found again by its text, the lines before the
     * edit by their number and those after it by how far the note grew. A
     * heading the edit rewrote, or turned into something else, opens.
     */
    fun carry(before: String, after: String, folded: Set<Int>): Set<Int> {
        if (folded.isEmpty() || before == after) return folded
        val a = before.split('\n')
        val b = after.split('\n')
        val moved = b.size - a.size
        val max = minOf(a.size, b.size)
        var same = 0
        while (same < max && a[same] == b[same]) same++
        val lines = NoteMarkup.lines(after)
        return folded.mapNotNullTo(HashSet()) { line ->
            val text = a.getOrNull(line) ?: return@mapNotNullTo null
            val to = if (line < same) line else line + moved
            to.takeIf { b.getOrNull(it) == text && lines.getOrNull(it)?.kind == LineKind.HEADING }
        }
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
