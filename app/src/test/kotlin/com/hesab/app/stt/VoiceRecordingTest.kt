package com.hesab.app.stt

import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VoiceRecordingTest {

  private val source = FakeSource()
  private val decoder = FakeDecoder()
  private val calls = mutableListOf<String>()

  private val listener =
    object : VoiceNoteListener {
      override fun onPhaseChanged(phase: VoicePhase) {
        calls += phase.name
      }

      override fun onTranscript(transcript: Transcript) {
        calls += "text:${transcript.text}"
      }

      override fun onEnded(text: String, error: String?) {
        calls += "ended:$text:$error"
      }
    }

  private fun TestScope.record(openDecoder: () -> SpeechDecoder = { decoder }): VoiceRecording {
    val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
    return VoiceRecording(source, listener, scope, logFailure = {}).also {
      it.begin(VoicePhase.PREPARING, StandardTestDispatcher(testScheduler), openDecoder)
    }
  }

  @Test
  fun finishRecognizesEverythingRecordedBeforeIt() = runTest {
    val recording = record()
    source.say(1)
    advanceUntilIdle()
    assertEquals(listOf("PREPARING", "LISTENING", "text:1"), calls)

    source.say(2)
    source.say(3)
    recording.finish()
    advanceUntilIdle()

    assertEquals(
      listOf("PREPARING", "LISTENING", "text:1", "FINISHING", "text:1 2", "text:1 2 3", "ended:1 2 3 end:null"),
      calls,
    )
    assertTrue(decoder.closed)
  }

  @Test
  fun endsByItselfWhenTheSourceReachesItsLimit() = runTest {
    record()
    source.say(1)
    source.stop()
    advanceUntilIdle()

    assertEquals(listOf("PREPARING", "LISTENING", "text:1", "FINISHING", "ended:1 end:null"), calls)
  }

  @Test
  fun finishBeforeTheModelIsLoadedKeepsTheSpeech() = runTest {
    val recording = record()
    source.say(1)
    recording.finish()
    advanceUntilIdle()

    assertEquals(listOf("PREPARING", "FINISHING", "text:1", "ended:1 end:null"), calls)
  }

  @Test
  fun cancelReportsTheEndAtOnceAndNothingAfterIt() = runTest {
    val recording = record()
    source.say(1)
    advanceUntilIdle()
    source.say(2)
    recording.cancel()
    assertEquals("ended::null", calls.last())
    assertTrue(source.stopped)
    assertFalse(recording.isUsingMicrophone)

    val callsAtCancel = calls.toList()
    recording.finish()
    recording.cancel()
    advanceUntilIdle()
    assertEquals(callsAtCancel, calls)
    assertTrue(decoder.closed)
  }

  @Test
  fun cancelSkipsAudioThatIsStillWaiting() = runTest {
    val recording = record()
    decoder.onFeed = { recording.cancel() }
    source.say(1)
    source.say(2)
    advanceUntilIdle()

    assertEquals(1, decoder.fed)
    assertFalse(decoder.finished)
    assertTrue(decoder.closed)
  }

  @Test
  fun microphoneFailureKeepsWhatWasSaidBeforeIt() = runTest {
    record()
    source.say(1)
    source.fail()
    advanceUntilIdle()

    assertEquals("ended:1 end:ارتباط با میکروفون قطع شد.", calls.last())
    assertTrue(decoder.closed)
  }

  @Test
  fun reportsWhyTheModelDidNotLoad() = runTest {
    val recording = record { throw SpeechException("مدل نیست", IOException()) }
    advanceUntilIdle()

    assertEquals(listOf("PREPARING", "ended::مدل نیست"), calls)
    assertTrue(source.stopped)
    assertFalse(recording.isUsingMicrophone)
  }

  @Test
  fun microphoneIsFreeWhileTheLastWordsAreRecognized() = runTest {
    val recording = record()
    assertTrue(recording.isUsingMicrophone)
    recording.finish()
    assertFalse(recording.isUsingMicrophone)
  }

  @Test
  fun recognizesOnAllCoresButTheSlowestKind() {
    assertEquals(listOf(3, 4, 5, 6, 7), fastCores(listOf(358, 358, 358, 914, 914, 914, 914, 1024)))
    assertEquals(listOf(6, 7), fastCores(listOf(700, 700, 700, 700, 700, 700, 1024, 1024)))
    assertEquals(emptyList<Int>(), fastCores(listOf(1024, 1024, 1024, 1024)))
    assertEquals(emptyList<Int>(), fastCores(emptyList()))
  }
}

private class FakeSource : AudioSource {
  override val audio = Channel<ShortArray>(Channel.UNLIMITED)
  var stopped = false

  fun say(word: Int) {
    audio.trySend(shortArrayOf(word.toShort()))
  }

  fun fail() {
    audio.close(IOException("read failed"))
  }

  override fun stop() {
    stopped = true
    audio.close()
  }
}

/** Hears each sample as a word, and "end..." when finished. */
private class FakeDecoder : SpeechDecoder {
  var fed = 0
  var finished = false
  var closed = false
  var onFeed = {}

  override fun feed(samples: ShortArray): String {
    fed++
    onFeed()
    return commit(samples.joinToString())
  }

  override fun finish(): String {
    finished = true
    return commit("end...")
  }

  override fun close() {
    closed = true
  }

  private fun commit(word: String) = """[{"type":"commit","words":[{"text":"$word"}]}]"""
}
