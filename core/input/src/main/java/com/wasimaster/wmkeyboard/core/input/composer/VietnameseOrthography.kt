package com.wasimaster.wmkeyboard.core.input.composer

import java.text.Normalizer

/**
 * Whether a string is shaped like a Vietnamese syllable.
 *
 * Vietnamese spelling is unusually closed: a syllable is one onset from a list
 * of 28, one vowel nucleus from a list of about 50, one coda from a list of 8,
 * and a tone the coda may veto. Nothing else is a syllable, which makes the
 * question decidable from a few tables instead of a dictionary — worth having
 * for a language whose transliterator will happily produce `tést` out of an
 * English word and hand it to the personal dictionary as a new spelling.
 *
 * Deliberately a shape test and not a word test: `blup` fails because no
 * Vietnamese syllable starts `bl`, and `ônh` because no rhyme in `ô` ends
 * `nh`, while `mèo` passes whether or not any wordlist has heard of it. It
 * decides what may be *learned*, never what may be typed, so a word that
 * fails here is not one: where a rule and a real word disagree, the rule
 * gives way.
 */
object VietnameseOrthography {

    /** Phụ âm đầu. The empty string is one: a syllable may start with a vowel. */
    private val ONSETS = hashSetOf(
        "", "b", "c", "ch", "d", "đ", "g", "gh", "gi", "h", "k", "kh",
        "l", "m", "n", "ng", "ngh", "nh", "p", "ph", "qu", "r", "s",
        "t", "th", "tr", "v", "x",
    )

    /** Phụ âm cuối. Also possibly empty — an open syllable ends on its vowel. */
    private val CODAS = hashSetOf("", "c", "ch", "m", "n", "ng", "nh", "p", "t")

    /**
     * The stop codas. A syllable that ends in one can only carry sắc or nặng:
     * the other three tones need a voiced ending to be pronounced on, so `bàc`
     * and `bảt` are not misspellings but non-words.
     */
    private val STOP_CODAS = hashSetOf("c", "ch", "p", "t")

    /** Every vowel nucleus, written without its tone. */
    private val NUCLEI = hashSetOf(
        "a", "ă", "â", "e", "ê", "i", "o", "ô", "ơ", "u", "ư", "y",
        "ai", "ao", "au", "ay", "ây", "âu",
        "eo", "êu",
        "ia", "iê", "iu", "iêu",
        "oa", "oai", "oay", "oă", "oe", "oeo", "oi", "oo", "ôi", "ơi",
        "ua", "uâ", "uay", "uây", "uô", "uôi", "uơ", "uê", "ui", "uy", "uya",
        "uyê", "uyu",
        "ưa", "ươ", "ưi", "ưu", "ươi", "ươu",
        "ya", "yê", "yêu",
    )

    /**
     * The codas each nucleus that can be closed takes, written without tones.
     *
     * [CODAS] says which endings exist, not which rhyme may end on them, and
     * few do. `nh` and `ch` follow only `a`, `ê`, `i` and the glides that end
     * on them (`oa`, `uê`, `uy`), and `ng` never follows `ê`, `i` or `y`. So
     * `anh` and `ông` are words, while `ônh` and `cùnh` are one key out.
     *
     * Checked against every syllable of the downloadable word list, which is
     * why it is wider than UniKey's table in places: `n` after `ư` (southern
     * `chưn`, `nhưn`), `m` after `ư` (`ừm`) and `oe` (`ngoém`), `ng` after
     * `oe` (`xoẻng`), `oo` (`xoong`, and `Roòn`), `p` after `oă` (`ngoặp`)
     * and `y` (`týp`), and `n` after `uê` (`chuền`).
     *
     * A nucleus with no row here ends the syllable itself (`ai`, `ưa`), and is
     * left as loose as it was: `neon` and `main` are typed as they are, and
     * Telex `wan` is still on its way through `ưan`.
     */
    private val CODAS_OF = mapOf(
        "a" to setOf("c", "ch", "m", "n", "ng", "nh", "p", "t"),
        "ă" to setOf("c", "m", "n", "ng", "p", "t"),
        "â" to setOf("c", "m", "n", "ng", "p", "t"),
        "e" to setOf("c", "m", "n", "ng", "p", "t"),
        "ê" to setOf("ch", "m", "n", "nh", "p", "t"),
        "i" to setOf("c", "ch", "m", "n", "nh", "p", "t"),
        "o" to setOf("c", "m", "n", "ng", "p", "t"),
        "ô" to setOf("c", "m", "n", "ng", "p", "t"),
        "ơ" to setOf("m", "n", "p", "t"),
        "u" to setOf("c", "m", "n", "ng", "p", "t"),
        "ư" to setOf("c", "m", "n", "ng", "t"),
        "y" to setOf("p", "t"),
        "iê" to setOf("c", "m", "n", "ng", "p", "t"),
        "yê" to setOf("m", "n", "ng", "t"),
        "oa" to setOf("c", "ch", "m", "n", "ng", "nh", "p", "t"),
        "oă" to setOf("c", "m", "n", "ng", "p", "t"),
        "oe" to setOf("m", "n", "ng", "t"),
        "oo" to setOf("c", "n", "ng"),
        "uâ" to setOf("n", "ng", "t"),
        "uê" to setOf("ch", "n", "nh"),
        "uô" to setOf("c", "m", "n", "ng", "t"),
        "ươ" to setOf("c", "m", "n", "ng", "p", "t"),
        "uy" to setOf("ch", "n", "nh", "p", "t"),
        "uyê" to setOf("n", "t"),
    )

