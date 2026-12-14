package com.wasimaster.wmkeyboard.core.input

import java.text.Normalizer

/**
 * Dead-key accents: press an accent, then a letter, and the two fuse into
 * one precomposed character (´ then e → é).
 *
 * A key is a dead key purely by what it emits — a Unicode combining mark
 * (U+0300–U+036F). That means a mark behaves identically whether it sits on
 * the symbols layout or inside a long-press popup, with no separate key
 * action to keep in sync. The spacing accents (´ ^ ~ ¨) stay ordinary
 * characters: people type those literally, and stealing them would break
 * writing `a^2` or a shell backtick.
 *
 * Combining happens through NFC normalization rather than a hand-written
 * table, so every precomposed pair Unicode defines is reachable: the Latin
 * accents, but also ǹ, ẍ, ṽ and the rest of the long tail. A letter Unicode
 * has no single character for (ю́ with a stress mark, an IPA ɛ́) keeps the mark
 * after it, which fonts draw as one letter. Anything that is not a letter gets
 * the spacing accent in front of it.
 *
 * A physical keyboard's dead keys arm the same way (#1829). Android reports
 * those as a spacing accent with a flag on it, which [fromKeyCharacterMap]
 * turns into the mark armed here.
 */
object DeadKeys {

    private const val COMBINING_FIRST = '\u0300'
    private const val COMBINING_LAST = '\u036F'

    /** The circle a mark is drawn on when it has no letter; see [marksForLetterBefore]. */
    private const val DOTTED_CIRCLE = '\u25CC'

    /**
     * Spacing forms of the common accents, used when a mark is typed on its
     * own — a bare combining mark would otherwise attach itself to whatever
     * character happens to precede it in the field.
     */
    private val SPACING = mapOf(
        '\u0300' to "`",   // grave
        '\u0301' to "´", // acute
        '\u0302' to "^",   // circumflex
        '\u0303' to "~",   // tilde
        '\u0304' to "¯", // macron
        '\u0306' to "˘", // breve
        '\u0307' to "˙", // dot above
        '\u0308' to "¨", // diaeresis
        '\u030A' to "˚", // ring above
        '\u030B' to "˝", // double acute
        '\u030C' to "ˇ", // caron
        '\u0327' to "¸", // cedilla
        '\u0328' to "˛", // ogonek
        '\u0335' to "-", // stroke
    )

    /**
     * The letters with a stroke through them. Unicode does not build them out
     * of a letter and a mark, so normalization never gives one back; this is
     * the table Android keeps for the same dead key.
     */
    private val STROKED = mapOf(
        'D' to "Đ", 'G' to "Ǥ", 'H' to "Ħ", 'I' to "Ɨ", 'L' to "Ł", 'O' to "Ø", 'T' to "Ŧ",
        'd' to "đ", 'g' to "ǥ", 'h' to "ħ", 'i' to "ɨ", 'l' to "ł", 'o' to "ø", 't' to "ŧ",
    )

    /**
     * Android's `KeyCharacterMap` accents, by the spacing character it reports
     * each one as. The apostrophe and the quotation mark of the US
     * International layout are missing on purpose, see [fromKeyCharacterMap].
     */
    private val KEY_CHARACTER_MAP_ACCENTS = mapOf(
        '`' to '\u0300', '\u02CB' to '\u0300',
        '\u00B4' to '\u0301',
        '^' to '\u0302', '\u02C6' to '\u0302',
        '~' to '\u0303', '\u02DC' to '\u0303',
        '\u00AF' to '\u0304',
        '\u02D8' to '\u0306',
        '\u02D9' to '\u0307',
        '\u00A8' to '\u0308',
        '\u02C0' to '\u0309',
        '\u02DA' to '\u030A',
        '\u02DD' to '\u030B',
        '\u02C7' to '\u030C',
        '\u02BB' to '\u0312',
        '\u1FBD' to '\u0313',
        '\u02BD' to '\u0314',
        '\u02BC' to '\u0315',
        '.' to '\u0323',
        '\u00B8' to '\u0327',
        '\u02DB' to '\u0328',
        '\u02CC' to '\u0329',
        '\u02CD' to '\u0331',
        '-' to '\u0335',
    )

    /** The overlay behind [STROKED]. */
    private const val STROKE = '\u0335'

    /** The US International layout's dead quotes: an accent on a vowel, themselves before anything else. */
    private const val TYPEWRITER_ACUTE = '\''
    private const val TYPEWRITER_DIAERESIS = '"'

    /**
     * The mark a physical dead key arms, from the [accent] Android reports for
     * it (`unicodeChar and COMBINING_ACCENT_MASK`), or null for one this
     * keyboard has no mark for.
     *
     * The US International layout's apostrophe and quotation mark are kept as
     * they are rather than turned into an acute and a diaeresis: they compose
     * like those, but typed before a letter that takes no accent they have to
     * come out as the quote on the key, or `don't` would read `don´t`.
     */
    fun fromKeyCharacterMap(accent: Int): Char? {
        val c = accent.takeIf { it in 1..0xFFFF }?.toChar() ?: return null
        if (c in COMBINING_FIRST..COMBINING_LAST || c == TYPEWRITER_ACUTE || c == TYPEWRITER_DIAERESIS) return c
        return KEY_CHARACTER_MAP_ACCENTS[c]
    }

