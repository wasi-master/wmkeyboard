package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.text.AddressToken

/**
 * The rules for "Space between Chinese, Japanese or Korean and Latin letters"
 * (`AutoTextSettings.spaceMixedScripts`), apart from the keyboard so they can
 * be checked on text alone. The service reads the field and types the space;
 * this says when one belongs.
 *
 * Letters only. Digits stay against their neighbour on both sides: 3月, 第2章,
 * 5個 and 5개 are one word each, and Japanese and Korean never part them.
 * Some Chinese style guides do ("花了 5000 元"), but they make exceptions by
 * meaning, for dates and units, which a rule about characters cannot.
 */

/** The text to read in front of the caret for these rules: enough to see a whole web address. */
internal const val MIXED_SPACE_LOOKBACK = AddressToken.LOOKBACK

/**
 * Whether [text], about to go in right after [before], takes a space in front:
 * - a Latin letter straight after a Han, kana or Hangul one ("我用 iPhone",
 *   "저는 Apple");
 * - a Han or kana letter straight after a Latin one ("iPhone 很好"). Never
 *   Hangul, whose particles join the word they follow: "PC를".
 *
 * Nothing but two such letters side by side does, so a space, a mark, an emoji
 * or a digit on either side of the caret settles it, and fullwidth letters
 * (Ａ), which are as wide as the characters beside them, need none. Neither
 * does a hashtag or a mention ("#我的"), which a space would end early, nor a
 * web or email address.
 */
internal fun needsMixedScriptSpace(before: CharSequence, text: CharSequence): Boolean {
    if (before.isEmpty() || text.isEmpty()) return false
    val right = Character.codePointAt(text, 0)
    val left = lastLetter(before)
    val parts = when {
        isLatinLetter(right) -> isHanOrKana(left) || isHangul(left)
        isHanOrKana(right) -> isLatinLetter(left)
        else -> false
    }
    return parts && !inTagOrMention(before) && !AddressToken.endsInAddress(before)
}

/** Whether [text] starts with a Latin letter: the check made before the field is read. */
internal fun startsLatinWord(text: CharSequence): Boolean =
    text.isNotEmpty() && isLatinLetter(Character.codePointAt(text, 0))

/** The last character of [text] once the marks written over it are passed: the が of が spelled か + ゙. */
private fun lastLetter(text: CharSequence): Int {
    var at = text.length
    while (at > 0) {
        val cp = Character.codePointBefore(text, at)
        if (Character.getType(cp) != Character.NON_SPACING_MARK.toInt()) return cp
        at -= Character.charCount(cp)
    }
    return 0
}

/** A letter of the Latin alphabet, at its ordinary width. Not ª or ⁿ, which stand for something else. */
private fun isLatinLetter(cp: Int): Boolean {
    if (cp in FULLWIDTH_FORMS) return false
    return when (Character.getType(cp).toByte()) {
        Character.UPPERCASE_LETTER, Character.LOWERCASE_LETTER, Character.TITLECASE_LETTER ->
            Character.UnicodeScript.of(cp) == Character.UnicodeScript.LATIN
        else -> false
    }
}

private fun isHanOrKana(cp: Int): Boolean {
    if (cp in KANA_MARKS) return true
    return when (Character.UnicodeScript.of(cp)) {
        // 〇 is a numeral by its type, and a Han character like any other.
        Character.UnicodeScript.HAN -> Character.isLetter(cp) || cp == HAN_ZERO
        Character.UnicodeScript.HIRAGANA, Character.UnicodeScript.KATAKANA -> Character.isLetter(cp)
        else -> false
    }
}

private fun isHangul(cp: Int): Boolean =
    Character.isLetter(cp) && Character.UnicodeScript.of(cp) == Character.UnicodeScript.HANGUL

/** Whether the word [before] ends in has a `#` or an `@` against its front. */
private fun inTagOrMention(before: CharSequence): Boolean {
    var at = before.length
    while (at > 0) {
        val cp = Character.codePointBefore(before, at)
        val type = Character.getType(cp)
        val word = Character.isLetterOrDigit(cp) || cp == '_'.code ||
            type == Character.NON_SPACING_MARK.toInt() || cp in KANA_MARKS || cp == HAN_ZERO
        if (!word) return cp == '#'.code || cp == '@'.code || cp == FULLWIDTH_HASH || cp == FULLWIDTH_AT
        at -= Character.charCount(cp)
    }
    return false
}

