package com.wasimaster.wmkeyboard.core.localllm;

/**
 * The part of the app's LlamaNative (Kotlin) that ZenzConverter uses, so the
 * desktop build of libwmllama binds to it by the same JNI names. For
 * ZenzCheck only; not shipped. Keep the signatures as LlamaNative.kt has them.
 */
final class LlamaNative {
    static native long nativeModelOpen(String path, boolean useMmap, int gpuLayers);

    static native long nativeSessionOpen(long model, int contextTokens, int threads, int batch);

    static native void nativeSetSampler(long session, float temperature, int topK, float topP, float minP, int seed);

    static native int nativePromptRaw(long session, byte[] text, boolean addSpecial);

    static native byte[] nativeNext(long session);

    static native int nativeStopReason(long session);

    private LlamaNative() {}
}
