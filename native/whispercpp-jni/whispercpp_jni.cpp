// JNI surface for whisper.cpp: open a ggml model, transcribe a clip, read the
// text as it is being decoded, stop early. Kotlin side:
// com.wasimaster.wmkeyboard.core.voice.whisper.WhisperCpp.
//
// Text crosses the boundary as UTF-8 byte arrays, never through NewStringUTF:
// Whisper's byte-level tokens split multibyte characters, and JNI's modified
// UTF-8 has no room for a half character or a four-byte emoji.
//
// The same file builds the CPU libraries (bound to WhisperCpp) and the
// OpenCL and Vulkan ones (WM_GPU, bound to WhisperCppGpu). Different JNI names let both
// sit in one process, so Compute can change, and a GPU that fails can hand
// the clip to the CPU build, without a restart.

#include <jni.h>

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdlib>
#include <cstring>
#include <mutex>
#include <string>
#include <vector>

#include "whisper.h"

#ifdef WM_GPU
#include "ggml-backend.h"
#endif

#ifndef WM_JNI_CLASS
#define WM_JNI_CLASS WhisperCpp
#endif
#define WM_JNI_NAME2(cls, name) Java_com_wasimaster_wmkeyboard_core_voice_whisper_##cls##_##name
#define WM_JNI_NAME(cls, name) WM_JNI_NAME2(cls, name)
#define JNI_FN(name) WM_JNI_NAME(WM_JNI_CLASS, name)

namespace {

struct Session {
    whisper_context* ctx = nullptr;
    // whisper.cpp put the model on a GPU device (the GPU builds only).
    bool on_gpu = false;
    // One transcription at a time per model; Kotlin serialises too.
    std::mutex run_mutex;
    std::atomic<bool> abort{false};

    // What has been decoded so far, for nativePartial to read from another
    // thread. Finished segments, then the hypothesis being decoded now.
    std::mutex partial_mutex;
    std::string done;
    std::string current;
    int current_tokens = 0;

