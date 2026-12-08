package com.wasimaster.wmkeyboard.core.input.rime

import com.wasimaster.wmkeyboard.core.input.composer.CjkConfig
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictionaries
import com.wasimaster.wmkeyboard.core.input.composer.CjkLearning
import com.wasimaster.wmkeyboard.core.input.composer.CompactPinyin
import com.wasimaster.wmkeyboard.core.input.composer.CompactPinyinComposer
import com.wasimaster.wmkeyboard.core.input.composer.CompactReadingBuffer
import com.wasimaster.wmkeyboard.core.input.composer.DoublePinyin
import com.wasimaster.wmkeyboard.core.input.composer.DoublePinyinScheme
import com.wasimaster.wmkeyboard.core.input.composer.PinyinCorrection
import com.wasimaster.wmkeyboard.core.input.composer.PinyinSyllables

/**
 * A composing buffer spelled in the keys a RIME schema reads, with the way
 * back: [bufferEnd]`[k]` is how many buffer characters the first `k` input
 * characters cover, any dropped characters right after them included (a
 * Jyutping tone digit goes with its syllable), and so any added ones (the
 * `'` after a picked T9 syllable).
 */
class RimeInput(val input: String, private val bufferEnd: IntArray) {

    /** Buffer characters covered by the first [inputChars] characters of [input]. */
    fun bufferChars(inputChars: Int): Int = bufferEnd[inputChars.coerceIn(0, bufferEnd.size - 1)]

    internal fun syllableEnd(bufferChars: Int): Int = bufferEnd.indexOfFirst { it == bufferChars }
}

/**
 * What the keyboard's layouts type, in the keys RIME's schemas expect.
 *
 * The layouts stay the ones the built-in composers use, so their keys are
 * what the user sees on screen: bopomofo on the Zhuyin board, radicals on
 * Cangjie, stroke glyphs on the stroke pad. RIME's schemas read the keys of a
 * desktop keyboard instead (bopomofo on the Dachen map, strokes as h s p n z),
 * so each character is mapped on the way in, one character to at most one.
 * The one addition is T9's: a syllable picked from the reading column sits
 * in the buffer as letters (`xi26`), and RIME's T9 schema spells every
 * syllable both in letters and in digits, mixed group by group, so `xi26`
 * would read as one syllable, `xiao`. A `'` after the picked letters keeps
 * them a syllable of their own: `xi'26` is 西安.
 */
object RimeKeys {
    private const val COMPACT_EXACT_LIMIT = 12
    private const val COMPACT_FUZZY_LIMIT = 4

    internal data class CompactInput(
        val keys: RimeInput,
        val preview: String,
        val rawPreview: String,
        val previewOffsets: IntArray,
        val rawPreviewOffsets: IntArray,
        val syllables: Map<Int, String>,
        private val completeReading: String,
        private val readingEnds: Map<Int, Int>,
        val exact: Boolean,
        val fuzzyCount: Int = 0,
        val abbreviated: Boolean = false,
    ) {
        val syllableCount: Int get() = readingEnds.size

        fun firstSyllableEnd(): Int? = readingEnds.keys.firstOrNull()?.takeIf { end ->
            readingThrough(end) == syllables.values.firstOrNull()
        }

        fun prefixEnd(syllableCount: Int): Int? = readingEnds.keys.elementAtOrNull(syllableCount - 1)?.takeIf { end ->
            syllables.size >= syllableCount && readingThrough(end) == syllables.values.take(syllableCount).joinToString("")
        }

        fun readingThrough(consumed: Int): String = completeReading.take(readingEnds[consumed] ?: 0)
    }

    private data class CompactStep(val start: Int, val edge: CompactPinyin.Edge)

    private data class CompactPath(
        val steps: List<CompactStep>,
        val reading: String,
        val cost: Double,
        val fuzzyCount: Int,
        val abbreviated: Boolean,
        val syllableWeight: Double,
    ) {
        val exact: Boolean get() = fuzzyCount == 0 && !abbreviated
    }

