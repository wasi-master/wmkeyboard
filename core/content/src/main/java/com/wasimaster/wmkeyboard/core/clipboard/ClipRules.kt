package com.wasimaster.wmkeyboard.core.clipboard

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * One rule that tidies a copy before the history keeps it (#612): every match
 * of [pattern], a case-insensitive regular expression, is replaced with
 * [replacement]. An empty replacement removes the match, which is what most
 * rules are for: `https?://(www\.)?` takes the front off every address.
 * [replacement] may name the pattern's groups (`$1`) to add to a match
 * instead of only taking from it.
 */
@Serializable
data class ClipCopyRule(
    val pattern: String,
    val replacement: String = "",
    val enabled: Boolean = true,
)

/**
 * Decorated Unicode letters back to the plain ones they stand for (#612): the
 * bold, italic, script and double-struck alphabets chat apps and bio
 * generators type with, full-width forms, circled and squared letters, small
 * capitals, and the combining strokes that fake strikethrough and underline.
 * Pasted as they are, they read as noise to a search box and to a screen
 * reader, and sometimes as boxes.
 *
 * Most of these letters are only ever decoration, so they fold wherever they
 * stand. Three kinds are also real writing, and fold only where a copy shows
 * they are dressing:
 * - Raised and lowered letters are IPA too (`pʰ`, `kʷ`) and maths (`2ⁿ`,
 *   `xₙ`). They fold in a word spelled with them, not beside an ordinary
 *   letter or as a lone letter after a digit.
 * - The small capitals IPA has (`ɪ`, `ʀ`, `ʟ` …) fold in a word of small
 *   capitals, not among ordinary letters: `sɪt` stays.
 * - Old Italic letters (`𐌀𐌁𐌂`) are Etruscan and its neighbours. Generators
 *   borrow the ones that look like Latin capitals, and fill the gaps from
 *   other alphabets that happen to look right: `𐌀𐌄𐌆𐌏Ⳙ` ends in a Coptic
 *   letter. Real text never puts two alphabets in one word, so one such word
 *   in a copy marks its Old Italic letters as dressing, and they all fold.
 *   With no such word, or with an Old Italic letter that looks like no
 *   capital, the copy is left alone. The borrowed letters (Coptic, Cherokee,
 *   Gothic …) fold only inside a word with an Old Italic one. The user can
 *   have every Old Italic letter that looks like a capital fold instead,
 *   real text or not ([CopyTidy.OLD_ITALIC]).
 *
 * Whole alphabets that only pose as Latin, Greek and Cyrillic first of all,
 * are [ClipLookalikes]' part.
 */
object ClipPlainLetters {

    /** The small capitals IPA also uses, which fold only in a word of small capitals. */
    private const val IPA_SMALL_CAPS = "ʙɢʜɪʟɴʀʏ"

    /** What a small capitals generator leaves as it is: letters with no small capital of their own, and ǫ for q. */
    private const val SMALL_CAP_FILLERS = "sSxXqQǫ"

    /**
     * The Old Italic letters that look like a Latin capital, by what they look
     * like, not by the sound they stood for: 𐌆 is drawn as an I with bars.
     */
    private val OLD_ITALIC: Map<Int, Char> = mapOf(
        0x10300 to 'A', 0x10301 to 'B', 0x10302 to 'C', 0x10303 to 'D', 0x10304 to 'E', 0x10305 to 'F',
        0x10306 to 'I', 0x10307 to 'H', 0x10309 to 'I', 0x1030A to 'K', 0x1030B to 'L', 0x1030C to 'M',
        0x1030D to 'N', 0x1030F to 'O', 0x10310 to 'P', 0x10312 to 'Q', 0x10313 to 'R', 0x10314 to 'S',
        0x10315 to 'T', 0x10316 to 'V', 0x10317 to 'X', 0x10319 to 'Y',
    )

    /** What generators fill the gaps in [OLD_ITALIC] with, from other alphabets. */
    private val OLD_ITALIC_FILLERS: Map<Int, Char> = mapOf(
        // Coptic, Cherokee, Gothic, Carian, Canadian syllabics and two rare Latin letters.
        0x2CD8 to 'U', 0x2CD9 to 'U',
        0x13F5 to 'G', 0x13AB to 'J', 0x13DD to 'J', 0x13D4 to 'W', 0x13B3 to 'W',
        0x10335 to 'U', 0x102C5 to 'H', 0x102C4 to 'X', 0x1553 to 'V',
        0xA74A to 'O', 0x2C7F to 'Z',
    )

    private const val OLD_ITALIC_FIRST = 0x10300
    private const val OLD_ITALIC_LAST = 0x1032F

    /** Nothing below this, the start of the IPA letters, is ever decoration. */
    private const val FIRST_DECORATED = 0x0250

    /** The cent sign, the first character [forSearch] reads as something else. */
    private const val FIRST_FOR_SEARCH = 0x00A2

    /** Small capitals have no compatibility mapping, so they are listed. */
    private val SMALL_CAPS: Map<Char, Char> = mapOf(
        'ᴀ' to 'a', 'ʙ' to 'b', 'ᴄ' to 'c', 'ᴅ' to 'd', 'ᴇ' to 'e', 'ꜰ' to 'f', 'ɢ' to 'g',
        'ʜ' to 'h', 'ɪ' to 'i', 'ᴊ' to 'j', 'ᴋ' to 'k', 'ʟ' to 'l', 'ᴍ' to 'm', 'ɴ' to 'n',
        'ᴏ' to 'o', 'ᴘ' to 'p', 'ʀ' to 'r', 'ꜱ' to 's', 'ᴛ' to 't', 'ᴜ' to 'u', 'ᴠ' to 'v',
        'ᴡ' to 'w', 'ʏ' to 'y', 'ᴢ' to 'z',
    )

    /** Combining marks laid over each letter to fake a line through or under it. */
    private fun isOverlayMark(cp: Int): Boolean = cp in 0x0332..0x0338 || cp == 0x0305 || cp == 0x035F

    /**
     * One word of a copy, from [start] to [end] in UTF-16 units, and how many
     * letters of each kind it has. A digit ends a word, so the `ˢᵗ` of `1ˢᵗ`
     * is one of its own.
     */
    private class Word(val start: Int) {
        var end = start
        var raised = 0
        var smallCaps = 0
        var ipaSmallCaps = 0
        var oldItalic = 0
        var oldItalicFillers = 0

        /** Ordinary letters, whatever their script. */
        var ordinary = 0

        /** [ordinary] letters a small capitals generator leaves as they are. */
        var smallCapFillers = 0

        /** [ordinary] letters that are plain a to z, either case. */
        var latin = 0
        var startsRaised = false
        var afterDigit = false

        /** Spelled with raised or lowered letters: all of it, or most of it from its first letter. */
        val isRaised: Boolean
            get() = raised >= 2 && ordinary == 0 || startsRaised && raised >= 3 && raised > ordinary

        /** Spelled with small capitals, two at least or one that IPA does not have. */
        val isSmallCaps: Boolean
            get() = smallCaps > 0 || ipaSmallCaps >= 2 && ordinary == smallCapFillers

        /** Two alphabets in one word: the Old Italic letters in it are there for their looks. */
        val mixesOldItalic: Boolean
            get() = oldItalic > 0 && (oldItalicFillers > 0 || latin > 0)
    }

    /**
     * [copy] with its decorated letters made plain; the same string when it
     * has none. [everyOldItalic] folds the Old Italic letters in any copy.
     */
    fun plain(copy: String, everyOldItalic: Boolean = false): String {
        if (copy.none { it.code >= FIRST_DECORATED }) return copy
        val text = ClipLookalikes.fold(copy)
        val words = wordsOf(text)
        // A lone letter, or a word only partly dressed up, counts only beside a whole one.
        val raisedCopy = words.any { it.isRaised }
        val smallCapsCopy = words.any { it.isSmallCaps }
        val oldItalicCopy = everyOldItalic || words.any { it.mixesOldItalic } && onlyLookalikeOldItalic(text)
        val out = StringBuilder(text.length)
        var changed = false
        var next = 0
        var i = 0
        while (i < text.length) {
            while (next < words.size && words[next].end <= i) next++
            val word = words.getOrNull(next)?.takeIf { i >= it.start }
            val cp = text.codePointAt(i)
            i += Character.charCount(cp)
            val mapped = when {
                cp in OLD_ITALIC -> if (oldItalicCopy) OLD_ITALIC.getValue(cp).toString() else null
                cp in OLD_ITALIC_FILLERS ->
                    if (oldItalicCopy && word != null && word.oldItalic > 0) OLD_ITALIC_FILLERS.getValue(cp).toString() else null
                isIpaSmallCap(cp) -> {
                    val lone = word != null && word.ipaSmallCaps == 1 && word.ordinary == word.smallCapFillers
                    if (word != null && (word.isSmallCaps || smallCapsCopy && lone)) map(cp) else null
                }
                isModifierLetterBlock(cp) -> {
                    // The generator leaves the letters with no raised form (q, or most
                    // consonants lowered) as they are: wₒᵣₗd beside ₕₑₗₗₒ.
                    val mostly = word != null && word.raised > word.ordinary && !(word.raised == 1 && word.afterDigit)
                    if (word != null && (word.isRaised || raisedCopy && mostly)) map(cp) else null
                }
                else -> map(cp)
            }
            if (mapped == null) {
                out.appendCodePoint(cp)
            } else {
                out.append(mapped)
                changed = true
            }
        }
        return if (changed) out.toString() else text
    }

    /**
     * [text] as the clipboard's search reads it: decorated and lookalike
     * letters plain, so a clip written in them is found by typing what it
     * says, and curly quotes straight. Nothing is stored this way.
     */
    fun forSearch(text: String): String {
        if (text.none { it.code >= FIRST_FOR_SEARCH }) return text
        val quotes = text.map {
            when (it) {
                '\u2018', '\u2019', '\u02BC' -> '\''
                '\u201C', '\u201D' -> '"'
                else -> it
            }
        }.joinToString("")
        return plain(ClipLookalikes.foldForSearch(quotes), everyOldItalic = true)
    }

    /** Whether [cp] is a letter this object makes plain wherever a word is written in it. */
    internal fun isDecorated(cp: Int): Boolean = map(cp) != null

    /** The words of [text], each with its letters counted; see [Word]. */
    private fun wordsOf(text: String): List<Word> {
        val words = ArrayList<Word>()
        var word: Word? = null
        var digitBefore = false
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val size = Character.charCount(cp)
            val letter = Character.isLetter(cp)
            val mark = isOverlayMark(cp) || Character.getType(cp) == Character.NON_SPACING_MARK.toInt()
            if (letter || (mark && word != null)) {
                val at = word ?: Word(i).also {
                    it.afterDigit = digitBefore
                    word = it
                    words += it
                }
                if (letter) count(at, cp, first = at.start == i)
                at.end = i + size
            } else {
                word = null
            }
            if (!mark) digitBefore = Character.isDigit(cp)
            i += size
        }
        return words
    }

    private fun count(word: Word, cp: Int, first: Boolean) {
        when {
            cp in OLD_ITALIC_FIRST..OLD_ITALIC_LAST -> word.oldItalic++
            cp in OLD_ITALIC_FILLERS -> word.oldItalicFillers++
            isIpaSmallCap(cp) -> word.ipaSmallCaps++
            cp <= 0xFFFF && cp.toChar() in SMALL_CAPS -> word.smallCaps++
            isModifierLetterBlock(cp) && modifierLetter(cp) != null -> {
                word.raised++
                if (first) word.startsRaised = true
            }
            // Math letters, full width and the rest are decoration themselves.
            cp >= FIRST_DECORATED && map(cp) != null -> Unit
            else -> {
                word.ordinary++
                if (cp <= 0xFFFF && (cp.toChar() in SMALL_CAP_FILLERS || cp.toChar() in 'A'..'Z')) word.smallCapFillers++
                if (cp < 0x80) word.latin++
            }
        }
    }

    /** Every Old Italic letter in [text] looks like a capital; one that does not is only ever real writing. */
    private fun onlyLookalikeOldItalic(text: String): Boolean {
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            i += Character.charCount(cp)
            if (cp in OLD_ITALIC_FIRST..OLD_ITALIC_LAST && cp !in OLD_ITALIC) return false
        }
        return true
    }

    private fun isIpaSmallCap(cp: Int): Boolean = cp <= 0xFFFF && cp.toChar() in IPA_SMALL_CAPS

    /** What [cp] becomes on its own, or null to keep it as it is. */
    private fun map(cp: Int): String? {
        if (isOverlayMark(cp)) return ""
        if (cp <= 0xFFFF) SMALL_CAPS[cp.toChar()]?.let { return it.toString() }
        // Negative circled and squared capitals have no compatibility mapping.
        if (cp in 0x1F150..0x1F169) return ('A' + (cp - 0x1F150)).toString()
        if (cp in 0x1F170..0x1F189) return ('A' + (cp - 0x1F170)).toString()
        if (isModifierLetterBlock(cp)) return modifierLetter(cp)
        val decorated = cp in 0x1D400..0x1D7FF || cp in 0xFF01..0xFF5E || cp in 0x2460..0x24FF ||
            cp in 0x1F100..0x1F149 || cp in 0x2100..0x214F
        if (!decorated) return null
        val folded = java.text.Normalizer.normalize(String(Character.toChars(cp)), java.text.Normalizer.Form.NFKC)
        // The letterlike block also holds ℃, № and ™, which are symbols of
        // their own rather than dressed-up letters: only a single letter or
        // digit counts there.
        if (cp in 0x2100..0x214F && !(folded.length == 1 && folded[0].isLetterOrDigit())) return null
        return folded.takeIf { it != String(Character.toChars(cp)) }
    }

    /**
     * The blocks the superscript and subscript letters live in: ʰ ʷ ˢ, ᴬ ᵃ ᵉ
     * ᵒ ᵘ, ᶜ ᶠ ᶻ, ⁱ ⁿ ₐ ₑ ₒ, ⱼ. "Tiny text" generators spell with them, and a
     * search box reads ᵗⁱⁿʸ as nothing (#612).
     */
    private fun isModifierLetterBlock(cp: Int): Boolean =
        cp in 0x02B0..0x02FF || cp in 0x1D2C..0x1D6A || cp == 0x1D78 || cp in 0x1D9B..0x1DBF ||
            cp in 0x2070..0x209F || cp in 0x2C7C..0x2C7D

    /**
     * The plain letter a raised or lowered one stands for, or null. Only a
     * letter: the digits and signs beside them (x², H₂O, ⁺) say something a
     * plain 2 does not, and the accents in the same block (˘, ˜) fold to a
     * space and a mark rather than a letter.
     */
    private fun modifierLetter(cp: Int): String? {
        val own = String(Character.toChars(cp))
        val folded = java.text.Normalizer.normalize(own, java.text.Normalizer.Form.NFKC)
        if (folded == own || folded.codePointCount(0, folded.length) != 1) return null
        return folded.takeIf { Character.isLetter(it.codePointAt(0)) }
    }
}

