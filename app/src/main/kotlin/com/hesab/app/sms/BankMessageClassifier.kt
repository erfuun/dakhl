package com.hesab.app.sms

/** Where a message came from, which decides how much proof it needs before it is recorded. */
enum class MessageOrigin {
  /** Any sender. The message itself has to show that it is from a bank. */
  UNVERIFIED,
  /** A sender on the user's allowed list, treated like a known bank. */
  APPROVED_SENDER,
  /** Text the user pasted in order to record it. */
  PASTED,
}

/**
 * Tells messages about completed bank transactions from ads, offers, reminders, approval codes and
 * personal messages. Expects text normalized by [BankSmsParser].
 */
internal object BankMessageClassifier {
  private val APPROVAL_CODE = Regex("""کد\s+مجوز|کد\s*[:：]?\s*\d{4,8}\s+را""")
  private val NOT_DONE_YET =
    Regex(
      """در\s*صورت\s+تایید|درخواست\s+(?:پرداخت|انتقال|برداشت)|در\s+(?:حال|دست)\s+(?:بررسی|انجام|پردازش)|در\s+انتظار|(?:برداشت|کسر|واریز|پرداخت|انتقال|داده|انجام)\s+خواهد\s+(?:شد|گردید)|(?:برداشت|کسر|واریز|پرداخت)\s+می\s*(?:شود|گردد)|(?:واریز|پرداخت|انتقال|منتقل|خرید)\s+(?:کنید|نمایید|فرمایید|بفرمایید)"""
    )
  private val FAILED = Regex("""ناموفق|انجام\s+نشد|لغو\s+شد|موجودی\s+(?:\S+\s+){0,2}کافی\s+نیست""")
  private val REFUND = Regex("""(?:برگشت|بازگشت)\s+(?:وجه|مبلغ)|واریز\s+(?:شد|گردید)""")

  private val MONEY_BACK = Regex("""برگشت|بازگشت|عودت|بازگرد""")
  private val PROMISED = Regex("""خواهد\s+(?:شد|گردید)|می\s*(?:شود|گردد)""")

  private val COMPLETED =
    Regex(
      """(?:برداشت|واریز|کسر|پرداخت|انتقال|منتقل|خرید|خریداری|انجام|داده|شارژ)\s+(?:شد|گردید|یافت|شده\s+است)(?![\u0600-\u06FF])|با\s+موفقیت|حساب\s+شما\s+(?:نشست|پرید)"""
    )
  private val LABELLED_AMOUNT =
    Regex(
      """(?:مبلغ|برداشت|واریز|خرید|پرداخت|کسر|انتقال|وجه|شارژ|حقوق|قبض)(?:[^\d\n:：]{0,25}[:：]|\s+(?:از\s+)?(?:پایانه|خودپرداز|اینترنتی|شتابی)(?:\s+فروش)?)?\s*[+-]?\s*\d"""
    )

  /** A card or account number, often masked, but not an amount as in "به حساب شما 500000 ریال". */
  private val ACCOUNT_NUMBER =
    Regex(
      """(?:کارت|حساب|سپرده)(?:\s+(?:شما|شماره))*\s*[:：]?\s*[*x]*\d[\d*x./-]{3,}+(?![,٬]\d)(?!\s*(?:ریال|تومان|تومن))"""
    )

  /** An amount whose direction is only a sign, e.g. "-750,000" on its own line or "640,000-". */
  private val SIGNED_AMOUNT =
    Regex("""(?m)^\s*[+-]\s?\d{1,3}(?:[,٬]\d{3})+|\d{1,3}(?:[,٬]\d{3})+\s?[+-](?=\s|$)""")

  private val PROMOTION =
    Regex(
      """تخفیف|جایزه|جوایز|قرعه\s*کشی|جشنواره|برنده|همین\s+حالا|با\s+خرید|برای\s+خرید|کلیک\s+کنید|شماره\s*گیری"""
    )

  /** Also found in real transactions, e.g. "خرید کارت هدیه". */
  private val POSSIBLE_PROMOTION = Regex("""هدیه|پیشنهاد|فرصت""")

  /** Bank news about limits, loans and accounts. */
  private val NOTICE = Regex("""سقف|تسهیلات|اقساط|قسط|افتتاح\s+حساب|اعتبارسنجی|نرخ\s+سود""")

  // "خرید اینترنتی" is an online card purchase, not an internet package
  private val MOBILE_SERVICE = Regex("""شارژ|بسته|اینترنت(?!ی)|سیم\s*کارت""")
  private val MOBILE_OPERATOR = Regex("""اعتبار\s+شما|مشترک\s+گرامی|گیگ|مگابایت""")

