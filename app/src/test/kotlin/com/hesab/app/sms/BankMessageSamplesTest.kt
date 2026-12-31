package com.hesab.app.sms

import com.hesab.app.data.model.TransactionType
import com.hesab.app.data.model.TransactionType.EXPENSE
import com.hesab.app.data.model.TransactionType.INCOME
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * One message per layout that Iranian banks use. Names, amounts, accounts and dates are invented.
 * To cover a new layout, add a sample here with made-up values, never a real message.
 */
class BankMessageSamplesTest {
  private class Sample(
    val sender: String,
    val type: TransactionType?,
    val amountRial: Long?,
    vararg val lines: String,
  )

  private val transactions =
    listOf(
      // Labels joined to the numbers, no bank name
      Sample("Bank Mellat", EXPENSE, 2_350_000L, "حساب4400112233", "برداشت2,350,000", "مانده48,120,000", "05/10/09-14:20"),
      Sample("Bank Mellat", INCOME, 18_700_000L, "حساب4400112233", "واریز18,700,000", "مانده66,820,000", "05/10/10-09:05"),
      Sample("Bank Mellat", INCOME, 912_000L, "ملت", "", "واریز سود کوتاه مدت", "", "حساب4400112233", "", "مبلغ912,000", "", "05/10/01"),
      // Direction only as a sign after the amount
      Sample("+98700717", INCOME, 135_000L, "بانك ملي ايران", "سود:135,000+", "حساب:55001", "مانده:7,410,000", "1001-03:15"),
      Sample("+98700717", EXPENSE, 640_000L, "بانك ملي ايران", "برداشت:640,000-", "حساب:55001", "مانده:6,770,000", "1002-18:40"),
      Sample("BankSaderat", INCOME, 5_250_000L, "پايا: 5,250,000+ حساب: 33004 مانده: 12,900,000 1009 - 11:32"),
      Sample("BankSaderat", EXPENSE, 380_000L, "پايانه فروش: 380,000- حساب: 33004 مانده:12,520,000 1009 - 19:08"),
      // "بازپرداخت" is a refund here, although it contains "پرداخت"
      Sample("BankSaderat", INCOME, 470_000L, "کارت:6037690000001122", "بازپرداخت", "واریز:470,000", "مانده:3,310,000", "1405/10/09 12:11:40"),
      Sample("BankSaderat", EXPENSE, 295_000L, "کارت:6037690000001122", "خرید شتابي:295,000", "مانده:3,015,000", "1405/10/09 21:50:03"),
      Sample("SamanBank", INCOME, 3_200_000L, "بانك سامان", "واریز مبلغ  3,200,000ریال", "به  820-700-1234567-1", "مانده 15,000,000", "05/10/09", "10:15"),
      Sample("SamanBank", EXPENSE, 900_000L, "بانك سامان", "برداشت مبلغ 900,000 انتقال وجه", "از  820-700-1234567-1", "مانده 14,100,000", "05/10/09", "20:47:12"),
      // Informal wording: money "sat down in" or "flew from" the account
      Sample("+989999987641", INCOME, 1_500_000L, "بلو", "واریز پول", "نیما عزیز، 1,500,000 ریال به حساب شما نشست.", "موجودی: 8,200,000 ریال", "14:20", "1405.10.09"),
      Sample("+989999987641", EXPENSE, 730_000L, "بلو", "برداشت پول", "نیما عزیز، 730,000ریال از حساب شما پرید.", "موجودی: 7,470,000 ریال", "17:55", "1405.10.09"),
      Sample("+989999987641", EXPENSE, 2_000_000L, "بلو", "انتقال پل", "نیما عزیز، 2,000,000 ریال از حساب شما پرید.", "موجودی: 5,470,000 ریال", "18:02", "1405.10.09"),
      Sample("RefahBank", INCOME, 4_100_000L, "بانک رفاه", "حساب77120", "پایا4,100,000+", "مانده9,900,000", "10/09-08:30"),
      Sample("RefahBank", EXPENSE, 450_000L, "بانک رفاه", "حساب77120", "کارت-450,000", "مانده9,450,000"),
      // Account numbers with dots or dashes, which look like amounts
      Sample("B.Pasargad", EXPENSE, 750_000L, "210.800.12345678.1", "-750,000", "10/09_14:20", "مانده: 6,300,000"),
      Sample("B.Pasargad", EXPENSE, 1_900_000L, "210.800.345.1", "-1,900,000", "10/09_15:01", "مانده: 4,400,000"),
      Sample("B.Pasargad", EXPENSE, 62_500L, "*بانك پاسارگاد*", "كارمزد پيامك بانكي 6 ماهه دوم سال 1405", "برداشت از: 210.800.12345678.1", "مبلغ: 62,500 ريال", "05/10/09_09:00", "موجودي: 6,237,500 ريال"),
      Sample("ENBank", EXPENSE, 650_000L, "برداشت: 140-850-6543210-1", "-650,000ریال", "مانده:5,500,000ریال", "05/10/09-16:02", "مرکزآواي نوين:0211234"),
      Sample("ResalatBank", EXPENSE, 480_000L, "10.7654321.1", "-480,000", "10/09_14:20", "مانده: 7,000,000"),
      Sample("ResalatBank", INCOME, 3_000_000L, "10.7654321.1", "+3,000,000", "10/09_16:44", "مانده: 10,000,000"),
      // The balance is hidden, and the sign overrides the wording
      Sample("+98200009999", EXPENSE, 1_200_000L, "بانک خاورمیانه", "برداشت وجه از خودپرداز", "-1,200,000", "1010/2", "مانده 8,800,000", "10/09", "13:30"),
      Sample("+98200009999", INCOME, 2_600_000L, "بانک خاورمیانه", "انتقال از اینترنت بانک از کارت 4455", "+2,600,000", "1010/********2", "مانده **********", "10/09", "13:37"),
      Sample("+98200009999", EXPENSE, 340_000L, "بانک خاورمیانه", "خرید با کارت 4455", "-340,000", "1010**/********2", "مانده **********", "10/09", "20:11"),
      Sample("+98200009999", INCOME, 880_000L, "بانک خاورمیانه", "1010**/********2", "+880,000", "10/09", "07:45", "مانده **********", "واریز پایا"),
      Sample("986715000", INCOME, 250_000_000L, "بانک سپه", "واريز:250,000,000ريال", "حساب:1300456789012", "مانده:251,400,000", "10/9-10:34"),
      Sample("986715000", EXPENSE, 430_000L, "بانک سپه", "خريد پايانه فروش: 430,000", "حساب : 1300456789012", "مانده:250,970,000", "10/9-22:05"),
      Sample("TejaratBank", EXPENSE, 1_070_000L, "*بانک تجارت*", "حساب: 1200345678901", "برداشت: 1,070,000 ریال", "از طريق: پایانه فروش", "مانده: 6,930,000 ریال", "1405/10/09", "11:00"),
      Sample("TejaratBank", EXPENSE, 99_000L, "بانک تجارت", "شماره کارت: 6273****123456", "نوع تراکنش: خريد شتابي", "مبلغ: 99,000 ريال", "از طريق: فروشگاهی", "مانده: 801,000 ريال", "تاريخ:1405/10/09", "ساعت:12:40"),
      Sample("TejaratBank", EXPENSE, 7_000_000L, "بانک تجارت", "کارت: 6273****123456", "نوع تراکنش: انتقال از شتابي", "مبلغ: 7,000,000 ريال", "مانده: 23,000,000 ريال", "1405/10/09 - 17:38"),
      Sample("TejaratBank", INCOME, 9_000_000L, "بانک تجارت", "کارت: 6273****123456", "نوع تراکنش: انتقال به محلی", "مبلغ: 9,000,000 ريال", "مانده: 32,000,000 ريال", "1405/10/09 - 18:20"),
      // Nothing but the sender shows that these are from a bank
      Sample("PARSIANBANK", EXPENSE, 410_000L, "برداشت: 410,000 ریال"),
      Sample("Bank Shahr", INCOME, 520_000L, "واریز: 520,000 ریال"),
      Sample("B.QMEHRIRAN", EXPENSE, 330_000L, "برداشت: 330,000 ریال"),
      Sample("POSTBANK", INCOME, 610_000L, "واریز: 610,000 ریال"),
    )

