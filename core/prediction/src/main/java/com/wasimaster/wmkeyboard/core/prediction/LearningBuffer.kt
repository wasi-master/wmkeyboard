package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.gesture.GlideShapeSample
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.abs

/**
 * How a committed word got into the field.
 *
 * [OCTOPUS] behaves exactly like [PICK] everywhere learning reads this — it is
 * a word the user chose off a surface, not one they spelled — and is kept apart
 * only so the question the feature has to answer can be answered: whether the
 * words floating over the keys are actually used, or are decoration. Folded
 * into [PICK] that number is inside the suggestion strip's and can never be
 * recovered.
 *
 * [DUET] is a word read off two-thumb gestures (#638): the decoder's answer,
 * like [GLIDE], so fixing it teaches the word pair and never a typing habit
 * (#741). Kept apart from [GLIDE] because its taps are real touches and its
 * swipes are pieces of the word, not a stroke of the whole of it.
 *
 * [AI] is the last word of an AI continuation the user tapped in (#1062):
 * taken like a pick, but the model's wording rather than the user's, so it is
 * learned once and kept apart in case it has to be damped later.
 */
enum class WordOrigin { TYPED, GLIDE, PICK, OCTOPUS, DUET, AI }

/**
 * Words committed into the field that have not settled yet.
 *
 * A word is not evidence of anything the moment it lands: half of them are
 * about to be backspaced, re-picked from the strip, or edited when the user
 * reads back what they wrote. So a committed word goes here first and only
 * counts towards learning once the text around it has stopped moving —
 * "cached for proofreading", which is what the request that prompted this
 * asked for.
 *
 * Both kinds of word wait here, and [Entry.known] says which is which. A word
 * nothing recognises has to be sighted several times before it joins the
 * lexicon at all ([PendingLearn]); one the keyboard already knows only has to
 * settle once, because there was never any doubt about its spelling — the
 * doubt is whether the user meant *that* word, which is exactly what a glide
 * gets wrong and what reading the text back fixes (#101).
 *
 * Settling is decided by two signals, both cheap enough to run on the typing
 * path because neither reads the field:
 *
 * * **The caret going back into a word.** Each entry remembers where the caret
 *   came to rest after its commit ([Entry.anchor], filled in from the commit's
 *   own selection echo). A later caret inside that word — or against either of
 *   its edges — means the user has gone back into it, so the entry is dropped:
 *   whatever they are doing there, the word is no longer something they typed
 *   and left alone. A caret that lands *short* of a word without touching it
 *   settles that word instead of dropping it. Going back to fix the first line
 *   of a document says nothing about the paragraph below it, and dropping
 *   everything in front of the caret meant a session spent proofreading taught
 *   the keyboard nothing at all (#115).
 * * **Leaving the text.** The keyboard closing, the field being sent or
 *   cleared, or moving to another field all mean the words that survived are
 *   the user's final answer. The caller [drain]s at those points.
 *
 * A dropped word is not quite forgotten. Going back into a word is, more often
 * than not, the start of fixing it, and the fix is the one thing about the
 * word worth learning. So the last few dropped words are kept a while, and
 * when the word committed *in their place* is anchored ([onCaret]) a caret
 * within a slip's distance of the old anchor pairs the two: the new entry
 * carries the old spelling in [Entry.replaces], marked [Entry.suspect]
 * because position alone cannot tell a replacement from a short word typed
 * in front of another — the caller confirms a suspect against the field once,
 * at the flush, before teaching anything from it. A tracker that *knows* the
 * fix (the service's `WordRevision`) passes `replaces` at push instead, and
 * that exact knowledge always wins over a positional guess.
 *
 * The word pairs are learned from the run the words make in the text, not
 * from the order they were committed in (#1729). A word fixed while
 * proofreading is committed long after the words either side of it, so each
 * entry also knows where its run breaks ([Entry.endsRun]) and the words that
 * stand next to it in the text but have already left the queue
 * ([Entry.leads] before it, [Entry.follows] after it).
 *
 * Per-field, and drained when the keyboard goes, because the whole question
 * it answers ("did this text settle?") is answered by then. What is still
 * waiting while the keyboard is up can be written down ([save]) and settled
 * by the next process ([restore]) if this one is killed before it drains.
 * The counts it feeds live in [PendingLearn].
 */
