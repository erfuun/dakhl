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
  val bankName: String? = null,
  val timestampMillis: Long = System.currentTimeMillis(),
  val sender: String? = null,
  /** See [BankSmsParser.messageKey]. */
  val messageKey: String? = null,
)

object BankSmsParser {
  private val OTP_KEYWORDS =
    listOf(
      "رمز پویا",
      "رمز دوم",
      "رمز یکبار",
      "رمز یک بار",
      "یکبار مصرف",
      "یک بار مصرف",
      "رمز اینترنتی",
      "رمز موقت",
      "رمز ورود",
      "رمز عبور",
      "رمز محرمانه",
      "رمز تراکنش",
      "رمز انتقال",
      "رمز خرید",
      "رمز پرداخت",
      "رمز تایید",
      "رمز:",
      "رمز :",
      "کد تایید",
      "کد ورود",
      "کد امنیتی",
      "کد یکبار",
      "کد یک بار",
      "کد فعالسازی",
      "کد فعال سازی",
      "کد احراز",
      "کد اعتبارسنجی",
      "کد محرمانه",
      "کد پویا",
      "کد پیامکی",
      "در اختیار دیگران قرار ندهید",
      "در اختیار غیر قرار ندهید",
      "otp",
      "passcode",
      "verification code",
      "security code",
      "one-time",
      "one time password",
      "dynamic password",
      "auth code",
      "login code",
      "confirmation code",
    )

  private val BARE_OTP_REGEX = Regex("""(?:^|[\s\n])رمز\s*[:：]?\s*\d{4,8}(?:$|[\s\n.,])""")

  /** The opt-out footer of bulk advertising SMS, e.g. "لغو11" or "لغو 11 به 100200". */
  private val AD_FOOTER_REGEX = Regex("""لغو\s*[:：]?\s*11(?!\d)""")

  private val UNPAID_BILL_NOTICE_KEYWORDS =
    listOf(
      "صادر شد",
      "صدور قبض",
      "مهلت پرداخت",
      "قابل پرداخت",
      "صورتحساب",
      "قبض میان دوره",
      "قبض میاندوره",
      "قبض پایان دوره",
      "بدهی دوره",
      "سررسید",
      "موعد پرداخت",
      "موعد قسط",
    )

  private val COMPLETED_TX_KEYWORDS =
    listOf("برداشت", "کسر", "پرداخت شد", "با موفقیت پرداخت", "پرداخت گردید", "واریز")

  private val EXPENSE_KEYWORDS =
    listOf(
      "برداشت",
      "خرید",
      "کسر",
      "پرداخت",
      "شارژ",
      "پرداخت قبض",
      "انتقال از",
      "انتقال وجه",
      "کارت به کارت",
      "بدهکار",
      "حساب شما پرید",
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
      "حساب شما نشست",
      "انتقال به محلی",
    )

  /** Transfers, which can go either way. */
  private val TRANSFER_KEYWORDS = setOf("انتقال وجه", "کارت به کارت")

  /** Expense words that also describe how or why money came in, as in "واریز از طریق کارت به کارت". */
  private val WEAK_EXPENSE_KEYWORDS =
    TRANSFER_KEYWORDS + setOf("انتقال از", "پرداخت", "پرداخت قبض")

  private val INTO_ACCOUNT_REGEX = Regex("""به\s+(?:حساب|کارت|سپرده)\s+(?:بانکی\s+)?شما""")
  private val OUT_OF_ACCOUNT_REGEX = Regex("""از\s+(?:حساب|کارت|سپرده)\s+(?:بانکی\s+)?شما""")
  private val FEE_LABEL_REGEX = Regex("""کارمزد[^\d\n]{0,15}$""")

  private val BALANCE_LINE_KEYWORDS =
    listOf(
      "مانده",
      "موجودی",
      "قابل برداشت",
      "شماره کارت",
      "کارت:",
      "حساب:",
      "شبا",
      "تاریخ",
      "ساعت",
      "شناسه قبض",
      "شناسه پرداخت",
      "شماره پیگیری",
      "کد پیگیری",
      "مشترک گرامی",
      "شماره تلفن",
      "شماره همراه",
      "شماره موبایل",
    )

  private val NON_AMOUNT_PREFIX_KEYWORDS =
    listOf(
      "شناسه",
      "پیگیری",
      "مرجع",
      "شماره",
      "تلفن",
      "موبایل",
      "همراه",
      "مشترک",
      "کارت",
      "حساب",
      "کد",
      "رمز",
      "ساعت",
      "تاریخ",
    )

  private val AMOUNT_LINE_KEYWORDS =
    listOf("مبلغ", "برداشت", "واریز", "خرید", "پرداخت", "کسر", "انتقال", "شارژ", "قبض", "ریال", "تومان", "تومن")

