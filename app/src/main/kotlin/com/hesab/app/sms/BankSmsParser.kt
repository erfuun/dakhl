package com.hesab.app.sms

import com.hesab.app.data.model.TransactionType
import com.hesab.app.util.normalizeDigits
import java.security.MessageDigest
import java.time.Instant
import java.time.ZoneId

data class ParsedBankSms(
  val amountRial: Long,
  val type: TransactionType,
  val suggestedCategoryName: String,
  val note: String,
  val epochDay: Long,
  val smsHash: String,
)

object BankSmsParser {
  private val OTP_KEYWORDS =
    listOf("رمز پویا", "رمز دوم", "رمز یکبار", "کد تایید", "کد تأیید", "otp", "passcode", "رمز:")

  private val EXPENSE_KEYWORDS =
    listOf(
      "برداشت",
      "خرید",
      "کسر",
      "پرداخت",
      "شارژ",
      "قبض",
      "انتقال از",
      "انتقال وجه",
      "کارت به کارت",
      "بدهکار",
    )

  private val INCOME_KEYWORDS =
    listOf(
      "واریز",
      "افزایش",
      "برگشت وجه",
      "بازگشت وجه",
      "بستانکار",
      "سود سپرده",
      "حقوق",
    )

  private val BALANCE_LINE_KEYWORDS =
    listOf("مانده", "موجودی", "قابل برداشت", "شماره کارت", "کارت:", "حساب:", "شبا", "تاریخ", "ساعت")

  private val AMOUNT_LINE_KEYWORDS =
    listOf("مبلغ", "برداشت", "واریز", "خرید", "پرداخت", "کسر", "انتقال", "شارژ", "قبض", "ریال", "تومان", "تومن")

  private val KNOWN_BANKS =
    listOf(
      "بلوبانک" to listOf("بلوبانک", "بلو بانک", "blubank", "blu"),
      "بانک ملت" to listOf("بانک ملت", "ملت", "mellat"),
      "بانک ملی" to listOf("بانک ملی", "ملی ایران", "bmi", "melli"),
      "بانک سامان" to listOf("بانک سامان", "سامان", "saman"),
      "بانک پاسارگاد" to listOf("پاسارگاد", "pasargad"),
      "بانک تجارت" to listOf("تجارت", "tejarat"),
      "بانک صادرات" to listOf("صادرات", "saderat"),
      "بانک سپه" to listOf("بانک سپه", "سپه", "sepah"),
      "بانک کشاورزی" to listOf("کشاورزی", "keshavarzi"),
      "بانک آینده" to listOf("آینده", "ayandeh"),
      "بانک شهر" to listOf("بانک شهر", "shahr"),
      "بانک رفاه" to listOf("بانک رفاه", "رفاه کارگران", "refah"),
      "بانک مسکن" to listOf("مسکن", "maskan"),
      "بانک پارسیان" to listOf("پارسیان", "parsian"),
      "بانک اقتصاد نوین" to listOf("اقتصاد نوین", "enbank"),
      "بانک سینا" to listOf("بانک سینا", "sina"),
      "بانک دی" to listOf("بانک دی", "daybank"),
      "بانک گردشگری" to listOf("گردشگری", "tourism"),
      "ویپاد" to listOf("ویپاد", "wepod"),
    )

  private val NUMBER_REGEX = Regex("""([+-]?)\s*(\d{1,3}(?:[,٬\.]\d{3})+|\d{4,12})""")

