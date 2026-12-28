package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.tools.SmartSuggest

/**
 * The answer to a sum, an amount, a quantity, a number or a date typed into
 * a tool's own box, such as a note (Telegram 18014). The app's field has the
 * smart chip for this ([KeyboardUiState.smart]), which types through the
 * app's connection; this one is written into the box's own text, and only
 * while the box is still [key] and still reads [caret].
 */
data class BoxAnswer(
    val label: String,
    /** What a tap writes in place of the [span] characters before the caret. */
    val insert: String,
    val span: Int,
    val key: String?,
    val caret: CaretText,
) {
    /** The box's text with the answer in it, the caret after the answer. */
    fun placed(): CaretText {
        val at = caret.at
        val head = caret.text.substring(0, (at - span).coerceAtLeast(0)) + insert
        return CaretText(head + caret.text.substring(at), head.length)
    }

    companion object {
        /** The chips that answer with text. The rest open a tool or act on the app's field. */
        private val ANSWERS = setOf(
            SmartSuggest.Kind.CALC,
            SmartSuggest.Kind.CURRENCY,
            SmartSuggest.Kind.UNIT,
            SmartSuggest.Kind.NUMBER,
            SmartSuggest.Kind.DATE,
        )

        /** [base] with only the families that answer with text left on, each as the user has it set. */
        fun context(base: SmartSuggest.Context): SmartSuggest.Context = base.copy(
            colourChips = false,
            twoForSums = false,
            keywordsEnabled = false,
            weatherChips = false,
            lookupChips = false,
            intentChips = false,
            gifChips = false,
            vocabChips = false,
            sendLinkChips = false,
            contacts = null,
            apps = null,
            repeatChips = false,
            searchTriggers = emptyList(),
            pluginKeywords = emptyMap(),
            noteLines = null,
            dateFormatStep = 0,
        )

        /** [hit] as an answer for the box [key], or null when it has no text to write there. */
        fun of(hit: SmartSuggest.SmartHit?, key: String?, caret: CaretText): BoxAnswer? {
            if (hit == null || hit.kind !in ANSWERS || hit.replaceSpan > caret.at) return null
            val insert = hit.insert ?: return null
            return BoxAnswer(hit.result ?: insert, insert, hit.replaceSpan, key, caret)
        }
    }
}