  private val otherMessages =
    listOf(
      Sample("SamanBank", null, null, "مانده حساب: 5,600,000 ریال"),
      Sample("SamanBank", null, null, "بانک سامان", "موجودی کیف پول شما: 4,000 ریال", "همین حالا از همراه‌بانک شارژش کن!"),
      Sample("+989999987641", null, null, "بلو", "بررسی درخواست انتقال", "نیما عزیز، در حال بررسی انتقال مبلغ 40,000,000 ریال از حساب شما هستیم.", "14:20", "1405.10.09"),
      Sample("+989999987641", null, null, "بلو", "با خرید امروز 10 بار شانس برنده شدن داری!", "https://example.com/12345"),
      Sample("Bank Mellat", null, null, "رمز پویا: 48213", "مبلغ: 850,000 ریال", "پذیرنده: فروشگاه نمونه"),
      Sample("TejaratBank", null, null, "نوع تراکنش: خريد", "مبلغ: 99,000 ريال", "تراکنش ناموفق"),
    )

  @Test fun readsTheAmountAndDirectionOfEveryBankLayout() = check(transactions)

  @Test fun ignoresOtherMessagesFromBanks() = check(otherMessages)

  @Test
  fun namesTheBankFromItsSender() {
    val expected =
      mapOf(
        "Bank Mellat" to "بانک ملت",
        "+98700717" to "بانک ملی",
        "BankSaderat" to "بانک صادرات",
        "+989999987641" to "بلوبانک",
        "B.Pasargad" to "بانک پاسارگاد",
        "ResalatBank" to "بانک رسالت",
        "986715000" to "بانک سپه",
        "TejaratBank" to "بانک تجارت",
        "PARSIANBANK" to "بانک پارسیان",
        "Bank Shahr" to "بانک شهر",
        "B.QMEHRIRAN" to "بانک مهر ایران",
        "POSTBANK" to "پست بانک",
      )
    val actual =
      expected.mapValues { (sender, _) ->
        BankSmsParser.parse(sender, "برداشت: 410,000 ریال", 1798140000000L)?.bankName
      }
    assertEquals(expected, actual)
  }

