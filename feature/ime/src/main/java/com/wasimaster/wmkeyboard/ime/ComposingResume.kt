package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.input.composer.Composer
import com.wasimaster.wmkeyboard.core.prediction.WordContext
import com.wasimaster.wmkeyboard.core.prediction.WordSegments

/**
 * The input-method half of the gate on re-arming the word a caret landed on as
 * the composing region, pulled out of `WMKeyboardService` so it can be checked
 * without an `InputConnection`. The service still owns the other half — what
 * else is on screen, which field this is, whether a panel or a dictation is
 * mid-commit.
 */

/**
 * Whether the language and layout now on screen can have a completed word
 * re-armed as the composing region at all.
 *
 * Two things have to hold. The buffer has to be able to say something: a
 * language with no bundled list, no imported one and nothing learned yet has no
 * completion or correction to offer, so the underline would only be in the way
 * ([hasWordSources] is `SuggestionEngine.hasWordSources`). And the buffer has to
 * *be* the text in the field, because that is the one thing a resume assumes —
 * it reads a word out of the editor and hands it to the composing machinery as
 * if it had been typed there.
 *
 * A transliterator's buffer is its input spelling, not its output. Avro's is the
 * roman source of Bengali text that cannot be reversed back into it, and
 * Hangul's is jamo, and a conversion IME's is a reading with a whole choice of
 * outputs behind it. Handing any of them Bengali or Hangul or Hanzi read back
 * out of the field would compose gibberish over the user's own words. Every
 * conversion composer sets [Composer.isTransliterating] too, so the one term
 * covers both.
 *
 * That is what [Composer.resumesComposedText] asks, and Vietnamese Telex and VNI
 * are the transliterators that answer yes: their output is a pure function of
 * their keystrokes, so the word read out of the field can be spelled back into
 * the keys that would compose it ([Composer.resumeBuffer]) and edited on. The
 * resume itself declines per word when that spelling does not survive the round
 * trip, so this stays the cheap gate it was — one field read is still only paid
 * for a layout that may use it.
 *
 * Everything that types its own script qualifies — Latin, Cyrillic, Greek,
 * Arabic, Hebrew, and the cluster-shaping layouts (Probhat, Jatiya, the fixed
 * Devanagari/Tamil/… ones). Bengali typed on Probhat is Bengali in the field and
 * Bengali in the buffer, which is the whole test; the shaping is a keypress
 * transform on the way in, not a different alphabet. A cluster-shaping layout
 * still commits every ordinary keystroke straight to the field — it composes
 * only while a resume has put a word in the buffer, which is what
 * `processTypedText`'s `composingMode` says — so this widens what a caret
 * landing on a word can do without changing what typing does.
 *
 * Deliberately not a language check. This was `language.isEnglish` for one
 * release, inherited from a glide flag that happened to be set on English and
 * nothing else; French, Russian and every language with a downloaded word list
 * complete from the same sources English does.
 */
internal fun composingResumable(composer: Composer, hasWordSources: Boolean): Boolean =
    hasWordSources && composer.resumesComposedText

/**
 * The word a language switch mid-word may hand to a transliterating layout as
 * its roman buffer (#522), or null when [word] is not one it could have typed.
 *
 * Roman letters only. A buffer with a digit, an apostrophe or a hyphen in it is
 * not a spelling any of the phonetic schemes takes, and a word read back out of
 * the field could hold anything; letting one through would compose the
 * transliterator's reading of characters it has no rule for.
 *
 * Lowercased, because the case says nothing about what the user meant. Avro and
 * Hindi phonetic both spell the retroflexes and aspirates with capitals — `T`
 * is ট — so carrying "Tu" as typed would transliterate a capital the keyboard
 * armed itself at a sentence start, or one the user pressed for an English
 * word, into a different consonant. Neither script has case of its own, so
 * nothing is lost by dropping it.
 */
internal fun carriedRomanWord(word: String): String? {
    if (word.isEmpty() || word.length > CARRIED_WORD_MAX) return null
    if (!word.all { it in 'a'..'z' || it in 'A'..'Z' }) return null
    return word.lowercase()
}

