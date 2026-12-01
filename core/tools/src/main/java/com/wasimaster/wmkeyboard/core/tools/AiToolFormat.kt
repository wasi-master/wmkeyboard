package com.wasimaster.wmkeyboard.core.tools

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * How a model with no function calling of its own is told about the tools it
 * may call, and how its calls are read back out of what it writes.
 *
 * [AiMarkerToolFormat] is every such model's, unless its family was trained
 * on a form of its own that the keyboard knows ([AiLfmToolFormat]).
 */
interface AiToolFormat {

    /** What to append to the system prompt for [tools]; empty when there are none. */
    fun instructions(tools: List<AiToolSpec>): String

    /** A finished round's [text]: what the user may see of it, and its calls. */
    fun read(text: String, tools: List<AiToolSpec>): AiToolProtocol.Reading

    /** What may be shown of a round still being written, with no part of a call in it. */
    fun visible(partial: String, tools: List<AiToolSpec>): String
}

/** [AiToolProtocol]'s marker, described in words and read leniently. */
object AiMarkerToolFormat : AiToolFormat {
    override fun instructions(tools: List<AiToolSpec>): String = AiToolProtocol.instructions(tools)

    override fun read(text: String, tools: List<AiToolSpec>): AiToolProtocol.Reading = AiToolProtocol.read(text, tools)

    /**
     * A half-written `<tool_c` must be held back rather than flashed into the
     * panel, which is exactly what a filter fed but not flushed does.
     */
    override fun visible(partial: String, tools: List<AiToolSpec>): String = AiToolProtocol.Filter(tools).feed(partial)
}

/** What a model that is offered no tools at all is told (#1667). */
object AiNoTools {
    const val RULE = "\n\nYou have no tools here, so you can only write replies. You cannot set alarms or timers, " +
        "save notes, open apps or change anything on the phone. If the user asks for something like that, " +
        "say that you cannot do it. Never say that it was done."
}

/**
 * The tool calling Liquid AI's LFM2 and LFM2.5 models were trained on (#1667).
 *
 * Their documentation (docs.liquid.ai/lfm/key-concepts/tool-use, and the
 * "Tool Use" section of the LFM2.5-1.2B-Instruct model card) has the tools at
 * the end of the system prompt as `List of tools: [{"name": …}, …]`, each one
 * a JSON object with its parameters' schema, which is also what the chat
 * template in their GGUF files writes. The model answers with a Python list
 * of calls between two special tokens:
 *
 *     <|tool_call_start|>[set_alarm(time="21:00")]<|tool_call_end|>
 *
 * llama.cpp leaves special tokens out of the text it hands back, so usually
 * only the list is there. Both are read: the list between the tokens whatever
 * it holds, and a bare list only when it starts with a tool the run offered
 * and its bracket, so a list in an ordinary answer stays there. Each item of a
 * list has to be one whole call: one that was cut off, or that only mentions
 * a tool, is reported as not run. Everything around a list goes through
 * [AiToolProtocol] as any other model's text does.
 *
 * [roomChars] is how long the list of tools may be. Written in full it is
 * about three times as long as the plain list other models get, so past that
 * length the parameters lose their descriptions (the plain list has none
 * either), and past it again the plain list is what is sent.
 */
class AiLfmToolFormat(private val roomChars: Int) : AiToolFormat {

    override fun instructions(tools: List<AiToolSpec>): String {
        if (tools.isEmpty()) return ""
        val list = sequenceOf(true, false)
            .map { described -> toolList(tools, described) to described }
            // In full only with room to spare: the answer needs some too.
            .firstOrNull { (text, described) -> text.length <= if (described) roomChars * 5 / 8 else roomChars }
            ?.first
            ?: return AiToolProtocol.instructions(tools)
        return "\n\n" + RULES + "\n" + list
    }

