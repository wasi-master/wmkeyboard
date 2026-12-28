package com.wasimaster.wmkeyboard.ime.aichat

import android.annotation.SuppressLint
import android.content.Context
import com.wasimaster.wmkeyboard.config.BuildConfig
import com.wasimaster.wmkeyboard.core.netlog.NetSource
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.ime.R
import com.wasimaster.wmkeyboard.core.aichat.AiChatConversation
import com.wasimaster.wmkeyboard.core.aicore.GeminiNano
import com.wasimaster.wmkeyboard.core.aichat.AiChatFile
import com.wasimaster.wmkeyboard.core.aichat.AiChatMessage
import com.wasimaster.wmkeyboard.core.aichat.AiChatStore
import com.wasimaster.wmkeyboard.core.localllm.ChatReplay
import com.wasimaster.wmkeyboard.core.reply.ReplyShots
import com.wasimaster.wmkeyboard.core.localllm.LlamaCpp
import com.wasimaster.wmkeyboard.core.localllm.LocalLlmCatalog
import com.wasimaster.wmkeyboard.core.localllm.LocalLlmEngine
import com.wasimaster.wmkeyboard.core.localllm.LocalLlmStore
import com.wasimaster.wmkeyboard.core.localllm.NpuRouting
import com.wasimaster.wmkeyboard.core.localllm.NpuSupport
import com.wasimaster.wmkeyboard.core.localllm.PromptTooLongException
import com.wasimaster.wmkeyboard.core.localllm.VisionUnsupportedException
import com.wasimaster.wmkeyboard.core.providers.ProviderTypes
import com.wasimaster.wmkeyboard.core.settings.AiProvider
import com.wasimaster.wmkeyboard.core.settings.AiProviders
import com.wasimaster.wmkeyboard.core.settings.aiRows
import com.wasimaster.wmkeyboard.core.settings.aiThrough
import com.wasimaster.wmkeyboard.core.settings.AiSettings
import com.wasimaster.wmkeyboard.core.settings.DataSaverStatus
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.settings.LocalLlmBackend
import com.wasimaster.wmkeyboard.core.settings.MeteredDecision
import com.wasimaster.wmkeyboard.core.settings.MeteredFeature
import com.wasimaster.wmkeyboard.core.net.NetworkWatcher
import com.wasimaster.wmkeyboard.core.settings.homes
import com.wasimaster.wmkeyboard.core.settings.OcrEngine
import com.wasimaster.wmkeyboard.core.tools.OnlineOcr
import com.wasimaster.wmkeyboard.core.tools.AiAnswerFormat
import com.wasimaster.wmkeyboard.core.tools.AiCalendarArgs
import com.wasimaster.wmkeyboard.core.tools.AiChatMode
import com.wasimaster.wmkeyboard.core.tools.AiChatModes
import com.wasimaster.wmkeyboard.core.tools.AiClient
import com.wasimaster.wmkeyboard.core.tools.AiFollowUps
import com.wasimaster.wmkeyboard.core.tools.AiMarkerToolFormat
import com.wasimaster.wmkeyboard.core.tools.AiNoTools
import com.wasimaster.wmkeyboard.core.tools.AiResearch
import com.wasimaster.wmkeyboard.core.tools.AiResearchWeb
import com.wasimaster.wmkeyboard.core.tools.AiToolCall
import com.wasimaster.wmkeyboard.core.tools.ToolApiKeys
import com.wasimaster.wmkeyboard.core.tools.WebFetchClient
import com.wasimaster.wmkeyboard.core.tools.AiPhase
import com.wasimaster.wmkeyboard.core.tools.AiPrompts
import com.wasimaster.wmkeyboard.core.tools.AiThinking
import com.wasimaster.wmkeyboard.core.tools.AiToolActivity
import com.wasimaster.wmkeyboard.core.tools.AiToolApproval
import com.wasimaster.wmkeyboard.core.tools.AiToolApprovalGate
import com.wasimaster.wmkeyboard.core.tools.AiToolApprover
import com.wasimaster.wmkeyboard.core.tools.AiToolLoop
import com.wasimaster.wmkeyboard.core.tools.AiTools
import com.wasimaster.wmkeyboard.core.tools.AiToolResult
import com.wasimaster.wmkeyboard.core.tools.AiToolRunner
import com.wasimaster.wmkeyboard.core.tools.AiPictureText
import com.wasimaster.wmkeyboard.core.tools.AiVision
import com.wasimaster.wmkeyboard.core.tools.ToolHttp
import com.wasimaster.wmkeyboard.core.tools.ToolHttpException
import com.wasimaster.wmkeyboard.ime.aimemory.AiMemoryRecall
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Drives the AI chat's generations. An object with its own scope, like
 * LocalLlmDownloadManager, so a running answer survives every navigation and
 * the screen only ever renders state: the saved transcript from [store] plus
 * the one live [run].
 *
 * Two surfaces draw it: the chat screen in the settings app and the chat mode
 * of the keyboard's AI panel (#280). It lives in this module because both can
 * see it here, and the two share one process, so they share this object, its
 * store and its live run. That is the whole of how a chat begun on the keyboard
 * carries on in the app: there is nothing to hand over.
 *
 * The same stale-sequence pattern as the keyboard's AI panel: an on-device
 * generation is a blocking native call that outlives any cancellation, so a
 * bumped [runSeq] — not a cancelled job — is what retires it, and late
 * callbacks are dropped by comparing their captured sequence.
 */
object AiChatController {

    /**
     * The model the chat screen sends to: a row of the AI list, or one local
     * model. [rowKey] is the row's `ProviderEntry.key`; [name] the nickname
     * that tells two rows of one service apart, blank for the service's own.
     */
    data class ModelChoice(
        val provider: AiProvider,
        val localModelId: String = "",
        val rowKey: String = "",
        val name: String = "",
    ) {
        /**
         * What the store remembers as the last model. A service's own row
         * keeps the provider's name, as before the list, so the last chat's
         * model is still found after an update.
         */
        val key: String
            get() = when {
                provider == AiProvider.ON_DEVICE -> AiChatStore.ON_DEVICE_KEY_PREFIX + localModelId
                rowKey.isEmpty() || rowKey == AiProviders.type(provider).id -> provider.name
                else -> rowKey
            }

        /**
         * Gemini Nano through Android AICore: an on-device choice whose model
         * is the phone's, not a file of ours. Only the app's screens offer it
         * ([appChoices]).
         */
        val isNano: Boolean
            get() = provider == AiProvider.ON_DEVICE && localModelId == GeminiNano.MODEL_ID
    }

    /**
     * Everything that can answer right now, in the order the pickers draw it:
     * the downloaded models when the AI list has the on-device row, then the
     * list's other rows.
     */
    fun choices(context: Context, settings: KeyboardSettings): List<ModelChoice> {
        val rows = settings.aiRows()
        val local = if (rows.any { it.typeId == ProviderTypes.ON_DEVICE_AI.id }) {
            downloadedLocalModels(context).map { ModelChoice(AiProvider.ON_DEVICE, it, rowKey = ProviderTypes.ON_DEVICE_AI.id) }
        } else {
            emptyList()
        }
        return local + rows.mapNotNull { row ->
            val provider = AiProviders.of(row.typeId)?.takeIf { it != AiProvider.ON_DEVICE } ?: return@mapNotNull null
            ModelChoice(provider, rowKey = row.key, name = row.customName)
        }
    }

    /** Gemini Nano as a picker choice; see [ModelChoice.isNano]. */
    val NANO_CHOICE = ModelChoice(AiProvider.ON_DEVICE, GeminiNano.MODEL_ID, rowKey = GeminiNano.MODEL_ID)

    /**
     * [choices] for the app's own screens, the AI chat and the Settings
     * assistant: Gemini Nano last, when AICore says this phone has it or can
     * fetch it ([GeminiNano.refresh]). Never the keyboard's: AICore answers
     * only an app that is in front, and the keyboard is always over another
     * app, so its panels keep to [choices].
     */
    fun appChoices(context: Context, settings: KeyboardSettings): List<ModelChoice> =
        choices(context, settings) + listOfNotNull(NANO_CHOICE.takeIf { GeminiNano.offered })

    /** The model to preselect: last used if still available, else the first. */
    fun initialChoice(store: AiChatStore, available: List<ModelChoice>): ModelChoice? {
        val lastKey = store.lastModelKey()
        return available.firstOrNull { it.key == lastKey } ?: available.firstOrNull()
    }

    /** A local model's name as a picker shows it. */
    fun localModelLabel(id: String): String =
        if (id == GeminiNano.MODEL_ID) GeminiNano.LABEL else LocalLlmCatalog.byId(id)?.displayName
            ?: id.removePrefix(LocalLlmStore.CUSTOM_PREFIX).substringBeforeLast('.')