    /**
     * Words the tables refuse that are words all the same, in full: the loan
     * `gen` (a gene), which keeps its bare `g`, and the common second spelling
     * of `huênh` in `huyênh hoang`.
     */
    private val EXCEPTIONS = hashSetOf("gen", "huyênh")

    /**
     * The codas of the `i` a bare `gi` swallows: `gìn` (`giữ gìn`), `gin`,
     * `lô gích` and `lô gíc`, `xe gíp`. Not `m`, `ng` or `nh`, which no word
     * has: `gìm` is `ghìm`.
     */
    private val GI_CODAS = hashSetOf("", "c", "ch", "n", "p", "t")

    /**
     * The onsets the open nucleus `uơ` may follow.
     *
     * It is the most restricted nucleus in the language, and the one place the
     * flat lists above are not enough: the onset and the nucleus do not choose
     * each other freely. `huơ`, `quơ` and `thuở` are written with a plain `u`,
     * while `người`, `đường` and `hương` are `ươ` — `nguơ` is nothing at all.
     * The empty string is in the list because `uơ` needs no onset to be
     * well-shaped, which is what makes a bare `uow` the pair's open reading.
     */
    private val UO_ONSETS = hashSetOf("", "c", "h", "k", "kh", "qu", "th")

    /** The vowels `g` and `ng` are written `gh` and `ngh` before. */
    private const val FRONT_VOWELS = "ieê"

    /** Multi-letter onsets, longest first so `ngh` is not read as `ng`. */
    private val LONG_ONSETS = arrayOf("ngh", "ng", "nh", "ch", "gh", "kh", "ph", "th", "tr", "qu", "gi")

    /** Multi-letter codas, longest first. */
    private val LONG_CODAS = arrayOf("ng", "nh", "ch")

    /** Single letters that can stand alone as an onset. */
    private const val SINGLE_ONSETS = "bcdđghklmnpqrstvx"

    /** Single letters that can stand alone as a coda. */
    private const val SINGLE_CODAS = "cmnpt"

    /** The vowels, marked and unmarked, that decide where an onset ends. */
    private const val VOWELS = "aeiouyăâêôơư"

    private const val ACUTE = '́'
    private const val GRAVE = '̀'
    private const val HOOK = '̉'
    private const val TILDE = '̃'
    private const val DOT = '̣'

    /** A word split into the parts a syllable has, its letters written without the [tone]. */
    private class Parts(val onset: String, val nucleus: String, val coda: String, val tone: Char?)

