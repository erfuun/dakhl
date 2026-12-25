package com.hesab.app.data

import com.hesab.app.data.local.CategoryEntity
import com.hesab.app.data.local.DefaultCategories
import com.hesab.app.data.local.HesabDao
import com.hesab.app.data.local.TransactionEntity
import com.hesab.app.data.local.TransactionWithCategory
import com.hesab.app.data.model.TransactionType
import com.hesab.app.sms.ParsedBankSms
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface DeleteCategoryResult {
  data object Deleted : DeleteCategoryResult
  data object HasTransactions : DeleteCategoryResult
  data object LastCategoryOfType : DeleteCategoryResult
}

interface HesabRepository {
  suspend fun ensureDefaultCategories()

  fun observeTransactionsInRange(
    startEpochDay: Long,
    endEpochDay: Long,
  ): Flow<List<TransactionWithCategory>>

  fun observeCategories(): Flow<List<CategoryEntity>>

  suspend fun saveTransaction(transaction: TransactionEntity)

  suspend fun saveParsedSmsTransaction(parsed: ParsedBankSms): Boolean

  suspend fun deleteTransaction(transaction: TransactionEntity)

  suspend fun addCategory(
    name: String,
    type: TransactionType,
    iconKey: String,
    colorHex: Long,
  ): Long

  suspend fun updateCategory(category: CategoryEntity)

  suspend fun deleteCategory(category: CategoryEntity): DeleteCategoryResult
}

class RoomHesabRepository(private val dao: HesabDao) : HesabRepository {
  private val smsImportMutex = Mutex()

  override suspend fun ensureDefaultCategories() {
    if (dao.categoryCount() == 0) {
      dao.insertCategories(DefaultCategories.items)
    }
  }

  override fun observeTransactionsInRange(
    startEpochDay: Long,
    endEpochDay: Long,
  ): Flow<List<TransactionWithCategory>> =
    dao.observeTransactionsInRange(startEpochDay, endEpochDay)

  override fun observeCategories(): Flow<List<CategoryEntity>> = dao.observeCategories()

  override suspend fun saveTransaction(transaction: TransactionEntity) {
    if (transaction.id == 0L) {
      dao.insertTransaction(transaction)
    } else {
      dao.updateTransaction(transaction)
    }
  }

  override suspend fun saveParsedSmsTransaction(parsed: ParsedBankSms): Boolean =
    smsImportMutex.withLock {
      ensureDefaultCategories()
      if (dao.countBySmsHash(parsed.smsHash) > 0) return@withLock false
      if (
        dao.countSimilarTransactions(
          amountRial = parsed.amountRial,
          type = parsed.type,
          timestampMillis = parsed.timestampMillis,
          windowMillis = DUPLICATE_WINDOW_MILLIS,
        ) > 0
      ) {
        return@withLock false
      }
      val categories = dao.getCategoriesByType(parsed.type)
      val matched =
        categories.firstOrNull { it.name == parsed.suggestedCategoryName }
          ?: categories.firstOrNull()
          ?: return@withLock false
      dao.insertTransaction(
        TransactionEntity(
          amountRial = parsed.amountRial,
          type = parsed.type,
          categoryId = matched.id,
          note = parsed.note,
          epochDay = parsed.epochDay,
          createdAtMillis = parsed.timestampMillis,
          smsHash = parsed.smsHash,
          bankName = parsed.bankName,
        )
      )
      true
    }

  companion object {
    private const val DUPLICATE_WINDOW_MILLIS = 5 * 60_000L
  }

  override suspend fun deleteTransaction(transaction: TransactionEntity) {
    dao.deleteTransaction(transaction)
  }

  override suspend fun addCategory(
    name: String,
    type: TransactionType,
    iconKey: String,
    colorHex: Long,
  ): Long =
    dao.insertCategory(
      CategoryEntity(
        name = name.trim(),
        type = type,
        iconKey = iconKey,
        colorHex = colorHex,
        isDefault = false,
      )
    )

  override suspend fun updateCategory(category: CategoryEntity) {
    dao.updateCategory(category.copy(name = category.name.trim()))
  }

  override suspend fun deleteCategory(category: CategoryEntity): DeleteCategoryResult {
    val count = dao.countTransactionsForCategory(category.id)
    if (count > 0) return DeleteCategoryResult.HasTransactions
    val sameTypeCategories = dao.getCategoriesByType(category.type)
    if (sameTypeCategories.size <= 1) return DeleteCategoryResult.LastCategoryOfType
    dao.deleteCategory(category)
    return DeleteCategoryResult.Deleted
  }
}
