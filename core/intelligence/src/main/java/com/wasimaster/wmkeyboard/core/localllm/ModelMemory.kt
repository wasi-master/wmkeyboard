package com.wasimaster.wmkeyboard.core.localllm

import android.app.ActivityManager
import android.content.Context
import com.wasimaster.wmkeyboard.core.util.safeString
import com.wasimaster.wmkeyboard.intelligence.R
import java.io.IOException

/**
 * Free memory now ([available]) and the phone's total ([total]), read before
 * a model loads, for both runtimes (#1752). Public: LiteRT-LM's runtime is
 * compiled from another source set and reaches only this module's public API.
 */
class ModelMemory(val available: Long, val total: Long) {

    /**
     * The most a model may ever take on this phone, with [share] of the total
     * as the floor: above it a load is refused outright, below it what is not
     * free yet is Android's to find by closing cached apps.
     */
    fun ceiling(share: Double): Long = maxOf(available, (total * share).toLong())

    /**
     * A load refused before the native code ran, with a message that says why
     * and what to do. Never read as the file being damaged or the accelerator
     * failing: neither is what happened.
     */
    class RefusedException(message: String) : IOException(message)

    companion object {
        fun read(context: Context): ModelMemory {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val info = ActivityManager.MemoryInfo()
            manager.getMemoryInfo(info)
            return ModelMemory(info.availMem, info.totalMem)
        }

        /** [needed] does not fit in what [memory] allows. */
        fun tooLarge(context: Context, needed: Long, memory: ModelMemory) = RefusedException(
            context.safeString(
                R.string.core_intel_llm_engine_error_low_memory,
                LocalLlmDownloadManager.formatBytes(needed),
                LocalLlmDownloadManager.formatBytes(memory.available),
            ),
        )

        /**
         * The last process died while it loaded this model on the CPU, or
         * before its first answer: almost always Android ending the keyboard
         * for memory, which no catch sees. Said once instead of dying again.
         */
        fun diedLoading(context: Context) =
            RefusedException(context.getString(R.string.core_intel_llm_engine_error_died_loading))
    }
}