/**
 * One of the user's own detects (#612): every match of [pattern], a
 * case-insensitive regular expression, is a part of a clip the panel offers
 * on its own, like a link or a phone number, under [name]. `#\d+` lifts the
 * issue numbers out of `active issues: #612 #1354`, `@\w+` the handles out of
 * `shortcuts @gif_3, @calc`.
 */
@Serializable
data class ClipDetect(
    val name: String,
    val pattern: String,
    val enabled: Boolean = true,
)

/** A [ClipDetect] that is on, with its pattern compiled once. */
class CompiledClipDetect(val name: String, val regex: Regex)

/** Compiles and stores the user's [ClipDetect]s. */
object ClipDetects {

    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(ClipDetect.serializer())

    /** [detect]'s pattern compiled, or null while it does not compile, is empty, or matches nothing at all. */
    fun compile(detect: ClipDetect): Regex? =
        detect.pattern.takeIf { it.isNotEmpty() }
            ?.let { runCatching { Regex(it, RegexOption.IGNORE_CASE) }.getOrNull() }
            // A pattern that matches the empty string would mark every gap between letters.
            ?.takeIf { it.matchEntire("") == null }

    /** The detects that are on and compile, in the order listed. */
    fun compileAll(detects: List<ClipDetect>): List<CompiledClipDetect> =
        detects.mapNotNull { detect ->
            if (!detect.enabled) return@mapNotNull null
            val regex = compile(detect) ?: return@mapNotNull null
            CompiledClipDetect(detect.name.ifBlank { detect.pattern }, regex)
        }

