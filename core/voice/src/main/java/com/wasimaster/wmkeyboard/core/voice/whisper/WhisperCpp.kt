package com.wasimaster.wmkeyboard.core.voice.whisper

import android.os.SystemClock
import com.wasimaster.wmkeyboard.core.debug.DebugLog
import com.wasimaster.wmkeyboard.core.modules.FeatureModules
import com.wasimaster.wmkeyboard.core.modules.GatedLibrary
import com.wasimaster.wmkeyboard.core.modules.ModuleState
import com.wasimaster.wmkeyboard.voice.R
import java.io.File
import java.util.concurrent.locks.ReentrantLock
import kotlinx.coroutines.flow.StateFlow

/**
 * whisper.cpp, the second runtime offline Whisper runs on (#440), for the
 * catalog's [WhisperFormat.GGML] models. Built from `native/whispercpp-jni`.
 *
 * Where the LiteRT graphs have the whole generation loop traced inside them,
 * whisper.cpp runs it here, so everything Whisper itself can do is reachable:
 * any of its languages can be named rather than guessed, detection can be
 * kept to the languages being dictated in, a prompt can carry the user's own
 * words, beam search can be asked for, text can be read while it decodes, a
 * transcription can be stopped part way, and a clip can run past 30 seconds.
 *
 * The libraries ship in `src/main/jniLibs` for arm64 (two builds, picked by
 * [load]) and armv7. Play builds move them into the on-demand
 * `:feature:speech` split, fetched the first time a GGML model is used, so
 * [shipped] says whether the build has them and [available] whether they are
 * loaded. A build without them (F-Droid deletes prebuilt libraries) offers no
 * GGML models; there is no stub.
 *
 * One model is open at a time, and kept open between clips, since loading it
 * takes as long as a short phrase does to say. It is open on the CPU builds,
 * or on a GPU one ([WhisperCppGpu]) when the caller asks for the GPU and
 * the phone has one that build runs on; a GPU that cannot open the model, or
 * fails on a clip, hands it to the CPU builds and is not asked again.
 */
object WhisperCpp {

    /** What a clip came to. [language] is the Whisper code it was read as. */
    class Result(val text: String, val language: String?)

    private val lock = ReentrantLock()

    /**
     * Guards [handle] against being freed under [partial] or [abort], which run
     * on other threads than [transcribe]. Never held across a transcription.
     */
    private val handleLock = Any()

    @Volatile private var handle = 0L
    private var openPath: String? = null

    /** Where the model behind [handle] runs. */
    @Volatile private var openPlace = WhisperCompute.Place.CPU

    /** [handle] is the GPU library's, not a CPU build's. */
    private val openGpu: Boolean get() = openPlace != WhisperCompute.Place.CPU

    private val library = GatedLibrary({ FeatureModules.speech }, ::load)

    /** Whether a whisper.cpp library is loaded on this device and build. */
    val available: Boolean get() = library.available

    /** Whether this build has whisper.cpp, counting a Play module not fetched yet. */
    val shipped: Boolean get() = library.shipped

    /** [shipped] for a list of engines: loads nothing it does not have to ([GatedLibrary.listed]). */
    val listed: Boolean get() = library.listed

    /** Where the libraries' Play module stands. Always installed outside Play. */
    val moduleState: StateFlow<ModuleState> get() = FeatureModules.speech.state

    /** Whether the libraries are on the device, without loading them. */
    val moduleReady: Boolean get() = FeatureModules.speech.installed

    /** Asks Play for the libraries' module. A no-op where they are in the base. */
    fun requestModule() = FeatureModules.speech.requestInstall()

    /**
     * The ARMv8.2 build where every core has the dot-product and half-precision
     * instructions it is compiled for, else the baseline one. A core without
     * them would die on an illegal instruction, so the check reads every
     * core's flags, not the first: big.LITTLE parts mix generations.
     */
    private fun load(): Boolean {
        if (hasArmV82Features() && runCatching { FeatureModules.loadLibrary("wmwhispercpp_v82") }.isSuccess) {
            fastCpu = true
            return true
        }
        return runCatching { FeatureModules.loadLibrary("wmwhispercpp") }.isSuccess
    }

    internal fun hasArmV82Features(): Boolean = runCatching {
        val features = File("/proc/cpuinfo").readLines()
            .filter { it.startsWith("Features") }
            .map { it.substringAfter(':').trim().split(' ').toSet() }
        features.isNotEmpty() && features.all { "asimddp" in it && "asimdhp" in it && "fphp" in it }
    }.getOrDefault(false)

    /** The ARMv8.2 build is the one loaded, for the timing line in [transcribe]. */
    @Volatile private var fastCpu = false

