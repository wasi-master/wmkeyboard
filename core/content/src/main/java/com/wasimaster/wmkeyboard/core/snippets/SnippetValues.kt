package com.wasimaster.wmkeyboard.core.snippets

import kotlinx.serialization.json.Json
import java.io.File
import java.util.Locale

/**
 * What a snippet's `{get:name}` reads and its `{set:name=value}` writes
 * (#1913), for one expansion.
 *
 * Expanding a snippet changes nothing by itself: the keyboard works out every
 * snippet it might offer, for its chips and its panel, long before the user
 * picks one. A [begin] gives one expansion a scratch copy, whose reads see its
 * own writes over the saved values; [done] says what text that expansion came
 * out as, and the writes wait there until that text is typed
 * ([SnippetValues.commit]).
 */
interface SnippetValueAccess {
    /** The value saved under [name], or written by this expansion, or null when there is none. */
    fun get(name: String): String?

    /** Writes [value] under [name], for this expansion only until it is typed. */
    fun set(name: String, value: String)

    /** The access one expansion uses: a scratch copy, or this one when it is one already. */
    fun begin(): SnippetValueAccess = this

    /** The expansion that read and wrote through this access came out as [text]. */
    fun done(text: String) {}
}

/**
 * The values snippets keep between insertions (#1913), in a small file of
 * their own beside the snippets. A running balance, a counter, the last name
 * used: `{set:balance={= {get:balance} - $1}}` behind a pattern takes the
 * amount typed off the balance, and `{get:balance}` says what is left.
 *
 * Saved only when the text an expansion came out as is typed ([commit]); the
 * last one typed can be taken back ([undo]) when the expansion is swapped for
 * another or a backspace puts the trigger back. Names are matched in any case.
 * The keyboard and the settings app each hold one of these over the same
 * file, and each reads it again when the other has written it.
 */
class SnippetValues(private val file: File?) {

    private val json = Json { ignoreUnknownKeys = true }

    /** The values as last read or written. */
    private var values: Map<String, String> = emptyMap()

    /** The file's time and length when [values] was read; -1 before the first read. */
    private var stamp = -1L

    /** Writes waiting for their text to be typed, by [keyOf] that text, the newest last. */
    private val waiting = LinkedHashMap<String, Map<String, String>>()

    /** What the last [commit] wrote over, to put back: the text's key, and each name's value before. */
    private var last: Pair<String, Map<String, String?>>? = null

    /** The access a [SnippetStore.Companion.Context] carries: every expansion begins its own copy. */
    val access: SnippetValueAccess = object : SnippetValueAccess {
        override fun get(name: String): String? = value(name)

        // Outside an expansion there is nothing to wait on: a preview's write goes nowhere.
        override fun set(name: String, value: String) = Unit

        override fun begin(): SnippetValueAccess = Run()
    }

    /** One expansion's scratch copy. */
    private inner class Run : SnippetValueAccess {
        val writes = LinkedHashMap<String, String>()

        override fun get(name: String): String? = writes[normal(name)] ?: value(name)

        override fun set(name: String, value: String) {
            val key = normal(name)
            if (!isName(key) || value.length > MAX_VALUE_CHARS) return
            if (writes.size >= MAX_VALUES && key !in writes) return
            writes[key] = value
        }

        override fun done(text: String) {
            if (writes.isEmpty()) return
            wait(text, writes.toMap())
        }
    }

    @Synchronized
    private fun wait(text: String, writes: Map<String, String>) {
        val key = keyOf(text)
        waiting.remove(key)
        waiting[key] = writes
        while (waiting.size > MAX_WAITING) waiting.remove(waiting.keys.first())
    }

    /** The saved value of [name], or null. */
    @Synchronized
    fun value(name: String): String? = read()[normal(name)]

    /** Every saved value, by name, in name order. */
    @Synchronized
    fun all(): Map<String, String> = read().toSortedMap()

