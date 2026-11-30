package com.wasimaster.wmkeyboard.core.tools

/**
 * The two chips a sum gets in place of one, when the user asks for them
 * (#1651): Add types the answer after the sum, "2+4" → "2+4=6", and Replace
 * types it in the sum's place.
 *
 * Neither chip shows the sum, so neither may answer text other than what it
 * was read from: [standsAt] says whether that is still there, and [split]
 * leaves a sum that is only the end of a longer one to the single chip, which
 * shows the part it read.
 */
data class SumAnswers(
    /** The end of the text before the caret as it was read, up to [SmartSuggest.LOOKBEHIND] characters. */
    val before: String,
    /** How many characters at its end are the sum, any spaces after it and a typed "=" included. */
    val span: Int,
    /** The answer, as it is typed. */
    val answer: String,
) {

    /** What a chip does: [remove] characters before the caret go, then [insert] is typed. */
    data class Edit(val remove: Int, val insert: String)

    private val typed: String get() = before.takeLast(span)

    /** What Add shows before the answer: nothing after a typed "=", which is not added again. */
    val addMark: String get() = if (typed.endsWith('=')) "" else "="

    /**
     * The answer after the sum, spaced the way the sum is ("2+4=6",
     * "2 + 4 = 6"). Nothing is removed, so a space already typed is one of
     * those around the "=": "2+4 " becomes "2+4 = 6".
     */
    fun add(): Edit {
        val sum = typed.removeSuffix("=")
        val spaceBefore = sum.endsWith(' ')
        val joint = when {
            addMark.isEmpty() -> if (spaceBefore) " " else ""
            spaceBefore -> "= "
            ' ' in sum -> " = "
            else -> "="
        }
        return Edit(0, joint + answer)
    }

    /** The answer in place of everything the sum takes up. */
    fun replace(): Edit = Edit(span, answer)

    /** Whether [text], what is before the caret now, still ends the way it did. Null is a field that cannot be read. */
    fun standsAt(text: CharSequence?): Boolean =
        text != null && text.toString().takeLast(SmartSuggest.LOOKBEHIND) == before

    /**
     * Whether Add may type in front of [after], the text after the caret. It
     * may not where an "=" is already there, or where the sum goes on past
     * the caret: "2+4" and then "5" would read as "2+4=65".
     */
    fun canAdd(after: CharSequence?): Boolean {
        val rest = after?.toString().orEmpty()
        if (rest.trimStart(' ').startsWith('=')) return false
        val next = rest.firstOrNull() ?: return true
        return when {
            next.isDigit() || next in OPERATORS || next == '%' -> false
            next == '.' || next == ',' -> rest.getOrNull(1)?.isDigit() != true
            // The rest of a unit: "5 m + 3 m" and then "m".
            next.isLetter() -> typed.lastOrNull()?.isLetter() != true
            else -> true
        }
    }

    companion object {
        /** How much of the text after the caret [canAdd] is given. */
        const val LOOKAHEAD = 8

        private const val OPERATORS = "+-*/^×÷−·"

        /**
         * What Replace shows before the answer: an arrow at it, which points
         * the other way in a strip that reads from the right.
         */
        fun replaceMark(rtl: Boolean): String = if (rtl) "←" else "→"

        /**
         * [hit] with its two chips, where [tail] is the text it was found at
         * the end of. A hit with one answer comes back as it was, and so does
         * a sum that goes on from something it could not read ([goesOnFrom]).
         * Null for a sum that does not reach the caret: a pattern's `$` also
         * matches before a line break that ends the text.
         */
        internal fun split(hit: SmartSuggest.SmartHit, tail: String): SmartSuggest.SmartHit? {
            val other = hit.other ?: return hit
            val answer = hit.insert ?: return hit
            // After a typed "=" it is the other answer that takes the sum's place.
            val span = maxOf(hit.replaceSpan, other.replaceSpan)
            if (tail.takeLast(span).removeSuffix("=").trimEnd(' ') != hit.query) return null
            if (goesOnFrom(tail.dropLast(span))) return hit
            return hit.copy(sum = SumAnswers(tail, span, answer))
        }

        /**
         * Whether a sum after [lead] is the end of a longer one: the digits
         * after a comma in "1,000+5", which is read as "000+5", or what
         * follows an operator after something else, as in "x + 5*2".
         */
        private fun goesOnFrom(lead: String): Boolean {
            if (lead.endsWith(',') && lead.dropLast(1).lastOrNull()?.isDigit() == true) return true
            val head = lead.trimEnd(' ')
            if (head.isEmpty() || head.last() !in OPERATORS) return false
            val operand = head.dropLast(1).trimEnd(' ').lastOrNull() ?: return false
            return operand.isLetterOrDigit() || operand == ')'
        }
    }
}
