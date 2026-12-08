package com.wasimaster.wmkeyboard.core.localllm

import com.wasimaster.wmkeyboard.core.download.FileDownloader
import com.wasimaster.wmkeyboard.core.netlog.NetSource
import com.wasimaster.wmkeyboard.core.settings.NextWordModelChoice
import java.io.File
import java.io.IOException
import java.util.EnumMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The models [NextWordModel] downloads for itself: base models, not the chat
 * ones, each pinned to a commit, its size and its SHA-256. All are Q4_K_M but
 * Gemma, whose publisher has only Q8_0. SmolLM2 is Hugging Face's (Apache
 * 2.0), GPT-2 OpenAI's (Modified MIT), Gemma Google's (Gemma Terms of Use)
 * and Qwen3 Alibaba's (Apache 2.0). Qwen3's vocabulary is byte-level BPE
 * with GPT-2's `Ġ` for a space, which the word search reads.
 * The word search does not read every vocabulary (word_search.h), so a new
 * model here has to be opened with it first. [NextWordModels] adds AI chat's.
 *
 * Their directory is their own, not one under `models/`: everything there is a
 * chat model to pick, or a leftover the models screen offers to delete.
 *
 * Nothing here starts by itself. An unfinished download leaves its `.part`,
 * and the next [start] goes on from it.
 */
object NextWordModelDownloads {

    sealed interface Status {
        data object NotDownloaded : Status
        data class Downloading(val bytes: Long) : Status
        data object Downloaded : Status
        data object Failed : Status
    }

    private class Pin(val repo: String, val revision: String, val fileName: String, val bytes: Long, val sha256: String) {
        val url get() = "https://huggingface.co/$repo/resolve/$revision/$fileName"
    }

    private fun pin(model: NextWordModelChoice): Pin = when (model) {
        NextWordModelChoice.SMOLLM2_135M -> SMOLLM2_135M
        NextWordModelChoice.GPT2 -> GPT2
        NextWordModelChoice.GEMMA3_270M -> GEMMA3_270M
        NextWordModelChoice.SMOLLM2_360M -> SMOLLM2_360M
        NextWordModelChoice.QWEN3_06B -> QWEN3_06B
    }

    private const val DIR = "next_word"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = EnumMap<NextWordModelChoice, Job>(NextWordModelChoice::class.java)

    private val _state = MutableStateFlow<Map<NextWordModelChoice, Status>>(emptyMap())

    /** How each model stands; one that is missing has not been looked for yet ([refresh]). */
    val state: StateFlow<Map<NextWordModelChoice, Status>> = _state.asStateFlow()

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits when a model landed or was deleted. */
    val changes: SharedFlow<Unit> = _changes.asSharedFlow()

    fun dir(filesDir: File): File = File(filesDir, DIR)

    fun sizeBytes(model: NextWordModelChoice): Long = pin(model).bytes

    /** Where [model] goes. A file here is whole and checked: it is renamed into place last. */
    fun modelFile(filesDir: File, model: NextWordModelChoice): File = File(dir(filesDir), pin(model).fileName)

    /** Every file [model] can have on disk: itself, and what a download or an import has of it. */
    fun filesOf(filesDir: File, model: NextWordModelChoice): List<File> {
        val target = modelFile(filesDir, model)
        val part = partOf(target)
        return listOf(target, part, FileDownloader.rangesOf(part), importOf(target))
    }

    /** The model whose file is called [name] and is [bytes] long, or null. */
    fun named(name: String, bytes: Long): NextWordModelChoice? =
        NextWordModelChoice.entries.firstOrNull { pin(it).fileName == name && pin(it).bytes == bytes }

    /** Reads the disk into [state], except over a download under way or one that just failed. */
    fun refresh(filesDir: File) = _state.update { states ->
        NextWordModelChoice.entries.associateWith { model ->
            val now = states[model]
            when {
                now is Status.Downloading -> now
                modelFile(filesDir, model).isFile -> Status.Downloaded
                now == Status.Failed -> now
                else -> Status.NotDownloaded
            }
        }
    }