  /** Words that mark a plain number right after them as an amount, e.g. "برداشت: 500000". */
  private val AMOUNT_LABELS =
    listOf(
      "مبلغ",
      "برداشت",
      "واریز",
      "خرید",
      "پرداخت",
      "کسر",
      "انتقال",
      "وجه",
      "شارژ",
      "حقوق",
      "ریال",
      "تومان",
      "تومن",
    )

  private val GREGORIAN_YEAR_REGEX = Regex("""20[23]\d""")

  /** An amount right after one of [AMOUNT_LABELS]. */
  private val LABELLED_AMOUNT_REGEX =
    Regex("""(?:${AMOUNT_LABELS.joinToString("|")})[ \t:：()=+-]*\d""")

  /** A label with a kind of payment, right before a plain amount, e.g. "خرید پایانه 530000". */
  private val DESCRIBED_LABEL_REGEX =
    Regex("""(?:برداشت|خرید|پرداخت)\s+(?:از\s+)?(?:پایانه|خودپرداز|اینترنتی|شتابی)(?:\s+فروش)?\s*[:：]?\s*$""")

  /** Money that moved, which account messages describe and advertising with a price doesn't. */
  private val ACCOUNT_MOVEMENT_REGEX =
    Regex("""(?:برداشت|واریز|کسر|انتقال|افزایش موجودی)\D{0,20}\d""")

  /**
   * A stated account balance, which some banks mask, but not a remaining data or call quota, which
   * advertising mentions.
   */
  private val BALANCE_REGEX =
    Regex(
      """(?:مانده|(?<!(?:افزایش|کاهش)\s)موجودی)(?![^\d\n]{0,20}(?:بسته|حجم|ترافیک|اینترنت|مکالمه|پیامک))[^\d\n*]{0,20}(?:\*{4,}|(?:\d{1,3}(?:[,٬.]\d{3})+|\d{4,})(?![,٬.]?\d|[^\S\n]*(?:گیگ|مگ|دقیقه|پیامک|[kmg]b|gig|meg|min|sms)))""",
      RegexOption.IGNORE_CASE,
    )

  /** Text whose digits are never an amount: links, phone numbers, masked numbers and dates like "1009 - 11:32". */
  private val LOOK_ALIKE_REGEX =
    Regex(
      """https?://\S+|\+98[1-9]\d{9}(?!\d)|(?<![\d,٬.])\d[\d/]*\*{2,}[\d/*]*|(?<!\d)(?:0\d|1[0-2])[0-3]\d\s*-\s*\d{1,2}:\d{2}"""
    )

  /** Account numbers and dates such as "210.800.1234567.1", "140-850-1234567-1" or "1405/10/09". */
  private val REFERENCE_REGEX = Regex("""(?<![\d,٬.])\d+(?:[.\-/*x]+\d+){2,}(?![\d,٬])""")
  private val DOT_GROUPED_REGEX = Regex("""\d{1,3}(?:\.\d{3})+""")

  private val SIGNED_AMOUNT_REGEX = Regex("""\d{1,3}(?:[,٬]\d{3})+[+-](?=\s|$)""")