    /**
     * [word], trimmed and in lower case, split into its parts when each of
     * them is one Vietnamese has, by [isNucleus] for its vowels. Whether
     * they go together is another question ([isSyllable]).
     */
    private fun partsOf(word: String, isNucleus: (String) -> Boolean = { it in NUCLEI }): Parts? {
        if (word.isEmpty()) return null

        // Split the tone off its letter: the tables above are written without
        // tones, and a tone is a property of the whole syllable anyway.
        var tone: Char? = null
        val bare = StringBuilder(word.length)
        for (ch in Normalizer.normalize(word, Normalizer.Form.NFD)) {
            when (ch) {
                ACUTE, GRAVE, HOOK, TILDE, DOT -> {
                    // Two tones on one syllable is not a syllable.
                    if (tone != null) return null
                    tone = ch
                }
                else -> bare.append(ch)
            }
        }
        val base = Normalizer.normalize(bare, Normalizer.Form.NFC)
        if (base.isEmpty()) return null

        val onset = onsetOf(base)
        val rest = base.substring(onset.length)
        if (rest.isEmpty()) return null
        val coda = codaOf(rest)
        val nucleus = rest.dropLast(coda.length)
        if (nucleus.isEmpty() || onset !in ONSETS || coda !in CODAS || !isNucleus(nucleus)) return null
        return Parts(onset, nucleus, coda, tone)
    }

    /** Whether [word] could be one Vietnamese syllable. */
    fun isSyllable(word: String): Boolean {
        val clean = word.trim().lowercase()
        val parts = partsOf(clean) ?: return false
        if (clean in EXCEPTIONS) return true
        val nucleus = parts.nucleus
        // `uơ` is the one nucleus an onset may refuse, and the one that takes no
        // coda at all: `huơ` and `quơ` are syllables, `huơng` and `nguơ` are not
        // — the first is `hương` and the second is not a word.
        if (nucleus == "uơ" && (parts.onset !in UO_ONSETS || parts.coda.isNotEmpty())) return false
        if (!onsetFits(parts.onset, nucleus, parts.coda)) return false
        if (!takesCoda(parts, unmarked = !hasVietnameseMark(clean))) return false
        return toneFits(parts.coda, parts.tone)
    }

    /** Whether [coda] can carry [tone]: sắc and nặng are the only ones a stop can. */
    private fun toneFits(coda: String, tone: Char?): Boolean =
        coda !in STOP_CODAS || tone == null || tone == ACUTE || tone == DOT

    /**
     * Whether [onset] is written the way its vowel asks for. Before `i`, `e`
     * and `ê` the sounds of `g` and `ng` are written `gh` and `ngh`, and
     * nowhere else: `ghế` and `nghe`, `gà` and `ngà`. (`ngh` before `y` is
     * let through, people spelling the name Nghị that way too.)
     *
     * A `g` in front of an `i` is the onset `gi` with the vowel swallowed
     * rather than a misspelled `gh`, as long as the rhyme is one it has
     * ([GI_CODAS]). With another vowel after the `i`, as in `giếng` or `gia`,
     * the whole `gi` is the onset and none of this is asked ([onsetOf]).
     */
    private fun onsetFits(onset: String, nucleus: String, coda: String): Boolean {
        val front = nucleus[0] in FRONT_VOWELS
        return when (onset) {
            "gh" -> front
            "ngh" -> front || nucleus[0] == 'y'
            "ng" -> !front && nucleus[0] != 'y'
            "g" -> !front || (nucleus == "i" && coda in GI_CODAS)
            else -> true
        }
    }

    /**
     * Whether a syllable may close the way [parts] does ([CODAS_OF]). Two
     * onsets change the answer. `gi` swallows the `i` of `iê`, so `giếng` and
     * `giếc` are written with `ê` and end the way `iê` does. `qu` swallows the
     * `u` of `uy`, so `quỳnh` and `quýt` are written with `y` and end the way
     * `uy` does. A `g` that is `gi` without its vowel has rules of its own,
     * which [onsetFits] asks.
     *
     * In a word with no mark at all ([unmarked]) an `e` may be the `ê` the
     * user left off, so `benh` and `ech` stand as `bênh` and `êch` would. An
     * `e` under a tone was not left off, and `bénh` is refused.
     */
    private fun takesCoda(parts: Parts, unmarked: Boolean): Boolean {
        val coda = parts.coda
        if (coda.isEmpty()) return true
        val nucleus = parts.nucleus
        val rhyme = when {
            parts.onset == "gi" && (nucleus == "ê" || nucleus == "e") -> "iê"
            parts.onset == "qu" && nucleus == "y" -> "uy"
            else -> nucleus
        }
        if (coda in (CODAS_OF[rhyme] ?: return true)) return true
        if (rhyme != nucleus && coda in CODAS_OF.getValue(nucleus)) return true
        return unmarked && nucleus == "e" && coda in CODAS_OF.getValue("ê")
    }

