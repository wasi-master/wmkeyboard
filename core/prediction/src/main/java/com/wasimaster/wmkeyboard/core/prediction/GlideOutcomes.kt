package com.wasimaster.wmkeyboard.core.prediction

import com.wasimaster.wmkeyboard.core.util.SnapshotFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * What the user did with the words a glide gave them, remembered as a nudge
 * on the next decode (issue #52): a word picked off the strip *over* the one
 * the stroke was read as, and a word backspaced the moment it landed.
 *
 * The decoder cannot tell `not` from `nor` on shape, and a user who writes
 * both has no rank adjustment that helps — lifting one sinks the other. What
 * separates them is what the user did last time the stroke came up, and that
 * is a fact about the *pair*: choosing `nor` over `not` says nothing about
 * `nor` against `now`. So the store keeps pairs, `(rejected, chosen)`, with a
 * strength that grows two a pick and is undone by a pick the other way, and
 * single words with a strength that grows one an immediate undo. Both fade
 * with use rather than time: a row loses a unit every [DECAY_INTERVAL]
 * observations it goes unrefreshed, so a habit the user has stopped
 * correcting stops being corrected for.
 *
 * Applied in nats on the decoder's own scores, before the context rerank and
 * beside the user's rank adjustments, and bounded: a word can be lifted at
 * most [MAX_LIFT_NATS] — one close-call margin, so a couple of consistent picks
 * flip a close call and the ambiguity picker stops asking about it — and sunk
 * at most [MAX_DROP_NATS]. A pair corrected the same way three times
 * ([TAUGHT_STRENGTH]) is taught rather than a habit, and lifts its word by
 * [MAX_TAUGHT_LIFT_NATS], enough to overturn a reading a list counts a few
 * dozen times as often (#1051: German `machst` glided as `macht` however often
 * it was put right). One pick the other way drops it back under the line.
 * Only for words with the same first and last letters, which a stroke cannot
 * tell apart; `an` and `am` end on different keys, and a taught lift there
 * turned every `an` into `am`. Nor for Vietnamese words that differ only in
 * their marks, which the words before them decide between.
 *
 * Nothing here is text. Words are stored as the first eight bytes of a
 * salted SHA-256, the salt is rotated when the store is cleared, and a row
 * carries a strength and a logical age — no stroke, no coordinates, no
 * timestamp. The file is a device-local record of the decoder's mistakes,
 * not a vocabulary, which is why it does not travel in a backup.
 *
 * The same shape as [WordRanks]: mutations on the keyboard's thread under
 * the lock, an immutable [View] published whole for the decode thread.
 */
class GlideOutcomes(private val storageFile: File?) {

    internal data class PairKey(val rejected: String, val chosen: String)

    private class Evidence(val strength: Int, val epoch: Long)

    @Serializable
    private data class PairRow(val r: String, val c: String, val s: Int, val e: Long)

    @Serializable
    private data class UndoRow(val w: String, val s: Int, val e: Long)

    @Serializable
    private data class Snapshot(
        val version: Int = VERSION,
        val epoch: Long = 0L,
        val pairs: List<PairRow> = emptyList(),
        val undone: List<UndoRow> = emptyList(),
    )

    /**
     * The store as the decoder reads it: every row's strength as it stands
     * now. Replaced whole on each change.
     */
    class View internal constructor(
        private val pairs: Map<PairKey, Int>,
        private val undone: Map<String, Int>,
    ) {
        val isEmpty: Boolean get() = pairs.isEmpty() && undone.isEmpty()

        /**
         * One nat shift per candidate in [words], index-aligned, or null when
         * no row here concerns any of them — the common case, and the one the
         * decode path should pay nothing for.
         *
         * A pair only speaks when both its words are in the pool: the user
         * chose one *over* the other, and that says nothing about either
         * against a third word.
         *
         * [drawnAlike] is true for two words only the sentence can tell apart
         * (Vietnamese việt and viết). Such a pair is never taught: a taught
         * lift is larger than anything the words before it can say, so every
         * việt would come out viết.
         */
        fun adjustments(
            words: List<String>,
            drawnAlike: (String, String) -> Boolean = { _, _ -> false },
        ): DoubleArray? {
            if (isEmpty || words.isEmpty()) return null
            val keys = Array(words.size) { keyOf(words[it]) }
            val out = DoubleArray(words.size)
            var any = false
            for (i in words.indices) {
                val keyI = keys[i] ?: continue
                var lift = 0.0
                var taught = false
                var drop = (undone[keyI] ?: 0) * UNDONE_NATS
                for (j in words.indices) {
                    if (j == i) continue
                    val keyJ = keys[j] ?: continue
                    pairs[PairKey(keyJ, keyI)]?.let {
                        lift += it * CHOSEN_NATS
                        // Only a pair the stroke cannot tell apart is taught:
                        // the decoder reads a word's first and last letters off
                        // where the finger went down and lifted, so `an` and
                        // `am` are told apart by the lift. Taught there, the
                        // lift forced `am` on every `an` drawn to the `n`.
                        if (it >= TAUGHT_STRENGTH && sameEnds(words[i], words[j]) && !drawnAlike(words[i], words[j])) {
                            taught = true
                        }
                    }
                    pairs[PairKey(keyI, keyJ)]?.let { drop += it * REJECTED_NATS }
                }
                // Corrected the same way three times: the user has said what
                // the stroke means, and a list that counts the other word more
                // often is no answer to that (#1051).
                val ceiling = if (taught) MAX_TAUGHT_LIFT_NATS else MAX_LIFT_NATS
                if (taught) lift = MAX_TAUGHT_LIFT_NATS
                val delta = (lift - drop).coerceIn(-MAX_DROP_NATS, ceiling)
                if (delta != 0.0) {
                    out[i] = delta
                    any = true
                }
            }
            return if (any) out else null
        }

        internal companion object {
            val EMPTY = View(emptyMap(), emptyMap())
        }
    }

    private val pairs = LinkedHashMap<PairKey, Evidence>()
    private val undone = LinkedHashMap<String, Evidence>()
    private var epoch = 0L
    private val json = Json { ignoreUnknownKeys = true }
    private var dirty = false
    private val snapshotFile = storageFile?.let(::SnapshotFile)

    /**
     * Whether the decoder should read the store at all — the "learn my swipe
     * style" setting. Off leaves what was learned on disk and applies none of
     * it, so switching back on picks up where it left off.
     */
    @Volatile
    var applied: Boolean = true

    @Volatile
    private var published: View = View.EMPTY

    init {
        load()
    }

    /** Lock-free view for the decode thread; [View.EMPTY] while [applied] is off. */
    fun view(): View = if (applied) published else View.EMPTY

    /**
     * The user took [chosen] off the strip in place of [rejected], the word
     * the stroke was read as. Strengthens the pair, weakens the reverse pair
     * by the same amount — a later pick the other way is counter-evidence,
     * not a second habit — and repays one undo strike against [chosen].
     * False when either is not a word this store keeps, or they are the same.
     */
    @Synchronized
    fun observeAlternative(rejected: String, chosen: String): Boolean {
        val r = keyOf(rejected) ?: return false
        val c = keyOf(chosen) ?: return false
        if (r == c) return false
        epoch++
        val key = PairKey(r, c)
        pairs[key] = Evidence(minOf(effective(pairs[key]) + ALTERNATIVE_STEP, STRENGTH_CAP), epoch)
        weaken(pairs, PairKey(c, r), ALTERNATIVE_STEP)
        untaught(PairKey(c, r))
        weaken(undone, c, 1)
        settle()
        return true
    }

    /**
     * One pick the other way takes a taught pair back to a nudge, however
     * many times it was taught (#1250). Strength runs to [STRENGTH_CAP], so a
     * pair taught four times or more stood at the line after one step back
     * and kept forcing its word over the one the user had just put back.
     */
    private fun untaught(key: PairKey) {
        val evidence = pairs[key] ?: return
        if (effective(evidence) >= TAUGHT_STRENGTH) {
            pairs[key] = Evidence(TAUGHT_STRENGTH - ALTERNATIVE_STEP, epoch)
        }
    }

    /**
     * The user backspaced [word] the moment a glide committed it. Weaker than
     * naming an alternative on purpose: an undo says the reading was wrong
     * without saying what was right.
     */
    @Synchronized
    fun observeImmediateUndo(word: String): Boolean {
        val w = keyOf(word) ?: return false
        epoch++
        undone[w] = Evidence(minOf(effective(undone[w]) + UNDO_STEP, STRENGTH_CAP), epoch)
        settle()
        return true
    }

    @Synchronized
    fun isEmpty(): Boolean = pairs.isEmpty() && undone.isEmpty()

    /** Whether [rejected] → [chosen] has been corrected often enough to be taught ([TAUGHT_STRENGTH]). */
    @Synchronized
    fun isTaught(rejected: String, chosen: String): Boolean {
        val r = keyOf(rejected) ?: return false
        val c = keyOf(chosen) ?: return false
        return effective(pairs[PairKey(r, c)]) >= TAUGHT_STRENGTH
    }

    fun save() {
        val file = snapshotFile ?: return
        val (ticket, snapshot) = synchronized(this) {
            if (!dirty) return
            dirty = false
            file.ticket() to Snapshot(
                version = VERSION,
                epoch = epoch,
                pairs = pairs.map { (k, e) -> PairRow(k.rejected, k.chosen, e.strength, e.epoch) },
                undone = undone.map { (w, e) -> UndoRow(w, e.strength, e.epoch) },
            )
        }
        // Encoded and written outside the lock, so the store stays usable while
        // the file goes to disk. A failed write makes the store dirty again, so
        // the next save retries rather than assuming it landed.
        if (!file.write(ticket) { json.encodeToString(snapshot) }) markUnsaved()
    }

    @Synchronized
    private fun markUnsaved() {
        dirty = true
    }

    /** Re-reads the file after the settings app deleted or replaced it. */
    @Synchronized
    fun reload() {
        snapshotFile?.supersede()
        pairs.clear()
        undone.clear()
        epoch = 0L
        load()
        dirty = false
    }

    /**
     * Forgets everything.
     */
    @Synchronized
    fun clear() {
        pairs.clear()
        undone.clear()
        epoch = 0L
        publish()
        // The delete is the write; stay dirty only if it failed, so the next
        // save overwrites the stale file with the empty snapshot.
        dirty = snapshotFile?.delete() == false
    }

    /**
     * The key [word] is filed under, or null when it is not a word this
     * store keeps. Public for tests.
     */
    fun fingerprint(word: String): Long? = keyOf(word)?.hashCode()?.toLong()

    private fun effective(evidence: Evidence?): Int {
        evidence ?: return 0
        val age = (epoch - evidence.epoch).coerceAtLeast(0L)
        val lost = (age / DECAY_INTERVAL).coerceAtMost(STRENGTH_CAP.toLong()).toInt()
        return (evidence.strength - lost).coerceAtLeast(0)
    }

    private fun <K> weaken(rows: MutableMap<K, Evidence>, key: K, by: Int) {
        val evidence = rows[key] ?: return
        val left = effective(evidence) - by
        if (left > 0) rows[key] = Evidence(left, epoch) else rows.remove(key)
    }

    private fun settle() {
        prune()
        trim(pairs, MAX_PAIRS)
        trim(undone, MAX_UNDONE)
        publish()
        dirty = true
    }

    private fun prune() {
        pairs.entries.removeAll { effective(it.value) <= 0 }
        undone.entries.removeAll { effective(it.value) <= 0 }
    }

    private fun <K> trim(rows: LinkedHashMap<K, Evidence>, capacity: Int) {
        while (rows.size > capacity) {
            val weakest = rows.entries.minWithOrNull(
                compareBy<Map.Entry<K, Evidence>>({ effective(it.value) }, { it.value.epoch }),
            ) ?: return
            rows.remove(weakest.key)
        }
    }

    private fun publish() {
        published = if (pairs.isEmpty() && undone.isEmpty()) {
            View.EMPTY
        } else {
            View(
                pairs.entries.associate { it.key to effective(it.value) },
                undone.entries.associate { it.key to effective(it.value) },
            )
        }
    }

    private fun load() {
        val file = storageFile ?: return
        if (!file.exists()) return
        runCatching {
            val snapshot = json.decodeFromString<Snapshot>(file.readText())
            if (snapshot.version != VERSION || snapshot.epoch < 0L) return@runCatching
            epoch = snapshot.epoch
            for (row in snapshot.pairs) {
                if (row.r == row.c || row.e < 0L || row.e > epoch) continue
                val key = PairKey(row.r, row.c)
                val strength = row.s.coerceIn(1, STRENGTH_CAP)
                val current = pairs[key]
                if (current == null || current.strength < strength) pairs[key] = Evidence(strength, row.e)
            }
            for (row in snapshot.undone) {
                if (row.e < 0L || row.e > epoch) continue
                val strength = row.s.coerceIn(1, STRENGTH_CAP)
                val current = undone[row.w]
                if (current == null || current.strength < strength) undone[row.w] = Evidence(strength, row.e)
            }
            prune()
            trim(pairs, MAX_PAIRS)
            trim(undone, MAX_UNDONE)
        }
        publish()
    }

    companion object {
        private const val VERSION = 2

        /** Strength a strip pick adds to `(rejected, chosen)`. */
        const val ALTERNATIVE_STEP = 2

        /** Strength an immediate undo adds to the undone word; weaker on purpose. */
        const val UNDO_STEP = 1

        const val STRENGTH_CAP = 8

        /** Observations a row goes unrefreshed before it loses one unit of strength. */
        const val DECAY_INTERVAL = 64L

        const val MAX_PAIRS = 256
        const val MAX_UNDONE = 128

        /** Nats per unit of strength on the word the user chose, when the word it beat is in the pool. */
        const val CHOSEN_NATS = 0.35

        /** Nats per unit on the word the user passed over, when the word they took is in the pool. */
        const val REJECTED_NATS = 0.04

        /** Nats per unit on a word the user backspaced straight away. */
        const val UNDONE_NATS = 0.10

        /**
         * The most a word is ever lifted.
         */
        const val MAX_LIFT_NATS = 1.2

        /**
         * Pair strength at which a correction is taught, not a nudge: three
         * picks or undo-and-retypes ([ALTERNATIVE_STEP] each) the same way.
         */
        const val TAUGHT_STRENGTH = 3 * ALTERNATIVE_STEP

        /**
         * What a taught pair lifts its word by: e^4, about 55 times the
         * frequency, which covers an inflection against its commoner sibling
         * (`machst` and `macht`, `gehen` and `geben`) and stops short of a
         * word the lists barely hold.
         */
        const val MAX_TAUGHT_LIFT_NATS = 4.0

        /**
         * Whether [a] and [b] start and end on the same letters, case aside:
         * a pair the decoder, which reads the ends off where the finger went
         * down and lifted, cannot tell apart, and so one a pair can teach.
         */
        fun sameEnds(a: String, b: String): Boolean {
            if (a.isEmpty() || b.isEmpty()) return false
            return Character.toLowerCase(a.codePointAt(0)) == Character.toLowerCase(b.codePointAt(0)) &&
                Character.toLowerCase(a.codePointBefore(a.length)) == Character.toLowerCase(b.codePointBefore(b.length))
        }

        /** The most a word is ever sunk. */
        const val MAX_DROP_NATS = 0.4

        private const val MIN_WORD_LENGTH = 2
        private const val MAX_WORD_LENGTH = UserLexicon.MAX_WORD_LENGTH

        private const val ZWNJ = 0x200C
        private const val ZWJ = 0x200D

        private fun keyOf(word: String): String? {
            val folded = WordKey.of(word)
            val out = StringBuilder(folded.length)
            var letters = 0
            var at = 0
            while (at < folded.length) {
                val cp = folded.codePointAt(at)
                at += Character.charCount(cp)
                if (cp == '\''.code || cp == '’'.code) continue
                val type = Character.getType(cp)
                val wordly = Character.isLetter(cp) ||
                    type == Character.NON_SPACING_MARK.toInt() ||
                    type == Character.COMBINING_SPACING_MARK.toInt() ||
                    cp == ZWNJ || cp == ZWJ
                if (!wordly) return null
                out.appendCodePoint(cp)
                letters++
            }
            return if (letters in MIN_WORD_LENGTH..MAX_WORD_LENGTH) out.toString() else null
        }
    }
}