/**
 * How much of the text behind the caret is read to find the word it sits at
 * or in. A run of word characters that fills all of it ([outrunsRead]) is
 * longer than any word: a token, a code, a key held down.
 */
internal const val RESUME_LOOKBEHIND = 64

/**
 * Whether [run], read off the end of [before], may go on past the start of
 * what was read: [before] came back as long as the [asked] read and [run]
 * covers the whole of it. Such a run is a slice of something longer, not a
 * word. Armed as the composing region, a slice of `sbsbsbsb…` held down with
 * Backspace was rewritten whole on every repeat, and a web editor that let go
 * of the region in between got the slice typed in again, so deleted text came
 * back.
 */
internal fun outrunsRead(run: CharSequence, before: CharSequence, asked: Int = RESUME_LOOKBEHIND): Boolean =
    before.length >= asked && run.length >= before.length

/**
 * How long a word may be and still carry across a language switch. A run of
 * letters longer than this behind the caret is not a word someone is in the
 * middle of typing — it is a URL, a token, or an editor that handed back more
 * than was asked for — and transliterating it would rewrite text the user never
 * meant to convert.
 */
internal const val CARRIED_WORD_MAX = 32

/**
 * Whether [c] is part of the word the composing buffer holds.
 *
 * `Char.isLetter()` answers this only for the scripts that spell a word out of
 * letters alone. বাংলা ends in U+09BE VOWEL SIGN AA and হয়েছে in U+09C7 VOWEL
 * SIGN E — both combining marks — so a letters-only test says the caret sitting
 * after either of them is not at a word end at all, and on the words it does
 * accept it hands back only the tail past the last mark. Devanagari matras,
 * Tamil and Thai vowel signs, Arabic harakat and Hebrew niqqud spell words the
 * same way. Same rule the prediction stores already use for the same reason
 * ([WordContext.isWordChar]), plus the apostrophe that lives inside a word —
 * every character that spells one, not the ASCII one alone, since the field
 * is read back from whatever put text in it ([WordContext.isApostrophe]).
 *
 * Digits are deliberately absent. They can *enter* a buffer as a number-row slip
 * ("as3" → "ase"), but a word span read back out of the field must not swallow
 * the "2" of "level 2".
 */
internal fun isComposingWordChar(c: Char): Boolean =
    WordContext.isWordChar(c) || WordContext.isApostrophe(c)

/**
 * Whether the character *after* the caret continues the word behind it — the
 * test that keeps a resume off a word the caret is sitting in the middle of.
 *
 * Letters and digits, as before, and now combining marks: a caret between the
 * ল and the া of বাংলা has a word char on both sides of it, and resuming বাংল
 * there would arm a region over four fifths of a word and leave its vowel sign
 * stranded outside. The apostrophe is not here on its own: a quote or a
 * possessive's trailing mark ahead of the caret does not make it mid-word. One
 * with a letter after it does, see [wordContinuesAhead].
 */
internal fun continuesWordAhead(c: Char): Boolean = c.isDigit() || WordContext.isWordChar(c)

/**
 * [continuesWordAhead] for the text [after] the caret, which also counts an
 * apostrophe with a letter behind it: "don|'t" and "can|’t" are a caret inside
 * one word. Resumed as "don", that word was the composing region, and a pick
 * off the strip went in over "don" and in front of the "'t" still standing
 * there, so "don't" came out "don't't".
 */
internal fun wordContinuesAhead(after: CharSequence): Boolean =
    after.isNotEmpty() && (
        continuesWordAhead(after[0]) ||
            (WordContext.isApostrophe(after[0]) && after.length > 1 && WordContext.isWordChar(after[1]))
        )

/**
 * A Han character or a kana: text a conversion wrote. It is no part of a word
 * spelled in letters, though Japanese and Chinese put no space between the two
 * (#1991: 山田Super太郎).
 */
private fun isConvertedChar(c: Char): Boolean =
    Character.isIdeographic(c.code) || c == '\u3005' || c in '\u3041'..'\u30FF' ||
        c in '\u31F0'..'\u31FF' || c in '\uFF66'..'\uFF9F'

