package com.wasimaster.wmkeyboard.core.clipboard

import java.lang.Character.UnicodeScript

/**
 * Letters of other alphabets that fancy text generators use because they look
 * like Latin ones (#612): `єнкιмяν` is Cyrillic and Greek posing as "ehkimrv",
 * `α¢ση∂` ends in a maths sign, `卄乇ㄥㄥㄖ` is Chinese and Zhuyin.
 *
 * Every one of them is real writing somewhere, so [fold] changes a word only
 * when the word itself shows it is dressing: it is spelled with nothing but
 * lookalikes, from two alphabets no language writes together. Once one word of
 * a copy has shown that, the words beside it that are all lookalikes of a
 * single alphabet (`тнє` for "the") change with it. A Russian text, `kΩ`,
 * `Δx`, `∂ρ/∂t` or a Chinese word with a Latin letter in it is kept.
 *
 * [foldForSearch] asks for less, since a search only reads the result: there
 * any word made of lookalikes alone counts as the one it looks like, in a clip
 * with no real words in another alphabet.
 */
object ClipLookalikes {

    /** Nothing below this is a lookalike; ¢, £ and ¥ come first. */
    private const val FIRST = 0x00A2

    /** What each plain letter is posed as by, from the alphabets the common generators draw on. */
    private val STYLES: List<Pair<Char, String>> = listOf(
        'A' to "ΑАДᗅᗩ₳卂ꍏﾑ",
        'B' to "ΒБВ฿ᗷᗸᛒ乃ꌃ",
        'C' to "Сᄃᑕ₵匚ꉓ",
        'D' to "Đᗞᗪりꀸ",
        'E' to "ɆΕЄЕᗴ乇ꍟ",
        'F' to "ᖴᖵᚠ₣千ꎇｷ",
        'G' to "₲ムꁅ",
        'H' to "ΗНᕼᚻⱧん卄ꃅ",
        'I' to "łΙІ丨ꀤﾉ",
        'J' to "Јᒍꀭﾌ",
        'K' to "ΚКҜ₭ズꀘ",
        'L' to "£ᒪᒷⱠㄥ꒒ﾚ",
        'M' to "ΜМᗰᘻᛖ₥爪ꂵﾶ",
        'N' to "ΝИᑎᚢ₦几刀ꈤ",
        'O' to "ØΟОᗝㄖꂦ",
        'P' to "ΡРᑭᕈ₱卩ꉣｱ",
        'Q' to "Ɋᑫꆰ",
        'R' to "ЯᖇᚱⱤ尺ꋪ",
        'S' to "Ѕᔕᔖ₴丂ꌗ",
        'T' to "ΤТᎢ₮ㄒ꓄ｲ",
        'U' to "ɄЦᑌᑘひㄩꀎ",
        'V' to "ᐯᐺꃴ",
        'W' to "Шᗯᗻ₩Ⱎ山ꅏ",
        'X' to "ΧХӾ᙭᙮ᚷ乂ꊼﾒ",
        'Y' to "ɎΥУҮㄚꌩﾘ",
        'Z' to "ΖᘔⱫ乙ꁴ",
        'a' to "ąǟάαаԹคᏗꪖ",
        'b' to "ƀɓɮЬвՅ๒ႦცᏰ᥇",
        'c' to "¢ƈсՇ८૮ፈᥴ",
        'd' to "ɖɗԁԃԺ๔ძᎴᦔ∂",
        'e' to "ɘɛέεеєҽ૯Ꮛ€℮ꫀ",
        'f' to "ŦƒʄϝԲᎦᠻ",
        'g' to "ɠɡɢԳ૭Ꮆᧁ",
        'h' to "ɥɦɧнђҺһԋᏂꫝ",
        'i' to "ıɨɿιіเᎥ꠸",
        'j' to "ʆʝј\u05DF\u05E0Ꮰ꠹",
        'k' to "ƙʞκкқҡӄᏦᛕ",
        'l' to "ƖɭʅʟՆᏝℓꪶ",
        'm' to "ɱʍм๓Ꮇꪑ",
        'n' to "ŋɳήηпՈՌռภᏁꪀ",
        'o' to "ơοσоԾօ૦๏Ꭷꪮ",
        'p' to "ƥƿπρрք\u05E7Ꭾ℘",
        'q' to "ʠφϙҩԛզᎤợꪇ",
        'r' to "ɾʀгяՐ૨ཞᏒ᥅",
        's' to "ʂςѕՏֆรᏕᦓ",
        't' to "ƚƭȶɬʈтԵ੮Ꮦꪻ",
        'u' to "µųʊμυύцՄยᏬꪊ",
        'v' to "ʋνѵ\u05E9۷౮Ꮙꪜ",
        'w' to "ɯʬωώшԝաฬᏇ᭙ῳ",
        'x' to "χхҳӼӽՃ\u05D0૪ጀ᥊",
        'y' to "ʏγуՎ\u05E2\u05E5ყᎩꪗ",
        'z' to "ƶƺȥʐʑՀઽፚ",
    )

    private val LETTERS: Map<Char, Char> by lazy {
        HashMap<Char, Char>(STYLES.sumOf { it.second.length } * 2).apply {
            for ((plain, posing) in STYLES) for (c in posing) put(c, plain)
        }
    }

    /** Greek letters phonetics uses beside Latin ones: `βɛθ` is a transcription. */
    private const val IPA_GREEK = "βθχ"

    /** Latin letters that Cyrillic and Greek have an identical twin of, so a word of those alone may be a slip of the keyboard. */
    private const val TWINNED = "aceopxysijABCEHIJKMOPSTXYZN"

    private enum class Family { GREEK, CYRILLIC, CJK, SYMBOL, OTHER }

