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

/** Whether this is a note [NoteClips] drew as a clip, and no clip of the history's. */
internal val ClipItem.isNote: Boolean get() = id < 0

/** The note behind a clip that [isNote]. */
internal val ClipItem.noteId: Long get() = -id
