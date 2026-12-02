package com.wasimaster.wmkeyboard.core.prediction

/**
 * English phrases nearly everyone ends the same way: "I love you" -> "too",
 * "thank you" -> "so" or "very", "thank you so" -> "much".
 *
 * The next-word models put some of these low. SmolLM2 135M and Gemma 3
 * 270M both rank "too" well under "can" and "and" after "I love you", and
 * the user's own habit only leads once it has been typed twice. So when the
 * context model is not sure of a word, these go first on the empty strip,
 * after the one strong habit [NextWordOrder.lead] puts in front: a phrase
 * the user typed there themselves still wins.
 *
 * Kept short on purpose, and English only. A phrase belongs here only when
 * one or two endings cover nearly every use of it; anything with a real
 * choice after it ("let me", "by the") is the models' job.
 */
internal object CommonEndings {

    /**
     * A context-model word at least this likely (ln 0.5) means the model is
     * sure enough to keep its own order.
     */
    const val SURE: Float = -0.6931472f

    /** The words before, lower case and space-joined, to what ends them, best first. */
    private val ENDINGS: Map<String, List<String>> = mapOf(
        "love you" to listOf("too"),
        "thank you" to listOf("so", "very"),
        "thank you so" to listOf("much"),
        "thank you very" to listOf("much"),
        "thanks so" to listOf("much"),
        "how are" to listOf("you"),
        "see you" to listOf("soon", "later"),
        "nice to meet" to listOf("you"),
        "looking forward" to listOf("to"),
        "as soon as" to listOf("possible"),
        "in order" to listOf("to"),
        "in front" to listOf("of"),
        "on the other" to listOf("hand"),
        "at the same" to listOf("time"),
        "happy new" to listOf("year"),
        "first of" to listOf("all"),
        "once upon a" to listOf("time"),
        "have a nice" to listOf("day"),
    )

    /**
     * What ends the phrase the last three words make, or else the last two;
     * empty when the table has neither. The words come in lower case, last
     * one in [previous].
     */
    fun after(previous3: String?, previous2: String?, previous: String): List<String> {
        val two = previous2 ?: return emptyList()
        if (previous3 != null) ENDINGS["$previous3 $two $previous"]?.let { return it }
        return ENDINGS["$two $previous"].orEmpty()
    }

    /**
     * [ordered] with [endings] in front, behind [lead] when there is one, or
     * [ordered] itself when there are no endings.
     */
    fun ahead(ordered: LinkedHashSet<String>, lead: String?, endings: List<String>): LinkedHashSet<String> {
        if (endings.isEmpty()) return ordered
        val out = LinkedHashSet<String>()
        if (lead != null) out.add(lead)
        out.addAll(endings)
        out.addAll(ordered)
        return out
    }
}
