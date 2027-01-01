/*
 * Voice Easy JNI bridge for Telegram TinyASR (dkaraush/tinyasr)
 * Pinned commit: c2e03f26442ab2e4b9e14c3919a85eede2f86d84
 * C API version: 10 (include/tinyasr.h, include/tinylid.h)
 *
 * Audio requirement: mono float PCM, 16,000 Hz, normalized to [-1.0, 1.0].
 * Memory ownership:
 * - Opaque pointers (tinyasr_models*, tinyasr_session*, tinyasr_file*, TinylidModel*)
 *   are stored as jlong handles owned by Kotlin TinyAsrNativeEngine.
 * - Returned const char* pointers are owned by the C object and copied immediately
 *   into new Java Strings via NewStringUTF before returning.
 * - Thread safety: TinyAsrNativeEngine serializes calls per session/file handle
 *   on a dedicated single-thread inference dispatcher.
 */

#define _GNU_SOURCE
#include <android/log.h>
#include <jni.h>
#include <sched.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>

#include "tinyasr.h"
#include "tinylid.h"

#define LOG_TAG "VoiceEasyTinyASR"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

static double monotonic_clock_seconds(void) {
    struct timespec ts;
    if (clock_gettime(CLOCK_MONOTONIC, &ts) != 0) {
        return 0.0;
    }
    return (double)ts.tv_sec + (double)ts.tv_nsec * 1e-9;
}

/*
 * Pin the calling inference thread to the device's fastest CPU cluster
 * (recommended in include/tinyasr.h). Safely degrades to no-op on devices
 * where cpu_capacity is unavailable or all cores share equal capacity
 * (e.g., MediaTek MT6765).
 */
static int pin_to_big_cores(void) {
    int cap[CPU_SETSIZE];
    int n = 0;
    int max_cap = 0;
    int min_cap = 0x7fffffff;
    int big = 0;

    for (; n < CPU_SETSIZE; n++) {
        char path[64];
        snprintf(path, sizeof(path), "/sys/devices/system/cpu/cpu%d/cpu_capacity", n);
        FILE *f = fopen(path, "r");
        if (f == NULL) {
            break;
        }
        if (fscanf(f, "%d", &cap[n]) != 1) {
            cap[n] = 0;
        }
        fclose(f);
        if (cap[n] > max_cap) max_cap = cap[n];
        if (cap[n] > 0 && cap[n] < min_cap) min_cap = cap[n];
    }

    if (n == 0 || max_cap <= 0 || max_cap == min_cap) {
        return 0;
    }

    cpu_set_t set;
    CPU_ZERO(&set);
    for (int i = 0; i < n; i++) {
        if (cap[i] * 10 >= max_cap * 9) {
            CPU_SET(i, &set);
            big++;
        }
    }

    if (big > 0) {
        if (sched_setaffinity(0, sizeof(set), &set) != 0) {
            return 0;
        }
    }
    return big;
}

static uint8_t *read_entire_file(const char *path, size_t *out_len) {
    if (path == NULL || out_len == NULL) return NULL;
    *out_len = 0;
    FILE *f = fopen(path, "rb");
    if (f == NULL) return NULL;
    if (fseek(f, 0, SEEK_END) != 0) {
        fclose(f);
        return NULL;
    }
    long sz = ftell(f);
    if (sz <= 0) {
        fclose(f);
        return NULL;
    }
    rewind(f);
    uint8_t *buf = (uint8_t *)malloc((size_t)sz);
    if (buf == NULL) {
        fclose(f);
        return NULL;
    }
    size_t read_bytes = fread(buf, 1, (size_t)sz, f);
    fclose(f);
    if (read_bytes != (size_t)sz) {
        free(buf);
        return NULL;
    }
    *out_len = read_bytes;
    return buf;
}

static void throw_runtime_exception(JNIEnv *env, const char *msg) {
    jclass cls = (*env)->FindClass(env, "java/lang/RuntimeException");
    if (cls != NULL) {
        (*env)->ThrowNew(env, cls, msg != NULL ? msg : "TinyASR native error");
    }
}

