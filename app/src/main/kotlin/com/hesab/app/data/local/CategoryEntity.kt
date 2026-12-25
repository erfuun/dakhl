package com.hesab.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.hesab.app.data.model.TransactionType

@Entity(tableName = "categories")
data class CategoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val name: String,
  val type: TransactionType,
  val iconKey: String,
  val colorHex: Long,
  val isDefault: Boolean = false,
  val excludeFromTotals: Boolean = false,
)
