package com.wasimaster.wmkeyboard.ime.aichat

import com.wasimaster.wmkeyboard.core.localllm.GgufFile
import com.wasimaster.wmkeyboard.core.tools.AiLfmToolFormat
import com.wasimaster.wmkeyboard.core.tools.AiMarkerToolFormat
import com.wasimaster.wmkeyboard.core.tools.AiToolFormat
import java.io.File

/**
 * What a model file on the phone needs done differently when it is offered
 * tools (#1667): which form its family writes calls in, and whether it is
 * small enough to need shorter instructions and a note under its answers.
 */
internal object OnDeviceTools {

    /**
     * How [modelFile] is told about tools, and its calls read. An LFM2 or
     * LFM2.5 GGUF, known by its header so an imported file counts too, gets
     * the form it was trained on. Every other model gets the usual marker.
     *
     * [contextTokens] is the Context size setting, 0 for the runtime's own.
     * [promptChars] is what else goes into the prompt, which leaves the list
     * of tools less room.
     */
    fun format(modelFile: File, contextTokens: Int, promptChars: Int): AiToolFormat =
        if (isLfm(modelFile)) AiLfmToolFormat(roomChars(contextTokens, promptChars)) else AiMarkerToolFormat

    /**
     * [format] for a run that sends a fresh prompt each round, as the panel's
     * actions do: the usual instructions, with an LFM model's own calls read.
     */
    fun reader(modelFile: File): AiToolFormat = format(modelFile, contextTokens = 0, promptChars = Int.MAX_VALUE)

    /**
     * How many characters a list of tools may take: about half the window,
     * counted at four characters to a token, less what the prompt holds
     * already.
     */
    fun roomChars(contextTokens: Int, promptChars: Int): Int {
        val window = if (contextTokens > 0) contextTokens else DEFAULT_CONTEXT
        return (window.toLong() * CHARS_PER_WINDOW_TOKEN - promptChars).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
    }

    /**
     * Whether [modelFile] is small enough that long instructions crowd out
     * the question: under 1.5 GB, which is about two billion parameters or
     * fewer at four bits each. Gemma 4 E2B, at 2.6 GB, is not.
     */
    fun isSmall(modelFile: File): Boolean = isSmall(modelFile.length())

    internal fun isSmall(bytes: Long): Boolean = bytes in 1 until SMALL_BYTES

    private fun isLfm(modelFile: File): Boolean = GgufFile.architecture(modelFile) in LFM_ARCHITECTURES

    /** `general.architecture` of LFM2 and LFM2.5, and of their mixture-of-experts models. */
    private val LFM_ARCHITECTURES = setOf("lfm2", "lfm2moe")

    /** llama.cpp's window when the setting asks for none, as `LlamaCppRuntime` has it. */
    private const val DEFAULT_CONTEXT = 4_096
    private const val CHARS_PER_WINDOW_TOKEN = 2
    private const val SMALL_BYTES = 1_500_000_000L
}
