package com.wasimaster.wmkeyboard.docshots

import androidx.compose.ui.test.performTouchInput
import com.wasimaster.wmkeyboard.core.addons.AddonStore
import com.wasimaster.wmkeyboard.core.aichat.AiChatMessage
import com.wasimaster.wmkeyboard.core.aichat.AiChatStore
import com.wasimaster.wmkeyboard.core.aihistory.AiHistoryEntry
import com.wasimaster.wmkeyboard.core.aihistory.AiHistoryStore
import com.wasimaster.wmkeyboard.core.aimemory.AiMemoryStore
import com.wasimaster.wmkeyboard.core.layout.Key
import com.wasimaster.wmkeyboard.core.layout.KeyAction
import com.wasimaster.wmkeyboard.core.notes.NoteStore
import com.wasimaster.wmkeyboard.core.plugins.PluginActionSpec
import com.wasimaster.wmkeyboard.core.plugins.PluginManifest
import com.wasimaster.wmkeyboard.core.plugins.PluginManifestCodec
import com.wasimaster.wmkeyboard.core.plugins.PluginProviderRef
import com.wasimaster.wmkeyboard.core.plugins.PluginProviderSpec
import com.wasimaster.wmkeyboard.core.plugins.PluginStore
import com.wasimaster.wmkeyboard.core.plugins.PluginToolSpec
import com.wasimaster.wmkeyboard.core.providers.PluginProviders
import com.wasimaster.wmkeyboard.core.providers.ProviderChain
import com.wasimaster.wmkeyboard.core.providers.ProviderCredential
import com.wasimaster.wmkeyboard.core.providers.ProviderEntry
import com.wasimaster.wmkeyboard.core.providers.ProviderTool
import com.wasimaster.wmkeyboard.core.providers.ProviderTypes
import com.wasimaster.wmkeyboard.core.selection.SelectionMacro
import com.wasimaster.wmkeyboard.core.settings.AiProvider
import com.wasimaster.wmkeyboard.core.settings.AiSuggestDisplay
import com.wasimaster.wmkeyboard.core.settings.Extension
import com.wasimaster.wmkeyboard.core.settings.PluginToolPlace
import com.wasimaster.wmkeyboard.core.settings.ProviderEdits
import com.wasimaster.wmkeyboard.core.settings.SettingsDepth
import com.wasimaster.wmkeyboard.core.settings.ToolbarTool
import com.wasimaster.wmkeyboard.core.settings.providerChain
import com.wasimaster.wmkeyboard.core.settings.toolKeysOf
import com.wasimaster.wmkeyboard.core.tools.AiActionSpec
import com.wasimaster.wmkeyboard.core.tools.AiInsertMode
import com.wasimaster.wmkeyboard.core.tools.AiMemoryNote
import com.wasimaster.wmkeyboard.core.tools.AiToolActivity
import com.wasimaster.wmkeyboard.core.tools.AiToolSource
import com.wasimaster.wmkeyboard.core.tools.AiTools
import com.wasimaster.wmkeyboard.core.tools.BuiltInAiActions
import com.wasimaster.wmkeyboard.core.tools.McpCatalogEntry
import com.wasimaster.wmkeyboard.core.tools.McpCatalogStore
import com.wasimaster.wmkeyboard.core.tools.McpEra
import com.wasimaster.wmkeyboard.core.tools.McpHeader
import com.wasimaster.wmkeyboard.core.tools.McpServerSpec
import com.wasimaster.wmkeyboard.core.tools.McpTool
import com.wasimaster.wmkeyboard.core.tools.McpToolPolicy
import com.wasimaster.wmkeyboard.ime.AiChatAction
import com.wasimaster.wmkeyboard.ime.PanelMode
import com.wasimaster.wmkeyboard.ime.RecentMediaSearches
import com.wasimaster.wmkeyboard.ime.aichat.AiChatController
import kotlinx.coroutines.flow.first
import java.io.File
import java.net.URLEncoder

/*
 * The second half of HelpAssist.kt: AI, plugins, add-ons, features and the
 * provider pages. The model is a local server that always gives one answer;
 * chats are written to the chat store finished, so a picture of a tool step
 * does not depend on a run going well.
 */

/** An OpenAI-shaped [answer], streamed when the request asks for a stream. */
private fun assistAnswer(answer: String) = FakeApi.Route("/chat/completions", type = "text/event-stream") { req ->
    fun escaped(text: String) = text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
    if (req.body.contains("\"stream\":true") || req.body.contains("\"stream\": true")) {
        answer.split(Regex("(?<= )")).map { piece ->
            "data: {\"choices\":[{\"delta\":{\"content\":\"${escaped(piece)}\"}}]}\n\n".toByteArray()
        } + "data: [DONE]\n\n".toByteArray()
    } else {
        listOf("{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"${escaped(answer)}\"}}]}".toByteArray())
    }
}

/** The AI tool set up with a server that always says [answer]; web searches go to the same server. */
private suspend fun Seed.assistAi(answer: String = "") {
    val api = fakeWeb(assistAnswer(answer))
    repo.setAiProvider(AiProvider.OPENAI_COMPATIBLE)
    repo.setAiCompatibleUrl(api.base)
    repo.setAiCompatibleModel("gpt-4o-mini")
    repo.setSearxUrl(api.base)
}

