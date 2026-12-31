/*
 * JNI layer between com.hesab.app.stt.SpeechLibrary and the TinyASR C API
 * (https://github.com/dkaraush/tinyasr, Apache-2.0).
 *
 * Gradle does not build this file. After changing it, rebuild the bundled library. With TINYASR set to a
 * tinyasr checkout built by `cargo build --release --lib --target aarch64-linux-android`:
 *
 *   aarch64-linux-android26-clang -std=c11 -Wall -Wextra -O2 -fPIC -fvisibility=hidden -shared -s \
 *     -Wl,-soname,libtinyasr_jni.so -Wl,-z,max-page-size=16384 -Wl,--exclude-libs,ALL -Wl,--gc-sections \
 *     -I $TINYASR/include native/tinyasr_jni.c \
 *     $TINYASR/target/aarch64-linux-android/release/libtinyasr.a -llog -lm -ldl \
 *     -o app/src/main/jniLibs/arm64-v8a/libtinyasr_jni.so
 */
#define _GNU_SOURCE
#include <jni.h>
#include <sched.h>
#include <stdint.h>
#include <string.h>

#include "tinyasr.h"

#define UNUSED __attribute__((unused))

static void throw_illegal_state(JNIEnv *env, const char *reason) {
  jclass type = (*env)->FindClass(env, "java/lang/IllegalStateException");
  if (type != NULL) (*env)->ThrowNew(env, type, reason);
}

/* JSON goes to Kotlin as plain UTF-8 bytes: NewStringUTF expects Java's own variant of UTF-8. */
static jbyteArray to_bytes(JNIEnv *env, const char *json) {
  const jsize length = json == NULL ? 0 : (jsize)strlen(json);
  jbyteArray result = (*env)->NewByteArray(env, length);
  if (result != NULL && length > 0) {
    (*env)->SetByteArrayRegion(env, result, 0, length, (const jbyte *)json);
  }
  return result;
}

/* Restricts the calling thread to the cores set in the mask. Threads it starts later inherit this. */
static jboolean use_cores(JNIEnv *env UNUSED, jobject self UNUSED, jlong mask) {
  cpu_set_t cores;
  CPU_ZERO(&cores);
  for (int core = 0; core < 64; core++) {
    if (((uint64_t)mask >> core) & 1) CPU_SET(core, &cores);
  }
  return sched_setaffinity(0, sizeof cores, &cores) == 0 ? JNI_TRUE : JNI_FALSE;
}

static jlong load_models(JNIEnv *env, jobject self UNUSED, jstring speech_model, jstring vad_model,
                         jint threads) {
  tinyasr_models *models = NULL;
  char reason[256] = "";
  const char *speech_path = (*env)->GetStringUTFChars(env, speech_model, NULL);
  if (speech_path == NULL) return 0;
  const char *vad_path = (*env)->GetStringUTFChars(env, vad_model, NULL);
  if (vad_path != NULL) {
    models = tinyasr_load_file(speech_path, vad_path, reason, sizeof reason);
    (*env)->ReleaseStringUTFChars(env, vad_model, vad_path);
    if (models == NULL) throw_illegal_state(env, reason);
  }
  (*env)->ReleaseStringUTFChars(env, speech_model, speech_path);
  if (models != NULL) tinyasr_set_threads(models, (uint32_t)threads);
  return (jlong)(intptr_t)models;
}

static jlong open_session(JNIEnv *env, jobject self UNUSED, jlong models, jstring language,
                          jstring likely_words, jfloat likely_words_score) {
  char reason[256] = "";
  const char *code = (*env)->GetStringUTFChars(env, language, NULL);
  if (code == NULL) return 0;
  /* No clock and beam 0: the library's own clock and its default beam width. */
  tinyasr_session *session = tinyasr_session_new((const tinyasr_models *)(intptr_t)models, code, NULL,
                                                 0, 0, reason, sizeof reason);
  (*env)->ReleaseStringUTFChars(env, language, code);
  if (session == NULL) {
    throw_illegal_state(env, reason);
    return 0;
  }
  const char *words = (*env)->GetStringUTFChars(env, likely_words, NULL);
  if (words == NULL) {
    tinyasr_session_free(session);
    return 0;
  }
  tinyasr_session_set_context(session, words, NULL, NULL, likely_words_score);
  (*env)->ReleaseStringUTFChars(env, likely_words, words);
  return (jlong)(intptr_t)session;
}

static jbyteArray feed(JNIEnv *env, jobject self UNUSED, jlong session, jfloatArray samples) {
  const jsize count = (*env)->GetArrayLength(env, samples);
  jfloat *audio = (*env)->GetFloatArrayElements(env, samples, NULL);
  if (audio == NULL) return NULL;
  const char *json = tinyasr_session_push((tinyasr_session *)(intptr_t)session, audio, (size_t)count);
  (*env)->ReleaseFloatArrayElements(env, samples, audio, JNI_ABORT);
  return to_bytes(env, json);
}

static jbyteArray finish(JNIEnv *env, jobject self UNUSED, jlong session) {
  return to_bytes(env, tinyasr_session_finish((tinyasr_session *)(intptr_t)session));
}

static void close_session(JNIEnv *env UNUSED, jobject self UNUSED, jlong session) {
  tinyasr_session_free((tinyasr_session *)(intptr_t)session);
}

JNIEXPORT jint JNI_OnLoad(JavaVM *vm, void *reserved UNUSED) {
  static const JNINativeMethod methods[] = {
      {"useCores", "(J)Z", (void *)use_cores},
      {"loadModels", "(Ljava/lang/String;Ljava/lang/String;I)J", (void *)load_models},
      {"openSession", "(JLjava/lang/String;Ljava/lang/String;F)J", (void *)open_session},
      {"feed", "(J[F)[B", (void *)feed},
      {"finish", "(J)[B", (void *)finish},
      {"closeSession", "(J)V", (void *)close_session},
  };
  JNIEnv *env = NULL;
  if ((*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_6) != JNI_OK) return JNI_ERR;
  jclass library = (*env)->FindClass(env, "com/hesab/app/stt/SpeechLibrary");
  if (library == NULL) return JNI_ERR;
  const jint count = (jint)(sizeof methods / sizeof methods[0]);
  return (*env)->RegisterNatives(env, library, methods, count) == JNI_OK ? JNI_VERSION_1_6 : JNI_ERR;
}
