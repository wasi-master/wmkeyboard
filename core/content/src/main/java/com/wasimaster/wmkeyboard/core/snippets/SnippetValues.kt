package com.wasimaster.wmkeyboard.core.snippets

import com.wasimaster.wmkeyboard.core.regex.releasable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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

    /**
     * Writes [template] under [name] once the `{ask:}` fields in it are
     * answered: `{set:amount={ask:Amount}}`. Until then a `{get:name}` in the
     * same expansion reads the template, fields and all, so the answer lands
     * there too. Nothing outside an expansion.
     */
    fun setLater(name: String, template: String) {}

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
    private val waiting = LinkedHashMap<String, Waiting>()

    /**
     * One expansion's writes, in the order it made them; those named in
     * [later] are templates whose `{ask:}` fields are filled in when it is
     * typed (#1913).
     */
    private class Waiting(val writes: Map<String, String>, val later: Set<String>)

    /**
     * What the last [commit] wrote over, to put back: the keys its text goes
     * by (as expanded, and as typed once its fields were filled in), each
     * name's value before, and whether it had the fields' answers.
     */
    private class Last(val keys: Set<String>, val before: Map<String, String?>, val answered: Boolean) {
        fun isFor(key: String): Boolean = keys.any { typedAs(key, it) }
    }

    private var last: Last? = null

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
        val later = HashSet<String>()

        override fun get(name: String): String? = writes[normal(name)] ?: value(name)

        override fun set(name: String, value: String) {
            val key = keyFor(name, value) ?: return
            writes[key] = value
            later.remove(key)
        }

        override fun setLater(name: String, template: String) {
            val key = keyFor(name, template) ?: return
            writes[key] = template
            later.add(key)
        }

        /** [name] as it is kept, or null when it or [value] cannot be. */
        private fun keyFor(name: String, value: String): String? {
            val key = normal(name)
            if (!isName(key) || value.length > MAX_VALUE_CHARS) return null
            if (writes.size >= MAX_VALUES && key !in writes) return null
            return key
        }

        override fun done(text: String) {
            if (writes.isEmpty()) return
            wait(text, Waiting(writes.toMap(), later.toSet()))
        }
    }

    @Synchronized
    private fun wait(text: String, writes: Waiting) {
        val key = keyOf(text)
        waiting.remove(key)
        waiting[key] = writes
        while (waiting.size > MAX_WAITING) waiting.remove(waiting.keys.first())
    }

    /**
     * The fields the expansion that came out as [text] waits on to save a
     * value (#1913), `{set:amount={ask:Amount}}`, which its text alone may
     * not show; the fill-in row asks them with the text's own.
     */
    @Synchronized
    fun asks(text: String): List<SnippetAsk> {
        val pending = waiting[keyOf(text)] ?: return emptyList()
        if (pending.later.isEmpty()) return emptyList()
        return SnippetStore.asks(pending.writes.filterKeys { it in pending.later }.values.joinToString("\n"))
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
     *
     * A value waiting on `{ask:}` fields is saved with [answers] filled in,
     * or with the fields' defaults when there are none, as wherever no row
     * asks. [typedAs] is the text that went in once they were filled, which
     * [undo] knows it by too.
     */
    @Synchronized
    fun commit(text: String, answers: Map<String, String>? = null, typedAs: String? = null) {
        val key = waitingKey(text) ?: return
        val pending = waiting[key] ?: return
        val previous = last
        // The text the answers went into, seen again after them: what was
        // saved with the answers stands.
        if (answers == null && previous != null && previous.answered && previous.isFor(keyOf(text))) return
        val writes = resolved(pending, answers)
        val now = read()
        // The same insertion seen twice (the fill-in row, then the text it
        // filled in): the values from before it stay the ones to put back.
        if (previous != null && key in previous.keys && writes.all { (name, value) -> now[name] == value }) return
        last = Last(setOfNotNull(key, typedAs?.let { keyOf(it) }), writes.keys.associateWith { now[it] }, answers != null)
        if (writes.isNotEmpty()) write(now + writes)
    }

    /** [pending]'s writes, each template filled in with [answers] or its defaults; one that comes out unusable is left out. */
    private fun resolved(pending: Waiting, answers: Map<String, String>?): Map<String, String> {
        if (pending.later.isEmpty()) return pending.writes
        val out = LinkedHashMap<String, String>()
        for ((name, value) in pending.writes) {
            if (name !in pending.later) {
                out[name] = value
                continue
            }
            val filled = SnippetStore.fillAsks(value, answers.orEmpty()).trim()
            if (SnippetValueTokens.keeps(filled) && filled.length <= MAX_VALUE_CHARS) out[name] = filled
        }
        return out
    }

    /**
     * Puts back what the last [commit] wrote over, when [text] is what it
     * saved for: the expansion went again, swapped for another or undone by
     * a backspace.
     */
    @Synchronized
    fun undo(text: String) {
        val previous = last ?: return
        if (!previous.isFor(keyOf(text))) return
        last = null
        val next = read().toMutableMap()
        for ((name, value) in previous.before) {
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

    /**
     * Puts [values] in place of every value here, as a backup restores them:
     * only names a snippet could use, values cut to [MAX_VALUE_CHARS], and
     * [MAX_VALUES] of them.
     */
    @Synchronized
    fun restore(values: Map<String, String>) {
        last = null
        write(portable(values))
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
        return waiting.keys.filter { waited -> typedAs(key, waited) }.maxByOrNull { it.length }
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
        private val NAME by releasable { Regex("""[\p{L}_][\p{L}\p{N}_]{0,39}""") }

        fun isName(name: String): Boolean = NAME.matches(name)

        /** [values] as they may be kept: names in small letters that a snippet could use, values cut to length, at most [MAX_VALUES]. */
        fun portable(values: Map<String, String>): Map<String, String> {
            val out = LinkedHashMap<String, String>()
            for ((name, value) in values) {
                val key = normal(name)
                if (!isName(key) || key in out) continue
                if (out.size >= MAX_VALUES) break
                out[key] = value.take(MAX_VALUE_CHARS)
            }
            return out
        }

        /** The key the values ride under inside a backup's snippets section. */
        const val BACKUP_KEY = "values"

        /** [values] as a backup carries them: `{ "balance": "980" }`. */
        fun toJson(values: Map<String, String>): JsonObject =
            JsonObject(values.toSortedMap().mapValues { JsonPrimitive(it.value) })

        /** The values in a backup's [element], or null when it holds none; anything but text is left out. */
        fun fromJson(element: JsonElement?): Map<String, String>? {
            val obj = element as? JsonObject ?: return null
            return portable(
                obj.entries.mapNotNull { (name, value) ->
                    (value as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { name to it }
                }.toMap(),
            )
        }

        /**
         * A backup's [file] values added to those [here], as a merge does: a
         * name here keeps its value, since a running balance on the phone is
         * newer than the one in a file, and a name only the file has comes in.
         */
        fun merged(here: Map<String, String>, file: Map<String, String>): Map<String, String> {
            val mine = portable(here)
            return portable(mine + portable(file).filterKeys { it !in mine })
        }

        private fun normal(name: String): String = name.trim().lowercase(Locale.ROOT)

        /** Whether the text keyed [key] is the one keyed [waited], or it with a few marks after it. */
        private fun typedAs(key: String, waited: String): Boolean =
            key == waited || waited.isNotEmpty() && key.startsWith(waited) && key.length - waited.length <= MAX_TAIL &&
                key.substring(waited.length).none(Char::isLetterOrDigit)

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
     * Whether a set's worked-out [value] is saved as it is: not when it came
     * out empty, or still holds a `{`, which is a sum that could not be
     * worked out or a fill-in field not yet answered.
     */
    fun keeps(value: String): Boolean = value.isNotEmpty() && '{' !in value

    /**
     * A set's worked-out [value] written under [name]: now, or once its
     * fill-in fields are answered when it still holds some (#1913).
     */
    fun save(name: String, value: String, values: SnippetValueAccess) {
        when {
            keeps(value) -> values.set(name, value)
            SnippetStore.hasAsks(value) -> values.setLater(name, value)
        }
    }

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
                save(set.name, apply(set.value, values).replace(SnippetStore.CURSOR_MARKER, "").trim(), values)
                i = set.end
                continue
            }
            val span = if (c == '{') SnippetMath.spanAt(text, i) else null
            val sum = span?.let {
                SnippetMath.evaluate(it.body, group = { null }, saved = values::get)
                    ?: SnippetMath.awaitingAnswers(it.body, group = { null }, saved = values::get)
            }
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