  private val SHOP_OR_BILL = Regex("""سفارش|مرسوله|فاکتور|جریمه|شناسه\s+(?:قبض|پرداخت)""")
  private val CHAT = Regex("""سلام|مرسی|ممنون|عزیزم|داداش""")
  private val LINK = Regex("""https?://|www\.|[a-z0-9-]+\.(?:ir|com|net|org|link)(?![a-z])""")

  private val PERSONAL_NUMBER = Regex("""0?9[0-49]\d{8}""")

  fun isPersonalNumber(normalizedSender: String): Boolean =
    PERSONAL_NUMBER.matches(normalizedSender)

  fun saysCompleted(text: String): Boolean = COMPLETED.containsMatchIn(text)

  /**
   * Returns what is doubtful about the transaction in [text]: nothing if it is clearly from a bank and
   * completed, or null if it isn't a transaction.
   *
   * @param senderIsBank the sender is a known bank
   * @param opensWithBankName the text starts with the name of a known bank
   * @param statesBalance the text states the account balance
   * @param hasAdFooter the text ends like bulk advertising
   */
  fun doubtsAbout(
    text: String,
    origin: MessageOrigin,
    normalizedSender: String,
    senderIsBank: Boolean,
    opensWithBankName: Boolean,
    statesBalance: Boolean,
    hasAdFooter: Boolean,
  ): Set<BankMessageDoubt>? {
    val completed = saysCompleted(text)
    val doubts = mutableSetOf<BankMessageDoubt>()

    if (APPROVAL_CODE in text) return null
    if (FAILED in text) {
      if (PROMISED in text || MONEY_BACK !in text && REFUND !in text) return null
      if (REFUND !in text) doubts += BankMessageDoubt.NOT_COMPLETED
    }
    if (NOT_DONE_YET in text) {
      if (!completed && !statesBalance) return null
      if (!completed || !statesBalance) doubts += BankMessageDoubt.NOT_COMPLETED
    }
    if (origin == MessageOrigin.PASTED) return doubts

    val statesTransaction = completed || LABELLED_AMOUNT in text || SIGNED_AMOUNT in text
    val trustedSender = senderIsBank || origin == MessageOrigin.APPROVED_SENDER
    if (!trustedSender) {
      doubts +=
        senderDoubts(
          text = text,
          isPersonal = isPersonalNumber(normalizedSender),
          opensWithBankName = opensWithBankName,
          statesBalance = statesBalance,
          statesTransaction = statesTransaction,
          hasAdFooter = hasAdFooter,
        ) ?: return null
    }

    // A stated balance is enough: banks also add advertising to real transaction messages
    if (statesBalance) return doubts
    if (!statesTransaction) return null
    if (!(trustedSender && completed)) {
      if (PROMOTION in text) return null
      if (POSSIBLE_PROMOTION in text) doubts += BankMessageDoubt.PROMOTION
    }
    if (NOTICE in text && !completed) doubts += BankMessageDoubt.NOT_COMPLETED
    return doubts
  }

  /** Doubts about an unknown sender, or null if the text doesn't look like it is from a bank at all. */
  private fun senderDoubts(
    text: String,
    isPersonal: Boolean,
    opensWithBankName: Boolean,
    statesBalance: Boolean,
    statesTransaction: Boolean,
    hasAdFooter: Boolean,
  ): Set<BankMessageDoubt>? {
    val doubts = mutableSetOf<BankMessageDoubt>()
    if (isPersonal) {
      // Usually people forwarding or discussing bank messages, but some banks use such numbers
      if (!statesTransaction || !(opensWithBankName || statesBalance)) return null
      doubts += BankMessageDoubt.PERSONAL_NUMBER
    } else if (!opensWithBankName && ACCOUNT_NUMBER !in text) {
      if (!statesTransaction || MOBILE_OPERATOR in text) return null
      val hasOtherPurpose =
        listOf(PROMOTION, POSSIBLE_PROMOTION, NOTICE, MOBILE_SERVICE, SHOP_OR_BILL, CHAT).any {
          it in text
        }
      if (!statesBalance && hasOtherPurpose) return null
      doubts += BankMessageDoubt.SENDER
    } else if (hasAdFooter && !opensWithBankName) {
      doubts += BankMessageDoubt.SENDER
    }
    // Fake bank messages usually ask the reader to open a link
    if (LINK in text) doubts += BankMessageDoubt.LINK
    return doubts
  }

  private operator fun String.contains(regex: Regex): Boolean = regex.containsMatchIn(this)
}