/**
 * The word a caret sitting between [before] and [after] may re-arm as the
 * composing region, or null when there is none to take.
 *
 * A caret is at a word's end when a word character lies behind it and nothing
 * that continues a word lies ahead — the end of the text, or a separator, but
 * not the middle of a token. The word is then everything behind the caret that
 * belongs to it, which for বাংলা is all five characters and not the ল the last
 * kar hangs off.
 *
 * Converted text ends a word on either side ([isConvertedChar]). A board that
 * converts never resumes, so the caret after 山田 is on a board of letters:
 * taken up there, 山田 became the front half of the English word typed next.
 */
internal fun resumableWordAt(before: CharSequence?, after: CharSequence?, slipDigits: Boolean = false): String? {
    if (before.isNullOrEmpty() || !isComposingWordChar(before.last()) || isConvertedChar(before.last())) return null
    if (!after.isNullOrEmpty() && !isConvertedChar(after[0]) && wordContinuesAhead(after)) return null
    var start = before.length
    while (start > 0) {
        val c = before[start - 1]
        start = when {
            isConvertedChar(c) -> break
            isComposingWordChar(c) -> start - 1
            // A hyphen with a word character on both sides is inside the word,
            // the same as the buffer holds it ([joinsComposingWord]): the caret
            // after "well-paid" resumes all of it, and the strip completes and
            // corrects the compound rather than its last half.
            c == COMPOUND_HYPHEN && start >= 2 && isComposingWordChar(before[start - 2]) -> start - 1
            // A digit between letters, read as a number-row slip: see [slipSpan].
            slipDigits && c.isDigit() -> start - 1
            else -> break
        }
    }
    var run = before.subSequence(start, before.length).toString()
    if (slipDigits) run = slipSpan(run, "").first
    if (run.isEmpty()) return null
    // Thai, Lao, Khmer and Burmese put no space between words, so the run is
    // a phrase or a sentence: resumed whole, the strip showed the sentence
    // and the next key typed onto it. Only the word the caret ends is taken.
    if (!WordSegments.hasSegmentedScript(run)) return run
    return run.substring(segmentStart(run, run.length, strict = true)).ifEmpty { null }
}

/**
 * Where the word holding offset [caret] of [run] starts, by [WordSegments]:
 * the last word start before it ([strict]), or at or before it. 0 when the
 * segmenter finds none.
 */
private fun segmentStart(run: String, caret: Int, strict: Boolean): Int {
    val at = WordSegments.ranges(run)
    var start = 0
    for (i in at.indices step 2) {
        val s = at[i]
        if (s < caret || (!strict && s == caret)) start = s else break
    }
    return start
}

/**
 * The word a caret is on, as [head] (up to the caret) and [tail] (from it),
 * with the digits it may hold as number-row slips:
 * typed, `hel9o` composes as one word and autocorrect reads the `9` as the
 * `o` under it, but read back out of the field the digit used to split it,
 * so a caret put on it later offered words for `hel` or for `o` alone.
 *
 * Only digits with letters on both sides count, and no more than
 * [MAX_SLIP_DIGITS] of them, the most the engine ever reads as slips: `level 2`,
 * `4th`, `mp3` and `10am` keep their digits out of the word, the same as when
 * the caret lands on them with slip fixing off. A digit that would sit at the
 * caret's edge of the word is not dropped but ends the answer (an empty pair),
 * since the caller places the word by where the caret is.
 */
internal fun slipSpan(head: String, tail: String): Pair<String, String> {
    val letters = head.takeLastWhile(::isComposingWordChar) to tail.takeWhile(::isComposingWordChar)
    var h = head.dropWhile { it.isDigit() }
    var t = tail.dropLastWhile { it.isDigit() }
    if (h.isEmpty() && t.firstOrNull()?.isDigit() == true) t = ""
    if (t.isEmpty() && h.lastOrNull()?.isDigit() == true) h = ""
    if ((h + t).count { it.isDigit() } > MAX_SLIP_DIGITS) return letters
    return h to t
}

