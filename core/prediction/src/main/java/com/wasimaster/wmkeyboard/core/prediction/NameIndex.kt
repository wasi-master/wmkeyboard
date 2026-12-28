package com.wasimaster.wmkeyboard.core.prediction

/**
 * An in-memory word index built from multi-word proper names, so they
 * complete like dictionary words ("was" → Wasi) and chain like bigrams
 * ("Wasi" → Mollik). Words keep their source capitalization and are counted
 * across entries, so a repeated surname — or a repeated vendor name across
 * app labels — ranks higher.
 *
 * Two things feed this: the phone's contacts ([ContactNames]) and the
 * labels of installed apps ([AppNames]). Both are lists of short
 * human-written names whose individual words people type, so they index
 * identically; only the source and the weight differ.
 *
 * Built from a one-off query; nothing is persisted.
 */
class NameIndex private constructor(
    private val words: Map<String, Word>,
    private val nextMap: Map<String, List<String>>,
    private val trie: WordSource,
    /** Spellings that show their capitals, only for a word whose one such spelling is not its display form. */
    private val capitals: Map<String, List<String>>,
    private val withCapitals: Boolean,
) {

    private data class Word(val display: String, val count: Int)

    val isEmpty: Boolean get() = words.isEmpty()

    /** True when [word] (lowercase) is part of some indexed name. */
    fun contains(word: String): Boolean = words.containsKey(word)

    /** Every indexed word, lowercase — the searchable key set. */
    val wordKeys: Set<String> get() = words.keys

    /** The source capitalization of an indexed [word] (lowercase), or null. */
    fun displayOf(word: String): String? = words[word]?.display

    /**
     * The spellings of [word] (lowercase) the names use that say where its
     * capitals go, best first, or none. Only an index built with
     * `withCapitals` has any. A spelling all in capitals ("OMAR") or all in
     * small letters ("omar") says nothing about how the name is written, so
     * neither is here, and nor is one with a digit in it.
     *
     * The commonest spelling leads. Between two that are equally common it is
     * always the same one whatever order the names came in, so a name saved
     * as both "McKay" and "Mckay" does not change from one load to the next.
     */
    fun capitalsOf(word: String): List<String> {
        if (!withCapitals) return emptyList()
        // Most names are only ever written one way, which [words] already holds.
        return capitals[word] ?: words[word]?.display?.takeIf { showsCapitals(it) }?.let { listOf(it) }.orEmpty()
    }

    /**
     * Indexed words starting with [prefix] (lowercase), most common first.
     * Backed by a frequency-weighted [Trie] so completion is bounded near
     * [limit] rather than scanning and sorting every indexed word on each
     * keystroke. The trie keys are lowercase; each result is mapped back to
     * its source capitalization via [words].
     */
    fun complete(prefix: String, limit: Int): List<Suggestion> {
        if (prefix.isEmpty()) return emptyList()
        return trie.complete(prefix, limit).map { s ->
            Suggestion(words[s.word]?.display ?: s.word, s.frequency)
        }
    }

    /** Words that follow [previous] (lowercase) within an indexed name. */
    fun nextWords(previous: String): List<String> = nextMap[previous].orEmpty()

    companion object {
        val EMPTY = NameIndex(emptyMap(), emptyMap(), PackedTrie.EMPTY, emptyMap(), withCapitals = false)

        private val SEPARATORS = Regex("[\\s,.()\\[\\]/_-]+")

        /** Whether [spelling] tells a capital from a small letter; see [capitalsOf]. */
        private fun showsCapitals(spelling: String): Boolean {
            var upper = false
            var lower = false
            var at = 0
            while (at < spelling.length) {
                val cp = spelling.codePointAt(at)
                if (Character.isDigit(cp)) return false
                if (Character.isUpperCase(cp)) upper = true
                if (Character.isLowerCase(cp)) lower = true
                at += Character.charCount(cp)
            }
            return upper && lower
        }

        /**
         * The index over [names]. [withCapitals] also keeps how each word is
         * capitalised, for [capitalsOf].
         */
        fun fromNames(names: Iterable<String>, withCapitals: Boolean = false): NameIndex {
            val words = HashMap<String, Word>()
            val next = HashMap<String, HashMap<String, Word>>()
            val spellings = HashMap<String, HashMap<String, Int>>()
            for (name in names) {
                val parts = name.split(SEPARATORS)
                    .map { it.trim { c -> !WordContext.isWordChar(c) } }
                    .filter { part -> part.length >= 2 && part.any { it.isLetter() } }
                var previous: String? = null
                for (part in parts) {
                    val key = part.lowercase()
                    words.merge(key, Word(part, 1)) { old, _ -> Word(old.display, old.count + 1) }
                    if (withCapitals && showsCapitals(part)) {
                        spellings.getOrPut(key) { HashMap() }.merge(part, 1, Int::plus)
                    }
                    previous?.let { prev ->
                        next.getOrPut(prev) { HashMap() }
                            .merge(key, Word(part, 1)) { old, _ -> Word(old.display, old.count + 1) }
                    }
                    previous = key
                }
            }
            // A frequency-weighted packed trie over the lowercase keys powers
            // prefix completion; `words` still resolves each key to its display.
            val trie = PackedTrie.of(words.map { (key, word) -> key to word.count })
            return NameIndex(
                words,
                next.mapValues { (_, followers) ->
                    followers.values.sortedByDescending { it.count }.map { it.display }
                },
                trie,
                spellings
                    .filter { (key, counts) -> counts.size > 1 || words[key]?.display !in counts }
                    .mapValues { (_, counts) ->
                        counts.entries
                            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
                            .map { it.key }
                    },
                withCapitals,
            )
        }
    }
}

/** Name words harvested from the phone's contacts. */
typealias ContactNames = NameIndex

/** Name words harvested from the labels of installed apps. */
typealias AppNames = NameIndex
