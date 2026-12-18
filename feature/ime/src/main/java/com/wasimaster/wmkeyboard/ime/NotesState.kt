package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.notes.Note
import com.wasimaster.wmkeyboard.core.notes.NoteFilter
import com.wasimaster.wmkeyboard.core.notes.NoteLinks
import com.wasimaster.wmkeyboard.core.notes.NotePassage
import com.wasimaster.wmkeyboard.core.notes.NotePassages
import com.wasimaster.wmkeyboard.core.notes.NoteShelf
import com.wasimaster.wmkeyboard.core.notes.NoteSort
import com.wasimaster.wmkeyboard.core.notes.NoteStore
import com.wasimaster.wmkeyboard.core.notes.NoteTag
import com.wasimaster.wmkeyboard.core.selection.ListContinuation
import com.wasimaster.wmkeyboard.core.tools.AiMarkdownBlocks

/**
 * The Notes panel's state (#560) and the pure logic behind it: what the list
 * shows, what Enter does in the body, what the Markdown helper chips insert,
 * and how an edit meets a note the settings app changed meanwhile.
 *
 * All of it is plain data and plain functions, so it runs on the JVM under
 * test; the service owns the store and applies what these decide.
 */

/** Which notes the panel's list shows. The chips along the top pick one. */
sealed interface NotesFilter {
    data object All : NotesFilter
    data object Pinned : NotesFilter

    /**
     * The notes with a reminder ahead, soonest first, under the day each
     * falls on (#1540). Offered only while the assistant's reminders are on.
     */
    data object ComingUp : NotesFilter
    data class Tag(val name: String) : NotesFilter
    data object Archived : NotesFilter
    data object Trash : NotesFilter

    /** The store's view of this filter: which shelf, and which tag. */
    val storeFilter: NoteFilter
        get() = when (this) {
            All, Pinned, ComingUp -> NoteFilter(NoteShelf.ACTIVE)
            is Tag -> NoteFilter(NoteShelf.ACTIVE, tag = name)
            Archived -> NoteFilter(NoteShelf.ARCHIVED)
            Trash -> NoteFilter(NoteShelf.TRASH)
        }
}

/** Which of the editor's fields the keys type into. */
enum class NoteEditField { TITLE, BODY, TAG }

/**
 * A note being written in the keyboard's editor.
 *
 * The keys type into [titleDraft], [bodyDraft] or [tagDraft] through the
 * `NOTE_*` capture targets, and the service autosaves the drafts to the store
 * as they change. [original] is the note as it was last written to the
 * store, the baseline [dirty] and a conflict with the settings app are judged
 * against; every autosave moves it on. [cancelTo] is the note as it was when
 * the editor opened, which no autosave touches: what Cancel puts back (#1588).
 * A note made by New is [isNew]; left blank, Done throws it away rather than
 * keeping an empty note.
 */
data class NoteEdit(
    val id: Long,
    val isNew: Boolean,
    val original: Note,
    val titleDraft: String = original.title,
    val bodyDraft: String = original.body,
    val tags: List<String> = original.tags,
    val focused: NoteEditField = NoteEditField.BODY,
    /** A new tag being typed; only meaningful while [focused] is [NoteEditField.TAG]. */
    val tagDraft: String = "",
    /** The row of suggested and existing tags is unfolded under the note's own. */
    val tagPickerOpen: Boolean = false,
    val startedAt: Long = 0L,
    /**
     * The rich editor's formats picked with nothing selected (#1586), waiting
     * to wrap the next letters typed. Spent by them, or dropped when the caret
     * is moved by a tap.
     */
    val pendingMarks: List<com.wasimaster.wmkeyboard.core.notes.rich.NoteMark> = emptyList(),
    /**
     * This visit uses the other editor than the Note editor setting says
     * (#1586): Markdown where rich text is the default, or the reverse.
     */
    val flipped: Boolean = false,
    /** The note before this visit's first keystroke: Cancel writes it back, autosaves or not. */
    val cancelTo: Note = original,
) {
    /** Whether anything has changed since the editor opened. */
    val dirty: Boolean
        get() = titleDraft != original.title || bodyDraft != original.body || tags != original.tags

    val blank: Boolean get() = titleDraft.isBlank() && bodyDraft.isBlank()

    companion object {
        /**
         * The editor's ceiling in the keyboard, in UTF-16 units: the most a
         * note holds ([NoteStore.MAX_BODY_CHARS]), as in the settings app's
         * editor. A note past [NoteBlocks.LONG_NOTE] is drawn a block at a
         * time (#1588), so a key costs the same at any length. Text with no
         * room is refused, never cut ([CaptureLimits]).
         */
        const val EDITOR_MAX_LENGTH = NoteStore.MAX_BODY_CHARS
    }
}