    /** One in-flight generation, as the screen renders it. */
    data class ChatRun(
        val conversationId: Long,
        val seq: Int,
        /** The user message being answered. */
        val userText: String,
        /** Raw accumulated response, think block included. */
        val partial: String = "",
        val phase: AiPhase = AiPhase.PREPARING,
        /** Model streams reasoning with no opening tag (Qwen3 style). */
        val implicitThink: Boolean = false,
        val choice: ModelChoice,
        /**
         * The tools called so far, oldest first; the newest may still be
         * [AiToolActivity.running]. Lands in the stored answer at the end.
         */
        val tools: List<AiToolActivity> = emptyList(),
        /** What the message being answered asked for: a research run draws its plan, for one. */
        val mode: AiChatMode = AiChatMode.CHAT,
        /**
         * A line that says what is happening before the model is asked, shown
         * in place of [phase]'s: Gemini Nano downloading through AICore.
         */
        val note: String = "",
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _run = MutableStateFlow<ChatRun?>(null)
    val run: StateFlow<ChatRun?> = _run

    /** Bumped after every store mutation so the screen re-reads [store]. */
    private val _storeVersion = MutableStateFlow(0L)
    val storeVersion: StateFlow<Long> = _storeVersion

    private var storeInstance: AiChatStore? = null
    private var runSeq = 0
    private var job: Job? = null

    /**
     * The conversation whose last send Data Saver held to ask first (#826),
     * so its Retry is the yes: that one retry goes over mobile data, as the
     * keyboard's AI actions do.
     */
    @Volatile
    private var meteredAsked: Long? = null

    /**
     * What Data Saver's Cloud AI policy says about sending to [choice] now
     * (#826). An on-device model costs nothing to reach and is never held.
     * One fresh reading of the network, since neither the chat screen nor the
     * Settings assistant keeps a watcher running.
     */
    fun cloudAiDecision(context: Context, settings: KeyboardSettings, choice: ModelChoice): MeteredDecision {
        if (choice.provider == AiProvider.ON_DEVICE) return MeteredDecision.ALLOWED
        val network = NetworkWatcher(context.applicationContext).apply { refresh() }.state.value
        return DataSaverStatus(active = settings.dataSaver.appliesTo(network), settings = settings.dataSaver)
            .decide(MeteredFeature.CLOUD_AI)
    }

    /** A send Data Saver held; its message is what the chat shows for it. */
    private class HeldByDataSaver(message: String) : java.io.IOException(message)

    // The one live on-device session and the inputs it was built for. A new
    // conversation, model or backend closes it and opens another; the session
    // itself survives engine eviction by replaying its transcript.
    // The session's context is the application one — chatSession() rebinds —
    // so this static hold keeps no Activity alive.
    @SuppressLint("StaticFieldLeak")
    private var session: LocalLlmEngine.ChatSession? = null
    private var sessionKey: String? = null

    /** The model on the phone is naming a chat right now; see [autoTitle]. */
    @Volatile
    private var naming = false

    /** Takes turns building [session]; never held by anything on the main thread. */
    private val sessionBuild = Any()

    @Synchronized
    fun store(context: Context): AiChatStore = storeInstance ?: AiChatStore(
        File(context.applicationContext.filesDir, AiChatStore.FILE_PATH),
    ).also { storeInstance = it }

    /** Whether a chat would be gone with the process; no, without reading the store, when nobody opened it. */
    @Synchronized
    fun hasUnsavedChats(): Boolean = storeInstance?.hasUnsaved() == true

    /**
     * Points the store at the user's "keep conversations" answer.
     *
     * Called from the screens that open the store rather than read inside it:
     * `:core:content` knows nothing about settings, and the value is a flow
     * while `store` is synchronous. The flag is only consulted when a chat is
     * saved, which happens on send — long after this has landed.
     */
    suspend fun applyPersistSetting(context: Context, keep: Boolean) {
        val target = store(context)
        if (target.persist == keep) return
        target.persist = keep
        // Switching it off has to take what is already on disk with it.
        if (!keep) withContext(Dispatchers.IO) { target.save() }
    }

    /** Public form of [touchStore], for settings screens that mutate the store. */
    fun bumpStoreVersion() {
        // "Delete all chats" takes what was kept beside them too.
        storeInstance?.let { store -> wholeTexts.keepOnly { store.get(it) != null } }
        _storeVersion.value++
    }

    private fun touchStore() {
        _storeVersion.value++
    }

    val isGenerating: Boolean get() = _run.value != null

    /** Ids of local models that are on disk right now, catalog order. */
    fun downloadedLocalModels(context: Context): List<String> {
        if (!BuildConfig.ENABLE_LOCAL_LLM) return emptyList()
        val filesDir = context.applicationContext.filesDir
        val catalog = LocalLlmCatalog.models
            .filter { LocalLlmStore.isDownloaded(filesDir, it) }
            .map { it.id }
        val custom = LocalLlmStore.customModels(filesDir)
            .map { LocalLlmStore.CUSTOM_PREFIX + it.name }
        return catalog + custom
    }

    /**
     * One answer outside any saved conversation, for a tool that keeps its
     * own short talk with the model: the To-do tool's task helper (#1388).
     * The model the chat would pick (the last one used, else the first that
     * can answer), with no tools and no memory: the caller decides what the
     * answer may change, and shows it before anything does. [turns] alternate
     * the user's and the model's, newest last; [onPartial] gets the raw text
     * so far. Blocking: call off the main thread. Throws an IOException whose
     * message the panel can show as it is.
     */
    fun completeOnce(
        context: Context,
        settings: KeyboardSettings,
        system: String,
        turns: List<AiClient.ChatTurn>,
        onPartial: (String) -> Unit,
    ): String {
        val app = context.applicationContext
        val choice = initialChoice(store(app), choices(app, settings))
            ?: throw java.io.IOException(app.getString(R.string.ime_todo_ai_no_model))
        if (cloudAiDecision(app, settings, choice) != MeteredDecision.ALLOWED) {
            throw java.io.IOException(app.getString(R.string.ime_todo_ai_data_saver))
        }
        if (choice.provider == AiProvider.ON_DEVICE) {
            val modelFile = LocalLlmStore.selectedModelFile(app.filesDir, choice.localModelId)
                ?: throw java.io.IOException(app.getString(R.string.ime_ai_chat_error_no_model))
            return LocalLlmEngine.generate(
                context = app,
                modelFile = modelFile,
                backend = settings.ai.localBackend,
                contextTokens = settings.ai.localContextTokens,
                system = system,
                // The engine takes one user string, so the talk so far is folded into it.
                user = AiClient.foldedPrompt("", turns),
                onPartial = onPartial,
            )
        }
        val chosen = settings.aiThrough(choice.rowKey) ?: settings.ai.copy(provider = choice.provider)
        return AiClient.completeWithTools(
            config = AiClient.config(chosen).copy(netSource = NetSource.AI_CHAT),
            system = system,
            turns = turns,
            maxTokens = AiClient.effectiveMaxTokens(chosen),
            tools = emptyList(),
            executor = AiToolLoop.Executor { call -> AiToolResult(call, "", error = "no tools") },
            onPhase = {},
            onPartial = onPartial,
        ).text
    }

    /**
     * Sends one user message in [conversationId] and streams the answer.
     * No-op while a generation is already running — the screen disables Send.
     */
    fun send(
        context: Context,
        settings: KeyboardSettings,
        conversationId: Long,
        choice: ModelChoice,
        text: String,
        /** Text quoted along with the message: a selection, or a field's text. */
        attachment: String = "",
        /** Pictures sent with it (#698), by the names [AiChatImages.import] gave them. */
        images: List<String> = emptyList(),
        /** Sent from an incognito field: the AI memory is neither read nor changed. */
        incognito: Boolean = false,
        /** Files sent with it (#882), as [AiChatFiles.import] read or copied them. */
        files: List<AiChatFile> = emptyList(),
        /** What to do with the message beyond answering it: research it, sum it up, compare. */
        mode: AiChatMode = AiChatMode.CHAT,
        /** The shape the answer is asked to take; Auto leaves it to the mode. */
        format: AiAnswerFormat = AiAnswerFormat.AUTO,
    ) {
        if (isGenerating) return
        val appContext = context.applicationContext
        val store = store(appContext)
        val user = text.trim()
        if (user.isEmpty() && images.isEmpty() && files.isEmpty()) return

        val now = System.currentTimeMillis()
        // A tool hands over its whole text, which can be longer than a message
        // keeps (#1880). Its beginning stands in until the run has picked what
        // goes with the question, which is too slow for the main thread. An
        // edited question brings back what was kept, and gets the whole again.
        val whole = wholeTexts.of(attachment.trim())
        val kept = whole.take(AiChatStore.MAX_TEXT).trimEnd()
        if (kept.length < whole.length) wholeTexts.keep(conversationId, kept, whole)
        val message = AiChatMessage(
            role = AiChatMessage.ROLE_USER,
            content = user,
            timestamp = now,
            attachment = kept,
            images = images.take(AiChatStore.MAX_IMAGES),
            files = files.take(AiChatStore.MAX_FILES),
            mode = if (mode == AiChatMode.CHAT) "" else mode.id,
            format = if (format == AiAnswerFormat.AUTO) "" else format.id,
        )
        val updated = store.appendMessage(conversationId, message) ?: return
        store.setLastModelKey(choice.key)
        store.save()
        touchStore()
        launchGeneration(
            appContext, settings, conversationId, choice, promptAt(updated, updated.messages.lastIndex),
            incognito = incognito,
            unpicked = message.takeIf { kept.length < whole.length },
        )
    }

    /** The whole of each text a message keeps a part of; see [WholeTexts]. */
    private val wholeTexts = WholeTexts()

    /**
     * Puts the parts of its long text that go with [message]'s question in
     * place of the beginning [send] stored, and gives the message as the model
     * is to read it, or null when it is gone meanwhile.
     */
    private fun keepPicked(context: Context, conversationId: Long, message: AiChatMessage): String? {
        val whole = wholeTexts.of(message.attachment)
        val picked = LongTexts.pick(whole, message.content, AiChatStore.MAX_TEXT, String::length)
        val store = store(context)
        val updated = store.replaceAttachment(conversationId, message.timestamp, picked) ?: return null
        wholeTexts.keep(conversationId, picked, whole)
        // Deleted between the two: its text goes with it.
        if (store.get(conversationId) == null) wholeTexts.forget(conversationId)
        store.save()
        touchStore()
        val index = updated.messages.indexOfLast { it.role == AiChatMessage.ROLE_USER && it.timestamp == message.timestamp }
        return promptAt(updated, index)
    }

    /**
     * What the model reads for the message at [index]: its text, and its
     * pictures numbered across the whole conversation, so "picture 3" means
     * the same picture to every turn and every tool.
     */
    private fun promptAt(conversation: AiChatConversation, index: Int, leftOut: Set<Int> = emptySet()): String =
        conversation.messages[index].let { if (index in leftOut) LongTexts.withoutTexts(it) else it }
            .promptText(conversation.firstImageOf(index))

    /** Clears out the pictures and files nothing refers to any more. */
    private fun pruneImages(context: Context, store: AiChatStore) {
        runCatching { AiChatImages.prune(context, store.imageNames()) }
        runCatching { AiChatFiles.prune(context, store.fileNames()) }
    }

    /**
     * Reruns the user message whose answer failed. The failed bubble makes
     * way — the message it answers is already in the transcript, so unlike
     * [send] nothing is appended before generating.
     */
    fun retry(
        context: Context,
        settings: KeyboardSettings,
        conversationId: Long,
        choice: ModelChoice,
        incognito: Boolean = false,
    ) {
        if (isGenerating) return
        val appContext = context.applicationContext
        val store = store(appContext)
        store.dropLastFailedMessage(conversationId)
        val conversation = store.get(conversationId) ?: return
        val lastUser = conversation.messages.indexOfLast { it.role == AiChatMessage.ROLE_USER }
        if (lastUser < 0) return
        store.save()
        touchStore()
        launchGeneration(
            appContext, settings, conversationId, choice, promptAt(conversation, lastUser),
            granted = meteredAsked == conversationId,
            incognito = incognito,
        )
    }

    /**
     * Writes the newest answer again. The old answer leaves the transcript
     * first, and the on-device session with it: its native cache still holds
     * the answer that is going, so the next send builds a session from the
     * transcript as it now stands.
     */
    fun regenerate(
        context: Context,
        settings: KeyboardSettings,
        conversationId: Long,
        choice: ModelChoice,
        incognito: Boolean = false,
    ) {
        if (isGenerating) return
        val appContext = context.applicationContext
        val store = store(appContext)
        val conversation = store.get(conversationId) ?: return
        val messages = conversation.messages
        val lastUser = messages.indexOfLast { it.role == AiChatMessage.ROLE_USER }
        // Nothing after the question means there is no answer to write again.
        if (lastUser < 0 || lastUser == messages.lastIndex) return
        closeSessionFor(conversationId)
        store.dropFrom(conversationId, lastUser + 1)
        store.setLastModelKey(choice.key)
        store.save()
        touchStore()
        launchGeneration(appContext, settings, conversationId, choice, promptAt(conversation, lastUser), incognito = incognito)
    }

    /**
     * Takes the user's newest message back out of the transcript, with whatever
     * answered it, and returns it for the composer: edit, then send again.
     * Null when there is nothing to take back or an answer is still forming.
     */
    fun editLast(context: Context, conversationId: Long): AiChatMessage? {
        if (isGenerating) return null
        val store = store(context.applicationContext)
        val messages = store.get(conversationId)?.messages ?: return null
        val lastUser = messages.indexOfLast { it.role == AiChatMessage.ROLE_USER }
        if (lastUser < 0) return null
        closeSessionFor(conversationId)
        store.dropFrom(conversationId, lastUser)
        store.save()
        touchStore()
        // The pictures go back to the composer with the words, so they are
        // still wanted; the grace in [AiChatImages.prune] keeps them.
        return messages[lastUser]
    }

    fun deleteConversation(context: Context, conversationId: Long) {
        val store = store(context.applicationContext)
        closeSessionFor(conversationId)
        wholeTexts.forget(conversationId)
        synchronized(memoryTails) { memoryTails.remove(conversationId) }
        store.delete(conversationId)
        store.save()
        pruneImages(context.applicationContext, store)
        touchStore()
    }

    /** Deletes several conversations at once (#882): the list's selection. */
    fun deleteConversations(context: Context, ids: Collection<Long>) {
        if (ids.isEmpty()) return
        val store = store(context.applicationContext)
        for (id in ids) {
            closeSessionFor(id)
            wholeTexts.forget(id)
            synchronized(memoryTails) { memoryTails.remove(id) }
            store.delete(id)
        }
        store.save()
        pruneImages(context.applicationContext, store)
        touchStore()
    }

    /** The user's own name for a conversation (#882); false when it is gone or [title] is blank. */
    fun renameConversation(context: Context, conversationId: Long, title: String): Boolean {
        val store = store(context.applicationContext)
        if (!store.rename(conversationId, title, byUser = true)) return false
        store.save()
        touchStore()
        return true
    }

    private fun launchGeneration(
        appContext: Context,
        settings: KeyboardSettings,
        conversationId: Long,
        choice: ModelChoice,
        user: String,
        /** The user said yes to Data Saver's question; see [meteredAsked]. */
        granted: Boolean = false,
        incognito: Boolean = false,
        /** The message being answered, when its text is longer than it keeps and is still to be picked from. */
        unpicked: AiChatMessage? = null,
    ) {
        // A private chat (begun in incognito) or a send from an incognito
        // field neither reads nor changes the AI memory.
        val privateChat = incognito || store(appContext).isEphemeral(conversationId)
        val asked = store(appContext).get(conversationId)?.messages
            ?.lastOrNull { it.role == AiChatMessage.ROLE_USER }
        val mode = asked?.chatMode ?: AiChatMode.CHAT
        // A research run and a summary of links go to the web as well as the
        // model, so they need both of Data Saver's answers.
        val links = if (mode == AiChatMode.SUMMARIZE) AiChatModes.links(asked?.content + "\n" + asked?.attachment) else emptyList()
        val usesWeb = mode == AiChatMode.RESEARCH || links.isNotEmpty()
        // One gate for every way in, the keyboard's chat and the app's (#826).
        val decision = when {
            granted -> MeteredDecision.ALLOWED
            usesWeb -> stricter(cloudAiDecision(appContext, settings, choice), webDecision(appContext, settings))
            else -> cloudAiDecision(appContext, settings, choice)
        }
        meteredAsked = null
        val seq = ++runSeq
        // The phone's model is still naming the chat: that is dropped rather
        // than waited for, and the first question stays the chat's name.
        if (naming && choice.provider == AiProvider.ON_DEVICE && !choice.isNano) LocalLlmEngine.stop()
        val implicitThink = choice.provider == AiProvider.ON_DEVICE &&
            LocalLlmCatalog.opensThinking(choice.localModelId, settings.ai.chatReasoning)
        _run.value = ChatRun(
            conversationId = conversationId,
            seq = seq,
            userText = user,
            implicitThink = implicitThink,
            choice = choice,
            mode = mode,
        )

        job = scope.launch {
            val asks = unpicked?.let { message ->
                runCatching { keepPicked(appContext, conversationId, message) }.getOrNull()
            } ?: user
            // Stopped while the text was being picked from: nothing has begun.
            if (seq != runSeq) return@launch
            val result = if (decision != MeteredDecision.ALLOWED) {
                if (decision == MeteredDecision.ASK) meteredAsked = conversationId
                Result.failure(
                    HeldByDataSaver(
                        appContext.getString(
                            if (decision == MeteredDecision.ASK) {
                                R.string.ime_ai_error_metered_ask
                            } else {
                                R.string.ime_ai_error_metered_blocked
                            },
                        ),
                    ),
                )
            } else runCatching {
                // A summary reads its links first, so every model gets the
                // pages, the ones with no tools at all included.
                val pages = if (links.isEmpty()) "" else readLinks(links, seq, choice.provider == AiProvider.ON_DEVICE)
                when {
                    mode == AiChatMode.RESEARCH -> runResearch(appContext, settings, conversationId, choice, seq)
                    choice.isNano -> runNano(appContext, settings, conversationId, joined(asks, pages), seq, privateChat)
                    choice.provider == AiProvider.ON_DEVICE ->
                        runOnDevice(appContext, settings, conversationId, choice, joined(asks, pages), seq, privateChat)
                    else -> runRemote(appContext, settings, conversationId, choice, asks, seq, privateChat, pages)
                }
            }
            finishRun(appContext, conversationId, choice, asks, seq, result)
            if (result.isSuccess && seq == runSeq) autoTitle(appContext, settings, conversationId, choice)
        }
    }

    /**
     * Names a chat from its first question and answer (#882), with the model
     * that answered, in the language the user asked in: what "Auto-rename
     * chats" does. Once only, after the first answer, and never over a name
     * the user gave. A failure leaves the first line of the question, which
     * the store titled the chat with already. Never held for Data Saver's
     * question: a title is not worth asking about, so a send it would hold is
     * simply not made.
     */
    private fun autoTitle(context: Context, settings: KeyboardSettings, conversationId: Long, choice: ModelChoice) {
        if (!settings.ai.chatAutoRename) return
        val conversation = store(context).get(conversationId) ?: return
        if (conversation.titleByUser) return
        val kept = conversation.messages.filter { !it.failed }
        if (kept.size != 2 || kept[0].role != AiChatMessage.ROLE_USER || kept[1].role != AiChatMessage.ROLE_ASSISTANT) return
        if (kept[1].content.isBlank()) return
        if (cloudAiDecision(context, settings, choice) != MeteredDecision.ALLOWED) return
        val exchange = "User:\n" + kept[0].content.take(TITLE_INPUT_CHARS) +
            "\n\nAssistant:\n" + kept[1].content.take(TITLE_INPUT_CHARS)
        scope.launch {
            val raw = runCatching {
                if (choice.isNano) {
                    // One request at a time is what AICore's quota likes.
                    if (isGenerating) return@runCatching ""
                    GeminiNano.generateBlocking(
                        context, AiPrompts.chatTitlePrompt(), listOf(GeminiNano.Turn(fromUser = true, text = exchange)),
                    )
                } else if (choice.provider == AiProvider.ON_DEVICE) {
                    // One model on the phone: a message sent meanwhile goes
                    // first, and the title is not worth making it wait.
                    if (isGenerating) return@runCatching ""
                    val modelFile = LocalLlmStore.selectedModelFile(context.filesDir, choice.localModelId)
                        ?: return@runCatching ""
                    naming = true
                    try {
                        // Asked at the end of the chat itself where the model
                        // can: a prompt of its own takes the chat's place in
                        // the model's cache, and the next message then had
                        // the whole chat to read again (#1799).
                        liveSession(conversationId)?.aside(AiPrompts.chatTitleAside(), LOCAL_TITLE_MAX_TOKENS)
                            ?: LocalLlmEngine.generate(
                                context, modelFile, settings.ai.localBackend, settings.ai.localContextTokens,
                                AiPrompts.chatTitlePrompt(), exchange, thinking = false,
                            )
                    } finally {
                        naming = false
                    }
                } else {
                    val chosen = settings.aiThrough(choice.rowKey) ?: settings.ai.copy(provider = choice.provider)
                    val config = AiClient.config(chosen).copy(netSource = NetSource.AI_CHAT, reasoning = false)
                    AiClient.completeStreaming(
                        config, AiPrompts.chatTitlePrompt(), exchange, TITLE_MAX_TOKENS,
                        onPhase = {}, onPartial = {},
                    ).text
                }
            }.getOrNull() ?: return@launch
            val title = cleanTitle(raw)
            if (title.isEmpty()) return@launch
            val store = store(context)
            // The user may have named it while the title was being written.
            if (store.get(conversationId)?.titleByUser != false) return@launch
            if (store.rename(conversationId, title, byUser = false)) {
                store.save()
                touchStore()
            }
        }
    }

    /** A model's title as a chat's name: no reasoning, no quotes, one line, no full stop. */
    internal fun cleanTitle(raw: String): String {
        val line = AiThinking.parts(raw).output.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return ""
        return line
            .removePrefix("Title:").removePrefix("title:").trim()
            .trim('"', '\'', '“', '”', '«', '»', '*', '#', '`', ' ')
            .trimEnd('.', '。', '।')
            .trim()
            .take(AiChatStore.MAX_RENAME)
    }

    /**
     * Declines a `rename_chat` question still showing (#882): the keyboard's
     * chat calls this as the keyboard closes, since a name nobody saw
     * accepted is not one to keep. Other questions are left waiting.
     */
    fun declineRenameAsk() {
        val asking = _run.value?.tools?.lastOrNull { it.awaitingApproval } ?: return
        if (asking.tool == AiTools.RENAME_CHAT && !asking.isMcp) toolGate.answer(AiToolApproval.DENY)
    }

    /**
     * Retires the current generation. The remote stream drops its socket via
     * `isActive`; an on-device one stops at its next step (both runtimes),
     * and [finishRun] mirrors what it wrote into the session so a later
     * replay matches what the model remembers. Either way the transcript
     * keeps the partial, marked stopped.
     */
    fun stop(context: Context) {
        val current = _run.value ?: return
        runSeq++
        // Gemini Nano stops by itself once its run is retired; the engine
        // here may be busy with something of the keyboard's.
        if (current.choice.provider == AiProvider.ON_DEVICE && !current.choice.isNano) LocalLlmEngine.stop()
        val store = store(context.applicationContext)
        val parts = AiThinking.parts(current.partial, current.implicitThink)
        val toolUses = AiToolActivity.settle(
            current.tools,
            context.getString(R.string.ime_ai_chat_stopped),
        )
        store.appendMessage(
            current.conversationId,
            AiChatMessage(
                role = AiChatMessage.ROLE_ASSISTANT,
                content = AiFollowUps.split(parts.output).first.trim(),
                reasoning = parts.reasoning,
                timestamp = System.currentTimeMillis(),
                provider = current.choice.provider.name,
                model = modelName(current.choice),
                stopped = true,
                toolUses = toolUses,
                noTools = saysNoTools(context, current.choice, toolUses),
            ),
        )
        store.save()
        touchStore()
        _run.value = null
    }

    /** Called when the chat screen for [conversationId] goes away for good. */
    fun closeSessionFor(conversationId: Long) {
        synchronized(this) {
            if (sessionKey?.startsWith("$conversationId|") == true) {
                session?.close()
                session = null
                sessionKey = null
            }
        }
    }

    private fun runOnDevice(
        context: Context,
        settings: KeyboardSettings,
        conversationId: Long,
        choice: ModelChoice,
        user: String,
        seq: Int,
        privateChat: Boolean,
    ): String {
        val modelFile = LocalLlmStore.selectedModelFile(context.filesDir, choice.localModelId)
            ?: throw java.io.IOException(
                context.getString(R.string.ime_ai_chat_error_no_model),
            )
        val memory = AiMemoryRecall.access(context, settings, onDevice = true, incognito = privateChat, conversationId = conversationId)
        val runner = AiToolRunner(
            context, settings, toolApprover(seq), toolHost(context, settings, conversationId, choice), memory,
        )
        val tools = runner.tools()
        // A local model has no function calling, so the sentinel protocol has
        // to be part of the session's own system prompt — the session is built
        // once and keeps it, which is why it is woven in here rather than per
        // round. The one cost: the last round is still told about tools, so a
        // model that will not stop calling them answers with nothing. The
        // round limit is what keeps that rare.
        val memoryPart = memoryTail(
            context, settings, conversationId,
            onDevice = true, privateChat = privateChat, user = user, withTools = memory != null,
            brief = OnDeviceTools.isSmall(modelFile),
        )
        // An LFM model is given its tools in the form it was trained on
        // (#1667). One offered none is told that it can do nothing here.
        val format = OnDeviceTools.format(
            modelFile, settings.ai.localContextTokens, promptChars = memoryPart.length + user.length,
        )
        // The tools come before the memory, which differs from chat to chat:
        // a new chat then starts with what the model has already read, and
        // the list of tools is the longest part of it. LFM wants them last.
        fun withTools(instructions: String) = AiPrompts.chatPrompt() + instructions + memoryPart
        val sessionSystem = when {
            tools.isEmpty() -> AiPrompts.chatPrompt() + memoryPart + AiNoTools.RULE
            format is AiMarkerToolFormat -> withTools(format.instructions(tools))
            else -> AiPrompts.chatPrompt() + memoryPart + format.instructions(tools)
        }
        // A text too long for the window goes as the passages that have to do
        // with the question (#1880). Counted before it is sent, since LiteRT-LM
        // answers a prompt past its window with an error about memory.
        val conversation = store(context).get(conversationId)
        val window = LongTexts.window(loadedFile(modelFile, settings.ai).name, settings.ai.localContextTokens, ON_DEVICE_DEFAULT_CONTEXT)
        var room = LongTexts.room(window, sessionSystem)
        var system = sessionSystem
        var sent = LongTexts.fit(conversation, user, room, wholeTexts::of)
        var chat = obtainSession(context, settings.ai, conversationId, modelFile, system, sent)
        // A model that can see (a vision GGUF with its projector) is sent the
        // newest message's pictures with it, once, on the first round; the
        // older ones it reads through the tools, like any on-device model.
        // One that turns out not to see gets the words alone.
        var picturesPending = if (LocalLlmCatalog.canSee(choice.localModelId) != false) {
            newestPictureBytes(context, conversationId)
        } else {
            emptyList()
        }
        var lastPartialAt = 0L
        // The Reasoning switch goes to the model's own template with the
        // session. An older LiteRT-LM file's template may not read it, so
        // there a Qwen-style model is asked in words as well, by the soft
        // switch it was trained on (#882). Qwen 3.5 and later, Bonsai 2 among
        // them, dropped that switch: for a GGUF the template is what works.
        val noThink = !settings.ai.chatReasoning && LocalLlmCatalog.reasons(choice.localModelId) &&
            !LlamaCpp.handles(modelFile)
        return AiToolLoop.run(
            // The round below ignores this: the session was built with its own
            // prompt above and keeps it. Passing the bare one here is what
            // stops the loop appending the protocol to it a second time.
            system = AiPrompts.chatPrompt(),
            turns = listOf(AiClient.ChatTurn(AiClient.ChatRole.USER, user)),
            tools = tools,
            native = false,
            executor = runner::run,
            maxRounds = settings.ai.toolMaxRounds,
            onPhase = { phase -> postPhase(seq, phase) },
            onPartial = { partial ->
                val now = System.currentTimeMillis()
                if (seq == runSeq && now - lastPartialAt >= AI_PARTIAL_INTERVAL_MS) {
                    lastPartialAt = now
                    postPartial(seq, partial)
                }
            },
            onToolCall = { call -> postToolStarted(seq, runner.activityFor(call)) },
            onToolResult = { result -> postToolResult(seq, result) },
            isActive = { seq == runSeq },
            format = format,
        ) { _, roundTurns, _, roundPartial ->
            // The session remembers every earlier round itself, so only the
            // newest message is sent: the user's on round one, the tool
            // results on the rounds after it.
            val last = roundTurns.last()
            val firstRound = roundTurns.size == 1
            val pictures = picturesPending
            picturesPending = emptyList()
            var answer: String? = null
            while (answer == null) {
                val words = if (firstRound) sent.text else last.text
                val text = if (noThink && last.role == AiClient.ChatRole.USER) "$words /no_think" else words
                answer = try {
                    sendOnDevice(chat, text, pictures, roundPartial)
                } catch (e: PromptTooLongException) {
                    // The window shrinks when the phone is short of memory, and
                    // the longer list of tools an LFM model gets may not fit what
                    // is left. The short one takes its place, on the first round
                    // only: a new session knows nothing of this run's calls.
                    // After that a long text gives up half its room at a time.
                    val shorter = withTools(AiMarkerToolFormat.instructions(tools))
                    when {
                        !firstRound -> throw e
                        tools.isNotEmpty() && shorter.length < system.length -> system = shorter
                        room > LEAST_ROOM -> {
                            room /= 2
                            val less = LongTexts.fit(conversation, user, room, wholeTexts::of)
                            // Nothing long in it to cut: the error is the answer.
                            if (!less.cut && less.leftOut == sent.leftOut) throw e
                            sent = less
                        }
                        else -> throw e
                    }
                    chat = obtainSession(context, settings.ai, conversationId, modelFile, system, sent)
                    null
                }
            }
            AiClient.Completion(answer)
        }.text
    }

    /**
     * The file the engine loads for [modelFile]: a model can have a build for
     * this phone's NPU beside the standard one, with a window of its own.
     */
    private fun loadedFile(modelFile: File, settings: AiSettings): File {
        val plan = NpuRouting.plan(modelFile, NpuSupport.soc)
        return plan.npu?.takeIf { settings.localBackend == LocalLlmBackend.NPU } ?: plan.standard ?: modelFile
    }

    /** One message to the model's session; the words alone when it turns out not to see [pictures]. */
    private fun sendOnDevice(
        chat: LocalLlmEngine.ChatSession,
        text: String,
        pictures: List<ByteArray>,
        onPartial: (String) -> Unit,
    ): String {
        if (pictures.isEmpty()) return chat.sendMessage(text, onPartial)
        return try {
            chat.sendMessage(text, pictures, onPartial)
        } catch (_: VisionUnsupportedException) {
            chat.sendMessage(text, onPartial)
        }
    }

    /**
     * Whether an answer with [toolUses] carries the line saying that no tool
     * ran, so nothing was done on the phone (#1667). It goes by what ran and
     * never by what the answer says: a model on the phone that has no tools
     * (Gemini Nano), or one small enough to claim it set an alarm it never
     * called for, with not one call behind the answer.
     */
    private fun saysNoTools(context: Context, choice: ModelChoice, toolUses: List<AiToolActivity>): Boolean {
        if (choice.provider != AiProvider.ON_DEVICE || toolUses.isNotEmpty()) return false
        if (choice.isNano) return true
        return LocalLlmStore.selectedModelFile(context.applicationContext.filesDir, choice.localModelId)
            ?.let { OnDeviceTools.isSmall(it) } == true
    }

    /** The newest user message's pictures as their files' bytes; one that is gone is left out. */
    private fun newestPictureBytes(context: Context, conversationId: Long): List<ByteArray> {
        val newest = store(context).get(conversationId)?.messages
            ?.lastOrNull { it.role == AiChatMessage.ROLE_USER && !it.failed } ?: return emptyList()
        return newest.images.mapNotNull { name ->
            AiChatImages.file(context, name)?.let { runCatching { it.readBytes() }.getOrNull() }
        }
    }

    /**
     * The live session for this conversation and model, replacing one built
     * for anything else. A replaced or resumed session is seeded with the
     * saved transcript so the model keeps the context, but for what [sent]
     * left out of it because it is too long for the model ([LongTexts]).
     */
    private fun obtainSession(
        context: Context,
        settings: AiSettings,
        conversationId: Long,
        modelFile: File,
        system: String,
        sent: LongTexts.Sent,
    ): LocalLlmEngine.ChatSession = synchronized(sessionBuild) {
        // The system prompt is part of the key: turning a tool on changes it,
        // and a session built before that would never hear about the tool.
        // So is the Reasoning switch, which a session keeps for its life.
        val key = "$conversationId|${modelFile.path}|${settings.localBackend}|" +
            "${settings.localContextTokens}|${settings.chatReasoning}|${system.hashCode()}" +
            // Each question brings its own passages of a long text, so the
            // ones the last question brought are not kept beside them: they are
            // in no saved message, and nothing would count them.
            if (!sent.cut && sent.leftOut.isEmpty()) "" else "|${sent.leftOut}|${sent.from}|${store(context).get(conversationId)?.messages?.size}"
        synchronized(this) {
            session?.takeIf { sessionKey == key }?.let { return it }
            session?.close()
            session = null
            sessionKey = null
        }
        // Built and seeded outside the controller's own lock: seeding waits
        // for the runtime while a generation (even a stopped one) still holds
        // it, and the chat header reads the store under that lock on the main
        // thread, which was an "input dispatching timed out" ANR.
        val fresh = LocalLlmEngine.chatSession(
            context,
            modelFile,
            settings.localBackend,
            settings.localContextTokens,
            system,
            thinking = settings.chatReasoning,
        )
        fresh.seed(transcriptOf(context, conversationId, sent))
        synchronized(this) {
            session = fresh
            sessionKey = key
        }
        fresh
    }

    /** The session open for [conversationId], or null when another chat's, or none, is. */
    private fun liveSession(conversationId: Long): LocalLlmEngine.ChatSession? = synchronized(this) {
        session?.takeIf { sessionKey?.startsWith("$conversationId|") == true }
    }

    /**
     * One answer from Gemini Nano through AICore. Stateless: each message
     * sends the conversation again, laid out as one prompt and cut to
     * AICore's token limit by [GeminiNano]. No tools, since there is no room
     * for their protocol in a window this size, but the AI memory goes with
     * it as it does with any model on the phone. The model is downloaded
     * first if AICore does not have it yet, with the progress on the run.
     */
    private fun runNano(
        context: Context,
        settings: KeyboardSettings,
        conversationId: Long,
        user: String,
        seq: Int,
        privateChat: Boolean,
    ): String {
        val conversation = store(context).get(conversationId) ?: return ""
        val kept = conversation.messages.withIndex().filter { !it.value.failed }
        val newestUser = kept.lastOrNull { it.value.role == AiChatMessage.ROLE_USER }?.index
        val memoryPart = memoryTail(
            context, settings, conversationId,
            onDevice = true, privateChat = privateChat, user = user, withTools = false,
        )
        prepareNano(context, seq)
        // Asked after the preparing, which is what learns AICore's limit.
        val room = LongTexts.room(GeminiNano.tokenLimit, AiPrompts.chatPrompt() + memoryPart)
        val sent = LongTexts.fit(conversation, user, room, wholeTexts::of)
        val turns = kept.filter { it.index >= sent.from }.map { (index, message) ->
            GeminiNano.Turn(
                fromUser = message.role == AiChatMessage.ROLE_USER,
                text = if (index == newestUser) sent.text else promptAt(conversation, index, sent.leftOut),
            )
        }
        postPhase(seq, AiPhase.WAITING)
        var lastPartialAt = 0L
        return GeminiNano.generateBlocking(
            context,
            system = AiPrompts.chatPrompt() + memoryPart + AiNoTools.RULE +
                if (settings.ai.chatFollowUps) AiFollowUps.RULE else "",
            turns = turns,
            onPartial = { partial ->
                val now = System.currentTimeMillis()
                if (seq == runSeq && now - lastPartialAt >= AI_PARTIAL_INTERVAL_MS) {
                    lastPartialAt = now
                    postPartial(seq, partial)
                }
            },
            isActive = { seq == runSeq },
        )
    }

    /** Gemini Nano on the phone before it is asked, its download's progress on the run meanwhile. */
    private fun prepareNano(context: Context, seq: Int) {
        GeminiNano.prepareBlocking(context, isActive = { seq == runSeq }) { done, total ->
            postNote(
                seq,
                if (total > 0) {
                    context.safeString(
                        R.string.ime_ai_nano_downloading_progress,
                        android.text.format.Formatter.formatShortFileSize(context, done),
                        android.text.format.Formatter.formatShortFileSize(context, total),
                    )
                } else {
                    context.getString(R.string.ime_ai_nano_downloading)
                },
            )
        }
        postNote(seq, "")
    }

    private fun postNote(seq: Int, note: String) {
        _run.update { run -> if (run == null || run.seq != seq || seq != runSeq) run else run.copy(note = note) }
    }

    /**
     * The saved conversation as replay turns: failed turns dropped, and the
     * trailing user message too — that is the message about to be *sent*, so
     * seeding it as well would put it in front of the model twice. The
     * messages [sent] left out are dropped, or go without their long texts.
     */
    private fun transcriptOf(context: Context, conversationId: Long, sent: LongTexts.Sent): List<ChatReplay.Turn> {
        val conversation = store(context).get(conversationId) ?: return emptyList()
        val messages = conversation.messages.withIndex().filter { !it.value.failed }
        val settled = if (messages.lastOrNull()?.value?.role == AiChatMessage.ROLE_USER) {
            messages.dropLast(1)
        } else {
            messages
        }
        return settled.filter { it.index >= sent.from }.map { (index, message) ->
            ChatReplay.Turn(fromUser = message.role == AiChatMessage.ROLE_USER, text = promptAt(conversation, index, sent.leftOut))
        }
    }

    @Suppress("UnusedParameter")
    private fun runRemote(
        context: Context,
        settings: KeyboardSettings,
        conversationId: Long,
        choice: ModelChoice,
        user: String,
        seq: Int,
        privateChat: Boolean,
        /** Pages a summary read, added under the newest message for this answer only. */
        pages: String = "",
    ): String {
        // The picker's row stands in for the one in use, so chatting with a
        // different model never rewrites the keyboard's own selection.
        val chosen = settings.aiThrough(choice.rowKey) ?: settings.ai.copy(provider = choice.provider)
        // One session per conversation, stable across its messages, so a
        // gateway that keys its prompt cache on a {session} header (#648)
        // sees one conversation rather than a new one for every reply.
        val config = AiClient.config(chosen).copy(
            netSource = NetSource.AI_CHAT,
            sessionId = UUID.nameUUIDFromBytes("wmkb-chat-$conversationId".toByteArray()).toString(),
            // The message box's Reasoning switch (#882); a provider with no
            // field for it is sent nothing.
            reasoning = settings.ai.chatReasoning,
        )
        val conversation = store(context).get(conversationId)
        val kept = conversation?.messages.orEmpty().withIndex().filter { !it.value.failed }
        // Pictures travel with the newest question only, and only to a
        // model that can read them (#698): one whose provider has somewhere
        // to put them and that nothing says is blind. Older ones stay marks:
        // sending every picture again with every turn would cost the user
        // for pictures the model has already answered about.
        val newestUser = kept.lastOrNull { it.value.role == AiChatMessage.ROLE_USER }?.index
        val newestImages = newestUser?.let { kept.firstOrNull { k -> k.index == it }?.value?.images }.orEmpty()
        if (newestImages.isNotEmpty()) AiVision.learn(config)
        return try {
            remoteRound(context, settings, conversationId, choice, user, seq, privateChat, pages, config, chosen, kept, newestUser, AiVision.sees(config))
        } catch (e: Exception) {
            // The service turned the picture down: its model cannot see. It
            // is remembered as blind, and the question goes again without
            // the picture, so the picture tools can look at it instead.
            if (newestImages.isEmpty() || !AiVision.sees(config) || !AiVision.refusedPicture(e) || seq != runSeq) throw e
            AiVision.markBlind(config)
            remoteRound(context, settings, conversationId, choice, user, seq, privateChat, pages, config, chosen, kept, newestUser, false)
        }
    }

    /** One try of [runRemote], with or without the newest question's pictures. */
    @Suppress("LongParameterList")
    private fun remoteRound(
        context: Context,
        settings: KeyboardSettings,
        conversationId: Long,
        choice: ModelChoice,
        user: String,
        seq: Int,
        privateChat: Boolean,
        pages: String,
        config: AiClient.Config,
        chosen: AiSettings,
        kept: List<IndexedValue<AiChatMessage>>,
        newestUser: Int?,
        sendsPictures: Boolean,
    ): String {
        val conversation = store(context).get(conversationId)
        // A text attached earlier is there as the part its own question got.
        // What this one is about beyond that goes with it.
        val more = LongTexts.more(conversation, wholeTexts::of, MORE_CHARS, String::length)
        val turns = kept.map { (index, message) ->
            AiClient.ChatTurn(
                if (message.role == AiChatMessage.ROLE_USER) {
                    AiClient.ChatRole.USER
                } else {
                    AiClient.ChatRole.ASSISTANT
                },
                if (index == newestUser) {
                    joined(promptAt(requireNotNull(conversation), index) + more, pages)
                } else {
                    promptAt(requireNotNull(conversation), index)
                },
                images = if (index == newestUser) {
                    (if (sendsPictures) pictures(context, message.images) else emptyList()) +
                        media(context, choice.provider, message.files)
                } else {
                    emptyList()
                },
            )
        }
        var lastPartialAt = 0L
        // A cloud model gets memory only once the user has allowed it.
        val memory = AiMemoryRecall.access(context, settings, onDevice = false, incognito = privateChat, conversationId = conversationId)
        val runner = AiToolRunner(
            context, settings, toolApprover(seq), toolHost(context, settings, conversationId, choice, sendsPictures), memory,
        )
        val memoryPart = memoryTail(
            context, settings, conversationId,
            onDevice = false, privateChat = privateChat, user = user, withTools = memory != null,
        )
        val completion = AiClient.completeWithTools(
            config = config,
            system = AiPrompts.chatPrompt() + memoryPart + if (settings.ai.chatFollowUps) AiFollowUps.RULE else "",
            turns = turns,
            maxTokens = AiClient.effectiveMaxTokens(chosen),
            tools = runner.tools(),
            executor = runner::run,
            maxRounds = settings.ai.toolMaxRounds,
            onPhase = { phase -> postPhase(seq, phase) },
            onPartial = { partial ->
                val now = System.currentTimeMillis()
                if (seq == runSeq && now - lastPartialAt >= AI_PARTIAL_INTERVAL_MS) {
                    lastPartialAt = now
                    postPartial(seq, partial)
                }
            },
            onToolCall = { call -> postToolStarted(seq, runner.activityFor(call)) },
            onToolResult = { result -> postToolResult(seq, result) },
            isActive = { seq == runSeq },
        )
        return completion.text
    }

    /**
     * The memories one conversation is handed, worked out on its first
     * message and kept for the rest of it, by conversation; see [memoryTail].
     */
    private val memoryTails = HashMap<Long, Pair<String, String>>()

    /**
     * What a chat's system prompt ends with about the AI memory: the facts
     * picked for it, and the rules for saving when it may save.
     *
     * Picked once per conversation, on the message that first asks, and kept:
     * an on-device session is keyed by its system prompt, so a list that
     * moved with every message would throw the session's cache away every
     * turn, and a service's prompt cache with it. A fact saved during the
     * conversation is in the conversation already. Editing the memory on its
     * settings screen drops every kept list ([forgetMemoryTails]).
     */
    private fun memoryTail(
        context: Context,
        settings: KeyboardSettings,
        conversationId: Long,
        onDevice: Boolean,
        privateChat: Boolean,
        user: String,
        withTools: Boolean,
        /** A small model: the rules for saving in two sentences. */
        brief: Boolean = false,
    ): String {
        if (!AiMemoryRecall.allowed(settings, onDevice, privateChat)) return ""
        val shape = "$onDevice|$withTools|$brief"
        synchronized(memoryTails) {
            memoryTails[conversationId]?.takeIf { it.first == shape }?.let { return it.second }
        }
        val recall = AiMemoryRecall.recall(context, settings, onDevice, privateChat, user)
        val tail = AiMemoryRecall.promptTail(recall, forChat = true, withTools = withTools, brief = brief)
        synchronized(memoryTails) { memoryTails[conversationId] = shape to tail }
        return tail
    }

    /**
     * Drops the memory lists kept for open conversations, so each one's next
     * message picks again: called when the user changed the memory on its
     * settings screen.
     */
    fun forgetMemoryTails() {
        synchronized(memoryTails) { memoryTails.clear() }
    }

    /**
     * Takes back what the `remember` call at [useIndex] of the message at
     * [messageIndex] saved: deletes a memory it added, or puts back the
     * wording of one it changed. The line under the answer then says it was
     * taken back. Nothing happens when the memory has since been deleted or
     * the store cannot be read.
     */
    fun undoMemory(context: Context, conversationId: Long, messageIndex: Int, useIndex: Int) {
        val appContext = context.applicationContext
        val store = store(appContext)
        val message = store.get(conversationId)?.messages?.getOrNull(messageIndex) ?: return
        val use = message.toolUses.getOrNull(useIndex) ?: return
        val note = use.memory?.takeIf { !it.undone } ?: return
        val memories = AiMemoryRecall.store(appContext) ?: return
        if (note.added) {
            memories.forget(note.id)
        } else {
            memories.get(note.id)?.let { memories.restore(it.copy(text = note.before, category = note.beforeCategory)) }
        }
        memories.save()
        val uses = message.toolUses.toMutableList().also { it[useIndex] = use.copy(memory = note.copy(undone = true)) }
        store.replaceMessage(conversationId, messageIndex, message.copy(toolUses = uses))
        store.save()
        touchStore()
    }

    /** [names] read back and encoded for a request; one that is gone is left out. */
    private fun pictures(context: Context, names: List<String>): List<AiClient.AiImage> = names.mapNotNull { name ->
        AiChatImages.file(context, name)?.let { ReplyShots.encode(it) }?.let { AiClient.AiImage(it.mimeType, it.base64) }
    }

    /**
     * The recordings, videos and PDFs of the newest message, for the one
     * service whose request takes any file inline (#882): Gemini. Every other
     * model reads the mark [AiChatFile.promptText] leaves in the message.
     */
    private fun media(context: Context, provider: AiProvider, files: List<AiChatFile>): List<AiClient.AiImage> {
        if (provider != AiProvider.GEMINI) return emptyList()
        return files.filter { !it.isText }.mapNotNull { file ->
            val bytes = AiChatFiles.file(context, file.stored)?.let { runCatching { it.readBytes() }.getOrNull() }
                ?: return@mapNotNull null
            AiClient.AiImage(file.mime, android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP))
        }
    }