    /** Like T9, keep locked syllables and map each schema key back to the original buffer. */
    internal fun compactDoublePinyin(
        buffer: String, schema: String, rankedReadings: List<String> = emptyList(),
    ): List<CompactInput> {
        val scheme = when (schema) {
            "double_pinyin" -> DoublePinyinScheme.ZIRANMA
            "double_pinyin_flypy" -> DoublePinyinScheme.XIAOHE
            "double_pinyin_mspy" -> DoublePinyinScheme.MICROSOFT
            "double_pinyin_sogou" -> DoublePinyinScheme.SOGOU
            else -> DoublePinyinScheme.OFF
        }
        if (scheme == DoublePinyinScheme.OFF && schema.startsWith("double_pinyin")) return emptyList()
        val table = DoublePinyin.tableFor(scheme)
        val sourceTable = DoublePinyin.tableFor(CjkConfig.doublePinyin) ?: return emptyList()
        val inventory = PinyinSyllables.valid
        if (buffer.isEmpty() || buffer.length > 384 || inventory.isEmpty()) return emptyList()
        val codes = table?.let { PinyinCorrection.spellings(it, inventory) }
        val graph = CompactPinyinComposer.graph(buffer)
        val parts = CompactReadingBuffer.parts(buffer)
        val tapCount = parts.sumOf { part -> part.raw.count { it != '\'' } }
        val exactLimit = when {
            tapCount in 4..8 -> 24
            tapCount >= 9 -> 16
            else -> COMPACT_EXACT_LIMIT
        }
        val locked = parts.filter { it.reading != null }.associateBy { it.start }
        val learnedReadings = CjkLearning.store?.pickedPinyinReadings().orEmpty()
        val dictionary = CjkDictionaries.pinyin
        val syllableWeights = HashMap<String, Double>()
        val readingRanks = rankedReadings.withIndex().associate { (rank, reading) -> reading to rank }
        val prefixRanks = HashMap<String, Int>()
        for ((rank, reading) in rankedReadings.withIndex()) {
            for (end in 1 until reading.length) prefixRanks.putIfAbsent(reading.substring(0, end), rank)
        }
        fun learned(path: CompactPath, complete: Boolean): Boolean {
            if (path.abbreviated || path.reading.isEmpty() || learnedReadings.isEmpty()) return false
            val index = learnedReadings.binarySearch(path.reading)
            if (index >= 0 || !complete && learnedReadings.getOrNull(-index - 1)?.startsWith(path.reading) == true) {
                return true
            }
            val n = path.steps.size
            if (n >= 2) {
                for (len in 2..minOf(4, n)) {
                    val sub = buildString {
                        for (i in n - len until n) append(path.steps[i].edge.reading)
                    }
                    if (learnedReadings.binarySearch(sub) >= 0) return true
                }
            }
            return false
        }
        fun preferred(at: Int): Comparator<CompactPath> {
            val complete = at == buffer.length
            return compareByDescending<CompactPath> { it.exact }
                .thenByDescending { learned(it, complete) }
                .thenBy {
                    // Rank before pruning, including the prefixes of words that take several pairs.
                    minOf(readingRanks[it.reading] ?: Int.MAX_VALUE,
                        if (complete) Int.MAX_VALUE else prefixRanks[it.reading] ?: Int.MAX_VALUE)
                }
                .thenBy { it.cost }
                .thenByDescending { it.syllableWeight }
        }

        fun selectPaths(candidates: List<CompactPath>, at: Int): List<CompactPath> {
            val comp = preferred(at)
            val exactPaths = candidates.asSequence().filter { it.exact }.sortedWith(comp)
                .distinctBy { it.reading }.take(exactLimit).toList()
            val fuzzyPaths = if (CjkConfig.fuzzyPinyin) {
                val exactReadings = candidates.asSequence().filter { it.exact }.map { it.reading }.toHashSet()
                candidates.asSequence().filter { !it.exact && !it.abbreviated && it.reading !in exactReadings }
                    .sortedWith(compareByDescending<CompactPath> { learned(it, at == buffer.length) }
                        .thenBy { it.fuzzyCount }.then(comp))
                    .distinctBy { it.reading }.take(COMPACT_FUZZY_LIMIT).toList()
            } else emptyList()
            val abbrevCap = if (exactPaths.isEmpty() && fuzzyPaths.isEmpty()) 4 else 2
            val abbrevPaths = candidates.asSequence().filter { it.abbreviated }.sortedWith(comp)
                .distinctBy { it.reading }.take(abbrevCap).toList()
            return exactPaths + fuzzyPaths + abbrevPaths
        }

        val paths = Array(graph.size) { mutableListOf<CompactPath>() }
        paths[0] += CompactPath(emptyList(), "", 0.0, 0, false, 0.0)
        for (node in buffer.indices) {
            if (paths[node].isEmpty()) continue
            val start = (node until buffer.length).firstOrNull { buffer[it] != '\'' } ?: continue
            val group = CompactPinyin.letters(buffer[start])
            val repeated = buffer.getOrNull(start + 1) == buffer[start]
            for (path in selectPaths(paths[node], node)) {
                for (edge in graph[node]) {
                    if (codes != null && edge.reading !in codes) continue
                    val penalty = if (edge.abbreviated) 2.0 else 0.0
                    val literal = if (repeated && edge.reading == group && group.first() in "aeo") 0.25 else 0.0
                    val isFuzzy = !edge.abbreviated && edge.cost < 0.0
                    val weight = syllableWeights.getOrPut(edge.reading) {
                        kotlin.math.ln(1.0 + dictionary.bestFrequency(edge.reading, 1))
                    }
                    paths[edge.to] += CompactPath(
                        path.steps + CompactStep(start, edge), path.reading + edge.reading,
                        path.cost - edge.cost + penalty - literal,
                        path.fuzzyCount + if (isFuzzy) 1 else 0,
                        path.abbreviated || edge.abbreviated,
                        path.syllableWeight + weight,
                    )
                }
            }
        }
        return selectPaths(paths.last(), buffer.length).asSequence().map { path ->
            val spelling = StringBuilder()
            val preview = StringBuilder()
            val rawPreview = StringBuilder()
            val previewOffsets = IntArray(buffer.length + 1)
            val rawPreviewOffsets = IntArray(buffer.length + 1)
            val syllables = mutableMapOf<Int, String>()
            val readingEnds = mutableMapOf<Int, Int>()
            val reading = StringBuilder()
            val ends = mutableListOf(0)
            var previousEnd = 0
            for ((start, edge) in path.steps) {
                if (spelling.isNotEmpty()) {
                    spelling.append('\'')
                    ends += previousEnd
                }
                val raw = locked[start]?.raw ?: buffer.substring(start, edge.to).trimEnd('\'')
                val physicalCode = if (raw.length == 2) {
                    CompactPinyin.doubleCode(raw[0], raw[1], edge.reading, sourceTable, inventory)
                } else null
                val options = codes?.getValue(edge.reading)
                val code = options?.firstOrNull { option ->
                    option == physicalCode || (edge.abbreviated && option.first() in CompactPinyin.letters(raw[0]))
                } ?: options?.first() ?: edge.reading
                spelling.append(code)
                repeat(code.length - 1) { ends += previousEnd }
                ends += edge.to
                for (position in previousEnd until edge.to) {
                    val inside = if (start in locked) 0 else (position - start).coerceIn(0, maxOf(0, raw.length - 1))
                    previewOffsets[position] = preview.length + inside
                    rawPreviewOffsets[position] = rawPreview.length + inside
                }
                val literal = CompactPinyin.literal(raw)
                preview.append(if (edge.abbreviated) literal else edge.reading)
                rawPreview.append(physicalCode ?: literal)
                previewOffsets[edge.to] = preview.length
                rawPreviewOffsets[edge.to] = rawPreview.length
                if (!edge.abbreviated) syllables[start] = edge.reading
                reading.append(edge.reading)
                readingEnds[edge.to] = reading.length
                previousEnd = edge.to
            }
            CompactInput(RimeInput(spelling.toString(), ends.toIntArray()), preview.toString(), rawPreview.toString(),
                previewOffsets, rawPreviewOffsets, syllables, reading.toString(), readingEnds,
                path.exact, path.fuzzyCount, path.abbreviated)
        }.distinctBy { it.keys.input }.take(exactLimit + COMPACT_FUZZY_LIMIT + 2).toList()
    }

