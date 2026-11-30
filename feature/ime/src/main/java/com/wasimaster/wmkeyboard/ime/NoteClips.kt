package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.clipboard.ClipItem
import com.wasimaster.wmkeyboard.core.notes.Note
import com.wasimaster.wmkeyboard.core.notes.rich.NoteMarkup

/**
 * The user's notes as the clipboard draws them under its Notes chip (#612):
 * each one a clip, so its card, its few lines and its hold popup are a clip's.
 *
 * Such a clip is never in the clipboard's store. Its id is its note's made
 * negative, and a clip's own ids start at one, so [isNote] tells them apart
 * everywhere a clip is passed on.
 */
internal object NoteClips {

    /** How much of a note's body its card and hold popup read; a press types the whole of it. */
    private const val MAX_BODY = 8_000

    /**
     * [notes] as clips, in their order. A locked note is left out, as it is
     * from everything the clipboard finds, and so is an empty one.
     */
    fun of(notes: List<Note>): List<ClipItem> = notes.mapNotNull { note ->
        if (note.locked) return@mapNotNull null
        val title = note.title.trim()
        val body = NoteMarkup.strip(cut(note.body)).trim()
        val text = if (title.isEmpty() || body.isEmpty()) title + body else title + "\n" + body
        if (text.isEmpty()) return@mapNotNull null
        ClipItem(
            id = -note.id,
            text = text,
            pinned = note.pinned,
            timestamp = note.updatedAt,
            tags = note.tags,
        )
    }

    /**
     * How the card of [note], one of [of]'s clips, shows the note's [title]:
     * apart from the text under it, where a clip's name goes. Null for a note
     * with no title, or with nothing but one, whose text is shown as it is.
     *
     * Only for drawing. The clip has no name, and its text still starts with
     * the title, so a search, the hold popup and its actions all find it there.
     */
    fun face(note: ClipItem, title: String): NoteFace? {
        val own = title.trim()
        if (own.isEmpty() || !note.text.startsWith(own + "\n")) return null
        val body = note.text.substring(own.length + 1)
        return NoteFace(if (startsWithTitle(body, own)) "" else own.replace('\n', ' '), body)
    }

    /**
     * Whether [body] starts with the words of [title], whatever their case and
     * the spaces in them, and whatever Markdown comes before them: the card
     * draws `# List` as a heading that says List.
     */
    private fun startsWithTitle(body: String, title: String): Boolean =
        startsWithTitle(body, title, from = 0) ||
            startsWithTitle(body, title, from = body.indexOfFirst { !it.isWhitespace() && it !in "#*_~`>" }.coerceAtLeast(0))

    private fun startsWithTitle(body: String, title: String, from: Int): Boolean {
        var at = from
        for (c in title) {
            if (c.isWhitespace()) continue
            while (at < body.length && body[at].isWhitespace()) at++
            if (at == body.length || !body[at].equals(c, ignoreCase = true)) return false
            at++
        }
        if (at == body.length) return true
        // Not part of a longer word: "Shop" over "Shopping list" says something of its own.
        val next = body.codePointAt(at)
        return !Character.isLetterOrDigit(next) && when (Character.getType(next)) {
            Character.NON_SPACING_MARK.toInt(),
            Character.COMBINING_SPACING_MARK.toInt(),
            Character.ENCLOSING_MARK.toInt(),
            -> false
            else -> true
        }
    }

    /** The first [MAX_BODY] of [body], not ending between the halves of a pair. */
    private fun cut(body: String): String {
        if (body.length <= MAX_BODY) return body
        val end = if (body[MAX_BODY - 1].isHighSurrogate()) MAX_BODY - 1 else MAX_BODY
        return body.substring(0, end)
    }

    /** The pinned ones first unless [pinsInPlace], the last changed first in each, or the other way round when [oldestFirst]. */
    fun sorted(items: List<ClipItem>, pinsInPlace: Boolean, oldestFirst: Boolean): List<ClipItem> {
        val byTime = if (oldestFirst) items.sortedBy { it.timestamp } else items.sortedByDescending { it.timestamp }
        return if (pinsInPlace) byTime else byTime.sortedByDescending { it.pinned }
    }
}

/** A note's card: its [title], empty when [body] already starts with it, and the [body] under it. See [NoteClips.face]. */
internal class NoteFace(val title: String, val body: String)

/** Whether this is a note [NoteClips] drew as a clip, and no clip of the history's. */
internal val ClipItem.isNote: Boolean get() = id < 0

/** The note behind a clip that [isNote]. */
internal val ClipItem.noteId: Long get() = -id
