package com.hesab.app.sms

import com.hesab.app.data.model.TransactionType
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BankSmsParserTest {
  private val tehran = ZoneId.of("Asia/Tehran")
  private val sampleTs = 1798140000000L

  @Test
  fun parsesMellatWithdrawalInRial() {
    val sms =
      """
      بانک ملت
      برداشت: 1,500,000 ریال
      حساب: 1234567890
      مانده: 12,400,000 ریال
      """
        .trimIndent()

    val parsed = BankSmsParser.parse("BankMellat", sms, sampleTs, tehran)
    assertNotNull(parsed)
    assertEquals(1_500_000L, parsed!!.amountRial)
    assertEquals(TransactionType.EXPENSE, parsed.type)
    assertEquals("بانک ملت • پیامک خودکار", parsed.note)
  }

  @Test
  fun parsesBluBankExpenseInToman() {
    val sms =
      """
      بلوبانک
      ۲۵۰٬۰۰۰ تومان بابت خرید از اسنپ‌فود از حساب شما برداشت شد.
      موجودی: ۴٬۲۰۰٬۰۰۰ تومان
      """
        .trimIndent()

    val parsed = BankSmsParser.parse("BluBank", sms, sampleTs, tehran)
    assertNotNull(parsed)
    assertEquals(2_500_000L, parsed!!.amountRial)
    assertEquals(TransactionType.EXPENSE, parsed.type)
    assertEquals("خوراک و رستوران", parsed.suggestedCategoryName)
    assertEquals("بلوبانک • پیامک خودکار", parsed.note)
  }

  @Test
  fun parsesIncomeDepositSms() {
    val sms =
      """
      بانک سامان
      واریز حقوق: 250,000,000 ریال
      مانده: 280,000,000 ریال
      """
        .trimIndent()

    val parsed = BankSmsParser.parse("SamanBank", sms, sampleTs, tehran)
    assertNotNull(parsed)
    assertEquals(250_000_000L, parsed!!.amountRial)
    assertEquals(TransactionType.INCOME, parsed.type)
    assertEquals("حقوق", parsed.suggestedCategoryName)
  }

  @Test
  fun categorizesInternetAndAiSubscriptionSms() {
    val internetSms = "بانک ملت\nخرید بسته اینترنت ایرانسل: 1,200,000 ریال\nمانده: 5,000,000 ریال"
    val parsedInternet = BankSmsParser.parse("BankMellat", internetSms, sampleTs, tehran)
    assertNotNull(parsedInternet)
    assertEquals("اینترنت و موبایل", parsedInternet!!.suggestedCategoryName)

    val aiSms = "بلوبانک\n۱٬۵۰۰٬۰۰۰ تومان برداشت بابت اشتراک ChatGPT.\nموجودی: ۱۰٬۰۰۰٬۰۰۰ تومان"
    val parsedAi = BankSmsParser.parse("BluBank", aiSms, sampleTs, tehran)
    assertNotNull(parsedAi)
    assertEquals("هوش مصنوعی و اشتراک‌ها", parsedAi!!.suggestedCategoryName)
  }

  @Test
  fun ignoresOtpVerificationSms() {
    val sms = "بانک ملت\nرمز پویا: 482910\nمبلغ: 500,000 ریال"
    assertNull(BankSmsParser.parse("BankMellat", sms, sampleTs, tehran))

    // OTP that explicitly mentions برداشت/واریز/کسر as the transaction context
    val otpWithWithdrawal =
      "بانک ملت\nرمز دوم پویا: 618294\nبابت برداشت از کارت 6104****1234\nمبلغ: 2,500,000 ریال"
    assertNull(BankSmsParser.parse("+98200040", otpWithWithdrawal, sampleTs, tehran))

    val otpWithZwnj =
      "بانک سامان\nرمز یک\u200Cبار مصرف جهت برداشت و انتقال وجه: 914502\nمبلغ: 1,000,000 ریال"
    assertNull(BankSmsParser.parse("SamanBank", otpWithZwnj, sampleTs, tehran))

    val otpBareCode = "بانک پاسارگاد\nخرید اینترنتی\nرمز 592814\nمدت اعتبار 120 ثانیه"
    assertNull(BankSmsParser.parse("+98200033", otpBareCode, sampleTs, tehran))

    val otpVerifyCode = "کد تایید ورود جهت پرداخت و خرید: 482910"
    assertNull(BankSmsParser.parse("BluBank", otpVerifyCode, sampleTs, tehran))

    val otpDepositContext = "بلوبانک\nکد امنیتی جهت واریز وجه: 739104\nدر اختیار دیگران قرار ندهید"
    assertNull(BankSmsParser.parse("BluBank", otpDepositContext, sampleTs, tehran))

    val englishOtp = "Your verification code for withdrawal of 500,000 Rial is 842910"
    assertNull(BankSmsParser.parse("Bank", englishOtp, sampleTs, tehran))
  }

  @Test
  fun ignoresRegularPersonalMessages() {
    assertNull(BankSmsParser.parse("+989121234567", "سلام خوبی؟ ساعت ۵ میام", sampleTs, tehran))
  }

  @Test
  fun doesNotConfuseSamanehWithSamanBank() {
    val sms =
      """
      سامانه پیامکی
      کارت: 603799******1234
      برداشت: 2,000,000 ریال
      مانده: 15,000,000 ریال
      """
        .trimIndent()

    val parsed = BankSmsParser.parse("+9898200014", sms, sampleTs, tehran)
    assertNotNull(parsed)
    assertEquals("بانک ملی", parsed!!.bankName)
    assertEquals("بانک ملی • پیامک خودکار", parsed.note)
    assertEquals(sampleTs, parsed.timestampMillis)
  }

  @Test
  fun detectsBankFromNumericShortCodeWithoutBankNameInBody() {
    val sms = "برداشت: 850,000 ریال\nمانده: 4,100,000 ریال"

    val mellat = BankSmsParser.parse("+98200040", sms, sampleTs, tehran)
    assertNotNull(mellat)
    assertEquals("بانک ملت", mellat!!.bankName)

    val blu = BankSmsParser.parse("20002010", sms, sampleTs, tehran)
    assertNotNull(blu)
    assertEquals("بلوبانک", blu!!.bankName)

    val saderat = BankSmsParser.parse("983000722", sms, sampleTs, tehran)
    assertNotNull(saderat)
    assertEquals("بانک صادرات", saderat!!.bankName)
  }

  @Test
  fun detectsBankFromMaskedCardBinPrefixes() {
    val bluCardSms = "کارت 6219-8619-****-4411\nخرید: 320,000 تومان\nمانده: 2,000,000 تومان"
    val blu = BankSmsParser.parse("3000999999", bluCardSms, sampleTs, tehran)
    assertNotNull(blu)
    assertEquals("بلوبانک", blu!!.bankName)

    val samanCardSms = "کارت 62198610****4411\nخرید: 320,000 تومان\nمانده: 2,000,000 تومان"
    val saman = BankSmsParser.parse("3000999999", samanCardSms, sampleTs, tehran)
    assertNotNull(saman)
    assertEquals("بانک سامان", saman!!.bankName)

    val mehrSms = "برداشت از کارت 606373******9988 مبلغ 1,000,000 ریال"
    val mehr = BankSmsParser.parse("3000999999", mehrSms, sampleTs, tehran)
    assertNotNull(mehr)
    assertEquals("بانک مهر ایران", mehr!!.bankName)

    val resalatSms = "واریز به کارت 504172******1122 مبلغ 5,000,000 ریال"
    val resalat = BankSmsParser.parse("3000999999", resalatSms, sampleTs, tehran)
    assertNotNull(resalat)
    assertEquals("بانک رسالت", resalat!!.bankName)
  }

  @Test
  fun ignoresUnpaidMobileBillNoticeWithPhoneNumber() {
    val billNotice =
      """
      مشترک گرامی 913476502
      قبض میان دوره شما صادر شد.
      مبلغ قابل پرداخت: 120,000 ریال
      شناسه قبض: 847291038472
      """
        .trimIndent()

    assertNull(BankSmsParser.parse("MCI", billNotice, sampleTs, tehran))
  }

  @Test
  fun doesNotParsePhoneNumberAsAmountInPaidMobileBillSms() {
    val paidBillSms =
      "بانک ملت\nپرداخت قبض همراه 913476502 به مبلغ 120,000 ریال با موفقیت پرداخت شد."
    val parsed = BankSmsParser.parse("+98200040", paidBillSms, sampleTs, tehran)
    assertNotNull(parsed)
    assertEquals(120_000L, parsed!!.amountRial)
    assertEquals(TransactionType.EXPENSE, parsed.type)

    val singleLineWithZeroPrefix =
      "پرداخت قبض شماره 09134765021 شماره پیگیری 847291038 مبلغ 250000 ریال"
    val parsed2 = BankSmsParser.parse("+98200040", singleLineWithZeroPrefix, sampleTs, tehran)
    assertNotNull(parsed2)
    assertEquals(250_000L, parsed2!!.amountRial)
  }
}
