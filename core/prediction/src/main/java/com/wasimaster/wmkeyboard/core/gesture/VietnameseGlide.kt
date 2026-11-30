package com.wasimaster.wmkeyboard.core.gesture

/**
 * The letters a glide draws on a Telex or VNI board without a key of their own.
 *
 * Both methods write a marked letter with several keys (`tieengs`), and no
 * finger can draw those. What it can draw is the word's plain letters, so
 * `viet` is việt and viết. Every marked letter goes on its plain letter's key,
 * the way one a layout keeps on a long press does already. From there it is an
 * ordinary grid: the decoder reads Vietnamese words, not keys, and how common
 * they are and the words before them tell the ones drawn alike apart.
 *
 * Public so its tests and the eval in `:app` can reach it.
 */
object VietnameseGlide {

    /** Each letter without a tone, then with each of the five, under the plain letter it is drawn on. */
    private val FORMS = listOf(
        'a' to listOf("aàáảãạ", "ăằắẳẵặ", "âầấẩẫậ"),
        'd' to listOf("đ"),
        'e' to listOf("eèéẻẽẹ", "êềếểễệ"),
        'i' to listOf("iìíỉĩị"),
        'o' to listOf("oòóỏõọ", "ôồốổỗộ", "ơờớởỡợ"),
        'u' to listOf("uùúủũụ", "ưừứửữự"),
        'y' to listOf("yỳýỷỹỵ"),
    )

    /** Each marked letter, lower case, and the plain letter it is drawn on. */
    private val bases: Map<Int, Int> = buildMap {
        for ((base, rows) in FORMS) for (row in rows) for (c in row) if (c != base) put(c.code, base.code)
    }

    /** Each letter with a tone, lower case, and the letter without it. */
    private val toneless: Map<Char, Char> = buildMap {
        for ((_, rows) in FORMS) for (row in rows) for (c in row.drop(1)) put(c, row[0])
    }

    /** [letters], the ones a board types, with the marked letters a stroke over them can mean. */
    fun alphabet(letters: Set<Int>): Set<Int> = letters + bases.filterValues { it in letters }.keys

    /**
     * The marked letters missing from [keys], each on its plain letter's key.
     * One the layout put on a key itself keeps that key.
     */
    fun missingFrom(keys: List<KeyCenter>): List<KeyCenter> {
        val placed = HashMap<Int, KeyCenter>(keys.size * 2)
        for (key in keys) placed.putIfAbsent(Character.toLowerCase(key.codePoint), key)
        return bases.mapNotNull { (marked, base) ->
            if (marked in placed) return@mapNotNull null
            placed[base]?.let { KeyCenter(marked, it.x, it.y) }
        }
    }

    /** [word] as a finger draws it: every marked letter as its plain one, in the case it is in. */
    fun plain(word: String): String {
        if (word.none { Character.toLowerCase(it.code) in bases }) return word
        return buildString(word.length) {
            for (c in word) {
                val base = bases[Character.toLowerCase(c.code)]?.toChar()
                append(if (base == null) c else if (c.isUpperCase()) base.uppercaseChar() else base)
            }
        }
    }

    /** Whether one stroke draws both [a] and [b], which are two words. */
    fun alike(a: String, b: String): Boolean =
        a.length == b.length && !a.equals(b, ignoreCase = true) && plain(a).equals(plain(b), ignoreCase = true)

    /**
     * [words], best first, in the order to offer them. No stroke tells the
     * words drawn like the best one apart, so they come next, where a tap
     * takes the right one. After two of them comes the best word drawn some
     * other way, in case the stroke itself was misread.
     *
     * [best] is where the word the rest are held against is: not the first
     * when a guess at an unfinished word leads. Nothing in front of it moves.
     */
    fun <T> stripOrder(words: List<T>, best: Int = 0, spelling: (T) -> String): List<T> {
        val leader = spelling(words.getOrNull(best) ?: return words)
        val (alike, other) = words.drop(best + 1).partition { alike(leader, spelling(it)) }
        if (alike.isEmpty()) return words
        return words.take(best + 1) + alike.take(ALIKE_FIRST) + other.take(1) + alike.drop(ALIKE_FIRST) + other.drop(1)
    }

    /** How many words drawn like the best one come before one that is not. */
    private const val ALIKE_FIRST = 2

    /** [word], lower case, without its tones: việt is viêt. */
    fun withoutTones(word: String): String =
        if (word.none { it in toneless }) word else String(CharArray(word.length) { toneless[word[it]] ?: word[it] })

    /** Whether [codePoint], lower case, is a letter with a mark of its own that a tone can go on: ă, â, ê, ô, ơ or ư. */
    fun takesTone(codePoint: Int): Boolean = codePoint in bases && toneless.values.any { it.code == codePoint }
}
