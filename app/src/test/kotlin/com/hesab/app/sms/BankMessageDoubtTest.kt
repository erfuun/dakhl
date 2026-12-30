package com.hesab.app.sms

import com.hesab.app.data.model.TransactionType
import com.hesab.app.data.model.TransactionType.EXPENSE
import com.hesab.app.data.model.TransactionType.INCOME
import com.hesab.app.sms.BankMessageDoubt.AMOUNT
import com.hesab.app.sms.BankMessageDoubt.LINK
import com.hesab.app.sms.BankMessageDoubt.NOT_COMPLETED
import com.hesab.app.sms.BankMessageDoubt.PERSONAL_NUMBER
import com.hesab.app.sms.BankMessageDoubt.PROMOTION
import com.hesab.app.sms.BankMessageDoubt.SENDER
import com.hesab.app.sms.BankMessageDoubt.SENDER_NOT_ALLOWED
import com.hesab.app.sms.BankMessageDoubt.TYPE
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Messages that must be neither recorded nor dropped without asking. All of them are invented. */
class BankMessageDoubtTest {
  private val bank = "+98200040"
  private val unknown = "+98500012345"
  private val person = "+989990000000"

  private fun read(
    sender: String,
    body: String,
    origin: MessageOrigin = MessageOrigin.UNVERIFIED,
  ) = BankSmsParser.read(sender, body, 1798140000000L, ZoneId.of("Asia/Tehran"), origin)

  private fun assertUnsure(
    sender: String,
    body: String,
    vararg doubts: BankMessageDoubt,
    amount: Long? = null,
    type: TransactionType? = null,
    origin: MessageOrigin = MessageOrigin.UNVERIFIED,
  ) {
    val reading = read(sender, body, origin)
    assertEquals(body, doubts.toSet(), (reading as? BankMessageReading.Unsure)?.doubts)
    val parsed = (reading as BankMessageReading.Unsure).parsed
    if (amount != null) assertEquals(body, amount, parsed.amountRial)
    if (type != null) assertEquals(body, type, parsed.type)
  }

  private fun assertRecorded(sender: String, body: String, amount: Long, type: TransactionType) {
    val parsed = (read(sender, body) as? BankMessageReading.Transaction)?.parsed
    assertEquals(body, "$type $amount", "${parsed?.type} ${parsed?.amountRial}")
  }

  private fun assertIgnored(sender: String, body: String) =
    assertEquals(body, BankMessageReading.NotTransaction, read(sender, body))

  @Test
  fun asksAboutUnknownSenders() {
    assertUnsure(unknown, "برداشت: 410,000 ریال", SENDER, amount = 410_000L, type = EXPENSE)
    assertUnsure(unknown, "برداشت: 700,000 ریال\nمانده: 1,900,000 ریال", SENDER)
    assertUnsure(unknown, "بانک نمونه\nواریز: 640,000 ریال\nمانده: 9,000,000 ریال", SENDER, type = INCOME)
    // The direction is only a sign, and nothing names a bank
    val signed = "210.800.12345678.1\n-750,000\n10/09_14:20\nمانده: 6,300,000"
    assertUnsure(unknown, signed, SENDER, amount = 750_000L, type = EXPENSE)
    assertUnsure(unknown, "خرید شارژ: 200,000 ریال\nمانده: 5,000,000 ریال", SENDER)
    val withFooter = "افزایش موجودی\nمبلغ: 1,000,000\nمانده: 3,500,000\nلغو11"
    assertUnsure(unknown, withFooter, SENDER, amount = 1_000_000L)
  }

  @Test
  fun asksAboutBankMessagesFromPersonalNumbers() {
    val body = "بانک ملت\nبرداشت: 500,000 ریال\nمانده: 9,000,000 ریال"
    assertUnsure(person, body, PERSONAL_NUMBER, amount = 500_000L)
    assertIgnored(person, "سلام، 500,000 تومان به کارت 6104337712345678 واریز شد")
  }

  @Test
  fun asksWhenAnUnknownSenderAddsALink() {
    val body = "بانک ملت\nمبلغ 5,000,000 ریال از حساب شما برداشت شد\nپیگیری: https://example.com/a"
    assertUnsure(unknown, body, LINK)
    assertRecorded(bank, body, 5_000_000L, EXPENSE)
  }

  @Test
  fun asksWhetherTheTransactionHappened() {
    val request = "درخواست انتقال\nمبلغ: 6,000,000 ریال\nمانده: 9,000,000 ریال"
    assertUnsure(bank, request, NOT_COMPLETED, TYPE)
    assertUnsure(bank, "سقف برداشت شما به مبلغ 500,000,000 ریال تغییر کرد", NOT_COMPLETED)
    val bill = "قبض شما صادر شد. مبلغ 120,000 ریال با برداشت خودکار"
    assertUnsure(bank, bill, NOT_COMPLETED)
    val returned = "خرید ناموفق\nمبلغ 300,000 ریال به کارت شما عودت داده شد"
    assertUnsure(bank, returned, NOT_COMPLETED, type = INCOME)
  }

  @Test
  fun ignoresMoneyThatHasNotMoved() {
    assertIgnored(bank, "خرید ناموفق. برگشت وجه 300,000 ریال تا 72 ساعت انجام خواهد شد")
    assertIgnored(bank, "مبلغ 900,000 ریال در سررسید از حساب شما برداشت می‌شود")
    assertIgnored(unknown, "مبلغ 5,000,000 ریال را به حساب 1234567 واریز نمایید")
  }