  private val EXPLICIT_BANK_ALIASES =
    listOf(
      "بلوبانک" to listOf("بلوبانک", "بلو بانک", "blubank", "blu bank"),
      "ویپاد" to listOf("ویپاد", "wepod"),
      "بانکینو" to listOf("بانکینو", "bankino"),
      "امیدبانک" to listOf("امیدبانک", "امید بانک", "omidbank"),
      "بانک ملت" to listOf("بانک ملت", "mellat", "bankmellat", "behpardakht"),
      "بانک ملی" to listOf("بانک ملی", "ملی ایران", "melli", "bankmelli", "bmi", "بام ملی"),
      "بانک سامان" to listOf("بانک سامان", "saman", "samanbank", "sb24"),
      "بانک پاسارگاد" to listOf("بانک پاسارگاد", "pasargad", "bpi"),
      "بانک تجارت" to listOf("بانک تجارت", "tejarat", "tejaratbank"),
      "بانک صادرات" to listOf("بانک صادرات", "saderat", "bsi"),
      "بانک سپه" to listOf("بانک سپه", "sepah", "banksepah"),
      "بانک کشاورزی" to listOf("بانک کشاورزی", "keshavarzi", "bki"),
      "بانک آینده" to listOf("بانک آینده", "ayandeh", "ba24"),
      "بانک شهر" to listOf("بانک شهر", "shahrbank", "shahr bank", "citybank"),
      "بانک رفاه" to listOf("بانک رفاه", "رفاه کارگران", "refah", "refahbank"),
      "بانک مسکن" to listOf("بانک مسکن", "maskan", "bankmaskan"),
      "بانک پارسیان" to listOf("بانک پارسیان", "parsian", "pec"),
      "بانک اقتصاد نوین" to listOf("بانک اقتصاد نوین", "اقتصاد نوین", "enbank", "eghtesad"),
      "بانک سینا" to listOf("بانک سینا", "sinabank", "sina bank"),
      "بانک دی" to listOf("بانک دی", "daybank", "day bank"),
      "بانک گردشگری" to listOf("بانک گردشگری", "tourismbank", "tourism bank", "gardeshgari"),
      "بانک مهر ایران" to
        listOf("بانک مهر ایران", "قرض الحسنه مهر", "مهر ایران", "mehriran", "qmehriran", "qmb"),
      "بانک رسالت" to listOf("بانک رسالت", "قرض الحسنه رسالت", "resalat", "rqbank"),
      "بانک کارآفرین" to listOf("بانک کارآفرین", "کارآفرین", "karafarin"),
      "پست بانک" to listOf("پست بانک", "postbank", "post bank"),
      "بانک ایران زمین" to listOf("بانک ایران زمین", "ایران زمین", "iranzamin", "izbank"),
      "بانک خاورمیانه" to listOf("بانک خاورمیانه", "خاورمیانه", "middleeast", "khavarmianeh"),
      "بانک سرمایه" to listOf("بانک سرمایه", "sarmayeh", "sarmaye"),
      "مؤسسه اعتباری ملل" to listOf("موسسه اعتباری ملل", "بانک ملل", "melal"),
      "بانک توسعه تعاون" to listOf("بانک توسعه تعاون", "توسعه تعاون", "ttbank"),
      "بانک صنعت و معدن" to listOf("بانک صنعت و معدن", "صنعت و معدن", "bim"),
      "بانک توسعه صادرات" to listOf("بانک توسعه صادرات", "توسعه صادرات", "edbi"),
    )

  private val SHORT_CODE_BANKS =
    mapOf(
      "200040" to "بانک ملت",
      "2000400" to "بانک ملت",
      "20004000" to "بانک ملت",
      "20002010" to "بلوبانک",
      "200020100" to "بلوبانک",
      "200014" to "بانک ملی",
      "2000140" to "بانک ملی",
      "20001440" to "بانک ملی",
      "300014" to "بانک ملی",
      "200033" to "بانک پاسارگاد",
      "300033" to "بانک پاسارگاد",
      "200024" to "بانک سپه",
      "300024" to "بانک سپه",
      "20002400" to "بانک سپه",
      "200060" to "بانک کشاورزی",
      "300060" to "بانک کشاورزی",
      "200090" to "بانک آینده",
      "30009010" to "بانک آینده",
      "3000722" to "بانک صادرات",
      "2000722" to "بانک صادرات",
      "3000811" to "بانک تجارت",
      "2000811" to "بانک تجارت",
      "200050" to "بانک پارسیان",
      "300050" to "بانک پارسیان",
      "200080" to "بانک رفاه",
      "300080" to "بانک رفاه",
      "30001818" to "بانک سامان",
      "20001818" to "بانک سامان",
      "200016" to "بانک مسکن",
      "300016" to "بانک مسکن",
      "200070" to "بانک شهر",
      "300070" to "بانک شهر",
      "200099" to "بانک سینا",
      "300099" to "بانک سینا",
      "200041" to "بانک مهر ایران",
      "300041" to "بانک مهر ایران",
      "700717" to "بانک ملی",
      "6715000" to "بانک سپه",
      "9999987641" to "بلوبانک",
      "200042" to "بانک رسالت",
      "300042" to "بانک رسالت",
    )