    fun encode(detects: List<ClipDetect>): String = json.encodeToString(serializer, detects)

    /** The detects [stored] holds; empty for nothing stored or a string that does not parse. */
    fun decode(stored: String?): List<ClipDetect> =
        stored?.takeIf { it.isNotBlank() }
            ?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }
            .orEmpty()
}

/** Applies [ClipCopyRule]s to copied text, and stores them as one string. */
object ClipCopyRules {

    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(ClipCopyRule.serializer())

    /** [rule]'s pattern compiled, or null while it does not compile or is empty. */
    fun compile(rule: ClipCopyRule): Regex? =
        rule.pattern.takeIf { it.isNotEmpty() }
            ?.let { runCatching { Regex(it, RegexOption.IGNORE_CASE) }.getOrNull() }

    /**
     * [text] with every enabled rule applied in order, each to what the one
     * before it left. A rule that does not compile, or whose replacement names
     * a group the pattern does not have, is skipped rather than failing the
     * copy. The result is trimmed, so a rule that removes the front of a clip
     * does not leave the space that stood after it.
     */
    fun apply(text: String, rules: List<ClipCopyRule>): String {
        var out = text
        for (rule in rules) {
            if (!rule.enabled) continue
            val regex = compile(rule) ?: continue
            out = runCatching { regex.replace(out, rule.replacement) }.getOrDefault(out)
        }
        return if (out == text) text else out.trim()
    }

