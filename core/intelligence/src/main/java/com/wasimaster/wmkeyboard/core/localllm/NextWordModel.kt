package com.wasimaster.wmkeyboard.core.localllm

import android.content.Context
import com.wasimaster.wmkeyboard.config.BuildConfig
import com.wasimaster.wmkeyboard.core.modules.FeatureModules
import com.wasimaster.wmkeyboard.core.settings.LocalLlmBackend
import java.io.File
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * A small model ([NextWordModels]) naming the words that may come
 * next, on llama.cpp's whole-word search (native/llamacpp-jni/word_search.h):
 * the experimental "Larger next-word model". English only.
 *
 * Like [ZenzConverter] it keeps a model of its own, apart from [LlamaCpp]'s
 * runtime, so typing never unloads the user's chat model or waits on its lock.
 * It runs on two CPU cores, whatever Compute says. On a Helio G99, with a
 * word every 1.5 seconds and battery saver off, a word took SmolLM2-135M a
 * median of 67 ms and SmolLM2-360M 141 ms. With battery saver on and words
 * back to back, GPT-2 took 84 ms, SmolLM2-135M 104 and SmolLM2-360M 252. Gemma 3
 * 270M took 112 ms at typing pace on battery. They hold about 135, 125,
 * 300 and 325 MB in that order, once the search lets go of the model file's pages
 * (native/llamacpp-jni/mapped_file.h). So it never runs on the typing path:
 * the keyboard asks on a lane of its own and shows its own words meanwhile.
 */
object NextWordModel {

    /**
     * Whether the setting is offered at all: in every build with on-device
     * AI, which has llama.cpp or fetches it. The keyboard reads this for
     * every field, so it is never [LlamaNative.shipped]: reading that loads
     * an installed library, for everyone, whatever this setting says.
     */
    val offered: Boolean = BuildConfig.ENABLE_LOCAL_LLM

    /** The id of the one language the model is asked about. */
    const val LANGUAGE_ID = "en"

    /** How many words it is asked for: the strip's three chips. */
    const val WORDS = 3

    private val lock = ReentrantLock()
    private var model: LlamaModel? = null
    private var search = 0L
    private var openFile: File? = null

    /** A file that would not open, so it is not read again for every word. Forgotten by [close]. */
    private var refusedFile: File? = null

    /** The loaded library has no word search; a process keeps the library it loaded. */
    @Volatile
    private var missingFromLibrary = false

    /**
     * The likeliest words after [text], in lower case, best first. [text] is
     * the sentence so far, ending with a finished word and no space. Empty
     * when llama.cpp is not on the device or lacks the search, or
     * [modelFile] will not open. Blocking; never on the main thread.
     * [backend] is read only if this is the process's first load of
     * llama.cpp, so the build it loads is the one the chat model wants.
     */
    fun predict(context: Context, modelFile: File, backend: LocalLlmBackend, text: String): List<String> {
        if (text.isEmpty() || missingFromLibrary || !FeatureModules.llama.installed) return emptyList()
        return lock.withLock {
            try {
                if (!LlamaNative.loaded) LlamaCpp.chooseLibrary(context, backend)
                if (!LlamaNative.available || !open(modelFile)) return@withLock emptyList()
                parse(LlamaNative.nativeWordsNext(search, text.toByteArray(Charsets.UTF_8), WORDS))
            } catch (_: UnsatisfiedLinkError) {
                missingFromLibrary = true
                closeLocked()
                emptyList()
            }
        }
    }

    /**
     * Whether the search can read [modelFile], found out by opening it and
     * closing it again. A chat model can have a vocabulary or be of a kind
     * the search has no use for, and only llama.cpp can tell. Null when
     * llama.cpp is not on the device, lacks the search, or the file is gone.
     * Takes a second or more; never on the main thread. [backend] is as for
     * [predict].
     */
    fun canRead(context: Context, modelFile: File, backend: LocalLlmBackend): Boolean? {
        if (missingFromLibrary || !FeatureModules.llama.installed || !modelFile.isFile) return null
        return lock.withLock {
            try {
                if (!LlamaNative.loaded) LlamaCpp.chooseLibrary(context, backend)
                if (!LlamaNative.available) return@withLock null
                if (search != 0L && openFile == modelFile) return@withLock true
                // Never two models in memory: the keyboard's opens again for its next word.
                closeLocked()
                refusedFile = null
                open(modelFile).also { closeLocked() }
            } catch (_: UnsatisfiedLinkError) {
                missingFromLibrary = true
                closeLocked()
                null
            }
        }
    }

    /** Frees the model. The next [predict] opens it again. Blocks while one runs; never on the main thread. */
    fun close() = lock.withLock {
        closeLocked()
        refusedFile = null
    }

    /** The words in what the library answers, one per line. */
    internal fun parse(answer: ByteArray?): List<String> =
        answer?.toString(Charsets.UTF_8)?.split('\n')?.filter { it.isNotEmpty() }.orEmpty()

    private fun open(file: File): Boolean {
        if (search != 0L && openFile == file) return true
        closeLocked()
        if (file == refusedFile || !file.isFile) return false
        val opened = LlamaModel.open(file)
        if (opened != null) {
            model = opened
            search = LlamaNative.nativeWordsOpen(opened.handle, THREADS)
        }
        if (search == 0L) {
            closeLocked()
            refusedFile = file
            return false
        }
        openFile = file
        return true
    }

    private fun closeLocked() {
        if (search != 0L) LlamaNative.nativeWordsClose(search)
        search = 0L
        model?.close()
        model = null
        openFile = null
    }

    /** Two cores, as measured: the search runs beside the keyboard's own work. */
    private const val THREADS = 2
}