    /**
     * Opens [modelFile] if it is not the model already open, on the GPU, whole
     * or in part, when [place] asks for it and the phone can. Called while the
     * phrase is still being said, so the first clip does not wait for it; on the GPU's first
     * use that includes the driver compiling its kernels, which takes seconds.
     * Blocking; call off the main thread. Throws [WhisperException].
     */
    fun warm(modelFile: File, place: WhisperCompute.Place = WhisperCompute.Place.CPU) {
        lock.lock()
        try {
            openLocked(modelFile, place)
        } finally {
            lock.unlock()
        }
    }

    /**
     * [pcm] (16 kHz mono, in [-1, 1], any length) as text, or null when [abort]
     * stopped it.
     *
     * @param languages Whisper codes. None lets the model detect among all of them;
     *   one is forced; several are detected among those alone.
     * @param translate English out, whatever language comes in.
     * @param prompt words to steer spelling and vocabulary towards, or null.
     * @param beamSize 1 decodes greedily; more keeps that many hypotheses.
     * @param place run it there where the phone can ([WhisperCppPlan.placeFor]), else on the CPU.
     * @param suppressSymbols keep the decoder off symbol tokens
     *   ([WhisperSymbolTokens]), for "Suppress symbols".
     * @param cores the "CPU cores" setting ([WhisperCppPlan.threads]).
     * Blocking; call off the main thread. Throws [WhisperException].
     */
    fun transcribe(
        modelFile: File,
        pcm: FloatArray,
        languages: List<String>,
        translate: Boolean,
        prompt: String?,
        beamSize: Int,
        place: WhisperCompute.Place = WhisperCompute.Place.CPU,
        suppressSymbols: Boolean = false,
        cores: Int = WhisperCppPlan.CORES_AUTO,
    ): Result? {
        val threads = WhisperCppPlan.threads(cores)
        val asked = SystemClock.elapsedRealtime()
        lock.lock()
        try {
            val locked = SystemClock.elapsedRealtime()
            val codes = languages.toTypedArray()
            var h = openLocked(modelFile, place)
            suppress(h, suppressSymbols)
            val opened = SystemClock.elapsedRealtime()
            // Where a slow phrase went (a mail of 2026-12-17: about a minute on
            // "Transcribing"): waiting for the warm-up, loading, or decoding,
            // and on which build. Times and sizes only, never the words.
            fun timing(how: String) = DebugLog.i(
                "voice",
                "whisper.cpp ${modelFile.name}: ${pcm.size / WhisperMel.SAMPLE_RATE} s of audio on $how, " +
                    "beam $beamSize, $threads threads; waited ${locked - asked} ms, " +
                    "opened in ${opened - locked} ms, decoded in ${SystemClock.elapsedRealtime() - opened} ms",
            )
            if (openGpu) {
                try {
                    val split = openPlace == WhisperCompute.Place.GPU_CPU
                    val bytes = WhisperCppGpu.attempt(WhisperCppGpu.modelKey(modelFile, split)) {
                        WhisperCppGpu.transcribe(h, pcm, codes, translate, prompt, beamSize, threads)
                    }
                    timing(if (split) "the GPU, decoder on the CPU" else "the GPU")
                    return bytes?.let(::result)
                } catch (_: IllegalStateException) {
                    // The GPU failed on this clip and is not asked again for
                    // this model: the CPU builds take it, and the next ones.
                    h = openLocked(modelFile, place)
                    suppress(h, suppressSymbols)
                }
            }
            val bytes = try {
                nativeTranscribe(h, pcm, codes, translate, prompt, beamSize, threads)
            } catch (e: IllegalStateException) {
                throw WhisperException(R.string.core_voice_whisper_transcribe_error, cause = e)
            }
            timing(if (fastCpu) "the CPU (ARMv8.2)" else "the CPU")
            return bytes?.let(::result)
        } finally {
            lock.unlock()
        }
    }

    /** The handle the suppressed tokens were last set on, and whether any were. */
    private var suppressedHandle = 0L
    private var suppressedOn = false

    /** The symbol tokens of the model open now, by its path; worked out once per model. */
    private var symbolTokens: Pair<String, IntArray>? = null

    /**
     * Sets the tokens the decoder may not pick on [h]: the model's symbol
     * tokens with [on], none without. A library from before the masking had
     * no such call, and then only the filter on the finished text acts.
     * Under [lock].
     */
    private fun suppress(h: Long, on: Boolean) {
        if (h == suppressedHandle && on == suppressedOn) return
        val gpu = openGpu
        runCatching {
            val ids = if (on) {
                val path = openPath.orEmpty()
                symbolTokens?.takeIf { it.first == path }?.second
                    ?: WhisperSymbolTokens.ids(if (gpu) WhisperCppGpu.vocab(h) else nativeVocab(h))
                        .also { symbolTokens = path to it }
            } else {
                IntArray(0)
            }
            if (gpu) WhisperCppGpu.setSuppressed(h, ids) else nativeSetSuppressed(h, ids)
        }
        suppressedHandle = h
        suppressedOn = on
    }