/** What the Undo bar would put back: notes just trashed, or just archived. */
enum class NotesUndoKind { TRASHED, ARCHIVED }

/**
 * The Undo bar after a delete or an archive: the notes it would restore. A
 * second action of the same kind while the bar is up joins it, so one Undo
 * reverses a quick run rather than only the last (the clipboard's rule).
 */
data class NotesUndo(val kind: NotesUndoKind, val ids: List<Long>)

/** A two-tap confirmation in the panel: the first tap arms it, the second does it. */
sealed interface NotesConfirm {
    data class DeleteForever(val id: Long) : NotesConfirm
    data object EmptyTrash : NotesConfirm
}

/**
 * A passage of a note that the search matched (#1099), ready to insert:
 * [text] is the passage as the note has it, and [matchStart] and [matchEnd]
 * are where the match sits inside [text]. [around] is what its link button
 * reads when that is more than the passage (#1588): the whole list the match
 * is in, or everything under the heading it is in.
 */
data class NotePassageHit(
    val noteId: Long,
    val title: String,
    val text: String,
    val matchStart: Int,
    val matchEnd: Int,
    val around: String? = null,
)

/** How many notes the Pinned, Archived and Trash chips can say they hold. */
data class NotesCounts(val pinned: Int = 0, val archived: Int = 0, val trash: Int = 0)

/**
 * The Notes panel, as the service publishes it. Survives the panel closing,
 * like the vocabulary card: the filter and the open note are where the user
 * was, and come back on the next open. The editor does not survive — the
 * draft is saved and the keys handed back — nor does the search.
 */
data class NotesPanelUi(
    /** The store is attached: false before the first unlock. */
    val available: Boolean = false,
    /** What the filter and the query show, sorted, pinned first. */
    val items: List<Note> = emptyList(),
    /** The passages inside [items] that hold the query, listed above the notes (#1099). */
    val passages: List<NotePassageHit> = emptyList(),
    /** Every tag, for the chip row and the editor's picker. */
    val tags: List<NoteTag> = emptyList(),
    val counts: NotesCounts = NotesCounts(),
    val filter: NotesFilter = NotesFilter.All,
    val query: String = "",
    val searchActive: Boolean = false,
    /** The note open to read, or null for the list. */
    val open: Long? = null,
    val editing: NoteEdit? = null,
    /** A long-pressed row showing its inline action chips. */
    val held: Long? = null,
    val confirm: NotesConfirm? = null,
    val undo: NotesUndo? = null,
    /** The read view grew to the screen's share (#348's expand). */
    val readExpanded: Boolean = false,
    /**
     * Where in [open]'s body the read view starts (#1099): a held passage in a
     * note too long for the editor opens to read at the line it is on, not at
     * the top of 90,000 characters. Null, or 0, reads from the start.
     */
    val readFrom: Int? = null,
    /**
     * Opened by the Quick note action (#864): the editor carries a row of the
     * latest notes, [recent], to switch to one and add to it. For this visit
     * only; the plain Notes tool opens without it.
     */
    val quick: Boolean = false,
    /** What the quick row offers, newest first; empty unless [quick]. */
    val recent: List<Note> = emptyList(),
    /**
     * The notes assistant's view of the open note (#1293): null with the
     * assistant off, no note open, or the open one locked. Drawn only while
     * its [NoteAssistUi.noteId] is the open note's.
     */
    val assist: NoteAssistUi? = null,
    /** The Coming up chip is offered: the assistant and its reminders are on (#1540). */
    val comingUpOffered: Boolean = false,
    /** Under [NotesFilter.ComingUp], each listed note's soonest reminder, by note id. */
    val comingUp: Map<Long, com.wasimaster.wmkeyboard.core.notes.assist.NoteReminder> = emptyMap(),
    /** Under [NotesFilter.ComingUp], some note's dates are still being found. */
    val comingUpPending: Boolean = false,
) {
    /** The open note, as the list currently has it, or null when it is not in view. */
    fun openNote(): Note? = open?.let { id -> items.firstOrNull { it.id == id } }

    /** Whether the open note's body is past what the keyboard's editor takes. */
    fun openTooLong(): Boolean = (openNote()?.body?.length ?: 0) > NoteEdit.EDITOR_MAX_LENGTH
}