  fun parse(
    sender: String,
    body: String,
    timestampMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): ParsedBankSms? {
    val normalizedBody = normalizePersian(body)
    val normalizedSender = normalizePersian(sender)
    val lowerBody = normalizedBody.lowercase()

    // Reject OTP / verification messages that aren't actual transactions
    if (OTP_KEYWORDS.any { lowerBody.contains(it) }) {
      val hasStrongTxWord =
        lowerBody.contains("برداشت") || lowerBody.contains("واریز") || lowerBody.contains("کسر")
      if (!hasStrongTxWord) return null
    }

    val type = detectTransactionType(lowerBody) ?: return null
    val amountRial = extractAmountRial(normalizedBody) ?: return null
    if (amountRial < 1_000L) return null

    val bankName = detectBankName(normalizedSender, lowerBody)
    val suggestedCategory = guessCategoryName(lowerBody, type)
    val note = if (bankName != null) "$bankName • پیامک خودکار" else "پیامک بانکی خودکار"
    val epochDay = Instant.ofEpochMilli(timestampMillis).atZone(zoneId).toLocalDate().toEpochDay()
    val hash = computeHash(normalizedSender, timestampMillis / 60_000L, amountRial, type)

    return ParsedBankSms(
      amountRial = amountRial,
      type = type,
      suggestedCategoryName = suggestedCategory,
      note = note,
      epochDay = epochDay,
      smsHash = hash,
    )
  }

  private fun normalizePersian(text: String): String {
    val sb = StringBuilder(text.length)
    for (ch in text) {
      when (ch) {
        'ي' -> sb.append('ی')
        'ك' -> sb.append('ک')
        in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
        in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
        else -> sb.append(ch)
      }
    }
    return sb.toString()
  }

  private fun detectTransactionType(lowerBody: String): TransactionType? {
    // Check explicit signed transaction lines first (e.g., "انتقال: -500,000" or "+500,000")
    val hasExpense = EXPENSE_KEYWORDS.any { lowerBody.contains(it) }
    val hasIncome = INCOME_KEYWORDS.any { lowerBody.contains(it) }

    return when {
      hasIncome && !hasExpense -> TransactionType.INCOME
      hasExpense && !hasIncome -> TransactionType.EXPENSE
      hasIncome && hasExpense -> {
        // When both appear (e.g., "واریز به حساب ... از طریق کارت به کارت"), pick the earlier keyword
        val firstIncome = INCOME_KEYWORDS.mapNotNull { lowerBody.indexOf(it).takeIf { i -> i >= 0 } }.minOrNull() ?: Int.MAX_VALUE
        val firstExpense = EXPENSE_KEYWORDS.mapNotNull { lowerBody.indexOf(it).takeIf { i -> i >= 0 } }.minOrNull() ?: Int.MAX_VALUE
        if (firstIncome < firstExpense) TransactionType.INCOME else TransactionType.EXPENSE
      }
      else -> null
    }
  }

  private fun extractAmountRial(normalizedBody: String): Long? {
    val lines = normalizedBody.lines().map { it.trim() }.filter { it.isNotEmpty() }
    val bodyUsesToman =
      (normalizedBody.contains("تومان") || normalizedBody.contains("تومن")) &&
        !normalizedBody.contains("ریال")

    // Pass 1: Look for numbers on lines with transaction/amount keywords (skipping balance lines)
    for (line in lines) {
      if (isBalanceOrMetadataLine(line)) continue
      if (AMOUNT_LINE_KEYWORDS.any { line.contains(it) }) {
        val parsed = extractFirstAmountFromLine(line, defaultToman = bodyUsesToman)
        if (parsed != null) return parsed
      }
    }

    // Pass 2: Any non-balance line with a formatted number
    for (line in lines) {
      if (isBalanceOrMetadataLine(line)) continue
      val parsed = extractFirstAmountFromLine(line, defaultToman = bodyUsesToman)
      if (parsed != null) return parsed
    }

    return null
  }

  private fun isBalanceOrMetadataLine(line: String): Boolean {
    val hasBalanceWord = BALANCE_LINE_KEYWORDS.any { line.contains(it) }
    if (!hasBalanceWord) return false
    // If the same line has BOTH "برداشت" and "مانده" (single-line SMS), don't skip the whole line
    val hasTxWord =
      EXPENSE_KEYWORDS.any { line.contains(it) } || INCOME_KEYWORDS.any { line.contains(it) }
    return !hasTxWord
  }