class LearningBuffer(private val capacity: Int = DEFAULT_CAPACITY) {

    /**
     * One committed word waiting to settle.
     *
     * [anchor] is -1 until the commit's selection echo arrives; an entry with
     * no anchor yet can never be invalidated by a caret move, which is
     * correct — the caret has not been reported since the word landed.
     */
    class Entry internal constructor(
        val word: String,
        val langId: String,
        /** How deliberate the commit was; see `WMKeyboardService.learn`. */
        val weight: Int,
        /**
         * Whether [word]'s capitals are the user's own rather than ones the
         * keyboard put there (auto-capitalize, caps lock, an all-caps field).
         * Only the commit site can tell, and by the time the word settles that
         * moment is long gone — so the answer rides along with it (#44).
         */
        val caseTrusted: Boolean = false,
        /**
         * Whether the keyboard already recognised [word] when it was
         * committed. A known word settles straight into the lexicon; an
         * unknown one still has to earn its place through [PendingLearn].
         */
        val known: Boolean = false,
        val origin: WordOrigin = WordOrigin.TYPED,
        /**
         * The spelling this word replaced by hand, to be taught as a fix when
         * this entry settles. Exact when the caller knew it; a positional
         * guess ([suspect]) when [onCaret] paired it with a dropped word.
         */
        replaces: String? = null,
        /**
         * What the composing buffer held when this word committed — the
         * letters the taps in [taps] were aimed at. Equal to [word] for a
         * plain commit; the typed prefix for a strip pick.
         */
        val typed: String = word,
        /** Tap position per character of [typed], null where unknown. */
        val taps: List<TouchPoint?>? = null,
        /** The key-centre model those taps were scored against. */
        val keys: KeyTouchModel? = null,
        /** How the word in [replaces] got into the field, when the caller knows. */
        replacesOrigin: WordOrigin = WordOrigin.TYPED,
        revised: String? = null,
        internal val pushIndex: Long = 0L,
    ) {
        var anchor: Int = UNANCHORED
            internal set

        var replaces: String? = replaces
            internal set

        var replacesOrigin: WordOrigin = replacesOrigin
            internal set

        /** True when [replaces] came from position rather than knowledge. */
        var suspect: Boolean = false
            internal set

        /**
         * What [replaces] became when that is more than this one word: a
         * two-word repair of a fat-fingered space ("thisbis" → "this is").
         * Null means the fix is [word] itself.
         */
        var revised: String? = revised
            internal set

        /**
         * The glide that committed the word, when one did. Rides with the
         * word and lands in the shape store as it settles — never before,
         * because a glide the user takes back teaches nothing about how they
         * draw the word it was read as.
         */
        var glideShape: GlideShapeSample? = null
            internal set

        /**
         * The caret has been back inside this word since it was committed
         * (#159, #160). Not a verdict: a caret put on a word is as often a
         * reader's as an editor's — a spacebar swipe walks through every
         * word on its way — so the word waits on, and settles if nothing is
         * done to it. What the keyboard itself deletes ([onDeleted]) or
         * commits over the same span is what drops it.
         */
        var suspended: Boolean = false
            internal set

        /**
         * Up to [LEAD_WORDS] words, oldest first, that stand right in front
         * of this one in the text but are not the entry in front of it here:
         * they settled already, or were never queued. The word pairs ending
         * on this word start from them.
         */
        var leads: List<String> = emptyList()
            internal set

        /**
         * Up to [FOLLOW_WORDS] words that stand right after this one in the
         * text and have already settled: what the caret jumped over when the
         * user went back to this word or to the one it replaced. The word
         * pairs starting on this word end on them.
         */
        var follows: List<String> = emptyList()
            internal set

        /**
         * The entry after this one here is not the word after it in the
         * text: the pairs stop at this word (and its [follows]).
         */
        var endsRun: Boolean = false
            internal set

        /**
         * A word that landed in the field but teaches nothing about itself:
         * an autocorrect's own spelling, a word just added by hand, one the
         * user has asked never to see, an unknown one there is no counting.
         * It waits here only so the run of words settles as it stands, and
         * the pairs either side of it are not stitched together across it.
         * Never kept for pairing: a fix to it is not a fix to the user's own
         * typing.
         */
        val contextOnly: Boolean get() = weight <= 0
    }

