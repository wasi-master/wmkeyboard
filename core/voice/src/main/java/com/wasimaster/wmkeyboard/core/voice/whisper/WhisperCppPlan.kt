package com.wasimaster.wmkeyboard.core.voice.whisper

import com.wasimaster.wmkeyboard.core.util.PhoneGpu

/**
 * How the keyboard asks [WhisperCpp] for a clip: which languages, how hard to
 * search, how long a clip may run and what to prompt with. Kept apart from the
 * service so each choice is a plain function with a test.
 */
object WhisperCppPlan {

    /**
     * The longest clip a whisper.cpp model is handed. It reads past Whisper's
     * 30-second window by moving the window along, so the clip is bounded by
     * how long anyone dictates in one breath and how long the wait afterwards
     * is, not by the model.
     */
    const val MAX_CLIP_SECONDS = 120

    /** Hypotheses beam search keeps: OpenAI's own default. */
    private const val BEAM = 5

    /** At most this many of the user's words go into a prompt. */
    const val PROMPT_WORDS = 40

    /**
     * Beam search on the sizes where it is cheap beside the encoder, greedy on
     * Medium and Large, whose every decoder step already costs a phone dearly.
     * Turbo has a four-layer decoder, so it searches like the small ones. On
     * LibriSpeech, beam search cut tiny.en's word error rate from 10.2 to 9.4 %
     * on clean speech and from 54 to 49 % with people talking behind it.
     */
    fun beamSize(model: WhisperModel): Int = when (model.size) {
        WhisperSize.TINY, WhisperSize.BASE, WhisperSize.SMALL, WhisperSize.TURBO -> BEAM
        WhisperSize.MEDIUM, WhisperSize.LARGE -> 1
    }

    /** The "CPU cores" choice that leaves the count to [threads]. */
    const val CORES_AUTO = 0

    /** The counts "CPU cores" offers besides Automatic, on a phone that has as many. */
    val CORE_CHOICES = listOf(2, 4, 6, 8)

    /**
     * How many of the phone's [available] cores a clip runs on for the "CPU
     * cores" setting [cores]. Automatic takes up to four, a phone's big ones
     * and not its little ones too: whisper.cpp waits for its slowest thread at
     * every step, so eight are often slower than four.
     */
    fun threads(cores: Int, available: Int = Runtime.getRuntime().availableProcessors()): Int =
        if (cores <= CORES_AUTO) available.coerceIn(2, 4) else cores.coerceAtMost(available).coerceAtLeast(1)

    /**
     * Where [model] asks to run under [compute] (a [WhisperCompute] value).
     * Auto splits a model between the GPU and the CPU, and leaves Tiny on the
     * CPU: its encoder takes a few hundred milliseconds on a phone's cores,
     * about what starting the GPU costs. Auto also stays on the CPU unless the
     * GPU is an [adreno]: the Vulkan build other GPUs take is a large download
     * of its own, and on many Mali GPUs no faster than the cores, so only GPU
     * itself asks for it. And Auto leaves a [WhisperModel.fiveBit] model on
     * the CPU: an Adreno would hand most of its encoder back.
     * GPU + CPU is only for an [adreno]; a choice brought over from another
     * phone reads as Auto elsewhere.
     * Whether the phone can is [WhisperCpp]'s question, not this one.
     */
    fun placeFor(
        model: WhisperModel,
        compute: String,
        adreno: Boolean = PhoneGpu.adreno,
    ): WhisperCompute.Place = when {
        compute == WhisperCompute.GPU -> WhisperCompute.Place.GPU
        compute == WhisperCompute.CPU || !adreno -> WhisperCompute.Place.CPU
        compute == WhisperCompute.GPU_CPU -> WhisperCompute.Place.GPU_CPU
        model.size == WhisperSize.TINY || model.fiveBit -> WhisperCompute.Place.CPU
        else -> WhisperCompute.Place.GPU_CPU
    }

    /**
     * Whether Turbo, Medium and Large would run on the phone's cores under
     * [compute], whatever their weights: CPU, Automatic or GPU + CPU on a GPU other than an
     * [adreno] (which [placeFor] keeps on the CPU), or a GPU that cannot run
     * whisper.cpp at all ([gpuUsable]). [WhisperStore.pickForLanguage] then
     * picks a smaller model by itself, as it does on an Adreno for a 5-bit one.
     */
    fun bigModelsOnCpu(
        compute: String,
        adreno: Boolean = PhoneGpu.adreno,
        gpuUsable: Boolean = WhisperCppGpu.support.let {
            it != WhisperCppGpu.Support.NO_GPU && it != WhisperCppGpu.Support.FAILED
        },
    ): Boolean = !gpuUsable || when (compute) {
        WhisperCompute.GPU -> false
        WhisperCompute.CPU -> true
        else -> !adreno
    }

    /**
     * The Whisper codes to hand [WhisperCpp.transcribe] for a dictation in
     * [languageIds] (keyboard ids, first is the main one). An English-only
     * model takes none, and a model held to one language
     * ([WhisperModel.decodeAs]) takes that one. Languages Whisper does not
     * know are dropped; when that leaves none, the model detects among all of
     * its own.
     */
    fun languages(model: WhisperModel, languageIds: List<String>): List<String> {
        model.decodeAs?.let { return listOf(it) }
        if (!model.multilingual) return emptyList()
        return languageIds.mapNotNull(WhisperLanguages::codeForLanguage)
            .map { if (it == WhisperLanguages.CANTONESE && !model.knowsCantonese) "zh" else it }
            .distinct()
    }

    /**
     * A prompt that leads Whisper towards the spellings in [words], or null when
     * there are none. Whisper reads a prompt as text that came just before the
     * clip, so a short list of names and terms makes them likelier to be
     * written that way, the way FUTO's keyboard feeds its dictionary in.
     */
    fun prompt(model: WhisperModel, words: List<String>): String? =
        if (model.takesPrompt) prompt(words) else null

    /** [prompt] for a model that takes one. */
    fun prompt(words: List<String>): String? {
        val picked = words.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && it.none(Char::isISOControl) }
            .distinct()
            .take(PROMPT_WORDS)
            .toList()
        if (picked.isEmpty()) return null
        return "Glossary: ${picked.joinToString(", ")}."
    }
}