  private fun extractFirstAmountFromLine(line: String, defaultToman: Boolean): Long? {
    // If a single-line SMS contains "مانده" or "موجودی", only inspect text before it
    val cutIndex =
      listOf("مانده", "موجودی")
        .mapNotNull { line.indexOf(it).takeIf { idx -> idx > 0 } }
        .minOrNull()
    val candidateText = if (cutIndex != null) line.substring(0, cutIndex) else line

    val matches = NUMBER_REGEX.findAll(candidateText)
    for (match in matches) {
      val rawNumber = match.groupValues[2]
      val digitsOnly = normalizeDigits(rawNumber)
      // Skip 16-digit card numbers, 10+ digit account numbers without separators, or 4-digit Jalali years (1390..1499)
      val hasSeparator = rawNumber.contains(',') || rawNumber.contains('٬') || rawNumber.contains('.')
      if (!hasSeparator && digitsOnly.length == 4 && digitsOnly.startsWith("14")) continue
      if (!hasSeparator && digitsOnly.length == 4 && digitsOnly.startsWith("13")) continue
      if (!hasSeparator && digitsOnly.length >= 11) continue

      val value = digitsOnly.toLongOrNull() ?: continue
      if (value < 100L) continue

      val lineIsToman =
        candidateText.contains("تومان") ||
          candidateText.contains("تومن") ||
          (defaultToman && !candidateText.contains("ریال"))
      return if (lineIsToman) value * 10L else value
    }
    return null
  }

  private fun detectBankName(normalizedSender: String, lowerBody: String): String? {
    val combined = "${normalizedSender.lowercase()} $lowerBody"
    for ((displayName, aliases) in KNOWN_BANKS) {
      if (aliases.any { combined.contains(it) }) return displayName
    }
    return null
  }

  private fun guessCategoryName(lowerBody: String, type: TransactionType): String {
    if (type == TransactionType.INCOME) {
      return when {
        lowerBody.contains("حقوق") -> "حقوق"
        lowerBody.contains("پروژه") || lowerBody.contains("فریلنس") -> "فریلنس و پروژه"
        else -> "هدیه و متفرقه"
      }
    }

    return when {
      listOf("اسنپ فود", "اسنپ‌فود", "رستوران", "کافه", "سوپرمارکت", "هایپر", "کوروش", "نان").any {
        lowerBody.contains(it)
      } -> "خوراک و رستوران"
      listOf("اسنپ", "تپسی", "بنزین", "مترو", "تاکسی", "عوارض").any { lowerBody.contains(it) } ->
        "حمل‌ونقل"
      listOf(
          "هوش مصنوعی",
          "اشتراک",
          "chatgpt",
          "openai",
          "claude",
          "gemini",
          "cursor",
          "spotify",
          "اسپاتیفای",
          "تلگرام",
          "اپل",
          "icloud",
          "vpn",
          "فیلترشکن",
          "سرور",
        )
        .any { lowerBody.contains(it) } -> "هوش مصنوعی و اشتراک‌ها"
      listOf(
          "اینترنت",
          "همراه اول",
          "ایرانسل",
          "رایتل",
          "شاتل",
          "مبین نت",
          "مبین‌نت",
          "آسیاتک",
          "پارس آنلاین",
          "مخابرات",
          "شارژ",
          "بسته",
        )
        .any { lowerBody.contains(it) } -> "اینترنت و موبایل"
      listOf("قبض", "برق", "گاز", "آب", "اجاره").any { lowerBody.contains(it) } -> "قبوض و خانه"
      listOf("داروخانه", "بیمارستان", "درمانگاه", "پزشک", "آزمایشگاه").any {
        lowerBody.contains(it)
      } -> "سلامت"
      listOf("سینما", "فیلیمو", "نماوا", "بلیت").any { lowerBody.contains(it) } -> "تفریح"
      listOf("دیجی کالا", "دیجی‌کالا", "فروشگاه", "خرید").any { lowerBody.contains(it) } -> "خرید"
      else -> "سایر هزینه‌ها"
    }
  }

  private fun computeHash(
    sender: String,
    timestampMinute: Long,
    amountRial: Long,
    type: TransactionType,
  ): String {
    val raw = "$sender|$timestampMinute|$amountRial|${type.name}"
    val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }.take(32)
  }
}
