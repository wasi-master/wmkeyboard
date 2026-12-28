package com.wasimaster.wmkeyboard.ime.aichat

/**
 * The whole of each long text attached to a chat, for as long as the process
 * lives (#1880).
 *
 * A message keeps 20,000 characters of the text sent with it, the ones that go
 * with its question. A later question about the same text is often about
 * another part of it, so the whole stays here, found by what the message kept
 * of it. Never written anywhere: after a restart there is only the kept part.
 */
internal class WholeTexts {

    private class Whole(val conversationId: Long, val text: String, val parts: HashSet<String>)

    private val texts = ArrayList<Whole>()

    /** The text [part] was taken from, or [part] itself when nothing more of it is known. */
    @Synchronized
    fun of(part: String): String = texts.lastOrNull { part in it.parts }?.text ?: part

    /** Remembers that a message of [conversationId] keeps [part] of [whole]. */
    @Synchronized
    fun keep(conversationId: Long, part: String, whole: String) {
        if (part == whole) return
        val known = texts.firstOrNull { it.conversationId == conversationId && it.text == whole }
            ?: Whole(conversationId, whole, HashSet())
        // The newest last, so the one longest out of use is the one to go.
        texts.remove(known)
        known.parts += part
        texts += known
        while (texts.size > MAX_TEXTS) texts.removeAt(0)
    }

    @Synchronized
    fun forget(conversationId: Long) {
        texts.removeAll { it.conversationId == conversationId }
    }

    /** Forgets the texts of every conversation [wanted] says no to. */
    @Synchronized
    fun keepOnly(wanted: (Long) -> Boolean) {
        texts.removeAll { !wanted(it.conversationId) }
    }

    private companion object {
        /** At most 200,000 characters each. */
        const val MAX_TEXTS = 4
    }
}
