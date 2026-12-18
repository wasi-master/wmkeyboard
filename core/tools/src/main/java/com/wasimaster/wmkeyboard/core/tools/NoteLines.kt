package com.wasimaster.wmkeyboard.core.tools

import java.util.Locale

/**
 * Where the note-line chip (#1099) puts the next line: on a line of its own,
 * on the line the last one is on, or as the note has the two.
 */
enum class NoteLineJoin { OWN_LINE, SAME_LINE, AS_IN_NOTE }

/** What else the note-line chip (#1099) does, each only once the user picks it. */
enum class NoteLineExtra {
    /** Reads the clipboard's clips too. */
    CLIPS,

    /** A button on the chip lists the lines of the note or clip, to take any of them. */
    PICK_LINE,

    /** One word can raise the chip, if it is long enough. */
    ONE_WORD,

    /** [NoteLines.SHORT_CHARS] characters are long enough, rather than [NoteLines.MIN_CHARS]. */
    SHORT_START,
}

/**
 * A text the note-line chip takes lines from: a note, or with [clip] a clip.
 * [id] tells it from the others of its kind, and [name] is what the chip
 * calls it.
 */
class NoteLineText(val name: String, val body: String, val id: Long, val clip: Boolean = false)

/**
 * The lines of the user's notes, for the chip that types a quote from them
 * line by line (#1099). Type some words of a line in a note, its first ones
 * or any further in, and the chip offers the whole line; take it, or type the line out, and the chip offers
 * the line after it, and so on down the note. Any line will do, not only the
 * note's first. The lines of clips join them when the user asks
 * ([NoteLineExtra.CLIPS]).
 *
 * Lines are matched by their words: case, runs of spaces and a leading list,
 * quote or heading mark (`- `, `1. `, `> `, `# `, a task box) don't count, and
 * the line typed is the note's own, without that mark. A start needs
 * [MIN_CHARS] characters and two words, and so does a whole line before the
 * chip offers the next one, so "ok" or "Hi" typed in a chat never pulls a line
 * out of a note. A shorter line after one already in the field still offers
 * the line after it, as the two together are enough. The user can let one
 * word or [SHORT_CHARS] characters do ([NoteLineExtra.ONE_WORD],
 * [NoteLineExtra.SHORT_START]).
 *
 * The user can have a line end at marks of their own too ([marks], "." or
 * ";"). A mark ends a line only with a space or the line's end after it, so
 * "wmkeyboard.pages" and "tl;dr" stay whole. The mark is left off the line it
 * ends and goes in with the next one; the last line of a note keeps its own.
 *
 * Words from inside a line count from where a word starts, or a part of one:
 * "unexpected" finds "== unexpected stops ==", and "text_like" finds
 * "suggestible_text_like_this". A line that starts with them goes before one
 * that only has them.
 *
 * When more than one line fits what was typed, the chip can step to the next
 * of them ([Skip], [Hit.next]); lines that say the same are one line here.
 *
 * Built off the main thread whenever the notes or clips change; [match] is a
 * binary search, and after it one pass over the lines for the words inside
 * them, cheap enough for every keystroke.
 */
