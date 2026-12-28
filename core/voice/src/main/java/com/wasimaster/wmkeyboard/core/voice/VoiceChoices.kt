package com.wasimaster.wmkeyboard.core.voice

import com.wasimaster.wmkeyboard.core.voice.executorch.EtEngine
import com.wasimaster.wmkeyboard.core.voice.executorch.EtModel
import com.wasimaster.wmkeyboard.core.voice.executorch.EtStore
import com.wasimaster.wmkeyboard.core.voice.whisper.WhisperLanguages
import com.wasimaster.wmkeyboard.core.voice.whisper.WhisperModel
import com.wasimaster.wmkeyboard.core.voice.whisper.WhisperStore
import com.wasimaster.wmkeyboard.core.voice.whistle.WhistleEngine
import com.wasimaster.wmkeyboard.core.voice.whistle.WhistleLanguages
import com.wasimaster.wmkeyboard.core.voice.whistle.WhistleModelStore
import java.io.File

/**
 * One engine, and for Whisper, the ExecuTorch engines and Sherpa one model, that can
 * take dictation in a language now. [modelLabel] is the model's own name and
 * is never translated; the engine's name is a string resource the UI owns.
 */
data class VoiceChoice(val engine: String, val modelId: String? = null, val modelLabel: String? = null) {
    /** The value stored per language: `engine`, or `engine:modelId`. */
    val key: String get() = if (modelId.isNullOrEmpty()) engine else "$engine:$modelId"
}

/**
 * What dictation in one language can run on, for the per-language engine
 * setting and the voice panel's engine chip: the same list in both, so the
 * two can never offer different things. Only what works today is listed, which
 * means only downloaded models.
 */
object VoiceChoices {
    const val SYSTEM = "system"
    const val WHISTLE = "whistle"
    const val WHISPER = "whisper"
    const val SERVER = "server"

    /** Gemini 3.5 Transcribe through the user's Gemini key (`GeminiTranscribe`). */
    const val GEMINI = "gemini"

    /** The order engines are offered in, everywhere they are listed. */
    val ENGINE_ORDER: List<String> = listOf(SYSTEM, WHISTLE, WHISPER) + EtEngine.entries.map { it.id } + SERVER + GEMINI

    /** The engines that run on the phone, in the order one stands in for a server: the quickest first. */
    val ON_DEVICE: List<String> = listOf(WHISTLE) + EtEngine.entries.map { it.id } + WHISPER

    /**
     * [ON_DEVICE] with [first] moved to the front (#1812): the order the
     * engines are asked in when dictation cannot, or may not, go to a server.
     * The rest stay behind it, for a language [first] does not know. A blank
     * or unknown [first] leaves the order as it is.
     */
    fun standInOrder(first: String): List<String> =
        if (first in ON_DEVICE) listOf(first) + (ON_DEVICE - first) else ON_DEVICE

    /**
     * The engine a dictation with no pick of its own runs on: [first], the
     * one in use on the Recognition engine list, or, when that one runs on
     * the phone and does not know what is spoken ([knows]), the next one
     * down the list that does and has a model for it here ([ready]). [listed]
     * is the whole list, in order.
     *
     * Only engines on the phone step in, and only those above the phone's
     * recognizer: the audio goes nowhere it did not go before. With none,
     * [first] stays, which leaves the language to the phone's recognizer.
     */
    fun engineFor(first: String, listed: List<String>, knows: (String) -> Boolean, ready: (String) -> Boolean): String {
        if (first !in ON_DEVICE || knows(first)) return first
        return listed.dropWhile { it != first }.drop(1).takeWhile { it != SYSTEM }
            .firstOrNull { it in ON_DEVICE && ready(it) } ?: first
    }

    /**
     * The choices for [languageId] on this device. [whisperEnabled] is the
     * build's own switch for offline Whisper; [serverConfigured] is whether the
     * transcription server has an address; [geminiConfigured] whether the
     * voice list's Gemini row is on and has a key.
     */
    fun choices(
        filesDir: File,
        languageId: String,
        whisperEnabled: Boolean,
        serverConfigured: Boolean,
        geminiConfigured: Boolean = false,
    ): List<VoiceChoice> = forLanguage(
        languageId = languageId,
        whistleReady = WhistleEngine.shipped && WhistleModelStore.isReady(filesDir),
        whisperModels = if (whisperEnabled) WhisperStore.downloadedModels(filesDir) else emptyList(),
        etModels = EtEngine.entries.filter { it.runtimeShipped }.flatMap { EtStore.downloaded(filesDir, it) },
        serverConfigured = serverConfigured,
        geminiConfigured = geminiConfigured,
        whistleAnyLanguage = WhistleModelStore.hasCustom(filesDir),
    )

    /**
     * [choices] over an already-known set of downloads. [whistleAnyLanguage]:
     * an imported Whistle model takes every language (#1748).
     */
    fun forLanguage(
        languageId: String,
        whistleReady: Boolean,
        whisperModels: List<WhisperModel>,
        etModels: List<EtModel>,
        serverConfigured: Boolean,
        geminiConfigured: Boolean = false,
        whistleAnyLanguage: Boolean = false,
    ): List<VoiceChoice> = buildList {
        add(VoiceChoice(SYSTEM))
        if (whistleReady && (whistleAnyLanguage || WhistleLanguages.supports(languageId))) add(VoiceChoice(WHISTLE))
        val code = WhisperLanguages.codeForLanguage(languageId)
        if (code != null) {
            whisperModels.filter { it.covers(code) }
                .forEach { add(VoiceChoice(WHISPER, it.id, it.displayName)) }
        }
        for (engine in EtEngine.entries) {
            if (!engine.supports(languageId)) continue
            etModels.filter { it.engine == engine && it.supports(languageId) }
                .sortedWith(EtModel.ORDER.reversed())
                .forEach { add(VoiceChoice(engine.id, it.id, it.label)) }
        }
        if (serverConfigured) add(VoiceChoice(SERVER))
        // Every language: the model tells some 80 apart itself, and a request
        // naming one it does not list is sent again naming none.
        if (geminiConfigured) add(VoiceChoice(GEMINI))
    }
}
