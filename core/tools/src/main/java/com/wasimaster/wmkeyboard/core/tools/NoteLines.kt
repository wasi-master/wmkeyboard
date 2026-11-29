package com.wasimaster.wmkeyboard.core.tools

import java.util.Locale

/**
 * Where the note-line chip (#1099) puts the next line: on a line of its own,
 * on the line the last one is on, or as the note has the two.
 */
enum class NoteLineJoin { OWN_LINE, SAME_LINE, AS_IN_NOTE }

/**
 * The lines of the user's notes, for the chip that types a quote from them
 * line by line (#1099). Type the first words of a line in a note and the chip
 * offers the whole line; take it, or type the line out, and the chip offers
 * the line after it, and so on down the note.
 *
 * Lines are matched by their words: case, runs of spaces and a leading list,
 * quote or heading mark (`- `, `1. `, `> `, `# `, a task box) don't count, and
 * the line typed is the note's own, without that mark. A start needs
 * [MIN_CHARS] characters and two words, and so does a whole line before the
 * chip offers the next one, so "ok" or "Hi" typed in a chat never pulls a line
 * out of a note. A shorter line after one already in the field still offers
 * the line after it, as the two together are enough.
 *
 * The user can have a line end at marks of their own too ([marks], "." or
 * ";"). A mark ends a line only with a space or the line's end after it, so
 * "wmkeyboard.pages" and "tl;dr" stay whole. The mark is left off the line it
 * ends and goes in with the next one; the last line of a note keeps its own.
 *
 * Built off the main thread whenever the notes change; [match] is a binary
 * search, cheap enough for every keystroke.
 */
