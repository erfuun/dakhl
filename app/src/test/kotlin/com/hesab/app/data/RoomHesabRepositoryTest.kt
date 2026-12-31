package com.hesab.app.data

import com.hesab.app.data.local.CategoryEntity
import com.hesab.app.data.local.DefaultCategories
import com.hesab.app.data.local.HesabDao
import com.hesab.app.data.local.LoanEntity
import com.hesab.app.data.local.LoanInstallmentEntity
import com.hesab.app.data.local.LoanWithInstallments
import com.hesab.app.data.local.TransactionEntity
import com.hesab.app.data.local.TransactionWithCategory
import com.hesab.app.data.local.UncertainMessageEntity
import com.hesab.app.data.local.UncertainMessageStatus
import com.hesab.app.data.model.TransactionType
import com.hesab.app.sms.ParsedBankSms
import com.hesab.app.util.JalaliCalendar
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomHesabRepositoryTest {

  @Test
  fun ensureDefaultCategoriesSeedsOnceAndDoesNotResurrectEditedOrDeletedDefaults() = runTest {
    val dao = InMemoryHesabDao()
    val repo = RoomHesabRepository(dao)

    repo.ensureDefaultCategories()
    val initialCount = dao.categoryCount()
    assertEquals(DefaultCategories.items.size, initialCount)

    // Rename one default category and delete another
    val expenses = dao.getCategoriesByType(TransactionType.EXPENSE)
    val renamed = expenses[0].copy(name = "غذا و کافه")
    repo.updateCategory(renamed)
    val deleted = expenses[1]
    assertEquals(DeleteCategoryResult.Deleted, repo.deleteCategory(deleted))

    // Calling ensureDefaultCategories again must NOT re-insert the old defaults
    repo.ensureDefaultCategories()

    val afterExpenses = dao.getCategoriesByType(TransactionType.EXPENSE)
    assertEquals(initialCount - 1, dao.categoryCount())
    assertTrue(afterExpenses.any { it.id == renamed.id && it.name == "غذا و کافه" })
    assertFalse(afterExpenses.any { it.name == expenses[0].name })
    assertFalse(afterExpenses.any { it.name == deleted.name })
  }

  @Test
  fun deleteCategoryEnforcesTransactionsAndLastOfTypeGuards() = runTest {
    val dao = InMemoryHesabDao()
    val repo = RoomHesabRepository(dao)

    val cat1Id = repo.addCategory("کافه", TransactionType.EXPENSE, "coffee", 0xFFFF9500L)
    val cat2Id = repo.addCategory("کتاب", TransactionType.EXPENSE, "school", 0xFF007AFFL)
    val cat1 = dao.getCategoriesByType(TransactionType.EXPENSE).first { it.id == cat1Id }
    val cat2 = dao.getCategoriesByType(TransactionType.EXPENSE).first { it.id == cat2Id }

    // Attach a transaction to cat1
    repo.saveTransaction(
      TransactionEntity(
        amountRial = 500_000L,
        type = TransactionType.EXPENSE,
        categoryId = cat1.id,
        note = "",
        epochDay = 20_000L,
      )
    )
    assertEquals(DeleteCategoryResult.HasTransactions, repo.deleteCategory(cat1))

    // cat2 has no transactions and another expense exists -> can be deleted
    assertEquals(DeleteCategoryResult.Deleted, repo.deleteCategory(cat2))

    // Remove transaction from cat1 -> still cannot delete because it's the last expense category
    dao.clearTransactions()
    assertEquals(DeleteCategoryResult.LastCategoryOfType, repo.deleteCategory(cat1))
  }

  @Test
  fun deduplicatesSimilarSmsAndNotificationWithinFiveMinutes() = runTest {
    val dao = InMemoryHesabDao()
    val repo = RoomHesabRepository(dao)
    val baseTs = 1_798_140_000_000L

    val fromSms =
      ParsedBankSms(
        amountRial = 1_500_000L,
        type = TransactionType.EXPENSE,
        suggestedCategoryName = "خرید",
        note = "بانک ملت • پیامک خودکار",
        epochDay = 20_000L,
        smsHash = "hash-sms-1",
        bankName = "بانک ملت",
        timestampMillis = baseTs,
      )
    // Same transaction arriving 90 seconds later via Notification Listener with a different hash
    val fromNotification =
      fromSms.copy(
        smsHash = "hash-notif-2",
        timestampMillis = baseTs + 90_000L,
      )
    // Legitimate separate transaction 20 minutes later with the same amount
    val laterPurchase =
      fromSms.copy(
        smsHash = "hash-sms-3",
        timestampMillis = baseTs + 20 * 60_000L,
      )

    assertTrue(repo.saveParsedSmsTransaction(fromSms))
    assertFalse(repo.saveParsedSmsTransaction(fromNotification))
    assertTrue(repo.saveParsedSmsTransaction(laterPurchase))
  }

  @Test
  fun reconcileSmsTransactionsAddsUpdatesAndRemovesAutoTrackedOnly() = runTest {
    val dao = InMemoryHesabDao()
    val repo = RoomHesabRepository(dao)
    repo.ensureDefaultCategories()
    val expenseCatId = dao.getCategoriesByType(TransactionType.EXPENSE).first().id
    val customCatId = repo.addCategory("کافه خاص", TransactionType.EXPENSE, "coffee", 0xFFFF9500L)

    val baseTs = 1_798_140_000_000L
    val sinceMillis = baseTs - 30 * 24L * 60L * 60L * 1000L

    // 1. Manual transaction (smsHash == null) must NEVER be touched or deleted
    repo.saveTransaction(
      TransactionEntity(
        amountRial = 750_000L,
        type = TransactionType.EXPENSE,
        categoryId = expenseCatId,
        note = "خرید دستی",
        epochDay = 20_000L,
        createdAtMillis = baseTs,
        smsHash = null,
      )
    )

    // 2. Existing auto-tracked transaction whose parsed bankName/note will be updated,
    //    while preserving the user's custom category & note
    val updateTs = baseTs + 60_000L
    dao.insertTransaction(
      TransactionEntity(
        amountRial = 1_000_000L,
        type = TransactionType.EXPENSE,
        categoryId = customCatId,
        note = "یادداشت شخصی",
        epochDay = 20_000L,
        createdAtMillis = updateTs,
        smsHash = "old-hash-to-update",
        bankName = null,
        smsSender = null,
      )
    )

    // 3. Existing auto-tracked transaction from a sender that is now blocked (stored smsSender)
    val blockedNotifTs = baseTs - 40 * 24L * 60L * 60L * 1000L // older than 30 days
    dao.insertTransaction(
      TransactionEntity(
        amountRial = 500_000L,
        type = TransactionType.EXPENSE,
        categoryId = expenseCatId,
        note = "پیامک بانکی خودکار",
        epochDay = 19_960L,
        createdAtMillis = blockedNotifTs,
        smsHash = "blocked-stored-sender-hash",
        bankName = null,
        smsSender = "mci",
      )
    )

    // 4. Previously imported OTP transaction (before OTP fix, no smsSender stored)
    val otpTs = baseTs + 2 * 60_000L
    dao.insertTransaction(
      TransactionEntity(
        amountRial = 482_910L,
        type = TransactionType.EXPENSE,
        categoryId = expenseCatId,
        note = "بانک ملت • پیامک خودکار",
        epochDay = 20_000L,
        createdAtMillis = otpTs,
        smsHash = "legacy-otp-hash",
        bankName = "بانک ملت",
        smsSender = null,
      )
    )

    // 5. Previously imported transaction from a sender now blocked (in inbox, no smsSender stored)
    val blockedSmsTs = baseTs + 3 * 60_000L
    dao.insertTransaction(
      TransactionEntity(
        amountRial = 300_000L,
        type = TransactionType.EXPENSE,
        categoryId = expenseCatId,
        note = "بانک صادرات • پیامک خودکار",
        epochDay = 20_000L,
        createdAtMillis = blockedSmsTs,
        smsHash = "legacy-blocked-sms-hash",
        bankName = "بانک صادرات",
        smsSender = null,
      )
    )

    val newAllowedTs = baseTs + 10 * 60_000L
    val scanned =
      listOf(
        // Updates tx #2 (now detects بانک ملت and new amount 1,200,000)
        ScannedSmsMessage(
          sender = "+98200040",
          body = "برداشت: 1,200,000 ریال\nمانده: 5,000,000 ریال",
          timestampMillis = updateTs,
        ),
        // Previously imported OTP -> now rejected -> should remove tx #4
        ScannedSmsMessage(
          sender = "+98200040",
          body = "بانک ملت\nرمز دوم پویا: 482910\nبرداشت 2,000,000 ریال",
          timestampMillis = otpTs,
        ),
        // Newly blocked sender -> should remove tx #5
        ScannedSmsMessage(
          sender = "3000722",
          body = "برداشت: 300,000 ریال\nمانده: 1,000,000 ریال",
          timestampMillis = blockedSmsTs,
        ),
        // Brand new allowed SMS -> should be added
        ScannedSmsMessage(
          sender = "BluBank",
          body = "بلوبانک\n۲۵۰٬۰۰۰ تومان بابت خرید از اسنپ‌فود برداشت شد.\nموجودی: ۴٬۰۰۰٬۰۰۰ تومان",
          timestampMillis = newAllowedTs,
        ),
      )

    val result =
      repo.reconcileSmsTransactions(
        scannedMessages = scanned,
        sinceMillis = sinceMillis,
        isSenderAllowed = { sender ->
          val norm = com.hesab.app.sms.SmsSenderFilter.normalizeSender(sender)
          norm != "mci" && norm != "3000722"
        },
      )

    assertEquals(1, result.added)
    assertEquals(1, result.updated)
    assertEquals(3, result.removed)

    val remaining = dao.allTransactions()
    assertEquals(3, remaining.size)
    // Manual transaction untouched
    assertTrue(remaining.any { it.smsHash == null && it.note == "خرید دستی" })
    // Updated transaction has new amount & bankName & smsSender, but kept user's custom note & category
    val updatedTx = remaining.first { it.createdAtMillis == updateTs }
    assertEquals(1_200_000L, updatedTx.amountRial)
    assertEquals("بانک ملت", updatedTx.bankName)
    assertEquals("200040", updatedTx.smsSender)
    assertEquals("یادداشت شخصی", updatedTx.note)
    assertEquals(customCatId, updatedTx.categoryId)
    // Newly added BluBank transaction
    val addedTx = remaining.first { it.createdAtMillis == newAllowedTs }
    assertEquals(2_500_000L, addedTx.amountRial)
    assertEquals("بلوبانک", addedTx.bankName)
    assertEquals("blubank", addedTx.smsSender)
  }

  @Test
  fun syncRemovesRejectedMessagesButKeepsOnesTheUserNoted() = runTest {
    val dao = InMemoryHesabDao()
    val repo = RoomHesabRepository(dao)
    repo.ensureDefaultCategories()
    val categoryId = dao.getCategoriesByType(TransactionType.EXPENSE).first().id
    val ts = 1_798_140_000_000L
    val offer = "32 گیگ اینترنت 174,000 تومان\nخرید تا جمعه"
    for ((offset, note) in listOf(0L to "پیامک بانکی خودکار", 600_000L to "اینترنت خانه")) {
      dao.insertTransaction(
        TransactionEntity(
          amountRial = 1_740_000L,
          type = TransactionType.EXPENSE,
          categoryId = categoryId,
          note = note,
          epochDay = 20_000L,
          createdAtMillis = ts + offset,
          smsHash = "offer-$offset",
        )
      )
    }

    val result =
      repo.reconcileSmsTransactions(
        scannedMessages =
          listOf(
            ScannedSmsMessage("Operator", offer, ts),
            ScannedSmsMessage("Operator", offer, ts + 600_000L),
          ),
        sinceMillis = ts - 1L,
        isSenderAllowed = { true },
      )

    assertEquals(1, result.removed)
    assertEquals(0, result.added)
    assertEquals(listOf("اینترنت خانه"), dao.allTransactions().map { it.note })
  }

  @Test
  fun loanInstallmentsAutoMatchAndPreventDuplicatesAcrossManualAndSms() = runTest {
    val dao = InMemoryHesabDao()
    val repo = RoomHesabRepository(dao)
    repo.ensureDefaultCategories()
    val expenseCatId = dao.getCategoriesByType(TransactionType.EXPENSE).first().id

    val month1Day = JalaliCalendar.toGregorian(1405, 1, 10).toEpochDay()
    val month2Day = JalaliCalendar.toGregorian(1405, 2, 10).toEpochDay()
    val month3Day = JalaliCalendar.toGregorian(1405, 3, 10).toEpochDay()

    // Month 1 bank SMS already arrived before the loan was created
    val month1SmsTs = 1_798_000_000_000L
    assertTrue(
      repo.saveParsedSmsTransaction(
        ParsedBankSms(
          amountRial = 20_000_000L,
          type = TransactionType.EXPENSE,
          suggestedCategoryName = "سایر هزینه‌ها",
          note = "بانک ملت • پیامک خودکار",
          epochDay = JalaliCalendar.toGregorian(1405, 1, 12).toEpochDay(),
          smsHash = "loan-m1-sms",
          bankName = "بانک ملت",
          timestampMillis = month1SmsTs,
          sender = "200040",
        )
      )
    )

    // Create 3-month loan
    val loanId =
      repo.saveLoan(
        LoanEntity(
          title = "وام قرض‌الحسنه",
          monthlyAmountRial = 20_000_000L,
          startEpochDay = month1Day,
          endEpochDay = month3Day,
          categoryId = expenseCatId,
          bankName = "بانک ملت",
        )
      )

    val initialInstallments = dao.getInstallmentsForLoan(loanId)
    assertEquals(3, initialInstallments.size)
    // Month 1 auto-matched the pre-existing SMS transaction!
    assertTrue(initialInstallments[0].isPaid)
    assertFalse(initialInstallments[1].isPaid)
    assertFalse(initialInstallments[2].isPaid)
    assertEquals(1, dao.allTransactions().size)

    // Month 2: user manually marks installment paid FIRST (creates 1 transaction)
    assertTrue(repo.markInstallmentPaid(initialInstallments[1].id))
    assertEquals(2, dao.allTransactions().size)
    assertTrue(dao.getInstallmentsForLoan(loanId)[1].isPaid)

    // Later in Month 2, the bank SMS arrives with exact amount & bank -> must NOT create a duplicate!
    val month2SmsTs = month1SmsTs + 30L * 24L * 60L * 60L * 1000L
    assertFalse(
      repo.saveParsedSmsTransaction(
        ParsedBankSms(
          amountRial = 20_000_000L,
          type = TransactionType.EXPENSE,
          suggestedCategoryName = "سایر هزینه‌ها",
          note = "بانک ملت • پیامک خودکار",
          epochDay = JalaliCalendar.toGregorian(1405, 2, 11).toEpochDay(),
          smsHash = "loan-m2-sms",
          bankName = "بانک ملت",
          timestampMillis = month2SmsTs,
          sender = "200040",
        )
      )
    )
    // Still only 2 transactions total, and Month 2 tx now carries the SMS hash!
    assertEquals(2, dao.allTransactions().size)
    assertTrue(dao.allTransactions().any { it.smsHash == "loan-m2-sms" })

    // Month 3: bank SMS arrives -> auto-marks Month 3 installment as Paid!
    val month3SmsTs = month2SmsTs + 31L * 24L * 60L * 60L * 1000L
    assertTrue(
      repo.saveParsedSmsTransaction(
        ParsedBankSms(
          amountRial = 20_000_000L,
          type = TransactionType.EXPENSE,
          suggestedCategoryName = "سایر هزینه‌ها",
          note = "بانک ملت • پیامک خودکار",
          epochDay = month3Day,
          smsHash = "loan-m3-sms",
          bankName = "بانک ملت",
          timestampMillis = month3SmsTs,
          sender = "200040",
        )
      )
    )
    val finalInstallments = dao.getInstallmentsForLoan(loanId)
    assertTrue(finalInstallments.all { it.isPaid })
    assertEquals(3, dao.allTransactions().size)
  }
}