/** The Markdown the editor's helper row inserts around the caret. */
enum class NoteMarkdownAction { BOLD, ITALIC, STRIKE, BULLET, NUMBERED, TASK, HEADING, SUBHEADING, QUOTE, CODE, DIVIDER, TABLE }

object NotesLogic {

    /**
     * The notes the list shows for [filter] and [query]: the shelf the filter
     * names, [Pinned][NotesFilter.Pinned] narrowed to pinned notes, the query
     * searched over titles, tags and unlocked bodies, locked notes dropped
     * entirely while the device is locked. The trash is shown only when asked
     * for: a search never surfaces what was thrown away. Other forms of the
     * query's words, stemmed in [languageTag], match after what was typed.
     */
    fun visible(
        store: NoteStore,
        filter: NotesFilter,
        query: String,
        sort: NoteSort,
        deviceLocked: Boolean,
        now: Long = System.currentTimeMillis(),
        languageTag: String? = null,
    ): List<Note> {
        val base = filter.storeFilter.copy(includeLocked = !deviceLocked)
        val rows = if (query.isBlank()) {
            store.items(base, sort, now)
        } else {
            store.search(query, base, sort, searchLockedBodies = false, now = now, languageTag = languageTag)
        }
        return if (filter == NotesFilter.Pinned) rows.filter { it.pinned } else rows
    }

    /**
     * The quick row's notes (#864): the live shelf by when each was last
     * touched, newest first, pinned or not. Only notes the keyboard's editor
     * can take: no locked ones, none past [NoteEdit.EDITOR_MAX_LENGTH], and
     * no blank ones, which are the row's own New chip or a draft about to be
     * thrown away.
     */
    fun recent(store: NoteStore, limit: Int = QUICK_ROW_MAX): List<Note> =
        store.items(NoteFilter(NoteShelf.ACTIVE, includeLocked = false))
            .filter { !it.locked && (it.title.isNotBlank() || it.body.isNotBlank()) && it.body.length <= NoteEdit.EDITOR_MAX_LENGTH }
            .sortedByDescending { it.updatedAt }
            .take(limit)

    /** How many notes the quick row lists; older ones are a scroll of the panel's list away. */
    const val QUICK_ROW_MAX = 20

    /**
     * The passages of [items] that hold [query] (#1099), in the list's order,
     * a few per note. A locked note gives none, whatever matched it: its text
     * never leaves the store through the keyboard.
     */
    fun passages(items: List<Note>, query: String, limit: Int = PASSAGES_MAX): List<NotePassageHit> {
        if (query.trim().length < NotePassages.MIN_QUERY_LENGTH) return emptyList()
        return collectPassages(items, limit) { body, room -> NotePassages.find(body, query, room) }
    }

