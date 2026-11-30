package com.wasimaster.wmkeyboard.core.input.composer

/**
 * The keys of a pinyin board that puts two letters on each (the 14-key layout),
 * as [CompactPinyinComposer]'s buffer holds them.
 *
 * T9 gets by on digits, but fourteen keys are more than there are digits, and
 * a letter has to keep meaning the letter: one picked from a key's popup, or
 * typed on a hardware keyboard, is exact. So a tap on a key of several letters
 * is one private-use character that names the key, and everything else in the
 * buffer is what it looks like. One character is always one key press, which
 * is what prefix commit, backspace and a caret inside the reading all count in.
 *
 * A syllable picked from the reading column (#635) keeps its presses too. Each
 * becomes a second private-use character, naming the key *and* the letter it
 * was picked as, with the first of the syllable marked as its start. The pick
 * can then be undone to exactly the keys that were pressed, and two picked
 * syllables never run into one (`xi` then `an` is not `xian`).
 *
 * **None of these characters may leave the composer.** They are only a buffer:
 * what reaches the field, the strip, a learned reading or Enter is always
 * [spelled] letters or a conversion. The service sees them as opaque, and they
 * are no letters to it, so nothing that gathers words from a buffer takes one.
 */
object CompactPinyin {

    /** The shipped board's keys, in grid order. */
    val GROUPS: List<String> =
        listOf("qw", "er", "ty", "ui", "op", "as", "df", "gh", "jk", "l", "zx", "cv", "bn", "m")

    /** The most letters one key can carry and still be a guess: a T9 key has four. */
    private const val MAX_LETTERS = 8

    /** A key as tapped, then each of its letters as picked, then each as a picked syllable's start. */
    private const val STRIDE = 1 + 2 * MAX_LETTERS

    /** Far more keys than any board has; a key past it is read as its first letter. */
    private const val MAX_GROUPS = 128

    private const val FIRST = '\uE000'
    private val LAST = FIRST + STRIDE * MAX_GROUPS - 1

    /**
     * The letters of every key a buffer can name, in the order they were first
     * met. The shipped keys come first, then each letter alone (a picked
     * syllable can have exact letters in it), and then the keys of a layout the
     * user edited, as they are tapped. Only ever added to while the process
     * runs, and no buffer outlives it, so a number never changes its meaning.
     */
    @Volatile
    private var groups: List<String> = GROUPS.filter { it.length > 1 } + ('a'..'z').map { it.toString() }

    private fun indexOf(letters: String): Int {
        val known = groups.indexOf(letters)
        if (known >= 0) return known
        synchronized(this) {
            val again = groups.indexOf(letters)
            if (again >= 0) return again
            if (groups.size >= MAX_GROUPS) return -1
            groups = groups + letters
            return groups.size - 1
        }
    }

    /**
     * What a press typing [text] adds to the buffer, [letters] being every
     * letter its key stands for, or null for a letter that came from nowhere
     * else. Only a tap is ambiguous, and a tap types its key's first letter: a
     * flick to the other letter, or a letter from the popup, stays itself.
     */
    fun tap(text: String, letters: String?): String {
        val typed = text.singleOrNull()?.lowercaseChar() ?: return text
        val set = letters?.lowercase()?.filter { it in 'a'..'z' }.orEmpty()
        if (set.length !in 2..MAX_LETTERS || set[0] != typed) return text
        val group = indexOf(set)
        return if (group < 0) text else (FIRST + group * STRIDE).toString()
    }

    /** [letters] as taps on the keys of [board], for a spelling that was never pressed key by key. */
    fun taps(letters: String, board: List<String> = GROUPS): String = buildString(letters.length) {
        for (c in letters) {
            val key = board.firstOrNull { c.lowercaseChar() in it }
            append(if (key == null) c.toString() else tap(key.take(1), key))
        }
    }

    private fun isKey(c: Char): Boolean = c in FIRST..LAST

    /** Whether [c] is a press the user has settled the letter of by picking a syllable. */
    fun isPicked(c: Char): Boolean = isKey(c) && (c - FIRST) % STRIDE != 0

    /** Whether [c] is the first press of a picked syllable. */
    fun startsPick(c: Char): Boolean = isKey(c) && (c - FIRST) % STRIDE > MAX_LETTERS

    /** Whether [c] still has more than one letter it could be. */
    fun isOpen(c: Char): Boolean = isKey(c) && (c - FIRST) % STRIDE == 0

    /** Every letter the key behind [c] stands for, whether or not one was picked; empty for a boundary. */
    private fun keyLetters(c: Char): String = when {
        isKey(c) -> groups.getOrElse((c - FIRST) / STRIDE) { "" }
        c in 'a'..'z' -> c.toString()
        c in 'A'..'Z' -> c.lowercaseChar().toString()
        // A thumb that caught the number row (#1107): each digit stands over
        // one half of a key, so it can mean either of that key's letters.
        c in '0'..'9' -> NUMBER_ROW_LETTERS[c - '0'].let { letter -> GROUPS.first { letter in it } }
        else -> ""
    }

    /** What [c] can spell: the letter it was picked as, else every letter of its key. */
    fun letters(c: Char): String {
        val all = keyLetters(c)
        if (!isPicked(c)) return all
        return all.getOrNull(((c - FIRST) % STRIDE - 1) % MAX_LETTERS)?.toString().orEmpty()
    }

    /** [c] settled as [letter], as the [first] of its syllable or not; [c] itself when its key has no such letter. */
    fun picked(c: Char, letter: Char, first: Boolean): Char {
        val all = keyLetters(c)
        val at = all.indexOf(letter)
        val group = if (at < 0) -1 else indexOf(all)
        if (group < 0) return c
        return FIRST + group * STRIDE + 1 + at + if (first) MAX_LETTERS else 0
    }

    /** [c] as it was pressed, before any syllable was picked over it. */
    fun unpicked(c: Char): Char {
        if (!isPicked(c)) return c
        val all = keyLetters(c)
        return if (all.length == 1) all[0] else FIRST + (c - FIRST) / STRIDE * STRIDE
    }

    /**
     * [buffer] as plain letters, each press as the first letter it could be:
     * what shows when nothing reads it, and never a private-use character.
     */
    fun spelled(buffer: String): String = buildString(buffer.length) {
        for (c in buffer) if (isKey(c)) append(letters(c).firstOrNull() ?: continue) else append(c)
    }

    /**
     * Where the picked syllable starting at [from] ends, or [from] when none
     * starts there. A pick whose presses were since edited into or cut short
     * has lost its start or its end, and the caller decides what is left of it.
     */
    fun pickEnd(buffer: String, from: Int): Int {
        if (from >= buffer.length || !isPicked(buffer[from])) return from
        var end = from + 1
        while (end < buffer.length && isPicked(buffer[end]) && !startsPick(buffer[end])) end++
        return end
    }

    /** The letter under each digit of a number row, `0` first, as full pinyin reads a slip onto it. */
    private const val NUMBER_ROW_LETTERS = "pqwertyuio"
}
