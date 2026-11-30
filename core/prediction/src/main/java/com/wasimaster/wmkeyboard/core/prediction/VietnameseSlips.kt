package com.wasimaster.wmkeyboard.core.prediction

/**
 * The keys behind a composed Vietnamese word, and what the engine needs of the
 * input method to read them another way. The method itself is the keyboard's
 * (`core:input`), so it comes in as functions.
 *
 * Public so its tests in `:app` can reach it.
 */
class VietnameseKeys(
    /** The buffer as typed: `ngieeng` behind `ngiêng`. */
    val keys: String,
    /** The word a buffer composes. */
    val compose: (String) -> String,
    /** Whether a word is spelled like a Vietnamese syllable. */
    val isSyllable: (String) -> Boolean,
    /** The composed word with its onset spelled right and every letter kept, in lower case: nghiêng for `ngiêng`. */
    val respelled: String? = null,
    /** The composed word under the tones its ending can carry, when it has another: các and cạc for `càc`. */
    val retoned: List<String> = emptyList(),
)

/**
 * What a run of Telex or VNI keys would have spelled had one of them gone
 * right.
 *
 * Read from the keys and not from the word they made, because that is where
 * the finger was. A mark is a key of its own, so one wrong key can change a
 * letter, a mark or both, and no one edit to the word need be the slip that
 * was made. It works the other way too: f and j are not neighbours, so no
 * slip is ever read as à for ạ.
 */
object VietnameseSlips {

    /** Longer than the keys of any syllable with a correction or two in them (`nghieengsf`). */
    private const val MAX_KEYS = 14

    /** Fewer keys than this leave too much room: one slip in two keys reaches half the syllables. */
    private const val MIN_KEYS = 3

    /**
     * The syllables one slip away from [keys], each with the price of its
     * cheapest slip, on the walk's own scale ([FuzzyBeamSearch]): a key beside
     * the one meant, a key too many, or two in the wrong order.
     *
     * [proximity] is the layout on screen. [touch] is where each key's tap
     * landed, when there is one for every key, and prices a neighbour by how
     * far the tap leaned towards it, as the walk does. [habits] makes the
     * slips this hand has shown itself to make cheaper.
     *
     * Whether a word is one anybody uses is not asked here.
     */
    fun readings(
        keys: VietnameseKeys,
        proximity: KeyProximity,
        touch: List<TouchPoint?>? = null,
        model: KeyTouchModel? = null,
        habits: EditHabits = EditHabits.NONE,
    ): Map<String, Double> {
        val typed = keys.keys.lowercase()
        if (typed.length !in MIN_KEYS..MAX_KEYS) return emptyMap()
        val own = keys.compose(typed)
        val found = HashMap<String, Double>()
        // Many slips spell the same word: composed once, and asked about once.
        val tried = HashMap<String, String?>()
        fun consider(slip: String, cost: Double) {
            val word = tried.getOrPut(slip) {
                keys.compose(slip).takeIf { it != own && keys.isSyllable(it) }
            } ?: return
            found.merge(word, cost, ::minOf)
        }

        val taps = touch?.takeIf { it.size == typed.length && model != null }
        for (i in typed.indices) {
            for (meant in proximity.neighborsOf(typed[i])) {
                if (meant == typed[i]) continue
                val price = neighbourCost(typed[i], meant, taps?.get(i), model)
                consider(
                    typed.replaceRange(i, i + 1, meant.toString()),
                    discounted(price, habits.substitution(typed[i], meant)),
                )
            }
        }
        for (i in typed.indices) {
            val doubled = (i > 0 && typed[i - 1] == typed[i]) || (i + 1 < typed.length && typed[i + 1] == typed[i])
            val price = if (doubled) FuzzyBeamSearch.COST_DELETE_DOUBLED else FuzzyBeamSearch.COST_DELETION
            consider(typed.removeRange(i, i + 1), discounted(price, habits.deletion(typed[i])))
        }
        for (i in 0 until typed.length - 1) {
            if (typed[i] == typed[i + 1]) continue
            val price = if (proximity.sameHand(typed[i], typed[i + 1])) {
                FuzzyBeamSearch.COST_TRANSPOSITION_SAME_HAND
            } else {
                FuzzyBeamSearch.COST_TRANSPOSITION
            }
            consider(typed.substring(0, i) + typed[i + 1] + typed[i] + typed.substring(i + 2), price)
        }
        return found
    }

    /** The walk's substitution price for a key beside the one meant: `substitution_cost` in `wm-engine`. */
    private fun neighbourCost(typed: Char, meant: Char, tap: TouchPoint?, model: KeyTouchModel?): Double {
        val near = FuzzyBeamSearch.COST_SUB_ADJACENT
        if (tap == null || model == null || !model.knows(typed) || !model.knows(meant)) return near
        val gap = model.logLikelihood(tap, typed) - model.logLikelihood(tap, meant)
        return near + gap.coerceIn(0.0, FuzzyBeamSearch.COST_SUB_FAR - near)
    }

    /** [cost] with a learned habit's share off it, never under the cheapest slip: the walk's `discounted` in `wm-engine`. */
    private fun discounted(cost: Double, shrink: Double): Double =
        if (shrink <= 0.0) cost else maxOf(FuzzyBeamSearch.HABIT_FLOOR, cost * (1.0 - shrink))
}