    /** Why Deep research cannot run with [choice], as a string resource; null when it can. */
    fun researchBlock(settings: KeyboardSettings, choice: ModelChoice?): Int? = when {
        choice == null -> null
        // The steps are run here, not by the model calling tools: every one
        // is a plain prompt and a text reply, so any model that writes can
        // do it, one on the phone included ([runResearch] sizes the pages to
        // its window). Brave's Answers is out because it takes one message
        // and answers from its own searches, never from a prompt of ours.
        choice.provider == AiProvider.BRAVE -> R.string.ime_ai_research_needs_chat_model
        ToolApiKeys.searchBackend(settings) == null -> R.string.ime_ai_research_needs_search
        else -> null
    }

    /** A Deep research run that cannot start; its message is what the chat shows. */
    private class ResearchRefusedException(val messageRes: Int) : java.io.IOException()

    /** What Data Saver says about the web searches and pages a run would fetch now. */
    private fun webDecision(context: Context, settings: KeyboardSettings): MeteredDecision {
        val network = NetworkWatcher(context.applicationContext).apply { refresh() }.state.value
        return DataSaverStatus(active = settings.dataSaver.appliesTo(network), settings = settings.dataSaver)
            .decide(MeteredFeature.WEB_SEARCH)
    }

    /** The stricter of two answers: blocked over asked over allowed. */
    private fun stricter(a: MeteredDecision, b: MeteredDecision): MeteredDecision = when {
        a == MeteredDecision.BLOCKED || b == MeteredDecision.BLOCKED -> MeteredDecision.BLOCKED
        a == MeteredDecision.ASK || b == MeteredDecision.ASK -> MeteredDecision.ASK
        else -> MeteredDecision.ALLOWED
    }

