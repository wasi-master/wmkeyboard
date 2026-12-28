package com.wasimaster.wmkeyboard.core.todo

/** Copied text as tasks (#1997): a list becomes a task for each of its lines, anything else one task. */
object TodoLines {

    /** More lines than this, or one longer than [MAX_LINE], is a text rather than a list. */
    private const val MAX_LINES = 50
    private const val MAX_LINE = 120

    /** The bullet, the number and the tick box a line of a list starts with. */
    private val MARK = Regex("""^(?:[-*+•◦▪–]\s+|\d{1,3}[.)]\s+)?(?:\[[ xX]?\]\s*)?""")

    /** The tasks in [text], in its order; empty for blank text. */
    fun tasksIn(text: String): List<String> {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val list = lines.size in 2..MAX_LINES && lines.none { it.length > MAX_LINE }
        val tasks = if (list) lines else listOf(lines.joinToString(" "))
        return tasks.map { MARK.replaceFirst(it, "").trim() }.filter { it.isNotEmpty() }
    }
}
