package com.wasimaster.wmkeyboard.core.localllm

import android.content.Context
import com.wasimaster.wmkeyboard.core.modules.FeatureModules
import com.wasimaster.wmkeyboard.core.settings.LocalLlmBackend
import java.io.File
import java.util.concurrent.locks.ReentrantLock

/**
 * zenz, Keita Miwa's GPT-2 trained for kana-kanji conversion (CC BY-SA 4.0;
 * the model azooKey's Zenzai engine runs), converting a reading on
 * llama.cpp: its greedy answer to the reading after the text before the
 * caret, which leads Mozc's candidates (`MozcNeural` in `:core:input`).
 *
 * It keeps a model and a session of its own, apart from [LlamaCpp]'s runtime,
 * so typing Japanese never unloads the user's chat model or waits on its
 * lock, and the other way round. The model is small (26 M parameters, 21 MB
 * at Q5_K_M) and runs on the CPU, greedy, so the same reading always gets the
 * same answer.
 *
 * The prompt is zenz-v3's (azooKey's `ZenzPromptBuilder`): `` and the
 * left context, `` and the reading in katakana, ``; the answer
 * runs to `</s>`. The file the keyboard downloads has two header fields
 * fixed for upstream llama.cpp (native/mozc-jni/extras/zenz_pretokenizer.py):
 * the pre-tokenizer's name, and `</s>` as the end token, which the published
 * header gets wrong. The session's cache keeps the last prompt and answer,
 * so the next keystroke's prompt, which shares their start, decodes only
 * what changed.
 */
object ZenzConverter {

    private val lock = ReentrantLock()
    private var session: LlamaSession? = null
    private var openFile: File? = null

    /**
     * zenz's conversion of [katakana] after [leftContext], or null when
     * llama.cpp is not on the device yet, [modelFile] will not open, another
     * call holds the model, or the answer did not end within its length.
     * Blocking; never on the main thread. [backend] is the user's on-device
     * AI choice, read only if this is the process's first load of llama.cpp,
     * so the build it loads is the one their chat model wants.
     */
    fun convert(
        context: Context,
        modelFile: File,
        backend: LocalLlmBackend,
        leftContext: String,
        katakana: String,
    ): String? {
        if (katakana.isEmpty() || katakana.length > MAX_READING || !FeatureModules.llama.installed) return null
        if (!lock.tryLock()) return null
        try {
            if (!LlamaNative.loaded) LlamaCpp.chooseLibrary(context, backend)
            if (!LlamaNative.available) return null
            val session = open(modelFile) ?: return null
            val prompt = buildString {
                val left = clean(leftContext)
                if (left.isNotEmpty()) append(CONTEXT_TAG).append(left)
                append(INPUT_TAG).append(clean(katakana)).append(OUTPUT_TAG)
            }
            // A reading converts to about as many characters as it has, and a
            // character is a token or three bytes of one.
            val budget = 2 * katakana.length + 4
            if (LlamaNative.nativePromptRaw(session.handle, prompt.toByteArray(Charsets.UTF_8), true) < 0) return null
            val out = StringBuilder()
            repeat(budget) {
                val piece = LlamaNative.nativeNext(session.handle)
                    ?: return out.toString().takeIf { LlamaNative.nativeStopReason(session.handle) == LlamaNative.STOP_END }
                out.append(String(piece, Charsets.UTF_8))
            }
            // Never reached its end: a run-away answer, not a conversion.
            return null
        } catch (_: RuntimeException) {
            return null
        } finally {
            lock.unlock()
        }
    }

    /**
     * Frees the model: when "Neural conversion" goes off, when the keyboard
     * has been hidden a while, and when the service ends. The next [convert]
     * opens it again. Waits for a conversion that is running, so never on the
     * main thread.
     */
    fun close() {
        lock.lock()
        try {
            closeLocked()
        } finally {
            lock.unlock()
        }
    }

    private fun open(file: File): LlamaSession? {
        if (openFile == file) session?.let { return it }
        closeLocked()
        if (!file.isFile) return null
        val model = LlamaModel.open(file) ?: return null
        val opened = runCatching { LlamaSession(model, CONTEXT_TOKENS, THREADS, CONTEXT_TOKENS) }.getOrNull()
        if (opened == null) {
            model.close()
            return null
        }
        // Greedy: the model's most likely answer, the one that was measured.
        LlamaNative.nativeSetSampler(opened.handle, 0f, 1, 1f, 0f, 0)
        session = opened
        openFile = file
        return opened
    }

    private fun closeLocked() {
        session?.let {
            it.close()
            it.model.close()
        }
        session = null
        openFile = null
    }

    /** As azooKey feeds zenz: spaces as ideographic spaces, no line breaks. */
    private fun clean(text: String): String = text.replace(' ', '　').replace("\n", "")

    private const val CONTEXT_TAG = ''
    private const val INPUT_TAG = ''
    private const val OUTPUT_TAG = ''

    /** A reading, its context and the answer fit with room to spare. */
    private const val CONTEXT_TOKENS = 512

    /** Longer readings are left to Mozc: they would not fit the window with their answer. */
    private const val MAX_READING = 80

    /** Two cores: the conversion runs while the user types, next to the keyboard's own work. */
    private const val THREADS = 2
}
