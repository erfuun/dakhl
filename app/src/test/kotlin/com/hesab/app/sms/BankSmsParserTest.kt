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

  @Test
  fun ignoresAdvertisingSms() {
    val ad =
      """
      🎬 فیلم تازه را با اینترنت نمونه‌تل و بدون خرید اشتراک ببین!
      https://example.com/0ABC
      لغو 11 به 100200
      """
        .trimIndent()
    assertNull(BankSmsParser.parse("AdSender", ad, sampleTs, tehran))
    // The same text must also fail on its numbers alone, without the opt-out footer
    val withoutFooter = ad.replace("لغو 11 به", "ارسال به")
    assertNull(BankSmsParser.parse("AdSender", withoutFooter, sampleTs, tehran))

    val adWithPrice = "خرید بسته ویژه فقط ۵۰٬۰۰۰ تومان\nلغو۱۱"
    assertNull(BankSmsParser.parse("Shop", adWithPrice, sampleTs, tehran))

    val topUpPromo = "با افزایش موجودی کیف پول تا 50,000 تومان تخفیف بگیرید\nلغو11"
    assertNull(BankSmsParser.parse("Wallet", topUpPromo, sampleTs, tehran))
  }

  @Test
  fun ignoresAdsThatMentionADataBalance() {
    val quotas =
      listOf(
        "موجودی بسته شما 5 گیگ است",
        "موجودی شما 2,500 مگابایت است",
        "مانده: 1200 دقیقه",
        "مانده حجم اینترنت: 10,240 MB",
        "مانده: 10240 MB",
        "مانده بسته: 10,240",
        "مانده ترافیک: 10,240",
        "مانده: 10,240",
      )
    for (quota in quotas) {
      val ad = "$quota\nخرید بسته ویژه فقط 50,000 تومان\nلغو11"
      assertNull(ad, BankSmsParser.parse("AdSender", ad, sampleTs, tehran))
    }
  }

  @Test
  fun keepsAccountMessagesThatCarryTheAdFooter() {
    val sms = "بانک نمونه\nبرداشت: 700,000 ریال\nمانده: 1,900,000 ریال\nلغو11"
    assertEquals(700_000L, BankSmsParser.parse("Sample", sms, sampleTs, tehran)?.amountRial)
  }

  @Test
  fun doesNotReadYearsAndDatesAsAmounts() {
    for (text in
      listOf(
        "گزارش خرید بانک سامان Dec 30, 2026",
        "خرید سرویس saman در تاریخ 2026-12-30",
        "صورت جلسه خرید 30.12.2026",
        "برنامه خرید 2026",
      )) {
      assertNull(text, BankSmsParser.parse("Sender", text, sampleTs, tehran))
    }
  }

  @Test
  fun stillReadsPlainAmountsThatAreClearlyMarked() {
    val expected =
      mapOf(
        "برداشت: 500000\nمانده: 9000000" to 500_000L,
        "انتقال وجه:-750000\nمانده:9000000" to 750_000L,
        "برداشت: 410000" to 410_000L,
        "خرید پایانه 530000" to 530_000L,
        "خرید اینترنتی: 320000" to 320_000L,
        "برداشت از خودپرداز 500000" to 500_000L,
        "خرید پایانه 12345\nمبلغ: 50000" to 50_000L,
        "خرید اینترنتی: 320000\nمانده: 9000000" to 320_000L,
        "خرید پایانه 530000\n2026/12/30\nموجودی: 9000000" to 530_000L,
        "خرید\nمبلغ(ریال): 320000" to 320_000L,
        "برداشت از حساب\n-640000\nمانده 9000000" to 640_000L,
        "خرید 85000 تومان از فروشگاه" to 850_000L,
      )
    for ((text, amount) in expected) {
      assertEquals(text, amount, BankSmsParser.parse("+98200040", text, sampleTs, tehran)?.amountRial)
    }
  }
}
