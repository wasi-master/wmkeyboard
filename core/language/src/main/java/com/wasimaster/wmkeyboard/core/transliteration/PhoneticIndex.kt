package com.wasimaster.wmkeyboard.core.transliteration

/**
 * Reverse-phonetic lookup from a romanized spelling to the dictionary words it
 * could stand for, for a layout whose keys are Latin and whose text is not.
 *
 * Romanized spelling is loose in every language that has one, so an index
 * folds both sides — what was typed, and each dictionary word — to a lenient
 * key where the confusable sounds collapse, and words sharing a key are
 * siblings. How the fold works is the language's own business
 * ([BengaliPhoneticIndex], [HindiPhoneticIndex]); what the suggestion engine
 * needs from it is only this.
 */
interface PhoneticIndex {

    /**
     * Every word of the list in [String.compareTo] order, for a search that
     * walks it as a tree of shared prefixes (desktop Avro's regular-expression
     * search, see `AvroDesktop`). Null where the index keeps no such order.
     */
    val sortedWords: SortedWords? get() = null

    /** Dictionary words phonetically matching the romanized [input], best first. */
    fun lookup(input: String): List<String>

    /**
     * [lookup], widened to the readings a looser search would also allow: what
     * desktop Avro's regular expression finds and the fold alone does not. For
     * the candidate list, which is meant to be long; the strip keeps [lookup].
     * The default is [lookup] itself.
     */
    fun lookupLoose(input: String): List<String> = lookup(input)

    /**
     * The words [input] reaches when it is read as spelled the other ways
     * people romanize the language, best first: for when [lookup] finds
     * nothing at all. Empty by default.
     */
    fun lookupSpelledOtherwise(input: String): List<String> = emptyList()

    /**
     * The key [lookup] files a native-script [word] under, so a word no list
     * holds (one the user taught) can be met by the same typing a listed
     * sibling is. Null where the index cannot say; [inputKey] is then null too.
     */
    fun wordKey(word: String): String? = null

    /** The key [lookup] reads the romanized [input] under; see [wordKey]. */
    fun inputKey(input: String): String? = null

    /** Dictionary frequency of a native-script [word], 0 when unknown. */
    fun frequencyOf(word: String): Int

    /**
     * [word]'s frequency as [lookup] weighed it for [input]: less for what
     * the typing argues against (Bengali's typed h, a final o), never more.
     */
    fun weightOf(input: String, word: String): Double = frequencyOf(word).toDouble()

    /**
     * The list's native-script words that begin with [prefix], commonest
     * first, at most [limit] of them: what a layout whose keys already spell
     * the word (Khipro) asks to finish it, and what a phonetic strip offers
     * for a word typed partway. Read off [sortedWords], so an index that keeps
     * none answers nothing; asked for this alone, a table never works out its
     * whole word list ([SortedWords.startingWith]).
     */
    fun completions(prefix: String, limit: Int): List<String> = sortedWords?.startingWith(prefix, limit).orEmpty()

    /**
     * How good [lookup]'s best answer for [input] is: that word's frequency,
     * divided by whatever the fold's discarded detail disagreed with. 0 when
     * nothing matches. A caller weighing "is this romanization a word of the
     * language at all" wants this rather than [frequencyOf] the head, because a
     * sibling reached only by ignoring what was typed is weak evidence however
     * common it is.
     */
    fun matchStrength(input: String): Int = lookup(input).firstOrNull()?.let(::frequencyOf) ?: 0

    /** The largest frequency in the list, the scale [frequencyOf] is read against. 0 when empty. */
    val maxFrequency: Int get() = 0

    /** Whether there is no word behind this index at all — no list installed. */
    val isEmpty: Boolean

    companion object {
        /**
         * The words of [words] with [prefix], commonest [limit] first and
         * equally common ones in word order. The words are in word order, so
         * those with [prefix] are one contiguous run: binary-search both its
         * ends, then keep the commonest [limit] while walking it. A short
         * prefix over a big downloaded list is a run of up to hundreds of
         * thousands (Arabic's ال), so the walk reads each word's rank and
         * never its letters, and allocates nothing.
         *
         * With [keep], only the words it accepts. It is asked last, about a
         * word that would go in: a few dozen of a long run, not all of it.
         */
        fun completionsIn(
            words: SortedWords,
            prefix: String,
            limit: Int,
            keep: ((String) -> Boolean)? = null,
        ): List<String> {
            if (prefix.isEmpty() || limit <= 0) return emptyList()
            val from = firstFrom(0, words.size) { compareWord(words, it, prefix) >= 0 }
            val until = firstFrom(from, words.size) { !startsWith(words, it, prefix) }
            // The commonest so far, best first. Most words of a long run beat none of them.
            val best = IntArray(minOf(limit, until - from))
            val ranks = LongArray(best.size)
            var kept = 0
            for (i in from until until) {
                val rank = words.rank(i)
                if (kept == best.size && rank >= ranks[kept - 1]) continue
                if (keep != null && !keep(words.word(i))) continue
                var p = if (kept < best.size) kept++ else kept - 1
                while (p > 0 && ranks[p - 1] > rank) {
                    ranks[p] = ranks[p - 1]
                    best[p] = best[p - 1]
                    p--
                }
                ranks[p] = rank
                best[p] = i
            }
            return List(kept) { words.word(best[it]) }
        }

        /** The first index in [from]..<[size] where [past] holds, as it then does for every later one; [size] if none. */
        private inline fun firstFrom(from: Int, size: Int, past: (Int) -> Boolean): Int {
            var low = from
            var high = size
            while (low < high) {
                val mid = (low + high) ushr 1
                if (past(mid)) high = mid else low = mid + 1
            }
            return low
        }

        /** Word [i] of [words] against [word], in [String.compareTo] order. */
        private fun compareWord(words: SortedWords, i: Int, word: String): Int {
            val length = words.length(i)
            for (k in 0 until minOf(length, word.length)) {
                val diff = words.charAt(i, k) - word[k]
                if (diff != 0) return diff
            }
            return length - word.length
        }

        /** Whether word [i] of [words] begins with [prefix]. */
        private fun startsWith(words: SortedWords, i: Int, prefix: String): Boolean {
            if (words.length(i) < prefix.length) return false
            for (k in prefix.indices) if (words.charAt(i, k) != prefix[k]) return false
            return true
        }

        /** No dictionary: every lookup misses, and the rules stand alone. */
        val EMPTY: PhoneticIndex = object : PhoneticIndex {
            override fun lookup(input: String): List<String> = emptyList()
            override fun frequencyOf(word: String): Int = 0
            override val isEmpty: Boolean get() = true
        }
    }
}