/** The chat store written fresh. The controller keeps the one it opened for the whole process, so it is let go first. */
private fun Seed.assistChatStore(fill: AiChatStore.() -> Unit) {
    val controller = AiChatController
    controller::class.java.getDeclaredField("storeInstance").apply { isAccessible = true }.set(controller, null)
    val file = File(context.filesDir, AiChatStore.FILE_PATH)
    file.delete()
    file.parentFile?.mkdirs()
    AiChatStore(file).apply {
        fill()
        save()
    }
}

private fun AiChatStore.assistExchange(question: String, answer: AiChatMessage, at: Long) {
    val chat = newConversation(at)
    appendMessage(chat.id, AiChatMessage(role = AiChatMessage.ROLE_USER, content = question, timestamp = at))
    appendMessage(chat.id, answer)
}

private fun assistReply(
    text: String,
    tools: List<AiToolActivity> = emptyList(),
    followUps: List<String> = emptyList(),
    reasoning: String = "",
) = AiChatMessage(
    role = AiChatMessage.ROLE_ASSISTANT,
    content = text,
    timestamp = System.currentTimeMillis() - 60_000,
    provider = "OPENAI_COMPATIBLE",
    model = "gpt-4o-mini",
    toolUses = tools,
    followUps = followUps,
    reasoning = reasoning,
)

/** The keyboard's chat, open on one question and its [answer]. */
private fun assistChat(question: String, answer: () -> AiChatMessage) = KbShot("", seed = {
    assistAi()
    assistChatStore { assistExchange(question, answer(), System.currentTimeMillis() - 120_000) }
}, steps = {
    panel(PanelMode.AI)
    service.onAiChatAction(AiChatAction.SetMode(true)); settle()
    service.onAiChatAction(AiChatAction.Open(1L)); pause(500); settle()
})

/** The list of chats, each named by [titles] or, where that is null, by its first words. */
private fun assistChatList(titles: List<String?>) = KbShot("", seed = {
    assistAi()
    assistChatStore {
        val now = System.currentTimeMillis()
        titles.forEachIndexed { i, title ->
            val at = now - (titles.size - i) * 3_600_000L
            assistExchange(chatOpeners[i], assistReply("Sure, here is a start."), at)
            if (title != null) rename(i + 1L, title, false)
        }
    }
}, steps = {
    panel(PanelMode.AI)
    service.onAiChatAction(AiChatAction.SetMode(true)); settle()
    service.onAiChatAction(AiChatAction.ToggleSessions); settle()
})

private val chatOpeners = listOf(
    "hey can you help me work out what to pack for five days in the hills",
    "ok so my basil keeps going yellow and i dont know if its the water",
    "whats a good way to explain fractions to somebody who is eight",
)

private val chatTitles = listOf("Packing for the hills", "Yellow basil leaves", "Teaching fractions")

private const val TRAIN_QUESTION = "When does the night train stop running this winter?"

private val trainSources = listOf(
    AiToolSource("Winter timetable", "https://example.com/timetable"),
    AiToolSource("Night train changes", "https://example.org/night-train"),
)

private fun searchStep(target: String) = AiToolActivity(tool = AiTools.WEB_SEARCH, target = target, sources = trainSources)

private val fetchStep = AiToolActivity(
    tool = AiTools.WEB_FETCH, target = "example.com",
    sources = listOf(AiToolSource("Winter timetable", "https://example.com/timetable")),
)

private val trainGuess = assistChat(TRAIN_QUESTION) {
    assistReply("I can't look up this winter's timetable. Check the train company's website for the last date.")
}

private val planQuestions = listOf(
    "How much power does each kind of heater use?",
    "What does each one cost to run for a month?",
    "Which kind is safest in a small room?",
    "How long does each kind last?",
    "Which kinds are the quietest?",
    "What do buyers complain about most?",
)

private fun assistPlan(questions: Int) = assistChat("Which heater should I get for a small room?") {
    assistReply(
        "An oil-filled radiator suits a small room best.",
        listOf(
            AiToolActivity(
                tool = AiTools.RESEARCH_PLAN,
                output = planQuestions.take(questions).joinToString("\n") { "[x] $it" },
            ),
        ),
    )
}

/** The plan as the model writes it, for a run the picture stops at the approval card. */
private val planJson = planQuestions.take(3).joinToString(",", "{\"questions\":[", "]}") {
    "{\"question\":\"$it\",\"searches\":[\"heater small room\"]}"
}

private val planAsked = KbShot("", seed = {
    assistAi(planJson)
    assistChatStore { }
    repo.setAiResearchReviewPlan(true)
}, steps = {
    panel(PanelMode.AI)
    service.onAiChatAction(AiChatAction.SetMode(true)); settle()
    service.onAiChatAction(AiChatAction.FocusComposer); settle()
    service.onAiChatAction(AiChatAction.SetChatMode("research"))
    type("Which heater should I get for a small room?")
    service.onAiChatAction(AiChatAction.Send)
    pause(3000)
})

// ------------------------------------------------------------ AI actions