    /**
     * Whether [word] could still become a syllable if the user kept typing.
     *
     * The difference from [isSyllable] is that every part is allowed to be
     * unfinished, because a Telex buffer is read mid-word: at the `s` of
     * `nuocsw` the word in hand is `nuoc`, whose nucleus `uo` is not a nucleus
     * yet — the `w` two keys later is what makes it `ươ` — and a rule that
     * wanted the finished spelling would refuse the tone and break the word.
     * `nuoc` is a prefix of `nước`; `has` is not a prefix of anything, because
     * no Vietnamese syllable ends `s`.
     *
     * This is what decides whether a tone key may mark the word, so it has to
     * answer for a buffer that is not a word yet. It is not a word test either
     * way: `bl` passes the onset rule the way `blup` fails it, and neither is
     * claimed to be a word.
     */
    fun isSyllablePrefix(word: String): Boolean {
        var tone: Char? = null
        val bare = StringBuilder(word.length)
        for (ch in Normalizer.normalize(word.trim().lowercase(), Normalizer.Form.NFD)) {
            when (ch) {
                ACUTE, GRAVE, HOOK, TILDE, DOT -> {
                    if (tone != null) return false
                    tone = ch
                }
                else -> bare.append(ch)
            }
        }
        val base = Normalizer.normalize(bare, Normalizer.Form.NFC)
        if (base.isEmpty()) return true
        // Every split into onset / nucleus / coda, because which letters are the
        // onset is not known until the whole thing is: `n` opens `nghiêng` as
        // part of `ngh`, and `gi` is an onset in `gió` but a nucleus in `gì`.
        for (onsetLength in 0..minOf(3, base.length)) {
            val onset = base.substring(0, onsetLength)
            if (!couldBeOnset(onset)) continue
            val rest = base.substring(onsetLength)
            if (rest.isEmpty()) return true
            for (codaLength in 0..minOf(3, rest.length)) {
                val nucleus = rest.substring(0, rest.length - codaLength)
                val coda = rest.substring(rest.length - codaLength)
                if (nucleus.isEmpty()) continue
                if (!couldBeNucleus(nucleus)) continue
                if (coda.isEmpty()) return true
                if (!couldBeCoda(coda)) continue
                // Sắc and nặng are the only tones a stop coda can carry, and a
                // coda that can still grow into one counts against the tone now:
                // `c` may yet be `ch`, and both are stops, so `nưỡc` is refused
                // rather than accepted as a prefix of something.
                if (tone != null && tone != ACUTE && tone != DOT &&
                    CODAS.any { it.startsWith(coda) && it in STOP_CODAS }
                ) {
                    continue
                }
                return true
            }
        }
        return false
    }

    /**
     * Whether [word] carries a mark Vietnamese has and Latin text does not.
     *
     * What tells a Vietnamese word that has gone wrong from a Latin one that
     * was never Vietnamese: `rhees` has no such mark and is left exactly as
     * typed, while `rhês` does and is not a word — so the `ê` is the keyboard's
     * doing and is the keyboard's to take back.
     */
    fun hasVietnameseMark(word: String): Boolean {
        for (ch in Normalizer.normalize(word, Normalizer.Form.NFD)) {
            if (ch == ACUTE || ch == GRAVE || ch == HOOK || ch == TILDE || ch == DOT) return true
        }
        return word.any { it in "ăâêôơưđĂÂÊÔƠƯĐ" }
    }

    /**
     * Whether [word] is Vietnamese that went wrong at a key, rather than
     * another spelling of something. It has a mark the keyboard made, so it
     * was meant as Vietnamese. It is no syllable. And every part of it is one
     * Vietnamese has, so it was on its way to being one: `ônh`, `ngiêng`,
     * `càc`, and `đuòng`, whose tone says the marks under it were left off by
     * mistake.
     *
     * A word with no mark is never one, typing without them being a choice.
     * Neither is a syllable no list has heard of, nor a spelling with a part
     * of its own: `fải`, `khôg` and `zậy` are written that way on purpose,
     * `đkm` and `đc` are abbreviations, and `đ` is the currency. `đuong` has
     * no tone, so it may be somebody who types đ and no other mark.
     */
    fun isSlip(word: String): Boolean {
        val clean = word.trim().lowercase()
        if (!hasVietnameseMark(clean) || isSyllable(clean)) return false
        if (partsOf(clean) != null) return true
        val bare = partsOf(clean) { nucleus -> NUCLEI.any { it.length == nucleus.length && reaches(nucleus, it) } }
        return bare?.tone != null
    }