  // 8-digit prefixes checked before 6-digit Shaparak BINs (e.g. BluBank vs Saman)
  private val CARD_BIN_BANKS =
    listOf(
      "62198619" to "بلوبانک",
      "610433" to "بانک ملت",
      "603799" to "بانک ملی",
      "621986" to "بانک سامان",
      "502229" to "بانک پاسارگاد",
      "585983" to "بانک تجارت",
      "627353" to "بانک تجارت",
      "603769" to "بانک صادرات",
      "589210" to "بانک سپه",
      "627381" to "بانک سپه",
      "636949" to "بانک سپه",
      "505801" to "بانک سپه",
      "639599" to "بانک سپه",
      "603770" to "بانک کشاورزی",
      "639217" to "بانک کشاورزی",
      "636214" to "بانک آینده",
      "504706" to "بانک شهر",
      "502806" to "بانک شهر",
      "589463" to "بانک رفاه",
      "628023" to "بانک مسکن",
      "622106" to "بانک پارسیان",
      "627884" to "بانک پارسیان",
      "639194" to "بانک پارسیان",
      "627412" to "بانک اقتصاد نوین",
      "639346" to "بانک سینا",
      "502938" to "بانک دی",
      "505416" to "بانک گردشگری",
      "606373" to "بانک مهر ایران",
      "504172" to "بانک رسالت",
      "627488" to "بانک کارآفرین",
      "502910" to "بانک کارآفرین",
      "627760" to "پست بانک",
      "505785" to "بانک ایران زمین",
      "585947" to "بانک خاورمیانه",
      "639607" to "بانک سرمایه",
      "606256" to "مؤسسه اعتباری ملل",
      "628157" to "مؤسسه اعتباری ملل",
      "502908" to "بانک توسعه تعاون",
      "627961" to "بانک صنعت و معدن",
      "627648" to "بانک توسعه صادرات",
    )

  private val STANDALONE_PERSIAN_BANK_KEYWORDS =
    listOf(
      "بانک ملت" to "ملت",
      "بانک سامان" to "سامان",
      "بانک پاسارگاد" to "پاسارگاد",
      "بانک تجارت" to "تجارت",
      "بانک صادرات" to "صادرات",
      "بانک سپه" to "سپه",
      "بانک کشاورزی" to "کشاورزی",
      "بانک پارسیان" to "پارسیان",
      "بانک گردشگری" to "گردشگری",
      "بانک رفاه" to "رفاه",
      "بانک سینا" to "سینا",
      "بانک رسالت" to "رسالت",
      "بانک سرمایه" to "سرمایه",
    )

  /** An amount, with its direction if the bank showed it as a sign. */
  private data class Amount(
    val rial: Long,
    val signedType: TransactionType?,
    /** Written like an amount: with separators, a currency or a sign. */
    val isFormatted: Boolean,
    /** Follows a word such as "برداشت". */
    val isLabelled: Boolean,
    val isFee: Boolean,
    val hasUnit: Boolean,
    val line: String,
    val isCertain: Boolean = false,
  )

  private val PERSON_NAMES = setOf("saman", "سامان", "سینا")

  /** How Blu titles its messages. */
  private const val BLU_TITLE = "بلو"

  private val CARD_CANDIDATE_REGEX = Regex("""(?<!\d)(\d{4}[-\s]?\d{2,4}(?:[-\s*]?\d{0,4}){1,3})(?!\d)""")

  private val NUMBER_REGEX = Regex("""([+-]?)\s*(\d{1,3}(?:[,٬\.]\d{3})+(?!\d)|\d{4,12})""")

  fun read(
    sender: String,
    body: String,
    timestampMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
    origin: MessageOrigin = MessageOrigin.UNVERIFIED,
  ): BankMessageReading {
    val normalizedBody = normalizePersian(body)
    val normalizedSender = normalizePersian(sender)
    val lowerBody = normalizedBody.lowercase()

    // Always reject OTP / verification messages — even if they mention "برداشت"/"واریز" as context
    if (isOtpMessage(lowerBody)) return BankMessageReading.NotTransaction

    // Some account messages carry the footer too, but those state a movement and a balance
    val statesBalance = BALANCE_REGEX.containsMatchIn(lowerBody)
    val hasAdFooter = AD_FOOTER_REGEX.containsMatchIn(lowerBody)
    val describesMovement = statesBalance && ACCOUNT_MOVEMENT_REGEX.containsMatchIn(lowerBody)
    if (hasAdFooter && !describesMovement) return BankMessageReading.NotTransaction

    val senderIsBank = isBankSender(normalizedSender)
    val messageDoubts =
      BankMessageClassifier.doubtsAbout(
        text = lowerBody,
        origin = origin,
        normalizedSender = SmsSenderFilter.normalizeSender(sender),
        senderIsBank = senderIsBank,
        opensWithBankName = opensWithBankName(lowerBody),
        statesBalance = statesBalance,
        hasAdFooter = hasAdFooter,
      ) ?: return BankMessageReading.NotTransaction
    val doubts = messageDoubts.toMutableSet()

    // Reject unpaid bill notices / invoice reminders (e.g. "قبض شما صادر شد", "قابل پرداخت")
    if (UNPAID_BILL_NOTICE_KEYWORDS.any { lowerBody.contains(it) }) {
      if (COMPLETED_TX_KEYWORDS.none { lowerBody.contains(it) }) {
        return BankMessageReading.NotTransaction
      }
      if (!statesBalance && !BankMessageClassifier.saysCompleted(lowerBody)) {
        doubts += BankMessageDoubt.NOT_COMPLETED
      }
    }

    val amount =
      extractAmount(normalizedBody, statesBalance) ?: return BankMessageReading.NotTransaction
    if (amount.rial < 1_000L) return BankMessageReading.NotTransaction
    // Notifications can cut a message short in the middle of the amount
    val isCutShort = body.trimEnd().let { it.endsWith("…") || it.endsWith("...") }
    if (!amount.isCertain || (isCutShort && !statesBalance)) doubts += BankMessageDoubt.AMOUNT

    val direction = detectDirection(lowerBody, amount)
    if (direction.type == null && !statesBalance && doubts.any { it.isAboutSender }) {
      return BankMessageReading.NotTransaction
    }
    if (!direction.isCertain) doubts += BankMessageDoubt.TYPE

    val parsed =
      describe(
        sender = sender,
        body = body,
        timestampMillis = timestampMillis,
        amountRial = amount.rial,
        type = direction.type ?: TransactionType.EXPENSE,
        zoneId = zoneId,
      )
    return if (doubts.isEmpty()) {
      BankMessageReading.Transaction(parsed)
    } else {
      BankMessageReading.Unsure(parsed, doubts)
    }
  }