    override fun read(text: String, tools: List<AiToolSpec>): AiToolProtocol.Reading {
        val split = split(text, tools, final = true)
        val rest = AiToolProtocol.read(split.text, tools)
        val calls = ArrayList<AiToolCall>()
        val unreadable = ArrayList<AiToolProtocol.Unreadable>()
        for (item in split.lists.flatMap(::items)) {
            val call = callOf(item, tools)
            if (call != null) {
                calls += call
            } else {
                unreadable += AiToolProtocol.Unreadable(CALL_HEAD.find(item)?.groupValues?.get(1).orEmpty(), item)
            }
        }
        return AiToolProtocol.Reading(rest.text, calls + rest.calls, unreadable + rest.unreadable)
    }

    /**
     * The call [item] is, or null when it is not one whole call, `NAME(…)` or
     * a JSON object. A tool that was not offered still makes a call: the loop
     * tells the model there is no such tool.
     */
    private fun callOf(item: String, tools: List<AiToolSpec>): AiToolCall? {
        var written = item
        val head = CALL_HEAD.find(item)
        if (head != null) {
            val name = head.groupValues[1]
            val open = head.range.last
            if (AiToolProtocol.matchClose(item, open) != item.length) return null
            if (tools.none { it.name == name }) return AiToolCall(id = "", name = name, arguments = "{}")
            // With the bracket against the name, which is how it is read.
            written = name + item.substring(open)
        } else if (!item.startsWith("{")) {
            return null
        }
        // Text left over means the call found was only part of the item, such
        // as one inside an argument's words.
        val reading = AiToolProtocol.read(written, tools)
        return reading.calls.singleOrNull()?.takeIf { reading.text.isEmpty() && reading.unreadable.isEmpty() }
    }

    override fun visible(partial: String, tools: List<AiToolSpec>): String =
        AiMarkerToolFormat.visible(split(partial, tools, final = false).text, tools)

    /** A text with its lists of calls taken out, and those lists. */
    private class Split(val text: String, val lists: List<String>)

    /**
     * Takes the lists of calls out of [text]. Until it is [final], a list
     * still being written, or an end that could turn into one, is left out
     * of the text as well.
     */
    private fun split(text: String, tools: List<AiToolSpec>, final: Boolean): Split {
        val names = tools.mapTo(HashSet()) { it.name }
        val out = StringBuilder()
        val lists = ArrayList<String>()
        var i = 0
        while (i < text.length) {
            if (text.startsWith(END, i)) {
                i += END.length
                continue
            }
            if (text.startsWith(START, i)) {
                val from = i + START.length
                val close = text.indexOf(END, from)
                val end = if (close >= 0) close else listAfter(text, from)
                // With no end to the list, the calls before the cut still count.
                if (end >= 0 || final) lists += text.substring(from, if (end >= 0) end else text.length)
                i = if (end >= 0) end else text.length
                continue
            }
            if (!final && couldBeToken(text, i)) break
            if (text[i] == '[') {
                val end = bareList(text, i, names, final)
                if (end == UNDECIDED) break
                if (end > i) {
                    lists += text.substring(i, end)
                    i = end
                    continue
                }
            }
            out.append(text[i])
            i++
        }
        return Split(out.toString(), lists)
    }

    /** The end of the list that follows [from], or -1 when none does or it never closes. */
    private fun listAfter(text: String, from: Int): Int {
        val open = skipSpace(text, from)
        return if (open < text.length && text[open] == '[') AiToolProtocol.matchClose(text, open) else -1
    }

    /**
     * The end of the list of calls that opens at [start] with no token before
     * it, [NOT_A_LIST], or [UNDECIDED] when more of the stream could settle it.
     */
    private fun bareList(text: String, start: Int, names: Set<String>, final: Boolean): Int {
        val from = skipSpace(text, start + 1)
        val at = nameEnd(text, from)
        val name = text.substring(from, at)
        if (at >= text.length) {
            return if (!final && names.any { it.startsWith(name) }) UNDECIDED else NOT_A_LIST
        }
        if (name !in names || text[at] != '(') return NOT_A_LIST
        val close = AiToolProtocol.matchClose(text, start)
        return when {
            close >= 0 -> close
            final -> unclosedEnd(text, from)
            else -> UNDECIDED
        }
    }

