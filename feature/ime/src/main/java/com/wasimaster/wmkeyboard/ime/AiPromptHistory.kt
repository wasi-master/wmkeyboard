package com.wasimaster.wmkeyboard.ime

import android.content.Context
import org.json.JSONArray

/**
 * The instructions typed into an ask-each-run AI action (Custom and the user's
 * own), newest first, for the panel's Recent list (#1758). One list per
 * action, in the app's private storage. Nothing is added in incognito: an
 * instruction can quote whatever the user was writing.
 *
 * Read and written on the main thread: a list of [MAX] short strings is one
 * small preferences file, the way the panel's other remembered choices are.
 * Unreadable before the first unlock (direct boot), when it is empty.
 */
internal class AiPromptHistory(private val context: Context) {

    private val prefs by lazy {
        runCatching { context.getSharedPreferences(FILE, Context.MODE_PRIVATE) }.getOrNull()
    }

    /** [actionId]'s instructions, newest first. */
    fun list(actionId: String): List<String> {
        val raw = runCatching { prefs?.getString(actionId, null) }.getOrNull() ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i -> array.optString(i).takeIf { it.isNotBlank() } }
        }.getOrDefault(emptyList())
    }

    /** Puts [instruction] first in [actionId]'s list, once, and keeps the newest [MAX]. */
    fun record(actionId: String, instruction: String): List<String> {
        val text = instruction.trim()
        if (text.isEmpty()) return list(actionId)
        val next = (listOf(text) + list(actionId).filter { it != text }).take(MAX)
        save(actionId, next)
        return next
    }

    /** Takes [instruction] out of [actionId]'s list. */
    fun remove(actionId: String, instruction: String): List<String> {
        val next = list(actionId).filter { it != instruction }
        save(actionId, next)
        return next
    }

    /** Empties [actionId]'s list. */
    fun clear(actionId: String) {
        runCatching { prefs?.edit()?.remove(actionId)?.apply() }
    }

    private fun save(actionId: String, items: List<String>) {
        runCatching {
            val editor = prefs?.edit() ?: return
            if (items.isEmpty()) {
                editor.remove(actionId)
            } else {
                editor.putString(actionId, JSONArray(items).toString())
            }
            editor.apply()
        }
    }

    companion object {
        private const val FILE = "ai_prompt_history"

        /** How many instructions an action remembers. */
        const val MAX = 10
    }
}
