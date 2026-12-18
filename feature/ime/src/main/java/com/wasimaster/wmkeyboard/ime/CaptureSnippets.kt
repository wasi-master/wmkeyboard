package com.wasimaster.wmkeyboard.ime

import com.wasimaster.wmkeyboard.core.snippets.Snippet
import com.wasimaster.wmkeyboard.core.snippets.SnippetCandidate
import com.wasimaster.wmkeyboard.core.snippets.SnippetMatcher
import com.wasimaster.wmkeyboard.core.snippets.SnippetStore

/**
 * Snippets in the keyboard's own boxes (#1847): the AI chat's, a note's, a
 * task's, the clip editor's and every other box written in sentences.
 *
 * The app's field expands a trigger through the composing buffer and an
 * InputConnection. A box has neither, only its text, so the triggers are read
 * off that text: the same shapes in the same order, the lead-in first
 * (`:shrug`), then the word, then a pattern. A picture snippet stays out, as a
 * box holds text alone, and the fields of an `{ask:}` snippet take their
 * defaults, as they do when a snippet is tapped into a note.
 */
internal object CaptureSnippets {

    /**
     * [text] for [consumed], the last thing in front of the caret, with the
     * caret [caret] characters into it. [expanded] is the text before its
     * fields took their defaults, what a saved value (#1913) waits under.
     */
    class Hit(
        val consumed: String,
        val text: String,
        val caret: Int,
        val undoable: Boolean = true,
        val expanded: String? = null,
    ) {
        /** The caret belongs inside the text: the key that ended the trigger is spent, not typed there. */
        val parked: Boolean get() = caret < text.length
    }

    /** What a snippet that asks first has to offer for [consumed]. */
    class Offer(val consumed: String, val choices: List<SnippetCandidate>)

    /** Whether [c] typed after a word ends it, the way a space does. */
    fun endsWord(c: Char): Boolean = !c.isLetterOrDigit() && c !in WORD_JOINERS && !c.isSurrogate()

    /** The expansion [head], the text in front of the caret, earns as its last word ends. */
    fun atWordEnd(
        store: SnippetStore,
        head: String,
        context: () -> SnippetStore.Companion.Context,
        isName: (String) -> Boolean,
    ): Hit? {
        val word = head.takeLastWhile(SnippetMatcher::isTriggerWordChar)
        val before = head.substring(0, head.length - word.length)
        if (word.isNotEmpty() && store.hasPrefixTriggers() && store.couldFinishPrefix(word)) {
            store.matchPrefix(word, before)?.let { hit ->
                expand(hit.snippet, before.takeLast(hit.prefix.length) + word, context)?.let { return it }
            }
        }
        for (run in runsOf(head, word)) {
            val snippet = store.matchTrigger(run)?.takeIf { !store.offers(it) } ?: continue
            expand(snippet, run, context)?.let { return it }
        }
        if (word.isEmpty() || !store.hasAutoPatterns()) return null
        val hit = store.matchPattern(
            window = head.takeLast(SnippetMatcher.MAX_WINDOW),
            atFieldStart = head.length <= SnippetMatcher.MAX_WINDOW,
            context = context(),
            isName = isName,
        )?.takeIf { it.snippet.image == null } ?: return null
        return filled(hit.consumedText, SnippetStore.Companion.Expanded(hit.text, hit.cursorOffset))
    }

    /**
     * The expansion the character that ends [head] sets off by itself: a
     * trigger ending in a symbol (`js:`), or one set to expand at once. The
     * [escape] character in front of the latter keeps it as typed, and goes.
     */
    fun asTyped(
        store: SnippetStore,
        head: String,
        escape: Char?,
        context: () -> SnippetStore.Companion.Context,
    ): Hit? {
        val last = head.lastOrNull() ?: return null
        if (store.hasSuffixTriggers() && store.couldEndWith(last)) {
            val hit = store.matchSuffix(head)?.takeIf { !store.offers(it.snippet) }
            if (hit != null) expand(hit.snippet, head.takeLast(hit.typed.length), context)?.let { return it }
        }
        if (!store.hasImmediateTriggers() || !store.couldFinishImmediate(last, head)) return null
        val hit = store.matchImmediate(head) ?: return null
        val consumed = head.takeLast(hit.typed.length)
        if (escape != null && head.getOrNull(head.length - consumed.length - 1) == escape) {
            return Hit(escape + consumed, consumed, consumed.length, undoable = false)
        }
        return expand(hit.snippet, consumed, context)
    }

    /** What the text in front of the caret offers without expanding: a trigger that asks first, or one with several texts. */
    fun offer(store: SnippetStore, head: String, context: () -> SnippetStore.Companion.Context): Offer? {
        val word = head.takeLastWhile(SnippetMatcher::isTriggerWordChar)
        if (word.isNotEmpty() && store.hasConfirmPrefixTriggers() && store.couldFinishPrefix(word)) {
            val before = head.substring(0, head.length - word.length)
            store.matchPrefix(word, before, confirm = true)?.let { hit ->
                choicesOf(store, hit.snippet, before.takeLast(hit.prefix.length) + word, context)?.let { return it }
            }
        }
        if (!store.hasConfirmTriggers()) return null
        for (run in runsOf(head, word)) {
            val snippet = store.matchTrigger(run)?.takeIf { store.offers(it) } ?: continue
            choicesOf(store, snippet, run, context)?.let { return it }
        }
        return null
    }

    private fun choicesOf(
        store: SnippetStore,
        snippet: Snippet,
        run: String,
        context: () -> SnippetStore.Companion.Context,
    ): Offer? = store.candidates(snippet, typed = run, context = context())
        .filter { it.image == null && it.text.isNotEmpty() }
        .takeIf { it.isNotEmpty() }
        ?.let { Offer(run, it) }

    /** [expanded] with the defaults in its fields, put in place of [consumed]. */
    fun filled(consumed: String, expanded: SnippetStore.Companion.Expanded): Hit {
        val text = SnippetStore.fillAsks(expanded, emptyMap())
        return Hit(consumed, text.text, text.cursorOffset.coerceIn(0, text.text.length), expanded = expanded.text)
    }

    /** [before] with [hit] put in, the caret where its text wants it. */
    fun applied(before: CaretText, hit: Hit): CaretText {
        val start = before.at - hit.consumed.length
        return CaretText(
            before.text.substring(0, start) + hit.text + before.text.substring(before.at),
            start + hit.caret,
        )
    }

    /** The word itself, then everything since the last space, for a trigger with a symbol in it. */
    private fun runsOf(head: String, word: String): List<String> =
        listOf(word, head.takeLastWhile { !it.isWhitespace() }).filter { it.isNotEmpty() }.distinct()

    private fun expand(snippet: Snippet, consumed: String, context: () -> SnippetStore.Companion.Context): Hit? {
        if (snippet.image != null) return null
        return filled(
            consumed,
            SnippetStore.expandWithCursor(
                snippet.text,
                context = context(),
                casing = SnippetStore.casingFor(snippet, consumed),
            ),
        )
    }

    /** Characters inside a word: `don't`, `well-known`, `snake_case`. */
    private const val WORD_JOINERS = "'’-_"
}
