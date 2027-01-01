#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include "whisper.h"

JNIEXPORT jlong JNICALL
Java_com_malnote_app_audio_WhisperCppBridge_nativeInitContext(
    JNIEnv *env, jobject thiz, jstring modelPath) {
    (void)thiz;
    if (modelPath == NULL) return 0L;
    const char *path = (*env)->GetStringUTFChars(env, modelPath, NULL);
    if (path == NULL) return 0L;

    struct whisper_context_params cparams = whisper_context_default_params();
    cparams.use_gpu = false;
    struct whisper_context *ctx = whisper_init_from_file_with_params(path, cparams);
    (*env)->ReleaseStringUTFChars(env, modelPath, path);
    return (jlong)(intptr_t)ctx;
}

JNIEXPORT void JNICALL
Java_com_malnote_app_audio_WhisperCppBridge_nativeFreeContext(
    JNIEnv *env, jobject thiz, jlong ctxPtr) {
    (void)env;
    (void)thiz;
    struct whisper_context *ctx = (struct whisper_context *)(intptr_t)ctxPtr;
    if (ctx != NULL) {
        whisper_free(ctx);
    }
}

JNIEXPORT jobjectArray JNICALL
Java_com_malnote_app_audio_WhisperCppBridge_nativeTranscribeKorean(
    JNIEnv *env, jobject thiz, jlong ctxPtr, jfloatArray samplesArr, jint numThreads) {
    (void)thiz;
    struct whisper_context *ctx = (struct whisper_context *)(intptr_t)ctxPtr;
    if (ctx == NULL || samplesArr == NULL) return NULL;

    jsize n_samples = (*env)->GetArrayLength(env, samplesArr);
    jfloat *samples = (*env)->GetFloatArrayElements(env, samplesArr, NULL);
    if (samples == NULL || n_samples <= 0) {
        if (samples != NULL) (*env)->ReleaseFloatArrayElements(env, samplesArr, samples, JNI_ABORT);
        return NULL;
    }

    struct whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = (numThreads > 0) ? (int)numThreads : 4;
    params.language = "ko";
    params.translate = false;
    params.print_progress = false;
    params.print_special = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    params.single_segment = false;
    params.no_context = false;
    params.token_timestamps = false;

    int rc = whisper_full(ctx, params, samples, (int)n_samples);
    (*env)->ReleaseFloatArrayElements(env, samplesArr, samples, JNI_ABORT);

    if (rc != 0) {
        return NULL;
    }

    int n_seg = whisper_full_n_segments(ctx);
    jclass strClass = (*env)->FindClass(env, "java/lang/String");
    jobjectArray result = (*env)->NewObjectArray(env, n_seg, strClass, NULL);
    if (result == NULL) return NULL;

    for (int i = 0; i < n_seg; i++) {
        int64_t t0_ms = whisper_full_get_segment_t0(ctx, i) * 10LL;
        int64_t t1_ms = whisper_full_get_segment_t1(ctx, i) * 10LL;
        const char *text = whisper_full_get_segment_text(ctx, i);
        if (text == NULL) text = "";

        size_t buf_len = strlen(text) + 64;
        char *buf = (char *)malloc(buf_len);
        if (buf != NULL) {
            snprintf(buf, buf_len, "%lld|%lld|%s", (long long)t0_ms, (long long)t1_ms, text);
            jstring jstr = (*env)->NewStringUTF(env, buf);
            (*env)->SetObjectArrayElement(env, result, i, jstr);
            (*env)->DeleteLocalRef(env, jstr);
            free(buf);
        }
    }
    return result;
}
