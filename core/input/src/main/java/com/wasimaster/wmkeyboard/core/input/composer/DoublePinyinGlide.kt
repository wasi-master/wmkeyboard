package com.wasimaster.wmkeyboard.core.input.composer

/**
 * What a swipe can spell in Double Pinyin: the keys of every word in the pinyin
 * table, two for each syllable, with the frequency of the commonest word behind
 * them. [PinyinGlide] is the same for full pinyin.
 *
 * The codes are one scheme's and one board's. They are never mixed with another
 * scheme's, nor with full pinyin or its initials: most pairs of keys are a
 * syllable in every scheme, so a stroke read by the wrong one would come out as
 * a different word and not as nothing.
 */
object DoublePinyinGlide {

    /** Ways to cut one reading into syllables that are kept. `xian` is 西安's one way: 现 is one syllable. */
    private const val MAX_SPLITS = 4

    /** Ways to type one cut that are kept, where a syllable can be typed in more than one way. */
    private const val MAX_CODES = 8

    /** The longest pinyin syllable (`zhuang`). */
    private const val MAX_SYLLABLE = 6

    /**
     * The codes and their weights, from [dict] read with [syllables] and typed
     * by [table]. [keyOf] gives the letter that names the key a letter is on,
     * which is the letter itself where every letter has a key, or null where
     * the board has none: a code that needs it is left out. So is one a custom
     * scheme types with a `;`, which no board has among its letters.
     *
     * A word is cut into as many syllables as it has characters, so `xian` is
     * two codes for 西安 and one for 现. The table counts UTF-16 units, so a word
     * with a character that takes two finds no cut and is tapped. The weights are the table's own
     * frequencies. Weights nearer the words' real shares read more strokes
     * wrong, the rare words' included.
     */
    fun spellings(
        dict: ConversionDictionary,
        syllables: Set<String>,
        table: DoublePinyin.Table,
        keyOf: (Char) -> Char?,
    ): List<Pair<String, Int>> {
        if (dict.isEmpty || syllables.isEmpty()) return emptyList()
        val codes = codes(syllables, table, keyOf)
        if (codes.isEmpty()) return emptyList()
        val best = HashMap<String, Int>(dict.size)
        dict.forEachRow { reading, wordLength, frequency ->
            val freq = frequency.coerceAtLeast(1)
            for (cut in cuts(reading, wordLength, syllables)) {
                for (code in typed(cut, codes)) if ((best[code] ?: -1) < freq) best[code] = freq
            }
        }
        return best.entries.map { it.key to it.value }
    }

    /**
     * Whether the keys of [buffer] end with a whole syllable, so that a swipe
     * after them starts one. After a lone first key its codes would all be
     * paired one key off. Apostrophes are skipped, as [DoublePinyin.segments] does.
     */
    fun endsWhole(buffer: CharSequence): Boolean = buffer.count { it != '\'' } % 2 == 0

    /** Every way to type each syllable on the board's keys, the scheme's usual one first. */
    private fun codes(
        syllables: Set<String>,
        table: DoublePinyin.Table,
        keyOf: (Char) -> Char?,
    ): Map<String, List<String>> {
        val usual = DoublePinyin.keysOf(table, syllables)
        val all = LinkedHashMap<String, MutableList<String>>()
        for ((code, syllable) in DoublePinyin.codesOf(table, syllables)) {
            if (code.length == 2) all.getOrPut(syllable) { ArrayList() }.add(code)
        }
        val out = HashMap<String, List<String>>(all.size * 2)
        for ((syllable, ways) in all) {
            val keys = ways.sortedWith(compareByDescending<String> { it == usual[syllable] }.thenBy { it })
                .mapNotNull { code -> onKeys(code, keyOf) }
                .distinct()
            if (keys.isNotEmpty()) out[syllable] = keys
        }
        return out
    }

    private fun onKeys(code: String, keyOf: (Char) -> Char?): String? {
        val out = StringBuilder(code.length)
        for (c in code) out.append((if (c in 'a'..'z') keyOf(c) else null) ?: return null)
        return out.toString()
    }

    /** [reading] as exactly [count] syllables, up to [MAX_SPLITS] ways. */
    private fun cuts(reading: String, count: Int, syllables: Set<String>): List<List<String>> {
        if (count <= 0 || count > reading.length || reading.length > count * MAX_SYLLABLE) return emptyList()
        val out = ArrayList<List<String>>(1)
        val taken = ArrayList<String>(count)
        fun cut(at: Int) {
            val left = count - taken.size
            if (left == 0) {
                if (at == reading.length) out.add(taken.toList())
                return
            }
            // Every syllable still to come takes a letter at least.
            for (end in minOf(reading.length - (left - 1), at + MAX_SYLLABLE) downTo at + 1) {
                val syllable = reading.substring(at, end)
                if (syllable !in syllables) continue
                taken.add(syllable)
                cut(end)
                taken.removeAt(taken.lastIndex)
                if (out.size >= MAX_SPLITS) return
            }
        }
        cut(0)
        return out
    }

    /** The keys that type [cut], up to [MAX_CODES] ways, and none when one of its syllables has no keys here. */
    private fun typed(cut: List<String>, codes: Map<String, List<String>>): List<String> {
        var out = listOf("")
        for (syllable in cut) {
            val ways = codes[syllable] ?: return emptyList()
            out = out.flatMap { head -> ways.map { head + it } }.take(MAX_CODES)
        }
        return out
    }
}