    fun encode(rules: List<ClipCopyRule>): String = json.encodeToString(serializer, rules)

    /** The rules [stored] holds; empty for nothing stored or a string that does not parse. */
    fun decode(stored: String?): List<ClipCopyRule> =
        stored?.takeIf { it.isNotBlank() }
            ?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }
            .orEmpty()
}

/**
 * Several clips joined into one (#612).
 *
 * Plainly, the clips' texts with [joiner] between them. With a pattern, a
 * regular expression, each clip gives only the first part of it that
 * matches, and a clip with no match is left out. A template then says what
 * each match becomes, `$1` standing for the pattern's first group; without
 * one the whole match is kept. The prefix goes in front of the lot, and may
 * name the first clip's groups too, so a rule can say whose links these are
 * once: prefix `$1: github.com`, pattern `github\.com/([^/]+)(/[^/]+)`,
 * template `/$1$2` and joiner `; ` turn two of one owner's GitHub links into
 * `wasi-master: github.com/wasi-master/wmkeyboard; /wasi-master/wmkeyboard-addon-repository`.
 */
object ClipCombine {

    /**
     * The joined text, or null when there is nothing to join: no clip had a
     * match, or [append] is not a pattern that compiles. See [ClipCombine].
     */
    fun combine(
        texts: List<String>,
        joiner: String,
        base: String = "",
        append: String = "",
        template: String = "",
        /** The pattern must match a clip's whole text (#612); a clip it does not is left out. */
        whole: Boolean = false,
    ): String? {
        if (append.isEmpty()) {
            val kept = texts.filter { it.isNotEmpty() }
            if (kept.isEmpty()) return null
            return base + kept.joinToString(joiner)
        }
        val pattern = appendPattern(append) ?: return null
        val matches = texts.mapNotNull { if (whole) pattern.matchEntire(it) else pattern.find(it) }
        val parts = matches.map { match -> if (template.isEmpty()) match.value else expand(template, match) }
            .filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val prefix = if ('$' in base) expand(base, matches.first()) else base
        return prefix + parts.joinToString(joiner)
    }