JNIEXPORT jint JNICALL
Java_com_example_core_nativeengine_TinyAsrJniBridge_nativeVersion(JNIEnv *env, jclass clazz) {
    return (jint)tinyasr_version();
}

JNIEXPORT jint JNICALL
Java_com_example_core_nativeengine_TinyAsrJniBridge_nativePinBigCores(JNIEnv *env, jclass clazz) {
    return (jint)pin_to_big_cores();
}

JNIEXPORT jlong JNICALL
Java_com_example_core_nativeengine_TinyAsrJniBridge_nativeLoadModel(
    JNIEnv *env,
    jclass clazz,
    jstring asrPath,
    jstring vadPath,
    jstring paraPath,
    jint threads
) {
    if (asrPath == NULL || vadPath == NULL) {
        throw_runtime_exception(env, "ASR or VAD model path is null");
        return 0;
    }

    const char *c_asr = (*env)->GetStringUTFChars(env, asrPath, NULL);
    const char *c_vad = (*env)->GetStringUTFChars(env, vadPath, NULL);
    if (c_asr == NULL || c_vad == NULL) {
        if (c_asr != NULL) (*env)->ReleaseStringUTFChars(env, asrPath, c_asr);
        if (c_vad != NULL) (*env)->ReleaseStringUTFChars(env, vadPath, c_vad);
        throw_runtime_exception(env, "Failed to read UTF-8 model path");
        return 0;
    }

    char err[512];
    err[0] = '\0';

    tinyasr_models *models = tinyasr_load_file(c_asr, c_vad, err, sizeof(err));
    (*env)->ReleaseStringUTFChars(env, asrPath, c_asr);
    (*env)->ReleaseStringUTFChars(env, vadPath, c_vad);

    if (models == NULL) {
        LOGE("tinyasr_load_file failed: %s", err[0] ? err : "unknown error");
        throw_runtime_exception(env, err[0] ? err : "tinyasr_load_file failed");
        return 0;
    }

    if (paraPath != NULL) {
        const char *c_para = (*env)->GetStringUTFChars(env, paraPath, NULL);
        if (c_para != NULL && c_para[0] != '\0') {
            err[0] = '\0';
            int ok = tinyasr_set_para_file(models, c_para, err, sizeof(err));
            if (!ok) {
                LOGE("tinyasr_set_para_file warning: %s", err[0] ? err : "failed");
            }
        }
        if (c_para != NULL) {
            (*env)->ReleaseStringUTFChars(env, paraPath, c_para);
        }
    }

    uint32_t safe_threads = threads > 0 ? (uint32_t)threads : 1u;
    if (safe_threads > 4u) safe_threads = 4u;
    tinyasr_set_threads(models, safe_threads);

    LOGI("Loaded TinyASR model (version=%u, langs=%u, chunk_ms=%u, threads=%u)",
         tinyasr_version(),
         tinyasr_lang_count(models),
         tinyasr_chunk_ms(models),
         safe_threads);

    return (jlong)(intptr_t)models;
}

JNIEXPORT void JNICALL
Java_com_example_core_nativeengine_TinyAsrJniBridge_nativeFreeModel(
    JNIEnv *env,
    jclass clazz,
    jlong modelHandle
) {
    tinyasr_models *models = (tinyasr_models *)(intptr_t)modelHandle;
    if (models != NULL) {
        tinyasr_free(models);
    }
}

JNIEXPORT jint JNICALL
Java_com_example_core_nativeengine_TinyAsrJniBridge_nativeChunkMs(
    JNIEnv *env,
    jclass clazz,
    jlong modelHandle
) {
    const tinyasr_models *models = (const tinyasr_models *)(intptr_t)modelHandle;
    return (jint)tinyasr_chunk_ms(models);
}

