package com.hesab.app.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsSenderFilterTest {
  @Test
  fun normalizesNumericAndTextSendersConsistently() {
    assertEquals("200040", SmsSenderFilter.normalizeSender("+98200040"))
    assertEquals("200040", SmsSenderFilter.normalizeSender("0098 200040"))
    assertEquals("200040", SmsSenderFilter.normalizeSender("۹۸۲۰٠٠۴۰"))
    assertEquals("mci", SmsSenderFilter.normalizeSender("  MCI  "))
    assertEquals("بانک ملت", SmsSenderFilter.normalizeSender("  بانک   ملت "))
  }

  @Test
  fun blocklistModeAllowsEverythingExceptBlockedSenders() {
    val blocked = setOf("+98981000", "MCI")
    assertFalse(
      SmsSenderFilter.shouldProcess("981000", SenderFilterMode.BLOCKLIST, blocked, emptySet())
    )
    assertFalse(
      SmsSenderFilter.shouldProcess("mci", SenderFilterMode.BLOCKLIST, blocked, emptySet())
    )
    assertTrue(
      SmsSenderFilter.shouldProcess("+98200040", SenderFilterMode.BLOCKLIST, blocked, emptySet())
    )
  }

  @Test
  fun allowlistModeOnlyAllowsApprovedSenders() {
    val allowed = setOf("+98200040", "BluBank")
    assertTrue(
      SmsSenderFilter.shouldProcess("200040", SenderFilterMode.ALLOWLIST, emptySet(), allowed)
    )
    assertTrue(
      SmsSenderFilter.shouldProcess("blubank", SenderFilterMode.ALLOWLIST, emptySet(), allowed)
    )
    assertFalse(
      SmsSenderFilter.shouldProcess("MCI", SenderFilterMode.ALLOWLIST, emptySet(), allowed)
    )
    assertFalse(
      SmsSenderFilter.shouldProcess("3000722", SenderFilterMode.ALLOWLIST, emptySet(), allowed)
    )
  }
}