  @Test
  fun asksAboutPossibleOffersFromBanks() {
    assertUnsure(bank, "خرید کارت هدیه: 500,000 ریال", PROMOTION, amount = 500_000L)
    assertRecorded(bank, "خرید کارت هدیه: 500,000 ریال\nمانده: 9,000,000 ریال", 500_000L, EXPENSE)
  }

  @Test
  fun asksWhenTheAmountIsNotClear() {
    val twoAmounts = "برداشت اصل: 5,000,000 ریال\nبرداشت جریمه: 200,000 ریال\nمانده: 9,000,000 ریال"
    assertUnsure(bank, twoAmounts, AMOUNT)
    assertUnsure(bank, "برداشت: 1,250,0…", AMOUNT)
    assertUnsure(bank, "برداشت از پایانه 12345 مبلغ 50000\nمانده: 9,000,000", AMOUNT)
    val mixedUnits = "برداشت: 50,000\nکارمزد: 500 ریال\nمانده: 900,000 تومان"
    assertUnsure(bank, mixedUnits, AMOUNT)
  }

  @Test
  fun doesNotMistakeFeesAndSpendableBalanceForTheAmount() {
    val feeFirst = "کارمزد: 9,000 ریال\nبرداشت: 5,000,000 ریال\nمانده: 7,000,000 ریال"
    assertRecorded(bank, feeFirst, 5_000_000L, EXPENSE)
    assertRecorded(bank, "برداشت 5,000,000 ریال با کارمزد 9,000 ریال", 5_000_000L, EXPENSE)
    assertRecorded(bank, "برداشت کارمزد: 62,500 ریال", 62_500L, EXPENSE)
    val spendable = "برداشت: 500,000\nمانده: 9,000,000\nقابل برداشت: 8,500,000"
    assertRecorded(bank, spendable, 500_000L, EXPENSE)
  }

  @Test
  fun asksWhenTheDirectionIsNotClear() {
    assertUnsure(bank, "انتقال وجه: 750,000 ریال\nمانده: 9,000,000 ریال", TYPE)
    assertUnsure(bank, "مبلغ: 750,000 ریال\nمانده: 9,000,000 ریال", TYPE)
    assertUnsure(bank, "خرید و واریز 750,000 ریال", TYPE)
  }

  @Test
  fun readsTheDirectionFromTheWordsThatDecideIt() {
    assertRecorded(bank, "کارت به کارت\n750,000 ریال به حساب شما واریز شد", 750_000L, INCOME)
    assertRecorded(bank, "انتقال وجه\nواریز: 750,000 ریال", 750_000L, INCOME)
    assertRecorded(bank, "خرید ناموفق. مبلغ 300,000 ریال به حساب شما واریز شد", 300_000L, INCOME)
    assertRecorded(bank, "واریز: 250,000 ریال\nبابت خرید قبلی", 250_000L, INCOME)
  }

  @Test
  fun asksOnlyAboutContentWhenTheSenderIsTrustedOrTheTextIsPasted() {
    val clear = "برداشت: 410,000 ریال"
    val unclear = "انتقال وجه: 750,000 ریال"
    for (origin in listOf(MessageOrigin.APPROVED_SENDER, MessageOrigin.PASTED)) {
      assertEquals(BankMessageReading.Transaction::class, read(unknown, clear, origin)::class)
      assertUnsure(unknown, unclear, TYPE, origin = origin)
    }
  }

  @Test
  fun respectsTheSenderLists() {
    val blocked = setOf("Shop")
    val allowed = setOf(bank)
    fun access(sender: String, mode: SenderFilterMode) =
      SmsSenderFilter.accessOf(sender, mode, blocked, allowed)
    assertEquals(SenderAccess.BLOCKED, access("shop", SenderFilterMode.BLOCKLIST))
    assertEquals(SenderAccess.ALLOWED, access(unknown, SenderFilterMode.BLOCKLIST))
    assertEquals(SenderAccess.NOT_LISTED, access(unknown, SenderFilterMode.ALLOWLIST))
    assertEquals(SenderAccess.ALLOWED, access(bank, SenderFilterMode.ALLOWLIST))

    val sure = read(bank, "برداشت: 410,000 ریال") as BankMessageReading.Transaction
    val unsure = read(unknown, "برداشت: 410,000 ریال")
    assertEquals(sure, sure.withAccess(SenderAccess.ALLOWED))
    assertEquals(BankMessageReading.NotTransaction, sure.withAccess(SenderAccess.BLOCKED))
    assertEquals(
      BankMessageReading.Unsure(sure.parsed, setOf(SENDER_NOT_ALLOWED)),
      sure.withAccess(SenderAccess.NOT_LISTED),
    )
    assertEquals(BankMessageReading.NotTransaction, unsure.withAccess(SenderAccess.NOT_LISTED))
  }

  @Test
  fun recognizesTheSameTextInOtherEncodings() {
    val key = BankSmsParser.messageKey("برداشت: ۴۱۰٬۰۰۰ ریال\nمانده: ۹۰۰")
    assertEquals(key, BankSmsParser.messageKey("برداشت: 410٬000 ريال مانده: 900 "))
    assertNotEquals(key, BankSmsParser.messageKey("برداشت: 410٬000 ریال مانده: 901"))
  }
}
