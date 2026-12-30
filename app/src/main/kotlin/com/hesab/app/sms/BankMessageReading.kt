package com.hesab.app.sms

/** Why a message can't be recorded without asking the user. */
enum class BankMessageDoubt(val explanation: String) {
  SENDER("این فرستنده در فهرست بانک‌ها نیست."),
  PERSONAL_NUMBER("این پیام از یک شماره شخصی آمده است."),
  SENDER_NOT_ALLOWED("این فرستنده در لیست مجاز شما نیست."),
  LINK("فرستنده ناشناس است و پیام لینک دارد؛ روی لینک نزنید."),
  NOT_COMPLETED("معلوم نیست تراکنش انجام شده باشد."),
  PROMOTION("شاید این پیام تبلیغاتی باشد."),
  AMOUNT("مبلغ دقیق مشخص نیست."),
  TYPE("معلوم نیست برداشت است یا واریز.");

  /** Whether trusting the sender settles this doubt. */
  val isAboutSender: Boolean
    get() = this == SENDER || this == PERSONAL_NUMBER || this == SENDER_NOT_ALLOWED || this == LINK
}

sealed interface BankMessageReading {
  data object NotTransaction : BankMessageReading

  data class Transaction(val parsed: ParsedBankSms) : BankMessageReading

  /** Probably a transaction. [parsed] is the best guess, for the user to confirm or correct. */
  data class Unsure(val parsed: ParsedBankSms, val doubts: Set<BankMessageDoubt>) :
    BankMessageReading
}

/** What the user's sender lists say about a sender. */
enum class SenderAccess {
  ALLOWED,
  /** Only allowed senders are recorded, and this isn't one of them. */
  NOT_LISTED,
  BLOCKED,
}

/** A bank may start using a new number, so a clear transaction from an unlisted sender is asked about. */
fun BankMessageReading.withAccess(access: SenderAccess): BankMessageReading =
  when (access) {
    SenderAccess.ALLOWED -> this
    SenderAccess.BLOCKED -> BankMessageReading.NotTransaction
    SenderAccess.NOT_LISTED ->
      if (this is BankMessageReading.Transaction) {
        BankMessageReading.Unsure(parsed, setOf(BankMessageDoubt.SENDER_NOT_ALLOWED))
      } else {
        BankMessageReading.NotTransaction
      }
  }