    /** The standard Dachen (大千) map, as RIME's bopomofo schema spells it. */
    private val DACHEN: Map<Char, Char> = mapOf(
        'ㄅ' to '1', 'ㄆ' to 'q', 'ㄇ' to 'a', 'ㄈ' to 'z', 'ㄉ' to '2', 'ㄊ' to 'w', 'ㄋ' to 's', 'ㄌ' to 'x',
        'ㄍ' to 'e', 'ㄎ' to 'd', 'ㄏ' to 'c', 'ㄐ' to 'r', 'ㄑ' to 'f', 'ㄒ' to 'v', 'ㄓ' to '5', 'ㄔ' to 't',
        'ㄕ' to 'g', 'ㄖ' to 'b', 'ㄗ' to 'y', 'ㄘ' to 'h', 'ㄙ' to 'n', 'ㄧ' to 'u', 'ㄨ' to 'j', 'ㄩ' to 'm',
        'ㄚ' to '8', 'ㄛ' to 'i', 'ㄜ' to 'k', 'ㄝ' to ',', 'ㄞ' to '9', 'ㄟ' to 'o', 'ㄠ' to 'l', 'ㄡ' to '.',
        'ㄢ' to '0', 'ㄣ' to 'p', 'ㄤ' to ';', 'ㄥ' to '/', 'ㄦ' to '-',
        'ˇ' to '3', 'ˋ' to '4', 'ˊ' to '6', '˙' to '7',
    )