JNIEXPORT jobjectArray JNICALL
Java_com_example_core_nativeengine_TinyAsrJniBridge_nativeGetLanguages(
    JNIEnv *env,
    jclass clazz,
    jlong modelHandle
) {
    const tinyasr_models *models = (const tinyasr_models *)(intptr_t)modelHandle;
    uint32_t count = tinyasr_lang_count(models);
    jclass stringCls = (*env)->FindClass(env, "java/lang/String");
    if (stringCls == NULL) return NULL;

    jobjectArray arr = (*env)->NewObjectArray(env, (jsize)count, stringCls, NULL);
    if (arr == NULL) return NULL;

    for (uint32_t i = 0; i < count; i++) {
        const char *code = tinyasr_lang(models, i);
        if (code != NULL) {
            jstring s = (*env)->NewStringUTF(env, code);
            (*env)->SetObjectArrayElement(env, arr, (jsize)i, s);
            (*env)->DeleteLocalRef(env, s);
        }
    }
    return arr;
}

JNIEXPORT void JNICALL
Java_com_example_core_nativeengine_TinyAsrJniBridge_nativeSetThreads(
    JNIEnv *env,
    jclass clazz,
    jlong modelHandle,
    jint threads
) {
    tinyasr_models *models = (tinyasr_models *)(intptr_t)modelHandle;
    if (models == NULL) return;
    uint32_t safe_threads = threads > 0 ? (uint32_t)threads : 1u;
    if (safe_threads > 4u) safe_threads = 4u;
    tinyasr_set_threads(models, safe_threads);
}

JNIEXPORT jlong JNICALL
Java_com_example_core_nativeengine_TinyAsrJniBridge_nativeSessionNew(
    JNIEnv *env,
    jclass clazz,
    jlong modelHandle,
    jstring lang,
    jint beam,
    jint lowCpu
) {
    const tinyasr_models *models = (const tinyasr_models *)(intptr_t)modelHandle;
    if (models == NULL || lang == NULL) {
        throw_runtime_exception(env, "Model handle or language is null");
        return 0;
    }

    const char *c_lang = (*env)->GetStringUTFChars(env, lang, NULL);
    if (c_lang == NULL) {
        throw_runtime_exception(env, "Failed to read language code");
        return 0;
    }

    char err[512];
    err[0] = '\0';

    tinyasr_session *session = tinyasr_session_new(
        models,
        c_lang,
        monotonic_clock_seconds,
        (uint32_t)(beam < 0 ? 0 : beam),
        lowCpu ? 1 : 0,
        err,
        sizeof(err)
    );
    (*env)->ReleaseStringUTFChars(env, lang, c_lang);

    if (session == NULL) {
        LOGE("tinyasr_session_new failed: %s", err[0] ? err : "unknown error");
        throw_runtime_exception(env, err[0] ? err : "tinyasr_session_new failed");
        return 0;
    }

    return (jlong)(intptr_t)session;
}

JNIEXPORT jstring JNICALL
Java_com_example_core_nativeengine_TinyAsrJniBridge_nativeSessionPush(
    JNIEnv *env,
    jclass clazz,
    jlong sessionHandle,
    jfloatArray pcm,
    jint length
) {
    tinyasr_session *session = (tinyasr_session *)(intptr_t)sessionHandle;
    if (session == NULL || pcm == NULL || length <= 0) {
        return (*env)->NewStringUTF(env, "[]");
    }

    jsize array_len = (*env)->GetArrayLength(env, pcm);
    jsize safe_len = length < array_len ? length : array_len;
    if (safe_len <= 0) {
        return (*env)->NewStringUTF(env, "[]");
    }

    jfloat *samples = (*env)->GetFloatArrayElements(env, pcm, NULL);
    if (samples == NULL) {
        return (*env)->NewStringUTF(env, "[]");
    }

    const char *json = tinyasr_session_push(session, samples, (size_t)safe_len);
    (*env)->ReleaseFloatArrayElements(env, pcm, samples, JNI_ABORT);

    if (json == NULL) {
        return (*env)->NewStringUTF(env, "[]");
    }
    return (*env)->NewStringUTF(env, json);
}

JNIEXPORT jstring JNICALL
Java_com_example_core_nativeengine_TinyAsrJniBridge_nativeSessionFinish(
    JNIEnv *env,
    jclass clazz,
    jlong sessionHandle
) {
    tinyasr_session *session = (tinyasr_session *)(intptr_t)sessionHandle;
    if (session == NULL) {
        return (*env)->NewStringUTF(env, "[]");
    }
    const char *json = tinyasr_session_finish(session);
    if (json == NULL) {
        return (*env)->NewStringUTF(env, "[]");
    }
    return (*env)->NewStringUTF(env, json);
}

