#include "jni_common.h"

#include <atomic>
#include <vector>

#if OT_HAS_WHISPER
#include "whisper.h"
#endif

struct WhisperHandle {
#if OT_HAS_WHISPER
    whisper_context* ctx = nullptr;
#endif
    std::atomic<bool> cancel{false};
};

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_translator_speech_WhisperSttEngine_nativeInit(JNIEnv* env, jclass, jstring modelPath) {
#if OT_HAS_WHISPER
    auto* h = new WhisperHandle();
    whisper_context_params cparams = whisper_context_default_params();
    h->ctx = whisper_init_from_file_with_params(ot::jstringToString(env, modelPath).c_str(), cparams);
    if (h->ctx == nullptr) {
        delete h;
        ot::throwIllegalState(env, "whisper_init_from_file failed");
        return 0;
    }
    return reinterpret_cast<jlong>(h);
#else
    ot::throwIllegalState(env, "whisper.cpp not linked. Vendor cpp/third_party/whisper.cpp");
    return 0;
#endif
}

JNIEXPORT void JNICALL
Java_com_translator_speech_WhisperSttEngine_nativeClose(JNIEnv*, jclass, jlong handle) {
    auto* h = reinterpret_cast<WhisperHandle*>(handle);
    if (h == nullptr) {
        return;
    }
#if OT_HAS_WHISPER
    if (h->ctx) {
        whisper_free(h->ctx);
    }
#endif
    delete h;
}

JNIEXPORT void JNICALL
Java_com_translator_speech_WhisperSttEngine_nativeCancel(JNIEnv*, jclass, jlong handle) {
    auto* h = reinterpret_cast<WhisperHandle*>(handle);
    if (h) {
        h->cancel.store(true);
    }
}

JNIEXPORT jstring JNICALL
Java_com_translator_speech_WhisperSttEngine_nativeTranscribe(JNIEnv* env, jclass, jlong handle,
                                                             jshortArray pcm, jint sampleRate,
                                                             jstring language) {
#if OT_HAS_WHISPER
    auto* h = reinterpret_cast<WhisperHandle*>(handle);
    if (h == nullptr || h->ctx == nullptr) {
        return ot::toJString(env, "");
    }
    h->cancel.store(false);

    jsize n = env->GetArrayLength(pcm);
    std::vector<jshort> pcm16(static_cast<size_t>(n));
    env->GetShortArrayRegion(pcm, 0, n, pcm16.data());

    std::vector<float> mono(static_cast<size_t>(n));
    for (jsize i = 0; i < n; ++i) {
        mono[static_cast<size_t>(i)] = pcm16[static_cast<size_t>(i)] / 32768.0f;
    }

    // Resample hint: whisper expects 16 kHz. If not, caller should convert in Java.
    if (sampleRate != 16000) {
        // Simple nearest-neighbor resample to 16k
        const double ratio = 16000.0 / static_cast<double>(sampleRate);
        const size_t outN = static_cast<size_t>(mono.size() * ratio);
        std::vector<float> rs(outN);
        for (size_t i = 0; i < outN; ++i) {
            size_t src = static_cast<size_t>(i / ratio);
            if (src >= mono.size()) src = mono.size() - 1;
            rs[i] = mono[src];
        }
        mono.swap(rs);
    }

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.print_progress = false;
    params.print_special = false;
    params.print_realtime = false;
    params.translate = false;
    params.no_timestamps = true;
    params.single_segment = true;
    params.language = nullptr;
    std::string lang = ot::jstringToString(env, language);
    if (!lang.empty() && lang != "auto") {
        params.language = lang.c_str();
    }

    if (whisper_full(h->ctx, params, mono.data(), static_cast<int>(mono.size())) != 0) {
        return ot::toJString(env, "");
    }
    if (h->cancel.load()) {
        return ot::toJString(env, "");
    }

    std::string text;
    const int nSeg = whisper_full_n_segments(h->ctx);
    for (int i = 0; i < nSeg; ++i) {
        const char* seg = whisper_full_get_segment_text(h->ctx, i);
        if (seg) {
            text += seg;
        }
    }
    return ot::toJString(env, text);
#else
    (void)handle;
    (void)pcm;
    (void)sampleRate;
    (void)language;
    return ot::toJString(env, "");
#endif
}

}  // extern "C"
