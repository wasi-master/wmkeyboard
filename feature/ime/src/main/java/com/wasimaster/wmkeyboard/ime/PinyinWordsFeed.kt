package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.input.composer.CjkConfig
import com.wasimaster.wmkeyboard.core.input.composer.CjkDictionaries
import com.wasimaster.wmkeyboard.core.input.composer.HanVariant
import com.wasimaster.wmkeyboard.core.input.composer.PinyinPersonalWords
import com.wasimaster.wmkeyboard.core.prediction.SuggestionEngine
import com.wasimaster.wmkeyboard.core.prediction.UserLexicon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Keeps [PinyinPersonalWords] in step with the personal dictionary.
 *
 * The words offered in pinyin are the ones the strip would offer: kept under
 * Chinese or under every language, added by hand or typed often enough to
 * count ([SuggestionEngine.learnedWordMinCount]), and on neither the
 * never-suggest list nor the offensive one.
 *
 * Main thread, apart from the reading itself.
 */
internal class PinyinWordsFeed {

    /** Compared by identity: what these hold is replaced, never changed in place. */
    private class Same(private val value: Any?) {
        override fun equals(other: Any?): Boolean = other is Same && other.value === value
        override fun hashCode(): Int = System.identityHashCode(value)
    }

    /** What decides which words there are. */
    private data class Words(
        val lexicon: Same,
        val changes: Long,
        val engine: Same,
        val blacklist: Set<String>,
        val blocksOffensive: Boolean,
        val offensive: Same,
        val minCount: Int,
    )

    /** What decides how they are read. */
    private data class Tables(val pinyin: Same, val traditional: Boolean, val region: HanVariant.HanRegion, val forms: List<Same>)

    private var seen: Pair<Words, Tables>? = null
    private var job: Job? = null

    /** The last words read and what they were read with. Only the running job touches it. */
    private var read: Pair<List<String>, Tables>? = null

    /**
     * Reads the words again if anything they depend on has changed. While
     * nothing has, this is a few comparisons. Call it with the Chinese
     * keyboard up, when [engine] has that language's never-suggest list.
     */
    fun refresh(scope: CoroutineScope, lexicon: UserLexicon, engine: SuggestionEngine) {
        val words = Words(
            Same(lexicon), lexicon.mutationCount(), Same(engine), engine.blacklist,
            engine.blockOffensiveWords, Same(engine.offensiveByLanguage), engine.learnedWordMinCount,
        )
        val tables = Tables(
            Same(CjkDictionaries.pinyin), CjkConfig.traditionalOutput, HanVariant.region,
            listOf(Same(HanVariant.s2t), Same(HanVariant.s2tPhrases), Same(HanVariant.twVariants), Same(HanVariant.hkVariants)),
        )
        val now = words to tables
        if (now == seen) return
        seen = now
        val previous = job
        // One at a time and in order, so an older answer never lands last.
        job = scope.launch(Dispatchers.Default) {
            previous?.join()
            val wanted = wanted(lexicon, engine)
            if (read == wanted to tables) return@launch
            PinyinPersonalWords.update(wanted)
            read = wanted to tables
        }
    }

    /** The words to offer: the ones added by hand first, then the most used. */
    private fun wanted(lexicon: UserLexicon, engine: SuggestionEngine): List<String> {
        val found = lexicon.allWords().filter { (word, _) ->
            PinyinPersonalWords.accepts(word) &&
                lexicon.languageOf(word).let { it == null || it == CHINESE } &&
                lexicon.isEstablished(word, engine.learnedWordMinCount) &&
                !engine.suppresses(word)
        }
        val byHand = found.filter { (word, _) -> lexicon.isAddedByHand(word) }.mapTo(HashSet()) { it.first }
        return found.sortedWith(compareBy<Pair<String, Int>>({ it.first !in byHand }, { -it.second })).map { it.first }
    }

    companion object {
        /** The id of the language these are typed in. */
        const val CHINESE = "zh"
    }
}