    private fun result(bytes: ByteArray): Result {
        val out = String(bytes, Charsets.UTF_8)
        val language = out.substringBefore('\n').ifEmpty { null }
        return Result(out.substringAfter('\n').trim(), language)
    }

    /**
     * What the running transcription has decoded so far, empty when none is
     * running or nothing is decoded yet. A preview: words can still change.
     * Safe from any thread while [transcribe] runs.
     */
    fun partial(): String {
        val bytes = synchronized(handleLock) {
            val h = handle
            if (h == 0L) return ""
            if (openGpu) WhisperCppGpu.partial(h) else nativePartial(h)
        }
        // A byte-level token can end half way through a character.
        return String(bytes, Charsets.UTF_8).trimEnd('\uFFFD').trim()
    }

    /** Stops the running transcription at its next step; it returns null. Any thread. */
    fun abort() = synchronized(handleLock) {
        val h = handle
        if (h == 0L) return@synchronized
        if (openGpu) WhisperCppGpu.abort(h) else nativeAbort(h)
    }

    /** The model file loaded right now, or null; for the Resources screen (#1163). Any thread. */
    fun loadedModel(): File? = openPath?.takeIf { handle != 0L }?.let(::File)

    /** Closes the open model. Skipped while a transcription holds it, so trim-memory never waits. */
    fun release() {
        if (!lock.tryLock()) return
        try {
            closeLocked()
        } finally {
            lock.unlock()
        }
    }

    private fun openLocked(modelFile: File, place: WhisperCompute.Place): Long {
        if (!available) {
            // Play, before the split is here: the same error the LiteRT
            // graphs give while their interpreter is on its way.
            if (!moduleReady) throw WhisperException(R.string.core_voice_whisper_module_downloading)
            error("whisper.cpp is not available in this build")
        }
        val path = modelFile.canonicalPath
        val gpu = place != WhisperCompute.Place.CPU
        val split = place == WhisperCompute.Place.GPU_CPU
        val key = if (gpu) WhisperCppGpu.modelKey(modelFile, split) else ""
        val onGpu = gpu && WhisperCppGpu.ready(key, split)
        val wanted = if (onGpu) place else WhisperCompute.Place.CPU
        if (handle != 0L && openPath == path && openPlace == wanted) return handle
        closeLocked()
        if (onGpu) {
            // Null when the driver or the memory said no on the way in: a
            // model too big for what the GPU may take comes back as no handle,
            // and one whose backend would not start comes back on the CPU.
            val h = runCatching { WhisperCppGpu.attempt(key) { WhisperCppGpu.open(path, split) } }.getOrDefault(0L)
            if (h != 0L && WhisperCppGpu.onGpu(h)) {
                setOpen(h, path, wanted)
                return h
            }
            if (h != 0L) WhisperCppGpu.close(h)
            WhisperCppGpu.fail(key)
        }
        val h = nativeOpen(path)
        if (h == 0L) throw WhisperException(R.string.core_voice_whisper_model_load_error)
        setOpen(h, path, WhisperCompute.Place.CPU)
        return h
    }

    private fun setOpen(h: Long, path: String, place: WhisperCompute.Place) = synchronized(handleLock) {
        handle = h
        openPath = path
        openPlace = place
    }

    private fun closeLocked() = synchronized(handleLock) {
        val h = handle
        handle = 0L
        // A model opened next may land at the same address.
        suppressedHandle = 0L
        openPath = null
        if (h != 0L) {
            if (openGpu) WhisperCppGpu.close(h) else nativeClose(h)
        }
        openPlace = WhisperCompute.Place.CPU
    }

    @JvmStatic private external fun nativeOpen(path: String): Long

    @JvmStatic private external fun nativeClose(handle: Long)

    @JvmStatic private external fun nativeTranscribe(
        handle: Long,
        pcm: FloatArray,
        languages: Array<String>,
        translate: Boolean,
        prompt: String?,
        beamSize: Int,
        threads: Int,
    ): ByteArray?

    @JvmStatic private external fun nativePartial(handle: Long): ByteArray

    @JvmStatic private external fun nativeVocab(handle: Long): ByteArray

    @JvmStatic private external fun nativeSetSuppressed(handle: Long, ids: IntArray)

    @JvmStatic private external fun nativeAbort(handle: Long)
}