    // Tokens the decoder may not pick ("Suppress symbols"): set by
    // nativeSetSuppressed between clips, read by onLogits during one, both
    // under run_mutex.
    std::vector<whisper_token> suppressed;
};

void throwJava(JNIEnv* env, const char* message) {
    jclass cls = env->FindClass("java/lang/IllegalStateException");
    if (cls) env->ThrowNew(cls, message);
}

jbyteArray bytes(JNIEnv* env, const std::string& text) {
    jbyteArray out = env->NewByteArray(static_cast<jsize>(text.size()));
    if (out && !text.empty()) {
        env->SetByteArrayRegion(out, 0, static_cast<jsize>(text.size()),
                                reinterpret_cast<const jbyte*>(text.data()));
    }
    return out;
}

std::string tokensToText(whisper_context* ctx, const whisper_token_data* tokens, int n) {
    const whisper_token eot = whisper_token_eot(ctx);
    std::string text;
    for (int i = 0; i < n; ++i) {
        // Everything from end-of-text up is special: task, language, timestamps.
        if (tokens[i].id >= eot) continue;
        const char* piece = whisper_token_to_str(ctx, tokens[i].id);
        if (piece) text += piece;
    }
    return text;
}

// Runs on whichever thread decodes: several at once under beam search, so it
// only records. The longest hypothesis wins a step; beams are kept sorted, so
// that is close to the best one, and it is only a preview.
//
// It is also where "Suppress symbols" acts: a suppressed token's logit goes
// to minus infinity, so the decoder writes the word ("percent") instead of
// the mark, rather than the mark being cut out afterwards.
void onLogits(whisper_context* ctx, whisper_state*, const whisper_token_data* tokens, int n_tokens,
              float* logits, void* user_data) {
    auto* s = static_cast<Session*>(user_data);
    if (logits) {
        for (const whisper_token id : s->suppressed) logits[id] = -INFINITY;
    }
    std::string text = tokensToText(ctx, tokens, n_tokens);
    std::lock_guard<std::mutex> lock(s->partial_mutex);
    if (n_tokens >= s->current_tokens) {
        s->current_tokens = n_tokens;
        s->current = std::move(text);
    }
}

void onSegment(whisper_context* ctx, whisper_state*, int n_new, void* user_data) {
    auto* s = static_cast<Session*>(user_data);
    const int total = whisper_full_n_segments(ctx);
    std::lock_guard<std::mutex> lock(s->partial_mutex);
    for (int i = total - n_new; i < total; ++i) {
        const char* text = whisper_full_get_segment_text(ctx, i);
        if (text) s->done += text;
    }
    s->current.clear();
    s->current_tokens = 0;
}

bool onAbort(void* user_data) {
    return static_cast<Session*>(user_data)->abort.load();
}

// Silences whisper.cpp's and ggml's chatter on stderr, which on Android goes
// nowhere anyway.
void quiet(ggml_log_level, const char*, void*) {}

#ifdef WM_GPU
// whisper.cpp falls back to the CPU on its own when the GPU backend will not
// start, and says so only in its log: this listens for the line that names
// the backend it took, and for the one after it when that backend then fails
// to start. Set around whisper_init only, under Kotlin's lock.
std::atomic<bool> g_gpu_taken{false};

void watchBackend(ggml_log_level, const char* text, void*) {
    if (!text) return;
    if (std::strstr(text, "whisper_backend_init_gpu: using ")) g_gpu_taken = true;
    if (std::strstr(text, "whisper_backend_init_gpu: failed to initialize")) g_gpu_taken = false;
}

// The OpenCL backend, started by nativeGpuInit and kept for the life of the
// process. whisper.cpp allocates a model's weights before it starts a backend,
// and ggml's OpenCL backend at this pin answers get_alignment from the started
// one, a null pointer until then: the first model opened took the process
// down (fixed upstream in llama.cpp 171cb365952e, #34483). With this one
// started, it is there to be asked, and whisper.cpp shares it.
ggml_backend_t g_opencl = nullptr;
#endif

}  // namespace

#ifdef WM_GPU
/**
 * Starts ggml's GPU backend (OpenCL or Vulkan) and lists the GPU devices it
 * accepted, one description a line ("QUALCOMM Adreno(TM) 740", "Mali-G57"),
 * as UTF-8; empty when it found none. A first line "started" says the OpenCL
 * backend is up (g_opencl); Kotlin opens no model on an Adreno without it. A
 * line "split" before the names says this library has nativeOpenSplit.
 * [cacheDir] keeps the kernels the OpenCL driver compiles, which takes
 * seconds on first use, for the next process; the Vulkan build ships its shaders compiled and ignores it.
 */
extern "C" JNIEXPORT jbyteArray JNICALL
JNI_FN(nativeGpuInit)(JNIEnv* env, jclass, jstring cacheDir) {
    whisper_log_set(quiet, nullptr);
    if (cacheDir) {
        const char* dir = env->GetStringUTFChars(cacheDir, nullptr);
        if (dir) {
            setenv("GGML_OPENCL_KERNEL_CACHE_DIR", dir, 0);
            env->ReleaseStringUTFChars(cacheDir, dir);
        }
    }
    std::string out;
    for (size_t i = 0; i < ggml_backend_dev_count(); ++i) {
        ggml_backend_dev_t dev = ggml_backend_dev_get(i);
        const auto type = ggml_backend_dev_type(dev);
        if (type != GGML_BACKEND_DEVICE_TYPE_GPU && type != GGML_BACKEND_DEVICE_TYPE_IGPU) continue;
        // Vulkan answers for its buffers without a started backend.
        if (!g_opencl && std::strcmp(ggml_backend_dev_name(dev), "GPUOpenCL") == 0) {
            g_opencl = ggml_backend_dev_init(dev, nullptr);
        }
        const char* desc = ggml_backend_dev_description(dev);
        out += desc ? desc : ggml_backend_dev_name(dev);
        out += '\n';
    }
    if (!out.empty()) out.insert(0, "split\n");
    if (g_opencl) out.insert(0, "started\n");
    return bytes(env, out);
}