/**
 * What the keyboard remembers of these spaces, so it neither argues with a
 * user who deleted one nor leaves one behind that nothing needs any more.
 * A place in the field is known by the text in front of it.
 */
internal class MixedScriptSpaces {

    /** The text in front of the last space typed here. */
    private var ours: String? = null

    /** The word being typed is the one right after [ours]. */
    private var open = false

    /** That word is deleted again, and nothing was typed since. */
    private var bare = false

    /** The text in front of the last space of this kind the user deleted. */
    private var declined: String? = null

    /** The next conversion joins what is behind it: No space was on when its reading started. One-shot. */
    private var joinReading = false

    /** Whether to type a space between [before] and [text] ([needsMixedScriptSpace]), and that it was typed. */
    fun adds(before: CharSequence, text: CharSequence): Boolean {
        if (!needsMixedScriptSpace(before, text) || declinedAt(before)) return false
        declined = null
        ours = spot(before)
        open = true
        bare = false
        return true
    }

    /** Whether the user just deleted the space after [before]: none is typed there again. */
    private fun declinedAt(before: CharSequence): Boolean = declined != null && spot(before) == declined

    /**
     * Whether the user just deleted the space this rule types between [before]
     * and [text]. Asked by the spaces glides and strip picks type anyway, so
     * theirs doesn't come back either.
     */
    fun declines(before: CharSequence, text: CharSequence): Boolean =
        declinedAt(before) && needsMixedScriptSpace(before, text)

    /** A Backspace left [left] of [before]. A single space gone is one the user doesn't want there. */
    fun deleted(before: CharSequence, left: CharSequence) {
        open = false
        bare = false
        if (before.length == left.length + 1 && before[before.length - 1] == ' ') declined = spot(left)
    }

    /** A word's first letter goes in, before [adds] is asked: after a [bare] space, that space is its own. */
    fun wordStarts() {
        open = bare
        bare = false
    }

    /** Backspace took the last letter of the word being typed. */
    fun wordEmptied() {
        bare = open
        open = false
    }

    /** Whether [takesBack] could say yes, asked before the field is read. */
    val mayTakeBack: Boolean get() = bare

    /**
     * Whether a conversion starting after [before] should delete the space in
     * front of it: one typed here for a Latin word that Backspace then took
     * whole, so 你好, a letter by mistake, Backspace and 世界 is 你好世界. Not
     * after Hangul, which is written with spaces of its own.
     */
    fun takesBack(before: CharSequence): Boolean {
        val typed = ours
        val wasBare = bare
        bare = false
        if (!wasBare || typed == null || before.isEmpty() || before[before.length - 1] != ' ') return false
        val left = before.subSequence(0, before.length - 1)
        return spot(left) == typed && left.isNotEmpty() && isHanOrKana(lastLetter(left))
    }

    /** A conversion's reading starts, with No space on ([joins]) or not. */
    fun readingStarts(joins: Boolean) {
        open = false
        joinReading = joins
    }

    /** Whether the conversion going in now joins what is behind it. */
    fun takeJoinReading(): Boolean = joinReading.also { joinReading = false }

    /** Another field. */
    fun clear() {
        ours = null
        open = false
        bare = false
        declined = null
        joinReading = false
    }

    private fun spot(before: CharSequence): String = before.takeLast(SPOT_CHARS).toString()

    private companion object {
        /** Enough of the text to tell one place from another. */
        const val SPOT_CHARS = 24
    }
}

/** ー and the halfwidth ｰ ﾞ ﾟ: shared by both kana, so the script they report is neither. */
private val KANA_MARKS = intArrayOf(0x30FC, 0xFF70, 0xFF9E, 0xFF9F)
private const val HAN_ZERO = 0x3007
private val FULLWIDTH_FORMS = 0xFF00..0xFF60
private const val FULLWIDTH_HASH = 0xFF03
private const val FULLWIDTH_AT = 0xFF20
