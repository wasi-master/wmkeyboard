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
 * Main thread only. For a word whose buffer is what the field shows.
 */
internal class SmartTextAhead {
    private var word: StringBuilder? = null
    private var field = 0
    private var start = 0
    private var ahead = ""

    /** [ahead] goes back to the beginning of the field. */
    private var whole = false

    /**
     * The last [lookbehind] characters in front of [caret], with the buffer
     * [word] in field [field] standing there as [shown], or null when the
     * field has to be asked.
     */
    fun textFor(word: StringBuilder, field: Int, caret: Int, shown: String, lookbehind: Int): String? {
        if (shown.isEmpty() || this.word !== word || this.field != field || caret != start + shown.length) return null
        if (!whole && ahead.length + shown.length < lookbehind) return null
        return (ahead + shown).takeLast(lookbehind)
    }

    /**
     * Keeps what a read of [asked] characters gave ([read]) with [shown] at the
     * caret. A text that does not end in the word, one the app writes its own
     * way or an answer that never came, is nothing to go on from.
     */
    fun keep(word: StringBuilder, field: Int, caret: Int, shown: String, read: String, asked: Int) {
        drop()
        if (shown.isEmpty() || caret < shown.length || !read.endsWith(shown)) return
        this.word = word
        this.field = field
        start = caret - shown.length
        ahead = read.dropLast(shown.length)
        whole = read.length < asked
    }

    fun drop() {
        word = null
        ahead = ""
    }

    companion object {
        /** Read past the lookbehind, so that taking a few letters back needs no new read either. */
        const val SLACK = 32
    }
}
