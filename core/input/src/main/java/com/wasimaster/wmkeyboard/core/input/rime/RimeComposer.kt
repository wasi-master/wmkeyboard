package com.wasimaster.wmkeyboard.core.input.rime

import com.wasimaster.wmkeyboard.core.input.composer.CjkConfig
import com.wasimaster.wmkeyboard.core.input.composer.CjkContext
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictionaries
import com.wasimaster.wmkeyboard.core.input.composer.CjkLearning
import com.wasimaster.wmkeyboard.core.input.composer.CompactPinyin
import com.wasimaster.wmkeyboard.core.input.composer.CompactPinyinComposer
import com.wasimaster.wmkeyboard.core.input.composer.CompactReadingBuffer
import com.wasimaster.wmkeyboard.core.input.composer.Composer
import com.wasimaster.wmkeyboard.core.input.composer.DoublePinyin
import com.wasimaster.wmkeyboard.core.input.composer.HanVariant
import com.wasimaster.wmkeyboard.core.input.composer.PinyinComposer
import com.wasimaster.wmkeyboard.core.input.composer.PinyinCorrection
import com.wasimaster.wmkeyboard.core.input.composer.PinyinReranker
import com.wasimaster.wmkeyboard.core.input.composer.PinyinSpellings
import com.wasimaster.wmkeyboard.core.input.composer.PinyinSyllables
import com.wasimaster.wmkeyboard.core.input.composer.T9Pinyin

/**
 * The letter that carries on a candidate's reading, from the spelling RIME
 * hints for it (`xi an` for 西安). Null when [buffer] does not spell that far.
 */
internal fun commentNextLetter(comment: String, buffer: String): Char? {
    val syllables = comment.split(' ').filter { it.isNotEmpty() }
    // Only a plain spelling: another schema's comment is a gloss, and a gloss
    // would put a word over a key its reading does not reach.
    if (syllables.isEmpty() || syllables.any { s -> s.any { it !in 'a'..'z' } }) return null
    val reading = syllables.joinToString("")
    val typed = buffer.filter { it.isLetter() }.lowercase()
    return if (reading.startsWith(typed)) reading.getOrNull(typed.length) else null
}

/**
 * A Chinese conversion composer backed by librime: the candidates, their
 * spans and the learning are RIME's, under [schema].
 *
 * Everything about *keys* comes from [base], the built-in composer the layout
 * asked for: which characters the buffer admits, whether digits start it,
 * what the composing region shows, what Enter writes, what backspace takes.
 * The layout is unchanged, so its keys must keep behaving exactly as they
 * did; only the conversion is RIME's. When RIME cannot answer (a deploy is
 * running, the library was dropped), [base] converts instead, so the
 * keyboard never stops typing Chinese.
 *
 * The prefix-commit contract holds by construction: a candidate's span is
 * the end RIME's own menu gives it, mapped back through [RimeKeys] to buffer
 * characters, and indexed by position, never by text. RIME's Simplified and
 * Traditional switches run inside its menu ([RimeOptions]). The one rewrite
 * after that is the region's character forms ([HanVariant.localize]), since not
 * every schema has a switch for them; it keeps each candidate's span.
 *
 * On the 9-key pad the syllable column is [base]'s, since what a digit run
 * can spell is the keypad's business, but led by the syllable RIME's own
 * first candidate reads there, and the composing region shows RIME's
 * spelling, so the column, the region and the strip agree.
 *
 * RIME has no 联想 of its own (librime-predict keys on the exact text of the
 * last commit, and RIME commits whole phrases), so after a commit [predictor]
 * answers: the built-in Mandarin one, over the word pairs and the user's own
 * habits, whichever schema typed the text.
 */
