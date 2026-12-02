package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.notes.rich.NoteDraft
import com.wasimaster.wmkeyboard.core.notes.rich.NoteMark
import com.wasimaster.wmkeyboard.core.notes.rich.NoteMarkup
import com.wasimaster.wmkeyboard.core.notes.rich.NoteRichEdits
import com.wasimaster.wmkeyboard.core.notes.rich.Settled

/**
 * One block's text, read once: shared by every [NoteBlock] that has the same
 * text in the same place, so an edit elsewhere in the note reads it again
 * neither here nor in the editor that draws it.
 */
class NoteBlockText internal constructor(val text: String) {
    val lineCount: Int = 1 + text.count { it == '\n' }

    /** The block's lines, in its own offsets. */
    val lines: List<NoteMarkup.Line> by lazy { NoteMarkup.lines(text) }
}

/**
 * One block of a long note (#1588): a line, or a whole fenced code block or
 * pipe table, which only read as what they are all together. [start] is
 * where it starts in the note, [firstLine] its first line's index there.
 * [id] stays with the block while the note is edited around it, so the list
 * that draws it keeps its row.
 */
class NoteBlock internal constructor(
    val id: Long,
    val start: Int,
    val firstLine: Int,
    val body: NoteBlockText,
) {
    val text: String get() = body.text

    /** Where the block's text ends in the note; the line break after it belongs to no block. */
    val end: Int get() = start + body.text.length

    val lineCount: Int get() = body.lineCount
    val lastLine: Int get() = firstLine + body.lineCount - 1
}

/** A note as blocks: [blocks] joined by line breaks are [source], and there is always at least one. */
class NoteBlockList internal constructor(
    val source: String,
    val blocks: List<NoteBlock>,
    internal val nextId: Long,
) {
    /** The index of the block that holds [offset] of [source]; the end of a block is its own. */
    fun indexAt(offset: Int): Int = NoteBlocks.indexAt(blocks, offset)

    /** The line of [source] that holds [offset]. */
    fun lineAt(offset: Int): Int {
        val block = blocks[indexAt(offset)]
        if (block.lineCount == 1) return block.firstLine
        val local = (offset - block.start).coerceIn(0, block.text.length)
        var line = block.firstLine
        for (i in 0 until local) if (block.text[i] == '\n') line++
        return line
    }

    /** The index of the block that holds the note's [line]. */
    fun indexOfLine(line: Int): Int = NoteBlocks.indexOfLine(blocks, line)

    val lineCount: Int get() = blocks.last().lastLine + 1

    /**
     * The note's lines, each block's own moved to where the block is: the
     * same as reading [source] whole ([NoteMarkup.lines]), from the blocks
     * that were already read.
     */
    val lines: List<NoteMarkup.Line> by lazy {
        val out = ArrayList<NoteMarkup.Line>(lineCount)
        for (block in blocks) {
            val shift = block.start
            for (line in block.body.lines) {
                out += if (shift == 0) {
                    line
                } else {
                    line.copy(start = line.start + shift, end = line.end + shift, contentStart = line.contentStart + shift)
                }
            }
        }
        out
    }
}

/**
 * Long notes in the keyboard's editor (#1588), cut into blocks so the editor
 * lays out and reads only the part on screen and the part being typed in.
 *
 * The note is never stored as blocks: they are cut from its text each time
 * it changes, and joined with line breaks they are that text, byte for byte.
 * A block is one line, because [NoteMarkup] reads a note a line at a time
 * and a long list or log has no blank lines to cut paragraphs at. The two
 * things that run over lines, a fenced code block and a pipe table, stay
 * whole in one block, cut by the same rules [NoteMarkup.lines] reads them
 * by, so every block reads alone exactly as it reads inside the note.
 *
 * The same blocks make the rich editor's own edits ([settle], [enter]) read
 * only the lines around the caret instead of the whole note.
 *
 * Pure Kotlin: the tests run it on the JVM.
 */
object NoteBlocks {

    /**
     * How long a note is, in UTF-16 units, before the keyboard edits it as
     * blocks. Shorter ones keep the editor that lays the note out whole, which
     * is quick at that size.
     */
    const val LONG_NOTE = 20_000

    /** Below this, the rich edits read the whole text: cutting it would cost more than it saves. */
    private const val WINDOW_FROM = 4_000

    /** The lines read on each side of an edit, beyond its own blocks. */
    private const val MARGIN = 1

    private val TABLE_DELIMITER by lazy { Regex("""^ *\|? *:?-+:? *(\| *:?-+:? *)*\|? *$""") }