/** Whether the model behind [handle] went to the GPU, not the CPU fallback. */
extern "C" JNIEXPORT jboolean JNICALL
JNI_FN(nativeOnGpu)(JNIEnv*, jclass, jlong handle) {
    auto* s = reinterpret_cast<Session*>(handle);
    return s && s->on_gpu ? JNI_TRUE : JNI_FALSE;
}
#endif

// decoder_on_cpu is ours (patches/decoder-on-cpu.patch): with use_gpu, only
// the encoder runs on the GPU. A CPU build passes false for both.
static jlong openModel(JNIEnv* env, jstring path, bool use_gpu, bool decoder_on_cpu) {
    whisper_log_set(quiet, nullptr);
    const char* p = env->GetStringUTFChars(path, nullptr);
    if (!p) return 0;
    whisper_context_params params = whisper_context_default_params();
    params.use_gpu = use_gpu;
    params.decoder_on_cpu = decoder_on_cpu;
#ifdef WM_GPU
    g_gpu_taken = false;
    if (params.use_gpu) whisper_log_set(watchBackend, nullptr);
#endif
    whisper_context* ctx = whisper_init_from_file_with_params(p, params);
    env->ReleaseStringUTFChars(path, p);
#ifdef WM_GPU
    whisper_log_set(quiet, nullptr);
#endif
    if (!ctx) return 0;
    auto* s = new Session();
    s->ctx = ctx;
#ifdef WM_GPU
    s->on_gpu = params.use_gpu && g_gpu_taken.load();
#endif
    return reinterpret_cast<jlong>(s);
}

#ifdef WM_GPU
extern "C" JNIEXPORT jlong JNICALL
JNI_FN(nativeOpen)(JNIEnv* env, jclass, jstring path, jboolean useGpu) {
    return openModel(env, path, useGpu == JNI_TRUE, false);
}

/** Opens a model with its encoder on the GPU and its decoder on the CPU. */
extern "C" JNIEXPORT jlong JNICALL
JNI_FN(nativeOpenSplit)(JNIEnv* env, jclass, jstring path) {
    return openModel(env, path, true, true);
}
#else
extern "C" JNIEXPORT jlong JNICALL
JNI_FN(nativeOpen)(JNIEnv* env, jclass, jstring path) {
    return openModel(env, path, false, false);
}
#endif

extern "C" JNIEXPORT void JNICALL
JNI_FN(nativeClose)(JNIEnv*, jclass, jlong handle) {
    auto* s = reinterpret_cast<Session*>(handle);
    if (!s) return;
    {
        std::lock_guard<std::mutex> lock(s->run_mutex);
        whisper_free(s->ctx);
        s->ctx = nullptr;
    }
    delete s;
}

/**
 * Transcribes [pcm] (16 kHz mono float). [languages] are Whisper codes: none
 * detects among all, one is forced, several are detected among those only.
 * Returns "<code>\n<text>" as UTF-8 bytes, or null when it was stopped.
 */