private const val HAIKU_ID = BuiltInAiActions.CUSTOM_PREFIX + "haiku"

private val haiku = AiActionSpec(id = HAIKU_ID, name = "Make a haiku", task = "Turn the text into a haiku about the same thing.")

private const val RAIN = "The rain kept us indoors all afternoon, so we baked bread."

/** The AI panel with an action of the user's own first in the row. */
private fun assistAction(spec: AiActionSpec, text: String? = RAIN, steps: KbSteps.() -> Unit = {}) =
    KbShot("", kind = "multiline", hint = "Message", text = text, seed = {
        assistAi("Rain taps on the glass\nflour drifts through the warm kitchen\nbread fills the grey hours")
        repo.upsertAiAction(spec)
        repo.setAiActionOrder(listOf(spec.id))
    }, steps = {
        panel(PanelMode.AI); settle()
        steps()
    })

private val runHaiku: KbSteps.() -> Unit = { tap("Make a haiku"); pause(1500); settle() }

private val applyHaiku: KbSteps.() -> Unit = { tap("Make a haiku"); pause(1500); settle(); tap("Replace"); pause(500); settle() }

// ------------------------------------------------------------ suggestions from the model

/** Typing [text] with AI suggestions on, shown in the strip, and the model finishing the sentence. */
private fun assistSuggest(text: String, answer: String = "about ten minutes") = KbShot("", seed = {
    assistAi(answer)
    repo.setAiStripSuggest(true)
    repo.setAiStripSuggestDisplay(AiSuggestDisplay.STRIP)
}, steps = {
    pause(500)
    type(text)
    // Between two words the strip rests until the field says where the caret went.
    if (text.endsWith(" ")) typingEcho()
    pause(2500)
    settle()
})

/** The same in the middle of a word, where the strip has words of its own beside the model's. */
private val assistSuggestMidWord = assistSuggest("i will be there in the mor", "morning with the keys")
    .seededWith { repo.setAiStripSuggestComposing(true) }

/**
 * After a finished word. The next words and the model's are put in by hand: the
 * clocks here run ahead of the server, and the strip only comes up for words.
 */
private val assistSuggestAfterWord = assistSuggest("i will be there in ").let { shot ->
    shot.copy(steps = {
        shot.steps(this)
        typingState { state ->
            state.copy(
                suggestions = listOf("the", "a", "my"),
                aiSuggest = if (state.settings.ai.stripSuggestAfterWord) "about ten minutes" else null,
            )
        }
        pause(500)
    })
}

