package com.hesab.app.data.local

import androidx.room.Embedded
import androidx.room.Relation

data class TransactionWithCategory(
  @Embedded val transaction: TransactionEntity,
  @Relation(parentColumn = "categoryId", entityColumn = "id")
  val category: CategoryEntity,
) {
  val isExcludedFromTotals: Boolean
    get() = transaction.excludeFromTotals ?: category.excludeFromTotals
}
