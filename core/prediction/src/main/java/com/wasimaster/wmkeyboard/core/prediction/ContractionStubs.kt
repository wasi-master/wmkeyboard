package com.wasimaster.wmkeyboard.core.prediction

/**
 * The first halves of English contractions some word lists hold as words:
 * `that'`, `you'`, `didn'` (#240).
 *
 * The Italian and French lists count film subtitles split after the
 * apostrophe, which is right for *l'* and *dell'* and cuts the English lines
 * in those films the same way: *that's* left `that'`, 848 times in Italian
 * and 712 in French, so typing `that` offered it. The full English list has
 * a few of them too.
 *
 * A closed list, not a rule about the apostrophe. A word may end in one:
 * Italian *po'*, *mo'*, *di'* and *be'*, every elided *l'* and *qu'*, English
 * *girls'* and *goin'*, and `perche'` for *perché* in lists as people type.
 * Halves that are also a word, a name or a sound of either language are left
 * out: `don'`, `can'`, `won'`, `let'`, `he'`, `we'`, `it'`, `here'`, `ain'`,
 * `shan'`, `ma'`, `i'`, `o'`.
 *
 * Public so its tests in `:app` can reach it.
 */
object ContractionStubs {

    private val STUBS: Set<String> = hashSetOf(
        "that", "there", "they", "you", "she",
        "what", "when", "where", "who", "why", "how",
        "aren", "couldn", "didn", "doesn", "hadn", "hasn", "haven", "isn",
        "mustn", "needn", "shouldn", "wasn", "weren", "wouldn",
    )

    /** The languages whose lists were read for these, and none of them is a word in any. */
    private val LANGUAGES: Set<String> = setOf("en", "fr", "it")

    /** Whether [word] is one of the halves, its apostrophe straight or curly. */
    fun isStub(word: String): Boolean {
        // The last character first: this is asked of every word a walk finds.
        val end = word.length - 1
        if (end < 2 || (word[end] != '\'' && word[end] != '’')) return false
        return word.substring(0, end).lowercase() in STUBS
    }

    /** Whether a list of [languageId], without its region, can hold them only by mistake. */
    fun coversLanguage(languageId: String): Boolean = languageId in LANGUAGES
}
