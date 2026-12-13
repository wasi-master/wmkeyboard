package com.wasimaster.wmkeyboard.core.settings

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The user's notes on apps in the app-launcher tool (#1836): "the old one,
 * keep for exports" on an app whose name does not say so. Kept by app key like
 * the folders ([LauncherFolder]), so a work app has a note of its own, and on
 * this device like them.
 */

/** The longest note the keyboard keeps: a line or two, not a document. */
const val LAUNCHER_NOTE_MAX = 200

/** [text] as a note is kept: one line, trimmed and cut. Empty means no note. */
fun cleanLauncherNote(text: String): String =
    text.replace('\n', ' ').replace('\t', ' ').trim().take(LAUNCHER_NOTE_MAX).trim()

/** [this] with the note on [app] set to [text], or taken off where that is blank. */
fun Map<String, String>.withLauncherNote(app: String, text: String): Map<String, String> {
    val note = cleanLauncherNote(text)
    return if (note.isEmpty()) this - app else this + (app to note)
}

/** The stored form, a JSON object of app key to note. Null for none, so the preference is removed. */
fun encodeLauncherNotes(notes: Map<String, String>): String? =
    if (notes.isEmpty()) null else JsonObject(notes.mapValues { JsonPrimitive(it.value) }).toString()

/** The inverse of [encodeLauncherNotes]; an entry that is no note is dropped. */
fun decodeLauncherNotes(raw: String?): Map<String, String> {
    if (raw.isNullOrBlank()) return emptyMap()
    val stored = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return emptyMap()
    return buildMap {
        for ((app, value) in stored) {
            val note = runCatching { value.jsonPrimitive.contentOrNull }.getOrNull()?.let(::cleanLauncherNote)
            if (app.isNotBlank() && !note.isNullOrEmpty()) put(app, note)
        }
    }
}
