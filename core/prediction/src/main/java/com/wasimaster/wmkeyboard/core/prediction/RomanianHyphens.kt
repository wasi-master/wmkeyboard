package com.wasimaster.wmkeyboard.core.prediction

/**
 * Romanian writes a short pronoun or auxiliary onto its neighbour with a
 * hyphen where French has an apostrophe: *m-am*, *l-am*, *să-mi*, *dă-i*,
 * *într-o*. The hyphen is left out as readily, and no key of the letters layer
 * draws it, so a swipe over `mam` can only mean the spelling with one (#1990).
 *
 * The lists answer it: the Romanian one holds `m-am` 287,116 times and `mam`
 * 544, `n-am` 264,703 and `nam` 756. The hyphenated spelling at least
 * [SHADOW_RATIO] times as common as the fused one is the one that was meant.
 * That is measured with the accents put back on both sides, so `sai` counts as
 * *săi* and stays, though *să-i* is commoner.
 */
internal object RomanianHyphens {
    const val LANGUAGE = "ro"

    /** Times the hyphenated spelling has to outnumber the fused one before it is written unasked. */
    const val SHADOW_RATIO = 50.0

    /** How common a hyphenated spelling has to be when no list holds the fused one. */
    const val COMMON_RANK = 40_000

    /** Shortest fused spelling read as two words: `mam`, `lam`, `iam`. */
    const val MIN_LENGTH = 3

    /** Longest one: *învârtește-te* and its like fit. */
    const val MAX_LENGTH = 16

    /**
     * Fused spellings that are words, however much rarer than the hyphenated
     * one: kin, null, pan flute, snow, godfather, nostril, a thousand, meow,
     * wide, of the wave, intro. The strip offers the hyphen, the space bar
     * leaves them. Swept from the list's every pair past the ratio.
     */
    private val WORDS_TOO = setOf(
        "neam", "nul", "nai", "nea", "naș", "nare", "mia", "miau", "lați", "undei", "intro",
        "sar", "numi", "săi", "sai", "var", "mar", "cam", "laș", "dai", "iad", "cerei",
    )

    fun isWordToo(lower: String): Boolean = lower in WORDS_TOO
}