class RimeComposer internal constructor(
    val base: Composer,
    val schema: String,
    private val method: RimeMethod,
    private val options: () -> RimeOptions,
    /** What follows a commit (联想); null where nothing predicts (Cantonese). */
    private val predictor: Composer? = null,
    private val compactMenus: (String, RimeOptions, List<String>, Int) -> List<Pair<String, RimeRuntime.Menu>> =
        RimeRuntime::completionMenus,
) : Composer {

    private class Ranked(
        val key: String,
        val generation: Int,
        val texts: List<String>,
        /** Buffer characters each candidate consumes; null when [base] ranked it. */
        val consumed: IntArray?,
        /** Each candidate's spelling as RIME hints it (`xi an`), or empty; null when [base] ranked it. */
        val comments: List<String>?,
        /** RIME positions, or minus one minus the built-in position for an added fallback. */
        val menuIndex: IntArray? = null,
        /** An extended spelling submitted to RIME for a still-unfinished reading. */
        val completedInputs: Map<Int, String> = emptyMap(),
        val compactInputs: Map<Int, RimeKeys.CompactInput> = emptyMap(),
        val compactBuffer: String? = null,
        val compactSources: List<String> = emptyList(),
        val compactDictionaryFallbacks: Set<Int> = emptySet(),
    ) {
        val modelSnapshot: List<*> by lazy {
            listOf(key, generation, texts, consumed?.toList(), comments, menuIndex?.toList(), completedInputs,
                compactInputs.mapValues { it.value.keys.input to it.value.exact }, compactDictionaryFallbacks)
        }

        fun withOrder(order: List<Int>): Ranked = Ranked(
                key,
                generation,
                order.map { texts[it] },
                consumed?.let { spans -> IntArray(order.size) { spans[order[it]] } },
                comments?.let { hints -> order.map { hints[it] } },
                menuIndex?.let { positions -> IntArray(order.size) { positions[order[it]] } },
                order.mapIndexedNotNull { index, original ->
                    completedInputs[original]?.let { index to it }
                }.toMap(),
                order.mapIndexedNotNull { index, original ->
                    compactInputs[original]?.let { index to it }
                }.toMap(),
                compactBuffer,
                if (compactSources.isEmpty()) emptyList() else order.map { compactSources[it] },
                order.indices.filterTo(mutableSetOf()) { order[it] in compactDictionaryFallbacks },
            )
    }

    @Volatile private var last: Ranked? = null

    override val isTransliterating: Boolean get() = base.isTransliterating
    override val resumesComposedText: Boolean get() = base.resumesComposedText
    override fun resumeBuffer(text: String): String? = base.resumeBuffer(text)
    override fun backspaceBuffer(buffer: String): String = base.backspaceBuffer(buffer)
    override fun backspaceReading(buffer: String, caret: Int): Pair<String, Int> =
        base.backspaceReading(buffer, caret)
    override fun deleteLength(before: CharSequence): Int = base.deleteLength(before)
    override val isRomanBuffer: Boolean get() = base.isRomanBuffer
    override val bufferDigits: Boolean get() = base.bufferDigits
    override val digitsStartBuffer: Boolean get() = base.digitsStartBuffer
    override val spaceEndsMultitap: Boolean get() = base.spaceEndsMultitap
    override fun bufferKey(text: String, letters: String?): String = base.bufferKey(text, letters)
    override fun buffersChar(c: Char): Boolean = base.buffersChar(c)
    override fun buffersChar(c: Char, composing: CharSequence): Boolean = base.buffersChar(c, composing)
    override val glideKeys: Set<Int> get() = base.glideKeys
    override val glidesPinyinReadings: Boolean get() = base.glidesPinyinReadings
    override fun glideBuffer(reading: String): String = base.glideBuffer(reading)
    override val isConversion: Boolean get() = true
    override val keepsUnconvertedReading: Boolean get() = base.keepsUnconvertedReading

    /** Not on the 9-key pad, which shows RIME's spelling rather than the keys. */
    override val editsReadingInPlace: Boolean get() = method != RimeMethod.T9_PINYIN && base.editsReadingInPlace
    override fun previewOffset(buffer: String, index: Int): Int {
        val path = compactPreviewPath(buffer, 0)
        val offsets = if (CjkConfig.doublePinyinRawLetters) path?.rawPreviewOffsets else path?.previewOffsets
        return offsets?.get(index.coerceIn(0, buffer.length))
            ?: if (editsReadingInPlace) base.previewOffset(buffer, index) else super.previewOffset(buffer, index)
    }

    override fun bufferIndex(buffer: String, offset: Int): Int {
        if (compactPreviewPath(buffer, 0) == null) {
            return if (editsReadingInPlace) base.bufferIndex(buffer, offset) else super.bufferIndex(buffer, offset)
        }
        val stops = CompactPinyinComposer.readingStops(buffer)
        val index = stops.indexOfLast { previewOffset(buffer, it) <= offset }.coerceAtLeast(0)
        val stop = stops[index]
        val next = stops.getOrNull(index + 1) ?: return stop
        return if (CjkConfig.doublePinyinSyllableDelete && next > stop + 1 && offset > previewOffset(buffer, stop)) next else stop
    }
    override fun moveReadingIndex(buffer: String, index: Int, delta: Int): Int =
        base.moveReadingIndex(buffer, index, delta)
    override val readsLatinLetters: Boolean get() = base.readsLatinLetters
    override fun pickReading(buffer: String, reading: String): String? = base.pickReading(buffer, reading)
    override fun remainderAfterCommit(rest: String): String = base.remainderAfterCommit(rest)

    private fun compactPreviewPath(buffer: String, index: Int): RimeKeys.CompactInput? {
        val raw = last?.takeIf { it.compactBuffer == buffer && it.generation == RimeRuntime.generation }
            ?: return null
        val order = PinyinReranker.candidateOrder(this, buffer) { raw.modelSnapshot }
        val original = order?.getOrNull(index) ?: index
        return raw.compactInputs[original]
    }

    override fun candidatePreview(buffer: String, index: Int): String? =
        compactPreviewPath(buffer, index)?.let { if (CjkConfig.doublePinyinRawLetters) it.rawPreview else it.preview }
            ?: base.candidatePreview(buffer, index)

    /** The complete syllables of the selected Compact path, for the manual picker. */
    fun compactSyllables(buffer: String): Map<Int, String>? = compactPreviewPath(buffer, 0)?.syllables

    /** On the 9-key pad, RIME's spelling of what its first candidate covers (`xi'an`); else [base]'s. */
    override fun composeBuffer(buffer: String): String =
        when {
            method == RimeMethod.T9_PINYIN -> spelled(buffer) ?: base.composeBuffer(buffer)
            base === CompactPinyinComposer -> candidatePreview(buffer, 0) ?: base.composeBuffer(buffer)
            else -> base.composeBuffer(buffer)
        }

    override fun finishBuffer(buffer: String): String =
        if (method == RimeMethod.T9_PINYIN) composeBuffer(buffer) else base.finishBuffer(buffer)

    override fun typedReading(buffer: String): String =
        if (method == RimeMethod.T9_PINYIN) composeBuffer(buffer).replace("'", "") else base.typedReading(buffer)

    /**
     * [base]'s syllables for the first undecided digit run, with the one
     * RIME's first candidate reads there moved to the top: the column leads
     * with what the strip is showing.
     */
    override fun readings(buffer: String): List<String> {
        if (base === CompactPinyinComposer) {
            return CompactPinyinComposer.readings(buffer, compactSyllables(buffer))
        }
        val found = base.readings(buffer)
        if (found.isEmpty() || method != RimeMethod.T9_PINYIN) return found
        val next = spelledNext(buffer) ?: return found
        return if (next in found) listOf(next) + (found - next) else found
    }

    override val predictsFromAnyText: Boolean get() = predictor?.predictsFromAnyText == true
    override fun predictions(context: String, limit: Int): List<String> =
        predictor?.predictions(context, limit).orEmpty()

    override fun learnPrediction(context: String, picked: String) {
        predictor?.learnPrediction(context, picked)
    }

    // RIME needs no CJK pack of the built-in kind, and offers none.
    override val missingPack: String? get() = null
    override val improvingPack: String? get() = null

    override fun candidates(buffer: String): List<String> =
        candidates(buffer, if (base === CompactPinyinComposer) CompactPinyinComposer.candidateStripLimit else STRIP)

    /** Ranked once to [DEPTH] and cut, so a shorter list is always a prefix of a longer one. */
    override fun candidates(buffer: String, limit: Int): List<String> = ranked(buffer).texts.take(limit)

    override fun consumedFor(buffer: String, chosen: String): Int {
        val ranked = ranked(buffer)
        val index = ranked.texts.indexOf(chosen)
        return if (index >= 0) consumedForIndex(buffer, index) else buffer.length
    }

    override fun consumedForIndex(buffer: String, index: Int): Int {
        val ranked = ranked(buffer)
        val consumed = ranked.consumed ?: return base.consumedForIndex(buffer, index)
        return consumed.getOrNull(index) ?: buffer.length
    }

    /**
     * Tells RIME the pick, which is what its user dictionary learns from. The
     * keyboard calls this only where learning is allowed (not in incognito or
     * a password field), after it has asked [consumedForIndex].
     */
    override fun learnChoice(buffer: String, index: Int) {
        val ranked = ranked(buffer)
        if (ranked.consumed == null) {
            base.learnChoice(buffer, index)
            return
        }
        val consumed = ranked.consumed.getOrNull(index) ?: return
        val menuIndex = ranked.menuIndex?.getOrNull(index) ?: return
        val alternate = ranked.compactInputs[index]
        if (alternate != null) {
            val shown = ranked.texts[index]
            val reading = alternate.readingThrough(consumed)
            if (reading.isNotEmpty() && isHan(shown)) {
                CompactPinyinComposer.learnReadingChoice(buffer, consumed, reading, ranked.compactSources[index], shown)
            }
            val inputEnd = alternate.keys.syllableEnd(consumed)
            if (menuIndex >= 0 && inputEnd > 0) {
                RimeRuntime.pick(schema, options(), alternate.keys.input, menuIndex, inputEnd, probeText = shown)
            }
            last = null
            return
        }
        if (menuIndex < 0) {
            base.learnChoice(buffer, -menuIndex - 1)
            last = null
            return
        }
        val completed = ranked.completedInputs[index]
        if (completed != null) {
            RimeRuntime.pick(schema, options(), completed, menuIndex, completed.length)
        } else {
            val input = RimeKeys.translate(method, buffer)
            RimeRuntime.pick(schema, options(), input.input, menuIndex, inputCharsFor(input, consumed))
        }
        ranked.texts.getOrNull(index)?.takeIf(::isHan)?.let { learnPrediction(CjkContext.before, it) }
        last = null
    }

    internal val supportsPinyinModel: Boolean
        get() = method == RimeMethod.PINYIN || method == RimeMethod.T9_PINYIN

    internal val modelGeneration: Int get() = RimeRuntime.generation

    internal fun leaderPersonalPriority(buffer: String): Int = personalPriority(ranked(buffer), 0, buffer)

    internal fun neuralCandidates(
        buffer: String, options: PinyinReranker.Options,
        repairs: List<PinyinCorrection.TapRepair> = emptyList(),
    ): PinyinReranker.Request? {
        if (!supportsPinyinModel || buffer.isEmpty()) return null
        val ranked = nativeRanked(buffer)
        val consumed = ranked.consumed ?: return null
        val positions = ranked.menuIndex ?: return null
        val leaderPath = ranked.compactInputs[0]
        val leaderComment = ranked.comments?.firstOrNull()?.takeIf { comment ->
            comment.isNotBlank() && comment.all { it in 'a'..'z' || it == ' ' || it == '\'' }
        }
        if (leaderPath?.exact != true && leaderComment == null && repairs.isEmpty()) return null
        return PinyinReranker.request(
            this, buffer, ranked.modelSnapshot, ranked.texts.size, ranked.generation, options,
            alternateReading = leaderPath?.let { leader -> { i -> ranked.compactInputs[i] !== leader } },
            keepLeader = personalPriority(ranked, 0, buffer) > 0, repairs = repairs,
        ) { i ->
            if (consumed[i] != buffer.length || i in ranked.completedInputs ||
                i in ranked.compactDictionaryFallbacks
            ) return@request null
            if (i != 0 && personalPriority(ranked, i, buffer) != 0) return@request null
            val path = ranked.compactInputs[i]
            val text = ranked.texts[i]
            val eligibleReading = if (leaderPath != null) {
                leaderPath.exact && path != null && path.exact && if (path === leaderPath) {
                    positions[i] < 0 || positions[0] < 0 || ranked.comments?.get(i) == ranked.comments?.first()
                } else {
                    options.includeAlternateReadings && path.syllables.size == text.codePointCount(0, text.length)
                }
            } else leaderComment != null && positions[i] >= 0 && ranked.comments?.get(i) == leaderComment
            text.takeIf { isHan(it) && (eligibleReading || i == 0 && repairs.isNotEmpty()) }
        }
    }

    private fun ranked(buffer: String): Ranked {
        val raw = nativeRanked(buffer)
        val order = PinyinReranker.candidateOrder(this, buffer) { raw.modelSnapshot } ?: return raw
        return raw.withOrder(order)
    }

    private fun personalPriority(ranked: Ranked, index: Int, buffer: String): Int {
        val text = ranked.texts.getOrNull(index) ?: return 0
        val path = ranked.compactInputs[index]
        if (path != null) return PinyinReranker.personalPriority(
            PINYIN_HISTORY, path.readingThrough(ranked.consumed?.get(index) ?: buffer.length),
            text, ranked.compactSources[index],
        )
        val menuIndex = ranked.menuIndex?.getOrNull(index)
        if (menuIndex == null || menuIndex < 0) {
            val baseIndex = menuIndex?.let { -it - 1 } ?: index
            return when (base) {
                PinyinComposer -> PinyinComposer.leaderPersonalPriority(buffer, baseIndex)
                CompactPinyinComposer -> CompactPinyinComposer.leaderPersonalPriority(buffer, baseIndex)
                else -> 0
            }
        }
        val reading = ranked.comments?.getOrNull(index).orEmpty().replace(" ", "").replace("'", "")
        return PinyinReranker.personalPriority(PINYIN_HISTORY, reading, text, text)
    }

    private fun nativeRanked(buffer: String): Ranked {
        val table = if (method == RimeMethod.PINYIN) DoublePinyin.tableFor(CjkConfig.doublePinyin) else null
        // RIME schemas do not share the app's selected fuzzy groups or literal-final aliases.
        if (base !== CompactPinyinComposer && table != null && !CjkDictionaries.pinyin.isEmpty &&
            (CjkConfig.fuzzyPinyin || CjkConfig.doublePinyinLiteralFinals)
        ) {
            return Ranked("",-1,base.candidates(buffer,DEPTH),null,null)
        }
        val opts = options()
        // The region and whether its tables have landed change the text too.
        val pinyin = method == RimeMethod.PINYIN || method == RimeMethod.T9_PINYIN
        val context = if (pinyin) CjkContext.rankKey("") else ""
        val key = "$schema|$opts|${HanVariant.region}|${HanVariant.s2t.isEmpty()}|${CjkDictionaries.generation}|$context|$buffer"
        val generation = RimeRuntime.generation
        last?.takeIf { it.key == key && it.generation == generation }?.let { return it }
        if (base === CompactPinyinComposer) {
            val compact = if (table != null) rankCompact(buffer, key, generation, opts) else null
            if (compact != null) {
                last = compact
                return compact
            }
            return Ranked("", -1, base.candidates(buffer, DEPTH), null, null)
        }
        val input = RimeKeys.translate(method, buffer)
        val menu = if (input.input.isEmpty()) null else RimeRuntime.menu(schema, opts, input.input, DEPTH)
        if (menu != null && method == RimeMethod.PINYIN) {
            val hasFullHan = menu.texts.indices.any { index ->
                input.bufferChars(menu.consumed[index]) == buffer.length && isHan(menu.texts[index])
            }
            val lastKey = input.input.trimEnd('\'').lastOrNull()
            val zeroLead = lastKey != null && lastKey in (table?.zeroLeads ?: DoublePinyin.DEFAULT_ZERO_LEADS)
            val spellings = if (!hasFullHan || zeroLead) completeSpellings(input.input, table) else emptyList()
            if (spellings.isNotEmpty()) {
                val builtIn = base.candidates(buffer, DEPTH).mapIndexedNotNull { index, text ->
                    if (isHan(text) && base.consumedForIndex(buffer, index) == buffer.length) {
                        Completion(text, "", -index - 1)
                    } else null
                }
                val completions = builtIn.ifEmpty { nativeCompletions(opts, spellings) }
                if (completions.isNotEmpty()) {
                    return rankWithContext(buffer, rankCompletions(buffer, key, generation, input, menu, completions, hasFullHan))
                        .also { last = it }
                }
            }
        }
        val ranked = if (menu != null) {
            // Two forms can come out as one (裏 and 裡 under Taiwan), and the
            // strip wants each word once: the first keeps its place.
            val localized = menu.texts.map(HanVariant::localize)
            val seen = HashSet<String>()
            val kept = localized.indices.filter { seen.add(localized[it]) }
            Ranked(
                key,
                generation,
                kept.map { localized[it] },
                IntArray(kept.size) { i -> input.bufferChars(menu.consumed[kept[i]]).coerceIn(1, buffer.length) },
                kept.map { menu.comments[it] },
                kept.toIntArray(),
            )
        } else {
            // Not cached under the RIME key: the next call may find RIME back.
            return Ranked("", -1, base.candidates(buffer, DEPTH), null, null)
        }
        val result = if (pinyin) rankWithContext(buffer, ranked) else ranked
        last = result
        return result
    }

    private fun rankWithContext(buffer: String, ranked: Ranked): Ranked {
        if (CjkContext.longContext.isEmpty()) return ranked
        val consumed = ranked.consumed ?: return ranked
        val positions = ranked.menuIndex ?: return ranked
        val comments = ranked.comments ?: return ranked
        val originals = ranked.texts.toSet()
        val pool = base.candidates(buffer, DEPTH)
        val blocked = CjkLearning.adjustFor(PINYIN_HISTORY)?.blocked.orEmpty()
        val evidence = CjkContext.evidence((ranked.texts + pool).filter(::isHan).distinct())
        val added = pool.indices.filter { i ->
            pool[i] !in originals && pool[i] !in blocked && evidence[pool[i]]?.phrase == true &&
                base.consumedForIndex(buffer, i) == buffer.length
        }
        val spans = consumed + IntArray(added.size) { buffer.length }
        val all = Ranked(
            ranked.key,
            ranked.generation,
            texts = ranked.texts + added.map { pool[it] },
            consumed = spans,
            comments = comments + List(added.size) { "" },
            menuIndex = positions + added.map { -it - 1 }.toIntArray(),
            completedInputs = ranked.completedInputs,
        )
        // Reorder each coverage group in place so a partial commit keeps its place
        // relative to the full conversions.
        val order = all.texts.indices.toMutableList()
        for (group in order.groupBy { spans[it] }.values) {
            val sorted = group.withIndex().sortedByDescending { (rank, index) ->
                val word = all.texts[index]
                val baseScore = -0.85 * kotlin.math.ln(1.0 + rank)
                val prior = if (word in blocked) 0.0 else evidence[word]?.bonus ?: 0.0
                val injectedCost = if (index < positions.size) 0.0 else 0.5
                baseScore + prior - injectedCost
            }
            group.zip(sorted).forEach { (slot, candidate) -> order[slot] = candidate.value }
        }
        return all.withOrder(order.take(DEPTH))
    }

    private fun rankCompact(buffer: String, key: String, generation: Int, opts: RimeOptions): Ranked? {
        val builtIn = CompactPinyinComposer.fullCandidatesForRime(buffer)
        val rankedReadings = builtIn.map { it.reading }.distinct()
        val inputs = RimeKeys.compactDoublePinyin(buffer, schema, rankedReadings)
        if (inputs.isEmpty()) return null
        val byInput = inputs.associateBy { it.keys.input }
        val exactByReading = inputs.filter { it.exact }.associateBy { it.readingThrough(buffer.length) }
        val probeOrder = (rankedReadings.mapNotNull { exactByReading[it] } + inputs).distinctBy { it.keys.input }
        val hasLockedReading = CompactPinyinComposer.canUndoReading(buffer)
        val lockedOpening = CompactReadingBuffer.parts(buffer).firstOrNull()?.reading != null
        val headLimit = when {
            hasLockedReading && inputs.size <= 2 -> DEPTH
            inputs.size <= 4 -> 16
            hasLockedReading -> 14
            else -> 12
        }
        val singleSyllables = inputs.filter { it.syllableCount == 1 && !it.abbreviated }
        val singleSpellings = singleSyllables.map { it.keys.input }.toSet()
        val initialMenus = probeCompact(opts, singleSpellings, DEPTH) +
            probeCompact(opts, probeOrder.map { it.keys.input }.filterNot { it in singleSpellings }, headLimit)
        val menus = if (headLimit < 16 && singleSyllables.isEmpty() && initialMenus.none { (spelling, menu) ->
                val path = byInput.getValue(spelling)
                path.exact && menu.texts.indices.any { i ->
                    isHan(menu.texts[i]) && path.keys.bufferChars(menu.consumed[i]) == buffer.length
                }
            }) {
            val deeper = probeCompact(opts, probeOrder.filter { it.exact }.take(3).map { it.keys.input }, 16)
            (initialMenus.toMap() + deeper).toList()
        } else initialMenus
        val nativeChoices = menus.flatMap { (spelling, menu) ->
            val path = byInput.getValue(spelling)
            menu.texts.mapIndexedNotNull { index, text ->
                val span = menu.consumed[index]
                val consumed = path.keys.bufferChars(span)
                if (!isHan(text) || span <= 0 || consumed == 0 ||
                    (span < spelling.length && spelling[span] != '\'' && spelling[span - 1] != '\'')
                ) null else CompactChoice(text, menu.comments[index], index, consumed, path)
            }
        }
        // A full-input menu can hide shorter words. Probe their spellings
        // separately, keeping the consumed span in the original buffer.
        fun prefixes(count: Int) = inputs.mapNotNull { path ->
            val end = path.prefixEnd(count)?.takeIf { it < buffer.length } ?: return@mapNotNull null
            val inputEnd = path.keys.syllableEnd(end).takeIf { it > 0 } ?: return@mapNotNull null
            path.keys.input.take(inputEnd) to (path to end)
        }.distinctBy { it.first }.take(COMPACT_PREFIX_READINGS).toMap()

        fun prefixChoices(count: Int, prefixes: Map<String, Pair<RimeKeys.CompactInput, Int>>, limit: Int) =
            probeCompact(opts, prefixes.keys, limit)
            .flatMap { (spelling, menu) ->
                val (path, end) = prefixes.getValue(spelling)
                menu.texts.mapIndexedNotNull { i, text ->
                    if (menu.consumed[i] == spelling.length && text.codePointCount(0, text.length) == count && isHan(text)) {
                        CompactChoice(text, menu.comments[i], i, end, path)
                    } else null
                }
            }

        val singlePrefixes = prefixes(1)
        val phrasePrefixes = if (lockedOpening) prefixes(2) else emptyMap()
        val prefixChoices = prefixChoices(1, singlePrefixes, COMPACT_PREFIX_DEPTH) +
            prefixChoices(2, phrasePrefixes, COMPACT_PHRASE_PREFIX_DEPTH)
        fun isPhrasePrefix(choice: CompactChoice): Boolean =
            phrasePrefixes.isNotEmpty() && choice.consumed < buffer.length &&
                choice.shown.codePointCount(0, choice.shown.length) == 2 &&
                choice.consumed == choice.path.prefixEnd(2)

        val dict = CjkDictionaries.pinyin
        val dictionaryChoices = (singleSyllables.map { it to buffer.length } + singlePrefixes.values)
            .distinctBy { (path, end) -> path.readingThrough(end) to end }
            .flatMap { (path, end) ->
                dict.exact(path.readingThrough(end)).asSequence()
                    .filter { it.codePointCount(0, it.length) == 1 && isHan(it) }
                    .take(if (end == buffer.length) DEPTH else COMPACT_PREFIX_DEPTH)
                    .map { CompactChoice(it, "", -1, end, path, dictionaryFallback = true) }
                    .toList()
            }
        val nativeComplete = nativeChoices.asSequence().filter { it.consumed == buffer.length }
            .map { it.reading to it.shown }.toHashSet()
        val exactWordChoices = if (dict.isEmpty) emptyList() else inputs.filter { it.exact && it.syllableCount > 1 }
            .flatMap { path ->
                val reading = path.readingThrough(buffer.length)
                dict.exact(reading).asSequence()
                    .filter { it.codePointCount(0, it.length) == path.syllableCount && isHan(it) }
                    .take(4)
                    .map { CompactChoice(it, "", -1, buffer.length, path) }
                    .filter { nativeComplete.add(it.reading to it.shown) }
                    .toList()
            }
        val history = CjkLearning.store
        val recalled = if (history == null) emptyList() else inputs.filter { !it.abbreviated }.flatMap { path ->
            val reading = path.readingThrough(buffer.length)
            val picked = history.pickedWords(PINYIN_HISTORY, reading, 4)
            val personal = history.personalPinyinWords(reading).asSequence()
                .filter { it.codePointCount(0, it.length) == path.syllableCount && it !in picked && isHan(it) }
                .map { CompactChoice(it, "", -1, buffer.length, path) }
                .filter { (reading to it.shown) !in nativeComplete }
                .take(4)
            picked.filter(::isHan).map { word ->
                CompactChoice(word, "", -1, buffer.length, path)
            } + personal
        }
        val builtInRanks = builtIn.withIndex().associate { (rank, word) -> (word.reading to word.text) to rank }
        val readingRanks = rankedReadings.withIndex().associate { (rank, reading) -> reading to rank }
        val ngrams = CjkDictionaries.pinyinNgrams
        val contextWord = if (ngrams.isEmpty) null else com.wasimaster.wmkeyboard.core.input.composer.PinyinComposer.contextWord()
        val lmCache = HashMap<String, HanPhraseScore>()
        val dictionaryFrequencies = HashMap<String, Map<String, Int>>()
        fun dictFrequency(reading: String, word: String): Int =
            if (dict.isEmpty) 0 else dictionaryFrequencies.getOrPut(reading) {
                buildMap {
                    for (row in dict.rowsFor(reading)) {
                        val text = dict.word(row)
                        put(text, maxOf(get(text) ?: 0, dict.frequency(row)))
                    }
                }
            }[word] ?: 0
        fun wholeWordFrequency(choice: CompactChoice): Int =
            maxOf(dictFrequency(choice.reading, choice.shown), dictFrequency(choice.reading, choice.text))

        val adjust = history?.adjustFor(PINYIN_HISTORY)
        fun subWordLearningBonus(choice: CompactChoice): Double {
            if (history == null || choice.consumed != buffer.length || choice.path.abbreviated) return 0.0
            val count = choice.shown.codePointCount(0, choice.shown.length)
            if (count < 2 || count != choice.path.syllableCount) return 0.0
            val syllables = choice.path.syllables.values.toList()
            if (syllables.size != count) return 0.0
            val offsets = IntArray(count + 1)
            for (i in 0 until count) offsets[i + 1] = choice.shown.offsetByCodePoints(offsets[i], 1)
            var bonus = 0.0
            for (i in 0 until count) {
                for (len in 2..minOf(4, count - i)) {
                    val subWord = choice.shown.substring(offsets[i], offsets[i + len])
                    val subReading = buildString { for (j in i until i + len) append(syllables[j]) }
                    val picks = history.countFor(PINYIN_HISTORY, subReading, subWord)
                    if (picks > 0) bonus += 1.5 * kotlin.math.ln(1.0 + picks)
                    val demote = adjust?.bias?.get(subWord) ?: 0
                    if (demote < 0) bonus += 1.5 * demote
                }
            }
            return bonus
        }
        val hasExactWord = exactWordChoices.isNotEmpty() || nativeChoices.any {
            it.path.exact && it.consumed == buffer.length && it.path.syllableCount > 1 &&
                (wholeWordFrequency(it) > 0 || ngrams.unigram(it.shown) > 0)
        }
        fun scoreOf(choice: CompactChoice): Double {
            val complete = choice.consumed == buffer.length
            val fuzzy = choice.path.fuzzyCount > 0
            val readingPrior = (if (choice.path.abbreviated) -2.5 else 0.0) +
                CompactPinyin.DOUBLE_PINYIN_FUZZY_PRIOR * choice.path.fuzzyCount -
                (if (fuzzy && complete && hasExactWord) 1.25 else 0.0)
            val phrase = if (complete && !ngrams.isEmpty) {
                lmCache.getOrPut(choice.shown) { scoreHanPhrase(choice.shown, ngrams, contextWord) }
            } else null
            val dictFreq = when {
                complete -> wholeWordFrequency(choice)
                isPhrasePrefix(choice) -> dictFrequency(choice.reading, choice.text)
                else -> 0
            }
            val wholeWordBonus = if (dictFreq > 0) 2.5 + 0.2 * kotlin.math.ln(1.0 + dictFreq) else 0.0
            val lmScore = phrase?.score?.let { if (choice.contextual) it.coerceAtLeast(-9.7) else it } ?: 0.0
            val builtInBonus = if (complete) builtInRanks[choice.reading to choice.shown]?.let { 2.0 / (1.0 + it) } ?: 0.0 else 0.0
            val readingRankScore = if (complete) readingRanks[choice.reading]?.let { -0.15 * kotlin.math.ln(1.0 + it) } ?: -0.6 else 0.0
            val unattestedWord = complete && dictFreq == 0 && (ngrams.isEmpty || ngrams.unigram(choice.shown) <= 0)
            val unsupportedUnranked = unattestedWord && choice.reading !in readingRanks
            val unattestedPenalty = if (unattestedWord && hasExactWord && choice.shown.codePointCount(0, choice.shown.length) >= 2) -4.0 else 0.0
            val overlongPenalty = if (complete && !choice.path.abbreviated &&
                choice.shown.codePointCount(0, choice.shown.length) > choice.path.syllableCount
            ) -6.0 else 0.0
            val menuScore = when {
                choice.index == 0 -> if (fuzzy || unsupportedUnranked || dictFreq == 0 && phrase?.endsWithSingle == true) 0.0 else 0.30
                choice.index >= 0 -> -0.30 * kotlin.math.ln(1.0 + choice.index)
                else -> 0.0
            }
            return readingPrior + lmScore + wholeWordBonus + builtInBonus + readingRankScore + menuScore +
                overlongPenalty + unattestedPenalty + subWordLearningBonus(choice)
        }
        val regularChoices = nativeChoices + prefixChoices + recalled + dictionaryChoices + exactWordChoices
        val contextEvidence = CjkContext.evidence((regularChoices.map { it.shown } + builtIn.map { it.text }).distinct())
        val present = regularChoices.asSequence().filter { it.consumed == buffer.length }
            .map { it.reading to it.shown }.toHashSet()
        val pathsByReading = buildMap {
            for (path in inputs) putIfAbsent(path.readingThrough(buffer.length), path)
        }
        // A sentence assembled from ordinary words need not occur as one
        // dictionary entry. Keep a few leading exact sentences available even
        // if Rime returns a different candidate for the very same reading.
        val sentenceFallbacks = ArrayList<CompactChoice>(COMPACT_SENTENCE_RECALL)
        var recalledFromDecoder = 0
        val builtInChoices = builtIn.mapIndexedNotNull { rank, word ->
            if (!isHan(word.text) || (word.reading to word.text) in present) return@mapIndexedNotNull null
            val path = pathsByReading[word.reading] ?: return@mapIndexedNotNull null
            val exact = path.exact && word.text.codePointCount(0, word.text.length) == path.syllableCount
            val knownExactWord = exact &&
                (dictFrequency(word.reading, word.text) > 0 || ngrams.unigram(word.text) > 0)
            val recall = (hasLockedReading || knownExactWord) && recalledFromDecoder < COMPACT_LOCKED_RECALL
            val sentence = exact && path.syllableCount >= 3 && rank < COMPACT_SENTENCE_SCAN &&
                sentenceFallbacks.size < COMPACT_SENTENCE_RECALL
            val inContext = contextEvidence[word.text]?.phrase == true
            if (!recall && !sentence && !inContext) return@mapIndexedNotNull null
            val choice = CompactChoice(word.source, "", -1, buffer.length, path, contextual = !recall && inContext)
            if (!present.add(choice.reading to choice.shown)) return@mapIndexedNotNull null
            if (recall) recalledFromDecoder++
            if (sentence) sentenceFallbacks.add(choice)
            choice
        }
        if (menus.isEmpty() && regularChoices.isEmpty() && builtInChoices.isEmpty()) {
            return null
        }
        // Exact and fuzzy readings with the same coverage share learned priorities.
        val rankedChoices = CjkLearning.rank(
            PINYIN_HISTORY, (regularChoices + builtInChoices).sortedWith(
                compareByDescending<CompactChoice> { it.consumed == buffer.length }
                    .thenBy { it.dictionaryFallback }
                    .thenByDescending { scoreOf(it) + (contextEvidence[it.shown]?.bonus ?: 0.0) }
                    .thenBy { if (it.index < 0) Int.MAX_VALUE else it.index },
            ), { it.text }, { it.reading }, { it.shown },
            { it.consumed },
        ).distinctBy { it.shown }
        val prefixSlots = rankedChoices.filter {
            it.consumed < buffer.length && it.consumed == it.path.firstSyllableEnd() &&
                it.shown.codePointCount(0, it.shown.length) == 1
        }.take(COMPACT_PREFIX_DEPTH)
        // Give each ambiguous single-syllable reading some space in the grid,
        // even when a different reading accounts for most of the high scores.
        val singleReadings = rankedChoices.filter {
            it.path.exact && it.path.syllableCount == 1 && it.consumed == buffer.length
        }.groupBy { it.reading }.values.take(COMPACT_PREFIX_READINGS)
        val slotsPerReading = minOf(30, (DEPTH - STRIP - prefixSlots.size) / singleReadings.size.coerceAtLeast(1))
        val singleSlots = singleReadings.flatMap { words ->
            val fallback = words.filter { it.dictionaryFallback }.take(2)
            words.filter { it.index >= 0 }.sortedBy { it.index }.take(slotsPerReading - fallback.size) + fallback
        }
        // Keep useful two-character prefixes reachable in the strip even
        // when several full-input readings fill its first page.
        val phraseSlots = rankedChoices.filter(::isPhrasePrefix).take(COMPACT_PHRASE_PREFIX_SLOTS)
        val stripHead = rankedChoices.take(COMPACT_PHRASE_PREFIX_DEPTH)
        val promotedPrefixes = phraseSlots.filterNot { it in stripHead }
        val withPhrasePrefixes = if (promotedPrefixes.isEmpty()) rankedChoices else
            stripHead + promotedPrefixes + rankedChoices.drop(stripHead.size).filterNot { it in promotedPrefixes }
        val firstPrefix = if (lockedOpening) prefixSlots.firstOrNull() else null
        val orderedChoices = if (firstPrefix != null && withPhrasePrefixes.indexOf(firstPrefix) > COMPACT_LOCKED_PREFIX_SLOT) {
            withPhrasePrefixes.take(COMPACT_LOCKED_PREFIX_SLOT) + firstPrefix +
                withPhrasePrefixes.drop(COMPACT_LOCKED_PREFIX_SLOT).filterNot { it == firstPrefix }
        } else withPhrasePrefixes
        val reserved = (prefixSlots + singleSlots + phraseSlots + sentenceFallbacks.filter { it in rankedChoices }).toSet()
        val choices = if (orderedChoices.size <= DEPTH || reserved.isEmpty()) orderedChoices.take(DEPTH) else {
            val remaining = orderedChoices.filterNot { it in reserved }.take(DEPTH - reserved.size).toSet()
            orderedChoices.filter { it in reserved || it in remaining }.take(DEPTH)
        }
        if (choices.isEmpty()) return null
        return Ranked(
            key, generation, choices.map { it.shown },
            choices.map { it.consumed }.toIntArray(), choices.map { it.comment }, choices.map { it.index }.toIntArray(),
            compactInputs = choices.mapIndexed { index, choice -> index to choice.path }.toMap(),
            compactBuffer = buffer,
            compactSources = choices.map { it.text },
            compactDictionaryFallbacks = choices.indices.filterTo(mutableSetOf()) { choices[it].dictionaryFallback },
        )
    }

    private data class HanPhraseScore(val score: Double, val endsWithSingle: Boolean = false)

    private fun scoreHanPhrase(
        text: String,
        ngrams: com.wasimaster.wmkeyboard.core.input.composer.CjkNgrams,
        contextWord: String?,
    ): HanPhraseScore {
        val count = text.codePointCount(0, text.length)
        if (count == 0) return HanPhraseScore(0.0)
        if (count > 16) return HanPhraseScore(-12.0)
        val offsets = IntArray(count + 1)
        for (i in 0 until count) offsets[i + 1] = text.offsetByCodePoints(offsets[i], 1)
        val best = DoubleArray(count + 1) { Double.NEGATIVE_INFINITY }
        val lastWord = arrayOfNulls<String>(count + 1)
        best[0] = 0.0
        lastWord[0] = contextWord
        for (i in 0 until count) {
            val base = best[i]
            if (base == Double.NEGATIVE_INFINITY) continue
            val prev = lastWord[i]
            for (len in 1..minOf(4, count - i)) {
                val word = text.substring(offsets[i], offsets[i + len])
                if (len > 1 && ngrams.unigram(word) <= 0) continue
                val splitPenalty = if (i > 0) -2.5 else 0.0
                val score = base + splitPenalty + ngrams.logProbability(prev, word, 1, 1_000_000L)
                if (score > best[i + len]) {
                    best[i + len] = score
                    lastWord[i + len] = word
                }
            }
        }
        if (best[count] == Double.NEGATIVE_INFINITY) return HanPhraseScore(0.0)
        val last = lastWord[count]
        return HanPhraseScore(best[count], count > 1 && last != null && last.codePointCount(0, last.length) == 1)
    }

    private data class CompactChoice(
        val text: String,
        val comment: String,
        val index: Int,
        val consumed: Int,
        val path: RimeKeys.CompactInput,
        val dictionaryFallback: Boolean = false,
        val contextual: Boolean = false,
    ) {
        val reading: String = path.readingThrough(consumed)
        val shown: String = if (index < 0) HanVariant.traditionalForms(text).first() else HanVariant.localize(text)
    }

    /** Skip empty probes so that the native runtime need not create a session. */
    private fun probeCompact(opts: RimeOptions, spellings: Collection<String>, limit: Int) =
        if (spellings.isEmpty()) emptyList() else compactMenus(schema, opts, spellings.toList(), limit)

    private fun completeSpellings(input: String, table: DoublePinyin.Table?): List<String> {
        val typed = input.trimEnd('\'')
        val valid = PinyinSyllables.valid
        if (table != null) {
            val end = DoublePinyin.segments(typed, table, valid).sumOf { it.inputLen }
            val first = DoublePinyin.pendingFirstKey(typed, end) ?: return emptyList()
            return DoublePinyin.firstKeyCodes(first, table, valid).keys.map { typed + it.last() }
        }
        val segments = PinyinSyllables.segment(typed)
        val end = segments.sumOf { it.inputLen }
        val tail = if (end == typed.length) {
            segments.lastOrNull()?.syllable?.takeIf { it.length == 1 && it[0] in DoublePinyin.DEFAULT_ZERO_LEADS }
                ?: return emptyList()
        } else typed.substring(end).trimStart('\'')
        return PinyinSpellings.of(valid).completions[tail].orEmpty().map { typed + it.drop(tail.length) }
    }

    private fun isHan(text: String): Boolean = text.isNotEmpty() &&
        text.codePoints().allMatch { Character.UnicodeScript.of(it) == Character.UnicodeScript.HAN }

    private data class Completion(val text: String, val comment: String, val position: Int, val spelling: String? = null)

    private fun nativeCompletions(opts: RimeOptions, spellings: List<String>): List<Completion> =
        RimeRuntime.completionMenus(schema, opts, spellings, COMPLETION_DEPTH).flatMap { (spelling, expanded) ->
            expanded.texts.mapIndexedNotNull { index, text ->
                if (expanded.consumed[index] == spelling.length && isHan(text)) {
                    Completion(text, expanded.comments[index], index, spelling)
                } else null
            }
        }.sortedBy { it.position }

    private fun rankCompletions(
        buffer: String, key: String, generation: Int,
        input: RimeInput, menu: RimeRuntime.Menu, choices: List<Completion>,
        preserveNativeLeader: Boolean,
    ): Ranked {
        val texts = mutableListOf<String>()
        val comments = mutableListOf<String>()
        val consumed = mutableListOf<Int>()
        val positions = mutableListOf<Int>()
        val completedInputs = mutableMapOf<Int, String>()
        val seen = HashSet<String>()
        fun add(text: String, comment: String, end: Int, position: Int, spelling: String? = null) {
            val shown = HanVariant.localize(text)
            if (texts.size == DEPTH || !seen.add(shown)) return
            if (spelling != null) completedInputs[texts.size] = spelling
            texts.add(shown)
            comments.add(comment)
            consumed.add(end)
            positions.add(position)
        }
        fun addNative(i: Int) = add(menu.texts[i], menu.comments[i], input.bufferChars(menu.consumed[i]), i)
        if (preserveNativeLeader) addNative(0)
        for (choice in choices) add(choice.text, choice.comment, buffer.length, choice.position, choice.spelling)
        for (i in menu.texts.indices) addNative(i)
        return Ranked(key, generation, texts, consumed.toIntArray(), comments, positions.toIntArray(), completedInputs)
    }

    /**
     * The key a candidate floats over (#1063), from RIME's own spelling of it.
     * Full pinyin only: on the other boards the keys do not spell that comment.
     */
    override fun nextReadingLetter(buffer: String, index: Int): Char? {
        if (method != RimeMethod.PINYIN) return null
        val rank = ranked(buffer)
        rank.completedInputs[index]?.let { return it.getOrNull(buffer.trimEnd('\'').length) }
        rank.menuIndex?.getOrNull(index)?.takeIf { it < 0 }?.let { return base.nextReadingLetter(buffer, -it - 1) }
        val comments = rank.comments ?: return base.nextReadingLetter(buffer, index)
        return commentNextLetter(comments.getOrNull(index) ?: return null, buffer)
    }

    /** After a commit the words are [predictor]'s, so it knows their readings. */
    override fun predictionKey(word: String): Char? =
        if (method == RimeMethod.PINYIN) predictor?.predictionKey(word) else null

    override fun primePredictionKeys() {
        if (method == RimeMethod.PINYIN) predictor?.primePredictionKeys()
    }

    /**
     * The first candidate RIME found under a spelling of its keys, as that
     * spelling's syllables and the buffer characters it covers. A spelling
     * counts only when it is exactly the keys typed, letter for digit: Rime
     * Ice also finds words by their initials and by loose spellings, and
     * `9` shown as `yi` (一, found by its initial) would put letters on
     * screen nobody typed.
     */
    private fun spelling(buffer: String): Pair<List<String>, Int>? {
        val ranked = ranked(buffer)
        val comments = ranked.comments ?: return null
        val consumed = ranked.consumed ?: return null
        for (i in comments.indices) {
            val syllables = comments[i].split(' ').filter { it.isNotEmpty() }
            if (syllables.isEmpty() || syllables.any { s -> s.any { it !in 'a'..'z' } }) continue
            val covered = consumed[i]
            return if (keys(buffer.substring(0, covered)) == keys(syllables.joinToString(""))) syllables to covered else null
        }
        return null
    }

    /** [buffer] as [spelling] spells it, `'` between syllables, with what it does not cover as [base] shows it. */
    private fun spelled(buffer: String): String? {
        val (syllables, covered) = spelling(buffer) ?: return null
        val rest = buffer.substring(covered).trimStart('\'')
        val head = syllables.joinToString("'")
        return if (rest.isEmpty()) head else head + "'" + base.composeBuffer(rest)
    }

    /**
     * The syllable [spelling] reads the first undecided digit run as: past
     * the syllables already picked, which sit in the buffer as letters.
     */
    private fun spelledNext(buffer: String): String? {
        val digit = buffer.indexOfFirst { it.isDigit() }
        if (digit < 0) return null
        val (syllables, _) = spelling(buffer) ?: return null
        val picked = buffer.substring(0, digit).filter { it.isLetter() }.lowercase()
        var spelled = ""
        var k = 0
        while (spelled.length < picked.length && k < syllables.size) spelled += syllables[k++]
        if (spelled != picked) return null
        return syllables.getOrNull(k)
    }

    /** The input characters behind [bufferChars] buffer characters. */
    private fun inputCharsFor(input: RimeInput, bufferChars: Int): Int {
        var k = 0
        while (k < input.input.length && input.bufferChars(k + 1) <= bufferChars) k++
        return k.coerceAtLeast(1)
    }

    private companion object {
        /** [text]'s keys on the 9-key pad: letters as their digits, digits as they are, marks dropped. */
        fun keys(text: String): String = buildString {
            for (c in text) {
                if (c.isDigit()) append(c) else if (c.isLetter()) append(T9Pinyin.encode(c.toString()))
            }
        }

        /** What the strip shows, as the built-in composers do. */
        const val STRIP = 12
        const val PINYIN_HISTORY = "pinyin"

        /** How deep a reading is ranked; the expanded grid pages through this. */
        const val DEPTH = 100
        const val COMPLETION_DEPTH = 4
        const val COMPACT_PREFIX_DEPTH = 25
        const val COMPACT_PHRASE_PREFIX_DEPTH = 16
        const val COMPACT_PHRASE_PREFIX_SLOTS = 8
        const val COMPACT_LOCKED_RECALL = 16
        const val COMPACT_SENTENCE_SCAN = 6
        const val COMPACT_SENTENCE_RECALL = 3
        const val COMPACT_LOCKED_PREFIX_SLOT = 5
        const val COMPACT_PREFIX_READINGS = 4
    }
}
