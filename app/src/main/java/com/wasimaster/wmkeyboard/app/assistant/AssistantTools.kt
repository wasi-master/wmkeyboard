package com.wasimaster.wmkeyboard.app.assistant

import com.wasimaster.wmkeyboard.app.SearchBoost
import com.wasimaster.wmkeyboard.app.SettingsSearchEntry
import com.wasimaster.wmkeyboard.app.SettingsSearchVocabulary
import com.wasimaster.wmkeyboard.app.lowMemoryOverrides
import com.wasimaster.wmkeyboard.app.searchSettings
import com.wasimaster.wmkeyboard.app.searchTokens
import com.wasimaster.wmkeyboard.core.netlog.NetSource
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.tools.AiToolCall
import com.wasimaster.wmkeyboard.core.tools.AiToolLoop
import com.wasimaster.wmkeyboard.core.tools.AiToolResult
import com.wasimaster.wmkeyboard.core.tools.AiToolSpec
import com.wasimaster.wmkeyboard.core.tools.WmDocs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * The five things the Settings assistant (#788) can do, as tools a model calls.
 *
 * * `search_settings` reads the real settings index, the one the search screen
 *   ranks, so every row the assistant names is one that exists.
 * * `show_setting` puts a row a search returned in front of the user, as a
 *   card with where it lives and an Open button, by the id the search gave.
 *   It never leaves the conversation: opening is the user's tap. An id the
 *   index does not hold is refused, so a made-up route goes nowhere.
 * * `get_setting` and `propose_change` are about [AssistantSetting]s only, by
 *   the names a search gave. There are about a thousand, so no prompt lists
 *   them: a search says which of its rows can be changed, what they hold and
 *   what they take. One call proposes any number of changes (#1798). A
 *   proposal is not a change: it is put in front of the user with the current
 *   and the proposed value, and only their Apply writes it.
 * * `search_docs` searches the documentation site ([WmDocs]), for what no
 *   settings row explains: which files an import takes, how a feature works.
 *   Only the query leaves the phone.
 *
 * None of these return a value outside [AssistantSetting], which holds no
 * secret, so a key or an address cannot reach the model through them.
 */
internal class AssistantTools(
    private val index: List<SettingsSearchEntry>,
    private val settings: () -> KeyboardSettings,
    private val host: Host,
    private val refs: SettingRefs = SettingRefs(),
    /** Synonyms and filler words, so a request in a whole sentence still finds rows. */
    private val vocabulary: SettingsSearchVocabulary = SettingsSearchVocabulary.NONE,
    /** The settings page the assistant was opened from, whose rows a search prefers; blank for none. */
    private val page: String = "",
) : AiToolLoop.Executor {

    /** What the tools ask of the screen. Called on the tool's own thread. */
    interface Host {
        /** Shows [entry] as a card the user can open it from. */
        fun show(entry: SettingsSearchEntry)

        /** Shows a proposal for the user to apply or ignore. Returns its id. */
        fun propose(setting: AssistantSetting, from: String, to: String): Int
    }

    val specs: List<AiToolSpec> = listOf(
        AiToolSpec(
            SEARCH,
            "Find settings rows by what they do. Returns up to $MAX_RESULTS rows, each with an id, its title, " +
                "where it lives and what it says, and for a row you can change its name, its value now and what " +
                "it takes. Search before you name, open or change a setting.",
            schema("query" to "Words describing one setting, in the user's language or English. Search once per setting."),
        ),
        AiToolSpec(
            SHOW,
            "Show one settings row to the user as a card with where it lives and an Open button. " +
                "It does not leave the chat. Use an id from $SEARCH.",
            schema("id" to "The id $SEARCH gave for the row."),
        ),
        AiToolSpec(
            GET,
            "Read what settings you can change hold now, and what they take.",
            schema("name" to "A name $SEARCH gave after \"changeable as\", or several with commas between."),
        ),
        AiToolSpec(
            PROPOSE,
            "Propose changing one or more settings. The user sees the current and the new values and decides; " +
                "nothing changes until they press Apply. Put every change of one request in one call.",
            schema(
                "changes" to "One change a line, as name=value, such as key_vibration=false. A name is one " +
                    "$SEARCH gave after \"changeable as\", or $TOOLBAR for the tools pinned to the toolbar, " +
                    "such as $TOOLBAR=CLIPBOARD, VOICE ($GET lists the tools there are).",
            ),
        ),
        AiToolSpec(
            DOCS,
            "Search WM Keyboard's documentation, for questions a settings row does not answer: how a feature works, " +
                "which files an import accepts, how to do something step by step. Returns sections with their links.",
            schema("query" to "What to look for, in English."),
        ),
    )

    /**
     * The tools an on-device model is offered: no documentation search, which
     * is the one that needs the network and the longest to describe, and every
     * description is prefilled again on every round.
     */
    val localSpecs: List<AiToolSpec> = specs.filter { it.name != DOCS }

    override fun run(call: AiToolCall): AiToolResult = runCatching {
        when (call.name) {
            SEARCH -> search(call)
            SHOW -> show(call)
            GET -> get(call)
            PROPOSE -> propose(call)
            DOCS -> docs(call)
            else -> AiToolResult(call, "", error = "No tool named ${call.name}.")
        }
    }.getOrElse { AiToolResult(call, "", error = it.message ?: "The tool failed.") }

    private fun search(call: AiToolCall): AiToolResult {
        val query = call.argument("query") ?: return AiToolResult(call, "", error = "No query given.")
        val hits = lookup(query)
        if (hits.isEmpty()) return AiToolResult(call, "No settings row matches \"$query\".")
        return AiToolResult(call, describe(hits))
    }

    /**
     * The rows a search for [query] finds, best first, as [search] ranks them.
     *
     * The ranking wants most words of a query on one row, which is right for
     * the search box and wrong for "make it more compact and turn off key
     * vibration": no row holds both halves, so the whole finds nothing much.
     * The halves are looked up apart too, and a half that still finds nothing
     * word by word. Their results take turns, so each half has its best row
     * near the top. A row on the page the assistant was opened from wins a
     * near tie.
     */
    fun lookup(query: String, limit: Int = MAX_RESULTS): List<SettingsSearchEntry> {
        if (query.isBlank()) return emptyList()
        val parts = query.split(CLAUSES).map { it.trim() }.filter { it.isNotEmpty() }
        val whole = ranked(query)
        if (parts.size < 2 && whole.isNotEmpty()) return whole.take(limit)
        val found = listOf(whole) + parts.flatMap { part ->
            val hits = ranked(part)
            if (hits.isNotEmpty()) listOf(hits) else searchTokens(part, vocabulary).filter(::says).map(::ranked)
        }
        return (0 until limit)
            .flatMap { place -> found.mapNotNull { it.getOrNull(place) } }
            .distinctBy { it.key }
            .take(limit)
    }

    private val onPage: SearchBoost =
        if (page.isBlank()) SearchBoost.NONE else SearchBoost { key, _ -> if (key.substringBefore('#') == page) PAGE_BOOST else 0 }

    private fun ranked(query: String): List<SettingsSearchEntry> = searchSettings(query, index, vocabulary, onPage)

    /** Whether one [word] of a request is worth a search of its own. */
    private fun says(word: String) = word.length > 2 && word !in FILLER

    /**
     * [hits] the way a search answers the model: one line each, with the short
     * id a link names, and for a row it can change the name to change it by,
     * the value now and what it takes, so no second call has to ask.
     */
    fun describe(hits: List<SettingsSearchEntry>): String {
        val now = settings()
        return hits.joinToString("\n") { entry ->
            buildString {
                append("id=").append(refs.idFor(entry.key)).append(" | ").append(entry.title)
                if (entry.screen.isNotEmpty()) append(" | in ").append(entry.screen)
                if (entry.subtitle.isNotEmpty()) append(" | ").append(entry.subtitle)
                AssistantSetting.byTitle(entry.titleRes)?.let {
                    append(" | changeable as ").append(it.name)
                    append(", now ").append(it.read(now)).append(", takes ").append(it.accepts)
                }
                if (lowMemoryOverrides(entry.titleRes, now)) append(" | ").append(NOT_IN_FORCE)
            }
        }
    }

    /** [rows] by id and title alone: what is on a page, without reading the user's values out of it. */
    fun named(rows: List<SettingsSearchEntry>): String =
        rows.joinToString("\n") { "id=${refs.idFor(it.key)} | ${it.title}" }

    /**
     * What a ready-made request usually comes down to ([AssistantPreset]), as
     * the model reads it: each setting, what it holds and what would suit.
     * Settings already there are left out, so it has nothing to propose twice.
     */
    fun describe(preset: AssistantPreset): String {
        val now = settings()
        val titles = index.filter { it.titleRes != 0 }.associateBy { it.titleRes }
        return preset.wanting(now).joinToString("\n") { (setting, value) ->
            val title = titles[setting.titleRes]
            buildString {
                append(setting.name)
                if (title != null) append(" | ").append(title.title).append(" | id=").append(refs.idFor(title.key))
                append(" | now ").append(setting.read(now)).append(" | suggested ").append(value)
            }
        }
    }

    private fun show(call: AiToolCall): AiToolResult {
        val id = call.argument("id") ?: return AiToolResult(call, "", error = "No id given.")
        val entry = entry(id)
            ?: return AiToolResult(call, "", error = "No settings row has the id \"$id\". Search first.")
        host.show(entry)
        return AiToolResult(
            call,
            "Showed ${entry.title}${if (entry.screen.isEmpty()) "" else " in ${entry.screen}"}. " +
                "The user opens it from the card when they want to.",
        )
    }

    /** The row a short id from [search] names; a full key is still taken, for an id written out whole. */
    private fun entry(id: String): SettingsSearchEntry? {
        val key = refs.keyFor(id) ?: id
        return index.firstOrNull { it.key == key }
    }

    private fun get(call: AiToolCall): AiToolResult {
        val names = call.argument("name")?.split(',', '\n', ' ')?.filter { it.isNotBlank() }.orEmpty()
        val now = settings()
        val known = names.mapNotNull { AssistantSetting.byName(it) }
        if (known.isEmpty()) return unknown(call)
        return AiToolResult(call, known.joinToString("\n") { "${it.name} is ${it.read(now)}; it takes ${it.accepts}.${inForce(it, now)}" })
    }

    private fun inForce(setting: AssistantSetting, now: KeyboardSettings): String =
        if (lowMemoryOverrides(setting.titleRes, now)) " It is $NOT_IN_FORCE." else ""

    private fun propose(call: AiToolCall): AiToolResult {
        val asked = changesIn(call)
        if (asked.isEmpty()) return AiToolResult(call, "", error = "No changes given. Write them as name=value, one a line.")
        val now = settings()
        val said = ArrayList<String>()
        val wrong = ArrayList<String>()
        for ((name, raw) in asked.take(MAX_CHANGES)) {
            val setting = AssistantSetting.byName(name)
            val to = setting?.parse(raw)
            val from = setting?.read(now)
            when {
                setting == null || from == null -> wrong += "$name cannot be changed here: $UNKNOWN"
                to == null -> wrong += "${setting.name} takes ${setting.accepts}, not \"$raw\"."
                from == to -> said += "${setting.name} is already $to. Nothing to propose."
                else -> {
                    host.propose(setting, from, to)
                    said += "Proposed ${setting.name}: $from -> $to.${inForce(setting, now)}"
                }
            }
        }
        if (said.isEmpty()) return AiToolResult(call, "", error = wrong.joinToString("\n"))
        return AiToolResult(call, (said + wrong).joinToString("\n") + "\nThe user decides with Apply; do not say anything is changed.")
    }

    /**
     * The changes a call asks for, as names and raw values. A small model
     * writes the list its own way, so lines, semicolons and commas between
     * changes all count, a colon counts as an equals sign, and a lone name and
     * value under those names is a change too.
     */
    private fun changesIn(call: AiToolCall): List<Pair<String, String>> {
        val listed = written(call)?.let { text ->
            CHANGE.findAll(text).map { it.groupValues[1] to it.groupValues[2].trim().trim('"', '\'', '.') }.toList()
        }
        if (!listed.isNullOrEmpty()) return listed
        val name = call.argument("name") ?: return emptyList()
        return listOf(name to (call.argument("value") ?: return emptyList()))
    }

    /** The changes as one string: as asked for, or read out of a list or an object some models write instead. */
    private fun written(call: AiToolCall): String? = call.argument("changes") ?: runCatching {
        Json.parseToJsonElement(call.arguments).jsonObject["changes"]?.toString()?.filterNot { it in "[]{}\"" }
    }.getOrNull()

    private fun docs(call: AiToolCall): AiToolResult {
        val query = call.argument("query") ?: return AiToolResult(call, "", error = "No query given.")
        return AiToolResult(call, WmDocs.format(query, WmDocs.search(query, source = NetSource.AI_CHAT)))
    }

    private fun unknown(call: AiToolCall) = AiToolResult(call, "", error = UNKNOWN)

    private fun schema(vararg properties: Pair<String, String>): JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            for ((name, description) in properties) {
                putJsonObject(name) {
                    put("type", "string")
                    put("description", description)
                }
            }
        }
        put("required", buildJsonArray { properties.forEach { add(JsonPrimitive(it.first)) } })
    }

    companion object {
        const val SEARCH = "search_settings"
        const val SHOW = "show_setting"
        const val GET = "get_setting"
        const val PROPOSE = "propose_change"
        const val DOCS = "search_docs"
        const val MAX_RESULTS = 8

        /** The toolbar's pinned tools, which no settings row stands for, so a search cannot name it. */
        const val TOOLBAR = "toolbar_tools"

        /** Said of a stored value that low memory mode overrides, with the name to change that mode by. */
        private const val NOT_IN_FORCE = "not in use while Low memory mode (power_saving_low_memory) is on"

        /** More than this from one call is a model that has lost count. */
        private const val MAX_CHANGES = 20

        private const val UNKNOWN = "not a setting you can change. Use a name $SEARCH gave after \"changeable as\"; " +
            "for any other row, show it and let the user change it."

        /** Enough to settle a near tie for a row on the page the user came from, not to outrank a better match. */
        private const val PAGE_BOOST = 20

        /**
         * `name = value`, up to the next such pair or the end. A pinned
         * plugin, button or folder is written `plugin:…` inside a toolbar
         * list, which is not the start of another pair.
         */
        private val CHANGE =
            Regex("""(\w+)\s*(?:=|:|->)\s*(.*?)\s*(?=[\n;,]\s*(?!(?:plugin|custom|folder):)\w+\s*(?:=|:|->)|;|\n|$)""")

        /** Where one wish in a sentence ends and the next begins. */
        private val CLAUSES = Regex("""[,;.!?\n]+|\s(?:and|then|but|also|plus)\s""", RegexOption.IGNORE_CASE)

        /** Words of a request that say nothing about which setting it means. */
        private val FILLER = setOf(
            "turn", "make", "set", "keep", "keeps", "want", "would", "like", "please", "more", "less", "most", "only",
            "use", "can", "you", "how", "what", "does", "this", "that", "page", "row", "setting", "settings", "keyboard",
            "change", "the", "and", "not", "off", "all", "some", "when", "while", "have", "get", "need", "should",
        )
    }
}

/**
 * Short ids for the rows the assistant has been shown: `s1`, `s2`, in the order
 * searches returned them. A row's own key holds spaces and a `#`, which a
 * markdown link cannot carry, and the answer links rows as `setting:s3`. Only a
 * row a search returned has an id, so a link can only name a row that exists.
 */
internal class SettingRefs {
    private val keys = HashMap<String, String>()
    private val ids = HashMap<String, String>()

    @Synchronized
    fun idFor(key: String): String = ids.getOrPut(key) { "s${ids.size + 1}".also { keys[it] = key } }

    @Synchronized
    fun keyFor(id: String): String? = keys[id.trim().removePrefix(LINK_SCHEME)]

    @Synchronized
    fun clear() {
        keys.clear()
        ids.clear()
    }

    companion object {
        /** The scheme of a link to a row in an answer: `[Long-press delay](setting:s3)`. */
        const val LINK_SCHEME = "setting:"
    }
}
