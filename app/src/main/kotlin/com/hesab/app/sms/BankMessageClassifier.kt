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
      """در\s*صورت\s+تایید|درخواست\s+(?:پرداخت|انتقال|برداشت)|(?:برداشت|کسر|واریز|پرداخت)\s+خواهد\s+شد"""
    )
  private val FAILED = Regex("""ناموفق|انجام\s+نشد|لغو\s+شد|موجودی\s+(?:\S+\s+){0,2}کافی\s+نیست""")
  private val REFUND = Regex("""(?:برگشت|بازگشت)\s+(?:وجه|مبلغ)|واریز\s+(?:شد|گردید)""")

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

  private val PROMOTION =
    Regex(
      """تخفیف|جایزه|جوایز|قرعه\s*کشی|جشنواره|هدیه|برنده|پیشنهاد|فرصت|همین\s+حالا|با\s+خرید|برای\s+خرید|کلیک\s+کنید|شماره\s*گیری"""
    )

  // "خرید اینترنتی" is an online card purchase, not an internet package
  private val MOBILE_OPERATOR =
    Regex("""شارژ|بسته|اینترنت(?!ی)|سیم\s*کارت|اعتبار\s+شما|مشترک\s+گرامی|گیگ|مگابایت""")

  private val PERSONAL_NUMBER = Regex("""0?9[0-49]\d{8}""")

  fun isPersonalNumber(normalizedSender: String): Boolean =
    PERSONAL_NUMBER.matches(normalizedSender)

  /**
   * @param senderIsBank the sender is a known bank
   * @param opensWithBankName the text starts with the name of a bank
   * @param statesBalance the text states the account balance
   */
  fun isCompletedTransaction(
    text: String,
    origin: MessageOrigin,
    normalizedSender: String,
    senderIsBank: Boolean,
    opensWithBankName: Boolean,
    statesBalance: Boolean,
  ): Boolean {
    val completed = COMPLETED.containsMatchIn(text)
    if (APPROVAL_CODE.containsMatchIn(text)) return false
    if (FAILED.containsMatchIn(text) && !REFUND.containsMatchIn(text)) return false
    if (NOT_DONE_YET.containsMatchIn(text) && !completed) return false
    if (origin == MessageOrigin.PASTED) return true

    val trustedSender = senderIsBank || origin == MessageOrigin.APPROVED_SENDER
    // Banks don't send from personal numbers, but people do forward bank messages
    if (!trustedSender && isPersonalNumber(normalizedSender)) return false

    val fromBank = trustedSender || opensWithBankName || ACCOUNT_NUMBER.containsMatchIn(text)
    val statesTransaction = completed || LABELLED_AMOUNT.containsMatchIn(text)
    if (statesBalance) {
      return fromBank || (statesTransaction && !MOBILE_OPERATOR.containsMatchIn(text))
    }
    if (!fromBank || !statesTransaction) return false
    return !PROMOTION.containsMatchIn(text) || (trustedSender && completed)
  }
}
