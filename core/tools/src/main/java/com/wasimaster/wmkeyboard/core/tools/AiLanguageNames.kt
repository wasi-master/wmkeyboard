package com.wasimaster.wmkeyboard.core.tools

import java.util.Locale

/**
 * A language name the way a model prompt should spell it: the English name,
 * then the language's own name for itself and its script, so "Tigrinya"
 * reaches the model as "Tigrinya (ትግርኛ, Ethiopic script, not Amharic)".
 *
 * A bare English name is not enough for a small model. Asked to translate
 * into Tigrinya, Gemma on the phone wrote Amharic, which shares the Ethiopic
 * script and has far more text behind it (Telegram, 2026-12). The endonym and
 * script pin the target down for every language; the few pairs a model is
 * known to swap get an explicit "not X" as well.
 *
 * The name stays as the user wrote it. A name this does not know, or one that
 * already carries its own brackets ("Chinese (Traditional)"), passes through.
 */
object AiLanguageNames {

    fun forPrompt(name: String): String {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || '(' in trimmed) return trimmed
        val code = codeOf(trimmed) ?: return trimmed
        val shown = if (trimmed.equals(code, ignoreCase = true)) englishName(code) else trimmed
        val native = PINNED[code]?.native ?: Locale.forLanguageTag(code).let { it.getDisplayLanguage(it) }
        val notes = buildList {
            if (native.isNotBlank() && !native.equals(shown, ignoreCase = true) && !native.equals(code, ignoreCase = true)) {
                add(native)
                scriptOf(native)?.let { add("$it script") }
            }
            PINNED[code]?.notThis?.let { add("not $it") }
        }
        return if (notes.isEmpty()) shown else "$shown (${notes.joinToString(", ")})"
    }

    /**
     * Words that tell [name] apart from the language a model writes instead,
     * for the last line of an on-device translation, or null. Tigrinya and
     * Amharic share the script and much of the look, so the line names the
     * everyday words that differ: "is", "there is" and "how".
     */
    fun tellApart(name: String): String? = when (codeOf(name.trim())) {
        "ti" -> "Tigrinya writes እዩ, ኣሎ and ከመይ where Amharic writes ነው, አለ and እንዴት."
        else -> null
    }

    private fun codeOf(name: String): String? {
        PINNED.entries.firstOrNull { (code, pinned) ->
            code.equals(name, ignoreCase = true) || pinned.english.equals(name, ignoreCase = true)
        }?.let { return it.key }
        return TranslateClient.languages.firstOrNull { (code, english) ->
            english.equals(name, ignoreCase = true) || code.equals(name, ignoreCase = true)
        }?.first
    }

    private fun englishName(code: String): String =
        PINNED[code]?.english ?: TranslateClient.languageName(code)

    /** The script [native] is written in, or null for Latin, which needs no saying. */
    private fun scriptOf(native: String): String? {
        val letter = native.codePoints().filter(Character::isLetter).findFirst()
        if (!letter.isPresent) return null
        val script = Character.UnicodeScript.of(letter.asInt)
        if (script == Character.UnicodeScript.LATIN || script == Character.UnicodeScript.COMMON) return null
        return script.name.split('_').joinToString(" ") { part ->
            part.lowercase(Locale.ROOT).replaceFirstChar { it.titlecase(Locale.ROOT) }
        }
    }

    private class Pinned(val english: String, val native: String, val notThis: String)

    /**
     * Languages a model mixes up with a neighbour in the same script. Their
     * endonyms are written out too, since Tigre has no locale data on most
     * phones and Android's data for the other two varies by version.
     */
    private val PINNED = mapOf(
        "ti" to Pinned("Tigrinya", "ትግርኛ", "Amharic"),
        "am" to Pinned("Amharic", "አማርኛ", "Tigrinya"),
        "tig" to Pinned("Tigre", "ትግሬ", "Tigrinya or Amharic"),
    )
}
