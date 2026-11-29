package com.wasimaster.wmkeyboard.core.tools

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * What the equation page keeps (#1574): its [lines] and the [formulas] saved
 * by name. Stored as JSON in the keyboard's settings, so a backup carries it.
 *
 * There is always at least one line. A line's number is given once and never
 * again while the page has lines, so `r2` in a later line goes on meaning the
 * same one when a line is added above it.
 */
@Serializable
data class MathSheetDoc(
    val lines: List<Line> = listOf(Line(1)),
    val next: Int = 2,
    val formulas: List<Formula> = emptyList(),
) {
    @Serializable
    data class Line(val number: Int, val text: String = "")

    /** A line saved to use again. */
    @Serializable
    data class Formula(val name: String, val text: String)

    /** A changed page, and the line to be on. */
    class Step(val doc: MathSheetDoc, val line: Int)

    fun text(number: Int): String = lines.firstOrNull { it.number == number }?.text.orEmpty()

    fun withText(number: Int, text: String): MathSheetDoc {
        val clean = oneLine(text)
        return copy(lines = lines.map { if (it.number == number) it.copy(text = clean) else it })
    }

    /** Enter on line [number]: on to the line below it if that is empty, else to a new one. */
    fun below(number: Int): Step {
        val index = lines.indexOfFirst { it.number == number }
        val after = lines.getOrNull(index + 1)
        if (after != null && after.text.isBlank()) return Step(this, after.number)
        if (lines.size >= MathSheet.MAX_LINES) return Step(this, number)
        val added = lines.toMutableList().apply { add(index + 1, Line(next)) }
        return Step(copy(lines = added, next = next + 1), next)
    }

    /** The line [by] places down from line [number], or up. The first and last are as far as it goes. */
    fun moved(number: Int, by: Int): Int {
        val index = lines.indexOfFirst { it.number == number }
        return lines[(index + by).coerceIn(lines.indices)].number
    }

    /** Without line [number]. The last one left is emptied instead. */
    fun without(number: Int): Step {
        val index = lines.indexOfFirst { it.number == number }
        if (index < 0) return Step(this, lines.first().number)
        if (lines.size == 1) return cleared()
        val left = lines.filter { it.number != number }
        return Step(copy(lines = left), left[(index - 1).coerceAtLeast(0)].number)
    }

    /** One empty line, numbered 1 again. The saved formulas stay. */
    fun cleared(): Step = Step(MathSheetDoc(formulas = formulas), 1)

    /** [text] on line [number] if that is empty, else on a line of its own below it. */
    fun put(number: Int, text: String): Step {
        val step = if (text(number).isBlank()) Step(this, number) else below(number)
        // No room for another line.
        if (step.doc.text(step.line).isNotBlank()) return Step(this, number)
        return Step(step.doc.withText(step.line, text), step.line)
    }

    /** With [text] saved as [name], in place of an older formula of that name. Newest first. */
    fun saved(name: String, text: String): MathSheetDoc {
        val title = oneLine(name).trim().take(MAX_NAME)
        if (title.isEmpty() || text.isBlank()) return this
        val kept = formulas.filter { it.name != title }
        return copy(formulas = (listOf(Formula(title, oneLine(text))) + kept).take(MAX_FORMULAS))
    }

    fun withoutFormula(name: String): MathSheetDoc = copy(formulas = formulas.filter { it.name != name })

    fun encoded(): String = json.encodeToString(serializer(), this)

    companion object {
        /** A formula's name is cut to this. */
        const val MAX_NAME = 40
        private const val MAX_FORMULAS = 100

        private val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }

        /** [text] as a page. One that cannot be read, or breaks the rules above, is mended or starts empty. */
        fun decode(text: String?): MathSheetDoc {
            val read = text?.let { runCatching { json.decodeFromString(serializer(), it) }.getOrNull() } ?: return MathSheetDoc()
            val lines = read.lines.filter { it.number > 0 }.distinctBy { it.number }.take(MathSheet.MAX_LINES)
                .map { it.copy(text = oneLine(it.text)) }
                .ifEmpty { listOf(Line(1)) }
            return read.copy(lines = lines, next = maxOf(read.next, lines.maxOf { it.number } + 1))
        }

        /**
         * [token] as it goes in after [before]: with a dot between them where
         * the two would otherwise read as one name (x then sin is x·sin, not
         * the unknown name xsin). After a number nothing is needed, `2x`.
         */
        fun apart(before: String, token: String): String {
            if (token.firstOrNull()?.isLetter() != true) return token
            val word = before.takeLastWhile { it.isLetterOrDigit() || it == '_' }
            // A name starts at its first letter, so 2x is a 2 and then one.
            return if (word.any { it.isLetter() }) "·$token" else token
        }

        private fun oneLine(text: String): String = text.replace('\n', ' ').take(MathSheet.MAX_LENGTH)
    }
}