    /**
     * [word] with its onset spelled the way its vowel asks for and every
     * other letter kept, in lower case: nghiêng for `ngiêng`, gà for `ghà`.
     * Null when the onset is right, or when that still leaves no syllable.
     */
    fun respelled(word: String): String? {
        val clean = Normalizer.normalize(word.trim().lowercase(), Normalizer.Form.NFC)
        val parts = partsOf(clean) ?: return null
        if (onsetFits(parts.onset, parts.nucleus, parts.coda)) return null
        val onset = if (parts.onset == "g" || parts.onset == "ng") parts.onset + "h" else parts.onset.dropLast(1)
        // An onset holds no vowel, so no tone, and can be swapped as it stands.
        return (onset + clean.substring(parts.onset.length)).takeIf(::isSyllable)
    }

    /**
     * [word] under each tone its stop coda can carry, in lower case, when it
     * has one it cannot: các and cạc for `càc`. Empty otherwise.
     */
    fun retoned(word: String): List<String> {
        val clean = Normalizer.normalize(word.trim().lowercase(), Normalizer.Form.NFC)
        val parts = partsOf(clean) ?: return emptyList()
        val tone = parts.tone ?: return emptyList()
        if (toneFits(parts.coda, tone)) return emptyList()
        val letters = Normalizer.normalize(clean, Normalizer.Form.NFD)
        return listOf(ACUTE, DOT)
            .map { Normalizer.normalize(letters.replace(tone, it), Normalizer.Form.NFC) }
            .filter(::isSyllable)
    }

    /** [part] is an onset, or the beginning of one. */
    private fun couldBeOnset(part: String): Boolean =
        part.isEmpty() || ONSETS.any { reaches(part, it) }

    /** [part] is a nucleus, or the beginning of one. */
    private fun couldBeNucleus(part: String): Boolean =
        NUCLEI.any { reaches(part, it) }

    /** [part] is a coda, or the beginning of one. */
    private fun couldBeCoda(part: String): Boolean =
        CODAS.any { reaches(part, it) }

    /**
     * Whether [part] could be the beginning of [whole], counting a mark the user
     * has not typed yet.
     *
     * Plain `startsWith` is not enough, and `nuoc` is why: its nucleus is `uo`,
     * which is not a string prefix of `uô` or `uơ` — the mark *replaces* the
     * letter rather than following it. So each typed letter is allowed to match
     * the marked letter it will become, which is how a Telex buffer reads while
     * it is still being typed: the `w` that makes `ươ` comes after the `c`.
     */
    private fun reaches(part: String, whole: String): Boolean {
        if (part.length > whole.length) return false
        for (i in part.indices) {
            if (part[i] != whole[i] && part[i] != bare(whole[i])) return false
        }
        return true
    }

    /** [c] without the mark a Telex key would have put on it. */
    private fun bare(c: Char): Char = when (c) {
        'ă', 'â' -> 'a'
        'ê' -> 'e'
        'ô', 'ơ' -> 'o'
        'ư' -> 'u'
        'đ' -> 'd'
        else -> c
    }

    private fun onsetOf(base: String): String {
        for (candidate in LONG_ONSETS) {
            if (!base.startsWith(candidate)) continue
            // `gi` is the one ambiguous onset: before another vowel it is the
            // onset (gió, giúp), but in `gì` and `gìn` the i *is* the nucleus
            // and the onset is a bare g.
            if (candidate == "gi" && (base.length == 2 || base[2] !in VOWELS)) return "g"
            return candidate
        }
        return if (base[0] in SINGLE_ONSETS) base.substring(0, 1) else ""
    }

    private fun codaOf(rest: String): String {
        for (candidate in LONG_CODAS) {
            if (rest.endsWith(candidate)) return candidate
        }
        return if (rest.last() in SINGLE_CODAS) rest.takeLast(1) else ""
    }
}