  /** Builds the transaction for a message whose amount and type are already known. */
  fun describe(
    sender: String,
    body: String,
    timestampMillis: Long,
    amountRial: Long,
    type: TransactionType,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): ParsedBankSms {
    val lowerBody = normalizePersian(body).lowercase()
    val normalizedSender = normalizePersian(sender)
    val bankName = detectBankName(normalizedSender, lowerBody)
    return ParsedBankSms(
      amountRial = amountRial,
      type = type,
      suggestedCategoryName = guessCategoryName(lowerBody, type),
      note = if (bankName != null) "$bankName • پیامک خودکار" else "پیامک بانکی خودکار",
      epochDay = Instant.ofEpochMilli(timestampMillis).atZone(zoneId).toLocalDate().toEpochDay(),
      smsHash =
        computeHash(bankName ?: normalizedSender, timestampMillis / 60_000L, amountRial, type),
      bankName = bankName,
      timestampMillis = timestampMillis,
      sender = SmsSenderFilter.normalizeSender(sender).ifEmpty { null },
      messageKey = messageKey(body),
    )
  }

  /** Identifies a message by its text, ignoring how spaces, digits, letters and marks are encoded. */
  fun messageKey(body: String): String =
    sha256(normalizePersian(body).lowercase().filter { it.isLetterOrDigit() || it in "+-" })

  fun isOtpMessage(lowerNormalizedBody: String): Boolean {
    if (OTP_KEYWORDS.any { lowerNormalizedBody.contains(it) }) return true
    return BARE_OTP_REGEX.containsMatchIn(lowerNormalizedBody)
  }

  private fun normalizePersian(text: String): String {
    val sb = StringBuilder(text.length)
    for (ch in text) {
      when (ch) {
        'ي', 'ئ' -> sb.append('ی')
        'ك' -> sb.append('ک')
        'ة' -> sb.append('ه')
        'أ', 'إ' -> sb.append('ا')
        '\u200C' -> sb.append(' ')
        in '۰'..'۹' -> sb.append(('0'.code + (ch.code - '۰'.code)).toChar())
        in '٠'..'٩' -> sb.append(('0'.code + (ch.code - '٠'.code)).toChar())
        else -> sb.append(ch)
      }
    }
    return sb.toString()
  }

  private class Direction(val type: TransactionType?, val isCertain: Boolean)

  private fun detectDirection(lowerBody: String, amount: Amount): Direction {
    if (amount.signedType != null) return Direction(amount.signedType, isCertain = true)

    val intoAccount = INTO_ACCOUNT_REGEX.containsMatchIn(lowerBody)
    val outOfAccount = OUT_OF_ACCOUNT_REGEX.containsMatchIn(lowerBody)
    if (intoAccount != outOfAccount) {
      val type = if (intoAccount) TransactionType.INCOME else TransactionType.EXPENSE
      return Direction(type, isCertain = true)
    }

    // "بازپرداخت" can be a refund or a loan payment, so let the other words decide first
    val text = lowerBody.replace("بازپرداخت", " ")
    val income = INCOME_KEYWORDS.filter { text.contains(it) }
    val expense = EXPENSE_KEYWORDS.filter { text.contains(it) }
    return when {
      income.isEmpty() && expense.isEmpty() ->
        Direction(TransactionType.EXPENSE.takeIf { text != lowerBody }, isCertain = false)
      income.isEmpty() ->
        Direction(TransactionType.EXPENSE, isCertain = expense.any { it !in TRANSFER_KEYWORDS })
      expense.all { it in WEAK_EXPENSE_KEYWORDS } -> Direction(TransactionType.INCOME, isCertain = true)
      else -> {
        // Both kinds of words, so trust only the ones next to the amount
        val nearIncome = INCOME_KEYWORDS.any { amount.line.contains(it) }
        val nearExpense = EXPENSE_KEYWORDS.any { amount.line.contains(it) }
        when {
          nearIncome != nearExpense ->
            Direction(
              if (nearIncome) TransactionType.INCOME else TransactionType.EXPENSE,
              isCertain = true,
            )
          income.minOf { text.indexOf(it) } < expense.minOf { text.indexOf(it) } ->
            Direction(TransactionType.INCOME, isCertain = false)
          else -> Direction(TransactionType.EXPENSE, isCertain = false)
        }
      }
    }
  }

