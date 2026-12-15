#include "jni_common.h"

#include <vector>

#if OT_HAS_SENTENCEPIECE
#include "sentencepiece_processor.h"
#endif

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_translator_tokenizer_SentencePiece_nativeLoad(JNIEnv* env, jclass, jstring modelPath) {
#if OT_HAS_SENTENCEPIECE
    auto* sp = new sentencepiece::SentencePieceProcessor();
    const auto status = sp->Load(ot::jstringToString(env, modelPath));
    if (!status.ok()) {
        delete sp;
        ot::throwIllegalState(env, status.ToString().c_str());
        return 0;
    }
    return reinterpret_cast<jlong>(sp);
#else
    ot::throwIllegalState(env,
        "SentencePiece not linked. Run tools/fetch_native_deps.sh and rebuild.");
    return 0;
#endif
}

JNIEXPORT void JNICALL
Java_com_translator_tokenizer_SentencePiece_nativeClose(JNIEnv*, jclass, jlong handle) {
#if OT_HAS_SENTENCEPIECE
    delete reinterpret_cast<sentencepiece::SentencePieceProcessor*>(handle);
#endif
}

JNIEXPORT jintArray JNICALL
Java_com_translator_tokenizer_SentencePiece_nativeEncode(JNIEnv* env, jclass, jlong handle,
                                                         jstring text) {
#if OT_HAS_SENTENCEPIECE
    auto* sp = reinterpret_cast<sentencepiece::SentencePieceProcessor*>(handle);
    std::vector<int> ids;
    sp->Encode(ot::jstringToString(env, text), &ids);
    jintArray out = env->NewIntArray(static_cast<jsize>(ids.size()));
    if (out != nullptr && !ids.empty()) {
        env->SetIntArrayRegion(out, 0, static_cast<jsize>(ids.size()),
                               reinterpret_cast<const jint*>(ids.data()));
    }
    return out;
#else
    return env->NewIntArray(0);
#endif
}

JNIEXPORT jstring JNICALL
Java_com_translator_tokenizer_SentencePiece_nativeDecode(JNIEnv* env, jclass, jlong handle,
                                                         jintArray ids) {
#if OT_HAS_SENTENCEPIECE
    auto* sp = reinterpret_cast<sentencepiece::SentencePieceProcessor*>(handle);
    jsize n = env->GetArrayLength(ids);
    std::vector<int> vec(static_cast<size_t>(n));
    if (n > 0) {
        env->GetIntArrayRegion(ids, 0, n, reinterpret_cast<jint*>(vec.data()));
    }
    std::string text;
    sp->Decode(vec, &text);
    return ot::toJString(env, text);
#else
    return ot::toJString(env, "");
#endif
}

JNIEXPORT jobjectArray JNICALL
Java_com_translator_tokenizer_SentencePiece_nativeEncodePieces(JNIEnv* env, jclass, jlong handle,
                                                               jstring text) {
#if OT_HAS_SENTENCEPIECE
    auto* sp = reinterpret_cast<sentencepiece::SentencePieceProcessor*>(handle);
    std::vector<std::string> pieces;
    sp->Encode(ot::jstringToString(env, text), &pieces);
    jclass stringClass = env->FindClass("java/lang/String");
    jobjectArray out = env->NewObjectArray(static_cast<jsize>(pieces.size()), stringClass, nullptr);
    for (jsize i = 0; i < static_cast<jsize>(pieces.size()); ++i) {
        env->SetObjectArrayElement(out, i, ot::toJString(env, pieces[static_cast<size_t>(i)]));
    }
    return out;
#else
    jclass stringClass = env->FindClass("java/lang/String");
    return env->NewObjectArray(0, stringClass, nullptr);
#endif
}

}  // extern "C"
