package com.hesab.app.stt

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.IOException
import kotlin.concurrent.thread
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel

internal interface AudioSource {
  /**
   * Recorded 16 kHz mono audio, in order. It ends when recording does, and fails with [IOException]
   * if the microphone fails.
   */
  val audio: ReceiveChannel<ShortArray>

  /** Ends the recording. Audio recorded before this is still delivered. */
  fun stop()
}

/**
 * Records up to [maxSeconds] of speech. A thread of its own reads the microphone and queues the audio,
 * so nothing is lost while the model loads or recognition falls behind.
 */
internal class Microphone(private val maxSeconds: Int) : AudioSource {
  private val queue = Channel<ShortArray>(Channel.UNLIMITED)
  @Volatile private var stopRequested = false

  override val audio: ReceiveChannel<ShortArray>
    get() = queue

  /** Starts recording, or throws if the microphone can't be used. Needs the RECORD_AUDIO permission. */
  @SuppressLint("MissingPermission")
  fun open() {
    val format =
      AudioFormat.Builder()
        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
        .setSampleRate(SAMPLE_RATE)
        .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
        .build()
    val smallestBuffer =
      AudioRecord.getMinBufferSize(SAMPLE_RATE, format.channelMask, format.encoding)
    val record =
      AudioRecord.Builder()
        .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
        .setAudioFormat(format)
        .setBufferSizeInBytes(maxOf(smallestBuffer, ONE_SECOND_BYTES))
        .build()
    try {
      record.startRecording()
      check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "Microphone is busy" }
    } catch (e: RuntimeException) {
      record.release()
      throw e
    }
    thread(name = "voice-note-microphone") { readUntilDone(record) }
  }

  override fun stop() {
    stopRequested = true
  }

  private fun readUntilDone(record: AudioRecord) {
    var failure: IOException? = null
    var samplesLeft = maxSeconds * SAMPLE_RATE
    while (samplesLeft > 0 && !stopRequested) {
      val block = ShortArray(BLOCK_SAMPLES)
      val count = record.read(block, 0, block.size)
      if (count < 0) {
        failure = IOException("AudioRecord.read returned $count")
        break
      }
      queue.trySend(block.copyOf(count))
      samplesLeft -= count
    }
    runCatching { record.stop() }
    record.release()
    queue.close(failure)
  }

  private companion object {
    const val SAMPLE_RATE = 16_000
    const val ONE_SECOND_BYTES = SAMPLE_RATE * Short.SIZE_BYTES

    /** 80 ms: two of the 40 ms frames the recognizer works in. */
    const val BLOCK_SAMPLES = 1_280
  }
}
