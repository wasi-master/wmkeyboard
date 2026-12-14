package com.wasimaster.wmkeyboard.core.prediction

/**
 * Tells a long word no list holds from several words typed without their
 * spaces, when the whole reading has put spaces into it.
 *
 * Spanish, French, Italian and Portuguese build long words by ending
 * (*desproporcionalmente*, *incontestabilissimo*), and a list never has them
 * all. Read as listed words only, such a word comes out as the two or three
 * short ones it happens to contain, whatever they mean together. A run of
 * letters that long is far oftener one word than three, so a space needs a
 * reason: the two words beside it are a pair that has been seen, or a tap low
 * on its key was aimed at the space bar.
 */
internal object BrokenWords {

    /** Languages whose long words are mostly one word with endings on it. */
    val LANGUAGES = setOf("es", "fr", "it", "pt")

    /** Shorter than this the reading's own margin decides, as it was measured: `apartir` is *a partir*. */
    const val MIN_LENGTH = 10

    /**
     * Whether [reading] breaks [typed] up at a place with nothing to vouch
     * for it. [knownPair] says whether two words have been seen together, and
     * [barTap] whether the letter at a place in [typed] was typed low enough
     * on its key to have been meant for the space bar.
     */
    fun isBroken(
        typed: String,
        reading: String,
        knownPair: (String, String) -> Boolean,
        barTap: (Int) -> Boolean,
    ): Boolean {
        if (typed.length < MIN_LENGTH) return false
        val words = reading.split(' ').filter { it.isNotEmpty() }
        var letters = 0
        for (i in 0 until words.size - 1) {
            letters += words[i].length
            if (knownPair(words[i], words[i + 1])) continue
            // Where the space's letter can be: after [letters] letters, one
            // further for each earlier space that stood on a letter of its
            // own, and one either way for a letter dropped or doubled.
            val places = (letters - 1)..(letters + i + 1)
            if (places.none { it in typed.indices && barTap(it) }) return true
        }
        return false
    }
}