    /** Downloads [model] unless it is here or on its way. */
    @Synchronized
    fun start(filesDir: File, model: NextWordModelChoice) {
        if (jobs[model]?.isActive == true) return
        val target = modelFile(filesDir, model)
        if (target.isFile) {
            set(model, Status.Downloaded)
            return
        }
        val pin = pin(model)
        set(model, Status.Downloading(0L))
        jobs[model] = scope.launch {
            val ended = try {
                target.parentFile?.mkdirs()
                FileDownloader.fetchVerified(
                    pin.url, target, pin.bytes, pin.sha256, NetSource.DOWNLOAD_LLM, part = partOf(target),
                ) { bytes -> set(model, Status.Downloading(bytes)) }
                _changes.tryEmit(Unit)
                Status.Downloaded
            } catch (e: CancellationException) {
                // An import may have put the model here meanwhile.
                set(model, if (target.isFile) Status.Downloaded else Status.NotDownloaded)
                throw e
            } catch (_: IOException) {
                Status.Failed
            }
            set(model, ended)
        }
    }

    /** Stops [model]'s download; what it fetched is kept for the next [start]. */
    @Synchronized
    fun cancel(model: NextWordModelChoice) {
        jobs[model]?.cancel()
    }

    /**
     * Installs a copy of [model] the user fetched some other way. False when
     * [source] is not the pinned file. Reads and copies it: never on the main
     * thread.
     */
    fun install(filesDir: File, model: NextWordModelChoice, source: File): Boolean {
        val pin = pin(model)
        if (source.length() != pin.bytes || !FileDownloader.sha256(source).equals(pin.sha256, ignoreCase = true)) return false
        cancel(model)
        val target = modelFile(filesDir, model)
        val copy = importOf(target)
        try {
            copy.parentFile?.mkdirs()
            source.copyTo(copy, overwrite = true)
            target.delete()
            if (!copy.renameTo(target)) throw IOException("could not move ${pin.fileName} into place")
        } finally {
            copy.delete()
        }
        set(model, Status.Downloaded)
        _changes.tryEmit(Unit)
        return true
    }

    /** Deletes [model], or what a download has fetched of it. */
    @Synchronized
    fun delete(filesDir: File, model: NextWordModelChoice) {
        val running = jobs[model]
        jobs[model] = scope.launch {
            running?.cancelAndJoin()
            filesOf(filesDir, model).forEach { it.delete() }
            set(model, Status.NotDownloaded)
            _changes.tryEmit(Unit)
        }
    }

    private fun set(model: NextWordModelChoice, status: Status) = _state.update { it + (model to status) }

    private fun partOf(target: File) = File(target.parentFile, "${target.name}.part")

    private fun importOf(target: File) = File(target.parentFile, "${target.name}.import")

    private val SMOLLM2_135M = Pin(
        repo = "ggml-org/SmolLM2-135M-GGUF",
        revision = "1076b85d135017971845b19b8d07df1479155988",
        fileName = "SmolLM2-135M-Q4_K_M.gguf",
        bytes = 101_016_128L,
        sha256 = "e3131339bf4e8065265593d4fd8f7bb7ff2d3abff1edb5618aa1197b89cad9f5",
    )
    private val GPT2 = Pin(
        repo = "mradermacher/gpt2-GGUF",
        revision = "0cda0c2b1459ccd32256c6ddde9d230934112c1c",
        fileName = "gpt2.Q4_K_M.gguf",
        bytes = 112_859_296L,
        sha256 = "371425b33a2f6ec683ba1746cc288703da48584641d521176f35866059f13946",
    )
    private val GEMMA3_270M = Pin(
        repo = "ggml-org/gemma-3-270m-GGUF",
        revision = "360e988e4c99209d62d171ca1a46aceb4b224791",
        fileName = "gemma-3-270m-Q8_0.gguf",
        bytes = 291_543_744L,
        sha256 = "e00cf79514204dfe2f4d6943f277ffea7fd8a4c8e955b4b7a869cfc157694881",
    )
    private val SMOLLM2_360M = Pin(
        repo = "mradermacher/SmolLM2-360M-GGUF",
        revision = "630c4866d716e28f45a516ed00e2882149726c13",
        fileName = "SmolLM2-360M.Q4_K_M.gguf",
        bytes = 270_590_464L,
        sha256 = "4ac7aa712c43fe7d07ed910298b5eaab932292692954abd8e0703307724e4e04",
    )

    // The base model, as for the others (#1752): litert-community's Qwen3
    // 0.6B is LiteRT-LM's format, which this llama.cpp slot cannot run.
    // Pinned 2026-12-08.
    private val QWEN3_06B = Pin(
        repo = "mradermacher/Qwen3-0.6B-Base-GGUF",
        revision = "b8b11a6dbbb14c739e25018f3f77abac860c28f4",
        fileName = "Qwen3-0.6B-Base.Q4_K_M.gguf",
        bytes = 396_704_960L,
        sha256 = "1c728e4fe4abb28cde33b59cd66396e62b2ef755f53db44cdb54e9655b863782",
    )
}