  @Test
  fun doesNotTakeSeparatorsAndDatesForSigns() =
    check(
      listOf(
        Sample("Bank Mellat", INCOME, 500_000L, "واریز-500,000", "مانده:9,000,000"),
        Sample("Bank Mellat", INCOME, 500_000L, "واریز:500,000-1405/10/09", "مانده:9,000,000"),
        Sample("Bank Mellat", EXPENSE, 1_500_000L, "برداشت: 1.500.000 ریال", "مانده: 9.000.000 ریال"),
        Sample("Bank Mellat", INCOME, 750_000L, "انتقال وجه:+750,000", "مانده:9,000,000"),
        Sample("Bank Mellat", INCOME, 98_000_000L, "واریز: +98000000", "مانده: 120,000,000"),
        Sample("Bank Mellat", EXPENSE, 480_000L, "مبلغ: - 480,000 ریال", "مانده: 9,000,000"),
      )
    )

  /** Reports every wrong sample at once. */
  private fun check(samples: List<Sample>) {
    val wrong =
      samples.mapNotNull { sample ->
        val body = sample.lines.joinToString("\n")
        val parsed =
          BankSmsParser.parse(sample.sender, body, 1798140000000L, ZoneId.of("Asia/Tehran"))
        val expected = "${sample.type} ${sample.amountRial}"
        val actual = "${parsed?.type} ${parsed?.amountRial}"
        if (actual == expected) null
        else "${sample.sender}: expected $expected but was $actual | ${body.replace("\n", " / ")}"
      }
    assertEquals("", wrong.joinToString("\n"))
  }
}