internal class InMemoryHesabDao : HesabDao {
  private val categories = MutableStateFlow<List<CategoryEntity>>(emptyList())
  private val transactions = MutableStateFlow<List<TransactionEntity>>(emptyList())
  private val loans = MutableStateFlow<List<LoanEntity>>(emptyList())
  private val installments = MutableStateFlow<List<LoanInstallmentEntity>>(emptyList())
  private var nextCategoryId = 1L
  private var nextTxId = 1L
  private var nextLoanId = 1L
  private var nextInstallmentId = 1L

  val uncertainMessages = MutableStateFlow<List<UncertainMessageEntity>>(emptyList())

  override fun observePendingUncertainMessages(): Flow<List<UncertainMessageEntity>> =
    uncertainMessages.map { list -> list.filter { it.status == UncertainMessageStatus.PENDING } }

  override suspend fun getUncertainMessages(): List<UncertainMessageEntity> =
    uncertainMessages.value

  override suspend fun insertUncertainMessage(message: UncertainMessageEntity): Long {
    val id = uncertainMessages.value.size + 1L
    uncertainMessages.value += message.copy(id = id)
    return id
  }

  override suspend fun updateUncertainMessage(message: UncertainMessageEntity) {
    uncertainMessages.value =
      uncertainMessages.value.map { if (it.id == message.id) message else it }
  }

