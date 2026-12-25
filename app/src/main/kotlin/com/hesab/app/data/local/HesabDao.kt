package com.hesab.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.hesab.app.data.model.TransactionType
import kotlinx.coroutines.flow.Flow

@Dao
interface HesabDao {
  @Transaction
  @Query(
    """
    SELECT * FROM transactions
    WHERE epochDay BETWEEN :startEpochDay AND :endEpochDay
    ORDER BY epochDay DESC, createdAtMillis DESC
    """
  )
  fun observeTransactionsInRange(
    startEpochDay: Long,
    endEpochDay: Long,
  ): Flow<List<TransactionWithCategory>>

  @Query("SELECT * FROM categories ORDER BY type ASC, isDefault DESC, id ASC")
  fun observeCategories(): Flow<List<CategoryEntity>>

  @Query("SELECT * FROM categories WHERE type = :type ORDER BY isDefault DESC, id ASC")
  fun observeCategoriesByType(type: TransactionType): Flow<List<CategoryEntity>>

  @Query("SELECT COUNT(*) FROM categories")
  suspend fun categoryCount(): Int

  @Query("SELECT COUNT(*) FROM transactions WHERE categoryId = :categoryId")
  suspend fun countTransactionsForCategory(categoryId: Long): Int

  @Query("SELECT COUNT(*) FROM transactions WHERE smsHash = :smsHash")
  suspend fun countBySmsHash(smsHash: String): Int

  @Query(
    """
    SELECT COUNT(*) FROM transactions
    WHERE amountRial = :amountRial
      AND type = :type
      AND ABS(createdAtMillis - :timestampMillis) <= :windowMillis
    """
  )
  suspend fun countSimilarTransactions(
    amountRial: Long,
    type: TransactionType,
    timestampMillis: Long,
    windowMillis: Long,
  ): Int

  @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
  suspend fun getTransactionById(id: Long): TransactionEntity?

  @Query("SELECT * FROM transactions WHERE smsHash IS NOT NULL ORDER BY createdAtMillis DESC")
  suspend fun getAutoTrackedTransactions(): List<TransactionEntity>

  @Query("DELETE FROM transactions WHERE id IN (:ids)")
  suspend fun deleteTransactionsByIds(ids: List<Long>)

  @Query("SELECT * FROM categories WHERE type = :type ORDER BY isDefault DESC, id ASC")
  suspend fun getCategoriesByType(type: TransactionType): List<CategoryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTransaction(transaction: TransactionEntity): Long

  @Update
  suspend fun updateTransaction(transaction: TransactionEntity)

  @Delete
  suspend fun deleteTransaction(transaction: TransactionEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCategory(category: CategoryEntity): Long

  @Update
  suspend fun updateCategory(category: CategoryEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCategories(categories: List<CategoryEntity>)

  @Delete
  suspend fun deleteCategory(category: CategoryEntity)
}
