package com.wasimaster.wmkeyboard.core.prediction

/**
 * The listed words a Vietnamese word typed so far could be with more marks on
 * it, and no more letters: `ban` is bản, bán, bạn, bắn, bàn and ban, and
 * `tiêng` is tiếng (#1593).
 *
 * The walk reaches some of these already, reading a bare letter as its marked
 * form ([Accents]). Two kinds it misses. A short word's forms lose their
 * places to commoner completions (`te` has nine, and tê is under all of tên,
 * tem and Texas). And a letter that already carries one mark is not the bare
 * letter, so `bân` never led to bận. Here a mark that was typed stays, and
 * whatever was not typed may still come: a letter without a hat or a horn can
 * take one, and a word without a tone can take that.
 *
 * Public so its tests in `:app` can reach it.
 */
object VietnameseForms {

    /** The language whose words take these marks. */
    const val LANGUAGE = "vi"

    /** Longer than any syllable (`nghiêng`), so anything past it is not one. */
    private const val MAX_LENGTH = 7

    /** Each letter with no tone, then the same letter under the five tones. */
    private val ROWS = listOf(
        "aáàảãạ", "ăắằẳẵặ", "âấầẩẫậ",
        "eéèẻẽẹ", "êếềểễệ",
        "iíìỉĩị",
        "oóòỏõọ", "ôốồổỗộ", "ơớờởỡợ",
        "uúùủũụ", "ưứừửữự",
        "yýỳỷỹỵ",
    )

    /** The rows a letter may belong to: its own, and its marked ones when it is bare. */
    private val FAMILIES = mapOf(
        'a' to listOf(ROWS[0], ROWS[1], ROWS[2]),
        'e' to listOf(ROWS[3], ROWS[4]),
        'o' to listOf(ROWS[6], ROWS[7], ROWS[8]),
        'u' to listOf(ROWS[9], ROWS[10]),
    )

    /**
     * The listed forms of [typed] (lower case, composed), [typed] itself among
     * them when a list has it, each with its best score over [sources]: the
     * walk's own scale, with each letter that differs priced as the walk
     * prices an accent. Empty for anything that could not be one syllable.
     */
    fun of(typed: String, sources: List<FuzzyBeamSearch.WalkSource>): Map<String, Double> {
        if (typed.isEmpty() || typed.length > MAX_LENGTH || typed.none { rowOf(it) != null }) return emptyMap()
        val toned = typed.any { c -> rowOf(c)?.let { it.indexOf(c) > 0 } == true }
        val options = Array(typed.length) { optionsFor(typed[it], toned) }
        val found = HashMap<String, Double>()
        val path = CharArray(typed.length)
        for (src in sources) {
            val walker = src.walker
            fun descend(node: Int, at: Int, changed: Int, tones: Int) {
                if (at == typed.length) {
                    if (walker.isWord(node)) {
                        val score = src.rankScore(walker.frequency(node)) - changed * FuzzyBeamSearch.COST_ACCENT
                        found.merge(String(path), score, ::maxOf)
                    }
                    return
                }
                for (label in options[at]) {
                    val tone = if ((rowOf(label)?.indexOf(label) ?: 0) > 0) 1 else 0
                    // One syllable carries one tone.
                    if (tones + tone > 1) continue
                    val next = walker.child(node, label)
                    if (next < 0) continue
                    path[at] = label
                    descend(next, at + 1, if (label == typed[at]) changed else changed + 1, tones + tone)
                }
            }
            descend(walker.root, 0, 0, 0)
        }
        return found
    }

    /** The row [c] is in, or null for a consonant. */
    private fun rowOf(c: Char): String? = ROWS.firstOrNull { c in it }

    /**
     * The letters [c] may stand for. In a word that already has its tone
     * ([toned]) only a hat or a horn can still be missing, so every letter
     * keeps the tone it has, or its lack of one.
     */
    private fun optionsFor(c: Char, toned: Boolean): String {
        if (c == 'd') return "dđ"
        val row = rowOf(c) ?: return c.toString()
        val tone = row.indexOf(c)
        val family = FAMILIES[row[0]] ?: listOf(row)
        return buildString {
            for (r in family) if (toned) append(r[tone]) else append(r)
        }
    }
}