  fun clearTransactions() {
    transactions.value = emptyList()
  }

  fun allTransactions(): List<TransactionEntity> = transactions.value

  override fun observeTransactionsInRange(
    startEpochDay: Long,
    endEpochDay: Long,
  ): Flow<List<TransactionWithCategory>> = MutableStateFlow(emptyList())

  override fun observeCategories(): Flow<List<CategoryEntity>> = categories

  override fun observeCategoriesByType(type: TransactionType): Flow<List<CategoryEntity>> =
    categories.map { list -> list.filter { it.type == type } }

  override suspend fun categoryCount(): Int = categories.value.size

  override suspend fun countTransactionsForCategory(categoryId: Long): Int =
    transactions.value.count { it.categoryId == categoryId }

  override suspend fun countLoansForCategory(categoryId: Long): Int =
    loans.value.count { it.categoryId == categoryId }

  override suspend fun countBySmsHash(smsHash: String): Int =
    transactions.value.count { it.smsHash == smsHash }

  override suspend fun countSimilarTransactions(
    amountRial: Long,
    type: TransactionType,
    timestampMillis: Long,
    windowMillis: Long,
  ): Int =
    transactions.value.count { tx ->
      tx.amountRial == amountRial &&
        tx.type == type &&
        abs(tx.createdAtMillis - timestampMillis) <= windowMillis
    }