    /**
     * What each clip gives, for the preview of the clips being joined: the
     * range of its text the pattern matched, or null for a clip it misses.
     * Every clip's whole text without a pattern.
     */
    fun matchedRanges(texts: List<String>, append: String, whole: Boolean = false): List<IntRange?> {
        if (append.isEmpty()) return texts.map { it.indices }
        val pattern = appendPattern(append) ?: return texts.map { null }
        return texts.map { text -> (if (whole) pattern.matchEntire(text) else pattern.find(text))?.range }
    }

    /**
     * [append] compiled, or null when it does not compile. Case counts here,
     * as it always has; a count written `{2, 5}` is read as `{2,5}` (#612).
     */
    fun appendPattern(append: String): Regex? = clipPattern(append, ignoreCase = false, dotAll = false)

    /**
     * [template] with `$0` to `$9` (or `${12}`) replaced by [match]'s groups,
     * a group that took no part as nothing. A backslash keeps the character
     * after it as it is, so `\$` is a dollar sign.
     */
    fun expand(template: String, match: MatchResult): String {
        val out = StringBuilder(template.length)
        var i = 0
        while (i < template.length) {
            val c = template[i]
            val next = template.getOrNull(i + 1)
            when {
                c == '\\' && next != null -> {
                    out.append(next)
                    i += 2
                }
                c == '$' && next == '{' -> {
                    val close = template.indexOf('}', i + 2)
                    val group = if (close > 0) template.substring(i + 2, close).toIntOrNull() else null
                    if (group == null) {
                        out.append(c)
                        i++
                    } else {
                        out.append(match.groupValues.getOrNull(group).orEmpty())
                        i = close + 1
                    }
                }
                c == '$' && next != null && next.isDigit() -> {
                    out.append(match.groupValues.getOrNull(next.digitToInt()).orEmpty())
                    i += 2
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }
}
