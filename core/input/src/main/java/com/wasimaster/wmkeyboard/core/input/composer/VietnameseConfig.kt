package com.wasimaster.wmkeyboard.core.input.composer

/**
 * What a Telex `w` types when there is no letter for it to mark (#1593).
 *
 * [HORN] is Telex as it is written: `w` is ư and `tw` is tư, except where the
 * letters behind a leading `w` can only be English. [LETTER_AT_START] keeps
 * the `w` that opens a word, and with it the rest of that word's keys; [LETTER]
 * does the same and keeps a `w` with nothing to mark anywhere else too. ư is
 * then `uw`, which works in all three.
 */
enum class VietnameseBareW { HORN, LETTER_AT_START, LETTER }

/**
 * Vietnamese options the composer reads at call time, so the composer itself
 * stays a parameter-less singleton — the arrangement [CjkConfig] has for
 * Pinyin, pushed from the same settings block in the service.
 */
object VietnameseConfig {

    /**
     * Whether a tone key may tone only a syllable Vietnamese actually spells.
     *
     * Off — the default — Telex marks whatever the vowel run allows, so `fas`
     * becomes `fá`. That is free tone marking, and it is what makes a Telex
     * keyboard usable for a word the rules have no opinion about. On, the tone
     * key falls through to the letter it is drawn as and `fas` stays `fas`:
     * `f` is not an onset, so there was never a word there to tone.
     *
     * It is off by default because it changes what the keys do, and a Telex
     * typist who has learned the loose behaviour would be surprised by it. The
     * strict reading is the one that has to be asked for.
     */
    @Volatile
    var strictTones: Boolean = false

    /** What a Telex `w` with nothing to mark types. */
    @Volatile
    var bareW: VietnameseBareW = VietnameseBareW.HORN

    /**
     * Whether an open oa, oe or uy takes its tone on the first vowel (hòa,
     * khỏe, thúy) instead of the second (hoà, khoẻ, thuý). See
     * [com.wasimaster.wmkeyboard.core.text.VietnameseTones].
     */
    @Volatile
    var oldToneStyle: Boolean = false

    /**
     * The style ([oldToneStyle]'s values) of the word the user went back
     * into, for as long as that word is the buffer, or null for a word being
     * typed. Going back to a word written the other way must not rewrite it,
     * so it keeps its own style until it ends.
     */
    @Volatile
    var resumedToneStyle: Boolean? = null

    /** The style the word in hand is written in. */
    internal val writesOldTones: Boolean get() = resumedToneStyle ?: oldToneStyle
}