    /** How many passages a search lists above the notes. */
    const val PASSAGES_MAX = 24

    /**
     * The passages the clipboard's search lists above the clips (#1104), out
     * of [notes]: read as a pattern with [regex] on, the way the clips are,
     * and narrowed by the clipboard's [tag] filter to the notes with a tag of
     * that name, any case, or with [tagExcluded] to the notes without it.
     * The filters combined (#1187): a note carrying any of [tags], when there
     * are some, and none of [withoutTags].
     */
    fun clipboardPassages(
        notes: List<Note>,
        query: String,
        regex: Boolean,
        tag: String? = null,
        tagExcluded: Boolean = false,
        limit: Int = CLIPBOARD_PASSAGES_MAX,
        tags: List<String> = emptyList(),
        withoutTags: List<String> = emptyList(),
    ): List<NotePassageHit> {
        val trimmed = query.trim()
        if (trimmed.length < NotePassages.MIN_QUERY_LENGTH) return emptyList()
        val pattern = if (regex) NotePassages.pattern(trimmed) else null
        val anyOf = if (tag != null && !tagExcluded) tags + tag else tags
        val noneOf = if (tag != null && tagExcluded) withoutTags + tag else withoutTags
        fun Note.carries(wanted: String) = this.tags.any { it.equals(wanted, ignoreCase = true) }
        val shelf = if (anyOf.isEmpty() && noneOf.isEmpty()) {
            notes
        } else {
            notes.filter { note -> (anyOf.isEmpty() || anyOf.any { note.carries(it) }) && noneOf.none { note.carries(it) } }
        }
        return collectPassages(shelf, limit) { body, room ->
            if (pattern != null) NotePassages.find(body, pattern, room) else NotePassages.find(body, trimmed, room)
        }
    }

    /** Fewer than the panel's: the clipboard's search is a couple of rows tall, and the clips are under them. */
    const val CLIPBOARD_PASSAGES_MAX = 12

    /**
     * [find]'s passages of each unlocked note in [items], in order, up to
     * [limit] in all. Searched in the note's words without the rich editor's
     * tags (#1586), so a passage typed into a field never carries a
     * `<span style>`, and a coloured word still matches a phrase around it.
     */
    private fun collectPassages(
        items: List<Note>,
        limit: Int,
        find: (body: String, room: Int) -> List<NotePassage>,
    ): List<NotePassageHit> {
        val out = ArrayList<NotePassageHit>()
        for (note in items) {
            if (out.size >= limit) break
            if (note.locked) continue
            val body = com.wasimaster.wmkeyboard.core.notes.rich.NoteMarkup.strip(note.body)
            val found = find(body, minOf(NotePassages.PER_NOTE_MAX, limit - out.size))
            // The note's lines, read once for its passages and only when it has some.
            val lines = if (found.isEmpty()) emptyList() else com.wasimaster.wmkeyboard.core.notes.rich.NoteMarkup.lines(body)
            for (passage in found) {
                val (from, to) = NoteLinks.scope(body, lines, passage)
                out.add(
                    NotePassageHit(
                        noteId = note.id,
                        title = note.displayTitle(),
                        text = body.substring(passage.start, passage.end),
                        matchStart = passage.matchStart - passage.start,
                        matchEnd = passage.matchEnd - passage.start,
                        around = if (from < passage.start || to > passage.end) body.substring(from, to) else null,
                    ),
                )
            }
        }
        return out
    }

    /** The chip counts for [store], locked notes left out while the device is locked. */
    fun counts(store: NoteStore, deviceLocked: Boolean): NotesCounts {
        val locked = !deviceLocked
        return NotesCounts(
            pinned = store.items(NoteFilter(NoteShelf.ACTIVE, includeLocked = locked)).count { it.pinned },
            archived = store.count(NoteFilter(NoteShelf.ARCHIVED, includeLocked = locked)),
            trash = store.count(NoteFilter(NoteShelf.TRASH, includeLocked = locked)),
        )
    }