    /** The alphabets one word can be told to mix. Chinese, Japanese and Korean letters do stand together. */
    private fun familyOf(c: Char): Pair<Family, UnicodeScript?>? = when (val script = UnicodeScript.of(c.code)) {
        UnicodeScript.LATIN -> null
        UnicodeScript.GREEK -> Family.GREEK to null
        UnicodeScript.CYRILLIC -> Family.CYRILLIC to null
        UnicodeScript.HAN, UnicodeScript.HIRAGANA, UnicodeScript.KATAKANA, UnicodeScript.HANGUL -> Family.CJK to null
        // The micro sign is a Greek letter by its looks and its use.
        UnicodeScript.COMMON, UnicodeScript.INHERITED -> (if (c == 'µ') Family.GREEK else Family.SYMBOL) to null
        else -> Family.OTHER to script
    }

    /** One run of letters and lookalikes, [start] to [end], and whether it can be read as Latin at all. */
    private class Word(val start: Int, val end: Int, val allKnown: Boolean, val lookalikes: Int, val dressed: Boolean)

    /** [text] with the words that pose as Latin ones spelled plainly; the same string when it has none. */
    fun fold(text: String): String {
        if (text.none { it.code >= FIRST && it in LETTERS }) return text
        val words = wordsOf(text)
        if (words.none { it.dressed }) return text
        val real = hasRealWords(text)
        return rewrite(text, words) { it.dressed || !real && it.lookalikes * 2 > it.end - it.start }
    }

    /**
     * [text] as a search reads it: every word that could be read as a Latin
     * one is, unless the text around it is really in another alphabet. Without
     * that, "he" would find every Russian clip with a "не" in it.
     */
    fun foldForSearch(text: String): String {
        if (text.none { it.code >= FIRST && it in LETTERS }) return text
        val real = hasRealWords(text)
        return rewrite(text, wordsOf(text)) { it.dressed || !real }
    }

    /** A letter of another alphabet that poses as nothing: [text] has real words in that alphabet. */
    private fun hasRealWords(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            i += Character.charCount(cp)
            if (cp < FIRST || !Character.isLetter(cp) || cp <= 0xFFFF && cp.toChar() in LETTERS) continue
            val script = UnicodeScript.of(cp)
            if (script != UnicodeScript.LATIN && script != UnicodeScript.COMMON && !ClipPlainLetters.isDecorated(cp)) return true
        }
        return false
    }

    private inline fun rewrite(text: String, words: List<Word>, folds: (Word) -> Boolean): String {
        val out = StringBuilder(text)
        for (word in words) {
            if (!word.allKnown || word.lookalikes == 0 || !folds(word)) continue
            // One character for one, so the other words stay where they were counted.
            for (i in word.start until word.end) LETTERS[text[i]]?.let { out.setCharAt(i, it) }
        }
        return out.toString()
    }

    private fun wordsOf(text: String): List<Word> {
        val words = ArrayList<Word>()
        var i = 0
        while (i < text.length) {
            if (!partOfWord(text, i)) {
                i++
                continue
            }
            val start = i
            while (i < text.length && partOfWord(text, i)) i++
            words += read(text, start, i)
        }
        return words
    }

    /** A letter, a mark on one, or a sign that poses as a letter. Half of a pair counts: the maths letters stand among these. */
    private fun partOfWord(text: String, i: Int): Boolean {
        val c = text[i]
        if (c.code < 0x80) return c.isLetter()
        if (c in LETTERS) return true
        if (c.isSurrogate()) return codePointHolding(text, i).let { Character.isLetter(it) }
        return c.isLetter() || Character.getType(c) == Character.NON_SPACING_MARK.toInt()
    }

    private fun codePointHolding(text: String, i: Int): Int =
        if (text[i].isLowSurrogate() && i > 0) text.codePointAt(i - 1) else text.codePointAt(i)

    private fun read(text: String, start: Int, end: Int): Word {
        var allKnown = true
        var lookalikes = 0
        var latinLookalikes = 0
        var greekBeyondIpa = false
        var untwinned = false
        var turns = 0
        var wasLatin: Boolean? = null
        val families = HashSet<Pair<Family, UnicodeScript?>>()
        for (i in start until end) {
            val c = text[i]
            var latin = true
            if (c.code < 0x80) {
                if (c !in TWINNED) untwinned = true
            } else if (c in LETTERS) {
                lookalikes++
                val family = familyOf(c)
                if (family == null) {
                    latinLookalikes++
                    untwinned = true
                } else {
                    latin = false
                    families += family
                    if (family.first == Family.GREEK && c !in IPA_GREEK) greekBeyondIpa = true
                }
            } else {
                // Letters decorated in the other ways are plain ones by the time the copy is kept.
                if (!ClipPlainLetters.isDecorated(codePointHolding(text, i))) allKnown = false
                continue
            }
            if (wasLatin != null && wasLatin != latin) turns++
            wasLatin = latin
        }
        val kinds = families.mapTo(HashSet()) { it.first }
        val dressed = allKnown && lookalikes >= 2 && when {
            families.isEmpty() -> false
            // Two are not enough where a sign, a unit or a Chinese word could be meant: ∂ρ, µА.
            families.size >= 2 -> lookalikes >= 3 || kinds.all { it == Family.CYRILLIC || it == Family.OTHER }
            Family.CJK in kinds -> false
            Family.SYMBOL in kinds -> latinLookalikes > 0 && end - start >= 4
            Family.GREEK in kinds -> turns >= 2 && untwinned && greekBeyondIpa
            Family.CYRILLIC in kinds -> latinLookalikes > 0 || turns >= 2 && untwinned
            else -> latinLookalikes > 0 || turns >= 2
        }
        return Word(start, end, allKnown, lookalikes, dressed)
    }
}