  private fun extractAmount(normalizedBody: String, statesBalance: Boolean): Amount? {
    val lines = hideLookAlikes(normalizedBody).lines().map { it.trim() }.filter { it.isNotEmpty() }
    val mentionsToman = normalizedBody.contains("تومان") || normalizedBody.contains("تومن")
    val mentionsRial = normalizedBody.contains("ریال")
    val bodyUsesToman = mentionsToman && !mentionsRial
    // "خرید پایانه 530000" states the amount, but with "مبلغ: 50000" as well it states the terminal
    val allowDescribed = !LABELLED_AMOUNT_REGEX.containsMatchIn(normalizedBody)

    // Lines with transaction/amount words come first
    val (labelled, others) =
      lines
        .filterNot { isBalanceOrMetadataLine(it) }
        .partition { line -> AMOUNT_LINE_KEYWORDS.any { line.contains(it) } }
    val labelledAmounts = labelled.map { amountsIn(it, bodyUsesToman, statesBalance, allowDescribed) }
    val otherAmounts = others.map { amountsIn(it, bodyUsesToman, statesBalance, allowDescribed) }

    val fromLabelled = labelledAmounts.mapNotNull { mainAmount(it) }
    val fromOthers = otherAmounts.mapNotNull { mainAmount(it) }
    val chosen =
      fromLabelled.firstOrNull { !it.isFee }
        ?: fromLabelled.firstOrNull()
        ?: fromOthers.firstOrNull { it.isFormatted }
        ?: fromOthers.firstOrNull()
        ?: return null

    val alternatives = if (fromLabelled.isNotEmpty()) labelledAmounts else otherAmounts
    val hasRival =
      alternatives.flatten().any {
        it.rial != chosen.rial && !it.isFee && (it.isFormatted || !chosen.isFormatted)
      }
    val isUnitClear = chosen.hasUnit || !(mentionsToman && mentionsRial)
    return chosen.copy(
      isCertain = !hasRival && isUnitClear && (chosen.isFormatted || chosen.isLabelled)
    )
  }

  private fun mainAmount(amounts: List<Amount>): Amount? {
    val candidates = amounts.filterNot { it.isFee }.ifEmpty { amounts }
    return candidates.firstOrNull { it.isFormatted } ?: candidates.firstOrNull()
  }

  /** Replaces them with "#" instead of spaces, so a dash before a date doesn't look like a minus sign. */
  private fun hideLookAlikes(text: String): String =
    text
      .replace(LOOK_ALIKE_REGEX) { "#".repeat(it.value.length) }
      .replace(REFERENCE_REGEX) {
        if (DOT_GROUPED_REGEX.matches(it.value)) it.value else "#".repeat(it.value.length)
      }

  private fun isBalanceOrMetadataLine(line: String): Boolean {
    val hasBalanceWord = BALANCE_LINE_KEYWORDS.any { line.contains(it) }
    if (!hasBalanceWord) return false
    // If the same line has BOTH "برداشت" and "مانده" (single-line SMS), don't skip the whole line
    val text = line.replace("قابل برداشت", " ")
    val hasTxWord =
      EXPENSE_KEYWORDS.any { text.contains(it) } || INCOME_KEYWORDS.any { text.contains(it) }
    if (hasTxWord) return false
    // Some banks write the direction only as a sign, e.g. "پایا: 500,000+ حساب: 12345 مانده: ..."
    val signedAmount = SIGNED_AMOUNT_REGEX.find(line) ?: return true
    val balanceStart = line.indexOfAny(listOf("مانده", "موجودی"))
    return balanceStart in 0 until signedAmount.range.first
  }