    /**
     * Saves the writes of the expansion that came out as [text], now that it
     * has been typed. [text] may have a few marks after it, the space or full
     * stop that ended the trigger. Nothing happens when no expansion of that
     * text wrote anything. The writes stay where they are, so the same text
     * typed again, or swapped back to, saves them again.
     */
    @Synchronized
    fun commit(text: String) {
        val key = waitingKey(text) ?: return
        val writes = waiting[key] ?: return
        val now = read()
        // The same insertion seen twice (the fill-in row, then the text it
        // filled in): the values from before it stay the ones to put back.
        if (last?.first == key && writes.all { (name, value) -> now[name] == value }) return
        last = key to writes.keys.associateWith { now[it] }
        write(now + writes)
    }

    /**
     * Puts back what the last [commit] wrote over, when [text] is what it
     * saved for: the expansion went again, swapped for another or undone by
     * a backspace.
     */
    @Synchronized
    fun undo(text: String) {
        val (key, before) = last ?: return
        if (waitingKey(text) != key) return
        last = null
        val next = read().toMutableMap()
        for ((name, value) in before) {
            if (value == null) next.remove(name) else next[name] = value
        }
        write(next)
    }

    /** Saves [value] under [name] by hand, from the settings; a blank name or a bad one does nothing. */
    @Synchronized
    fun put(name: String, value: String) {
        val key = normal(name)
        if (!isName(key)) return
        val now = read()
        if (key !in now && now.size >= MAX_VALUES) return
        write(now + (key to value.take(MAX_VALUE_CHARS)))
    }

    /** Forgets [name]. */
    @Synchronized
    fun remove(name: String) {
        val now = read()
        val key = normal(name)
        if (key in now) write(now - key)
    }

    /** Forgets every value. */
    @Synchronized
    fun clear() {
        last = null
        if (read().isNotEmpty()) write(emptyMap())
    }

    /** The key [text] waits under, or that of a waiting text it is with a few marks after it. */
    private fun waitingKey(text: String): String? {
        val key = keyOf(text)
        if (key in waiting) return key
        return waiting.keys.filter { waited ->
            waited.isNotEmpty() && key.startsWith(waited) && key.length - waited.length <= MAX_TAIL &&
                key.substring(waited.length).none(Char::isLetterOrDigit)
        }.maxByOrNull { it.length }
    }

    private fun read(): Map<String, String> {
        val file = file ?: return values
        val now = if (file.isFile) file.lastModified() * 31 + file.length() else 0L
        if (now == stamp) return values
        stamp = now
        values = if (now == 0L) {
            emptyMap()
        } else {
            runCatching { json.decodeFromString<Map<String, String>>(file.readText()) }.getOrNull()
                ?.filterKeys { isName(it) }
                .orEmpty()
        }
        return values
    }

    private fun write(next: Map<String, String>) {
        values = next
        val file = file ?: return
        runCatching {
            file.parentFile?.mkdirs()
            // Whole or not at all: the other process may read it at any moment.
            val temp = File(file.parentFile, file.name + ".tmp")
            val sorted: Map<String, String> = next.toSortedMap()
            temp.writeText(json.encodeToString(sorted))
            if (!temp.renameTo(file)) {
                file.writeText(temp.readText())
                temp.delete()
            }
        }
        stamp = if (file.isFile) file.lastModified() * 31 + file.length() else 0L
    }

    companion object {
        /** Where the values live, under the app's files directory. */
        const val FILE_PATH = "snippets/values.json"

        /** Longest value kept, in characters. */
        const val MAX_VALUE_CHARS = 2_000

        /** Most values kept. */
        const val MAX_VALUES = 200

        /** Expansions whose writes wait at once; the oldest goes first. */
        private const val MAX_WAITING = 64

        /** Marks after an expansion that still count as typing it: the key that ended the trigger. */
        private const val MAX_TAIL = 4

        /** What a name may be: a letter or `_` first, then letters, digits and `_`, 40 in all. */
        private val NAME by lazy { Regex("""[\p{L}_][\p{L}\p{N}_]{0,39}""") }

        fun isName(name: String): Boolean = NAME.matches(name)

        private fun normal(name: String): String = name.trim().lowercase(Locale.ROOT)

        /** What a text is waited for by: case aside, since a trigger's case recases it, and no caret marker. */
        private fun keyOf(text: String): String =
            text.replace(SnippetStore.CURSOR_MARKER, "").lowercase(Locale.ROOT)
    }
}

