#include "jni_common.h"

// Shared JNI helpers live in the header as inline functions.
// This translation unit exists so the shared library always has at least one non-header object.
extern "C" jint JNI_OnLoad(JavaVM* /*vm*/, void* /*reserved*/) {
    return JNI_VERSION_1_6;
}
