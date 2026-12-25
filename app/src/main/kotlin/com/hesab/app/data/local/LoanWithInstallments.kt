package com.hesab.app.data.local

import androidx.room.Embedded
import androidx.room.Relation

data class LoanWithInstallments(
  @Embedded val loan: LoanEntity,
  @Relation(parentColumn = "categoryId", entityColumn = "id") val category: CategoryEntity,
  @Relation(parentColumn = "id", entityColumn = "loanId")
  val installments: List<LoanInstallmentEntity>,
) {
  val sortedInstallments: List<LoanInstallmentEntity>
    get() = installments.sortedBy { it.installmentNumber }

  val totalCount: Int
    get() = installments.size

  val paidCount: Int
    get() = installments.count { it.isPaid }

  val remainingRial: Long
    get() = installments.filterNot { it.isPaid }.sumOf { it.amountRial }
}