class NoteLines private constructor(
    private val sources: List<Source>,
    /** Every line's key, sorted by key, then by note and line. */
    private val entries: List<Entry>,
    /** The characters that end a line besides a line break; "" for none. */
    private val marks: String,
    private val join: NoteLineJoin,
) {
    /** One note: what the chip calls it, and its lines. */
    private class Source(val name: String, val lines: List<Line>)

    /**
     * A line as it goes in, without its list mark, and its [key]. [mark] ended
     * it in the note, and goes in before the next line; [joined] when the
     * note has that one on the same line of text.
     */
    private class Line(val text: String, val key: String, val mark: String = "", val joined: Boolean = false)

    private class Entry(val key: String, val source: Int, val line: Int)

    /**
     * A line to offer. [typed] is the start it finishes, or "" when it is the
     * line after one already in the field; [replaceSpan] characters before
     * the caret give way to [insert].
     */
    data class Hit(
        val source: String,
        val line: String,
        val typed: String,
        val replaceSpan: Int,
        val insert: String,
    )

    val isEmpty: Boolean get() = entries.isEmpty()

    /**
     * The line for the text before the caret, [before], of which only the end
     * was read when [truncated]. What the caret is after decides: a whole
     * line of a note asks for the next one, put where [join] says; a blank
     * line just after one (Enter pressed) asks for the next one there; the
     * first words of a line ask for the rest of it.
     */
    fun match(before: String, truncated: Boolean): Hit? {
        if (entries.isEmpty() || before.isEmpty()) return null
        val cut = before.lastIndexOf('\n')
        val current = before.substring(cut + 1)
        if (current.isBlank()) {
            if (cut < 0) return null
            val last = lastLine(before.substring(0, cut), truncated) ?: return null
            val next = sources[last.source].lines[last.line + 1]
            return Hit(sources[last.source].name, next.text, typed = "", replaceSpan = 0, insert = next.text)
        }
        lastLine(before, truncated)?.let { return follow(it, current) }
        val from = cut + 1 + lineStart(current, 0, current.length)
        // With no line break or mark in what was read, and not all of it
        // read, where the line starts is unknown.
        if (from == 0 && truncated) return null
        val typed = before.substring(from).trimStart()
        val key = keyOf(typed)
        if (!longEnough(key)) return null
        var best: Entry? = null
        var index = lowerBound(key)
        var scanned = 0
        while (index < entries.size && scanned < MAX_SCAN) {
            val entry = entries[index]
            if (!entry.key.startsWith(key)) break
            // A line no longer than what was typed has nothing left to offer.
            if (entry.key.length > key.length && (best == null || before(entry, best))) best = entry
            index++
            scanned++
        }
        val found = best ?: return null
        val line = sources[found.source].lines[found.line].text
        return Hit(sources[found.source].name, line, typed = typed, replaceSpan = typed.length, insert = line)
    }

    /**
     * The line after [last], which [current], the field's line so far, ends
     * with. The mark between the two goes in too, unless one is typed there
     * already, and the spaces after the words give way to it.
     */
    private fun follow(last: Entry, current: String): Hit {
        val source = sources[last.source]
        val line = source.lines[last.line]
        val next = source.lines[last.line + 1].text
        val words = current.trimEnd()
        val mark = if (words.last() in marks) "" else line.mark
        val gap = when (join) {
            NoteLineJoin.OWN_LINE -> "\n"
            NoteLineJoin.SAME_LINE -> " "
            NoteLineJoin.AS_IN_NOTE -> if (line.joined) " " else "\n"
        }
        val replaced = if (gap == "\n" && mark.isEmpty()) 0 else current.length - words.length
        return Hit(source.name, next, typed = "", replaceSpan = replaced, insert = mark + gap + next)
    }

    /**
     * The note line that the last line of [text] is, or ends with, and that
     * has another after it in its note. Lines on one line of the field have
     * a mark between them, or with [NoteLineJoin.SAME_LINE] only a space, so
     * then each word may be where the last one starts, the longest first.
     */
    private fun lastLine(text: String, truncated: Boolean): Entry? {
        val from = text.lastIndexOf('\n') + 1
        var end = text.length
        while (end > from && (text[end - 1].isWhitespace() || text[end - 1] in marks)) end--
        if (end == from) return null
        if (join != NoteLineJoin.SAME_LINE) {
            val start = lineStart(text, from, end)
            return if (start == 0 && truncated) null else withNext(text, start, end)
        }
        for (start in from until end) {
            if (start == 0 && truncated) continue
            if (text[start].isWhitespace() || (start > from && !text[start - 1].isWhitespace())) continue
            withNext(text, start, end)?.let { return it }
        }
        return null
    }

    /** Where the last line in `[from, end)` of [text] starts: after the last mark with a space after it. */
    private fun lineStart(text: String, from: Int, end: Int): Int {
        var k = end - 2
        while (k >= from) {
            if (text[k] in marks && text[k + 1].isWhitespace()) return k + 1
            k--
        }
        return from
    }

    /** The first note's line that `[start, end)` of [text] is, with one after it. */
    private fun withNext(text: String, start: Int, end: Int): Entry? {
        val key = keyOf(text.substring(start, end))
        if (key.isEmpty()) return null
        var index = lowerBound(key)
        while (index < entries.size && entries[index].key == key) {
            val entry = entries[index]
            if (entry.line + 1 < sources[entry.source].lines.size && (longEnough(key) || follows(entry, text, start))) return entry
            index++
        }
        return null
    }

    /** Whether the lines before [entry] in its note end `[0, start)` of [text], as many as make it long enough. */
    private fun follows(entry: Entry, text: String, start: Int): Boolean {
        val lines = sources[entry.source].lines
        var rest = keyOf(text.substring(0, start))
        var key = entry.key
        var at = entry.line
        while (!longEnough(key)) {
            if (--at < 0) return false
            val line = lines[at].key
            rest = rest.trimEnd { it.isWhitespace() || it in marks }
            if (rest != line && !rest.endsWith(" $line")) return false
            rest = rest.dropLast(line.length)
            key = "$line $key"
        }
        return true
    }

    private fun lowerBound(key: String): Int {
        var low = 0
        var high = entries.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (entries[mid].key < key) low = mid + 1 else high = mid
        }
        return low
    }

    private fun before(a: Entry, b: Entry): Boolean =
        a.source < b.source || (a.source == b.source && a.line < b.line)

    companion object {
        /** Characters of the field read for this chip: a line longer than this is not matched. */
        const val LOOKBEHIND = 400

        /** The shortest start, or whole line, that raises the chip. */
        const val MIN_CHARS = 10

        /** Lines read across all the notes, the first notes first. */
        const val MAX_LINES = 60_000

        /** Lines starting with the same words looked at before the first note's is taken. */
        private const val MAX_SCAN = 256

        /**
         * The lines of [notes], each a name and a body, in the order they
         * should win a tie. Each character of [marks] but a space ends a line
         * as a line break does, and [join] says where the next one goes.
         */
        fun build(
            notes: List<Pair<String, String>>,
            marks: String = "",
            join: NoteLineJoin = NoteLineJoin.OWN_LINE,
        ): NoteLines {
            val ends = marks.filterNot { it.isWhitespace() }
            val sources = ArrayList<Source>()
            val entries = ArrayList<Entry>()
            for ((name, body) in notes) {
                if (entries.size >= MAX_LINES) break
                val lines = linesOf(body, ends)
                if (lines.isEmpty()) continue
                val source = sources.size
                sources += Source(name, lines)
                lines.forEachIndexed { index, line ->
                    if (entries.size < MAX_LINES) entries += Entry(line.key, source, index)
                }
            }
            entries.sortWith(compareBy<Entry>({ it.key }, { it.source }, { it.line }))
            return NoteLines(sources, entries, ends, join)
        }

        /** [body]'s lines, cut again after each of [marks] with a space or the line's end after it. */
        private fun linesOf(body: String, marks: String): List<Line> {
            val out = ArrayList<Line>()
            for (raw in body.split('\n')) {
                val line = stripMark(raw).trim()
                var from = 0
                for (k in line.indices) {
                    val last = k == line.lastIndex
                    if (!last && !(line[k] in marks && line[k + 1].isWhitespace())) continue
                    val part = line.substring(from, k + 1).trim()
                    from = k + 1
                    val text = part.trimEnd { it.isWhitespace() || it in marks }
                    val key = keyOf(text)
                    if (key.isNotEmpty()) out += Line(text, key, part.substring(text.length).trim(), joined = !last)
                }
            }
            // Nothing follows the last line to bring its mark in, so it keeps it.
            out.lastOrNull()?.let { if (it.mark.isNotEmpty()) out[out.lastIndex] = Line(it.text + it.mark, it.key) }
            return out
        }

        private fun longEnough(key: String): Boolean = key.length >= MIN_CHARS && ' ' in key

        /** A leading list, task, quote or heading mark. */
        private val MARK by lazy {
            Regex("""^\s*(?:(?:>\s?)+|[-*+]\s+(?:\[[ xX]\]\s+)?|\d{1,3}[.)]\s+|#{1,6}\s+)""")
        }

        private fun stripMark(line: String): String {
            val match = MARK.find(line) ?: return line
            return line.substring(match.range.last + 1)
        }

        /** The line as it is matched: no mark, lowercase, one space between words. */
        internal fun keyOf(text: String): String {
            val bare = stripMark(text).lowercase(Locale.ROOT)
            val out = StringBuilder(bare.length)
            var space = false
            for (ch in bare) {
                if (ch.isWhitespace()) {
                    space = out.isNotEmpty()
                } else {
                    if (space) out.append(' ')
                    space = false
                    out.append(ch)
                }
            }
            return out.toString()
        }
    }
}
