package com.wasimaster.wmkeyboard.core.snippets

/**
 * A shortcut given to a word added to the personal dictionary (#931): `asaik`
 * offers "as far as I know", as Android's own dictionary does.
 *
 * Stored as a snippet in a folder of their own, the shape a Gboard
 * dictionary's shortcuts take on import ([GboardDictionary.toSnippets]): the
 * word is offered as a suggestion when the shortcut is typed ([Snippet.confirm])
 * rather than typed over it, and the folder is one switch for the lot.
 */
object DictionaryShortcuts {

    /** The folder the shortcuts go in, made the first time one is added. */
    const val FOLDER_NAME = "Personal dictionary"

    private const val LABEL_MAX = 60

    /**
     * Adds [shortcut] for [word] to [store], or null when the shortcut cannot
     * be matched as one ([SnippetMatcher.isMatchableTrigger]). One already
     * there for the same word is left as it is.
     */
    fun add(store: SnippetStore, shortcut: String, word: String): Snippet? {
        val trigger = shortcut.trim().takeIf(SnippetMatcher::isMatchableTrigger) ?: return null
        val text = word.trim().takeIf { it.isNotEmpty() } ?: return null
        val folder = store.folders().firstOrNull { it.name == FOLDER_NAME } ?: store.addFolder(FOLDER_NAME)
        store.items().firstOrNull { it.folderId == folder.id && it.trigger == trigger && it.text == text }?.let { return it }
        return store.add(
            Snippet(
                id = 0,
                label = text.lineSequence().first().take(LABEL_MAX),
                text = text,
                trigger = trigger,
                confirm = true,
                folderId = folder.id,
            ),
        )
    }

    /**
     * Every shortcut in this folder with its word, in list order, for a
     * conversion keyboard to offer among its candidates (#2022). Empty with
     * the folder switched off. A word that has been made more than a word since
     * (several lines, a `{date}`, a choice of expansions) is left to the
     * snippets, which know what to do with it.
     */
    fun pairs(store: SnippetStore): List<Pair<String, String>> {
        val folder = store.folders().firstOrNull { it.name == FOLDER_NAME && it.enabled } ?: return emptyList()
        return store.items().filter { it.folderId == folder.id && isPlainWord(it) }.flatMap { snippet ->
            (listOfNotNull(snippet.trigger) + snippet.aliases).map { it to snippet.text.trim() }
        }
    }

    /** Whether [snippet] types its text as it stands, on one line. */
    private fun isPlainWord(snippet: Snippet): Boolean =
        snippet.text.isNotBlank() && !snippet.hasChoices() && snippet.text.none { it == '\n' || it == '{' }

    /**
     * Removes the shortcuts in this folder that offer one of [words], and says
     * how many went (Telegram 15231). A word deleted from the personal
     * dictionary took nothing else with it, so its shortcut went on offering
     * it from the snippets, where nothing said it was kept. Matched on the
     * exact spelling: `US` keeps its shortcut when `us` is deleted. A shortcut
     * the user moved to a folder of their own is theirs and stays.
     */
    fun removeFor(store: SnippetStore, words: Collection<String>): Int {
        val folder = store.folders().firstOrNull { it.name == FOLDER_NAME } ?: return 0
        val gone = words.mapTo(HashSet()) { it.trim() }
        val victims = store.items().filter { it.folderId == folder.id && it.text.trim() in gone }
        for (snippet in victims) store.remove(snippet.id)
        return victims.size
    }

    /**
     * Points the shortcuts that offer [from] at [to] instead, for a word
     * respelled in the personal dictionary, and says how many changed. One
     * that would then repeat a shortcut [to] already has is removed instead.
     */
    fun respell(store: SnippetStore, from: String, to: String): Int {
        val old = from.trim()
        val spelled = to.trim()
        if (old == spelled || spelled.isEmpty()) return 0
        val folder = store.folders().firstOrNull { it.name == FOLDER_NAME } ?: return 0
        val inFolder = store.items().filter { it.folderId == folder.id }
        val kept = inFolder.filter { it.text.trim() == spelled }.mapTo(HashSet()) { it.trigger }
        val moving = inFolder.filter { it.text.trim() == old }
        for (snippet in moving) {
            if (snippet.trigger in kept) {
                store.remove(snippet.id)
            } else {
                store.update(snippet.copy(text = spelled, label = spelled.lineSequence().first().take(LABEL_MAX)))
            }
        }
        return moving.size
    }
}
