package com.wasimaster.wmkeyboard.core.voice.whisper

/**
 * Where offline Whisper's GGML models run: the Compute choice on the engine's
 * screen (`WhisperSettings.compute`). LiteRT graphs are not affected.
 *
 * [GPU] runs the whole model on the GPU ([WhisperCppGpu]): through ggml's
 * OpenCL backend on an Adreno, the only kind that backend is written for, and
 * through its Vulkan backend on others.
 *
 * [GPU_CPU] is for an Adreno: the encoder, one big matrix job, runs on the GPU
 * and the decoder's many small steps on the CPU. The OpenCL backend cannot
 * look a word up in a quantized table, so with the decoder on the GPU too,
 * that table (70 MB in the bigger 8-bit models) is copied back at every step.
 * On the one phone it was measured on (Galaxy S26 Ultra, an 8-bit model, 11
 * seconds of speech) the split took 2.3 s, the CPU 4.7 s and the GPU alone
 * 5.8 s.
 *
 * [AUTO] splits Base and larger models on an Adreno, whose encoder is where a
 * GPU pays; Tiny's encoder is over on a phone's cores in about the time the
 * GPU takes to start, and most of a 5-bit model's encoder
 * ([WhisperModel.fiveBit]) is work that backend hands back.
 *
 * Anything that keeps the GPU from running a clip (no GPU ggml takes, no
 * vendor library, a driver that will not start, no memory for the model there,
 * a crash on an earlier try, a library from before the split) hands it to the
 * CPU builds instead.
 */
object WhisperCompute {

    /** Stored values of the setting. */
    const val AUTO = "auto"
    const val CPU = "cpu"
    const val GPU = "gpu"
    const val GPU_CPU = "gpu_cpu"
    val CHOICES = listOf(AUTO, CPU, GPU, GPU_CPU)

    /** Where a clip runs, once [WhisperCppPlan.placeFor] has read the choice for a model. */
    enum class Place { CPU, GPU, GPU_CPU }
}
