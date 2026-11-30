package com.wasimaster.wmkeyboard.core.input.composer

/**
 * What a Pinyin pick teaches, for every composer that converts through the
 * pinyin table and spells its readings in letters: the word itself, the pair
 * it makes with the word before it, and the phrase a run of picks builds.
 *
 * Nothing here knows how a composer's keys spell a reading. A composer says
 * what was picked ([Pick]) and how to ask its decoder about some keys, so full
 * pinyin, Double Pinyin and a keypad share one history and one run.
 *
 * ### Runs
 *
 * Picks made one straight after another are a run, whether they came out of
 * one buffer or several. 我的 then 妈妈 is the phrase 我的妈妈 when both were
 * picked from `wdmm`, when more was typed onto what the first pick left, and
 * when `mm` was a new buffer with nothing written between the two.
 *
 * "Straight after" is checked twice. The Han text before the caret has to end
 * with what the last pick wrote ([CjkContext.before], which the keyboard reads
 * from the field when a buffer starts), so a mark, a space or a Latin word in
 * between ends the run. That cannot see a caret that left and came back, or
 * text that was typed and deleted again, so the keyboard also calls
 * [interrupt] for those, for a new field, and whenever learning pauses. A
 * history that was swapped for another ends it too.
 */
object PinyinLearning {

    /** Reading space for learned picks: pinyin letters, whatever scheme typed them. */
    const val NAMESPACE = "pinyin"

    /** A phrase of any number of picks is learned up to this many characters. */
    private const val PHRASE_CHARS = 4

    /** ...and up to this many, the decoder's longest word, where [fits] says it is still a phrase. */
    private const val PHRASE_CHARS_MAX = 6

    /** One candidate picked, as its composer ranked it. */
    class Pick(
        /** The whole buffer the candidate was picked from. */
        val buffer: String,
        /** The keys at the start of [buffer] it consumed. */
        val keys: String,
        /** What stays composing after it. */
        val rest: String,
        /** Its reading, in pinyin letters. */
        val reading: String,
        /** The word as the decoder found it, which is what it can look up again. */
        val word: String,
        /** The word as it was written, [word]'s Traditional form when that is on. */
        val written: String = word,
    )

    /** Picks made in a row. Main-thread state, like the keyboard's own buffer. */
    private class Run(
        val store: CjkUserHistory,
        val picks: List<Pick>,
        /** How many of [picks] came out of earlier buffers than the last one. */
        val earlier: Int,
        /** The Han text before the caret once the last pick was written. */
        val after: String,
        /** The history as it was before any of [picks] was learned. */
        val before: Lattice.UserData?,
    ) {
        /** What the last pick left composing. */
        val rest: String get() = picks.last().rest
    }

    @Volatile
    private var run: Run? = null

    /** Whether a run is open, for the keyboard to watch the caret only while one is. */
    val running: Boolean get() = run != null

    /** Ends the run: the next pick starts a new one. */
    fun interrupt() {
        run = null
    }

    /**
     * Records [pick]. [first] is what the composer's decoder offers first for
     * some keys with nothing written before them, going by the history it is
     * given and not today's, as the decoder wrote it. It is asked only when a
     * buffer is spent and there is a phrase to learn.
     */
    fun picked(pick: Pick, first: (keys: String, history: Lattice.UserData?) -> String?) {
        val store = CjkLearning.store
        if (!CjkLearning.enabled || store == null || pick.reading.isEmpty() || pick.word.isEmpty()) {
            interrupt()
            return
        }
        // A word of the user's own dictionary is there by being in it. Learned
        // as well, it would outlive that.
        if (PinyinPersonalWords.holds(pick.word)) {
            interrupt()
            return
        }
        val going = run?.takeIf { it.store === store && leadsInto(it, pick.buffer) }
        val previous = going?.picks?.last()?.word ?: contextWord()
        val before = if (going != null) going.before else CjkLearning.userData(NAMESPACE)
        CjkLearning.learn(NAMESPACE, pick.reading, pick.word)
        if (previous != null) CjkLearning.learnPair(NAMESPACE, previous, pick.word)
        val next = Run(
            store = store,
            picks = going?.picks.orEmpty() + pick,
            earlier = if (going == null) 0 else if (going.rest.isEmpty()) going.picks.size else going.earlier,
            after = CjkContext.hanTail(CjkContext.before + pick.written),
            before = before,
        )
        run = if (pick.rest.isEmpty()) spent(next, first) else next
    }

