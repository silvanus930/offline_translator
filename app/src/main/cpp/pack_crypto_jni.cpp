#include "jni_common.h"

#include <cstring>
#include <string>
#include <vector>

#if __has_include("pack_key_obf.inc")
#include "pack_key_obf.inc"
#define OT_HAS_PACK_KEY 1
#else
#define OT_HAS_PACK_KEY 0
#endif

namespace {

constexpr const char* kExpectedPackage = "com.translator.offline";

bool packageAllowed(JNIEnv* env, jobject context) {
    if (context == nullptr) {
        return false;
    }
    jclass ctxCls = env->GetObjectClass(context);
    jmethodID mid = env->GetMethodID(ctxCls, "getPackageName", "()Ljava/lang/String;");
    if (mid == nullptr) {
        return false;
    }
    auto nameObj = (jstring)env->CallObjectMethod(context, mid);
    std::string name = ot::jstringToString(env, nameObj);
    return name == kExpectedPackage;
}

#if OT_HAS_PACK_KEY
std::vector<unsigned char> unlockKey() {
    std::vector<unsigned char> key(sizeof(OT_PACK_KEY_OBF));
    for (size_t i = 0; i < key.size(); ++i) {
        key[i] = static_cast<unsigned char>(OT_PACK_KEY_OBF[i] ^ OT_PACK_KEY_MASK[i % 16]);
    }
    return key;
}
#endif

}  // namespace

extern "C" {

JNIEXPORT jbyteArray JNICALL
Java_com_translator_security_ModelPackCrypto_nativeUnlockKey(JNIEnv* env, jclass, jobject context) {
#if !OT_HAS_PACK_KEY
    ot::throwIllegalState(env, "pack_key_obf.inc missing — run tools/encrypt_model_pack.py");
    return nullptr;
#else
    if (!packageAllowed(env, context)) {
        ot::throwIllegalState(env, "Model pack key locked: wrong application id");
        return nullptr;
    }
    auto key = unlockKey();
    jbyteArray out = env->NewByteArray(static_cast<jsize>(key.size()));
    if (out == nullptr) {
        return nullptr;
    }
    env->SetByteArrayRegion(out, 0, static_cast<jsize>(key.size()),
                            reinterpret_cast<const jbyte*>(key.data()));
    return out;
#endif
}

JNIEXPORT jstring JNICALL
Java_com_translator_security_ModelPackCrypto_nativePackId(JNIEnv* env, jclass) {
#if OT_HAS_PACK_KEY
    return ot::toJString(env, OT_PACK_ID);
#else
    return ot::toJString(env, "");
#endif
}

}  // extern "C"
