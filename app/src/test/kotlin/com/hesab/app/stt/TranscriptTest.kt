package com.hesab.app.stt

import org.junit.Assert.assertEquals
import org.junit.Test

class TranscriptTest {

  private val builder = TranscriptBuilder()

  @Test
  fun marksOnlyTheTailAsUnsettled() {
    builder.add(
      """[{"type":"partial","open":[{"text":"قهوه","start":0.1,"end":0.4}],"tail":[{"text":"با...","start":0.4,"end":0.6}]}]"""
    )
    assertEquals(Transcript("قهوه با...", unsettledLength = " با...".length), builder.transcript)

    builder.add(
      """[{"type":"commit","words":[{"text":"قهوه"},{"text":"با"},{"text":"علی"},{"text":"،","join":true}]}]"""
    )
    assertEquals(Transcript("قهوه با علی،", unsettledLength = 0), builder.transcript)

    builder.add("""[{"type":"partial","open":[{"text":"کافه"}],"tail":[{"text":"لامیز..."}]}]""")
    assertEquals(
      Transcript("قهوه با علی، کافه لامیز...", unsettledLength = " لامیز...".length),
      builder.transcript,
    )
  }

  @Test
  fun aWordCanSettleWithoutTheTextChanging() {
    builder.add("""[{"type":"partial","open":[],"tail":[{"text":"نان"}]}]""")
    assertEquals(Transcript("نان", unsettledLength = 3), builder.transcript)

    builder.add("""[{"type":"partial","open":[{"text":"نان"}],"tail":[]}]""")
    assertEquals(Transcript("نان", unsettledLength = 0), builder.transcript)
  }

  @Test
  fun joinsPunctuationAcrossSettledAndUnsettledWords() {
    builder.add("""[{"type":"commit","words":[{"text":"خرید"}]}]""")
    builder.add("""[{"type":"partial","open":[],"tail":[{"text":"،","join":true},{"text":"تاکسی"}]}]""")
    assertEquals(Transcript("خرید، تاکسی", unsettledLength = "، تاکسی".length), builder.transcript)
  }

  @Test
  fun replaceRewritesEverythingBeforeIt() {
    builder.add("""[{"type":"commit","words":[{"text":"اشتراک"}]}]""")
    builder.add(
      """[{"type":"replace","words":[{"text":"اشتراک"},{"text":"ChatGPT"},{"text":".","join":true}]}]"""
    )
    assertEquals(Transcript("اشتراک ChatGPT.", unsettledLength = 0), builder.transcript)
  }

  @Test
  fun finalTextDropsTheMarkOfACutOffSentenceOnly() {
    builder.add("""[{"type":"commit","words":[{"text":"ناهار"},{"text":"با..."}]},{"type":"eou","at":3.1,"p":0.2}]""")
    assertEquals("ناهار با", builder.finalText)

    builder.add("""[{"type":"replace","words":[{"text":"ناهار."}]}]""")
    assertEquals("ناهار.", builder.finalText)
  }

  @Test
  fun ignoresEventsItCannotRead() {
    builder.add("""[{"type":"commit","words":[{"text":"نان"}]}]""")
    for (json in listOf("", "[]", "not json", "{}", """[{"type":"commit","words":3}]""", """[{"type":"new"}]""")) {
      builder.add(json)
    }
    assertEquals(Transcript("نان"), builder.transcript)
  }

  @Test
  fun joinNoteSeparatesTheTwoPartsWithOneSpace() {
    assertEquals("ناهار با علی", joinNote("ناهار ", " با علی"))
    assertEquals("ناهار", joinNote("ناهار", ""))
    assertEquals("ناهار", joinNote("  ", "ناهار"))
  }
}