private val aiShots: List<HelpShot> = listOf(
    toggle(
        "toolai_ai_show_thinking_title",
        KbShot("", kind = "multiline", text = "cant make it tmrw, can we do thursday", seed = {
            assistAi(
                "<think>The writer wants to move a meeting. Keep it short, warm and clear, and ask one question.</think>\n\n" +
                    "I can't make it tomorrow. Could we do Thursday instead?",
            )
        }, steps = { panel(PanelMode.AI); tap("Rewrite"); pause(2000); settle() }),
        HelpCrop.KEYBOARD,
    ) { setAiShowThinking(it) },
    toggle(
        "toolai_ai_diff_first_title",
        KbShot("", kind = "multiline", text = "Their going to the store tomorow, but there not sure when they will be back.", seed = {
            assistAi("They're going to the store tomorrow, but they're not sure when they will be back.")
            repo.setAiDiffView(true)
        }, steps = { panel(PanelMode.AI); tap("Fix grammar"); pause(2000); settle() }),
        HelpCrop.KEYBOARD,
    ) { setAiDiffOpensFirst(it) },
    toggle(
        "toolai_ai_hold_menu_title",
        // The field stays empty: words in it put suggestions where the tools are.
        KbShot("", seed = {
            assistAi()
            repo.setToolbarTools(toolKeysOf(ToolbarTool.AI, ToolbarTool.CLIPBOARD, ToolbarTool.EMOJI))
        }, steps = {
            holdDescription("AI")
            // The menu opens as the finger lifts.
            keysNode("AI").performTouchInput { up() }
            settle()
        }),
        HelpCrop.KEYBOARD, aboveDp = 220,
    ) { setAiHoldPicksAction(it) },
    still(
        "toolai_ai_picture_describer_title",
        assistChat("Look at the picture I sent. What should I water first?") {
            assistReply(
                "Water the fern first: its soil looks the driest of the three.",
                listOf(AiToolActivity(tool = AiTools.DESCRIBE_IMAGE, output = "Three potted plants on a sill. The fern on the left has dry, pale soil.")),
            )
        },
    ),
    still("toolai_ai_tools_group_title", assistChat(TRAIN_QUESTION) {
        assistReply("It runs until 28 February, then starts again in May.", listOf(searchStep("night train winter timetable"), fetchStep))
    }),
    assistPair(
        "toolai_ai_tool_search_title", trainGuess,
        assistChat(TRAIN_QUESTION) {
            assistReply("It runs until 28 February, then starts again in May.", listOf(searchStep("night train winter timetable")))
        },
    ),
    assistPair(
        "toolai_ai_tool_fetch_title",
        assistChat("What does example.com/timetable say about the night train?") {
            assistReply("I can't open web pages. Paste the text here and I can read it.")
        },
        assistChat("What does example.com/timetable say about the night train?") {
            assistReply("The page says it runs until 28 February, then starts again in May.", listOf(fetchStep))
        },
    ),
    assistPair(
        "toolai_ai_tool_rounds_title",
        assistChat(TRAIN_QUESTION) { assistReply("It seems to stop in February.", listOf(searchStep("night train winter"))) },
        assistChat(TRAIN_QUESTION) {
            assistReply(
                "It runs until 28 February, then starts again in May.",
                listOf(searchStep("night train winter"), fetchStep, searchStep("night train last day"), searchStep("night train May")),
            )
        },
        labels = "=1" to "=4",
    ),
    toggle(
        "toolai_chat_enter_sends_title",
        KbShot("", seed = {
            assistAi("A lemon cake, if you have an hour.")
            assistChatStore { }
        }, steps = {
            panel(PanelMode.AI)
            service.onAiChatAction(AiChatAction.SetMode(true)); settle()
            service.onAiChatAction(AiChatAction.FocusComposer); settle()
            type("What should I bake today?")
            key(Key(label = "", action = KeyAction.Enter)); pause(2000)
        }),
        HelpCrop.KEYBOARD,
    ) { setAiChatEnterSends(it) },
    assistPair("toolai_chat_auto_rename_title", assistChatList(listOf(null, null, null)), assistChatList(chatTitles)),
    assistPair(
        "toolai_chat_follow_ups_title",
        assistChat("How do I keep basil alive indoors?") { assistReply("Give it six hours of light and water it when the top of the soil is dry.") },
        assistChat("How do I keep basil alive indoors?") {
            assistReply(
                "Give it six hours of light and water it when the top of the soil is dry.",
                followUps = listOf("Which window is best?", "How do I trim it?", "Why are the leaves yellow?"),
            )
        },
    ),
    gallery(
        "toolai_research_depth_title",
        "toolai_research_depth_quick" to assistPlan(3),
        "toolai_research_depth_standard" to assistPlan(4),
        "toolai_research_depth_deep" to assistPlan(6),
    ),
    assistPair("toolai_research_review_plan_title", assistPlan(3), planAsked),
    assistPair("toolai_keep_chats_title", assistChatList(emptyList()), assistChatList(chatTitles)),
    assistPair(
        "toolai_memory_enabled_title",
        assistChat("I'm vegetarian. What can I cook tonight?") { assistReply("Try a chickpea curry with rice. It takes half an hour.") },
        assistChat("I'm vegetarian. What can I cook tonight?") {
            assistReply(
                "Try a chickpea curry with rice. It takes half an hour.",
                listOf(AiToolActivity(tool = AiTools.REMEMBER, memory = AiMemoryNote(id = 1L, text = "Is vegetarian"))),
            )
        },
    ),
    assistPair(
        "tooldetail_brave_research_title",
        assistChat(TRAIN_QUESTION) { assistReply("It stops at the end of February.") },
        assistChat(TRAIN_QUESTION) {
            assistReply(
                "It runs until 28 February, then starts again in May. The operator moved the date forward by a week this year.",
                listOf(searchStep("night train winter timetable"), searchStep("night train last day"), searchStep("night train changes")),
                reasoning = "The first page gives the date, the second explains why it moved.",
            )
        },
    ),
)

private val aiActionShots: List<HelpShot> = listOf(
    still("toolai_strip_suggest_group_title", assistSuggest("i will be there in ")),
    toggle("toolai_strip_suggest_title", assistSuggestMidWord) { setAiStripSuggest(it) },
    toggle("toolai_strip_suggest_after_words_title", assistSuggestMidWord) { setAiStripSuggestAfterWords(it) },
    toggle("toolai_strip_suggest_after_word_title", assistSuggestAfterWord) { setAiStripSuggestAfterWord(it) },
    toggle("toolai_strip_suggest_composing_title", assistSuggest("i will be there in the mor", "morning with the keys")) {
        setAiStripSuggestComposing(it)
    },
    toggle(
        "toolai_strip_suggest_only_unsure_title",
        assistSuggest("see you there, hel", "hello from the station").seededWith { repo.setAiStripSuggestComposing(true) },
    ) { setAiStripSuggestOnlyUnsure(it) },
    toggle("toolai_strip_suggest_languages_title", assistSuggestMidWord) { setAiStripSuggestLanguage("en", it) },
    assistPair(
        "toolai_ai_actions_title",
        KbShot("", kind = "multiline", text = RAIN, seed = { assistAi() }, steps = { panel(PanelMode.AI); settle() }),
        KbShot("", kind = "multiline", text = RAIN, seed = {
            assistAi()
            repo.upsertAiAction(haiku)
            repo.upsertAiAction(AiActionSpec(id = BuiltInAiActions.CUSTOM_PREFIX + "list", name = "Shopping list", task = "List what to buy."))
            repo.setAiActionHidden(BuiltInAiActions.FORMAL_ID, true)
            repo.setAiActionHidden(BuiltInAiActions.FRIENDLY_ID, true)
            repo.setAiActionHidden(BuiltInAiActions.EXPLAIN_ID, true)
            repo.setAiActionOrder(listOf(HAIKU_ID, BuiltInAiActions.CUSTOM_PREFIX + "list", BuiltInAiActions.FIX_GRAMMAR_ID))
        }, steps = { panel(PanelMode.AI); settle() }),
        labels = "common_default" to "common_custom",
    ),
    assistPair(
        "toolai_ai_action_ask_title",
        assistAction(haiku, steps = runHaiku),
        assistAction(haiku.copy(askEachRun = true), steps = runHaiku),
    ),
    assistPair(
        "toolai_ai_action_prefill_title",
        assistAction(haiku.copy(askEachRun = true), steps = runHaiku),
        assistAction(haiku.copy(askEachRun = true, prefillPrompt = true), steps = runHaiku),
    ),
    assistPair(
        "toolai_ai_action_empty_field_title",
        assistAction(haiku, text = null),
        assistAction(haiku.copy(worksWithoutText = true), text = null),
    ),
    assistPair(
        "toolai_ai_action_append_title",
        assistAction(haiku, steps = applyHaiku),
        assistAction(haiku.copy(insertMode = AiInsertMode.APPEND), steps = applyHaiku),
        crop = HelpCrop.TEXT,
    ),
    still("toolai_hub_tools_title", docs("tools/ai-panel-idle")),
    still(
        "toolai_reply_tones_title",
        KbShot("", mode = "chat", seed = { assistAi() }, steps = {
            copy("Are you free on Saturday? We need one more person for the picnic.")
            panel(PanelMode.AI_REPLY); pause(1000); settle()
            tap("Paste copied"); settle()
        }),
    ),
)