/** Digits a word read back out of the field may hold as slips; the engine's `EAGER_DIGIT_SLIPS`. */
internal const val MAX_SLIP_DIGITS = 2

/** The hyphen a compound is spelled with: `well-paid`, `что-то`, `e-mail`. */
internal const val COMPOUND_HYPHEN = '-'

/**
 * Whether a typed [c] extends the word being composed, [buffer], rather than
 * ending it — a hyphen straight after a letter, the way AOSP's keyboard treats
 * it as a word connector.
 *
 * Without it the hyphen committed the word in front of it and the part after
 * it composed on its own, so "well-pai" completed to "paid" and never to
 * "well-paid", and "что-" could not go on to "что-то". A second hyphen in a row
 * is a dash being typed, not a compound, and ends the word as before.
 */
internal fun joinsComposingWord(c: Char, buffer: CharSequence): Boolean =
    c == COMPOUND_HYPHEN && buffer.isNotEmpty() && isComposingWordChar(buffer[buffer.length - 1])

/**
 * Whether a typed [c] is one of [extra], the in-word characters the active
 * Keyboard Mode adds (`AutoTextSettings.wordChars`, competitor gap list item
 * 34): `%` and `_` keep Tasker's `%output_var` one composing word rather than
 * three pieces the app's input filter rejects. Anywhere in the word, first
 * character included, since a Tasker variable starts with its `%`.
 */
internal fun joinsAsModeWordChar(c: Char, extra: String): Boolean = extra.isNotEmpty() && c in extra

/**
 * Whether [word] holds one of the mode's [extra] in-word characters. Such a
 * word is a name the app defines, not a word of the language: nothing to
 * complete, correct or learn, so it goes in exactly as typed.
 */
internal fun holdsModeWordChar(word: CharSequence, extra: String): Boolean =
    extra.isNotEmpty() && word.any { it in extra }

/**
 * The word a caret sitting between [before] and [after] is *inside*, split at
 * the caret into `(head, tail)`, or null when there is no such word.
 *
 * The companion to [resumableWordAt] and deliberately disjoint from it: that
 * one answers for a caret parked at a word's end, which can be re-armed as the
 * composing region and typed on; this one answers for a caret that landed in
 * the middle of a word — or immediately in front of one, where [head] is empty
 * — which cannot. A composing region under a caret that sits inside it is
 * rewritten end-first by the next `setComposingText`, dropping the letter at
 * the word's end instead of at the caret, so the caller keeps this read-only:
 * the strip answers about the word, a tap splices the replacement over it, and
 * typing takes the ordinary path.
 *
 * [tail] stops at the first character that is not part of a word, so
 * "lev|el 2" gives ("lev", "el") and not the digit behind it. The apostrophe is
 * a word character on both sides here, so "don|'t" answers ("don", "'t"), and
 * a pick replaces the whole of "don't". The caller asks [resumableWordAt]
 * first, which turns that caret down for the same reason; this is also the
 * fallback for an editor that refuses the composing region.
 */
internal fun caretWordAt(
    before: CharSequence?,
    after: CharSequence?,
    slipDigits: Boolean = false,
): Pair<String, String>? {
    if (after.isNullOrEmpty()) return null
    val inWord: (Char) -> Boolean = {
        !isConvertedChar(it) && (isComposingWordChar(it) || (slipDigits && it.isDigit()))
    }
    val (head, tail) = slipSpan(
        before?.toString()?.takeLastWhile(inWord).orEmpty(),
        after.toString().takeWhile(inWord),
    )
    if (tail.isEmpty()) return null
    val run = head + tail
    if (!WordSegments.hasSegmentedScript(run)) return head to tail
    // In a script without spaces the run is several words: the one the caret
    // is in, from where it starts to where the next one does.
    val at = WordSegments.ranges(run)
    val from = segmentStart(run, head.length, strict = false)
    var to = run.length
    for (i in at.indices step 2) {
        if (at[i] > head.length) {
            to = at[i]
            break
        }
    }
    if (to <= head.length) return null
    return run.substring(from, head.length) to run.substring(head.length, to)
}