    /**
     * Enter in the body. A line break, and the next line's marker when the
     * caret's line is a list item: `- `, `1. ` counted on, or a fresh `- [ ] `
     * box. Enter on an item with nothing after its marker takes the marker
     * off instead, which is how every editor ends a list.
     */
    fun enter(text: CaretText): CaretText {
        val base = text.withoutSelection()
        val caret = base.at
        val lineStart = base.text.lastIndexOf('\n', caret - 1) + 1
        val lineEnd = base.text.indexOf('\n', caret).let { if (it < 0) base.text.length else it }
        val line = base.text.substring(lineStart, lineEnd)
        val marker = LIST_MARKER.find(line)
        if (marker == null || caret < lineStart + marker.groupValues[0].length) return base.typed("\n")
        val whole = marker.groupValues[0]
        val content = line.substring(whole.length)
        if (content.isBlank() && caret == lineEnd) {
            // An empty item: the list ends here, and the marker goes.
            val head = base.text.substring(0, lineStart)
            val tail = base.text.substring(lineEnd)
            return CaretText(head + tail, lineStart).typed("\n")
        }
        val indent = marker.groupValues[1]
        val next = when {
            marker.groupValues[3].isNotEmpty() -> "$indent${marker.groupValues[2]} [ ] "
            // In the digits the line is written in (#1831).
            marker.groupValues[4].isNotEmpty() ->
                "$indent${ListContinuation.nextNumber(marker.groupValues[4])}${marker.groupValues[5]} "
            else -> "$indent${marker.groupValues[2]} "
        }
        return base.typed("\n$next")
    }

    /**
     * [action] applied at the caret or over the selection. Inline styles wrap
     * the selection, or insert their markers with the caret between them;
     * applying one to text already wrapped takes the markers off. Line styles
     * toggle a prefix on every line the selection touches.
     */
    fun applyMarkdown(text: CaretText, action: NoteMarkdownAction): CaretText = when (action) {
        NoteMarkdownAction.BOLD -> wrap(text, "**")
        NoteMarkdownAction.ITALIC -> wrap(text, "_")
        NoteMarkdownAction.CODE -> wrap(text, "`")
        NoteMarkdownAction.STRIKE -> wrap(text, "~~")
        NoteMarkdownAction.SUBHEADING -> prefixLines(text) { if (it.startsWith("## ")) it.substring(3) else "## $it" }
        NoteMarkdownAction.DIVIDER -> block(text, "---")
        NoteMarkdownAction.TABLE -> block(text, TABLE_TEMPLATE)
        NoteMarkdownAction.BULLET -> prefixLines(text) { if (it.startsWith("- ")) it.substring(2) else "- $it" }
        NoteMarkdownAction.TASK -> prefixLines(text) {
            when {
                it.startsWith("- [ ] ") -> it.substring(6)
                it.startsWith("- [x] ") || it.startsWith("- [X] ") -> it.substring(6)
                it.startsWith("- ") -> "- [ ] " + it.substring(2)
                else -> "- [ ] $it"
            }
        }
        NoteMarkdownAction.HEADING -> prefixLines(text) { if (it.startsWith("# ")) it.substring(2) else "# $it" }
        NoteMarkdownAction.QUOTE -> prefixLines(text) { if (it.startsWith("> ")) it.substring(2) else "> $it" }
        NoteMarkdownAction.NUMBERED -> numberLines(text)
    }

    /**
     * What follows a `/` the caret's line starts with (#1586), when the line
     * is nothing else: "" for a lone `/`, "head" for `/head`. The editor's chip
     * row then lists the block styles that name matches, the way a slash opens
     * a menu in other notes apps. Null otherwise, so a path like `/home/me`,
     * or a slash inside a sentence, types as it always has.
     */
    fun slashQuery(text: CaretText): String? {
        if (text.hasSelection) return null
        val start = text.text.lastIndexOf('\n', text.at - 1) + 1
        val typed = text.text.substring(start, text.at)
        if (!typed.startsWith("/") || typed.length > SLASH_QUERY_MAX + 1) return null
        val query = typed.substring(1)
        return query.takeIf { q -> q.all { it.isLetter() } }
    }