// ------------------------------------------------------------ AI in the settings app

private val historyRecords = listOf(
    Triple("Rewrite", "cant make it tmrw", "I can't make it tomorrow."),
    Triple("Fix grammar", "Their going to the store", "They're going to the store."),
    Triple("Summarize", "The meeting covered the garden, the budget and the paint.", "Garden, budget and paint."),
)

private fun Seed.assistHistory(records: Boolean) {
    val file = File(context.filesDir, AiHistoryStore.FILE_PATH)
    file.delete()
    file.parentFile?.mkdirs()
    if (!records) return
    val now = System.currentTimeMillis()
    AiHistoryStore(file).apply {
        historyRecords.forEachIndexed { i, (name, input, output) ->
            add(
                AiHistoryEntry(
                    id = i + 1L, timestamp = now - (historyRecords.size - i) * 600_000L,
                    actionId = BuiltInAiActions.REWRITE_ID, actionName = name,
                    provider = AiProvider.OPENAI_COMPATIBLE.name, model = "gpt-4o-mini",
                    input = input, output = output, durationMs = 900,
                ),
            )
        }
        save()
    }
}

private fun Seed.assistMemories(vararg facts: String) {
    val store = AiMemoryStore.shared(context) ?: return
    store.clear()
    facts.forEach { store.remember(it, System.currentTimeMillis()) }
    store.save()
}

private const val MCP_ID = McpServerSpec.ID_PREFIX + "1"
private const val MCP_URL = "https://mcp.example.com/notes"

private val mcpTools = listOf(
    McpTool(name = "search_notes", title = "Search notes", description = "Finds notes by their words.", readOnly = true),
    McpTool(name = "create_note", title = "Create a note", description = "Adds a new note."),
    McpTool(name = "delete_note", title = "Delete a note", description = "Removes a note for good.", destructive = true),
)

private suspend fun Seed.assistMcp() {
    repo.setSettingsDepth(SettingsDepth.EVERYTHING)
    repo.upsertMcpServer(
        McpServerSpec(
            id = MCP_ID, name = "Team notes", url = MCP_URL,
            toolPolicies = mapOf("search_notes" to McpToolPolicy.ALLOW, "create_note" to McpToolPolicy.ASK, "delete_note" to McpToolPolicy.OFF),
        ),
        listOf(McpHeader("X-Workspace", "garden-club"), McpHeader("X-Client", "keyboard")),
    )
    McpCatalogStore.put(
        context, MCP_ID,
        McpCatalogEntry(url = MCP_URL, era = McpEra.MODERN, version = "2025-06-18", serverName = "Team notes", tools = mcpTools, fetchedAt = System.currentTimeMillis()),
    )
}

/** Two services on the AI list, each with a key, the second of them in use. */
private suspend fun Seed.twoProviders() {
    val models = mapOf(ProviderTypes.ANTHROPIC.id to "claude-sonnet-5-5", ProviderTypes.OPENAI.id to "gpt-4o-mini")
    repo.saveProviders(
        ProviderEdits.Change(
            ProviderTool.AI,
            ProviderChain(models.keys.map { ProviderEntry(it) }),
            models.map { (type, model) -> ProviderCredential(id = type, typeId = type, apiKey = "docs", model = model) },
        ),
    )
    repo.setAiProviderKey(ProviderTypes.OPENAI.id, AiProvider.OPENAI)
}

