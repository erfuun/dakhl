package com.hesab.app.data

import com.hesab.app.data.local.UncertainMessageStatus
import com.hesab.app.data.model.TransactionType.EXPENSE
import com.hesab.app.data.model.TransactionType.INCOME
import com.hesab.app.sms.BankMessageDoubt
import com.hesab.app.sms.BankMessageReading
import com.hesab.app.sms.BankSmsParser
import com.hesab.app.sms.MessageOrigin
import com.hesab.app.sms.SenderAccess
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Messages are invented. */
class UncertainMessagesTest {
  private val dao = InMemoryHesabDao()
  private val repo = RoomHesabRepository(dao)
  private val now = 1_798_140_000_000L
  private val minute = 60_000L
  private val unknown = "+98500012345"
  private val withdrawal = "برداشت: 410,000 ریال\nمانده: 9,000,000 ریال"

  private suspend fun ask(sender: String, body: String, at: Long = now): Boolean =
    repo.addUncertainMessage(
      sender,
      body,
      BankSmsParser.read(sender, body, at) as BankMessageReading.Unsure,
    )

  private suspend fun sync(
    vararg messages: ScannedSmsMessage,
    isSenderAllowed: (String) -> Boolean = { true },
  ) = repo.reconcileSmsTransactions(messages.toList(), now - 1_000 * minute, isSenderAllowed)

  private suspend fun pending() = repo.getPendingUncertainMessages()

  @Test
  fun asksOnceAboutAMessageThatComesAsSmsAndNotification() = runTest {
    assertTrue(ask(unknown, withdrawal))
    assertFalse(ask("بانک من", "\u200Fبرداشت: ۴۱۰,۰۰۰ ریال مانده: ۹,۰۰۰,۰۰۰ ریال", now + 2_000))
    // The balance shows that this is another transaction
    assertTrue(ask(unknown, withdrawal.replace("9,000,000", "8,590,000"), now + minute))
    assertEquals(2, pending().size)
    assertTrue(dao.allTransactions().isEmpty())
  }

  @Test
  fun aClearSmsAnswersTheQuestionAboutItsNotification() = runTest {
    ask("Saman", withdrawal)
    ask(unknown, withdrawal.replace("9,000,000", "8,590,000"))
    val sms = BankSmsParser.read("+98200040", withdrawal, now + 1_000)
    repo.saveParsedSmsTransactionAndGetEntity((sms as BankMessageReading.Transaction).parsed)
    assertEquals(listOf(unknown), pending().map { it.sender })
    assertEquals(1, dao.allTransactions().size)
    // The other way around: the notification comes after the SMS was recorded
    assertFalse(ask("Saman", withdrawal.replace("9,000,000", "7,000,000"), now + 2_000))
  }

  @Test
  fun recordsWhatTheUserConfirmedAndForgetsTheText() = runTest {
    ask(unknown, "انتقال وجه: 750,000 ریال\nمانده: 9,000,000 ریال")
    val question = pending().single()
    assertTrue(BankMessageDoubt.TYPE in question.doubts)
    assertTrue(repo.recordUncertainMessage(question.id, 760_000L, INCOME))

    val transaction = dao.allTransactions().single()
    assertEquals(760_000L to INCOME, transaction.amountRial to transaction.type)
    val answer = dao.getUncertainMessages().single()
    assertEquals(UncertainMessageStatus.RECORDED, answer.status)
    assertEquals(transaction.id, answer.transactionId)
    assertEquals("", answer.body)
    assertFalse(repo.recordUncertainMessage(question.id, 760_000L, INCOME))
    assertEquals(1, dao.allTransactions().size)
  }

  @Test
  fun syncNeverChangesOrRemovesAConfirmedTransaction() = runTest {
    ask(unknown, withdrawal)
    repo.recordUncertainMessage(pending().single().id, 410_000L, EXPENSE)
    val confirmed = dao.allTransactions()

    val delivered = now + 90 * minute
    val sms = ScannedSmsMessage(unknown, withdrawal, delivered)
    val code = ScannedSmsMessage("+98200040", "رمز پویا: 123456", now)
    assertEquals(SmsSyncResult(), sync(sms, code))
    assertEquals(SmsSyncResult(), sync(sms.copy(origin = MessageOrigin.APPROVED_SENDER), code))
    assertEquals(SmsSyncResult(), sync(sms, code) { false })
    assertEquals(confirmed, dao.allTransactions())
  }