class NoteLines private constructor(
    private val sources: List<Source>,
    /** Every line's key, sorted by key, then by note and line. */
    private val entries: List<Entry>,
    /** The characters that end a line besides a line break; "" for none. */
    private val marks: String,
    private val join: NoteLineJoin,
    private val extras: Set<NoteLineExtra>,
) {
    /** One note, or one clip with the [text] it was cut from: what the chip calls it, and its lines. */
    internal class Source(val name: String, val id: Long, val clip: Boolean, val text: String?, val lines: List<Line>)

    /**
     * A line as it goes in, without its list mark, and its [key]. [mark] ended
     * it in the note, and goes in before the next line; [joined] when the
     * note has that one on the same line of text.
     */
    internal class Line(val text: String, val key: String, val mark: String = "", val joined: Boolean = false)

    private class Entry(val key: String, val source: Int, val line: Int)

    /** The line the field ends with. [short] when it takes one of the looser rules to count. */
    private class Last(val entry: Entry, val short: Boolean)

    /**
     * Where a line is: line [line] of a note or clip, counted from 0. The tap
     * on the chip asks it whether that note or clip is still there, and the
     * list on the chip reads the other lines from it, when the user wants that
     * list ([canPick]). Equal to another only when both are the same line of
     * the same reading of the notes and clips.
     */
    class Spot internal constructor(internal val source: Source, val line: Int, val canPick: Boolean) {
        /** The note's or clip's own id. */
        val id: Long get() = source.id

        /** Whether it is a clip and not a note. */
        val clip: Boolean get() = source.clip

        /** How many lines the note or clip has. */
        val size: Int get() = source.lines.size

        val text: String get() = textAt(line)

        fun textAt(line: Int): String = source.lines[line].text

        /** Line [line] of the same note or clip. */
        fun at(line: Int): Spot = Spot(source, line, canPick)

        /** Whether this is a line of a clip that says [clipText], and nothing else. */
        fun isFrom(clipText: String): Boolean = source.text == clipText

        /** Whether this is the line after [other] in the same note or clip, even one read again since. */
        fun isAfter(other: Spot): Boolean =
            line == other.line + 1 && source.id == other.source.id && source.clip == other.source.clip

        override fun equals(other: Any?): Boolean = other is Spot && other.source === source && other.line == line

        override fun hashCode(): Int = source.hashCode() * 31 + line
    }

    /**
     * A line to offer. [typed] is the start it finishes, or "" when it is the
     * line after one already in the field; [replaceSpan] characters before
     * the caret give way to [insert], which ends with [line], whole. [spot] is
     * where the line is. [short] when the text that raised it is under
     * [MIN_CHARS] or one word. [next], when other lines fit [typed] too, is
     * what to pass to [match] for the one after this.
     */
    data class Hit(
        val source: String,
        val line: String,
        val typed: String,
        val replaceSpan: Int,
        val insert: String,
        val spot: Spot,
        val short: Boolean = false,
        val next: Skip? = null,
    )

    /**
     * Lines to step past (#1099): with [typed] still the start before the
     * caret, [match] offers the [count]th line that fits it after the first,
     * back to the first after the last. Any other start offers its first.
     */
    data class Skip(val typed: String, val count: Int)

    val isEmpty: Boolean get() = entries.isEmpty()

    private val minChars = if (NoteLineExtra.SHORT_START in extras) SHORT_CHARS else MIN_CHARS
    private val oneWord = NoteLineExtra.ONE_WORD in extras

    /** Whether the user lets less than the usual raise the chip. */
    private val looser = oneWord || minChars < MIN_CHARS

    /**
     * The line for the text before the caret, [before], of which only the end
     * was read when [truncated]. What the caret is after decides: a whole
     * line of a note asks for the next one, put where [join] says; a blank
     * line just after one (Enter pressed) asks for the next one there; the
     * first words of a line ask for the rest of it.
     *
     * [taken] is the line the chip last put in, or null. While the text still
     * ends with it, the next one is the line after that very one, however
     * short it is and wherever else its words are found.
     *
     * [skip] steps past lines that fit a start; see [Skip].
     */
    fun match(before: String, truncated: Boolean, taken: Spot? = null, skip: Skip? = null): Hit? {
        if (entries.isEmpty() || before.isEmpty()) return null
        val from = taken?.let(::entryOf)
        val cut = before.lastIndexOf('\n')
        val current = before.substring(cut + 1)
        if (current.isBlank()) {
            if (cut < 0) return null
            val last = lastLine(before.substring(0, cut), truncated, from) ?: return null
            return hit(last.entry.source, last.entry.line + 1, short = last.short)
        }
        lastLine(before, truncated, from)?.let { return follow(it, current) }
        return start(before, cut, truncated, skip)
    }

    /**
     * The line that starts with the line of [before] after its last break, at
     * [cut], or else one that has it further in; with [skip], one further down
     * that list.
     */
    private fun start(before: String, cut: Int, truncated: Boolean, skip: Skip?): Hit? {
        val current = before.substring(cut + 1)
        val from = cut + 1 + lineStart(current, 0, current.length)
        // With no line break or mark in what was read, and not all of it
        // read, where the line starts is unknown.
        if (from == 0 && truncated) return null
        val typed = before.substring(from).trimStart()
        val key = keyOf(typed)
        if (!enough(key, looser)) return null
        val found = candidates(key)
        if (found.isEmpty()) return null
        val step = if (skip != null && skip.typed == typed) skip.count.mod(found.size) else 0
        val pick = found[step]
        return hit(
            pick.source,
            pick.line,
            typed = typed,
            replaceSpan = typed.length,
            short = !enough(key, loose = false),
            next = if (found.size > 1) Skip(typed, step + 1) else null,
        )
    }

    /**
     * The lines [key] can finish, in the order the chip offers them: those
     * that start with it, the first note's first, then those that have it
     * further in ([inner]). A line that says what an earlier one says is left
     * out, since stepping to it would change nothing. At most [MAX_CANDIDATES].
     */
    private fun candidates(key: String): List<Entry> {
        val starts = ArrayList<Entry>()
        var index = lowerBound(key)
        var scanned = 0
        while (index < entries.size && scanned < MAX_SCAN) {
            val entry = entries[index]
            if (!entry.key.startsWith(key)) break
            // A line no longer than what was typed has nothing left to offer.
            if (entry.key.length > key.length) starts += entry
            index++
            scanned++
        }
        starts.sortWith(compareBy<Entry>({ it.source }, { it.line }))
        val out = ArrayList<Entry>()
        val seen = HashSet<String>()
        for (entry in starts) {
            if (out.size == MAX_CANDIDATES) return out
            if (seen.add(textOf(entry.source, entry.line))) out += entry
        }
        inner(key, seen, out)
        return out
    }

    private fun textOf(source: Int, line: Int): String = sources[source].lines[line].text

    /**
     * Adds to [out] the lines that have [key] further in than their start,
     * from where a word or a part of one starts, in the notes' and clips'
     * order, until it holds [MAX_CANDIDATES]. The notes and the clips each
     * have a budget of characters of their own, so a lot of notes never
     * leaves the clips unread.
     */
    private fun inner(key: String, seen: MutableSet<String>, out: MutableList<Entry>) {
        if (out.size >= MAX_CANDIDATES) return
        var notesRead = 0
        var clipsRead = 0
        for ((index, source) in sources.withIndex()) {
            for ((at, line) in source.lines.withIndex()) {
                val over = if (source.clip) {
                    clipsRead += line.key.length
                    clipsRead > MAX_INNER_CLIP_CHARS
                } else {
                    notesRead += line.key.length
                    notesRead > MAX_INNER_CHARS
                }
                if (over) break
                var found = line.key.indexOf(key, startIndex = 1)
                while (found > 0) {
                    if (startsPart(line.key, found)) {
                        if (seen.add(line.text)) {
                            out += Entry(line.key, index, at)
                            if (out.size >= MAX_CANDIDATES) return
                        }
                        break
                    }
                    found = line.key.indexOf(key, startIndex = found + 1)
                }
            }
        }
    }

    /** Line [line] of the source at [source] as a hit, which goes in after [lead]. */
    private fun hit(
        source: Int,
        line: Int,
        typed: String = "",
        replaceSpan: Int = 0,
        lead: String = "",
        short: Boolean,
        next: Skip? = null,
    ): Hit {
        val from = sources[source]
        val text = from.lines[line].text
        return Hit(
            source = from.name,
            line = text,
            typed = typed,
            replaceSpan = replaceSpan,
            insert = lead + text,
            spot = Spot(from, line, canPick = NoteLineExtra.PICK_LINE in extras),
            short = short,
            next = next,
        )
    }

    /** Whether this reading still has [spot]'s line where it was, though [spot] may be from an earlier one. */
    fun holds(spot: Spot): Boolean = sources.any {
        it.id == spot.id && it.clip == spot.clip && it.lines.getOrNull(spot.line)?.text == spot.text
    }

    /**
     * The line after [last], which [current], the field's line so far, ends
     * with. The mark between the two goes in too, unless one is typed there
     * already, and the spaces after the words give way to it.
     */
    private fun follow(last: Last, current: String): Hit {
        val entry = last.entry
        val line = sources[entry.source].lines[entry.line]
        val words = current.trimEnd()
        val mark = if (words.last() in marks) "" else line.mark
        val gap = when (join) {
            NoteLineJoin.OWN_LINE -> "\n"
            NoteLineJoin.SAME_LINE -> " "
            NoteLineJoin.AS_IN_NOTE -> if (line.joined) " " else "\n"
        }
        val replaced = if (gap == "\n" && mark.isEmpty()) 0 else current.length - words.length
        return hit(entry.source, entry.line + 1, replaceSpan = replaced, lead = mark + gap, short = last.short)
    }

    /** [spot]'s line as it is read now, if it is still there with another after it. */
    private fun entryOf(spot: Spot): Entry? {
        val at = sources.indexOfFirst { it.id == spot.source.id && it.clip == spot.source.clip }
        if (at < 0) return null
        val lines = sources[at].lines
        val key = spot.source.lines[spot.line].key
        return if (spot.line + 1 < lines.size && lines[spot.line].key == key) Entry(key, at, spot.line) else null
    }

    /**
     * The note line that the last line of [text] is, or ends with, and that
     * has another after it in its note. Lines on one line of the field have
     * a mark between them, or with [NoteLineJoin.SAME_LINE] only a space, so
     * then each word may be where the last one starts, the longest first.
     * [taken], the line the chip last put in, is the one if the text ends with it.
     */
    private fun lastLine(text: String, truncated: Boolean, taken: Entry?): Last? {
        val from = text.lastIndexOf('\n') + 1
        var end = text.length
        while (end > from && (text[end - 1].isWhitespace() || text[end - 1] in marks)) end--
        if (end == from) return null
        if (taken != null) {
            val key = keyOf(text.substring(from, end))
            if (key == taken.key || key.endsWith(" ${taken.key}")) return Last(taken, short = false)
        }
        val begins = lineStart(text, from, end)
        if (join != NoteLineJoin.SAME_LINE) {
            return if (begins == 0 && truncated) null else withNext(text, begins, end, looser)
        }
        for (start in from until end) {
            if (start == 0 && truncated) continue
            if (text[start].isWhitespace() || (start > from && !text[start - 1].isWhitespace())) continue
            // The looser rules are for text at the start of a line. Further in,
            // they would take any long word of a sentence for a line.
            val loose = looser && text.substring(begins, maxOf(begins, start)).isBlank()
            withNext(text, start, end, loose)?.let { return it }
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

    /** The first note's line that `[start, end)` of [text] is, with one after it; [loose] lets the looser rules count. */
    private fun withNext(text: String, start: Int, end: Int, loose: Boolean): Last? {
        val key = keyOf(text.substring(start, end))
        if (key.isEmpty()) return null
        var index = lowerBound(key)
        while (index < entries.size && entries[index].key == key) {
            val entry = entries[index]
            if (entry.line + 1 < sources[entry.source].lines.size) {
                if (follows(entry, text, start, loose = false)) return Last(entry, short = false)
                if (loose && follows(entry, text, start, loose = true)) return Last(entry, short = true)
            }
            index++
        }
        return null
    }

    /**
     * Whether [entry] is long enough by itself, or the lines before it in its
     * note end `[0, start)` of [text], as many as make it long enough.
     */
    private fun follows(entry: Entry, text: String, start: Int, loose: Boolean): Boolean {
        if (enough(entry.key, loose)) return true
        val lines = sources[entry.source].lines
        var rest = keyOf(text.substring(0, start))
        var key = entry.key
        var at = entry.line
        while (!enough(key, loose)) {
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

    /**
     * Whether [key] is enough to raise the chip: [MIN_CHARS] and two words, or
     * with [loose] what the user lets do. A space between two words counts as
     * a character, so "wmk bugs" is eight.
     */
    private fun enough(key: String, loose: Boolean): Boolean =
        key.length >= (if (loose) minChars else MIN_CHARS) && (' ' in key || loose && oneWord)

    companion object {
        /** Characters of the field read for this chip: a line longer than this is not matched. */
        const val LOOKBEHIND = 400

        /** The shortest start, or whole line, that raises the chip. */
        const val MIN_CHARS = 10

        /** The same with [NoteLineExtra.SHORT_START]. */
        const val SHORT_CHARS = 8

        /** Lines read across all the notes, the first ones first. */
        const val MAX_LINES = 60_000

        /**
         * Lines read across all the clips, the first ones first: a limit of
         * their own, so a lot of notes cannot leave an old clip out (#1099).
         */
        const val MAX_CLIP_LINES = 30_000

        /** Lines starting with the same words looked at before the first note's is taken. */
        private const val MAX_SCAN = 256

        /** Characters of the notes' lines looked through for words further in, the first lines first. */
        private const val MAX_INNER_CHARS = 2_000_000

        /** The same for the clips' lines, counted apart from the notes'. */
        private const val MAX_INNER_CLIP_CHARS = 1_000_000

        /** Lines one start can step through on the chip, the first included. */
        private const val MAX_CANDIDATES = 16

        /**
         * Whether a word of [key] starts at [at], or a part of one: the first
         * letter or digit after anything that is neither, such as the `_` in
         * `text_like`. Not the t in "don't".
         */
        internal fun startsPart(key: String, at: Int): Boolean {
            if (at <= 0 || key[at - 1] == ' ') return true
            if (!inWord(key[at]) || inWord(key[at - 1])) return false
            return !(key[at - 1] in "'\u2019" && at > 1 && key[at - 2].isLetter())
        }

        /** A letter or digit, or what rides on one: a vowel sign or a joiner is the middle of a word. */
        private fun inWord(ch: Char): Boolean = ch.isLetterOrDigit() || when (ch.category) {
            CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK,
            CharCategory.ENCLOSING_MARK, CharCategory.FORMAT,
            -> true
            else -> false
        }

        /**
         * The lines of [texts], in the order they should win a tie. Each
         * character of [marks] but a space ends a line as a line break does,
         * [join] says where the next one goes, and [extras] what else the
         * chip does.
         */
        fun build(
            texts: List<NoteLineText>,
            marks: String = "",
            join: NoteLineJoin = NoteLineJoin.OWN_LINE,
            extras: Set<NoteLineExtra> = emptySet(),
        ): NoteLines {
            val ends = marks.filterNot { it.isWhitespace() }
            val sources = ArrayList<Source>()
            val entries = ArrayList<Entry>()
            // The notes and the clips each up to a limit of their own.
            var noteLines = 0
            var clipLines = 0
            for (text in texts) {
                val cap = if (text.clip) MAX_CLIP_LINES else MAX_LINES
                if ((if (text.clip) clipLines else noteLines) >= cap) continue
                val lines = linesOf(text.body, ends)
                if (lines.isEmpty()) continue
                val source = sources.size
                sources += Source(text.name, text.id, text.clip, text.body.takeIf { text.clip }, lines)
                lines.forEachIndexed { index, line ->
                    val taken = if (text.clip) clipLines else noteLines
                    if (taken < cap) {
                        entries += Entry(line.key, source, index)
                        if (text.clip) clipLines++ else noteLines++
                    }
                }
            }
            entries.sortWith(compareBy<Entry>({ it.key }, { it.source }, { it.line }))
            return NoteLines(sources, entries, ends, join, extras)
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
