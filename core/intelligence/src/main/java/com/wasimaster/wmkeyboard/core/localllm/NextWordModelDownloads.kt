package com.wasimaster.wmkeyboard.core.localllm

import com.wasimaster.wmkeyboard.core.download.FileDownloader
import com.wasimaster.wmkeyboard.core.netlog.NetSource
import java.io.File
import java.io.IOException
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
import kotlinx.coroutines.launch

/**
 * [NextWordModel]'s file: Hugging Face's SmolLM2-135M (Apache 2.0), the base
 * model and not the chat one, as ggml-org quantized it to Q4_K_M, pinned to a
 * commit, its size and its SHA-256.
 *
 * Its directory is its own, not one under `models/`: everything there is a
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

    const val FILE_NAME = "SmolLM2-135M-Q4_K_M.gguf"
    const val SIZE_BYTES = 101_016_128L

    private const val DIR = "next_word"
    private const val SHA256 = "e3131339bf4e8065265593d4fd8f7bb7ff2d3abff1edb5618aa1197b89cad9f5"
    private const val URL =
        "https://huggingface.co/ggml-org/SmolLM2-135M-GGUF/resolve/1076b85d135017971845b19b8d07df1479155988/$FILE_NAME"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private val _state = MutableStateFlow<Status>(Status.NotDownloaded)
    val state: StateFlow<Status> = _state.asStateFlow()

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits when the model landed or was deleted. */
    val changes: SharedFlow<Unit> = _changes.asSharedFlow()

    fun dir(filesDir: File): File = File(filesDir, DIR)

    /** Where the model goes. A file here is whole and checked: it is renamed into place last. */
    fun modelFile(filesDir: File): File = File(dir(filesDir), FILE_NAME)

    /** Reads the disk into [state], except over a download under way or one that just failed. */
    fun refresh(filesDir: File) {
        val now = _state.value
        _state.value = when {
            now is Status.Downloading -> now
            modelFile(filesDir).isFile -> Status.Downloaded
            now == Status.Failed -> now
            else -> Status.NotDownloaded
        }
    }

    /** Downloads the model unless it is here or on its way. */
    @Synchronized
    fun start(filesDir: File) {
        if (job?.isActive == true) return
        val target = modelFile(filesDir)
        if (target.isFile) {
            _state.value = Status.Downloaded
            return
        }
        _state.value = Status.Downloading(0L)
        job = scope.launch {
            _state.value = try {
                target.parentFile?.mkdirs()
                FileDownloader.fetchVerified(URL, target, SIZE_BYTES, SHA256, NetSource.DOWNLOAD_LLM) { bytes ->
                    _state.value = Status.Downloading(bytes)
                }
                _changes.tryEmit(Unit)
                Status.Downloaded
            } catch (e: CancellationException) {
                // An import may have put the model here meanwhile.
                _state.value = if (target.isFile) Status.Downloaded else Status.NotDownloaded
                throw e
            } catch (_: IOException) {
                Status.Failed
            }
        }
    }

    /** Stops a download; what it fetched is kept for the next [start]. */
    @Synchronized
    fun cancel() {
        job?.cancel()
    }

    /**
     * Installs a copy the user fetched some other way. False when [source]
     * is not the pinned file. Reads and copies it: never on the main thread.
     */
    fun install(filesDir: File, source: File): Boolean {
        if (source.length() != SIZE_BYTES || !FileDownloader.sha256(source).equals(SHA256, ignoreCase = true)) return false
        cancel()
        val target = modelFile(filesDir)
        val copy = File(dir(filesDir), "$FILE_NAME.import")
        try {
            copy.parentFile?.mkdirs()
            source.copyTo(copy, overwrite = true)
            target.delete()
            if (!copy.renameTo(target)) throw IOException("could not move $FILE_NAME into place")
        } finally {
            copy.delete()
        }
        _state.value = Status.Downloaded
        _changes.tryEmit(Unit)
        return true
    }

    /** Deletes the model, or what a download has fetched of it. */
    @Synchronized
    fun delete(filesDir: File) {
        val running = job
        job = scope.launch {
            running?.cancelAndJoin()
            dir(filesDir).deleteRecursively()
            _state.value = Status.NotDownloaded
            _changes.tryEmit(Unit)
        }
    }
}