  @Test
  fun rejectedMessagesStayRejected() = runTest {
    ask(unknown, withdrawal)
    repo.rejectUncertainMessage(pending().single().id)
    val sms = ScannedSmsMessage(unknown, withdrawal, now + 3_000)
    assertEquals(SmsSyncResult(), sync(sms))
    assertEquals(SmsSyncResult(), sync(sms.copy(origin = MessageOrigin.APPROVED_SENDER)))
    assertFalse(ask(unknown, withdrawal, now + 5_000))
    assertTrue(dao.allTransactions().isEmpty())
    assertEquals("", dao.getUncertainMessages().single().body)
  }

  @Test
  fun syncAsksAboutDoubtfulMessagesOnlyOnce() = runTest {
    val short = "برداشت: 410,000 ریال"
    val first = ScannedSmsMessage(unknown, short, now)
    val second = first.copy(timestampMillis = now + 60 * minute)
    assertEquals(SmsSyncResult(uncertain = 1), sync(first))
    assertEquals(SmsSyncResult(), sync(first))
    // Same text an hour later is a second transaction
    assertEquals(SmsSyncResult(uncertain = 1), sync(first, second))
    assertEquals(SmsSyncResult(), sync(first, second))
    assertEquals(2, pending().size)
  }

  @Test
  fun syncKeepsEarlierTransactionsThatAreOnlyDoubtful() = runTest {
    val parsed = BankSmsParser.describe(unknown, withdrawal, now, 410_000L, EXPENSE)
    repo.saveParsedSmsTransaction(parsed)
    val code = ScannedSmsMessage("+98200040", "رمز پویا: 123456", now - 5_000)
    assertEquals(SmsSyncResult(), sync(ScannedSmsMessage(unknown, withdrawal, now + 3_000), code))
    assertEquals(1, dao.allTransactions().size)
  }

  @Test
  fun syncRecordsAWaitingMessageThatIsClearNow() = runTest {
    ask(unknown, withdrawal)
    val trusted =
      ScannedSmsMessage(unknown, withdrawal, now + 3_000, MessageOrigin.APPROVED_SENDER)
    assertEquals(SmsSyncResult(added = 1), sync(trusted))
    assertTrue(pending().isEmpty())
  }

  @Test
  fun trustingASenderRecordsOnlyItsClearMessages() = runTest {
    ask(unknown, withdrawal)
    ask(unknown, "انتقال وجه: 750,000 ریال\nمانده: 8,250,000 ریال", now + minute)
    ask("+98500099999", withdrawal.replace("410", "420"), now + 2 * minute)

    assertEquals(1, repo.recordUncertainMessagesFrom(setOf("0098500012345", "")))
    assertEquals(listOf(410_000L), dao.allTransactions().map { it.amountRial })
    val doubts = pending().associate { it.sender to it.doubts }
    assertEquals(setOf(BankMessageDoubt.TYPE), doubts[unknown])
    assertEquals(setOf(BankMessageDoubt.SENDER), doubts["+98500099999"])
  }

  @Test
  fun blockingASenderClosesItsQuestions() = runTest {
    ask(unknown, withdrawal)
    ask("+98500099999", withdrawal.replace("410", "420"))
    repo.rejectUncertainMessagesFrom(setOf(unknown))
    assertEquals(listOf("+98500099999"), pending().map { it.sender })
  }

  @Test
  fun syncAsksAboutUnlistedSendersInAllowlistMode() = runTest {
    val bankMsg =
      ScannedSmsMessage(
        sender = "Bank Mellat",
        body = "برداشت: 410,000 ریال\nمانده: 9,000,000 ریال",
        timestampMillis = now,
        access = SenderAccess.NOT_LISTED,
      )
    val result =
      repo.reconcileSmsTransactions(
        scannedMessages = listOf(bankMsg),
        sinceMillis = now - 60 * minute,
        isSenderAllowed = { false },
      )
    assertEquals(SmsSyncResult(uncertain = 1), result)
    assertEquals(setOf(BankMessageDoubt.SENDER_NOT_ALLOWED), pending().single().doubts)
  }

  @Test
  fun savingFullSmsClosesTruncatedNotificationQuestion() = runTest {
    val truncated = "برداشت: 1,250,0…"
    ask("Bank Mellat", truncated, now)
    assertEquals(1, pending().size)

    val full = "برداشت: 1,250,000 ریال\nمانده: 9,000,000 ریال"
    val reading = BankSmsParser.read("Bank Mellat", full, now + 5_000) as BankMessageReading.Transaction
    repo.saveParsedSmsTransaction(reading.parsed)
    assertTrue(pending().isEmpty())
  }
}