JNIEXPORT void JNICALL
Java_com_example_core_nativeengine_TinyAsrJniBridge_nativeSessionFree(
    JNIEnv *env,
    jclass clazz,
    jlong sessionHandle
) {
    tinyasr_session *session = (tinyasr_session *)(intptr_t)sessionHandle;
    if (session != NULL) {
        tinyasr_session_free(session);
    }
}

/* --- TinyLID (spoken language identification) --- */

JNIEXPORT jlong JNICALL
Java_com_example_core_nativeengine_TinyAsrJniBridge_nativeLidLoad(
    JNIEnv *env,
    jclass clazz,
    jstring lidPath,
    jstring vadPath,
    jint threads
) {
    if (lidPath == NULL) return 0;
    const char *c_lid = (*env)->GetStringUTFChars(env, lidPath, NULL);
    if (c_lid == NULL) return 0;

    size_t lid_len = 0;
    uint8_t *lid_buf = read_entire_file(c_lid, &lid_len);
    (*env)->ReleaseStringUTFChars(env, lidPath, c_lid);
    if (lid_buf == NULL) return 0;

    TinylidModel *lid = tinylid_load(lid_buf, lid_len);
    free(lid_buf);
    if (lid == NULL) return 0;

    if (vadPath != NULL) {
        const char *c_vad = (*env)->GetStringUTFChars(env, vadPath, NULL);
        if (c_vad != NULL) {
            size_t vad_len = 0;
            uint8_t *vad_buf = read_entire_file(c_vad, &vad_len);
            (*env)->ReleaseStringUTFChars(env, vadPath, c_vad);
            if (vad_buf != NULL) {
                tinylid_set_vad(lid, vad_buf, vad_len);
                free(vad_buf);
            }
        }
    }

    uint32_t safe_threads = threads > 0 ? (uint32_t)threads : 1u;
    if (safe_threads > 4u) safe_threads = 4u;
    tinylid_set_threads(lid, safe_threads);
    return (jlong)(intptr_t)lid;
}

JNIEXPORT jstring JNICALL
Java_com_example_core_nativeengine_TinyAsrJniBridge_nativeLidDetect(
    JNIEnv *env,
    jclass clazz,
    jlong lidHandle,
    jfloatArray pcm,
    jint length,
    jstring candidates
) {
    TinylidModel *lid = (TinylidModel *)(intptr_t)lidHandle;
    if (lid == NULL || pcm == NULL || length <= 0) {
        return NULL;
    }

    jsize array_len = (*env)->GetArrayLength(env, pcm);
    jsize safe_len = length < array_len ? length : array_len;
    if (safe_len <= 0) {
        return NULL;
    }

    jfloat *samples = (*env)->GetFloatArrayElements(env, pcm, NULL);
    if (samples == NULL) return NULL;

    const char *c_cand = candidates != NULL ? (*env)->GetStringUTFChars(env, candidates, NULL) : NULL;
    char lang_out[32];
    lang_out[0] = '\0';
    float prob = 0.0f;

    int32_t rc = tinylid_detect(lid, samples, (size_t)safe_len, c_cand, lang_out, sizeof(lang_out), &prob);
    (*env)->ReleaseFloatArrayElements(env, pcm, samples, JNI_ABORT);
    if (c_cand != NULL) (*env)->ReleaseStringUTFChars(env, candidates, c_cand);

    if (rc != 1 || lang_out[0] == '\0') {
        return NULL;
    }

    char result[64];
    snprintf(result, sizeof(result), "%s:%.4f", lang_out, prob);
    return (*env)->NewStringUTF(env, result);
}

JNIEXPORT void JNICALL
Java_com_example_core_nativeengine_TinyAsrJniBridge_nativeLidFree(
    JNIEnv *env,
    jclass clazz,
    jlong lidHandle
) {
    TinylidModel *lid = (TinylidModel *)(intptr_t)lidHandle;
    if (lid != NULL) {
        tinylid_free(lid);
    }
}
