#include <jni.h>
#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#include "malnote_core.h"

JNIEXPORT jint JNICALL
Java_com_malnote_app_bridge_BloodNativeBridge_nativeCoreVersion(
    JNIEnv *env, jobject thiz) {
    (void)env;
    (void)thiz;
    blood_thread_enter();
    return (jint)malnote_core_version();
}

JNIEXPORT jint JNICALL
Java_com_malnote_app_bridge_BloodNativeBridge_nativeTimeOfDayFromHour(
    JNIEnv *env, jobject thiz, jint hour) {
    (void)env;
    (void)thiz;
    blood_thread_enter();
    return (jint)malnote_time_of_day_from_hour((int32_t)hour);
}

JNIEXPORT jdouble JNICALL
Java_com_malnote_app_bridge_BloodNativeBridge_nativeHaversineMeters(
    JNIEnv *env, jobject thiz, jdouble lat1, jdouble lon1, jdouble lat2, jdouble lon2) {
    (void)env;
    (void)thiz;
    blood_thread_enter();
    return (jdouble)malnote_haversine_meters((double)lat1, (double)lon1, (double)lat2, (double)lon2);
}

JNIEXPORT jboolean JNICALL
Java_com_malnote_app_bridge_BloodNativeBridge_nativeValidateApk(
    JNIEnv *env, jobject thiz, jlong actualBytes, jlong expectedBytes) {
    (void)env;
    (void)thiz;
    blood_thread_enter();
    return malnote_validate_apk((int64_t)actualBytes, (int64_t)expectedBytes) != 0
        ? JNI_TRUE
        : JNI_FALSE;
}

JNIEXPORT jlong JNICALL
Java_com_malnote_app_bridge_BloodNativeBridge_nativeComputeRate(
    JNIEnv *env, jobject thiz, jlong downloadedBytes, jlong elapsedMs) {
    (void)env;
    (void)thiz;
    blood_thread_enter();
    return (jlong)malnote_compute_rate((int64_t)downloadedBytes, (int64_t)elapsedMs);
}

JNIEXPORT jbyteArray JNICALL
Java_com_malnote_app_bridge_BloodNativeBridge_nativeDispatchJson(
    JNIEnv *env, jobject thiz, jbyteArray requestBytes) {
    (void)thiz;
    if (requestBytes == NULL) {
        return NULL;
    }
    blood_thread_enter();

    jsize reqLen = (*env)->GetArrayLength(env, requestBytes);
    jbyte *reqPtr = (*env)->GetByteArrayElements(env, requestBytes, NULL);
    if (reqPtr == NULL) {
        return NULL;
    }

    size_t cap = 65536;
    uint8_t *outBuf = (uint8_t *)malloc(cap);
    if (outBuf == NULL) {
        (*env)->ReleaseByteArrayElements(env, requestBytes, reqPtr, JNI_ABORT);
        return NULL;
    }

    int32_t res = malnote_dispatch_json((const uint8_t *)reqPtr, (size_t)reqLen, outBuf, cap);
    if (res < -1) {
        size_t needed = (size_t)(-res);
        uint8_t *grown = (uint8_t *)realloc(outBuf, needed);
        if (grown == NULL) {
            free(outBuf);
            (*env)->ReleaseByteArrayElements(env, requestBytes, reqPtr, JNI_ABORT);
            return NULL;
        }
        outBuf = grown;
        cap = needed;
        res = malnote_dispatch_json((const uint8_t *)reqPtr, (size_t)reqLen, outBuf, cap);
    }

    (*env)->ReleaseByteArrayElements(env, requestBytes, reqPtr, JNI_ABORT);

    if (res < 0) {
        free(outBuf);
        return NULL;
    }

    jbyteArray ret = (*env)->NewByteArray(env, (jsize)res);
    if (ret != NULL && res > 0) {
        (*env)->SetByteArrayRegion(env, ret, 0, (jsize)res, (const jbyte *)outBuf);
    }
    free(outBuf);
    return ret;
}
