package com.wasimaster.wmkeyboard.core.vocab

/**
 * Which language imported vocabulary files are saved under (#1594): what to
 * start the question at, and which of the files its one answer is for.
 */
object VocabImportLanguage {

    /** What cards that say nothing about their language start at. */
    const val DEFAULT = "en"

    /**
     * One file to import. [language] is what it says it is in, as a language
     * the app has, or null when it doesn't say. A [packFile] knows its own;
     * cards at most hint at theirs. [fixed] is a catalogue pack, whose
     * language is not a question.
     */
    data class Item(val packFile: Boolean, val language: String?, val fixed: Boolean = false)

    /** [start] is where the question starts, null when there is nothing to ask. */
    class Plan internal constructor(private val items: List<Item>, private val asked: Set<Int>) {
        val start: String? = if (asked.isEmpty()) {
            null
        } else {
            asked.mapNotNull { items[it].language }.distinct().singleOrNull() ?: DEFAULT
        }

        /** Whether some file keeps a language of its own whatever the answer. */
        val someKeepTheirs: Boolean = asked.isNotEmpty() && asked.size < items.size

        /** The language to save the file at [index] under, once [chosen] answered the question. */
        fun languageOf(index: Int, chosen: String): String =
            if (index in asked) chosen else items[index].language ?: DEFAULT
    }

    /**
     * Cards are asked about together, and so is a pack file that names no
     * language the app has. A pack file that does name one keeps it beside
     * them. With only those, one language between them can be changed;
     * several are each kept, as one answer would be wrong for some.
     */
    fun plan(items: List<Item>): Plan {
        val open = items.indices.filter { !items[it].fixed }
        val unsure = open.filter { !items[it].packFile || items[it].language == null }
        val asked = when {
            unsure.isNotEmpty() -> unsure
            open.mapTo(HashSet()) { items[it].language }.size == 1 -> open
            else -> emptyList()
        }
        return Plan(items, asked.toSet())
    }

    /**
     * The one language [stated] comes to, through [idOf], which turns a
     * locale tag (`es_ES`) or a language's name into the app's id for it.
     * What isn't a language, as a field's name mostly isn't, says nothing.
     * Null when that leaves none, or more than one.
     */
    fun resolve(stated: Set<String>, idOf: (String) -> String?): String? =
        stated.mapNotNull(idOf).distinct().singleOrNull()
}
