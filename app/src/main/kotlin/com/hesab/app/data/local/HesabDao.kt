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

  @Query("SELECT COUNT(*) FROM loans WHERE categoryId = :categoryId")
  suspend fun countLoansForCategory(categoryId: Long): Int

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

  @Transaction
  @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
  suspend fun getTransactionWithCategoryById(id: Long): TransactionWithCategory?

  @Query("SELECT * FROM transactions WHERE epochDay = :epochDay ORDER BY createdAtMillis DESC")
  suspend fun getTransactionsForEpochDay(epochDay: Long): List<TransactionEntity>

  @Query("SELECT * FROM transactions WHERE smsHash IS NOT NULL ORDER BY createdAtMillis DESC")
  suspend fun getAutoTrackedTransactions(): List<TransactionEntity>

  @Query("SELECT * FROM transactions WHERE type = :type ORDER BY epochDay ASC, createdAtMillis ASC")
  suspend fun getTransactionsByType(type: TransactionType): List<TransactionEntity>

  @Query("DELETE FROM transactions WHERE id IN (:ids)")
  suspend fun deleteTransactionsByIds(ids: List<Long>)

  @Query("SELECT * FROM categories WHERE type = :type ORDER BY isDefault DESC, id ASC")
  suspend fun getCategoriesByType(type: TransactionType): List<CategoryEntity>

  @Query("SELECT id FROM categories WHERE excludeFromTotals = 1")
  suspend fun getExcludedCategoryIds(): List<Long>

  @Transaction
  @Query("SELECT * FROM loans ORDER BY startEpochDay DESC, id DESC")
  fun observeLoansWithInstallments(): Flow<List<LoanWithInstallments>>

  @Query("SELECT * FROM loans ORDER BY startEpochDay ASC, id ASC")
  suspend fun getAllLoans(): List<LoanEntity>

  @Query("SELECT * FROM loans WHERE id = :loanId LIMIT 1")
  suspend fun getLoanById(loanId: Long): LoanEntity?

  @Query("SELECT * FROM loan_installments WHERE loanId = :loanId ORDER BY installmentNumber ASC")
  suspend fun getInstallmentsForLoan(loanId: Long): List<LoanInstallmentEntity>

  @Query("SELECT * FROM loan_installments ORDER BY dueEpochDay ASC, id ASC")
  suspend fun getAllInstallments(): List<LoanInstallmentEntity>

  @Query("SELECT * FROM loan_installments WHERE id = :installmentId LIMIT 1")
  suspend fun getInstallmentById(installmentId: Long): LoanInstallmentEntity?

  @Query("SELECT * FROM loan_installments WHERE linkedTransactionId = :transactionId LIMIT 1")
  suspend fun getInstallmentByLinkedTransactionId(transactionId: Long): LoanInstallmentEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertLoan(loan: LoanEntity): Long

  @Update
  suspend fun updateLoan(loan: LoanEntity)

  @Delete
  suspend fun deleteLoan(loan: LoanEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertInstallments(installments: List<LoanInstallmentEntity>)

  @Update
  suspend fun updateInstallment(installment: LoanInstallmentEntity)

  @Query("DELETE FROM loan_installments WHERE id IN (:ids)")
  suspend fun deleteInstallmentsByIds(ids: List<Long>)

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

  @Query(
    "SELECT * FROM uncertain_messages WHERE status = 'PENDING' ORDER BY receivedAtMillis DESC, id DESC"
  )
  fun observePendingUncertainMessages(): Flow<List<UncertainMessageEntity>>

  @Query("SELECT * FROM uncertain_messages ORDER BY receivedAtMillis DESC, id DESC")
  suspend fun getUncertainMessages(): List<UncertainMessageEntity>

  @Insert
  suspend fun insertUncertainMessage(message: UncertainMessageEntity): Long

  @Update
  suspend fun updateUncertainMessage(message: UncertainMessageEntity)
}