  /** "+" means money came in. "-" can also be a separator, as in "واریز-500,000". */
  private fun typeFromSign(line: String, match: MatchResult): TransactionType? {
    val (sign, number) = match.destructured
    val end = match.range.last + 1
    val isLeading = sign.isNotEmpty()
    val isTrailing = line.getOrNull(end + 1)?.isWhitespace() ?: true
    val signs = listOfNotNull(sign.firstOrNull().takeIf { isLeading }, line.getOrNull(end).takeIf { isTrailing })
    val before = line.substring(0, match.range.first)
    return when {
      '+' in signs -> TransactionType.INCOME
      '-' in signs && INCOME_KEYWORDS.none { before.contains(it) } -> TransactionType.EXPENSE
      else -> null
    }
  }

  private fun amountsIn(
    line: String,
    defaultToman: Boolean,
    statesBalance: Boolean,
    allowDescribed: Boolean,
  ): List<Amount> {
    // If a single-line SMS contains "مانده" or "موجودی", only inspect text before it
    val cutIndex =
      listOf("مانده", "موجودی")
        .mapNotNull { line.indexOf(it).takeIf { idx -> idx > 0 } }
        .minOrNull()
    val candidateText = if (cutIndex != null) line.substring(0, cutIndex) else line

    val matches = NUMBER_REGEX.findAll(candidateText).toList()
    val amounts = mutableListOf<Amount>()

    for (match in matches) {
      val rawNumber = match.groupValues[2]
      val digitsOnly = normalizeDigits(rawNumber)
      val hasSeparator = rawNumber.contains(',') || rawNumber.contains('٬') || rawNumber.contains('.')

      val trailingWindow =
        candidateText.substring(
          (match.range.last + 1).coerceAtMost(candidateText.length),
          (match.range.last + 14).coerceAtMost(candidateText.length),
        )
      val hasImmediateCurrency =
        trailingWindow.contains("ریال") ||
          trailingWindow.contains("تومان") ||
          trailingWindow.contains("تومن")

      // Skip phone numbers, years, card/account numbers, and bill/tracking IDs
      if (!hasSeparator) {
        if (digitsOnly.startsWith("0")) continue
        if (digitsOnly.length == 4 && (digitsOnly.startsWith("14") || digitsOnly.startsWith("13"))) {
          continue
        }
        // Iranian mobile numbers without leading 0 (e.g. 913476502 / 9134765021) or +989...
        if (
          !hasImmediateCurrency &&
            ((digitsOnly.length in 9..10 && digitsOnly.startsWith("9")) ||
              (digitsOnly.length >= 11 && digitsOnly.startsWith("989")))
        ) {
          continue
        }
        if (digitsOnly.length >= 10 && !hasImmediateCurrency) continue

        val prefixWindow =
          candidateText.substring((match.range.first - 24).coerceAtLeast(0), match.range.first)
        if (!hasImmediateCurrency && isPrecededByNonAmountLabel(prefixWindow)) {
          continue
        }
        if (!hasImmediateCurrency) {
          if (GREGORIAN_YEAR_REGEX.matches(digitsOnly)) continue
          if (!statesBalance && !isMarkedAsAmount(candidateText, match, allowDescribed)) continue
        }
      }

      val value = digitsOnly.toLongOrNull() ?: continue
      if (value < 100L) continue

      val lineIsToman =
        trailingWindow.contains("تومان") ||
          trailingWindow.contains("تومن") ||
          (!trailingWindow.contains("ریال") &&
            (candidateText.contains("تومان") ||
              candidateText.contains("تومن") ||
              (defaultToman && !candidateText.contains("ریال"))))
      val amountRial = if (lineIsToman) value * 10L else value

      val before = candidateText.substring(0, match.range.first)
      val label = before.takeLastWhile { !it.isDigit() && it != '#' }
      val signedType = typeFromSign(candidateText, match)
      amounts +=
        Amount(
          rial = amountRial,
          signedType = signedType,
          isFormatted = hasSeparator || hasImmediateCurrency || signedType != null,
          isLabelled = AMOUNT_LABELS.any { label.contains(it) },
          isFee = FEE_LABEL_REGEX.containsMatchIn(label),
          hasUnit = listOf("ریال", "تومان", "تومن").any { candidateText.contains(it) },
          line = candidateText,
        )
    }
    return amounts
  }

  /**
   * Whether a number without separators or a currency is still an amount: right after an amount label,
   * or signed at the start of its line. Otherwise it may be an opt-out number or part of a link.
   */
  private fun isMarkedAsAmount(
    line: String,
    match: MatchResult,
    allowDescribed: Boolean,
  ): Boolean {
    val before = line.substring(0, match.range.first)
    if (before.isBlank() && match.groupValues[1].isNotEmpty()) return true
    val label = before.trimEnd { it.isWhitespace() || it in ":：()=+-" }
    return AMOUNT_LABELS.any { label.endsWith(it) } ||
      (allowDescribed && DESCRIBED_LABEL_REGEX.containsMatchIn(before))
  }