    private fun joined(text: String, more: String): String = if (more.isEmpty()) text else "$text\n\n$more"

    /**
     * A summary's links read as text, each a step on the chain like a page
     * the model fetched itself; one that cannot be read is left out, and the
     * model is told so by its absence. An on-device model gets less of each.
     */
    private fun readLinks(links: List<String>, seq: Int, onDevice: Boolean): String {
        val pages = ArrayList<Pair<String, String>>()
        for (url in links) {
            if (seq != runSeq) break
            val call = AiToolCall("", AiTools.WEB_FETCH, kotlinx.serialization.json.buildJsonObject {
                put("url", kotlinx.serialization.json.JsonPrimitive(url))
            }.toString())
            postToolStarted(seq, AiToolActivity.started(call))
            val page = runCatching { WebFetchClient.fetch(url, if (onDevice) ON_DEVICE_PAGE_CHARS else WebFetchClient.MAX_CHARS) }
            postToolResult(
                seq,
                page.fold(
                    onSuccess = { AiToolResult(call, it.text, sources = listOf(com.wasimaster.wmkeyboard.core.tools.AiToolSource(it.title.trim(), url))) },
                    onFailure = { AiToolResult(call, "", error = it.message.orEmpty().ifEmpty { "Could not read the page" }) },
                ),
            )
            page.getOrNull()?.takeIf { it.text.isNotBlank() }?.let { pages += url to it.text }
        }
        return AiChatModes.pagesBlock(pages)
    }

