package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.text.EmojiGraphemes

/**
 * How many UTF-16 chars [steps] caret steps cover in [text], the text beside
 * the caret on the side it moves to: [backward] walks from the end of [text],
 * otherwise from its start. A whole emoji is one step, however many characters
 * it is made of (a heart, a skin tone, a family), so the caret never stops
 * inside one (#1857); other text steps a code point at a time. A step past the
 * end of [text] covers nothing.
 */
internal fun caretStepChars(text: CharSequence, steps: Int, backward: Boolean): Int {
    var chars = 0
    var left = steps
    while (left > 0 && chars < text.length) {
        chars += if (backward) {
            val end = text.length - chars
            val rest = text.subSequence((end - EMOJI_REACH).coerceAtLeast(0), end)
            maxOf(EmojiGraphemes.deleteLength(rest), lastCodePointLength(rest))
        } else {
            val rest = text.subSequence(chars, (chars + EMOJI_REACH).coerceAtMost(text.length))
            val cluster = EmojiGraphemes.forwardDeleteLength(rest)
            if (EmojiGraphemes.isEmojiOnly(rest.subSequence(0, cluster))) {
                cluster
            } else {
                Character.charCount(Character.codePointAt(rest, 0))
            }
        }
        left--
    }
    return chars
}

/** The longest emoji sequences run to about 35 chars. */
private const val EMOJI_REACH = 64

/** How many UTF-16 chars the last letter of [text] is: 2 for one outside the basic plane, else 1. */
internal fun lastCodePointLength(text: CharSequence): Int {
    val n = text.length
    return if (n >= 2 && Character.isSurrogatePair(text[n - 2], text[n - 1])) 2 else 1
}

/**
 * The same for the first or last [count] code points of [text], which is how
 * a plugin counts: Python sees an emoji as one character where the field
 * counts two.
 */
internal fun codePointChars(text: CharSequence, count: Int, fromEnd: Boolean): Int {
    if (count <= 0) return 0
    if (count >= Character.codePointCount(text, 0, text.length)) return text.length
    return if (fromEnd) {
        text.length - Character.offsetByCodePoints(text, text.length, -count)
    } else {
        Character.offsetByCodePoints(text, 0, count)
    }
}