    /**
     * What one caret move decided about the words waiting here.
     *
     * [dropped] are the ones the caret went back *into* — unlearned, kept a
     * while for pairing with whatever replaces them. [settled] are the ones it
     * jumped clean over: text the user left alone and is not editing, whose
     * anchors this move has just made unreliable, so they leave the queue
     * counting rather than leave it discarded.
     */
    class Caret internal constructor(
        val dropped: List<Dropped>,
        val settled: List<Entry>,
    ) {
        internal companion object {
            val NOTHING = Caret(emptyList(), emptyList())
        }
    }

    /** A word the caret went back into, kept for pairing with its replacement. */
    class Dropped internal constructor(
        val word: String,
        val anchor: Int,
        val origin: WordOrigin,
        val replaces: String?,
        internal val droppedAt: Long,
    )

    private val entries = ArrayDeque<Entry>()
    private val recent = ArrayDeque<Dropped>()
    private var pushes = 0L

    /** An entry just anchored whose [Entry.leads] only the field can tell; see [takeLeadRequest]. */
    private var leadWanted: Entry? = null

    val size: Int get() = entries.size

    fun isEmpty(): Boolean = entries.isEmpty()

    /**
     * Queues a freshly committed [word].
     *
     * Returns whatever had to be pushed out to stay inside [capacity] —
     * already-settled by sheer distance, since the user has typed a hundred
     * words since without going back to them. The caller counts those the same
     * way it counts a drain.
     *
     * [anchor] may be given by a caller that knows where the word ends and
     * whose next caret echo will land somewhere else entirely — a word fixed
     * in place and then left by a tap elsewhere. Left at [UNANCHORED] the
     * first echo anchors it, which is right for every ordinary commit.
     */
    fun push(
        word: String,
        langId: String,
        weight: Int,
        caseTrusted: Boolean = false,
        known: Boolean = false,
        origin: WordOrigin = WordOrigin.TYPED,
        replaces: String? = null,
        anchor: Int = UNANCHORED,
        typed: String = word,
        taps: List<TouchPoint?>? = null,
        keys: KeyTouchModel? = null,
        replacesOrigin: WordOrigin = WordOrigin.TYPED,
        /** What [replaces] became when that is more than [word]: a two-word repair. */
        revised: String? = null,
    ): List<Entry> {
        val entry = Entry(
            word, langId, weight, caseTrusted, known, origin, replaces, typed, taps, keys,
            replacesOrigin, revised, pushIndex = ++pushes,
        )
        if (anchor >= 0) entry.anchor = anchor
        // A caller that knows what this word replaced has just watched the
        // old spelling be rewritten; the copy of it waiting here, the one the
        // caret went back into, is that spelling and must not settle (#160).
        if (replaces != null) {
            val key = WordKey.of(replaces)
            val stitch = Stitch()
            val iterator = entries.iterator()
            while (iterator.hasNext()) {
                val old = iterator.next()
                if (!old.suspended || WordKey.of(old.word) != key) {
                    stitch.kept(old)
                    continue
                }
                // Dated before this push: the replacement is pushed after
                // the drop, as [pairWithDropped]'s two-word rule expects.
                if (!old.contextOnly) {
                    remember(Dropped(old.word, old.anchor, old.origin, old.replaces, pushes - 1))
                }
                stitch.removed(old)
                iterator.remove()
            }
            stitch.kept(entry)
        }
        entries.addLast(entry)
        if (anchor >= 0) inherit(entry, start = anchor - word.length, slack = 0, mayAsk = false)
        if (entries.size <= capacity) return emptyList()
        val overflow = ArrayList<Entry>(entries.size - capacity)
        while (entries.size > capacity) {
            val gone = entries.removeFirst()
            overflow.add(gone)
            // Settled on its own, so the word after it carries it along as
            // the start of its pairs: a long text used to learn none past
            // the first [capacity] words.
            val next = entries.firstOrNull() ?: continue
            if (next.leads.isEmpty() && !gone.endsRun) next.leads = (gone.leads + gone.word).takeLast(LEAD_WORDS)
        }
        return overflow
    }

