package com.hesab.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "loan_installments",
  foreignKeys =
    [
      ForeignKey(
        entity = LoanEntity::class,
        parentColumns = ["id"],
        childColumns = ["loanId"],
        onDelete = ForeignKey.CASCADE,
      ),
      ForeignKey(
        entity = TransactionEntity::class,
        parentColumns = ["id"],
        childColumns = ["linkedTransactionId"],
        onDelete = ForeignKey.SET_NULL,
      ),
    ],
  indices = [Index("loanId"), Index("linkedTransactionId"), Index("dueEpochDay")],
)
data class LoanInstallmentEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val loanId: Long,
  val installmentNumber: Int,
  val jalaliYear: Int,
  val jalaliMonth: Int,
  val dueEpochDay: Long,
  val amountRial: Long,
  val isPaid: Boolean = false,
  val paidAtMillis: Long? = null,
  val linkedTransactionId: Long? = null,
)