/** An action's own page, cut to the prompt the app sends for it. */
private fun assistPrompt(key: String, off: AiActionSpec, on: AiActionSpec) = HelpScreen(
    key, HelpShot.COMPARE,
    listOf("common_off" to off, "common_on" to on).map { (label, spec) ->
        HelpScreenFrame(
            label, "ai_action_edit/$HAIKU_ID",
            seed = {
                repo.setSettingsDepth(SettingsDepth.EVERYTHING)
                repo.upsertAiAction(spec)
            },
            setting = "toolai_ai_action_preview_title",
        )
    },
    HelpCrop.ROWS,
)

private val aiScreens: List<HelpScreen> = listOf(
    screenStill("toolai_ai_providers_title", "tool/AI", seed = { twoProviders() }) { tap("Add a provider"); settle() },
    screenStill(
        "toolai_ai_in_use_title", "tool/AI", seed = { twoProviders() },
        setting = "toolai_ai_in_use_title", crop = HelpCrop.SCREEN,
    ) { tap("In use"); settle() },
    // Scrolled up, clear of the buttons that float over the foot of the page.
    screenToggle(
        "toolai_hub_settings_assistant_title", "ai",
        base = { repo.setSettingsDepth(SettingsDepth.EVERYTHING) },
        steps = { scrollTo("Offer the Settings assistant") },
    ) { setSettingsAssistant(it) },
    assistPrompt("toolai_ai_action_raw_title", haiku, haiku.copy(rawPrompt = true)),
    assistPrompt("toolai_ai_action_output_only_title", haiku.copy(outputOnly = false), haiku),
    // The records themselves, at the foot of the page: what was sent, and what came back.
    screenStill(
        "toolai_ai_history_title", "ai_history",
        seed = { assistHistory(true); repo.setAiHistoryEnabled(true) },
    ) { scrollTo("Search the history") },
    screenStill(
        "toolai_memory_list_title", "ai_memory",
        seed = {
            assistMemories("Is vegetarian", "Likes answers in metric units", "Has a balcony that gets morning sun")
            repo.setAiMemoryEnabled(true)
        },
        setting = "toolai_memory_list_title",
    ),
    screenStill(
        "toolai_ai_mcp_servers_group_title", "ai_mcp",
        seed = {
            assistMcp()
            repo.upsertMcpServer(McpServerSpec(id = McpServerSpec.ID_PREFIX + "2", name = "Recipe box", url = "https://mcp.example.org/recipes"), null)
        },
        setting = "toolai_ai_mcp_servers_group_title",
    ),
    screenStill("toolai_ai_mcp_headers_title", "ai_mcp_edit/$MCP_ID", seed = { assistMcp() }, setting = "toolai_ai_mcp_headers_title"),
    screenStill("toolai_ai_mcp_tools_title", "ai_mcp_edit/$MCP_ID", seed = { assistMcp() }, setting = "toolai_ai_mcp_tools_title"),
    screenStill(
        "toolai_ai_provider_headers_title", "provider/ai/openai",
        seed = {
            repo.setSettingsDepth(SettingsDepth.EVERYTHING)
            twoProviders()
            repo.setAiProviderHeaders(AiProvider.OPENAI, listOf(McpHeader("X-Project", "keyboard"), McpHeader("X-Team", "garden-club")))
        },
        setting = "toolai_ai_provider_headers_title",
    ),
)

// ------------------------------------------------------------ plugins

private const val PLUGIN_ID = "com.example.unitpal"

private val PLUGIN_SCRIPT = """
    import wm

    def transform(text, action_id):
        return text.title()
""".trimIndent()

/** One plugin installed fresh. The store is the process's own, so what the test before left goes first. */
private fun Seed.assistPlugin(risky: Boolean = true): PluginStore {
    PluginStore.attach(context)
    val store = PluginStore.get(context)
    store.reload()
    store.plugins().forEach { store.delete(it.id) }
    store.setSubsystemEnabled(true)
    store.setAutoDisableOnAbandon(true)
    store.setAllowRisky(risky)
    store.adopt(
        PluginManifest(
            format = PluginManifestCodec.FORMAT,
            id = PLUGIN_ID,
            name = "Unit Pal",
            pluginVersion = "1.2",
            author = "Example Studio",
            description = "Turns recipe amounts into grams and tidies titles.",
            permissions = listOf("storage", "selection", "network"),
            hosts = listOf("api.example.com"),
            actions = listOf(
                PluginActionSpec(id = "title", name = "Title case", summary = "Capital letters on every word", icon = "title"),
                PluginActionSpec(id = "grams", name = "To grams", summary = "Cups and ounces as grams", icon = "scale"),
            ),
            tool = PluginToolSpec(icon = "kitchen"),
            providers = listOf(PluginProviderSpec(tool = PluginProviderSpec.TOOL_SEARCH, id = "recipes", name = "Recipe search")),
        ),
        PLUGIN_SCRIPT,
    )
    return store
}

private val pluginRow = PluginProviderRef.keyOf(PLUGIN_ID, "${PluginProviderSpec.TOOL_SEARCH}/recipes")

