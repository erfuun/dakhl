package com.hesab.app.stt

import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/** What a recording is doing, in the order it happens. */
enum class VoicePhase {
  /** Already recording, while the model loads. */
  PREPARING,
  LISTENING,
  /** No longer recording; the last words are being recognized. */
  FINISHING,
}

/** Follows one recording. Called on the main thread. */
interface VoiceNoteListener {
  fun onPhaseChanged(phase: VoicePhase)

  fun onTranscript(transcript: Transcript)

  /**
   * The last call, made exactly once however the recording ends. [text] is empty if it was cancelled or
   * nothing was understood. [error] is a message for the user.
   */
  fun onEnded(text: String, error: String?)
}

/** Recognizes the speech of one recording. */
internal interface SpeechDecoder : AutoCloseable {
  /** Takes the next audio and returns the resulting events as JSON. */
  fun feed(samples: ShortArray): String

  /** Recognizes what is left and returns the last events as JSON. */
  fun finish(): String
}

/** A failure with a [message] for the user. */
internal class SpeechException(override val message: String, cause: Throwable) :
  Exception(message, cause)

/** One voice note being recorded. Whoever started it ends it, on the main thread. */
class VoiceRecording
internal constructor(
  private val source: AudioSource,
  private val listener: VoiceNoteListener,
  /** Runs on the main thread. */
  private val scope: CoroutineScope,
  private val logFailure: (Exception) -> Unit,
) {
  private var phase = VoicePhase.PREPARING
  private var ended = false
  private var recognition: Job? = null

  internal val isUsingMicrophone: Boolean
    get() = !ended && phase != VoicePhase.FINISHING

  internal fun begin(
    firstPhase: VoicePhase,
    recognitionThread: CoroutineContext,
    openDecoder: () -> SpeechDecoder,
  ) {
    phase = firstPhase
    listener.onPhaseChanged(firstPhase)
    recognition =
      scope.launch(recognitionThread) {
        try {
          recognize(openDecoder)
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          logFailure(e)
          val message = (e as? SpeechException)?.message ?: "خطا در پردازش صدا."
          onMain { end("", message) }
        }
      }
  }

  /** Stops recording. The listener gets the text once everything said until now is recognized. */
  fun finish() {
    source.stop()
    moveTo(VoicePhase.FINISHING)
  }

  /** Discards the recording. */
  fun cancel() = end("", error = null)

  private suspend fun recognize(openDecoder: () -> SpeechDecoder) {
    openDecoder().use { decoder ->
      onMain { moveTo(VoicePhase.LISTENING) }
      val builder = TranscriptBuilder()
      var shown = Transcript()
      var error: String? = null
      try {
        for (samples in source.audio) {
          // Audio that is already waiting is received even after a cancel.
          currentCoroutineContext().ensureActive()
          builder.add(decoder.feed(samples))
          val transcript = builder.transcript
          if (transcript != shown) {
            shown = transcript
            onMain { listener.onTranscript(transcript) }
          }
        }
      } catch (e: IOException) {
        // Keep what was said before the microphone failed.
        logFailure(e)
        error = "ارتباط با میکروفون قطع شد."
      }
      currentCoroutineContext().ensureActive()
      onMain { moveTo(VoicePhase.FINISHING) }
      builder.add(decoder.finish())
      val text = builder.finalText
      onMain { end(text, error) }
    }
  }

  private fun onMain(action: () -> Unit) {
    scope.launch { if (!ended) action() }
  }

  private fun moveTo(next: VoicePhase) {
    if (ended || next <= phase) return
    phase = next
    listener.onPhaseChanged(next)
  }

  private fun end(text: String, error: String?) {
    if (ended) return
    ended = true
    source.stop()
    recognition?.cancel()
    listener.onEnded(text, error)
  }
}