    /** [source] as blocks, keeping the ids and the read text of [previous]'s blocks that did not change. */
    fun of(source: String, previous: NoteBlockList? = null): NoteBlockList {
        if (previous != null && previous.source == source) return previous
        val starts = blockStarts(source)
        val n = starts.size
        val out = ArrayList<NoteBlock>(n)
        if (previous == null) {
            var line = 0
            for (k in 0 until n) {
                val body = NoteBlockText(source.substring(starts[k], blockEnd(source, starts, k)))
                out += NoteBlock(k + 1L, starts[k], line, body)
                line += body.lineCount
            }
            return NoteBlockList(source, out, n + 1L)
        }
        val old = previous.source
        val max = minOf(old.length, source.length)
        var p = 0
        while (p < max && old[p] == source[p]) p++
        var s = 0
        while (s < max - p && old[old.length - 1 - s] == source[source.length - 1 - s]) s++
        val delta = source.length - old.length
        val oldBlocks = previous.blocks
        var nextId = previous.nextId
        // Blocks wholly in the text before the edit, or after it, are the old ones moved.
        val reused = IntArray(n) { -1 }
        val taken = BooleanArray(oldBlocks.size)
        for (k in 0 until n) {
            val start = starts[k]
            val end = blockEnd(source, starts, k)
            val oldStart = when {
                end <= p -> start
                start >= source.length - s -> start - delta
                else -> continue
            }
            val i = indexAt(oldBlocks, oldStart)
            val candidate = oldBlocks[i]
            if (candidate.start == oldStart && candidate.end == end - (start - oldStart) && !taken[i]) {
                reused[k] = i
                taken[i] = true
            }
        }
        // The blocks in between take the ids of the old ones they replace, in order,
        // so a line split by Enter or joined by Backspace keeps its row.
        val spare = ArrayDeque<Long>()
        var line = 0
        var lastOld = -1
        for (k in 0 until n) {
            val start = starts[k]
            val keptAt = reused[k]
            if (keptAt >= 0) {
                val kept = oldBlocks[keptAt]
                lastOld = keptAt
                spare.clear()
                out += if (kept.start == start && kept.firstLine == line) kept else NoteBlock(kept.id, start, line, kept.body)
                line += kept.lineCount
                continue
            }
            if (spare.isEmpty()) {
                var j = lastOld + 1
                while (j < oldBlocks.size && !taken[j]) {
                    spare.addLast(oldBlocks[j].id)
                    taken[j] = true
                    j++
                }
            }
            val body = NoteBlockText(source.substring(start, blockEnd(source, starts, k)))
            val id = spare.removeFirstOrNull() ?: nextId++
            out += NoteBlock(id, start, line, body)
            line += body.lineCount
        }
        return NoteBlockList(source, out, nextId)
    }