private fun assistPluginScreens(key: String, setting: String, change: PluginStore.(Boolean) -> Unit) = HelpScreen(
    key, HelpShot.COMPARE,
    listOf("common_off" to false, "common_on" to true).map { (label, on) ->
        HelpScreenFrame(label, "plugin/$PLUGIN_ID", seed = { assistPlugin().change(on) }, setting = setting)
    },
)

private val pluginScreens: List<HelpScreen> = listOf(
    assistPluginScreens("plugins_auto_disable_title", "plugins_detail_enabled_title") { on ->
        setAutoDisableOnAbandon(on)
        // Two hangs with the switch off leave the plugin on, under a line that says the app turned it off.
        repeat(if (on) PLUGIN_HANGS else PLUGIN_HANGS - 1) { recordAbandon(PLUGIN_ID) }
    },
    assistPluginScreens("plugins_risky_title", "plugins_permissions_title") { on -> setAllowRisky(on) },
    screenStill("plugins_permissions_title", "plugin/$PLUGIN_ID", seed = { assistPlugin() }) {
        tap("Connect to the internet, to the websites it lists"); settle()
    },
    screenStill("plugins_providers_title", "tool/WEB_SEARCH", seed = {
        assistPlugin()
        repo.saveProviders(ProviderEdits.addEntry(repo.settings.first(), ProviderTool.SEARCH, PluginProviders.entry(pluginRow)))
    }) { scrollTo("Recipe search", substring = true); ring("Recipe search", substring = true) },
    screenStill("plugins_add_title", "addon_repo/$ADDON_ROUTE_ARG", seed = {
        assistRepo(
            "plugin" to "Unit Pal", "plugin" to "Word Counter", "plugin" to "Dice Roller", "plugin" to "Recipe Search",
        )
    }),
)

private const val PLUGIN_HANGS = 2

private val pluginShots: List<HelpShot> = listOf(
    assistPair(
        "plugins_detail_enabled_title",
        KbShot("", seed = { assistPlugin().setEnabled(PLUGIN_ID, false) }, steps = { panel(PanelMode.PLUGINS); pause(1000); settle() }),
        KbShot("", seed = { assistPlugin().setEnabled(PLUGIN_ID, true) }, steps = { panel(PanelMode.PLUGINS); pause(1000); settle() }),
    ),
    assistChoices(
        "plugins_tile_title",
        KbShot("", seed = {
            assistPlugin()
            repo.setToolbarTools(toolKeysOf(ToolbarTool.EMOJI, ToolbarTool.CLIPBOARD, ToolbarTool.NOTES))
            repo.setSecondToolbar(true)
        }, steps = { pause(500); settle() }),
        "plugins_tile_none" to PluginToolPlace.NONE,
        "plugins_tile_toolbar" to PluginToolPlace.TOOLBAR,
        "plugins_tile_second_row" to PluginToolPlace.SECOND_ROW,
    ) { setPluginToolPlace(PLUGIN_ID, it) },
    still(
        "plugins_actions_title",
        KbShot("", text = "banana bread with walnuts", seed = {
            assistPlugin()
            repo.setSelectionMacrosEnabled(true)
            repo.setSelectionMacros(setOf(SelectionMacro.COPY))
        }, steps = { select("banana bread"); pause(800); settle() }),
    ),
)

// ------------------------------------------------------------ add-on repositories

private const val ADDON_URL = "https://example.com/addons/wmkeyboard-repo.json"

/** The repository's address as the route carries it. */
private const val ADDON_ROUTE_ARG = "https%3A%2F%2Fexample.com%2Faddons%2Fwmkeyboard-repo.json"

/** A repository already fetched, listing [addons] as type and name. */
private fun Seed.assistRepo(vararg addons: Pair<String, String>) {
    check(URLEncoder.encode(ADDON_URL, "UTF-8") == ADDON_ROUTE_ARG)
    AddonStore.attach(context)
    val store = AddonStore.get(context)
    val ref = requireNotNull(store.addRepo(ADDON_URL)) { "the repository was refused" }
    val rows = addons.joinToString(",") { (type, name) ->
        val id = name.lowercase().replace(' ', '-')
        """{"id":"$id","type":"$type","name":"$name","version":"1.0.0","author":"Example Studio",""" +
            """"description":"${addonWords[type].orEmpty()}","path":"$type/$id.zip","sizeBytes":4200,"license":"CC0-1.0"}"""
    }
    store.cacheManifest(
        ref.manifestUrl,
        """{"format":"wmkeyboard-repo","version":1,"repo":{"id":"com.example.addons","name":"Example add-ons",""" +
            """"description":"A small collection to try.","author":"Example Studio"},"addons":[$rows]}""",
    )
}

private val addonWords = mapOf(
    "plugin" to "A small tool that runs in the keyboard.",
    "theme" to "Colours and key shapes.",
    "layout" to "Another arrangement of the keys.",
    "snippets" to "Ready-made shortcuts for longer text.",
)

private val addonScreens: List<HelpScreen> = listOf(
    screenStill("addon_repos_section_title", "addon_repo/$ADDON_ROUTE_ARG", seed = {
        assistRepo(
            "theme" to "Midnight", "layout" to "Braille", "snippets" to "Email Phrases", "plugin" to "Unit Pal",
        )
    }),
    // A switched-off feature takes the rows that open its screens with it: Keyboard modes on Advanced.
    screenToggle("extension_screens_title", "advanced") { setExtensionEnabled(Extension.MODES, it) },
)

