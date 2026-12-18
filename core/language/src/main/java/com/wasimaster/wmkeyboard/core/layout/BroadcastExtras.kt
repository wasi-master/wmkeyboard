package com.wasimaster.wmkeyboard.core.layout

import kotlinx.serialization.json.JsonPrimitive

// The extras of a broadcast key (#1911): how each JSON value goes into the
// intent, and the one-per-line text the layout editor edits them as. Plain
// Kotlin, so the typing rules are pinned by a JVM test rather than by a
// receiver on a phone.

/**
 * The value [value] goes into the intent as: a String for a JSON string, a
 * Boolean for `true` or `false`, an Int for a whole number that fits one, a
 * Long for a larger one, and a Double for a decimal. Anything else (a JSON
 * literal no receiver could read as a number) goes as its text.
 */
fun broadcastExtraValue(value: JsonPrimitive): Any {
    if (value.isString) return value.content
    val text = value.content
    if (text == "true") return true
    if (text == "false") return false
    text.toLongOrNull()?.let { whole ->
        return if (whole in Int.MIN_VALUE..Int.MAX_VALUE) whole.toInt() else whole
    }
    if (isPlainDecimal(text)) text.toDoubleOrNull()?.let { return it }
    return text
}

/**
 * [extras] as the editor shows them: one `name=value` a line, in their order.
 * A string that would read back as something else (`true`, `42`, one with
 * spaces at an end or in quotes already) is written in quotes, so the text
 * round-trips through [parseBroadcastExtras] to the same values.
 */
fun formatBroadcastExtras(extras: Map<String, JsonPrimitive>): String =
    extras.entries.joinToString("\n") { (name, value) ->
        val text = value.content
        // Read back trimmed, as the editor reads every value.
        val quoted = value.isString && (parseExtraValue(text.trim()) != value || text.isEmpty())
        "$name=" + if (quoted) "\"$text\"" else text
    }

/**
 * The extras typed into the editor, or null when a line has no name before
 * its `=`: the dialog then keeps Save off rather than dropping the line.
 * Blank lines are skipped. A value in double quotes is a string whatever it
 * holds; otherwise `true` and `false` are booleans, a number is a number, and
 * the rest is a string. A name given twice keeps its last value.
 */
fun parseBroadcastExtras(text: String): Map<String, JsonPrimitive>? {
    val extras = LinkedHashMap<String, JsonPrimitive>()
    for (raw in text.lines()) {
        if (raw.isBlank()) continue
        val split = raw.indexOf('=')
        if (split <= 0) return null
        val name = raw.substring(0, split).trim()
        if (name.isEmpty()) return null
        extras[name] = parseExtraValue(raw.substring(split + 1).trim())
    }
    return extras
}

private fun parseExtraValue(text: String): JsonPrimitive = when {
    text.length >= 2 && text.startsWith('"') && text.endsWith('"') -> JsonPrimitive(text.substring(1, text.length - 1))
    text == "true" -> JsonPrimitive(true)
    text == "false" -> JsonPrimitive(false)
    text.toLongOrNull() != null -> JsonPrimitive(text.toLong())
    isPlainDecimal(text) && text.toDoubleOrNull() != null -> JsonPrimitive(text.toDouble())
    else -> JsonPrimitive(text)
}

/**
 * Digits with one point and an optional leading minus: `2.5`, `-0.75`. Not
 * what [String.toDoubleOrNull] takes, which also reads `NaN`, `Infinity` and
 * `1e5`, none of which anyone types as a number for a receiver.
 */
private fun isPlainDecimal(text: String): Boolean {
    val body = text.removePrefix("-")
    val point = body.indexOf('.')
    if (point <= 0 || point == body.length - 1) return false
    return body.withIndex().all { (i, c) -> c in '0'..'9' || i == point }
}
