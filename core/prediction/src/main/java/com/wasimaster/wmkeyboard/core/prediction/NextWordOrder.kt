package com.wasimaster.wmkeyboard.core.prediction

/**
 * How the user's own next words and a language model's share the strip.
 *
 * Every habit used to come before any model. After a common word a
 * well-used keyboard has enough habits to fill the strip by themselves, most
 * of them picked by the last word alone, so a model that reads the whole
 * sentence was never seen. A simulated history that did not match the text
 * put the first guess at 7% that way, against 20% for this order with the
 * English context model. One that matched it closely put it at 20% against
 * 15%. So neither side may shut the other out.
 */
internal object NextWordOrder {

    /** A triple typed once is as often chance as habit. */
    private const val LEAD_COUNT = 2

    /** The share of what followed the same two words that a habit needs to lead. */
    private const val LEAD_SHARE = 0.3

    /**
     * The first of [triples], the words that followed the same two words,
     * best first, when it is a habit strong enough to go before a model's
     * words; null otherwise. [count] is how often each one was typed there.
     */
    fun lead(triples: List<String>, count: (String) -> Int): String? {
        val first = triples.firstOrNull() ?: return null
        val typed = count(first)
        if (typed < LEAD_COUNT) return null
        var total = typed
        for (i in 1 until triples.size) {
            total += count(triples[i])
            if (typed < LEAD_SHARE * total) return null
        }
        return first
    }

    /**
     * [lead] first, then [model] and [habits] in turn, the model's word
     * before the user's. With nothing from a model this is [habits] as they
     * were, since [lead] is their first.
     */
    fun blend(lead: String?, habits: Collection<String>, model: Collection<String>): LinkedHashSet<String> {
        val out = LinkedHashSet<String>()
        if (lead != null) out.add(lead)
        val own = habits.iterator()
        val read = model.iterator()
        while (own.hasNext() || read.hasNext()) {
            addNext(read, out)
            addNext(own, out)
        }
        return out
    }

    /** Adds the next word of [from] that [out] does not hold yet. */
    private fun addNext(from: Iterator<String>, out: LinkedHashSet<String>) {
        while (from.hasNext()) if (out.add(from.next())) return
    }
}
