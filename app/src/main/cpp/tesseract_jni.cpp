#include "jni_common.h"

#include <atomic>
#include <vector>

#if OT_HAS_TESSERACT
#include <tesseract/baseapi.h>
#include <leptonica/allheaders.h>
#endif

struct TessHandle {
#if OT_HAS_TESSERACT
    tesseract::TessBaseAPI* api = nullptr;
#endif
    std::atomic<bool> cancel{false};
};

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_translator_ocr_TesseractOcrEngine_nativeInit(JNIEnv* env, jclass, jstring dataPath,
                                                      jstring languages) {
#if OT_HAS_TESSERACT
    auto* h = new TessHandle();
    h->api = new tesseract::TessBaseAPI();
    std::string dp = ot::jstringToString(env, dataPath);
    std::string langs = ot::jstringToString(env, languages);
    if (h->api->Init(dp.c_str(), langs.c_str())) {
        delete h->api;
        delete h;
        ot::throwIllegalState(env, "TessBaseAPI::Init failed — check tessdata/");
        return 0;
    }
    return reinterpret_cast<jlong>(h);
#else
    ot::throwIllegalState(env,
        "Tesseract not linked. Enable OT_WITH_TESSERACT and vendor leptonica+tesseract");
    return 0;
#endif
}

JNIEXPORT void JNICALL
Java_com_translator_ocr_TesseractOcrEngine_nativeClose(JNIEnv*, jclass, jlong handle) {
    auto* h = reinterpret_cast<TessHandle*>(handle);
    if (!h) return;
#if OT_HAS_TESSERACT
    if (h->api) {
        h->api->End();
        delete h->api;
    }
#endif
    delete h;
}

JNIEXPORT void JNICALL
Java_com_translator_ocr_TesseractOcrEngine_nativeCancel(JNIEnv*, jclass, jlong handle) {
    auto* h = reinterpret_cast<TessHandle*>(handle);
    if (h) h->cancel.store(true);
}

JNIEXPORT jstring JNICALL
Java_com_translator_ocr_TesseractOcrEngine_nativeRecognize(JNIEnv* env, jclass, jlong handle,
                                                           jbyteArray imageBytes,
                                                           jstring languages) {
#if OT_HAS_TESSERACT
    auto* h = reinterpret_cast<TessHandle*>(handle);
    if (!h || !h->api) {
        return ot::toJString(env, "");
    }
    h->cancel.store(false);

    std::string langs = ot::jstringToString(env, languages);
    if (!langs.empty()) {
        h->api->Init(nullptr, langs.c_str());  // keep datapath from first Init when possible
    }

    jsize n = env->GetArrayLength(imageBytes);
    std::vector<unsigned char> bytes(static_cast<size_t>(n));
    env->GetByteArrayRegion(imageBytes, 0, n, reinterpret_cast<jbyte*>(bytes.data()));

    Pix* pix = pixReadMem(bytes.data(), bytes.size());
    if (!pix) {
        return ot::toJString(env, "");
    }
    h->api->SetImage(pix);
    char* outText = h->api->GetUTF8Text();
    pixDestroy(&pix);
    if (h->cancel.load()) {
        delete[] outText;
        return ot::toJString(env, "");
    }
    std::string text = outText ? outText : "";
    delete[] outText;
    return ot::toJString(env, text);
#else
    (void)handle;
    (void)imageBytes;
    (void)languages;
    return ot::toJString(env, "");
#endif
}

}  // extern "C"
