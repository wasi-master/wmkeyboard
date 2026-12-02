package com.wasimaster.wmkeyboard.core.prediction

/**
 * German endings that make one word out of another, left off before a space
 * and joined back on (#679): `Frei heit` is *Freiheit*, `Zeit ung`
 * *Zeitung*, `freund lich` *freundlich*.
 *
 * German writes these straight onto the word, so the only spellings tried
 * are the two halves as they stand and, before a vowel, the word without the
 * `e` it ends in (*Bote*, *Botin*). Which ending a word takes is not a rule
 * anyone can spell out, so the word list answers it: the joined word has to
 * be one it holds, often enough beside the stem to be more than a stray count.
 *
 * Left out are the endings German also writes as words: `bar` (*die Bar*),
 * `los`, `haft`, `voll`, `reich`, `arm`, `frei`, `weise`, `in`, `innen`,
 * `ist` and the like, and the inflections (`en`, `er`, `es`, `e`), which are
 * a grammar question and mostly words of their own too.
 */
internal object GermanEndings {

    /** Shortest stem worth joining onto. */
    private const val MIN_STEM = 3

    /** As in [Inflections]: how far apart stem and word may be in use. */
    private const val LISTED_RATIO = 50L
    private const val FORM_RATIO = 1000L

    val ENDINGS: Set<String> = hashSetOf(
        "ung", "ungen", "heit", "heiten", "keit", "keiten", "schaft", "schaften",
        "lich", "liche", "lichen", "licher", "liches", "lichem",
        "isch", "ische", "ischen", "ischer", "isches", "ischem",
        "ig", "ige", "igen", "iger", "iges", "igem",
        "chen", "nis", "nisse", "tum", "sam", "ität", "ismus", "isten",
    )

    /**
     * [stem] with [ending] on it, or null when the list does not hold that
     * word as [stem]'s. [stem] and [ending] are in lower case, as the lists
     * key their words; [count] is one list's own counts, 0 for a word it does
     * not hold.
     */
    fun withEnding(stem: String, ending: String, count: (String) -> Int): String? {
        if (ending !in ENDINGS || stem.length < MIN_STEM || !stem.all { it.isLetter() }) return null
        val forms = LinkedHashSet<String>(2)
        forms += stem + ending
        if (stem.last() == 'e' && ending[0] in VOWELS) forms += stem.dropLast(1) + ending
        return forms.filter { isOwnForm(stem, it, ending, count) }.maxByOrNull(count)
    }

    private fun isOwnForm(stem: String, form: String, ending: String, count: (String) -> Int): Boolean {
        val uses = count(form).toLong()
        return uses > 0 && count(ending) <= uses &&
            count(stem) * LISTED_RATIO >= uses && uses * FORM_RATIO >= count(stem)
    }

    private const val VOWELS = "aeiouäöü"
}
