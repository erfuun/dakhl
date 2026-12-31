package com.hesab.app.sms

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** All messages, senders and numbers here are invented. */
class BankMessageClassifierTest {
  private fun parse(
    sender: String,
    body: String,
    origin: MessageOrigin = MessageOrigin.UNVERIFIED,
  ) = BankSmsParser.parse(sender, body, 1798140000000L, ZoneId.of("Asia/Tehran"), origin)

  private val unknown = "+98500012345"
  private val person = "+989120000000"

  @Test
  fun recordsCompletedBankTransactions() {
    val messages =
      listOf(
        Triple("+98200040", "برداشت: 410,000 ریال", 410_000L),
        Triple("+98200040", "انتقال وجه:-750000\nمانده:9000000", 750_000L),
        Triple("BluBank", "۸۵٬۰۰۰ تومان به حساب شما واریز شد.", 850_000L),
        Triple(unknown, "بانک نمونه\nبرداشت: 640,000 ریال\nمانده: 9,000,000 ریال", 640_000L),
        Triple(unknown, "*بانک ملت*\nخرید اینترنتی\nمبلغ (ریال): 125000", 125_000L),
        Triple(unknown, "کارت 6104****1234\nخرید: 320,000 ریال", 320_000L),
        Triple(unknown, "مبلغ 500,000 ریال از حساب شما 1234567 برداشت شد", 500_000L),
        Triple("+98200040", "شارژ سیم کارت به مبلغ 200,000 ریال با موفقیت انجام شد", 200_000L),
        Triple(unknown, "برداشت: 700,000 ریال\nمانده: 1,900,000 ریال", 700_000L),
      )
    for ((sender, body, amount) in messages) {
      assertEquals(body, amount, parse(sender, body)?.amountRial)
    }
  }

  @Test
  fun ignoresApprovalCodesAndRequests() {
    val messages =
      listOf(
        "انتقال وجه به سایرین\nمبلغ: 7,000,000 ریال\nکد مجوز انجام تراکنش برداشت: 12345",
        "جهت انتقال وجه، کد 12345 را به همین شماره ارسال نمایید\nمبلغ: 4,000,000 ریال",
        "درخواست پرداخت\nمبلغ: 6,000,000 ریال\nدر صورت تایید، کد را وارد کنید",
        "درخواست پرداخت\nمبلغ: 6,000,000 ریال\nمانده: 9,000,000 ریال",
        "مبلغ 900,000 ریال فردا از حساب شما برداشت خواهد شد",
      )
    for (body in messages) assertNull(body, parse("+98200040", body))
  }

  @Test
  fun ignoresFailedTransactionsButKeepsRefunds() {
    assertNull(parse("+98200040", "خرید ناموفق\nمبلغ: 300,000 ریال"))
    assertNull(parse("+98200040", "برداشت 300,000 ریال انجام نشد. موجودی حساب کافی نیست"))
    val refund = "خرید ناموفق. مبلغ 300,000 ریال به حساب شما واریز شد"
    assertEquals(300_000L, parse("+98200040", refund)?.amountRial)
  }

  @Test
  fun ignoresOperatorOffersAndCreditNotices() {
    val messages =
      listOf(
        "32 گیگ اینترنت یک‌ماهه 174,000 تومان\nخرید تا جمعه با شماره‌گیری *123#",
        "بسته مکالمه 300 دقیقه با پرداخت فقط 14000 تومان بجای 49000 تومان",
        "مشترک گرامی\nافزایش شارژ 500000 ریال با موفقیت انجام شد",
        "شارژ انجام شد. اعتبار شما 234000 ریال. خرید راحت شارژ از *1#",
        "مشترک گرامی، خرید بسته 5 گیگ به مبلغ 90,000 ریال انجام شد. موجودی: 40,000 ریال",
      )
    for (body in messages) assertNull(body, parse("Operator", body))
  }

  @Test
  fun ignoresShopsAndBankAdvertising() {
    assertNull(parse("Shop", "خرید شما به مبلغ 850,000 تومان با موفقیت ثبت شد"))
    assertNull(parse("Shop", "150,000 تومان تخفیف برای خرید بالای 2 میلیون تومان"))
    assertNull(parse("+98200040", "جشنواره بانک ملت: با خرید 500,000 تومان برنده جایزه شوید"))
    assertNull(parse("+98200040", "موعد پرداخت قسط شما به مبلغ 5,000,000 ریال رسیده است"))
  }

  @Test
  fun ignoresPeopleEvenWhenTheyWriteAboutMoney() {
    assertNull(parse(person, "سلام، 500,000 تومان به کارت 6104337712345678 واریز شد"))
    assertNull(parse(person, "بانک ملت\nبرداشت: 500,000 ریال\nمانده: 9,000,000 ریال"))
    assertNull(parse("سامان رضایی", "سلام، خرید امروز 500,000 تومان شد"))
    assertNull(parse("Saman", "خرید: 500,000 تومان"))
  }

  @Test
  fun trustsSendersTheUserApproved() {
    val body = "برداشت: 410,000 ریال"
    assertNull(parse(unknown, body))
    assertNotNull(parse(unknown, body, MessageOrigin.APPROVED_SENDER))
    assertNotNull(parse(person, body, MessageOrigin.APPROVED_SENDER))
  }

  @Test
  fun recordsPastedTextWithoutKnowingTheSender() {
    assertEquals(410_000L, parse("", "برداشت: 410,000 ریال", MessageOrigin.PASTED)?.amountRial)
    assertNull(parse("", "رمز پویا: 123456\nمبلغ: 410,000 ریال", MessageOrigin.PASTED))
    val code = "کد مجوز انجام تراکنش برداشت: 12345\nمبلغ: 410,000 ریال"
    assertNull(parse("", code, MessageOrigin.PASTED))
  }

  @Test
  fun approvesOnlyAllowedSendersThatAreNotBlocked() {
    val allowed = setOf("+98500012345")
    assertTrue(SmsSenderFilter.isApproved("500012345", emptySet(), allowed))
    assertFalse(SmsSenderFilter.isApproved("500012345", allowed, allowed))
    assertFalse(SmsSenderFilter.isApproved("Shop", emptySet(), allowed))
    assertFalse(SmsSenderFilter.isApproved("", emptySet(), setOf("")))
  }
}