  override suspend fun getTransactionById(id: Long): TransactionEntity? =
    transactions.value.firstOrNull { it.id == id }

  override suspend fun getTransactionWithCategoryById(id: Long): TransactionWithCategory? {
    val transaction = getTransactionById(id) ?: return null
    val category = categories.value.firstOrNull { it.id == transaction.categoryId } ?: return null
    return TransactionWithCategory(transaction, category)
  }

  override suspend fun getAutoTrackedTransactions(): List<TransactionEntity> =
    transactions.value.filter { it.smsHash != null }.sortedByDescending { it.createdAtMillis }

  override suspend fun getTransactionsForEpochDay(epochDay: Long): List<TransactionEntity> =
    transactions.value
      .filter { it.epochDay == epochDay }
      .sortedByDescending { it.createdAtMillis }

  override suspend fun getTransactionsByType(type: TransactionType): List<TransactionEntity> =
    transactions.value.filter { it.type == type }.sortedBy { it.epochDay }

  override suspend fun deleteTransactionsByIds(ids: List<Long>) {
    val idSet = ids.toSet()
    transactions.value = transactions.value.filterNot { it.id in idSet }
  }

  override suspend fun getCategoriesByType(type: TransactionType): List<CategoryEntity> =
    categories.value.filter { it.type == type }