    /** Cangjie radicals as printed on the keys, to their letters. */
    private val CANGJIE: Map<Char, Char> = mapOf(
        '日' to 'a', '月' to 'b', '金' to 'c', '木' to 'd', '水' to 'e', '火' to 'f', '土' to 'g', '竹' to 'h',
        '戈' to 'i', '十' to 'j', '大' to 'k', '中' to 'l', '一' to 'm', '弓' to 'n', '人' to 'o', '心' to 'p',
        '手' to 'q', '口' to 'r', '尸' to 's', '廿' to 't', '山' to 'u', '女' to 'v', '田' to 'w', '難' to 'x',
        '卜' to 'y',
    )

    /** Stroke glyphs and the stroke pad's digits, to RIME's h s p n z. */
    private val STROKE: Map<Char, Char> = mapOf(
        '一' to 'h', '丨' to 's', '丿' to 'p', '丶' to 'n', '乙' to 'z',
        '1' to 'h', '2' to 's', '3' to 'p', '4' to 'n', '5' to 'z',
        'h' to 'h', 's' to 's', 'p' to 'p', 'n' to 'n', 'z' to 'z', 'd' to 'n',
    )

    /** [buffer] in [method]'s RIME keys. */
    fun translate(method: RimeMethod, buffer: String): RimeInput {
        val input = StringBuilder(buffer.length)
        // Room for a `'` after every buffer character, which T9 can add.
        val ends = IntArray(2 * buffer.length + 1)
        var kept = 0
        for ((i, c) in buffer.withIndex()) {
            val key: Char? = when (method) {
                RimeMethod.PINYIN, RimeMethod.T9_PINYIN -> c.lowercaseChar()
                // RIME's jyut6ping3 reads no tone digits (its dictionary is
                // toneless, as the built-in one is), so they are dropped and
                // ride along with the syllable they follow.
                RimeMethod.JYUTPING -> c.lowercaseChar().takeUnless { it in '0'..'9' }
                RimeMethod.ZHUYIN -> DACHEN[c] ?: c.lowercaseChar()
                RimeMethod.CANGJIE -> CANGJIE[c] ?: c.lowercaseChar()
                // The wildcard stroke has no RIME counterpart.
                RimeMethod.STROKE -> STROKE[c.lowercaseChar()]
            }
            if (key != null) {
                input.append(key)
                kept++
            }
            if (method == RimeMethod.T9_PINYIN && c.isLetter() && buffer.getOrNull(i + 1)?.isDigit() == true) {
                ends[kept] = i + 1
                input.append('\'')
                kept++
            }
            ends[kept] = i + 1
        }
        return RimeInput(input.toString(), ends.copyOf(kept + 1))
    }
}