extern "C" JNIEXPORT jbyteArray JNICALL
JNI_FN(nativeTranscribe)(
    JNIEnv* env, jclass, jlong handle, jfloatArray audio, jobjectArray languages, jboolean translate,
    jstring prompt, jint beam_size, jint threads) {
    auto* s = reinterpret_cast<Session*>(handle);
    if (!s || !s->ctx) {
        throwJava(env, "Whisper model is not open");
        return nullptr;
    }
    const jsize count = audio ? env->GetArrayLength(audio) : 0;
    if (count <= 0) {
        throwJava(env, "No audio");
        return nullptr;
    }
    std::vector<float> pcm(static_cast<size_t>(count));
    env->GetFloatArrayRegion(audio, 0, count, pcm.data());

    std::vector<std::string> codes;
    const jsize nLang = languages ? env->GetArrayLength(languages) : 0;
    for (jsize i = 0; i < nLang; ++i) {
        auto js = static_cast<jstring>(env->GetObjectArrayElement(languages, i));
        if (!js) continue;
        const char* c = env->GetStringUTFChars(js, nullptr);
        if (c && whisper_lang_id(c) >= 0) codes.emplace_back(c);
        if (c) env->ReleaseStringUTFChars(js, c);
        env->DeleteLocalRef(js);
    }
    std::string promptText;
    if (prompt) {
        const char* p = env->GetStringUTFChars(prompt, nullptr);
        if (p) promptText = p;
        if (p) env->ReleaseStringUTFChars(prompt, p);
    }
    if (env->ExceptionCheck()) return nullptr;

    std::lock_guard<std::mutex> run(s->run_mutex);
    s->abort = false;
    {
        std::lock_guard<std::mutex> lock(s->partial_mutex);
        s->done.clear();
        s->current.clear();
        s->current_tokens = 0;
    }
    const int nThreads = std::max(1, static_cast<int>(threads));
    const bool multilingual = whisper_is_multilingual(s->ctx);

    // Several languages: Whisper's own detection, but only over the ones the
    // user dictates in. It costs one extra encoder pass, and it is what keeps
    // a short phrase from being read as some third language.
    std::string language;
    if (multilingual && codes.size() == 1) {
        language = codes[0];
    } else if (multilingual && codes.size() > 1) {
        const int window = std::min(count, 16000 * 30);
        std::vector<float> probs(static_cast<size_t>(whisper_lang_max_id() + 1), 0.f);
        if (whisper_pcm_to_mel(s->ctx, pcm.data(), window, nThreads) == 0 &&
            whisper_lang_auto_detect(s->ctx, 0, nThreads, probs.data()) >= 0) {
            float best = -1.f;
            for (const auto& c : codes) {
                const float p = probs[static_cast<size_t>(whisper_lang_id(c.c_str()))];
                if (p > best) {
                    best = p;
                    language = c;
                }
            }
        } else {
            language = codes[0];
        }
    }

    const bool beam = beam_size > 1;
    whisper_full_params wp = whisper_full_default_params(beam ? WHISPER_SAMPLING_BEAM_SEARCH : WHISPER_SAMPLING_GREEDY);
    wp.n_threads = nThreads;
    wp.print_progress = false;
    wp.print_realtime = false;
    wp.print_special = false;
    wp.print_timestamps = false;
    wp.translate = multilingual && translate == JNI_TRUE;
    wp.language = multilingual ? (language.empty() ? "auto" : language.c_str()) : "en";
    wp.detect_language = false;
    // Timestamps only earn their keep where the clip runs past one window and
    // has to be cut into segments.
    wp.no_timestamps = count < 16000 * 25;
    wp.suppress_blank = true;
    // "[Music]", "(laughs)", "♪": captions for sounds, never dictation.
    wp.suppress_nst = true;
    // One pass. The temperature fallback re-decodes a doubtful window up to
    // five times, and a phone pays for every one of them.
    wp.temperature_inc = 0.0f;
    // Without the fallback nothing else stops a decoder that has fallen into
    // repeating itself, so a window gets a token budget its speech could
    // plausibly fill: about 20 tokens a second, which is generous even for a
    // script whose letters take several byte-level tokens each.
    const int windowSeconds = std::min(count, 16000 * 30) / 16000 + 1;
    wp.max_tokens = std::clamp(32 + windowSeconds * 20, 64, 440);
    if (beam) {
        wp.beam_search.beam_size = beam_size;
    } else {
        wp.greedy.best_of = 1;
    }
    if (!promptText.empty()) {
        wp.initial_prompt = promptText.c_str();
        wp.carry_initial_prompt = true;
    }
    wp.logits_filter_callback = onLogits;
    wp.logits_filter_callback_user_data = s;
    wp.new_segment_callback = onSegment;
    wp.new_segment_callback_user_data = s;
    wp.abort_callback = onAbort;
    wp.abort_callback_user_data = s;

    const int rc = whisper_full(s->ctx, wp, pcm.data(), count);
    {
        // The next clip's preview starts empty, not on this clip's words.
        std::lock_guard<std::mutex> lock(s->partial_mutex);
        s->done.clear();
        s->current.clear();
        s->current_tokens = 0;
    }
    if (s->abort.load()) return nullptr;
    if (rc != 0) {
        throwJava(env, "Whisper could not transcribe this clip");
        return nullptr;
    }

    std::string out;
    const int lang = whisper_full_lang_id(s->ctx);
    out += lang >= 0 ? whisper_lang_str(lang) : (language.empty() ? "" : language.c_str());
    out += '\n';
    const int n = whisper_full_n_segments(s->ctx);
    for (int i = 0; i < n; ++i) {
        const char* text = whisper_full_get_segment_text(s->ctx, i);
        if (text) out += text;
    }
    return bytes(env, out);
}