    /** [action] picked from the slash list: the `/` and what was typed after it go, then the style goes on the line. */
    fun applySlash(text: CaretText, action: NoteMarkdownAction): CaretText {
        val query = slashQuery(text) ?: return applyMarkdown(text, action)
        val slashAt = text.at - query.length - 1
        val cleared = CaretText(text.text.substring(0, slashAt) + text.text.substring(text.at), slashAt)
        return applyMarkdown(cleared, action)
    }

    /** Longest name typed after a slash that still counts as asking for the list. */
    private const val SLASH_QUERY_MAX = 16

    /** A two-column table to fill in, the shape the read view draws as a table. */
    private const val TABLE_TEMPLATE = "|  |  |\n| --- | --- |\n|  |  |"

    /**
     * [lines] on lines of their own at the caret: a line break before them
     * unless the caret starts a line, and after them unless it ends one. The
     * caret lands in the first cell of a table, else after the block.
     */
    private fun block(text: CaretText, lines: String): CaretText {
        val base = text.withoutSelection()
        val at = base.at
        val before = if (at > 0 && base.text[at - 1] != '\n') "\n" else ""
        val after = if (at < base.text.length && base.text[at] != '\n') "\n" else ""
        val out = base.text.substring(0, at) + before + lines + after + base.text.substring(at)
        val caret = if (lines.startsWith("| ")) at + before.length + 2 else at + before.length + lines.length
        return CaretText(out, caret)
    }

    /**
     * How the keyboard's editor meets a note the settings app changed while it
     * was open: the store's version wins while the draft is untouched, and the
     * draft wins once the user has typed, because typed text is the one thing
     * this must never lose. A note that is gone from the store keeps the edit
     * as it is; the flush re-adds it.
     */
    fun resolveConflict(edit: NoteEdit, stored: Note?): NoteEdit {
        if (stored == null) return edit
        if (stored.updatedAt <= edit.original.updatedAt) return edit
        if (edit.dirty) return edit.copy(original = stored.copy(title = edit.original.title, body = edit.original.body, tags = edit.original.tags))
        return edit.copy(original = stored, titleDraft = stored.title, bodyDraft = stored.body, tags = stored.tags)
    }

