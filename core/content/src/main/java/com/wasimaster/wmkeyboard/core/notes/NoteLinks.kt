package com.wasimaster.wmkeyboard.core.notes

import com.wasimaster.wmkeyboard.core.clipboard.ClipEntities
import com.wasimaster.wmkeyboard.core.clipboard.ClipEntity
import com.wasimaster.wmkeyboard.core.clipboard.ClipEntityKind
import com.wasimaster.wmkeyboard.core.clipboard.CompiledClipDetect
import com.wasimaster.wmkeyboard.core.clipboard.PhoneMask
import com.wasimaster.wmkeyboard.core.notes.rich.NoteMarkup
import com.wasimaster.wmkeyboard.core.notes.rich.NoteMarkup.LineKind
import com.wasimaster.wmkeyboard.core.notes.rich.NoteOutline

/**
 * The links a note's passage offers in the clipboard's search (#612, #1588):
 * which part of the note they are read from, and the reading of it.
 */
object NoteLinks {

    /** How much of a note one passage's button reads: some hundreds of links, and cheap enough while typing. */
    const val MAX_SCOPE_CHARS = 12_000

    /**
     * What [passage]'s buttons read, `[start, end)` of [body]: the passage,
     * and with it the whole list when the match is in one, or everything
     * under the heading when the match is in a heading. [lines] are [body]'s,
     * read once for all of a note's passages.
     */
    fun scope(body: String, lines: List<NoteMarkup.Line>, passage: NotePassage): Pair<Int, Int> {
        var at = lines.indexOfLast { it.start <= passage.matchStart }
        if (at < 0) return passage.start to passage.end
        // A match that starts on the line break belongs to the line after it.
        if (passage.matchStart >= lines[at].end && passage.matchEnd > lines[at].end + 1 && at < lines.lastIndex) at++
        val around = if (lines[at].kind == LineKind.HEADING) {
            NoteOutline.sectionAt(lines, at)?.let { it.line..it.lastLine }
        } else {
            NoteOutline.listAround(body, lines, at)
        } ?: return passage.start to passage.end
        var start = minOf(passage.start, lines[around.first].start)
        val end = maxOf(passage.end, lines[around.last].end)
        // Too much to read: what is shown is never what is left out.
        if (passage.end - start > MAX_SCOPE_CHARS) start = passage.start
        return start to minOf(end, maxOf(start + MAX_SCOPE_CHARS, passage.end))
    }

    /**
     * The parts of [text] worth a button, in the order they are written
     * within each kind. A link written `[words](address)` is its address, so
     * the list shows it plain, and what its words say is not a second link.
     *
     * Each link written counts, the same address twice as two: a list of five
     * links says five. Anything else found twice is offered once. No codes:
     * a note is not where codes arrive.
     */
    fun parts(
        text: String,
        phoneFormats: List<PhoneMask> = emptyList(),
        detects: List<CompiledClipDetect> = emptyList(),
    ): List<ClipEntity> {
        val written = markdownLinks(text)
        val plain = if (written.isEmpty()) {
            text
        } else {
            // Spaces in the links' place, so every other part keeps its offsets.
            val chars = text.toCharArray()
            for (link in written) {
                for (k in link.labelEnd until link.end) chars[k] = ' '
            }
            String(chars)
        }
        val rest = ClipEntities.extract(plain, 0L, phoneFormats, detects, wordEndings = true)
            .filter { part -> part.kind != ClipEntityKind.URL || written.none { part.start >= it.start && part.start < it.end } }
            .map { it.copy(sourceText = text) }
        val links = written.map { ClipEntity(ClipEntityKind.URL, it.url, 0L, text, it.start, it.end) }
        return (rest + links)
            .filter { it.kind != ClipEntityKind.OTP }
            .sortedWith(compareBy({ it.kind.ordinal }, { it.start }))
            .distinctBy { if (it.kind == ClipEntityKind.URL) "${it.start}" else it.key }
    }

    /** A `[words](address)` in a text: the whole of it is `[start, end)`, its words end at [labelEnd]. */
    private class Written(val start: Int, val labelEnd: Int, val end: Int, val url: String)

    /** The links [text] writes as `[words](address)`, to a web address; a `mailto:` or a picture of the note's own is not one. */
    private fun markdownLinks(text: String): List<Written> {
        val out = ArrayList<Written>()
        var from = 0
        while (true) {
            val join = text.indexOf("](", from)
            if (join < 0) return out
            from = join + 2
            val open = labelStart(text, join, floor = out.lastOrNull()?.end ?: 0)
            if (open < 0) continue
            val (url, end) = destination(text, join + 2) ?: continue
            if (!isWeb(url)) continue
            out += Written(open, join, end, url)
            from = end
        }
    }

    /** Where the `[` that the `]` at [close] shuts is, on its line and not before [floor]; -1 when there is none. */
    private fun labelStart(text: String, close: Int, floor: Int): Int {
        var depth = 0
        var k = close - 1
        while (k >= floor && text[k] != '\n') {
            val escaped = k > 0 && text[k - 1] == '\\'
            if (!escaped && text[k] == ']') depth++
            if (!escaped && text[k] == '[') {
                if (depth == 0) return k
                depth--
            }
            k--
        }
        return -1
    }

    /**
     * The address that starts at [from], and the offset after its `)`. It is
     * in angle brackets, or runs to a space or to a `)` nothing opened; a
     * quoted title may follow. Null when it is not shut on its line.
     */
    private fun destination(text: String, from: Int): Pair<String, Int>? {
        var k = from
        while (k < text.length && text[k] == ' ') k++
        val url = StringBuilder()
        if (k < text.length && text[k] == '<') {
            val shut = text.indexOf('>', k)
            if (shut < 0 || '\n' in text.substring(k, shut)) return null
            url.append(text, k + 1, shut)
            k = shut + 1
        } else {
            var depth = 0
            while (k < text.length && !text[k].isWhitespace()) {
                val c = text[k]
                if (c == '\\' && k + 1 < text.length && text[k + 1] in "()\\_*[]") {
                    url.append(text[k + 1])
                    k += 2
                    continue
                }
                if (c == '(') depth++
                if (c == ')') {
                    if (depth == 0) break
                    depth--
                }
                url.append(c)
                k++
            }
        }
        // What is left up to the `)` is a title in quotes, or nothing.
        val lineEnd = text.indexOf('\n', k).let { if (it < 0) text.length else it }
        val shut = text.indexOf(')', k)
        if (shut < 0 || shut >= lineEnd) return null
        val title = text.substring(k, shut).trim()
        if (title.isNotEmpty() && title.first() !in "\"'") return null
        return url.toString().trim() to shut + 1
    }

    /** Whether [url] is a web address, by the same rules a clip's links are found with. */
    private fun isWeb(url: String): Boolean =
        ClipEntities.extract(url, wordEndings = true).any { it.kind == ClipEntityKind.URL && it.start == 0 }
}