/**
 * The model's text tokens, for Kotlin to choose which to suppress: for each
 * id from 0 up to end-of-text, two bytes of length (little-endian) and the
 * token's bytes. Byte-level tokens may hold half a character.
 */
extern "C" JNIEXPORT jbyteArray JNICALL
JNI_FN(nativeVocab)(JNIEnv* env, jclass, jlong handle) {
    auto* s = reinterpret_cast<Session*>(handle);
    if (!s || !s->ctx) return bytes(env, "");
    std::lock_guard<std::mutex> run(s->run_mutex);
    const whisper_token eot = whisper_token_eot(s->ctx);
    std::string out;
    for (whisper_token id = 0; id < eot; ++id) {
        const char* piece = whisper_token_to_str(s->ctx, id);
        const size_t n = piece ? std::min<size_t>(std::strlen(piece), 0xFFFF) : 0;
        out += static_cast<char>(n & 0xFF);
        out += static_cast<char>((n >> 8) & 0xFF);
        if (n) out.append(piece, n);
    }
    return bytes(env, out);
}

/**
 * The tokens the decoder may not pick from now on, by id; an empty array
 * lets it pick any. Ids outside the vocabulary are ignored. Waits for a
 * running transcription to finish.
 */
extern "C" JNIEXPORT void JNICALL
JNI_FN(nativeSetSuppressed)(JNIEnv* env, jclass, jlong handle, jintArray ids) {
    auto* s = reinterpret_cast<Session*>(handle);
    if (!s || !s->ctx) return;
    std::vector<whisper_token> next;
    const jsize n = ids ? env->GetArrayLength(ids) : 0;
    if (n > 0) {
        std::vector<jint> raw(static_cast<size_t>(n));
        env->GetIntArrayRegion(ids, 0, n, raw.data());
        const int vocab = whisper_n_vocab(s->ctx);
        next.reserve(raw.size());
        for (const jint id : raw) {
            if (id >= 0 && id < vocab) next.push_back(static_cast<whisper_token>(id));
        }
    }
    std::lock_guard<std::mutex> run(s->run_mutex);
    s->suppressed = std::move(next);
}

/** What has been decoded so far, as UTF-8 bytes; empty before the first token. */
extern "C" JNIEXPORT jbyteArray JNICALL
JNI_FN(nativePartial)(JNIEnv* env, jclass, jlong handle) {
    auto* s = reinterpret_cast<Session*>(handle);
    if (!s) return bytes(env, "");
    std::string text;
    {
        std::lock_guard<std::mutex> lock(s->partial_mutex);
        text = s->done + s->current;
    }
    return bytes(env, text);
}

/** Ends the running transcription at the next step; it returns null. */
extern "C" JNIEXPORT void JNICALL
JNI_FN(nativeAbort)(JNIEnv*, jclass, jlong handle) {
    auto* s = reinterpret_cast<Session*>(handle);
    if (s) s->abort = true;
}
