package com.wasimaster.wmkeyboard.core.localllm

import android.content.Context
import com.wasimaster.wmkeyboard.core.debug.DebugLog
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.intelligence.R
import java.io.File

/**
 * A Dimensity NPU build that the phone's Neuron runtime refuses (#1674).
 * LiteRT's MediaTek dispatch compares the Neuron SDK version a build's
 * bytecode was compiled with against the phone's runtime and stops at a
 * different major version: Gemma 3 1B's MT6993 build is compiled with 9.2.1,
 * and a HONOR Magic8 Pro Air (MT6993, Android 17) has 8.2.31, so the build
 * cannot start there on the phone's own Neuron adapter.
 *
 * LiteRT writes the two versions only to the Android log; the error it
 * returns says no more than "Neuron SDK major version mismatch". So after a
 * failed NPU start on a Dimensity, [recordStart] reads this process's log
 * for the line. The versions are kept on disk beside the model's NPU
 * verdict, because the verdict sends every later try straight past the NPU,
 * where nothing would be left to say why.
 */
object NeuronMismatch {

    /** The Neuron version the build was compiled with, and the phone's. */
    data class Versions(val bytecode: String, val runtime: String)

    private const val FILE = "npu-neuron-mismatch"

    private const val TAG = "llm"

    /** LiteRT's log line (litert_dispatch_invocation_context.cc, 2.3.2). */
    private val LINE = Regex(
        """Incompatible Neuron SDK major version: bytecode compiled with (\d+(?:\.\d+)*), but runtime is (\d+(?:\.\d+)*)""",
    )

    /** The last mismatch [text] reports, or null. */
    fun parse(text: String?): Versions? {
        if (text.isNullOrEmpty()) return null
        val match = LINE.findAll(text).lastOrNull() ?: return null
        return Versions(match.groupValues[1], match.groupValues[2])
    }

    /**
     * Notes in the diagnostics that the NPU build [model] (its file name)
     * did not start on [soc], with [error]'s message, and on a Dimensity
     * whether the Neuron versions were the reason; a mismatch is kept for
     * [message] under [key], the model's verdict key. Reads this process's log, tens of ms:
     * called only after a failed start, off the main thread.
     */
    fun recordStart(context: Context, soc: String, model: String, key: String, error: Throwable) {
        val said = generateSequence(error) { it.cause }.take(4)
            .joinToString(" ← ") { "${it.javaClass.simpleName}: ${it.message.orEmpty().take(200)}" }
        DebugLog.w(TAG, "NPU build $model did not start on $soc: $said")
        if (NpuSupport.vendor(soc) != NpuVendor.MEDIATEK) return
        val found = parse(said) ?: parse(DebugLog.systemLog(maxLines = 400)) ?: return
        DebugLog.w(
            TAG,
            "Neuron SDK mismatch: the build needs Neuron ${found.bytecode}, this phone has ${found.runtime}; " +
                "it can run only on the GPU or the CPU here",
        )
        runCatching { File(context.noBackupFilesDir, FILE).writeText(encode(key, found)) }
    }

    /**
     * The error for a model whose only file is its NPU build, when that build
     * failed for the Neuron versions: both versions and how to use the GPU or
     * the CPU. Null when [key]'s failure was something else.
     */
    fun message(context: Context, key: String): String? {
        val line = runCatching { File(context.noBackupFilesDir, FILE).readText() }.getOrNull() ?: return null
        val found = decode(line, key) ?: return null
        return context.safeString(R.string.core_intel_llm_engine_error_npu_neuron, found.bytecode, found.runtime)
    }

    /** One line: the verdict key, then the two versions, tab-separated. */
    internal fun encode(key: String, versions: Versions): String =
        "$key\t${versions.bytecode}\t${versions.runtime}"

    /** [line]'s versions if it was written for [key]. */
    internal fun decode(line: String, key: String): Versions? {
        val parts = line.trim().split('\t')
        if (parts.size != 3 || parts[0] != key) return null
        return Versions(parts[1], parts[2]).takeIf { it.bytecode.isNotEmpty() && it.runtime.isNotEmpty() }
    }
}
