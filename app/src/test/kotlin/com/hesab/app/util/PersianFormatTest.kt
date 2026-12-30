package com.hesab.app.util

import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PersianFormatTest {
  @Test
  fun normalizesPersianArabicAndLatinDigits() {
    assertEquals("1234567890", normalizeDigits("۱۲۳۴۵۶۷۸۹۰"))
    assertEquals("123450", normalizeDigits("١٢٣٬450 تومان"))
  }

  @Test
  fun parsesTomanAndRialToRial() {
    assertEquals(500_000L, parseUserAmountToRial("۵۰٬۰۰۰", CurrencyUnit.TOMAN))
    assertEquals(50_000L, parseUserAmountToRial("50000", CurrencyUnit.RIAL))
    assertNull(parseUserAmountToRial("0", CurrencyUnit.TOMAN))
    assertNull(parseUserAmountToRial("", CurrencyUnit.TOMAN))
  }

  @Test
  fun keepsHiddenRialUnlessTheShownAmountChanged() {
    assertEquals(123_457L, keepHiddenRial(123_450L, 123_457L, CurrencyUnit.TOMAN))
    assertEquals(123_460L, keepHiddenRial(123_460L, 123_457L, CurrencyUnit.TOMAN))
    assertEquals(123_450L, keepHiddenRial(123_450L, 123_457L, CurrencyUnit.RIAL))
    assertEquals(123_450L, keepHiddenRial(123_450L, null, CurrencyUnit.TOMAN))
  }

  @Test
  fun formatsAmountsInTomanAndRial() {
    assertEquals("۱۵۰٬۰۰۰ تومان", formatAmount(1_500_000L, CurrencyUnit.TOMAN))
    assertEquals("۱٬۵۰۰٬۰۰۰ ریال", formatAmount(1_500_000L, CurrencyUnit.RIAL))
    assertEquals("\u200E−۵۰٬۰۰۰ تومان", formatAmount(-500_000L, CurrencyUnit.TOMAN))
    assertEquals("\u200E+۵۰٬۰۰۰ تومان", formatAmount(500_000L, CurrencyUnit.TOMAN, showSign = true))
  }

  @Test
  fun formatsTimeInPersianDigits() {
    val tehran = ZoneId.of("Asia/Tehran")
    val millis = LocalDateTime.of(2026, 12, 24, 14, 5).atZone(tehran).toInstant().toEpochMilli()
    assertEquals("۱۴:۰۵", formatTime(millis, tehran))
  }
}
