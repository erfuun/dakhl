package com.hesab.app.quicknote

import com.hesab.app.data.InMemoryHesabDao
import com.hesab.app.data.RoomHesabRepository
import com.hesab.app.data.model.TransactionType
import com.hesab.app.sms.ParsedBankSms
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NightlyReminderTest {

  @Test
  fun schedulesTodayAt2100WhenCurrentTimeIsBefore2100() {
    val tehran = ZoneId.of("Asia/Tehran")
    val now = ZonedDateTime.of(2026, 12, 30, 14, 30, 0, 0, tehran)
    val trigger = NightlyReminderScheduler.nextReminderTriggerMillis(now.toInstant().toEpochMilli(), tehran)
    val expected = ZonedDateTime.of(2026, 12, 30, 21, 0, 0, 0, tehran).toInstant().toEpochMilli()
    assertEquals(expected, trigger)
  }

  @Test
  fun schedulesTomorrowAt2100WhenCurrentTimeIsAtOrAfter2100() {
    val tehran = ZoneId.of("Asia/Tehran")
    val at2100 = ZonedDateTime.of(2026, 12, 30, 21, 0, 0, 0, tehran)
    val triggerAt2100 =
      NightlyReminderScheduler.nextReminderTriggerMillis(at2100.toInstant().toEpochMilli(), tehran)
    val expectedTomorrow =
      ZonedDateTime.of(2026, 12, 31, 21, 0, 0, 0, tehran).toInstant().toEpochMilli()
    assertEquals(expectedTomorrow, triggerAt2100)

    val after2100 = ZonedDateTime.of(2026, 12, 30, 22, 15, 0, 0, tehran)
    val triggerAfter =
      NightlyReminderScheduler.nextReminderTriggerMillis(after2100.toInstant().toEpochMilli(), tehran)
    assertEquals(expectedTomorrow, triggerAfter)
  }

  @Test
  fun keepsOverdueReminderFromTodayInsteadOfSkippingToTomorrow() {
    val tehran = ZoneId.of("Asia/Tehran")
    val scheduled = ZonedDateTime.of(2026, 12, 30, 21, 0, 0, 0, tehran)
    val scheduledMillis = scheduled.toInstant().toEpochMilli()

    val processStart = scheduled.plusMinutes(3).toInstant().toEpochMilli()
    assertEquals(
      scheduledMillis,
      NightlyReminderScheduler.resolveTriggerMillis(processStart, scheduledMillis, tehran),
    )
  }

  @Test
  fun schedulesNextReminderWhenNothingIsOverdueToday() {
    val tehran = ZoneId.of("Asia/Tehran")
    val today2100 = ZonedDateTime.of(2026, 12, 30, 21, 0, 0, 0, tehran)
    val tomorrow2100 = today2100.plusDays(1).toInstant().toEpochMilli()
    val lateEvening = today2100.plusHours(1).toInstant().toEpochMilli()
    val morning = today2100.minusHours(12).toInstant().toEpochMilli()

    // Nothing recorded yet, e.g. the first start after installing or updating
    assertEquals(
      tomorrow2100,
      NightlyReminderScheduler.resolveTriggerMillis(lateEvening, null, tehran),
    )
    // Today's reminder already ran, so tomorrow's is on record
    assertEquals(
      tomorrow2100,
      NightlyReminderScheduler.resolveTriggerMillis(lateEvening, tomorrow2100, tehran),
    )
    // Yesterday's reminder was missed, e.g. the phone was off overnight
    assertEquals(
      today2100.toInstant().toEpochMilli(),
      NightlyReminderScheduler.resolveTriggerMillis(
        morning,
        today2100.minusDays(1).toInstant().toEpochMilli(),
        tehran,
      ),
    )
  }

  @Test
  fun remindsOnlyAboutTransactionsWithoutAUserNote() = runTest {
    val repo = RoomHesabRepository(InMemoryHesabDao())
    val day = 20_817L
    val saved =
      repo.saveParsedSmsTransactionAndGetEntity(
        ParsedBankSms(
          amountRial = 1_250_000L,
          type = TransactionType.EXPENSE,
          suggestedCategoryName = "خرید",
          note = "بلوبانک • پیامک خودکار",
          epochDay = day,
          smsHash = "nightly-hash",
          bankName = "بلوبانک",
          timestampMillis = 1_798_600_000_000L,
        )
      )!!

    assertEquals(listOf(saved), repo.getUnnotedTransactionsForDay(day))
    assertTrue(repo.getUnnotedTransactionsForDay(day + 1).isEmpty())
    repo.updateTransactionNote(saved.id, "قهوه و شیرینی")
    assertTrue(repo.getUnnotedTransactionsForDay(day).isEmpty())
  }
}
