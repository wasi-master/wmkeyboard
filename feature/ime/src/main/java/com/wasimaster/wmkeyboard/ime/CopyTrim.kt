package com.wasimaster.wmkeyboard.ime

import android.content.ClipData
import android.content.ClipDescription
import android.content.Context
import android.os.PersistableBundle

/**
 * Trim copied text (#1647): what a copy becomes on the system clipboard
 * without the spaces and line breaks around it. The history keeps every text
 * without them, but the phone's own paste gives the copy as it was made.
 *
 * The copy listener decides whether to trim at all, and never does for a
 * secret. [write] puts the result back with the same self-write the copy
 * rules use, plus a mark of its own: see [wrote].
 */
internal object CopyTrim {

    /** Marks a trimmed copy in its extras. */
    private const val TRIMMED_KEY = "com.wasimaster.wmkeyboard.TRIMMED_COPY"

    /**
     * [clip]'s text trimmed, or null to leave the copy alone. [changed] is the
     * text the copy rules or the link cleaning put back in its place, when
     * they do; null trims the text as copied.
     *
     * Only for a copy that is one plain text and nothing else. Markup can't
     * be trimmed to match its text, so a formatted copy is left alone, and so
     * is one with a URI, an intent, or data of a type of its app's own.
     */
    fun of(clip: ClipData, changed: String?): CharSequence? {
        if (clip.itemCount != 1) return null
        val item = clip.getItemAt(0)
        val text = item.text ?: return null
        if (item.htmlText != null || item.uri != null || item.intent != null) return null
        val types = clip.description ?: return null
        for (index in 0 until types.mimeTypeCount) {
            if (types.getMimeType(index) != ClipDescription.MIMETYPE_TEXT_PLAIN) return null
        }
        return ends(changed ?: text)
    }

    /**
     * [text] without the spaces and line breaks around it, or null when it has
     * none or nothing else. Any styling inside it stays, being part of the
     * text itself.
     *
     * A text of more than one line loses only the blank lines before it, not
     * the spaces its first line starts with: in copied code they line that
     * line up with the ones below.
     */
    fun ends(text: CharSequence): CharSequence? {
        val end = text.indexOfLast { !it.isWhitespace() } + 1
        if (end == 0) return null
        var start = text.indexOfFirst { !it.isWhitespace() }
        if ((start until end).any { isLineBreak(text[it]) }) {
            while (start > 0 && !isLineBreak(text[start - 1])) start--
        }
        return if (start == 0 && end == text.length) null else text.subSequence(start, end)
    }

    /** Puts [trimmed], from [of], back in place of [clip], whose label and extras it keeps. */
    fun write(context: Context, clip: ClipData, trimmed: CharSequence): Boolean = runCatching {
        val back = ClipData.newPlainText(clip.description?.label, trimmed)
        val extras = clip.description?.extras?.let { PersistableBundle(it) } ?: PersistableBundle()
        extras.putBoolean(TRIMMED_KEY, true)
        back.description.extras = extras
        ClipboardWriteGate.writeClip(context, back, selfWrite = true)
    }.getOrDefault(false)

    /**
     * Whether [clip] is a copy [write] put back. From Android 12 the copy
     * listener hears of a text twice, the second time once Android has looked
     * for links in it. The self-write's token is used up by the first, so
     * without this mark the second would pass for a new copy.
     */
    fun wrote(clip: ClipData?): Boolean =
        runCatching { clip?.description?.extras?.getBoolean(TRIMMED_KEY, false) == true }.getOrDefault(false)

    private fun isLineBreak(c: Char): Boolean = c == '\n' || c == '\r'
}