  private fun isPrecededByNonAmountLabel(prefixWindow: String): Boolean {
    val lastNonAmountIdx =
      NON_AMOUNT_PREFIX_KEYWORDS.mapNotNull { kw ->
          prefixWindow.lastIndexOf(kw).takeIf { it >= 0 }
        }
        .maxOrNull() ?: return false
    val lastAmountIdx =
      listOf("مبلغ", "برداشت", "واریز", "خرید", "پرداخت", "کسر", "بابت")
        .mapNotNull { kw -> prefixWindow.lastIndexOf(kw).takeIf { it >= 0 } }
        .maxOrNull() ?: -1
    return lastNonAmountIdx > lastAmountIdx
  }

  private fun isBankSender(normalizedSender: String): Boolean {
    if (detectBankName(normalizedSender, "") == null) return false
    // Notifications show contact names, and some banks share theirs with people
    val sender = normalizedSender.lowercase()
    val mayBePerson = sender.split(Regex("""\s+""")).any { it in PERSON_NAMES }
    return !mayBePerson || sender.contains("bank") || sender.contains("بانک")
  }

  private fun opensWithBankName(lowerBody: String): Boolean {
    val opening = lowerBody.trimStart { !it.isLetterOrDigit() }.lineSequence().first().take(40)
    return opening.trim() == BLU_TITLE ||
      EXPLICIT_BANK_ALIASES.any { (_, aliases) -> aliases.any { opening.startsWith(it) } } ||
      (opening.startsWith("بانک ") && detectBankName("", opening) != null)
  }

  private fun detectBankName(normalizedSender: String, lowerBody: String): String? {
    val senderLower = normalizedSender.lowercase()
    val combined = "$senderLower $lowerBody"

    bankFromSenderName(senderLower)?.let { return it }
    if (lowerBody.lineSequence().first().trim() == BLU_TITLE) return "بلوبانک"

    // 1. Explicit full Persian bank names & word-bounded English sender/brand aliases
    for ((displayName, aliases) in EXPLICIT_BANK_ALIASES) {
      if (aliases.any { alias -> containsBankAlias(combined, alias) }) {
        return displayName
      }
    }

    // 2. Known Iranian bank SMS numeric short codes
    val senderDigits = normalizeDigits(normalizedSender).removePrefix("0098").removePrefix("98").trimStart('0')
    if (senderDigits.isNotEmpty()) {
      // Some operators add the country code twice, e.g. +9898200014
      val bank = SHORT_CODE_BANKS[senderDigits] ?: SHORT_CODE_BANKS[senderDigits.removePrefix("98")]
      if (bank != null) return bank
    }

    // 3. Shaparak 6/8-digit card BIN prefixes in the SMS body (e.g. 6104-33**-****-1234)
    for (match in CARD_CANDIDATE_REGEX.findAll(lowerBody)) {
      val digits = normalizeDigits(match.value)
      if (digits.length < 6) continue
      for ((bin, bankName) in CARD_BIN_BANKS) {
        if (digits.startsWith(bin)) return bankName
      }
    }

    // 4. Standalone Persian bank keywords matched strictly on Persian word boundaries
    //    (prevents e.g. "سامانه" from matching "سامان")
    for ((displayName, keyword) in STANDALONE_PERSIAN_BANK_KEYWORDS) {
      val regex = Regex("""(?<![\u0600-\u06FF])${Regex.escape(keyword)}(?![\u0600-\u06FF])""")
      if (regex.containsMatchIn(combined)) {
        return displayName
      }
    }

    return null
  }

  /** Matches names such as "BankSaderat", "PARSIANBANK" and "Bank Shahr", however they are written. */
  private fun bankFromSenderName(senderLower: String): String? {
    if (!senderLower.contains("bank")) return null
    val key = bankNameKey(senderLower)
    if (key.isEmpty()) return null
    return EXPLICIT_BANK_ALIASES.firstOrNull { (_, aliases) ->
        aliases.any { bankNameKey(it) == key }
      }
      ?.first
  }

  private fun bankNameKey(name: String): String =
    name.filter { it in 'a'..'z' || it in '0'..'9' }.removePrefix("bank").removeSuffix("bank")

  private fun containsBankAlias(text: String, alias: String): Boolean {
    val isAscii = alias.all { it.code < 128 }
    return if (isAscii) {
      Regex("""(?<![a-z0-9])${Regex.escape(alias)}(?![a-z0-9])""").containsMatchIn(text)
    } else {
      text.contains(alias)
    }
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
    return sha256(raw)
  }

  private fun sha256(text: String): String {
    val bytes = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }.take(32)
  }
}