  override suspend fun getExcludedCategoryIds(): List<Long> =
    categories.value.filter { it.excludeFromTotals }.map { it.id }

  override fun observeLoansWithInstallments(): Flow<List<LoanWithInstallments>> =
    MutableStateFlow(emptyList())

  override suspend fun getAllLoans(): List<LoanEntity> = loans.value

  override suspend fun getLoanById(loanId: Long): LoanEntity? =
    loans.value.firstOrNull { it.id == loanId }

  override suspend fun getInstallmentsForLoan(loanId: Long): List<LoanInstallmentEntity> =
    installments.value.filter { it.loanId == loanId }.sortedBy { it.installmentNumber }

  override suspend fun getAllInstallments(): List<LoanInstallmentEntity> = installments.value

  override suspend fun getInstallmentById(installmentId: Long): LoanInstallmentEntity? =
    installments.value.firstOrNull { it.id == installmentId }

  override suspend fun getInstallmentByLinkedTransactionId(
    transactionId: Long
  ): LoanInstallmentEntity? =
    installments.value.firstOrNull { it.linkedTransactionId == transactionId }

  override suspend fun insertLoan(loan: LoanEntity): Long {
    val id = if (loan.id == 0L) nextLoanId++ else loan.id
    loans.value = loans.value + loan.copy(id = id)
    return id
  }