    /**
     * Deep research ([AiResearch]) for the newest question: its plan, each
     * search and each page read go onto the run's chain of steps as they
     * happen, the plan first and ticked as it goes, and the report streams
     * in as the answer. The same model writes every step.
     */
    private fun runResearch(
        context: Context,
        settings: KeyboardSettings,
        conversationId: Long,
        choice: ModelChoice,
        seq: Int,
    ): String {
        researchBlock(settings, choice)?.let { throw ResearchRefusedException(it) }
        val conversation = store(context).get(conversationId) ?: return ""
        val kept = conversation.messages.filter { !it.failed }
        val asked = kept.lastOrNull { it.role == AiChatMessage.ROLE_USER } ?: return ""
        // The question as written, its quoted text and files with it, but
        // without the format's words: the report has its own instructions.
        val question = buildString {
            val earlier = kept.dropLast(1).takeLast(RESEARCH_CONTEXT_TURNS)
            if (earlier.isNotEmpty()) {
                append("Earlier in this chat, for context:\n")
                earlier.forEach { append(if (it.role == AiChatMessage.ROLE_USER) "User: " else "Assistant: ").append(it.content.take(RESEARCH_CONTEXT_CHARS)).append('\n') }
                append("\nThe question to research:\n")
            }
            append(asked.copy(mode = "", format = "").promptText())
        }
        var lastPartialAt = 0L
        val onDevice = choice.provider == AiProvider.ON_DEVICE
        val model = if (onDevice) onDeviceResearchModel(context, settings, choice, seq) else AiResearch.Model { system, user, stream, onPartial ->
            val chosen = settings.aiThrough(choice.rowKey) ?: settings.ai.copy(provider = choice.provider)
            val config = AiClient.config(chosen).copy(
                netSource = NetSource.AI_CHAT,
                sessionId = UUID.nameUUIDFromBytes("wmkb-chat-$conversationId".toByteArray()).toString(),
                reasoning = settings.ai.chatReasoning,
            )
            AiClient.completeStreaming(
                // The plan and the look-again are quick judgements; only the
                // report is worth the model's reasoning.
                if (stream) config else config.copy(reasoning = false),
                if (stream && settings.ai.chatFollowUps) system + AiFollowUps.RULE else system,
                user,
                AiClient.effectiveMaxTokens(chosen),
                onPhase = { phase -> if (stream) postPhase(seq, phase) },
                onPartial = onPartial,
                isActive = { seq == runSeq },
            ).text
        }
        val network = NetworkWatcher(context.applicationContext).apply { refresh() }.state.value
        val limits = AiResearch.limits(
            settings.ai.research.depth,
            dataSaver = settings.dataSaver.appliesTo(network),
            contextTokens = when {
                choice.isNano -> GeminiNano.tokenLimit
                onDevice -> settings.ai.localContextTokens.takeIf { it > 0 } ?: ON_DEVICE_DEFAULT_CONTEXT
                else -> 0
            },
        )
        val approver = if (settings.ai.research.reviewPlan) toolApprover(seq) else null
        val listener = object : AiResearch.Listener {
            override fun started(step: AiToolActivity) = postToolStarted(seq, step)
            override fun finished(step: AiToolActivity) = postToolShown(seq, step)
            override fun planChanged(step: AiToolActivity) = postPlan(seq, step)
            override fun approve(step: AiToolActivity): Boolean =
                approver == null || approver.approve(step).let { it == AiToolApproval.ONCE || it == AiToolApproval.ALWAYS }
            override fun partial(text: String) {
                val now = System.currentTimeMillis()
                if (seq == runSeq && now - lastPartialAt >= AI_PARTIAL_INTERVAL_MS) {
                    lastPartialAt = now
                    postPartial(seq, text)
                }
            }
        }
        val format = AiChatModes.effectiveFormat(AiChatMode.RESEARCH, asked.answerFormat)
        return AiResearch(limits, model, AiResearchWeb(settings), listener) { seq == runSeq }
            .run(question, format, AiCalendarArgs.today())
    }

