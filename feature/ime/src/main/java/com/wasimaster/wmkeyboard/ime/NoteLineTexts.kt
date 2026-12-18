package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.clipboard.ClipItem
import com.wasimaster.wmkeyboard.core.clipboard.capClipText
import com.wasimaster.wmkeyboard.core.clipboard.expiresAt
import com.wasimaster.wmkeyboard.core.clipboard.shownName
import com.wasimaster.wmkeyboard.core.notes.Note
import com.wasimaster.wmkeyboard.core.notes.rich.NoteMarkup
import com.wasimaster.wmkeyboard.core.tools.NoteLineExtra
import com.wasimaster.wmkeyboard.core.tools.NoteLineText

/**
 * Which notes and clips the note-line chip (#1099) may take lines from.
 *
 * Never a locked, archived or trashed note. The other notes are read in
 * incognito too, and over the lock screen once the phone has been unlocked
 * since it started. Clips are read only when the user adds them, never in
 * incognito unless the user lets them be read there too, never in a password
 * field, never before the first unlock or over the lock screen, and never one
 * marked sensitive or past its time.
 */
internal object NoteLineTexts {

    /** The most clips read for the chip. */
    const val MAX_CLIPS = 2_000

    /**
     * The most characters read of the clips longer than [SHORT_CLIP_CHARS]
     * together. A clip that would go past it is left out whole.
     */
    const val MAX_CLIP_CHARS = 500_000

    /**
     * A clip this long or shorter counts against [MAX_SHORT_CLIP_CHARS]
     * instead, so a few big pastes copied lately never leave an old short
     * clip unread (#1099).
     */
    const val SHORT_CLIP_CHARS = 2_000

    /** The most characters read of the short clips together. */
    const val MAX_SHORT_CLIP_CHARS = 1_000_000

    /** The most characters of a clip's first line that stand in for its name. */
    private const val MAX_NAME_CHARS = 80

    /** [notes] as texts, in their order. */
    fun ofNotes(notes: List<Note>): List<NoteLineText> =
        notes.filterNot { it.locked || it.archived || it.inTrash }
            .map { NoteLineText(it.displayTitle(), NoteMarkup.strip(it.body), it.id) }

    /**
     * Whether any clip may be read: the user added them ([extras]), the field
     * is not [privateField] (a password's, or incognito's: [privateForClips]), and the clipboard is
     * [accessible], which is only asked when the rest is so.
     */
    fun mayReadClips(extras: Set<NoteLineExtra>, privateField: Boolean, accessible: () -> Boolean): Boolean =
        NoteLineExtra.CLIPS in extras && !privateField && accessible()

    /**
     * Whether a field is private for the clips: a password's always, and an
     * [incognito] one unless the user asked for clips there too
     * ([alsoInIncognito], #1099).
     */
    fun privateForClips(secureField: Boolean, incognito: Boolean, alsoInIncognito: Boolean): Boolean =
        secureField || (incognito && !alsoInIncognito)

    /** Whether [clip] may be read at [now], where an unpinned clip is kept for [expiryMillis] (0 for ever). */
    fun usable(clip: ClipItem, expiryMillis: Long, now: Long): Boolean {
        if (!clip.kind.isTextual || clip.sensitive) return false
        val end = endOf(clip, expiryMillis)
        return end == null || now <= end
    }

    /** When [clip], which is not sensitive, expires, or null when it never does. */
    fun endOf(clip: ClipItem, expiryMillis: Long): Long? = clip.expiresAt(expiryMillis, sensitiveExpiryMillis = 0L)

    /**
     * The clips out of [all] that may be read at one moment. Worked out once
     * and kept while [isFor] says so, since the chip asks at every key.
     */
    class Clips(private val all: List<ClipItem>, private val expiryMillis: Long, now: Long) {
        val readable: List<ClipItem> = all.filter { usable(it, expiryMillis, now) }

        /** The first moment one of [readable] expires. */
        private val until: Long = readable.minOfOrNull { endOf(it, expiryMillis) ?: Long.MAX_VALUE } ?: Long.MAX_VALUE

        /**
         * A number that changes when one of [readable] is added, deleted, edited,
         * renamed, moved, hidden or expires, worked out without reading any text.
         */
        val stamp: Long = readable.fold(17L) { stamp, clip ->
            var next = stamp * 31 + clip.id
            next = next * 31 + clip.timestamp
            next = next * 31 + (clip.editedAt ?: 0L)
            next = next * 31 + clip.text.length
            next = next * 31 + clip.name.hashCode()
            next * 31 + (if (kept(clip)) 1 else 0)
        }

        /** Whether this is still the answer for [all], the very same list, at [now]. */
        fun isFor(all: List<ClipItem>, expiryMillis: Long, now: Long): Boolean =
            this.all === all && this.expiryMillis == expiryMillis && now <= until
    }

    /**
     * [clips], all of them [usable], as texts: those the user chose to keep
     * first (pinned, or in a clipboard of their own) and then the newest, up
     * to [MAX_CLIPS] of them, [MAX_CLIP_CHARS] of the long ones and
     * [MAX_SHORT_CLIP_CHARS] of the short ones.
     */
    fun ofClips(clips: List<ClipItem>): List<NoteLineText> {
        var room = MAX_CLIP_CHARS
        var shortRoom = MAX_SHORT_CLIP_CHARS
        val out = ArrayList<NoteLineText>()
        for (clip in clips.sortedWith(compareByDescending<ClipItem> { kept(it) }.thenByDescending { it.timestamp })) {
            if (out.size == MAX_CLIPS) break
            val length = clip.text.length
            if (length <= SHORT_CLIP_CHARS) {
                if (length > shortRoom) continue
                shortRoom -= length
            } else {
                if (length > room) continue
                room -= length
            }
            out += NoteLineText(nameOf(clip), clip.text, clip.id, clip = true)
        }
        return out
    }

    private fun kept(clip: ClipItem): Boolean = clip.pinned || clip.shelf.isNotEmpty()

    /** The name the user gave [clip], or the start of its first line with words. */
    private fun nameOf(clip: ClipItem): String = clip.shownName.ifBlank {
        val text = clip.text
        val start = text.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
        val stop = text.indexOf('\n', start).let { if (it < 0) text.length else it }
        // One more than is kept, so a pair of halves is never parted by this cut.
        capClipText(text.substring(start, minOf(stop, start + MAX_NAME_CHARS + 1)), MAX_NAME_CHARS).trim()
    }
}
