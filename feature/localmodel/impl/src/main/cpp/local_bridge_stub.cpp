#include <jni.h>

extern "C" int vivi_local_unavailable() {
    return 1;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_com_nexo_vivigpt_feature_localmodel_impl_LocalInferenceBridgeImpl_nativeIsEngineLinked(
    JNIEnv* /* env */,
    jobject /* thiz */
) {
    return JNI_FALSE;
}