    /**
     * Deep research's model when it is the one on the phone: each step a
     * stateless [LocalLlmEngine.generate], so the chat's own session (and its
     * system prompt with the tool protocol) is left as it was. No follow-up
     * questions under the report: their rule costs words a small window
     * needs for the sources.
     */
    private fun onDeviceResearchModel(
        context: Context,
        settings: KeyboardSettings,
        choice: ModelChoice,
        seq: Int,
    ): AiResearch.Model {
        if (choice.isNano) {
            prepareNano(context, seq)
            return AiResearch.Model { system, user, stream, onPartial ->
                if (stream) postPhase(seq, AiPhase.WAITING)
                GeminiNano.generateBlocking(
                    context, system, listOf(GeminiNano.Turn(fromUser = true, text = user)),
                    onPartial = if (stream) onPartial else null,
                    isActive = { seq == runSeq },
                )
            }
        }
        val modelFile = LocalLlmStore.selectedModelFile(context.filesDir, choice.localModelId)
            ?: throw java.io.IOException(context.getString(R.string.ime_ai_chat_error_no_model))
        return AiResearch.Model { system, user, stream, onPartial ->
            if (stream) postPhase(seq, AiPhase.WAITING)
            LocalLlmEngine.generate(
                context = context,
                modelFile = modelFile,
                backend = settings.ai.localBackend,
                contextTokens = settings.ai.localContextTokens,
                system = system,
                user = user,
                onPartial = if (stream) onPartial else null,
                // Only the report is worth reasoning over, as with a cloud model.
                thinking = stream && settings.ai.chatReasoning,
            )
        }
    }

