package com.hesab.app.stt

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch

/** Turns speech into text on the device with TinyASR. Use it from the main thread. */
object SpeechToText {
  private const val TAG = "DakhlSpeech"
  private const val MAX_SECONDS = 30

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  /** One thread for all recognition, because the library's own threads run on the same cores as it. */
  private val recognitionThread =
    Executors.newSingleThreadExecutor { Thread(it, "speech-to-text") }.asCoroutineDispatcher()

  private var latest: VoiceRecording? = null

  fun hasRecordAudioPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
      PackageManager.PERMISSION_GRANTED

  /**
   * Starts recording. Returns null if it can't, after calling [VoiceNoteListener.onEnded] with the reason.
   * Set [outsideApp] when no Dakhl screen is open: Android then needs a foreground service to let the
   * microphone be heard.
   */
  fun start(
    context: Context,
    listener: VoiceNoteListener,
    outsideApp: Boolean = false,
  ): VoiceRecording? {
    val appContext = context.applicationContext
    val problem =
      when {
        !SpeechLibrary.isAvailable -> "موتور صوتی روی معماری این دستگاه پشتیبانی نمی‌شود."
        !hasRecordAudioPermission(appContext) -> "مجوز میکروفون فعال نیست."
        latest?.isUsingMicrophone == true -> "یک ضبط صوتی دیگر در حال انجام است."
        else -> null
      }
    if (problem != null) {
      listener.onEnded("", problem)
      return null
    }

    if (outsideApp) VoiceCaptureForegroundService.start(appContext)
    val microphone = Microphone(MAX_SECONDS)
    try {
      microphone.open()
    } catch (e: RuntimeException) {
      if (outsideApp) VoiceCaptureForegroundService.stop()
      Log.w(TAG, "Microphone not opened", e)
      listener.onEnded("", "امکان دسترسی به میکروفون وجود ندارد.")
      return null
    }

    val recording =
      VoiceRecording(
        source = microphone,
        listener = if (outsideApp) StopServiceAtEnd(listener) else listener,
        scope = scope,
        logFailure = { Log.e(TAG, "Voice note failed", it) },
      )
    latest = recording
    recording.begin(
      firstPhase = if (SpeechModel.isLoaded) VoicePhase.LISTENING else VoicePhase.PREPARING,
      recognitionThread = recognitionThread,
      openDecoder = { SpeechModel.openDecoder(appContext) },
    )
    return recording
  }

  private class StopServiceAtEnd(private val listener: VoiceNoteListener) :
    VoiceNoteListener by listener {
    override fun onEnded(text: String, error: String?) {
      VoiceCaptureForegroundService.stop()
      listener.onEnded(text, error)
    }
  }
}
