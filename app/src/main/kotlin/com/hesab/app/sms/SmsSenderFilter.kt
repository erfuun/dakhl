package com.hesab.app.sms

import com.hesab.app.util.normalizeDigits

enum class SenderFilterMode(val persianLabel: String) {
  BLOCKLIST("همه (به‌جز مسدودها)"),
  ALLOWLIST("فقط شماره‌های مجاز"),
}

object SmsSenderFilter {
  fun normalizeSender(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val digitsOnly = normalizeDigits(trimmed)
    val isNumericSender =
      digitsOnly.isNotEmpty() &&
        trimmed.all { ch ->
          ch.isDigit() ||
            ch in '۰'..'۹' ||
            ch in '٠'..'٩' ||
            ch == '+' ||
            ch == '-' ||
            ch == ' ' ||
            ch == '(' ||
            ch == ')'
        }
    return if (isNumericSender) {
      val stripped =
        when {
          trimmed.startsWith("+98") -> digitsOnly.removePrefix("98")
          digitsOnly.startsWith("0098") -> digitsOnly.removePrefix("0098")
          digitsOnly.startsWith("98") &&
            (digitsOnly.length >= 12 ||
              digitsOnly.startsWith("982000") ||
              digitsOnly.startsWith("983000")) -> digitsOnly.removePrefix("98")
          else -> digitsOnly
        }
      if (stripped.isNotEmpty()) stripped else digitsOnly
    } else {
      trimmed.lowercase().replace(Regex("""\s+"""), " ")
    }
  }

  /** Whether the user put this sender on the allowed list. */
  fun isApproved(
    sender: String,
    blockedSenders: Set<String>,
    allowedSenders: Set<String>,
  ): Boolean {
    val normalized = normalizeSender(sender)
    return normalized.isNotEmpty() &&
      allowedSenders.any { normalizeSender(it) == normalized } &&
      blockedSenders.none { normalizeSender(it) == normalized }
  }

  fun shouldProcess(
    sender: String,
    mode: SenderFilterMode,
    blockedSenders: Set<String>,
    allowedSenders: Set<String>,
  ): Boolean =
    accessOf(sender, mode, blockedSenders, allowedSenders) == SenderAccess.ALLOWED

  fun accessOf(
    sender: String,
    mode: SenderFilterMode,
    blockedSenders: Set<String>,
    allowedSenders: Set<String>,
  ): SenderAccess {
    val normalized = normalizeSender(sender)
    val normalizedBlocked = blockedSenders.map { normalizeSender(it) }.toSet()
    val normalizedAllowed = allowedSenders.map { normalizeSender(it) }.toSet()

    return when {
      normalized.isNotEmpty() && normalized in normalizedBlocked -> SenderAccess.BLOCKED
      mode == SenderFilterMode.BLOCKLIST -> SenderAccess.ALLOWED
      normalized.isNotEmpty() && normalized in normalizedAllowed -> SenderAccess.ALLOWED
      else -> SenderAccess.NOT_LISTED
    }
  }
}
