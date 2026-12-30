package com.hesab.app.util

import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

enum class CurrencyUnit(val label: String) {
  TOMAN("تومان"),
  RIAL("ریال"),
}

private val PERSIAN_DIGITS = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')

fun toPersianDigits(input: String): String {
  val sb = StringBuilder(input.length)
  for (ch in input) {
    if (ch in '0'..'9') {
      sb.append(PERSIAN_DIGITS[ch - '0'])
    } else {
      sb.append(ch)
    }
  }
  return sb.toString()
}

fun normalizeDigits(input: String): String {
  val sb = StringBuilder(input.length)
  for (ch in input) {
    when (ch) {
      in '0'..'9' -> sb.append(ch)
      in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
      in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
    }
  }
  return sb.toString()
}

fun parseUserAmountToRial(input: String, unit: CurrencyUnit): Long? {
  val digits = normalizeDigits(input)
  if (digits.isEmpty()) return null
  val raw = digits.toLongOrNull() ?: return null
  if (raw <= 0L) return null
  return when (unit) {
    CurrencyUnit.TOMAN -> {
      if (raw > Long.MAX_VALUE / 10L) null else raw * 10L
    }
    CurrencyUnit.RIAL -> raw
  }
}

fun rialToUnitAmount(amountRial: Long, unit: CurrencyUnit): Long =
  when (unit) {
    CurrencyUnit.TOMAN -> amountRial / 10L
    CurrencyUnit.RIAL -> amountRial
  }

/**
 * Toman amounts don't show the last rial digit, so saving a form unchanged would reset it to zero.
 * Returns [originalRial] if [editedRial] looks the same in [unit].
 */
fun keepHiddenRial(editedRial: Long, originalRial: Long?, unit: CurrencyUnit): Long =
  if (
    originalRial != null &&
      rialToUnitAmount(editedRial, unit) == rialToUnitAmount(originalRial, unit)
  ) {
    originalRial
  } else {
    editedRial
  }

/** Keeps text such as "+98500012345" in its own direction inside Persian text. */
fun isolateDirection(text: String): String = "\u2068$text\u2069"

fun formatWithSeparators(value: Long): String {
  val digits = abs(value).toString()
  val sb = StringBuilder(digits.length + digits.length / 3)
  val remainder = digits.length % 3
  for (i in digits.indices) {
    if (i != 0 && (i - remainder) % 3 == 0) {
      sb.append('٬')
    }
    sb.append(PERSIAN_DIGITS[digits[i] - '0'])
  }
  return sb.toString()
}

fun formatAmount(
  amountRial: Long,
  unit: CurrencyUnit,
  includeUnit: Boolean = true,
  showSign: Boolean = false,
): String {
  val displayValue = rialToUnitAmount(amountRial, unit)
  val formatted = formatWithSeparators(displayValue)
  val sign =
    when {
      displayValue < 0L -> "\u200E−"
      showSign && displayValue > 0L -> "\u200E+"
      else -> ""
    }
  return if (includeUnit) "$sign$formatted ${unit.label}" else "$sign$formatted"
}

fun formatTime(
  epochMillis: Long,
  zoneId: ZoneId = ZoneId.systemDefault(),
): String {
  val localTime = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalTime()
  val formatted = "%02d:%02d".format(localTime.hour, localTime.minute)
  return toPersianDigits(formatted)
}