/**
 * `{get:name}` and `{set:name=value}` in a snippet's text (#1913), and the
 * sums that read saved values: `{= {get:balance} - 20}`.
 */
internal object SnippetValueTokens {
    const val GET = "{get:"
    const val SET = "{set:"

    /** Longest `{set:…}`, name and value, in characters. */
    private const val MAX_SET_CHARS = 600

    /** Longest name between `{get:` and its `}`, spaces included. */
    private const val MAX_NAME_CHARS = 44

    /** Reads nothing and keeps nothing: what a text expands against with no saved values. */
    val NONE: SnippetValueAccess = object : SnippetValueAccess {
        override fun get(name: String): String? = null

        override fun set(name: String, value: String) = Unit
    }

    /** The name of the `{get:name}` that opens at [at] in [text], and where it ends; null when none does. */
    fun getAt(text: String, at: Int): Pair<String, Int>? {
        if (!text.startsWith(GET, at)) return null
        val close = text.indexOf('}', startIndex = at + GET.length)
        if (close < 0 || close - at - GET.length > MAX_NAME_CHARS) return null
        val name = text.substring(at + GET.length, close).trim()
        return if (SnippetValues.isName(name.lowercase(Locale.ROOT))) name to close + 1 else null
    }

    /** A `{set:name=value}`: the name, the value as written, and where it ends. */
    class SetSpan(val name: String, val value: String, val end: Int)

    /**
     * The `{set:name=value}` that opens at [at] in [text], or null when none
     * does. The value runs to the `}` that balances the set's own `{`, so it
     * may hold a sum, a `{get:…}` or a capture's `${1:upper}`.
     */
    fun setAt(text: String, at: Int): SetSpan? {
        if (!text.startsWith(SET, at)) return null
        val eq = text.indexOf('=', startIndex = at + SET.length)
        if (eq < 0 || eq - at - SET.length > MAX_NAME_CHARS) return null
        val name = text.substring(at + SET.length, eq).trim()
        if (!SnippetValues.isName(name.lowercase(Locale.ROOT))) return null
        var depth = 1
        var i = eq + 1
        val limit = minOf(text.length, at + MAX_SET_CHARS)
        while (i < limit) {
            when (text[i]) {
                '{' -> depth++
                '}' -> if (--depth == 0) return SetSpan(name, text.substring(eq + 1, i), i + 1)
            }
            i++
        }
        return null
    }

    /**
     * Whether a set's worked-out [value] is saved: not when it came out empty,
     * or still holds a `{`, which is a sum that could not be worked out or a
     * fill-in field not yet answered.
     */
    fun keeps(value: String): Boolean = value.isNotEmpty() && '{' !in value

    /**
     * [text] with each `{get:name}` read, each sum over saved values worked
     * out and each `{set:name=value}` written and taken out, left to right, so
     * a get after a set reads what it wrote.
     */
    fun apply(text: String, values: SnippetValueAccess): String {
        if (!text.contains(GET) && !text.contains(SET)) return text
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val c = text[i]
            val get = if (c == '{') getAt(text, i) else null
            if (get != null) {
                out.append(values.get(get.first).orEmpty())
                i = get.second
                continue
            }
            val set = if (c == '{') setAt(text, i) else null
            if (set != null) {
                val value = apply(set.value, values).replace(SnippetStore.CURSOR_MARKER, "").trim()
                if (keeps(value)) values.set(set.name, value)
                i = set.end
                continue
            }
            val span = if (c == '{') SnippetMath.spanAt(text, i) else null
            val sum = span?.let { SnippetMath.evaluate(it.body, group = { null }, saved = values::get) }
            if (span != null && sum != null) {
                out.append(sum)
                i = span.end
                continue
            }
            out.append(c)
            i++
        }
        return out.toString()
    }
}
