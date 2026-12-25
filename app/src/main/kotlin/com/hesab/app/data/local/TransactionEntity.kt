package com.hesab.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.hesab.app.data.model.TransactionType

@Entity(
  tableName = "transactions",
  foreignKeys =
    [
      ForeignKey(
        entity = CategoryEntity::class,
        parentColumns = ["id"],
        childColumns = ["categoryId"],
        onDelete = ForeignKey.RESTRICT,
      )
    ],
  indices = [Index("categoryId"), Index("epochDay"), Index(value = ["smsHash"], unique = true)],
)
data class TransactionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val amountRial: Long,
  val type: TransactionType,
  val categoryId: Long,
  val note: String,
  val epochDay: Long,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val smsHash: String? = null,
  val bankName: String? = null,
  val smsSender: String? = null,
  val excludeFromTotals: Boolean? = null,
)
