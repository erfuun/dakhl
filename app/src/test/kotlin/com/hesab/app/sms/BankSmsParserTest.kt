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
  }

  @Test
  fun ignoresRegularPersonalMessages() {
    assertNull(BankSmsParser.parse("+989121234567", "سلام خوبی؟ ساعت ۵ میام", sampleTs, tehran))
  }
}
