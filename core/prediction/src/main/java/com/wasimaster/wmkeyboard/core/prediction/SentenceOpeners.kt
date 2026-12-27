package com.wasimaster.wmkeyboard.core.prediction

import java.io.InputStream

/**
 * The bundled sentence openers of every language but English: the words that
 * most often begin a sentence, best first, keyed by language id.
 *
 * The corpus word-pair packs were cut from sentences without recording which
 * word opened one, so on an empty field, or after a full stop, only English
 * (whose openers are the `<s>` rows of [SeedBigrams]) had anything to offer
 * and every other language's strip stood empty for the first word of every
 * sentence. Built by `scripts/build_sentence_openers.py` from Tatoeba.
 *
 * Format: `language<TAB>word<TAB>count` per line, best first within a
 * language, `#` comments. Words keep the capital they have at the start of a
 * sentence, as the English rows do.
 */
class SentenceOpeners private constructor(
    /**
     * Each language's words in one tab-joined string, which is how they lie in
     * memory: a String for each of seventy languages' words was three times the
     * size, for the one language the keyboard asks about.
     */
    private val joined: Map<String, String>,
) {
    /** The language asked for last, and its words. */
    @Volatile
    private var last: Pair<String, List<String>>? = null

    val languages: Set<String> get() = joined.keys

    /** [languageId]'s openers, best first; none for a language without any. */
    operator fun get(languageId: String): List<String> {
        last?.let { (language, words) -> if (language == languageId) return words }
        val words = joined[languageId]?.split('\t') ?: return emptyList()
        last = languageId to words
        return words
    }

    companion object {
        val EMPTY = SentenceOpeners(emptyMap())

        fun load(stream: InputStream): SentenceOpeners {
            val out = LinkedHashMap<String, StringBuilder>()
            stream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    if (line.isBlank() || line.startsWith("#")) continue
                    val parts = line.split('\t')
                    if (parts.size < 2 || parts[0].isEmpty() || parts[1].isEmpty()) continue
                    val words = out.getOrPut(parts[0]) { StringBuilder() }
                    if (words.isNotEmpty()) words.append('\t')
                    words.append(parts[1])
                }
            }
            return SentenceOpeners(out.mapValues { it.value.toString() })
        }
    }
}
