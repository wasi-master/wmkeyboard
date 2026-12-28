package com.wasimaster.wmkeyboard.ime

/**
 * The text in front of the word being typed, as the last read of the field
 * for the smart chips found it.
 *
 * That text does not change while the word grows, and the keyboard knows what
 * each letter adds, so the letters after a word's first need no read of their
 * own: a read is two trips into the app and a wait for it. [textFor] answers
 * only while the caret the app reports sits right behind the word at its full
 * length. Anything the app or the user did to the text in front moves it, and
 * the field is read again.
 *
 * A read made between two words, with an empty buffer standing at the caret,
 * serves the next word's first letter too: that letter goes into the very
 * same buffer. Whoever edits the field in between has to [drop] it.
 *
 * Main thread only. For a word whose shown text the keyboard knows, whether
 * that is the buffer itself or the reading of it a transliteration shows.
 */
internal class SmartTextAhead {
    private var word: StringBuilder? = null
    private var field = 0
    private var start = 0
    private var ahead = ""

    /** [ahead] goes back to the beginning of the field. */
    private var whole = false

    /** Counts the [drop]s, so that a read already on its way at one of them is not kept. */
    var drops = 0
        private set

    /**
     * The last [lookbehind] characters in front of [caret], with the buffer
     * [word] in field [field] standing there as [shown], or null when the
     * field has to be asked, as it always is for an empty [shown].
     */
    fun textFor(word: StringBuilder, field: Int, caret: Int, shown: String, lookbehind: Int): String? {
        if (shown.isEmpty() || this.word !== word || this.field != field || caret != start + shown.length) return null
        if (!whole && ahead.length + shown.length < lookbehind) return null
        return (ahead + shown).takeLast(lookbehind)
    }

    /**
     * Keeps what a read of [asked] characters gave ([read]) with [shown] at the
     * caret, "" between two words or null when what the field shows is not
     * known. A text that does not end in the word, one the app writes its own
     * way or an answer that never came, is nothing to go on from.
     */
    fun keep(word: StringBuilder, field: Int, caret: Int, shown: String?, read: String, asked: Int) {
        drop()
        if (shown == null || caret < shown.length || !read.endsWith(shown)) return
        // No answer looks like an empty field, which is only so at its start.
        if (shown.isEmpty() && read.isEmpty() && caret > 0) return
        this.word = word
        this.field = field
        start = caret - shown.length
        ahead = read.dropLast(shown.length)
        whole = read.length < asked
    }

    fun drop() {
        drops++
        word = null
        ahead = ""
    }

    companion object {
        /** Read past the lookbehind, so that taking a few letters back needs no new read either. */
        const val SLACK = 32
    }
}
