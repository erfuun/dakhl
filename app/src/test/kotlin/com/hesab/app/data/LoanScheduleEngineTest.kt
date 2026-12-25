package com.hesab.app.data

import com.hesab.app.data.local.LoanEntity
import com.hesab.app.data.local.LoanInstallmentEntity
import com.hesab.app.data.model.TransactionType
import com.hesab.app.util.JalaliCalendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoanScheduleEngineTest {

  @Test
  fun generatesMonthlyScheduleAndClampsEndOfMonthDays() {
    // Start on 31 Farvardin 1405 -> Mehr (month 7) has 30 days, Esfand 1405 (non-leap) has 29 days
    val start = JalaliCalendar.toGregorian(1405, 1, 31).toEpochDay()
    val end = JalaliCalendar.toGregorian(1405, 12, 29).toEpochDay()

    val schedule = LoanScheduleEngine.generateSchedule(start, end)
    assertEquals(12, schedule.size)
    assertEquals(1, schedule.first().installmentNumber)
    assertEquals(12, schedule.last().installmentNumber)

    val mehr = schedule[6]
    assertEquals(7, mehr.jalaliMonth)
    assertEquals(JalaliCalendar.toGregorian(1405, 7, 30).toEpochDay(), mehr.dueEpochDay)

    val esfand = schedule[11]
    assertEquals(12, esfand.jalaliMonth)
    assertEquals(JalaliCalendar.toGregorian(1405, 12, 29).toEpochDay(), esfand.dueEpochDay)
  }

  @Test
  fun matchesExactAmountSameJalaliMonthAndOptionalBankName() {
    val start = JalaliCalendar.toGregorian(1405, 1, 15).toEpochDay()
    val end = JalaliCalendar.toGregorian(1405, 6, 15).toEpochDay()
    val loan =
      LoanEntity(
        id = 1L,
        title = "وام مسکن",
        monthlyAmountRial = 50_000_000L,
        startEpochDay = start,
        endEpochDay = end,
        categoryId = 1L,
        bankName = "بانک مسکن",
      )
    val inst =
      LoanInstallmentEntity(
        id = 10L,
        loanId = 1L,
        installmentNumber = 1,
        jalaliYear = 1405,
        jalaliMonth = 1,
        dueEpochDay = start,
        amountRial = 50_000_000L,
      )

    // Exact amount + same Jalali month (different day) + matching bank -> TRUE
    assertTrue(
      LoanScheduleEngine.matchesTransaction(
        loan = loan,
        installment = inst,
        txType = TransactionType.EXPENSE,
        txAmountRial = 50_000_000L,
        txEpochDay = JalaliCalendar.toGregorian(1405, 1, 18).toEpochDay(),
        txBankName = "بانک مسکن",
        txNote = "بانک مسکن • پیامک خودکار",
      )
    )

    // Wrong amount -> FALSE
    assertFalse(
      LoanScheduleEngine.matchesTransaction(
        loan = loan,
        installment = inst,
        txType = TransactionType.EXPENSE,
        txAmountRial = 49_999_999L,
        txEpochDay = start,
        txBankName = "بانک مسکن",
        txNote = "",
      )
    )

    // Different Jalali month -> FALSE
    assertFalse(
      LoanScheduleEngine.matchesTransaction(
        loan = loan,
        installment = inst,
        txType = TransactionType.EXPENSE,
        txAmountRial = 50_000_000L,
        txEpochDay = JalaliCalendar.toGregorian(1405, 2, 15).toEpochDay(),
        txBankName = "بانک مسکن",
        txNote = "",
      )
    )

    // Different bank when bankName is specified -> FALSE
    assertFalse(
      LoanScheduleEngine.matchesTransaction(
        loan = loan,
        installment = inst,
        txType = TransactionType.EXPENSE,
        txAmountRial = 50_000_000L,
        txEpochDay = start,
        txBankName = "بانک ملت",
        txNote = "بانک ملت • پیامک خودکار",
      )
    )

    // Income transaction -> FALSE
    assertFalse(
      LoanScheduleEngine.matchesTransaction(
        loan = loan,
        installment = inst,
        txType = TransactionType.INCOME,
        txAmountRial = 50_000_000L,
        txEpochDay = start,
        txBankName = "بانک مسکن",
        txNote = "",
      )
    )
  }
}