    /**
     * Where a finished text's list stops when it never closes, its first call
     * starting at [from]: after its last whole call, so words that follow are
     * kept, or at the end of [text] when one of its calls was cut off.
     */
    private fun unclosedEnd(text: String, from: Int): Int {
        var at = from
        var whole = from
        while (true) {
            val open = nameEnd(text, at)
            if (open >= text.length) return text.length
            if (open == at || text[open] != '(') return whole
            whole = AiToolProtocol.matchClose(text, open)
            if (whole < 0) return text.length
            at = skipSpace(text, whole)
            if (at >= text.length || text[at] != ',') return whole
            at = skipSpace(text, at + 1)
        }
    }

    private fun nameEnd(text: String, from: Int): Int {
        var i = from
        while (i < text.length && (text[i].isLetterOrDigit() || text[i] == '_' || text[i] == '-')) i++
        return i
    }

    /** Whether the end of [text] from [at] is the start of one of the two tokens. */
    private fun couldBeToken(text: String, at: Int): Boolean {
        if (text[at] != '<' || text.length - at >= START.length) return false
        val tail = text.substring(at)
        return START.startsWith(tail) || END.startsWith(tail)
    }

    /** The calls of one list, each as written. */
    private fun items(list: String): List<String> {
        val body = list.trim()
        val calls = if (body.startsWith("[")) {
            AiToolProtocol.splitTopLevel(body.substring(1).removeSuffix("]"))
        } else {
            listOf(body)
        }
        return calls.map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun toolList(tools: List<AiToolSpec>, described: Boolean): String =
        tools.joinToString(", ", prefix = "List of tools: [", postfix = "]") { tool ->
            spaced(
                buildJsonObject {
                    put("name", tool.name)
                    put("description", tool.description)
                    put("parameters", if (described) tool.parameters else brief(tool.parameters))
                },
            )
        }

    /** [schema] with each parameter cut down to its type and its fixed choices. */
    private fun brief(schema: JsonObject): JsonObject {
        val properties = schema["properties"] as? JsonObject ?: return schema
        val cut = properties.mapValues { (_, value) ->
            if (value is JsonObject) JsonObject(value.filterKeys { it == "type" || it == "enum" }) else value
        }
        return JsonObject(schema.toMutableMap().also { it["properties"] = JsonObject(cut) })
    }

    /** [element] as JSON with a space after each comma and colon, as the models' own examples have it. */
    private fun spaced(element: JsonElement): String = when (element) {
        is JsonObject -> element.entries.joinToString(", ", "{", "}") { (key, value) ->
            JsonPrimitive(key).toString() + ": " + spaced(value)
        }
        is JsonArray -> element.joinToString(", ", "[", "]") { spaced(it) }
        else -> element.toString()
    }

    private fun skipSpace(text: String, from: Int): Int {
        var i = from
        while (i < text.length && text[i].isWhitespace()) i++
        return i
    }

    companion object {
        private const val START = "<|tool_call_start|>"
        private const val END = "<|tool_call_end|>"

        private const val NOT_A_LIST = -1
        private const val UNDECIDED = -2

        /** A call's name and the bracket that opens its arguments. */
        private val CALL_HEAD by lazy { Regex("""^([A-Za-z_][A-Za-z0-9_.-]*)\s*\(""") }

        private const val RULES =
            "You can do things and look things up only by calling the tools listed below. When the user asks for " +
                "something one of them does, call it. Its answer comes back as a message starting " +
                AiToolProtocol.RESULT_PREFIX + ", and you then reply to the user normally. Never say something was " +
                "done unless a " + AiToolProtocol.RESULT_PREFIX + " says so."
    }
}
