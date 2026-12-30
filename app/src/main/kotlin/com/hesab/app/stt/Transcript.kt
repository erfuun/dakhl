package com.hesab.app.stt

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Recognized text so far. The last [unsettledLength] characters are a guess that may still change. */
data class Transcript(val text: String = "", val unsettledLength: Int = 0)

/** [note] followed by [dictated] text. */
fun joinNote(note: String, dictated: String): String =
  when {
    dictated.isBlank() -> note
    note.isBlank() -> dictated.trim()
    else -> "${note.trim()} ${dictated.trim()}"
  }

@Serializable internal data class SpeechWord(val text: String, val join: Boolean = false)

/** One entry of the JSON described at `tinyasr_session_new` in tinyasr.h. */
@Serializable
internal data class SpeechEvent(
  val type: String,
  val words: List<SpeechWord> = emptyList(),
  val open: List<SpeechWord> = emptyList(),
  val tail: List<SpeechWord> = emptyList(),
)

/** Collects the recognizer's events for one recording. */
internal class TranscriptBuilder {
  private var settled = emptyList<SpeechWord>()
  private var open = emptyList<SpeechWord>()
  private var tail = emptyList<SpeechWord>()

  val transcript: Transcript
    get() {
      val settledText = write(settled + open)
      val text = write(settled + open + tail)
      return Transcript(text, unsettledLength = text.length - settledText.length)
    }

  /** The text to keep. The recognizer ends a sentence that was cut off with "...". */
  val finalText: String
    get() = transcript.text.removeSuffix("...").removeSuffix("…").trimEnd()

  fun add(eventsJson: String) {
    for (event in parse(eventsJson)) {
      when (event.type) {
        "commit" -> settle(settled + event.words)
        "replace" -> settle(event.words)
        "partial" -> {
          open = event.open
          tail = event.tail
        }
      }
    }
  }

  private fun settle(words: List<SpeechWord>) {
    settled = words
    open = emptyList()
    tail = emptyList()
  }

  private fun write(words: List<SpeechWord>): String = buildString {
    for (word in words) {
      if (isNotEmpty() && !word.join) append(' ')
      append(word.text)
    }
  }

  private fun parse(eventsJson: String): List<SpeechEvent> =
    try {
      json.decodeFromString(ListSerializer(SpeechEvent.serializer()), eventsJson)
    } catch (_: IllegalArgumentException) {
      emptyList()
    }

  private companion object {
    val json = Json { ignoreUnknownKeys = true }
  }
}
