package com.wasimaster.wmkeyboard.ime

/**
 * The standard face an app's own Enter wording only repeats (#1430): "Done"
 * on MiXplorer's rename box, which sends its own label where it could have
 * asked for Done. Such wording draws that action's icon, like any field that
 * asks for Done, and the key still fires the app's own action id. Wording of
 * its own ("Reply", "Post") stays text. Null when [label] says anything else.
 *
 * [words] are the keyboard's own names for the actions, in the phone's
 * language, matched on top of the English ones.
 */
internal fun repeatedEnterFace(label: String, words: Map<EnterAction, String> = emptyMap()): EnterAction? {
    val said = label.trim().trimEnd('.', '!').lowercase()
    if (said.isEmpty()) return null
    ENGLISH_ENTER_WORDS[said]?.let { return it }
    return words.entries.firstOrNull { (_, word) -> word.trim().lowercase() == said }?.key
}

private val ENGLISH_ENTER_WORDS = mapOf(
    "search" to EnterAction.SEARCH,
    "send" to EnterAction.SEND,
    "go" to EnterAction.GO,
    "next" to EnterAction.NEXT,
    "previous" to EnterAction.PREVIOUS,
    "prev" to EnterAction.PREVIOUS,
    "done" to EnterAction.DONE,
)