    /** The research plan, always the run's first step, with an item ticked or added. */
    private fun postPlan(seq: Int, plan: AiToolActivity) {
        _run.update { run ->
            if (run == null || run.seq != seq || seq != runSeq || run.tools.isEmpty()) run
            else run.copy(tools = listOf(plan) + run.tools.drop(1))
        }
    }


    private fun postPhase(seq: Int, phase: AiPhase) {
        if (seq != runSeq) return
        _run.value = _run.value?.takeIf { it.seq == seq }?.copy(phase = phase)
    }

    private fun postPartial(seq: Int, partial: String) {
        _run.value = _run.value?.takeIf { it.seq == seq && seq == runSeq }?.copy(partial = partial)
    }

    /** A tool call has begun: the chat says what it is doing until it ends. */
    private fun postToolStarted(seq: Int, started: AiToolActivity) {
        _run.update { run ->
            if (run == null || run.seq != seq || seq != runSeq) run
            else run.copy(tools = run.tools + started)
        }
    }

    /** The running call's line changed: it is asking to be allowed, or is done asking. */
    private fun postToolShown(seq: Int, shown: AiToolActivity) {
        _run.update { run ->
            if (run == null || run.seq != seq || seq != runSeq) run
            else run.copy(tools = AiToolActivity.replaceRunning(run.tools, shown))
        }
    }

