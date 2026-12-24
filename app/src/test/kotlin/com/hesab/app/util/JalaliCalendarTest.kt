package com.hesab.app.util

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JalaliCalendarTest {
  @Test
  fun convertsKnownGregorianDatesToJalali() {
    assertEquals(JalaliDate(1403, 1, 1), JalaliCalendar.fromGregorian(LocalDate.of(2024, 3, 20)))
    assertEquals(JalaliDate(1404, 1, 1), JalaliCalendar.fromGregorian(LocalDate.of(2025, 3, 21)))
    assertEquals(JalaliDate(1405, 10, 3), JalaliCalendar.fromGregorian(LocalDate.of(2026, 12, 24)))
  }

  @Test
  fun roundTripsAcrossMultipleYears() {
    var date = LocalDate.of(2020, 1, 1)
    val end = LocalDate.of(2028, 12, 31)
    while (!date.isAfter(end)) {
      val jalali = JalaliCalendar.fromGregorian(date)
      val back = JalaliCalendar.toGregorian(jalali.year, jalali.month, jalali.day)
      assertEquals("Failed roundtrip for $date -> $jalali", date, back)
      date = date.plusDays(1)
    }
  }

  @Test
  fun detectsLeapYearsAndMonthLengths() {
    assertTrue(JalaliCalendar.isLeapYear(1403))
    assertEquals(30, JalaliCalendar.monthLength(1403, 12))
    assertFalse(JalaliCalendar.isLeapYear(1404))
    assertEquals(29, JalaliCalendar.monthLength(1404, 12))
    assertEquals(31, JalaliCalendar.monthLength(1405, 1))
    assertEquals(30, JalaliCalendar.monthLength(1405, 7))
  }

  @Test
  fun yearMonthWrapsAcrossYearBoundary() {
    assertEquals(JalaliYearMonth(1404, 12), JalaliYearMonth(1405, 1).previous())
    assertEquals(JalaliYearMonth(1406, 1), JalaliYearMonth(1405, 12).next())
  }
}
