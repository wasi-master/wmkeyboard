package com.wasimaster.wmkeyboard.core.prediction

/**
 * A strip for a hyphenated word, read a part at a time (#413): while
 * `auto-pau` is typed, the made-up compounds among the suggestions show only
 * the part being typed, and every one of them keeps the parts in front of it
 * exactly as they were typed.
 *
 * The suggestions stay whole words. Only what a chip shows is shorter, so a
 * tap, a space, the word card and learning all still mean the whole word.
 *
 * Compared by identity: a strip is the list it was made for and no other.
 */
class CompoundParts(
    /** The suggestions, whole, in their order. */
    val words: List<String>,
    /** The part shown for each word that is not shown whole: the end of that word. */
    val labels: Map<String, String>,
)