    /**
     * The caret was reported at [caret]. Returns what the move decided.
     *
     * Anchors every entry still waiting for its commit echo, then judges the
     * ones the caret has moved in front of. The word the caret landed in is
     * [Entry.suspended] — kept, undecided — and the words beyond it are
     * settled, because a caret that never touched them says they were typed
     * and left alone, and their anchors are about to be invalidated by
     * whatever is typed here. A collapsed caret is the only kind that
     * anchors: a range selection is a selection, not a resting place, and
     * anchoring to it would leave entries pointing at text about to be
     * replaced.
     *
     * A word the caret lands in used to be dropped on the spot. That read a
     * spacebar swipe back through a sentence as an edit of every word it
     * crossed, and a caret parked on a word when the keyboard closed as a
     * reason not to learn it (#159, #160). The caret alone decides nothing
     * now: the edits the keyboard makes are what drop a word ([onDeleted],
     * and a commit anchored on top of it), and a suspended word nothing
     * touched settles with the rest.
     */
    fun onCaret(caret: Int): Caret {
        if (caret < 0 || entries.isEmpty()) return Caret.NOTHING
        // Anchors only ever grow, so the newest one answers for all of them:
        // a caret at or past it is ordinary forward typing, which is every
        // keystroke. This runs on the typing path, so that case does no work.
        val newest = entries.last().anchor
        if (newest != UNANCHORED && caret >= newest) return Caret.NOTHING
        // Judge first, anchor second: an entry pushed but not yet anchored is
        // the word this very update belongs to, and it must not be judged by
        // its own echo.
        val settled = ArrayList<Entry>()
        val iterator = entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.anchor == UNANCHORED || entry.anchor <= caret) continue
            if (touchedBy(entry, caret)) {
                entry.suspended = true
                continue
            }
            settled.add(entry)
            iterator.remove()
        }
        if (settled.isNotEmpty()) markGap(settled)
        val dropped = ArrayList<Dropped>()
        val fresh = entries.filter { it.anchor == UNANCHORED }
        // Words anchored together reached the field in one echo, one after
        // the other: the first starts where all of them together do.
        val together = fresh.sumOf { it.word.length } + fresh.size - 1
        for ((i, entry) in fresh.withIndex()) {
            entry.anchor = caret
            dropped += dropUnder(entry)
            if (i == 0) {
                inherit(entry, start = caret - together, slack = fresh.size - 1, mayAsk = true)
            } else {
                previousOf(entry)?.let { if (it.endsRun) handOn(it, entry) }
            }
            pairWithDropped(entry)
        }
        return if (dropped.isEmpty() && settled.isEmpty()) {
            Caret.NOTHING
        } else {
            Caret(dropped, settled)
        }
    }

    /**
     * The keyboard removed `[start, end)` of the field. Returns the words
     * that went with it.
     *
     * Told by the keyboard's own delete paths, before the editor's echo: a
     * backspace, a word delete, a delete swipe or a deleted selection. The
     * caret echo that follows would otherwise read a stretch deleted in one
     * go as text the caret jumped clean over, and settle it (#160). A word
     * the range so much as touches is gone — the trailing space included,
     * since a user backspacing the space after a word is about to change
     * the word. Words wholly after the range move up by its length; words
     * wholly before it are not affected.
     */
    fun onDeleted(start: Int, end: Int): List<Dropped> {
        if (start < 0 || end <= start || entries.isEmpty()) return emptyList()
        val length = end - start
        val dropped = ArrayList<Dropped>()
        val stitch = Stitch()
        val iterator = entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (entry.anchor == UNANCHORED || start >= entry.anchor) {
                // Deleting just after a word takes the first of the words
                // that followed it with it, or at least changes it.
                if (entry.follows.isNotEmpty() && entry.anchor != UNANCHORED &&
                    start - entry.anchor <= RUN_GAP + entry.follows[0].length
                ) {
                    entry.follows = emptyList()
                }
                stitch.kept(entry)
                continue
            }
            if (end <= entry.anchor - entry.word.length - ANCHOR_SLACK) {
                entry.anchor -= length
                stitch.kept(entry)
                continue
            }
            if (!entry.contextOnly) {
                val d = Dropped(entry.word, entry.anchor, entry.origin, entry.replaces, pushes)
                dropped.add(d)
                remember(d)
            }
            stitch.removed(entry)
            iterator.remove()
        }
        return dropped
    }

    /**
     * How a word the caret went back into got there, for a caller pairing a
     * rewrite with what it replaced: the suspended copy still waiting here,
     * else the most recently dropped one of that spelling.
     */
    fun originOf(word: String): WordOrigin? {
        val key = WordKey.of(word)
        return entries.lastOrNull { it.suspended && WordKey.of(it.word) == key }?.origin
            ?: recent.lastOrNull { WordKey.of(it.word) == key }?.origin
    }

    /**
     * Whether [caret] landed in [entry]'s own word rather than somewhere in
     * front of it. The word runs back from its anchor by its own length, and
     * either edge counts: a caret against the first letter is a user about to
     * type in front of the word, which is as much an edit of it as a caret in
     * the middle. [ANCHOR_SLACK] covers the trailing space an editor may or
     * may not have included in the anchor.
     */
    private fun touchedBy(entry: Entry, caret: Int): Boolean =
        caret >= entry.anchor - entry.word.length - ANCHOR_SLACK

    /**
     * A freshly anchored [entry] that starts inside a suspended word is that
     * word rewritten — the one thing that was done to it — so the old copy
     * is dropped, kept for pairing. Judged by where the words *start*: a
     * word typed straight after a suspended one starts at its anchor, not
     * inside it, and is left alone.
     */
    private fun dropUnder(entry: Entry): List<Dropped> {
        val start = entry.anchor - entry.word.length
        var dropped: ArrayList<Dropped>? = null
        val stitch = Stitch()
        val iterator = entries.iterator()
        while (iterator.hasNext()) {
            val old = iterator.next()
            if (old === entry || !old.suspended || old.anchor == UNANCHORED) {
                stitch.kept(old)
                continue
            }
            val oldStart = old.anchor - old.word.length
            if (start < oldStart - ANCHOR_SLACK || start >= old.anchor) {
                stitch.kept(old)
                continue
            }
            // Dated before the entry that landed on it was pushed, which is
            // when a drop-on-touch would have happened: the two-word rule in
            // [pairWithDropped] wants the halves pushed after the drop.
            if (!old.contextOnly) {
                val d = Dropped(old.word, old.anchor, old.origin, old.replaces, entry.pushIndex - 1)
                (dropped ?: ArrayList<Dropped>().also { dropped = it }).add(d)
                remember(d)
            }
            stitch.removed(old)
            iterator.remove()
        }
        return dropped.orEmpty()
    }

    /**
     * Ties [sample], the glide that committed [word], to the newest copy of
     * the word waiting here, so it settles with the word and never without
     * it. False when nothing is waiting: learning off, or a word the commit
     * did not queue.
     */
    fun attachGlide(word: String, sample: GlideShapeSample): Boolean {
        val key = WordKey.of(word)
        val entry = entries.lastOrNull { !it.contextOnly && WordKey.of(it.word) == key } ?: return false
        entry.glideShape = sample
        return true
    }

    /**
     * Drops [word] outright — the user took the commit back by hand (undoing
     * an autocorrect, re-picking from the strip), which is a statement about
     * the word rather than about the text around it.
     */
    fun drop(word: String) {
        val key = WordKey.of(word)
        val stitch = Stitch()
        val iterator = entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (WordKey.of(entry.word) != key) {
                stitch.kept(entry)
                continue
            }
            stitch.removed(entry)
            iterator.remove()
        }
    }

    /** Everything still queued, emptying the buffer. */
    fun drain(): List<Entry> {
        recent.clear()
        leadWanted = null
        if (entries.isEmpty()) return emptyList()
        val all = entries.toList()
        entries.clear()
        return all
    }

    /** Throws the queue away unsettled — nothing in it counts. */
    fun clear() {
        entries.clear()
        recent.clear()
        leadWanted = null
    }

    /**
     * The entry the last [onCaret] anchored somewhere its neighbours here
     * cannot say what stands in front of it, taken once: the caller reads
     * the field in front of the caret ([wordsBefore]) and answers with
     * [lead]. Null nearly always; never while typing on at the end.
     */
    fun takeLeadRequest(): Entry? = leadWanted.also { leadWanted = null }

    /** [words], oldest first, stand right in front of [entry] in the text. */
    fun lead(entry: Entry, words: List<String>) {
        if (entry.leads.isEmpty() && entries.any { it === entry }) entry.leads = words.takeLast(LEAD_WORDS)
    }

    /**
     * What is waiting, written down for [restore], or null when nothing is.
     * Words, how they were committed and where their runs break; never the
     * taps or the glide strokes, and never a position in a field the next
     * process will not be looking at.
     */
    fun save(): String? = snapshot()?.encode()

    /**
     * What [save] would write, copied out of the queue as it stands and not
     * yet encoded, or null when nothing is waiting. Taken on the thread the
     * buffer lives on; the copy shares nothing that changes, so
     * [Snapshot.encode] can run on another one while the queue moves on.
     */
    fun snapshot(): Snapshot? {
        if (entries.isEmpty()) return null
        val saved = entries.map { e ->
            Saved(
                word = e.word, lang = e.langId, weight = e.weight, caseTrusted = e.caseTrusted,
                known = e.known, origin = e.origin.name, replaces = e.replaces,
                replacesOrigin = e.replacesOrigin.name, revised = e.revised, suspect = e.suspect,
                leads = e.leads, follows = e.follows, endsRun = e.endsRun,
            )
        }
        return Snapshot(saved)
    }

    /** The waiting words as they stood at [snapshot]. */
    class Snapshot internal constructor(private val saved: List<Saved>) {
        fun encode(): String = json.encodeToString(saved)
    }

    private fun remember(d: Dropped) {
        recent.addLast(d)
        while (recent.size > RECENT_CAPACITY) recent.removeFirst()
    }

    /**
     * [entry] has just been anchored: if a recently dropped word ended about
     * where this one does and this one is a slip away from it, this is that
     * word fixed. A caller that already knows what the entry replaced has
     * said so at push, and that knowledge is not overwritten by a guess.
     */
    private fun pairWithDropped(entry: Entry) {
        if (recent.isEmpty() || entry.replaces != null || entry.contextOnly) return
        val iterator = recent.iterator()
        while (iterator.hasNext()) {
            val d = iterator.next()
            if (WordKey.of(d.word) == WordKey.of(entry.word)) continue
            val limit = if (d.word.length >= CorrectionMemory.LONG_WORD_LENGTH) {
                CorrectionMemory.MAX_EDITS_LONG
            } else {
                CorrectionMemory.MAX_EDITS
            }
            if (near(entry.anchor, d.anchor, entry.word.length - d.word.length) &&
                EditOps.distance(d.word, entry.word) <= limit
            ) {
                entry.replaces = d.word
                entry.replacesOrigin = d.origin
                entry.suspect = true
                iterator.remove()
                return
            }
            // A fat-fingered space put back: the word before this one was
            // committed after the drop, and the two together are what the old
            // word was meant to be ("thisbis" → "this" + "is").
            val previous = previousOf(entry) ?: continue
            if (previous.pushIndex <= d.droppedAt || previous.replaces != null) continue
            val joined = previous.word + " " + entry.word
            if (near(entry.anchor, d.anchor, joined.length - d.word.length) &&
                EditOps.distance(d.word, joined) <= limit
            ) {
                entry.replaces = d.word
                entry.replacesOrigin = d.origin
                entry.revised = joined
                entry.suspect = true
                iterator.remove()
                return
            }
        }
    }

    /**
     * The caret jumped back and [settled] the words beyond it. Whatever is
     * typed next goes in front of them, so the word now last in the text
     * before the gap ends its run here, and — when it stands right against
     * the first of them — keeps them as the words that follow it.
     */
    private fun markGap(settled: List<Entry>) {
        val before = entries.filter { it.anchor != UNANCHORED }.maxByOrNull { it.anchor } ?: return
        before.endsRun = true
        val first = settled.minByOrNull { it.anchor } ?: return
        if (!adjacent(before, first.anchor - first.word.length, 0)) return
        val after = ArrayList<String>(FOLLOW_WORDS)
        for (e in settled.sortedBy { it.anchor }) {
            after.add(e.word)
            if (after.size >= FOLLOW_WORDS) break
            if (e.endsRun) {
                after.addAll(e.follows.take(FOLLOW_WORDS - after.size))
                break
            }
        }
        before.follows = after
    }

    /**
     * [entry] was just anchored, starting at [start]. Typed straight after
     * the word in front of it here, it takes over that word's place before a
     * gap ([handOn]); typed anywhere else, the word in front ends its run,
     * and what stands in front of [entry] has to be read off the field
     * ([takeLeadRequest]) when [mayAsk].
     */
    private fun inherit(entry: Entry, start: Int, slack: Int, mayAsk: Boolean) {
        val previous = previousOf(entry) ?: return
        if (previous.anchor == UNANCHORED) return
        if (adjacent(previous, start, slack)) {
            if (previous.endsRun) handOn(previous, entry)
            return
        }
        previous.endsRun = true
        if (mayAsk && entry.leads.isEmpty()) leadWanted = entry
    }

    /**
     * [to] now stands where [from]'s run ended: the gap and the words after
     * it are [to]'s. Unless [to] is the first of those words rewritten in
     * place ("store" made "stores"), which then follows [to] no longer.
     */
    private fun handOn(from: Entry, to: Entry) {
        to.endsRun = true
        if (to.follows.isEmpty()) {
            val after = from.follows
            to.follows = if (after.isNotEmpty() && rewrites(after[0], to.word)) after.drop(1) else after
        }
        from.endsRun = false
        from.follows = emptyList()
    }

    private fun rewrites(old: String, word: String): Boolean =
        WordKey.of(old) == WordKey.of(word) ||
            old.length >= REWRITE_MIN_LENGTH &&
            (word.startsWith(old, ignoreCase = true) || EditOps.distance(old.lowercase(), word.lowercase()) <= 1)

    /**
     * Whether a word starting at [start] follows [previous]: a space or a
     * mark between them, and [slack] more for words that arrived in one
     * echo. Backwards as far as [previous]'s own start, since an editor that
     * echoes late can anchor a word a few letters into the next one; only a
     * word starting in front of it is somewhere else.
     */
    private fun adjacent(previous: Entry, start: Int, slack: Int): Boolean =
        start - previous.anchor in -(previous.word.length + ANCHOR_SLACK + slack)..(RUN_GAP + slack)

    /**
     * Keeps the runs whole while entries are taken out: a word removed at
     * the end of a run hands the gap to the word kept in front of it, and
     * one with [Entry.leads] hands those to the word kept after it.
     */
    private class Stitch {
        private var previous: Entry? = null
        private var leads: List<String>? = null

        fun kept(entry: Entry) {
            leads?.let { if (entry.leads.isEmpty()) entry.leads = it }
            leads = null
            previous = entry
        }

        fun removed(entry: Entry) {
            if (entry.endsRun) {
                previous?.let { p ->
                    p.endsRun = true
                    if (p.follows.isEmpty()) p.follows = entry.follows
                }
            }
            if (entry.leads.isNotEmpty() && leads == null) leads = entry.leads
        }
    }

    private fun previousOf(entry: Entry): Entry? {
        var previous: Entry? = null
        for (e in entries) {
            if (e === entry) return previous
            previous = e
        }
        return null
    }

    private fun near(anchor: Int, oldAnchor: Int, lengthDelta: Int): Boolean =
        abs(anchor - oldAnchor) <= abs(lengthDelta) + ANCHOR_SLACK

    companion object {
        internal const val UNANCHORED = -1

        /**
         * Words held before the oldest is settled by distance. Long enough to
         * cover a paragraph the user may still scroll back through, short
         * enough that someone writing an essay in one field still teaches the
         * keyboard their vocabulary before they finish.
         *
         * Every committed word waits here since #101, not only the ones no
         * dictionary knows, so this is a whole message's worth rather than a
         * handful of new words — the figure the request asked for by name.
         */
        const val DEFAULT_CAPACITY = 500

        /** Dropped words kept for pairing with whatever replaces them. */
        const val RECENT_CAPACITY = 8

        /**
         * How far a replacement's anchor may sit from the dropped word's,
         * beyond the difference in their lengths. Editors anchor a commit
         * before or after its trailing space depending on how they coalesce
         * echoes, so one character either way is the same place.
         */
        const val ANCHOR_SLACK = 2

        /**
         * The most characters between two words that still makes them
         * neighbours in the text: a space, or a mark and a space, or a dash
         * with a space either side.
         */
        const val RUN_GAP = 3

        /** Words kept in front of an entry ([Entry.leads]): as far back as a pair reaches. */
        const val LEAD_WORDS = 3

        /** Words kept after an entry ([Entry.follows]). */
        const val FOLLOW_WORDS = 2

        /** Shortest following word a word typed against it is read as rewriting ([handOn]). */
        private const val REWRITE_MIN_LENGTH = 3

        private val json = Json { ignoreUnknownKeys = true }

        /**
         * The entries [save] wrote, to be settled as they stand: nobody is
         * proofreading text a dead process was showing. Empty for anything
         * unreadable.
         */
        fun restore(text: String): List<Entry> {
            val saved = runCatching { json.decodeFromString<List<Saved>>(text) }.getOrNull() ?: return emptyList()
            return saved.map { s ->
                Entry(
                    s.word, s.lang, s.weight, s.caseTrusted, s.known, originOf(s.origin), s.replaces,
                    replacesOrigin = originOf(s.replacesOrigin), revised = s.revised,
                ).apply {
                    suspect = s.suspect
                    leads = s.leads
                    follows = s.follows
                    endsRun = s.endsRun
                }
            }
        }

        private fun originOf(name: String): WordOrigin =
            WordOrigin.entries.firstOrNull { it.name == name } ?: WordOrigin.TYPED

        /**
         * Up to [count] words, oldest first, that stand in [text] in front of
         * [word], which [text] ends with (a space or a mark after it allowed).
         * Empty when it does not end with [word], or nothing learnable stands
         * right in front of it; the words stop at anything that is not one.
         */
        fun wordsBefore(text: String, word: String, count: Int = LEAD_WORDS): List<String> {
            val trimmed = text.trimEnd { !WordContext.isWordChar(it) && !it.isDigit() }
            if (!trimmed.endsWith(word, ignoreCase = true)) return emptyList()
            val rest = trimmed.dropLast(word.length)
            // Glued on to something: the word was not where the caret said.
            if (rest.isNotEmpty() && !rest.last().isWhitespace() && WordContext.isWordChar(rest.last())) return emptyList()
            val out = ArrayList<String>(count)
            for (token in rest.trimEnd().split(Regex("\\s+")).asReversed()) {
                val clean = token.trim { !WordContext.isWordChar(it) && !it.isDigit() }
                if (clean.isEmpty() || !WordContext.isLearnableWord(clean)) break
                out.add(clean)
                if (out.size >= count) break
            }
            return out.asReversed()
        }
    }

    /** One waiting word as [save] writes it. */
    @Serializable
    internal class Saved(
        val word: String,
        val lang: String = "",
        val weight: Int = 1,
        val caseTrusted: Boolean = false,
        val known: Boolean = false,
        val origin: String = "TYPED",
        val replaces: String? = null,
        val replacesOrigin: String = "TYPED",
        val revised: String? = null,
        val suspect: Boolean = false,
        val leads: List<String> = emptyList(),
        val follows: List<String> = emptyList(),
        val endsRun: Boolean = false,
    )
}
