package com.hesab.app.util

import java.time.LocalDate

data class JalaliDate(
  val year: Int,
  val month: Int,
  val day: Int,
) {
  fun toYearMonth(): JalaliYearMonth = JalaliYearMonth(year, month)

  fun formatShort(): String = "${toPersianDigits(day.toString())} ${JalaliCalendar.monthName(month)}"

  fun formatFull(): String =
    "${toPersianDigits(day.toString())} ${JalaliCalendar.monthName(month)} ${toPersianDigits(year.toString())}"

  fun toLocalDate(): LocalDate = JalaliCalendar.toGregorian(year, month, day)
}

data class JalaliYearMonth(
  val year: Int,
  val month: Int,
) {
  fun previous(): JalaliYearMonth =
    if (month == 1) JalaliYearMonth(year - 1, 12) else JalaliYearMonth(year, month - 1)

  fun next(): JalaliYearMonth =
    if (month == 12) JalaliYearMonth(year + 1, 1) else JalaliYearMonth(year, month + 1)

  fun minusMonths(count: Int): JalaliYearMonth {
    var result = this
    repeat(count.coerceAtLeast(0)) { result = result.previous() }
    return result
  }

  fun format(): String = "${JalaliCalendar.monthName(month)} ${toPersianDigits(year.toString())}"

  fun epochDayRange(): Pair<Long, Long> {
    val start = JalaliCalendar.toGregorian(year, month, 1).toEpochDay()
    val end = JalaliCalendar.toGregorian(year, month, JalaliCalendar.monthLength(year, month)).toEpochDay()
    return start to end
  }
}

object JalaliCalendar {
  private val MONTH_NAMES =
    listOf(
      "فروردین",
      "اردیبهشت",
      "خرداد",
      "تیر",
      "مرداد",
      "شهریور",
      "مهر",
      "آبان",
      "آذر",
      "دی",
      "بهمن",
      "اسفند",
    )

  fun monthName(month: Int): String = MONTH_NAMES[(month - 1).coerceIn(0, 11)]

  fun isLeapYear(jy: Int): Boolean {
    val breaks =
      intArrayOf(
        -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181,
        1210, 1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178,
      )
    var jp = breaks[0]
    var jump = 0
    for (i in 1 until breaks.size) {
      val jm = breaks[i]
      jump = jm - jp
      if (jy < jm) break
      jp = jm
    }
    var n = jy - jp
    if (jump - n < 6) {
      n = n - jump + ((jump + 4) / 33) * 33
    }
    var leap = (((n + 1) % 33) - 1) % 4
    if (leap == -1) leap = 4
    return leap == 0
  }

  fun monthLength(year: Int, month: Int): Int =
    when {
      month <= 6 -> 31
      month <= 11 -> 30
      isLeapYear(year) -> 30
      else -> 29
    }

  fun fromGregorian(date: LocalDate): JalaliDate {
    val gy = date.year
    val gm = date.monthValue
    val gd = date.dayOfMonth

    val gDaysInMonth = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
    val gy2 = if (gm > 2) gy + 1 else gy
    var days =
      355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) +
        gd + gDaysInMonth[gm - 1]
    var jy = -1595 + 33 * (days / 12053)
    days %= 12053
    jy += 4 * (days / 1461)
    days %= 1461
    if (days > 365) {
      jy += (days - 1) / 365
      days = (days - 1) % 365
    }
    val jm: Int
    val jd: Int
    if (days < 186) {
      jm = 1 + (days / 31)
      jd = 1 + (days % 31)
    } else {
      jm = 7 + ((days - 186) / 30)
      jd = 1 + ((days - 186) % 30)
    }
    return JalaliDate(jy, jm, jd)
  }

  fun toGregorian(jy: Int, jm: Int, jd: Int): LocalDate {
    var jyAdj = jy + 1595
    var days =
      -355668 + (365 * jyAdj) + ((jyAdj / 33) * 8) + (((jyAdj % 33) + 3) / 4) + jd +
        if (jm < 7) (jm - 1) * 31 else ((jm - 7) * 30) + 186
    var gy = 400 * (days / 146097)
    days %= 146097
    if (days > 36524) {
      gy += 100 * (--days / 36524)
      days %= 36524
      if (days >= 365) days++
    }
    gy += 4 * (days / 1461)
    days %= 1461
    if (days > 365) {
      gy += (days - 1) / 365
      days = (days - 1) % 365
    }
    var gd = days + 1
    val isGregorianLeap = (gy % 4 == 0 && gy % 100 != 0) || (gy % 400 == 0)
    val monthDays =
      intArrayOf(0, 31, if (isGregorianLeap) 29 else 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
    var gm = 1
    while (gm <= 12 && gd > monthDays[gm]) {
      gd -= monthDays[gm]
      gm++
    }
    return LocalDate.of(gy, gm, gd)
  }

  fun today(): JalaliDate = fromGregorian(LocalDate.now())
}