    /** The index of the block in [blocks] that holds [offset]: the last that starts at or before it. */
    fun indexAt(blocks: List<NoteBlock>, offset: Int): Int {
        var lo = 0
        var hi = blocks.lastIndex
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (blocks[mid].start <= offset) lo = mid else hi = mid - 1
        }
        return lo
    }

    /** The index of the block in [blocks] that holds [line]. */
    fun indexOfLine(blocks: List<NoteBlock>, line: Int): Int {
        var lo = 0
        var hi = blocks.lastIndex
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (blocks[mid].firstLine <= line) lo = mid else hi = mid - 1
        }
        return lo
    }

    private fun blockEnd(source: String, starts: IntArray, k: Int): Int =
        if (k + 1 < starts.size) starts[k + 1] - 1 else source.length

    /**
     * Where each block of [source] starts: at every line, except inside a
     * fenced code block or a pipe table, which run as [NoteMarkup.lines]
     * runs them. A fence never closed runs to the note's end.
     */
    fun blockStarts(source: String): IntArray {
        val lineStarts = ArrayList<Int>()
        var at = 0
        while (true) {
            lineStarts += at
            val nl = source.indexOf('\n', at)
            if (nl < 0) break
            at = nl + 1
        }
        val n = lineStarts.size
        fun lineEnd(i: Int) = if (i + 1 < n) lineStarts[i + 1] - 1 else source.length
        val out = ArrayList<Int>()
        var i = 0
        while (i < n) {
            out += lineStarts[i]
            val from = lineStarts[i]
            val to = lineEnd(i)
            if (isFence(source, from, to)) {
                i++
                while (i < n) {
                    val closes = isFence(source, lineStarts[i], lineEnd(i))
                    i++
                    if (closes) break
                }
                continue
            }
            if (i + 1 < n && hasPipe(source, from, to) && tableHead(source.substring(from, to), source.substring(lineStarts[i + 1], lineEnd(i + 1)))) {
                i += 2
                while (i < n) {
                    val rs = lineStarts[i]
                    val re = lineEnd(i)
                    if (isBlank(source, rs, re) || !hasPipe(source, rs, re)) break
                    i++
                }
                continue
            }
            i++
        }
        return out.toIntArray()
    }

    /** `^ {0,3}(```|~~~)`, the fence [NoteMarkup] looks for, without making a string of the line. */
    private fun isFence(source: String, from: Int, to: Int): Boolean {
        var j = from
        while (j < to && j - from < 3 && source[j] == ' ') j++
        if (to - j < 3) return false
        val c = source[j]
        return (c == '`' || c == '~') && source[j + 1] == c && source[j + 2] == c
    }

    private fun hasPipe(source: String, from: Int, to: Int): Boolean {
        val bar = source.indexOf('|', from)
        return bar in from until to
    }

    private fun isBlank(source: String, from: Int, to: Int): Boolean {
        for (j in from until to) if (!source[j].isWhitespace()) return false
        return true
    }

    /** Whether [text] heads a table, with [next] as its delimiter row: [NoteMarkup.lines]'s test. */
    private fun tableHead(text: String, next: String): Boolean =
        TABLE_DELIMITER.matches(next) && '|' in (text + next).replace("\\|", "")

    /**
     * The whole blocks of [source] around `[from, to]`, with [MARGIN] more on
     * each side, as offsets `[start, end)`. The end of the last one is the
     * end of its text: the line break after it is outside.
     */
    fun window(source: String, from: Int, to: Int): IntRange {
        val starts = blockStarts(source)
        return window(source, starts, from, to)
    }

    private fun window(source: String, starts: IntArray, from: Int, to: Int): IntRange {
        fun index(offset: Int): Int {
            var lo = 0
            var hi = starts.lastIndex
            while (lo < hi) {
                val mid = (lo + hi + 1) / 2
                if (starts[mid] <= offset) lo = mid else hi = mid - 1
            }
            return lo
        }
        val first = (index(from.coerceIn(0, source.length)) - MARGIN).coerceAtLeast(0)
        val last = (index(to.coerceIn(0, source.length)) + MARGIN).coerceAtMost(starts.lastIndex)
        return starts[first] until blockEnd(source, starts, last)
    }

    /**
     * [NoteRichEdits.settle] on the blocks an edit touched instead of the
     * whole note: the same answer, as the edit only ever reads and rewrites
     * the lines it is on and the one before.
     */
    fun settle(before: NoteDraft, after: NoteDraft, pending: List<NoteMark> = emptyList()): Settled {
        val a = before.text
        val b = after.text
        if (a == b || a.length < WINDOW_FROM) return NoteRichEdits.settle(before, after, pending)
        val max = minOf(a.length, b.length)
        var p = 0
        while (p < max && a[p] == b[p]) p++
        var s = 0
        while (s < max - p && a[a.length - 1 - s] == b[b.length - 1 - s]) s++
        val delta = b.length - a.length
        val moved = kotlin.math.abs(delta)
        // Every place settle may look at, in the old text's offsets: the
        // change, both selections, and where an edit that could have been
        // made at another place would have been.
        val points = intArrayOf(
            p, a.length - s, before.start, before.end,
            before.start - moved, before.end + moved,
            after.start, after.end, after.start - delta, after.end - delta, after.start - moved,
        )
        val lo = points.min().coerceIn(0, a.length)
        val hi = points.max().coerceIn(0, a.length)
        val range = window(a, blockStarts(a), lo, hi)
        val ws = range.first
        val we = range.last + 1
        if (ws > p || we < a.length - s) return NoteRichEdits.settle(before, after, pending)
        val wa = a.substring(ws, we)
        val wb = b.substring(ws, we + delta)
        val settled = NoteRichEdits.settle(
            NoteDraft(wa, before.start - ws, before.end - ws),
            NoteDraft(wb, after.start - ws, after.end - ws),
            pending,
        )
        val d = settled.draft
        if (d.text == wb && d.start == after.start - ws && d.end == after.end - ws) return Settled(after, settled.usedPending)
        val text = a.substring(0, ws) + d.text + a.substring(we)
        return Settled(NoteDraft(text, d.start + ws, d.end + ws), settled.usedPending)
    }

    /** [NoteRichEdits.enter] on the blocks around the caret instead of the whole note: the same answer. */
    fun enter(draft: NoteDraft): NoteDraft {
        val d = draft.clamped()
        if (d.text.length < WINDOW_FROM) return NoteRichEdits.enter(d)
        val range = window(d.text, d.start, d.end)
        val ws = range.first
        val we = range.last + 1
        val entered = NoteRichEdits.enter(NoteDraft(d.text.substring(ws, we), d.start - ws, d.end - ws))
        return NoteDraft(d.text.substring(0, ws) + entered.text + d.text.substring(we), entered.start + ws, entered.end + ws)
    }

    /**
     * [draft] cut down to the blocks around its selection, for the questions
     * the rich bar asks of the caret's line ([NoteRichEdits.marksAt],
     * [NoteRichEdits.blockAt]), which read only that line.
     */
    fun around(draft: NoteDraft): NoteDraft {
        val d = draft.clamped()
        if (d.text.length < WINDOW_FROM) return d
        val range = window(d.text, d.start, d.end)
        return NoteDraft(d.text.substring(range.first, range.last + 1), d.start - range.first, d.end - range.first)
    }
}
