package com.hesab.app.stt

import android.util.Log

/** The functions of `native/tinyasr_jni.c`. They are registered by name, so R8 must keep this class. */
internal object SpeechLibrary {
  /** False where no build of the library is shipped: anything but arm64-v8a. */
  val isAvailable: Boolean =
    runCatching { System.loadLibrary("tinyasr_jni") }
      .onFailure { Log.w("DakhlSpeech", "Speech library not loaded", it) }
      .isSuccess

  /** Limits the calling thread to the cores set in [mask]. Returns false if the system refuses. */
  external fun useCores(mask: Long): Boolean

  /** Loads both model files. Throws [IllegalStateException] with the reason if it can't. */
  external fun loadModels(speechModel: String, vadModel: String, threads: Int): Long

  /**
   * Starts recognizing one recording, favoring [likelyWords]. Throws [IllegalStateException] with the
   * reason if it can't. End it with [closeSession].
   */
  external fun openSession(
    models: Long,
    language: String,
    likelyWords: String,
    likelyWordsScore: Float,
  ): Long

  /** Takes the next 16 kHz mono samples, in -1..1, and returns what changed as UTF-8 JSON. */
  external fun feed(session: Long, samples: FloatArray): ByteArray

  /** Recognizes what is left and returns the last changes as UTF-8 JSON. */
  external fun finish(session: Long): ByteArray

  external fun closeSession(session: Long)
}