    /** The combining mark [accent] composes with: itself, but for the two typewriter quotes. */
    private fun composingMark(accent: Char): Char = when (accent) {
        TYPEWRITER_ACUTE -> '\u0301'
        TYPEWRITER_DIAERESIS -> '\u0308'
        else -> accent
    }

    /** True when [text] is a lone combining mark, i.e. a dead-key press. */
    fun isDeadKey(text: String): Boolean = markOf(text) != null

    /**
     * The marks of a key that types onto the letter *before* the caret: one
     * whose text is written the way marks are drawn on their own, on a dotted
     * circle (◌́). Null for any other text. An IPA or Syriac board is typed this
     * way round, the letter and then its marks, and so is a Russian stress mark.
     */
    fun marksForLetterBefore(text: String): String? {
        if (text.length < 2 || text[0] != DOTTED_CIRCLE) return null
        return text.substring(1).takeIf { marks -> marks.all(::isMark) }
    }

    /** [mark] written to land on the letter before it; see [marksForLetterBefore]. */
    fun onLetterBefore(mark: Char): String = "$DOTTED_CIRCLE$mark"

    private fun isMark(c: Char): Boolean = when (Character.getType(c).toByte()) {
        Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK, Character.ENCLOSING_MARK -> true
        else -> false
    }

    /**
     * Whether [text] is a letter with accents Unicode keeps apart from it (ю́), or,
     * with [insideWord], the accents alone: text that belongs to the word
     * being typed although it is not one letter.
     */
    fun isAccentedLetter(text: String, insideWord: Boolean): Boolean {
        val marks = if (text.firstOrNull()?.isLetter() == true) text.drop(1) else text.takeIf { insideWord } ?: return false
        return marks.isNotEmpty() && hasOnlyAccents(marks)
    }

    private fun hasOnlyAccents(text: CharSequence): Boolean = text.all { it in COMBINING_FIRST..COMBINING_LAST }

    /** Whether [word] has an accent standing apart from its letter. */
    fun hasLooseAccent(word: CharSequence): Boolean = word.any { it in COMBINING_FIRST..COMBINING_LAST }

    /** The combining mark [text] arms, or null when it is not a dead key. */
    fun markOf(text: String): Char? =
        text.singleOrNull()?.takeIf { it in COMBINING_FIRST..COMBINING_LAST }

    /**
     * What a dead key types when nothing combines with it: the spacing
     * accent where one exists, otherwise the mark on a dotted circle so it
     * stays visible rather than silently modifying the preceding character.
     */
    fun standalone(mark: Char): String = when (mark) {
        TYPEWRITER_ACUTE, TYPEWRITER_DIAERESIS -> mark.toString()
        else -> SPACING[mark] ?: "◌$mark"
    }

    /**
     * [base] with [mark] applied, or null when Unicode has no single
     * character for that pair.
     */
    fun combine(base: Char, mark: Char): String? {
        if (mark == STROKE) return STROKED[base]
        val composed = Normalizer.normalize("$base${composingMark(mark)}", Normalizer.Form.NFC)
        return composed.takeIf { it.length == 1 && it[0] != base }
    }

    /**
     * What to output when [mark] is armed and the user types [text].
     * Combines when Unicode allows, otherwise emits the standalone accent
     * ahead of the typed text so nothing is lost.
     */
    fun apply(mark: Char, text: String): String {
        val base = text.singleOrNull() ?: return standalone(mark) + text
        return combine(base, mark) ?: (standalone(mark) + text)
    }

    /**
     * What to output when the accents [marks] are armed, in the order they were
     * pressed, and the user types [text] (ˆ ´ a → ấ, ˛ ¯ o → ǭ). The letter
     * and its marks are NFC-composed, so Unicode's precomposed letter comes
     * out where one exists and the letter with its combining marks where not.
     *
     * One mark off a [physical] keyboard keeps [apply]'s fallback to the
     * spacing accent instead, as computers have it: the dead ` and ^ of a US
     * International layout are how `code` and x^y are typed there. So does the
     * stroke, which is drawn through a letter and has no loose form worth
     * reading.
     */
    fun applyAll(marks: String, text: String, physical: Boolean = false): String {
        if (marks.length == 1 && (physical || marks[0] !in COMBINING_FIRST..COMBINING_LAST || marks[0] == STROKE)) {
            return apply(marks[0], text)
        }
        val base = text.singleOrNull()
        if (base == null || !base.isLetter()) return marks.map(::standalone).joinToString("") + text
        val composing = marks.map(::composingMark).joinToString("")
        return Normalizer.normalize(base + composing, Normalizer.Form.NFC)
    }

    /** The strip chip's text for a stack of armed accents. */
    fun standaloneAll(marks: String): String = marks.map(::standalone).joinToString("")
}