    /**
     * Where in [body] the match of a passage sits (#1099): the passage [text]
     * found in the body, plus [matchStart] into it. The body's end when the
     * note has changed since the search and the passage is no longer there.
     */
    fun passageOffset(body: String, text: String, matchStart: Int): Int {
        // The passage was found in the tag-free text (#1586): find it there,
        // then carry the offset back to the body's own, before any tag that
        // opens right at it.
        val (plain, map) = com.wasimaster.wmkeyboard.core.notes.rich.NoteMarkup.stripMapped(body)
        val at = plain.indexOf(text)
        if (at < 0) return body.length
        val target = (at + matchStart).coerceIn(0, plain.length)
        var lo = 0
        var hi = body.length
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (map[mid] < target) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /**
     * Where the read view starts for a passage at [offset] in [body] (#1099):
     * the start of the line [LINES_BEFORE_PASSAGE] lines above it, so the
     * match comes with a little of what leads up to it.
     */
    fun readStartFor(body: String, offset: Int): Int {
        var at = offset.coerceIn(0, body.length)
        repeat(LINES_BEFORE_PASSAGE + 1) {
            if (at <= 0) return 0
            val nl = body.lastIndexOf('\n', at - 1)
            if (nl < 0) return 0
            at = nl
        }
        return at + 1
    }

    const val LINES_BEFORE_PASSAGE = 2

    /** The UTF-16 offset where line [line] of [body] starts; the end for a line past the last. */
    fun lineStartOffset(body: String, line: Int): Int {
        if (line <= 0) return 0
        var offset = 0
        var remaining = line
        while (remaining > 0) {
            val next = body.indexOf('\n', offset)
            if (next < 0) return body.length
            offset = next + 1
            remaining--
        }
        return offset
    }

    /** The source line of the block a reader tapped, read off the block itself. */
    fun blockLine(block: AiMarkdownBlocks.Block): Int = block.line

    private fun wrap(text: CaretText, marker: String): CaretText {
        if (!text.hasSelection) {
            val typed = text.typed(marker + marker)
            return CaretText(typed.text, typed.at - marker.length)
        }
        val start = text.selectionStart
        val end = text.selectionEnd
        val selected = text.selectedText
        val before = text.text.substring(0, start)
        val after = text.text.substring(end)
        return if (selected.length >= marker.length * 2 && selected.startsWith(marker) && selected.endsWith(marker)) {
            val inner = selected.substring(marker.length, selected.length - marker.length)
            CaretText(before + inner + after, start + inner.length, start)
        } else if (before.endsWith(marker) && after.startsWith(marker)) {
            val head = before.substring(0, before.length - marker.length)
            CaretText(head + selected + after.substring(marker.length), head.length + selected.length, head.length)
        } else {
            val wrapped = marker + selected + marker
            CaretText(before + wrapped + after, start + wrapped.length, start)
        }
    }

    private fun prefixLines(text: CaretText, transform: (String) -> String): CaretText {
        val (start, end) = lineSpan(text)
        val lines = text.text.substring(start, end).split('\n').map(transform)
        val replaced = lines.joinToString("\n")
        val out = text.text.substring(0, start) + replaced + text.text.substring(end)
        return if (text.hasSelection) {
            CaretText(out, start + replaced.length, start)
        } else {
            // One line and a caret: keep it where it was in the text, moved by
            // what the prefix added or took.
            val delta = replaced.length - (end - start)
            CaretText(out, (text.at + delta).coerceIn(start, start + replaced.length))
        }
    }

    private fun numberLines(text: CaretText): CaretText {
        val (start, end) = lineSpan(text)
        val lines = text.text.substring(start, end).split('\n')
        val numbered = lines.all { ORDERED.containsMatchIn(it) }
        val replaced = lines.mapIndexed { i, line ->
            if (numbered) line.replaceFirst(ORDERED, "") else "${i + 1}. $line"
        }.joinToString("\n")
        val out = text.text.substring(0, start) + replaced + text.text.substring(end)
        return if (text.hasSelection) {
            CaretText(out, start + replaced.length, start)
        } else {
            val delta = replaced.length - (end - start)
            CaretText(out, (text.at + delta).coerceIn(start, start + replaced.length))
        }
    }

    /** The span of whole lines the caret or the selection touches. */
    private fun lineSpan(text: CaretText): Pair<Int, Int> {
        val start = text.text.lastIndexOf('\n', text.selectionStart - 1) + 1
        val endProbe = if (text.hasSelection && text.selectionEnd > 0 && text.text[text.selectionEnd - 1] == '\n') {
            text.selectionEnd - 1
        } else {
            text.selectionEnd
        }
        val end = text.text.indexOf('\n', endProbe).let { if (it < 0) text.text.length else it }
        return start to end
    }

    // Built on first use: each compiled Regex holds native ICU sets for the
    // life of the process, about 15 KB across this file's patterns.
    /** Indent, marker, optional task box, optional number, and the number's punctuation. */
    private val LIST_MARKER by lazy { Regex("""^( *)(?:([-*+]) (\[[ xX]\] )?|(\p{Nd}{1,3})([.)।]) )""") }
    private val ORDERED by lazy { Regex("""^ *\p{Nd}{1,3}[.)।] """) }
}
