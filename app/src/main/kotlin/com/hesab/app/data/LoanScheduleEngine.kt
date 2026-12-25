package com.hesab.app.data

import com.hesab.app.data.local.LoanEntity
import com.hesab.app.data.local.LoanInstallmentEntity
import com.hesab.app.data.model.TransactionType
import com.hesab.app.util.JalaliCalendar
import java.time.LocalDate

data class ScheduledInstallment(
  val installmentNumber: Int,
  val jalaliYear: Int,
  val jalaliMonth: Int,
  val dueEpochDay: Long,
)

object LoanScheduleEngine {
  private const val MAX_INSTALLMENTS = 600

  fun generateSchedule(startEpochDay: Long, endEpochDay: Long): List<ScheduledInstallment> {
    if (endEpochDay < startEpochDay) return emptyList()
    val startJalali = JalaliCalendar.fromGregorian(LocalDate.ofEpochDay(startEpochDay))
    val dueDay = startJalali.day

    val result = mutableListOf<ScheduledInstallment>()
    var ym = startJalali.toYearMonth()
    var number = 1
    while (number <= MAX_INSTALLMENTS) {
      val clampedDay = dueDay.coerceAtMost(JalaliCalendar.monthLength(ym.year, ym.month))
      val dueEpoch = JalaliCalendar.toGregorian(ym.year, ym.month, clampedDay).toEpochDay()
      if (dueEpoch > endEpochDay) break
      result +=
        ScheduledInstallment(
          installmentNumber = number,
          jalaliYear = ym.year,
          jalaliMonth = ym.month,
          dueEpochDay = dueEpoch,
        )
      ym = ym.next()
      number++
    }
    return result
  }

  fun matchesTransaction(
    loan: LoanEntity,
    installment: LoanInstallmentEntity,
    txType: TransactionType,
    txAmountRial: Long,
    txEpochDay: Long,
    txBankName: String?,
    txNote: String,
  ): Boolean {
    if (txType != TransactionType.EXPENSE) return false
    if (txAmountRial != installment.amountRial) return false

    val txJalali = JalaliCalendar.fromGregorian(LocalDate.ofEpochDay(txEpochDay))
    if (txJalali.year != installment.jalaliYear || txJalali.month != installment.jalaliMonth) {
      return false
    }

    val requiredBank = normalizeForMatch(loan.bankName)
    if (requiredBank.isNotEmpty()) {
      val candidateBank = normalizeForMatch(txBankName)
      val candidateNote = normalizeForMatch(txNote)
      val bankMatches =
        (candidateBank.isNotEmpty() &&
          (candidateBank == requiredBank ||
            candidateBank.contains(requiredBank) ||
            requiredBank.contains(candidateBank))) || candidateNote.contains(requiredBank)
      if (!bankMatches) return false
    }
    return true
  }

  private fun normalizeForMatch(raw: String?): String {
    if (raw.isNullOrBlank()) return ""
    val sb = StringBuilder(raw.length)
    for (ch in raw.trim().lowercase()) {
      when (ch) {
        'ي', 'ئ' -> sb.append('ی')
        'ك' -> sb.append('ک')
        'ة' -> sb.append('ه')
        '\u200C' -> sb.append(' ')
        else -> sb.append(ch)
      }
    }
    return sb.toString().replace(Regex("""\s+"""), " ").trim()
  }
}
