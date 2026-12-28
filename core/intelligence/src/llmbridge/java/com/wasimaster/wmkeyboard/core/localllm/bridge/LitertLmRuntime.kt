package com.wasimaster.wmkeyboard.core.localllm.bridge

import android.content.Context
import android.os.SystemClock
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.SamplerConfig
import com.wasimaster.wmkeyboard.core.localllm.AcceleratorVerdicts
import com.wasimaster.wmkeyboard.core.localllm.ChatReplay
import com.wasimaster.wmkeyboard.core.localllm.LlmRuntime
import com.wasimaster.wmkeyboard.core.localllm.LocalLlmSampling
import com.wasimaster.wmkeyboard.core.localllm.LocalLlmStore
import com.wasimaster.wmkeyboard.core.localllm.ModelMemory
import com.wasimaster.wmkeyboard.core.localllm.NeuronMismatch
import com.wasimaster.wmkeyboard.core.localllm.NpuRouting
import com.wasimaster.wmkeyboard.core.localllm.NpuRuntime
import com.wasimaster.wmkeyboard.core.localllm.NpuSupport
import com.wasimaster.wmkeyboard.core.localllm.TokenEstimate
import com.wasimaster.wmkeyboard.core.localllm.VisionUnsupportedException
import com.wasimaster.wmkeyboard.core.settings.LocalLlmBackend
import com.wasimaster.wmkeyboard.intelligence.R
import java.io.File
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock

/**
 * The one class that touches the LiteRT-LM SDK, reached only by reflection
 * from `LocalLlmEngine` — see [LlmRuntime] for why, and the keep rule in
 * `app/proguard-rules.pro` for how it survives R8. Compiled into
 * `:core:intelligence` for sideload builds and into the on-demand
 * `:feature:llm` module for Play builds; this source file is shared by both.
 *
 * Engine initialization takes seconds and pins the model weights in memory,
 * so one engine is cached across requests and only rebuilt when the model
 * file or backend changes.
 *
 * Compute = NPU (#804) is an accelerator choice on the same path, not a second
 * one: when the selected model has an ahead-of-time build for this phone's
 * chip on disk, the engine is built on `Backend.NPU`; when it has none, or the
 * NPU fails, the standard file runs exactly as Compute = GPU would, falling to
 * the CPU in turn. The facade caches the single instance of this
 * class, so instance state here has the same lifetime the old singleton had.
 *
 * An answer can be cut short ([stop]): `Conversation.cancelProcess` ends the
 * native decode, and the caller gets the text so far (#1219).
 */
class LitertLmRuntime : LlmRuntime {

    private val lock = ReentrantLock()

    /**
     * Counts [stop]s. Every request notes the count when it comes in, and one
     * that finds it moved has been stopped: before it reached the lock (it
     * then runs nothing at all) or while it was answering. Without this a
     * request queued behind the one Stop cut short ran to its end anyway,
     * with nobody left waiting for it.
     */
    private val stops = AtomicInteger()

    /**
     * A [release] came while a request held the engine. It used to be
     * dropped: the keyboard asks once (on hiding for good, on trim-memory,
     * when its service ends, or from Resources' Unload), so a model that was
     * answering at that moment stayed loaded with nothing left to free it
     * (#1219). The request that holds the engine frees it as it finishes.
     */
    @Volatile
    private var releaseWanted = false

