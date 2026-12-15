#include "jni_common.h"

#include <cstring>
#include <fstream>
#include <string>
#include <vector>

#if OT_HAS_SHERPA
#include "sherpa-onnx/c-api/c-api.h"
#endif

struct SherpaHandle {
#if OT_HAS_SHERPA
    SherpaOnnxOfflineTts* tts = nullptr;
#endif
    int sampleRate = 22050;
};

#if OT_HAS_SHERPA
static bool fileExists(const std::string& path) {
    std::ifstream f(path.c_str());
    return f.good();
}

static SherpaOnnxOfflineTts* createTtsFromDir(const std::string& dir) {
    SherpaOnnxOfflineTtsConfig config;
    memset(&config, 0, sizeof(config));
    config.model.num_threads = 2;
    config.model.debug = 0;
    config.max_num_sentences = 2;

    // Keep path strings alive for the Create call.
    static thread_local std::string modelPath;
    static thread_local std::string tokensPath;
    static thread_local std::string dataDir;
    static thread_local std::string lexiconPath;
    static thread_local std::string voicesPath;

    modelPath = dir + "/model.onnx";
    if (!fileExists(modelPath)) {
        // Fall back to first *.onnx in directory (non-recursive simple names).
        modelPath = dir + "/en_US-lessac-medium.onnx";
        if (!fileExists(modelPath)) {
            modelPath = dir + "/vits-hf-zh-jp-zomehwh.onnx";
        }
    }
    tokensPath = dir + "/tokens.txt";
    dataDir = dir + "/espeak-ng-data";
    lexiconPath = dir + "/lexicon.txt";
    voicesPath = dir + "/voices.bin";

    // Prefer Kokoro when voices.bin is present.
    if (fileExists(voicesPath) && fileExists(modelPath) && fileExists(tokensPath)) {
        config.model.kokoro.model = modelPath.c_str();
        config.model.kokoro.voices = voicesPath.c_str();
        config.model.kokoro.tokens = tokensPath.c_str();
        if (fileExists(dataDir)) {
            config.model.kokoro.data_dir = dataDir.c_str();
        }
        if (fileExists(lexiconPath)) {
            config.model.kokoro.lexicon = lexiconPath.c_str();
        }
        config.model.kokoro.length_scale = 1.0f;
        return SherpaOnnxCreateOfflineTts(&config);
    }

    // VITS / Piper
    config.model.vits.model = modelPath.c_str();
    config.model.vits.tokens = tokensPath.c_str();
    if (fileExists(dataDir)) {
        config.model.vits.data_dir = dataDir.c_str();
    }
    if (fileExists(lexiconPath)) {
        config.model.vits.lexicon = lexiconPath.c_str();
    }
    return SherpaOnnxCreateOfflineTts(&config);
}
#endif

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_translator_speech_SherpaTtsEngine_nativeInit(JNIEnv* env, jclass, jstring modelDir) {
#if OT_HAS_SHERPA
    auto* h = new SherpaHandle();
    std::string dir = ot::jstringToString(env, modelDir);
    h->tts = createTtsFromDir(dir);
    if (h->tts == nullptr) {
        delete h;
        ot::throwIllegalState(env, "SherpaOnnxCreateOfflineTts failed — check voice files");
        return 0;
    }
    h->sampleRate = SherpaOnnxOfflineTtsSampleRate(h->tts);
    return reinterpret_cast<jlong>(h);
#else
    ot::throwIllegalState(env,
        "sherpa-onnx TTS not linked. Enable OT_WITH_SHERPA_TTS and vendor third_party/sherpa-onnx");
    return 0;
#endif
}

JNIEXPORT void JNICALL
Java_com_translator_speech_SherpaTtsEngine_nativeClose(JNIEnv*, jclass, jlong handle) {
    auto* h = reinterpret_cast<SherpaHandle*>(handle);
    if (!h) return;
#if OT_HAS_SHERPA
    if (h->tts) {
        SherpaOnnxDestroyOfflineTts(h->tts);
    }
#endif
    delete h;
}

JNIEXPORT void JNICALL
Java_com_translator_speech_SherpaTtsEngine_nativeStop(JNIEnv*, jclass, jlong) {
}

JNIEXPORT jfloatArray JNICALL
Java_com_translator_speech_SherpaTtsEngine_nativeSynthesize(JNIEnv* env, jclass, jlong handle,
                                                            jstring text) {
#if OT_HAS_SHERPA
    auto* h = reinterpret_cast<SherpaHandle*>(handle);
    if (!h || !h->tts) {
        return env->NewFloatArray(0);
    }
    const SherpaOnnxGeneratedAudio* audio =
            SherpaOnnxOfflineTtsGenerate(h->tts, ot::jstringToString(env, text).c_str(), 0, 1.0f);
    if (!audio || audio->n <= 0) {
        if (audio) {
            SherpaOnnxDestroyOfflineTtsGeneratedAudio(audio);
        }
        return env->NewFloatArray(0);
    }
    jfloatArray out = env->NewFloatArray(audio->n);
    env->SetFloatArrayRegion(out, 0, audio->n, audio->samples);
    SherpaOnnxDestroyOfflineTtsGeneratedAudio(audio);
    return out;
#else
    (void)handle;
    (void)text;
    return env->NewFloatArray(0);
#endif
}

JNIEXPORT jint JNICALL
Java_com_translator_speech_SherpaTtsEngine_nativeSampleRate(JNIEnv*, jclass, jlong handle) {
    auto* h = reinterpret_cast<SherpaHandle*>(handle);
    return h ? h->sampleRate : 22050;
}

}  // extern "C"