  override suspend fun updateLoan(loan: LoanEntity) {
    loans.value = loans.value.map { if (it.id == loan.id) loan else it }
  }

  override suspend fun deleteLoan(loan: LoanEntity) {
    loans.value = loans.value.filterNot { it.id == loan.id }
    installments.value = installments.value.filterNot { it.loanId == loan.id }
  }

  override suspend fun insertInstallments(installments: List<LoanInstallmentEntity>) {
    val inserted =
      installments.map { inst ->
        val id = if (inst.id == 0L) nextInstallmentId++ else inst.id
        inst.copy(id = id)
      }
    this.installments.value = this.installments.value + inserted
  }

  override suspend fun updateInstallment(installment: LoanInstallmentEntity) {
    installments.value =
      installments.value.map { if (it.id == installment.id) installment else it }
  }

  override suspend fun deleteInstallmentsByIds(ids: List<Long>) {
    val idSet = ids.toSet()
    installments.value = installments.value.filterNot { it.id in idSet }
  }

  override suspend fun insertTransaction(transaction: TransactionEntity): Long {
    val id = if (transaction.id == 0L) nextTxId++ else transaction.id
    transactions.value = transactions.value + transaction.copy(id = id)
    return id
  }

  override suspend fun updateTransaction(transaction: TransactionEntity) {
    transactions.value = transactions.value.map { if (it.id == transaction.id) transaction else it }
  }

  override suspend fun deleteTransaction(transaction: TransactionEntity) {
    transactions.value = transactions.value.filterNot { it.id == transaction.id }
  }

  override suspend fun insertCategory(category: CategoryEntity): Long {
    val id = if (category.id == 0L) nextCategoryId++ else category.id
    categories.value = categories.value + category.copy(id = id)
    return id
  }

  override suspend fun updateCategory(category: CategoryEntity) {
    categories.value = categories.value.map { if (it.id == category.id) category else it }
  }

  override suspend fun insertCategories(categories: List<CategoryEntity>) {
    val inserted =
      categories.map { cat ->
        val id = if (cat.id == 0L) nextCategoryId++ else cat.id
        cat.copy(id = id)
      }
    this.categories.value = this.categories.value + inserted
  }

  override suspend fun deleteCategory(category: CategoryEntity) {
    categories.value = categories.value.filterNot { it.id == category.id }
  }
}
