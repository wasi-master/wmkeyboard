package com.wasimaster.wmkeyboard.core.prediction

/**
 * The word pairs of a run of settled words, walked one word at a time
 * (#1729).
 *
 * Each word learns the pair, the triple and the skip-pairs that end on it,
 * the same set typing has always taught. What the walk adds is context it
 * does not own: [seed] puts words in front of the run that settled earlier
 * ([LearningBuffer.Entry.leads]), and [follow] carries it on into words after
 * it that already settled ([LearningBuffer.Entry.follows]). Those words were
 * counted when they settled, and so were the pairs among themselves, so a pair
 * is only learned here when at least one of its words is the run's own.
 */
class GramRun(private val sink: Sink) {

    /** Where the pairs go: the personal lexicon's n-gram stores. */
    interface Sink {
        fun bigram(first: String, second: String)

        fun trigram(first: String, second: String, third: String)

        /** [first], one word, then [third]. */
        fun skip1(first: String, third: String)

        /** [first], two words, then [fourth]. */
        fun skip2(first: String, fourth: String)
    }

    private val words = ArrayList<String>(DEPTH + 1)
    private val own = ArrayList<Boolean>(DEPTH + 1)

    /** The text breaks here: nothing before it pairs with what comes next. */
    fun reset() {
        words.clear()
        own.clear()
    }

    /** [before], oldest first, stands in front of the next word, in place of whatever did. */
    fun seed(before: List<String>) {
        reset()
        for (word in before.takeLast(DEPTH)) push(word, isOwn = false)
    }

    /** The run's own next word. */
    fun add(word: String) = step(word, isOwn = true)

    /** Words that stand next in the text and settled already, in order. */
    fun follow(after: List<String>) {
        for (word in after) step(word, isOwn = false)
    }

    private fun step(word: String, isOwn: Boolean) {
        val n = words.size
        // Whether the stretch from [from] to this word holds a word of the
        // run's own, skipped middle words included.
        fun mine(from: Int): Boolean = isOwn || (from until n).any { own[it] }
        if (n >= 1 && mine(n - 1)) sink.bigram(words[n - 1], word)
        if (n >= 2 && mine(n - 2)) {
            sink.trigram(words[n - 2], words[n - 1], word)
            sink.skip1(words[n - 2], word)
        }
        if (n >= DEPTH && mine(n - DEPTH)) sink.skip2(words[n - DEPTH], word)
        push(word, isOwn)
    }

    private fun push(word: String, isOwn: Boolean) {
        words.add(word)
        own.add(isOwn)
        if (words.size > DEPTH) {
            words.removeAt(0)
            own.removeAt(0)
        }
    }

    private companion object {
        /** Words a pair reaches back: the skip-pair's three. */
        const val DEPTH = 3
    }
}