    /**
     * Where a chat's MCP call waits while the chat asks the user to allow it
     * (#573). One for both chats, the keyboard's and the app's, since they
     * share this controller and its one run.
     */
    private val toolGate = AiToolApprovalGate()

    private fun toolApprover(seq: Int): AiToolApprover = toolGate.approver(
        isActive = { seq == runSeq },
        show = { ask -> postToolShown(seq, ask) },
        shown = { done -> postToolShown(seq, done) },
    )

    /**
     * What the keyboard module lends the chat's tools (#698), with the
     * conversation's pictures. A remote provider that takes pictures sees
     * them; an on-device chat reads them through the tools, though a vision
     * GGUF model is also sent the newest message's own ([runOnDevice]).
     */
    private fun toolHost(
        context: Context,
        settings: KeyboardSettings,
        conversationId: Long,
        choice: ModelChoice,
        /** The model in use is sent the pictures itself; false for one on the phone, which reads them through tools. */
        seesImages: Boolean = false,
    ): KeyboardAiToolHost = KeyboardAiToolHost(
        context,
        hints = settings.enabledLanguages.map { it.id },
        kdeConnect = settings.kdeConnect,
        homePrefs = settings.homeAssistant,
        homes = settings.homes(),
        images = store(context).get(conversationId)?.images.orEmpty(),
        seesImages = seesImages,
        // The model picked to look at pictures for one that cannot; none
        // when it is the model in use, which looks for itself.
        describer = PictureDescriber.chosen(context, settings)?.takeIf { it.key != choice.key }?.let { describer ->
            { jpeg: ByteArray, question: String ->
                PictureDescriber.look(
                    context, settings, describer, jpeg,
                    AiPictureText.DESCRIBE_SYSTEM, AiPictureText.describeRequest(question),
                )
            }
        },
        describerName = PictureDescriber.chosen(context, settings)?.let { PictureDescriber.label(context, it) }.orEmpty(),
        scanner = settings.scanner,
        ocrReaders = if (settings.scanner.ocrEngine == OcrEngine.ONLINE) OnlineOcr.rows(settings) else emptyList(),
        semantic = settings.semanticSearch,
        // The user accepted it on the card, so it counts as their name. Only
        // with Auto-rename chats on, which the tool belongs to (#882).
        renamer = { title: String ->
            val store = store(context)
            if (store.rename(conversationId, title, byUser = true)) {
                store.save()
                touchStore()
                store.get(conversationId)?.title
            } else {
                null
            }
        }.takeIf { settings.ai.chatAutoRename },
    )

    /**
     * The user's answer to the call asking now. False when none is, which
     * the keyboard uses to tell its own panel's question from the chat's.
     */
    fun answerTool(choice: AiToolApproval): Boolean = toolGate.answer(choice)

    private fun postToolResult(seq: Int, result: AiToolResult) {
        _run.update { run ->
            if (run == null || run.seq != seq || seq != runSeq) run
            else run.copy(tools = AiToolActivity.record(run.tools, result))
        }
    }

    /**
     * Lands the finished (or failed) generation in the store — unless the run
     * was retired by Stop, in which case only the on-device session's replay
     * mirror still wants the full answer.
     */
    private fun finishRun(
        context: Context,
        conversationId: Long,
        choice: ModelChoice,
        user: String,
        seq: Int,
        result: Result<String>,
    ) {
        val raw = result.getOrNull()
        if (seq != runSeq) {
            // Retired by Stop (or a newer send). Keep the session's mirror
            // faithful to what the KV cache holds of the answer.
            if (raw != null && choice.provider == AiProvider.ON_DEVICE && !choice.isNano) {
                synchronized(this) { session }
                    ?.takeIf { sessionKey?.startsWith("$conversationId|") == true }
                    ?.recordStoppedTurn(user, raw)
            }
            return
        }
        val store = store(context)
        // Kept with the answer — or with the failure, since a run that died
        // after searching still searched.
        val toolUses = AiToolActivity.settle(
            _run.value?.takeIf { it.seq == seq }?.tools.orEmpty(),
            context.getString(R.string.ime_ai_chat_error_generic),
        )
        val message = if (raw != null) {
            // Every round's reasoning, kept apart for the folded step (#882).
            // A finished answer with no marks at all did not reason this
            // time, whatever the model's name says, so implicit is off here.
            val parts = AiThinking.parts(raw)
            // The suggested questions come out of the answer, to sit under it.
            val (said, followUps) = AiFollowUps.split(parts.output)
            val answer = said.trim().ifBlank { if (parts.reasoning.isEmpty()) raw.trim() else "" }
            AiChatMessage(
                role = AiChatMessage.ROLE_ASSISTANT,
                content = answer,
                reasoning = parts.reasoning,
                followUps = followUps,
                // Reasoning and no answer: cut off at the ceiling while it
                // thought. A failed turn, so it offers Retry rather than
                // standing there blank under its Reasoning step.
                error = if (answer.isEmpty()) context.getString(R.string.ime_ai_chat_error_only_reasoning) else "",
                timestamp = System.currentTimeMillis(),
                provider = choice.provider.name,
                model = modelName(choice),
                toolUses = toolUses,
                noTools = saysNoTools(context, choice, toolUses),
            )
        } else {
            val failure = result.exceptionOrNull()
            AiChatMessage(
                role = AiChatMessage.ROLE_ASSISTANT,
                content = "",
                timestamp = System.currentTimeMillis(),
                provider = choice.provider.name,
                model = modelName(choice),
                error = errorText(context, failure),
                toolUses = toolUses,
            )
        }
        store.appendMessage(conversationId, message)
        store.save()
        touchStore()
        if (_run.value?.seq == seq) _run.value = null
    }

    private fun errorText(context: Context, t: Throwable?): String {
        val message = t?.message
        return when {
            t is ToolHttpException -> ToolHttp.friendlyMessage(context, t)
            t is ResearchRefusedException -> context.getString(t.messageRes)
            t is AiResearch.DeclinedException -> context.getString(R.string.ime_ai_research_declined)
            t is AiResearch.NothingFoundException -> context.getString(R.string.ime_ai_research_nothing_found) +
                t.lastError.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
            !message.isNullOrBlank() -> message
            else -> context.getString(R.string.ime_ai_chat_error_generic)
        }
    }

    private fun modelName(choice: ModelChoice): String =
        if (choice.provider == AiProvider.ON_DEVICE) choice.localModelId else ""

    /**
     * Whether the message box's Reasoning switch does anything for [choice]
     * (#882): a cloud model whose request has a field for it, or an
     * on-device model that reasons.
     * Where it does nothing the switch is not shown.
     */
    fun reasoningSwitch(settings: KeyboardSettings, choice: ModelChoice?): Boolean = when {
        choice == null -> false
        choice.provider == AiProvider.ON_DEVICE -> LocalLlmCatalog.reasons(choice.localModelId)
        else -> {
            val chosen = settings.aiThrough(choice.rowKey) ?: settings.ai.copy(provider = choice.provider)
            AiClient.controlsReasoning(chosen)
        }
    }

    private const val AI_PARTIAL_INTERVAL_MS = 120L

    /** Characters of each linked page a summary hands an on-device model, whose context is small. */
    private const val ON_DEVICE_PAGE_CHARS = 2_500

    /** The window a phone model gets when the user left it to the model; llama.cpp's own default. */
    private const val ON_DEVICE_DEFAULT_CONTEXT = 4_096

    /** Tokens of room below which a message that still does not fit is given up on. */
    private const val LEAST_ROOM = 256

    /** The most a later question to a cloud model brings along from a long text attached earlier. */
    private const val MORE_CHARS = 8_000

    /** The most of a tool's text the chat takes in with a question, to pick from. */
    const val MAX_ATTACHED = 200_000

    /** Earlier messages a research question carries for context, and how much of each. */
    private const val RESEARCH_CONTEXT_TURNS = 4
    private const val RESEARCH_CONTEXT_CHARS = 600

    /** How much of the first question and answer a title is written from. */
    private const val TITLE_INPUT_CHARS = 1500

    /** A title is a few words; this is room for those and a reasoning model's preamble. */
    private const val TITLE_MAX_TOKENS = 256

    /** The same from a model on the phone that is told not to reason: the words alone. */
    private const val LOCAL_TITLE_MAX_TOKENS = 48
}