// ------------------------------------------------------------ features and shortcuts

private val manyFeatures = listOf(
    Extension.STICKERS, Extension.SCANNERS, Extension.HANDWRITING, Extension.CALCULATORS, Extension.WEB_SEARCH,
    Extension.CAMERA_AND_GALLERY, Extension.CALENDAR_AND_CLOCK, Extension.GENERATORS, Extension.TYPING_TEST,
)

private val toolbox = KbShot("", steps = { panel(PanelMode.TOOLBOX); settle() })

private fun searchChip(text: String) = KbShot("", seed = { repo.setSearchTriggers(true) }, steps = { type(text); pause(800); settle() })

private val featureShots: List<HelpShot> = listOf(
    toggle("extensions_group_title", toolbox, HelpCrop.KEYBOARD) { on -> manyFeatures.forEach { setExtensionEnabled(it, on) } },
    toggle("extension_enabled_title_v2", toolbox, HelpCrop.KEYBOARD) { setExtensionEnabled(Extension.STICKERS, it) },
    toggle(
        "extension_tools_title",
        KbShot("", seed = {
            repo.setToolbarTools(toolKeysOf(ToolbarTool.EMOJI, ToolbarTool.CALCULATOR, ToolbarTool.UNIT_CONVERT, ToolbarTool.CLIPBOARD))
        }, steps = { pause(500); settle() }),
    ) { setExtensionEnabled(Extension.CALCULATORS, it) },
    toggle("search_shortcuts_title", searchChip("@gif happy birthday")) { setSearchTriggers(it) },
    gallery(
        "search_shortcuts_group",
        "=@gif" to searchChip("@gif happy birthday"),
        "=@wiki" to searchChip("@wiki northern lights"),
        "=@translate" to searchChip("@translate good morning"),
    ),
    assistChoices(
        "tooldetail_notes_save_selection_title",
        KbShot("", text = "Pick up the parcel before noon", seed = {
            val file = File(context.filesDir, NoteStore.FILE_PATH)
            file.delete()
            file.parentFile?.mkdirs()
            NoteStore(file).apply {
                add("Water the plants", title = "Things to do")
                save()
            }
            repo.setSelectionMacrosEnabled(true)
            repo.setSelectionMacros(setOf(SelectionMacro.SAVE_NOTE))
        }, steps = {
            select("Pick up the parcel before noon"); pause(800); settle()
            tap("Save as note"); pause(800); settle()
            panel(PanelMode.NOTES); pause(800); settle()
            // Added to the end of the note, past what its card on the list has room for.
            if (service.uiState.value.settings.notes.saveSelectionAppends) {
                tap("Things to do", substring = true); pause(800); settle()
            }
        }),
        "tooldetail_notes_save_new_label" to false,
        "tooldetail_notes_save_append_label" to true,
    ) { setNotesSaveSelectionAppends(it) },
)

// ------------------------------------------------------------ provider pages

private val gifs = docs("emoji/gif-panel-trending")

private suspend fun Seed.giphyOn(on: Boolean) {
    val chain = repo.settings.first().providerChain(ProviderTool.GIF).toggled(ProviderTypes.GIPHY.id, on)
    repo.saveProviders(ProviderEdits.setChain(ProviderTool.GIF, chain))
}

private fun recentSearches(on: Boolean) = gifs.copy(
    seed = {
        gifs.seed(this)
        // Kept outside the settings store, so the test before's switch has to be undone.
        RecentMediaSearches.get(context).apply {
            clear()
            setOn(on)
            if (on) listOf("thank you", "happy cat", "good morning").forEach { record(it, false) }
        }
    },
    steps = {
        panel(PanelMode.GIF); pause(2000); settle()
        service.onMediaQueryTap(); pause(500); settle()
    },
)

private val providerShots: List<HelpShot> = listOf(
    assistPair("providers_page_on_title", gifs.seededWith { giphyOn(false) }, gifs.seededWith { giphyOn(true) }),
    toggle("tooldetail_klipy_memes_title", gifs, HelpCrop.KEYBOARD) { setKlipyMemes(it) },
    assistChoices(
        "tooldetail_searx_categories_title", docs("tools/web-search-results"),
        "=None" to emptyList<String>(),
        "=News, Videos" to listOf("news", "videos"),
    ) { setSearchSearxCategories(it) },
    assistPair("tooldetail_media_recent_searches_title", recentSearches(false), recentSearches(true)),
    // What was said in German, as each setting writes it down.
    assistPair(
        "voice_translate_title",
        KbShot("", text = "Wo ist der Bahnhof?", steps = { glideCaretToEnd() }),
        KbShot("", text = "Where is the train station?", steps = { glideCaretToEnd() }),
        crop = HelpCrop.TEXT,
    ),
)

internal val ASSIST_MORE_SHOTS: List<HelpShot> = aiShots + aiActionShots + pluginShots + featureShots + providerShots

internal val ASSIST_MORE_SCREENS: List<HelpScreen> = aiScreens + pluginScreens + addonScreens