    /**
     * The buffer is spent: learns the phrase its own picks make and the one
     * they make with the buffers before it, and returns the run the next
     * buffer may go on from. Past a phrase's length that is this buffer's
     * picks alone, and nothing once those are a sentence by themselves: its
     * tail is no phrase either.
     *
     * A phrase the decoder would have offered first for the same keys is left
     * out. That is asked of the decoder rather than read off the word pairs:
     * every pair being known does not put a phrase first. 她 and 说 are a
     * common pair and `tashuo` is still 他说, so picking 她说 piece by piece
     * never taught it. Learning every run would go wrong the other way. Anyone
     * who types a word at a time makes a run of every two words, the decoder
     * gets most of those right unaided, and the history would fill with
     * ordinary text that then leads its keys.
     *
     * It is asked with the history from before the run. The picks just learned
     * make their own characters likelier everywhere, so with those counted 她说
     * would look settled, until the next 他 picked for `ta` undid it. What is
     * stored and never used again fades like any other pick.
     */
    private fun spent(run: Run, first: (keys: String, history: Lattice.UserData?) -> String?): Run? {
        val own = run.picks.drop(run.earlier)
        val phrases = listOf(own, run.picks)
            .filter { it.size >= 2 && fits(it) && !PinyinPersonalWords.holds(textOf(it)) }
            .distinct()
        for (phrase in phrases.filter { first(it.joinToString("") { p -> p.keys }, run.before) != textOf(it) }) {
            CjkLearning.learn(NAMESPACE, phrase.joinToString("") { it.reading }, textOf(phrase))
        }
        val kept = if (fits(run.picks)) run.picks else own.takeIf { it.size == 1 || fits(it) }
        return kept?.let { Run(run.store, it, 0, run.after, run.before) }
    }

    private fun textOf(picks: List<Pick>): String = picks.joinToString("") { it.word }

    /**
     * Whether [buffer] is picked from straight after [run]'s last pick. Where
     * the context cannot say (a keyboard-owned field keeps none, and a word
     * with no Han in it leaves none), only the very buffer that pick left is.
     */
    private fun leadsInto(run: Run, buffer: String): Boolean =
        if (run.after.isNotEmpty() && run.after == CjkContext.before) true else run.rest.isNotEmpty() && run.rest == buffer

    /**
     * Whether [picks] are short enough to be a phrase rather than a sentence.
     *
     * libime keeps its own to four characters, or to single characters, and
     * the reason holds here: a longer run of words is a sentence nobody types
     * twice, and a learned phrase leads every other reading of its keys. Two
     * cases may reach the decoder's longest word. Two words make a compound
     * however long they are (轻小说 + 机翻), and a run of single characters is
     * how a name is spelled out. A phrase past six characters would be stored
     * and never offered.
     */
    private fun fits(picks: List<Pick>): Boolean {
        val lengths = picks.map { it.word.codePointCount(0, it.word.length) }
        val chars = lengths.sum()
        return chars <= PHRASE_CHARS || chars <= PHRASE_CHARS_MAX && (picks.size == 2 || lengths.all { it == 1 })
    }

    /**
     * The word before the caret the decoder scores a buffer after: the longest
     * stretch of [CjkContext.before] the word pairs or the user's own pairs
     * know. Null at the start of a sentence, and with neither loaded.
     */
    fun contextWord(): String? {
        val before = CjkContext.before
        if (before.isEmpty()) return null
        val ngrams = CjkDictionaries.pinyinNgrams
        val pairs = CjkLearning.store?.pairsFor(NAMESPACE).orEmpty()
        if (ngrams.isEmpty && pairs.isEmpty()) return null
        return CjkContext.previousWord(before) { ngrams.unigram(it) > 0 || it in pairs }
    }
}
