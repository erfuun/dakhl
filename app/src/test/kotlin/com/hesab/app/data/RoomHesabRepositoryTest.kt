package com.hesab.app.data

import com.hesab.app.data.local.CategoryEntity
import com.hesab.app.data.local.DefaultCategories
import com.hesab.app.data.local.HesabDao
import com.hesab.app.data.local.TransactionEntity
import com.hesab.app.data.local.TransactionWithCategory
import com.hesab.app.data.model.TransactionType
import com.hesab.app.sms.ParsedBankSms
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
}

private class InMemoryHesabDao : HesabDao {
  private val categories = MutableStateFlow<List<CategoryEntity>>(emptyList())
  private val transactions = MutableStateFlow<List<TransactionEntity>>(emptyList())
  private var nextCategoryId = 1L
  private var nextTxId = 1L

  fun clearTransactions() {
    transactions.value = emptyList()
  }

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

  override suspend fun getCategoriesByType(type: TransactionType): List<CategoryEntity> =
    categories.value.filter { it.type == type }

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