    /**
     * Frees an engine nothing has used for [IDLE_RELEASE_MS] (#1419), as
     * llama.cpp's runtime does. The keyboard frees the model two minutes
     * after it hides, but while it stays up (the strip's AI suggestions and
     * voice tidy load the model as you type) and in the settings app's chat,
     * nothing else did: the weights stayed in memory until trim-memory or
     * Resources' Unload.
     */
    private val idleTimer = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "litertlm-idle").apply { isDaemon = true }
    }

    /** The pending idle release; guarded by [lock]. */
    private var idleRelease: ScheduledFuture<*>? = null

    /** When the last request let go of the engine, in uptime ms. */
    @Volatile
    private var lastRunEnd = 0L

    /** The conversation answering right now, for [stop]; guarded by [runningLock]. */
    private var running: Conversation? = null
    private val runningLock = Any()
    private var engine: Engine? = null
    private var loadedKey: EngineKey? = null

    /**
     * Bumped every time the cached engine is torn down. A [Chat] remembers
     * the epoch its conversation was built under and rebuilds — replaying its
     * transcript — when the number has moved on, which is how a chat survives
     * the IME's trim-memory release of the shared engine.
     */
    private var engineEpoch = 0

    /**
     * Conversations that are done but not yet closed. Closed lazily right
     * before the next conversation is created (or on [release]) instead of
     * immediately after their generation finishes — closing the native
     * conversation the instant the completion callback returns raced the
     * runtime's own finalization and crashed the IME process.
     */
    private val retiredConversations = ArrayList<Conversation>()

    /**
     * Conversations a live [Chat] still holds. Closed on [releaseLocked] —
     * before the engine, in dependency order — after which the epoch tells
     * their session to rebuild.
     */
    private val sessionConversations = ArrayList<Conversation>()

    /**
     * [verdictKey]s of models that failed on the GPU — go straight to CPU. Kept
     * on disk as well: the IME process is restarted all day, and a list that
     * died with it sent every new process back to the GPU to fail the same
     * way, stranding another few GB each time (CPH2481, Mali-G57: 2.2 GB of GL
     * memory held by an idle keyboard after one failure).
     */
    private val gpuVerdicts = AcceleratorVerdicts(GPU_FAILED_FILE, GPU_ATTEMPT_FILE)

    /**
     * The same for NPU builds that did not start on this phone's NPU (#804):
     * they go straight to the standard file on the GPU or CPU.
     */
    private val npuVerdicts = AcceleratorVerdicts(NPU_FAILED_FILE, NPU_ATTEMPT_FILE)

    /**
     * Models whose CPU engine the last process did not live through, up to
     * its first answer (#1752). Android kills a keyboard that a model leaves
     * without memory before any catch runs, so the user only saw it vanish,
     * again on every try. The next try says why instead, once.
     */
    private val loadCrashes = AcceleratorVerdicts(CPU_CRASH_FILE, CPU_CRASH_ATTEMPT_FILE)

    /** The [verdictKey] of the loaded engine's file, for blaming its accelerator. */
    private var loadedVerdictKey: String? = null

    /**
     * Process graphics memory in KB before the first GPU engine was built, or
     * -1 before that. The yardstick for [strandedGpuMemoryKb].
     */
    @Volatile
    private var gpuBaselineKb = -1L

    /** A GPU engine has been torn down, or failed to build, in this process. */
    @Volatile
    private var gpuReleased = false

    /** A GPU engine is the loaded one right now. */
    @Volatile
    private var gpuLoaded = false

    /**
     * Model paths that could not take a picture (#234): no vision encoder in
     * the file, or one this device could not start. Remembered so the next
     * screenshot goes straight to the caller's fallback instead of paying a
     * seconds-long engine rebuild to fail the same way again.
     */
    private val visionUnsupported = mutableSetOf<String>()

    /**
     * Model paths that have already answered with a picture attached. Until a
     * model is in here, a failure during an image run is read as "cannot see"
     * rather than as running out of memory — a text-only file can accept the
     * vision backend at init and only trip over the picture itself.
     */
    private val visionProven = mutableSetOf<String>()

    override fun generate(
        context: Context,
        modelFile: File,
        backend: LocalLlmBackend,
        contextTokens: Int,
        system: String,
        user: String,
        onPartial: ((String) -> Unit)?,
        thinking: Boolean,
    ): String {
        val ticket = stops.get()
        lock.lock()
        try {
            // Stopped while it waited for the one before it.
            if (stops.get() != ticket) return ""
            val activeEngine = obtainEngineOrThrow(context, modelFile, backend, contextTokens)
            try {
                val conversation = newConversation(activeEngine, system, thinking)
                // Done after this call; close it on the next drain.
                retiredConversations.add(conversation)
                return runMessage(conversation, user, onPartial, ticket).also { confirmAccelerator() }
            } catch (e: Throwable) {
                throw generationFailure(context, modelFile, e)
            }
        } finally {
            finishRun()
        }
    }

    /**
     * Ends a request: frees the engine if a [release] came meanwhile, else
     * arms the idle release, then lets go of the lock.
     */
    private fun finishRun() {
        try {
            if (releaseWanted) releaseLocked() else scheduleIdleRelease()
        } finally {
            lock.unlock()
        }
    }

    /** Lock held. */
    private fun scheduleIdleRelease() {
        if (engine == null) return
        lastRunEnd = SystemClock.uptimeMillis()
        idleRelease?.cancel(false)
        idleRelease = idleTimer.schedule({ releaseIfIdle() }, IDLE_RELEASE_MS, TimeUnit.MILLISECONDS)
    }

    /**
     * The idle release. A request holding the engine right now skips it:
     * that request arms a new one as it ends.
     */
    private fun releaseIfIdle() {
        if (!lock.tryLock()) return
        try {
            if (engine != null && SystemClock.uptimeMillis() - lastRunEnd >= IDLE_RELEASE_MS) releaseLocked()
        } finally {
            lock.unlock()
        }
    }

    override fun generateWithImages(
        context: Context,
        modelFile: File,
        backend: LocalLlmBackend,
        contextTokens: Int,
        system: String,
        user: String,
        images: List<ByteArray>,
        onPartial: ((String) -> Unit)?,
        thinking: Boolean,
    ): String {
        if (images.isEmpty()) {
            return generate(context, modelFile, backend, contextTokens, system, user, onPartial, thinking)
        }
        val ticket = stops.get()
        lock.lock()
        try {
            if (stops.get() != ticket) return ""
            if (modelFile.path in visionUnsupported) throw noVision(context)
            val activeEngine = try {
                obtainEngine(context, modelFile, backend, contextTokens, vision = true)
            } catch (e: ModelMemory.RefusedException) {
                // No room, or it died loading last time: no verdict on its vision.
                releaseLocked()
                throw e
            } catch (e: Throwable) {
                releaseLocked()
                visionUnsupported += modelFile.path
                throw noVision(context, e)
            }
            try {
                val conversation = newConversation(activeEngine, system, thinking)
                retiredConversations.add(conversation)
                // Text first, then the pictures: the order the runtime's own
                // multimodal examples use, and the one Gemma's template expects.
                val contents = Contents.of(
                    listOf<Content>(Content.Text(user)) +
                        images.take(MAX_IMAGES).map { Content.ImageBytes(it) },
                )
                val answer = runContents(conversation, contents, onPartial, ticket)
                visionProven += modelFile.path
                confirmAccelerator()
                return answer
            } catch (e: Throwable) {
                if (modelFile.path !in visionProven) {
                    releaseLocked()
                    visionUnsupported += modelFile.path
                    throw noVision(context, e)
                }
                throw generationFailure(context, modelFile, e)
            }
        } finally {
            finishRun()
        }
    }

    private fun noVision(context: Context, cause: Throwable? = null) =
        VisionUnsupportedException(context.getString(R.string.core_intel_llm_engine_error_vision), cause)

    override fun chatSession(
        context: Context,
        modelFile: File,
        backend: LocalLlmBackend,
        contextTokens: Int,
        system: String,
        thinking: Boolean,
    ): LlmRuntime.Chat =
        // The session outlives any screen (a static controller holds it), so
        // never let it hold the caller's Activity.
        Chat(context.applicationContext, modelFile, backend, contextTokens, system, thinking)

    /**
     * One live chat. All methods that touch the native runtime take the same
     * global lock as [generate], so a chat turn and a keyboard AI action
     * queue behind each other rather than racing. Blocking — call
     * [sendMessage] on an IO dispatcher only.
     */
    private inner class Chat(
        private val context: Context,
        private val modelFile: File,
        private val backend: LocalLlmBackend,
        private val contextTokens: Int,
        private val system: String,
        private val thinking: Boolean,
    ) : LlmRuntime.Chat {

        private var conversation: Conversation? = null
        private var conversationEpoch = -1
        private val history = ArrayList<ChatReplay.Turn>()

        // Volatile: close() can set it without the lock when a generation is
        // holding it.
        @Volatile
        private var closed = false

        /**
         * Sends one user message and blocks until the full answer is ready,
         * forwarding accumulated text to [onPartial] as it streams (from the
         * native callback thread). When the shared engine was torn down since
         * the last turn — the IME trims memory whenever the keyboard hides —
         * the conversation is rebuilt and the transcript replayed first.
         *
         * Throws [IOException] with a user-presentable message on failure;
         * the session itself stays usable and rebuilds on the next call.
         */
        override fun sendMessage(user: String, onPartial: ((String) -> Unit)?): String {
            val ticket = stops.get()
            lock.lock()
            try {
                check(!closed) { "Session is closed" }
                if (stops.get() != ticket) return ""
                val activeEngine =
                    obtainEngineOrThrow(context, modelFile, backend, contextTokens)
                try {
                    var message = user
                    var active = conversation
                    if (active == null || conversationEpoch != engineEpoch) {
                        active = newConversation(activeEngine, system, thinking)
                        sessionConversations.add(active)
                        conversation = active
                        conversationEpoch = engineEpoch
                        message = ChatReplay.replayMessage(history, user, replayRoom())
                    }
                    val raw = runMessage(active, message, onPartial, ticket)
                    confirmAccelerator()
                    if (stops.get() != ticket) {
                        // Cut short mid-answer: the next message starts a new
                        // conversation from the transcript rather than going
                        // on from a cache that stops in the middle of a turn.
                        sessionConversations.remove(active)
                        retiredConversations.add(active)
                        conversation = null
                    }
                    history.add(ChatReplay.Turn(fromUser = true, text = user))
                    history.add(ChatReplay.Turn(fromUser = false, text = stripThink(raw)))
                    return raw
                } catch (e: Throwable) {
                    // releaseLocked inside closed this conversation with the
                    // engine; the epoch check rebuilds it on the next call.
                    conversation = null
                    throw generationFailure(context, modelFile, e)
                }
            } finally {
                finishRun()
            }
        }

        /** What the Context size leaves for the transcript and the message; 0 when the model chose its own. */
        private fun replayRoom(): Int =
            if (contextTokens <= 0) 0 else contextTokens - (contextTokens / 4).coerceAtMost(ANSWER_ROOM) - TokenEstimate.of(system)

        /**
         * Pre-fills the replay mirror for a conversation resumed from disk,
         * so the first message replays the saved transcript. Only effective
         * before the first [sendMessage]; a live conversation already holds
         * its own context.
         */
        override fun seed(transcript: List<ChatReplay.Turn>) {
            lock.lock()
            try {
                if (conversation == null && history.isEmpty()) history.addAll(transcript)
            } finally {
                lock.unlock()
            }
        }

        /**
         * Records an answer the caller cut short with Stop. [sendMessage] has
         * already recorded what the model wrote before the stop, so this only
         * corrects the record when the caller's text differs; it used to add
         * the turn a second time.
         */
        override fun recordStoppedTurn(user: String, fullAnswer: String) {
            lock.lock()
            try {
                if (closed) return
                val answer = ChatReplay.Turn(fromUser = false, text = stripThink(fullAnswer))
                val last = history.lastOrNull()
                val before = history.getOrNull(history.size - 2)
                if (last != null && !last.fromUser && before?.fromUser == true && before.text == user) {
                    history[history.size - 1] = answer
                } else {
                    history.add(ChatReplay.Turn(fromUser = true, text = user))
                    history.add(answer)
                }
            } finally {
                lock.unlock()
            }
        }

        /**
         * Retires the session. Non-blocking best effort: when a generation
         * holds the lock the conversation is left for the next drain or
         * [release] to close — never closed immediately, see
         * [retiredConversations].
         */
        override fun close() {
            if (!lock.tryLock()) {
                closed = true
                return
            }
            try {
                closed = true
                conversation?.let {
                    sessionConversations.remove(it)
                    retiredConversations.add(it)
                }
                conversation = null
            } finally {
                lock.unlock()
            }
        }

        /**
         * The transcript without reasoning, for the replay mirror. Keeps to
         * the last close tag so both explicit `<think>…</think>` blocks and
         * the close-tag-only shape reasoning templates emit strip the same
         * way. Local copy: this module sits below the one that owns
         * AiThinking.
         */
        private fun stripThink(raw: String): String {
            val close = raw.lastIndexOf("</think>")
            return if (close >= 0) raw.substring(close + "</think>".length).trim()
            else raw.trim()
        }
    }

    /** [obtainEngine] with the load failure mapped for the caller. Lock held. */
    private fun obtainEngineOrThrow(
        context: Context,
        modelFile: File,
        backend: LocalLlmBackend,
        contextTokens: Int,
    ): Engine = try {
        obtainEngine(context, modelFile, backend, contextTokens)
    } catch (e: NpuBuildOnlyException) {
        // Already says what to do; "the file is damaged" would be wrong.
        releaseLocked()
        throw e
    } catch (e: ModelMemory.RefusedException) {
        // The same: the memory check's message, or the one after a crash.
        releaseLocked()
        throw e
    } catch (e: Throwable) {
        releaseLocked()
        throw IOException(context.getString(R.string.core_intel_llm_engine_error_load), e)
    }

    /**
     * Only an NPU build of the model is on disk, and the NPU is not what will
     * run it: Compute is CPU or GPU, the NPU runtime is not ready, or the NPU
     * already failed on it. The standard file is the way out, so the message
     * names it.
     */
    private class NpuBuildOnlyException(message: String) : IOException(message)

    /** Drains the retired conversations, then opens a new one. Lock held. */
    private fun newConversation(activeEngine: Engine, system: String, thinking: Boolean): Conversation {
        drainRetired()
        val config = ConversationConfig(
            systemInstruction = Contents.of(system),
            // The On-device AI row's own values, else 0.95 and 0.7 (Telegram 13475).
            samplerConfig = SamplerConfig(topK = 40, topP = LocalLlmSampling.topP, temperature = LocalLlmSampling.temperature),
            // The variable a reasoning model's template reads to skip the
            // reasoning; left to the template's own default otherwise.
            extraContext = if (thinking) emptyMap() else mapOf("enable_thinking" to false),
        )
        return activeEngine.createConversation(config)
    }

    /**
     * Cuts the running answer short: the native decode ends at its next step
     * and the caller gets the text so far, as on llama.cpp. A request still
     * waiting for the lock runs nothing ([stops]). The ending is the
     * caller's choice, never a failure, so no accelerator is blamed for it.
     */
    override fun stop() {
        stops.incrementAndGet()
        synchronized(runningLock) {
            runCatching { running?.cancelProcess() }
        }
    }

    /**
     * Sends one message on [conversation] and blocks for the full answer, or
     * for the part written before a [stop] after [ticket].
     * Streaming goes via the raw MessageCallback overload, NOT the Flow one:
     * litertlm 0.14.0's Flow bridge was compiled against a newer
     * kotlinx-coroutines and its internal SendChannel.close call throws
     * NoSuchMethodError on this project's coroutines — on litertlm's own
     * callback thread, where nothing can catch it, killing the IME the
     * moment a response finished.
     */
    private fun runMessage(
        conversation: Conversation,
        text: String,
        onPartial: ((String) -> Unit)?,
        ticket: Int,
    ): String = whileRunning(conversation, ticket) { stopped ->
        if (onPartial == null) {
            blocking(stopped) { textOf(conversation.sendMessage(text)) }
        } else {
            streamed(onPartial, stopped) { callback -> conversation.sendMessageAsync(text, callback) }
        }
    }

    /** [runMessage] for a multimodal turn; the same callback route, never the Flow one. */
    private fun runContents(
        conversation: Conversation,
        contents: Contents,
        onPartial: ((String) -> Unit)?,
        ticket: Int,
    ): String = whileRunning(conversation, ticket) { stopped ->
        if (onPartial == null) {
            blocking(stopped) { textOf(conversation.sendMessage(contents)) }
        } else {
            streamed(onPartial, stopped) { callback -> conversation.sendMessageAsync(contents, callback) }
        }
    }

    /**
     * Runs [run] with [conversation] where [stop] can reach it. The
     * conversation is only closed under [lock], after this has let go of it,
     * and [stop] cancels under [runningLock], so a cancel never meets a
     * closed handle.
     */
    private inline fun whileRunning(
        conversation: Conversation,
        ticket: Int,
        run: (stopped: () -> Boolean) -> String,
    ): String {
        val stopped = { stops.get() != ticket }
        synchronized(runningLock) { running = conversation }
        try {
            // A stop that came before [running] was set found nothing to cancel.
            if (stopped()) return ""
            return run(stopped)
        } finally {
            synchronized(runningLock) { running = null }
        }
    }

    /** A blocking send: a cancelled one throws, and then means "stopped, nothing to show". */
    private inline fun blocking(stopped: () -> Boolean, send: () -> String): String =
        try {
            send()
        } catch (e: Throwable) {
            if (stopped()) "" else throw e
        }

    /**
     * Runs [send] with a callback that accumulates text, and blocks until it
     * is done. A cancelled answer ends in `onError` with a
     * CancellationException; once [stopped], that is the text so far.
     */
    private fun streamed(
        onPartial: (String) -> Unit,
        stopped: () -> Boolean,
        send: (MessageCallback) -> Unit,
    ): String {
        val out = StringBuilder()
        val done = CountDownLatch(1)
        var failure: Throwable? = null
        send(
            object : MessageCallback {
                override fun onMessage(message: Message) {
                    // Never let an exception escape into native code.
                    runCatching {
                        out.append(textOf(message))
                        onPartial(out.toString())
                    }
                }

                override fun onDone() {
                    done.countDown()
                }

                override fun onError(throwable: Throwable) {
                    failure = throwable
                    done.countDown()
                }
            },
        )
        done.await()
        failure?.let { if (!stopped()) throw it }
        return out.toString()
    }

    /**
     * Maps a native generation failure to a user-presentable [IOException].
     * Native failures (OOM included) can leave the engine wedged, so the
     * whole cache is torn down. Lock held.
     */
    private fun generationFailure(
        context: Context,
        modelFile: File,
        e: Throwable,
    ): IOException {
        val loadedBackend = loadedKey?.backend
        val blamed = loadedVerdictKey ?: verdictKey(context, modelFile)
        releaseLocked()
        if (loadedBackend == "gpu") {
            // GPU init succeeded but generation blew up — usually GPU
            // memory, which is far tighter than system RAM. Blacklist
            // this model on GPU so the retry runs on CPU without the
            // user having to work out that the backend was the problem.
            gpuVerdicts.markFailed(context, blamed)
            return IOException(
                context.getString(R.string.core_intel_llm_engine_error_gpu),
                e,
            )
        }
        if (loadedBackend == "npu") {
            // The NPU started but the answer failed. Not written to disk: a
            // prompt longer than the window the build was compiled for fails
            // this way too, and that says nothing about the next prompt. A
            // native crash on the NPU is still remembered, by the attempt file.
            npuVerdicts.markFailed(context, blamed, persist = false)
            return IOException(
                context.getString(R.string.core_intel_llm_engine_error_npu),
                e,
            )
        }
        return IOException(
            context.getString(R.string.core_intel_llm_engine_error_memory),
            e,
        )
    }

    /**
     * Frees the cached engine. Non-blocking: when a generation is running the
     * weights are in use anyway, so rather than making the caller (IME main
     * thread on trim-memory) wait, the request holding them frees them as it
     * ends ([releaseWanted]).
     */
    override fun release() {
        if (!lock.tryLock()) {
            releaseWanted = true
            // It may have ended between the two: then nobody is left to see the flag.
            if (!lock.tryLock()) return
        }
        try {
            releaseLocked()
        } finally {
            lock.unlock()
        }
    }

    override fun gpuMemoryMayBeStranded(): Boolean = gpuReleased && !gpuLoaded

    override fun loadedModel(): File? = loadedKey?.modelPath?.let(::File)

    /**
     * Graphics memory this process holds above what it held before its first
     * GPU engine, while no GPU engine is loaded. Deleting the engine does not
     * give it back on every driver: on Mali the OpenCL context LiteRT made
     * outlives the engine with its buffers in it, and only the process ending
     * returns them. Reads smaps and memtrack, tens of ms — off the main thread.
     */
    override fun strandedGpuMemoryKb(): Long {
        if (!gpuMemoryMayBeStranded() || gpuBaselineKb < 0) return 0L
        return (graphicsKb() - gpuBaselineKb).coerceAtLeast(0L)
    }

    private fun graphicsKb(): Long = AcceleratorVerdicts.graphicsKb()

    /** [AcceleratorVerdicts.key]: a model file on this phone as it is now. */
    private fun verdictKey(context: Context, modelFile: File): String = AcceleratorVerdicts.key(context, modelFile)

    /**
     * The loaded engine has answered, or was let go of in an orderly way:
     * either way the process survived it, so the next one has nothing to
     * blame on its accelerator. Lock held.
     */
    private fun confirmAccelerator() {
        gpuVerdicts.confirm()
        npuVerdicts.confirm()
        loadCrashes.confirm()
    }

    private fun obtainEngine(
        context: Context,
        modelFile: File,
        backend: LocalLlmBackend,
        contextTokens: Int,
        vision: Boolean = false,
    ): Engine {
        gpuVerdicts.load(context)
        npuVerdicts.load(context)
        val soc = NpuSupport.soc
        val plan = NpuRouting.plan(modelFile, soc)
        // A picture never goes to the NPU: no catalog NPU build has a vision
        // encoder, and the standard file is the one that might.
        val npuFile = plan.npu?.takeIf { backend == LocalLlmBackend.NPU && !vision && soc != null }
        val npuId = npuFile?.let { verdictKey(context, it) }
        val wantNpu = npuId != null && npuId !in npuVerdicts
        // NPU falls back the way GPU would: the GPU first, then the CPU.
        val standard = plan.standard
        val gpuId = if (backend != LocalLlmBackend.CPU && standard != null) verdictKey(context, standard) else null
        val wantGpu = gpuId != null && gpuId !in gpuVerdicts
        // The context size is part of the key, not just the config: it is baked
        // into the loaded engine, so a cached one built at the old size would
        // quietly ignore a change until the process restarted.
        val key = if (wantNpu) {
            EngineKey(npuFile!!.path, "npu", contextTokens, vision)
        } else {
            EngineKey((standard ?: modelFile).path, if (wantGpu) "gpu" else "cpu", contextTokens, vision)
        }
        // An engine with its vision encoder answers text too, so a text call
        // keeps it rather than paying a rebuild to drop the encoder; only a
        // picture on a text-only engine forces one.
        engine?.let { loaded ->
            val current = loadedKey
            if (current == key || (current != null && current.vision && current.copy(vision = false) == key.copy(vision = false))) {
                return loaded
            }
        }
        releaseLocked()

        // A file that cannot fit even once Android has closed every cached app
        // is refused with both figures, before the native code can take the
        // keyboard down with it. Only the file: LiteRT-LM maps it rather than
        // reading it all in, and Gemma's per-layer embeddings stay on disk.
        val memory = ModelMemory.read(context)
        val weights = (standard ?: npuFile ?: modelFile).length()
        if (weights > memory.ceiling(MEMORY_SHARE)) throw ModelMemory.tooLarge(context, weights, memory)

        var npuRuntimeMissing = false
        if (wantNpu) {
            val runtimeDir = NpuRuntime.directory(context, soc!!)
            if (runtimeDir == null) {
                // Not in this build, still on its way from Play, or not
                // loadable here. Not a verdict on the model: try again next time.
                npuRuntimeMissing = true
            } else {
                npuVerdicts.begin(context, npuId!!)
                try {
                    return buildEngine(context, npuFile!!, Backend.NPU(runtimeDir.path), contextTokens, vision = false).also {
                        engine = it
                        loadedKey = key
                        loadedVerdictKey = npuId
                    }
                } catch (e: Throwable) {
                    npuVerdicts.markFailed(context, npuId)
                    // Why, in the diagnostics, and on a Dimensity whether the
                    // Neuron versions were the reason (#1674).
                    NeuronMismatch.recordStart(context, soc, npuFile?.name.orEmpty(), npuId, e)
                }
            }
        }

        val file = standard ?: throw NpuBuildOnlyException(
            // A runtime whose fetch failed says why, not "if it is downloading".
            soc?.takeIf { backend == LocalLlmBackend.NPU && npuRuntimeMissing }?.let { NpuRuntime.failure(context, it) }
                // A build the phone's Neuron runtime refused says both versions (#1674).
                ?: npuId?.takeIf { !npuRuntimeMissing }?.let { NeuronMismatch.message(context, it) }
                ?: context.getString(
                when {
                    backend != LocalLlmBackend.NPU || soc == null -> R.string.core_intel_llm_engine_error_npu_build_only
                    npuRuntimeMissing -> R.string.core_intel_llm_engine_error_npu_runtime_missing
                    else -> R.string.core_intel_llm_engine_error_npu_no_standard
                },
            ),
        )
        val cpuKey = EngineKey(file.path, "cpu", contextTokens, vision)
        // The last process died while this file loaded or answered on the
        // CPU: say why once rather than let the keyboard vanish again.
        loadCrashes.load(context)
        val crashKey = verdictKey(context, file)
        if (crashKey in loadCrashes) {
            loadCrashes.forget(context, crashKey)
            throw ModelMemory.diedLoading(context)
        }
        if (wantGpu) {
            if (gpuBaselineKb < 0) gpuBaselineKb = graphicsKb()
            gpuVerdicts.begin(context, gpuId!!)
            try {
                return buildEngine(context, file, Backend.GPU(), contextTokens, vision).also {
                    engine = it
                    loadedKey = cpuKey.copy(backend = "gpu")
                    loadedVerdictKey = gpuId
                    gpuLoaded = true
                }
            } catch (_: Throwable) {
                // Whatever it allocated before failing may be stranded too.
                gpuReleased = true
                gpuVerdicts.markFailed(context, gpuId)
            }
        }
        // Cleared by the first answer or an orderly release ([confirmAccelerator]),
        // or below by a failure that had a catch to run.
        loadCrashes.begin(context, crashKey)
        return try {
            buildEngine(context, file, Backend.CPU(), contextTokens, vision).also {
                engine = it
                loadedKey = cpuKey
                loadedVerdictKey = null
            }
        } catch (e: Throwable) {
            loadCrashes.confirm()
            throw e
        }
    }

    private fun buildEngine(
        context: Context,
        modelFile: File,
        backend: Backend,
        contextTokens: Int,
        vision: Boolean,
    ): Engine {
        val cache = LocalLlmStore.engineCacheDir(context.cacheDir).apply { mkdirs() }
        val engine = Engine(
            EngineConfig(
                modelPath = modelFile.absolutePath,
                backend = backend,
                // The vision encoder runs on the same kind of backend as the
                // text model: a GPU the text model could not use is no better
                // for the encoder. Left unset for text, so a text-only file
                // never meets a backend for a section it does not have.
                visionBackend = if (vision) sameKind(backend) else null,
                maxNumImages = if (vision) MAX_IMAGES else null,
                cacheDir = cache.path,
                // Null leaves the window to the model. This is the whole window,
                // prompt and answer together — litertlm has no per-response
                // ceiling to set, so this is the only lever there is. Always
                // null on the NPU: an ahead-of-time build has its window
                // compiled in (the "ekv1280" in a file name), and cannot grow.
                maxNumTokens = contextTokens.takeIf { it > 0 && backend !is Backend.NPU },
            ),
        )
        engine.initialize()
        return engine
    }

    /** A fresh backend of the same kind; one Backend instance is not shared between sections. */
    private fun sameKind(backend: Backend): Backend =
        if (backend is Backend.GPU) Backend.GPU() else Backend.CPU()

    /** Identifies a loaded engine: the inputs that built it. */
    private data class EngineKey(
        val modelPath: String,
        val backend: String,
        val contextTokens: Int,
        /** Built with the vision encoder (#234). */
        val vision: Boolean = false,
    )

    private companion object {
        /** An engine unused for this long is freed; the same wait as llama.cpp's. */
        const val IDLE_RELEASE_MS = 3 * 60 * 1000L

        /**
         * Pictures one turn may carry. A reply is usually one screenshot,
         * sometimes two of a long thread; every picture is hundreds of tokens
         * of a small context window, so more would crowd out the answer.
         */
        const val MAX_IMAGES = 3

        /** One [verdictKey] per line: models that failed on this phone's GPU. */
        const val GPU_FAILED_FILE = "litertlm-gpu-failed"

        /** The [verdictKey] of a GPU engine that has not answered yet. */
        const val GPU_ATTEMPT_FILE = "litertlm-gpu-attempt"

        /** One [verdictKey] per line: NPU builds that failed on this phone's NPU. */
        const val NPU_FAILED_FILE = "litertlm-npu-failed"

        /** The [verdictKey] of an NPU engine that has not answered yet. */
        const val NPU_ATTEMPT_FILE = "litertlm-npu-attempt"

        /** Files whose CPU engine the last process died in (#1752), and the one loading now. */
        const val CPU_CRASH_FILE = "litertlm-cpu-died"
        const val CPU_CRASH_ATTEMPT_FILE = "litertlm-cpu-attempt"

        /**
         * The share of the phone's memory a model file may take even when
         * less is free now; a little more than llama.cpp's, whose figure also
         * counts the context.
         */
        const val MEMORY_SHARE = 0.7

        /** Tokens kept for the answer when a whole transcript is replayed, or a quarter of a small window. */
        const val ANSWER_ROOM = 1_024
    }

    /** Closes conversations that are done. Lock held. */
    private fun drainRetired() {
        for (conversation in retiredConversations) {
            runCatching { conversation.close() }
        }
        retiredConversations.clear()
    }

    private fun releaseLocked() {
        releaseWanted = false
        drainRetired()
        // Sessions' conversations close before their engine, in dependency
        // order; the epoch bump tells each session to rebuild from its
        // transcript on its next message.
        for (conversation in sessionConversations) {
            runCatching { conversation.close() }
        }
        sessionConversations.clear()
        runCatching { engine?.close() }
        if (loadedKey?.backend == "gpu") gpuReleased = true
        // Torn down by this code, not by a crash. A failure that led here is
        // recorded by the caller straight after.
        if (loadedKey != null) confirmAccelerator()
        gpuLoaded = false
        engine = null
        loadedKey = null
        loadedVerdictKey = null
        engineEpoch++
    }

    private fun textOf(message: Message): String =
        message.contents.contents
            .filterIsInstance<Content.Text>()
            .joinToString("") { it.text }
}
