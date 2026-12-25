package com.hesab.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
  tableName = "loans",
  foreignKeys =
    [
      ForeignKey(
        entity = CategoryEntity::class,
        parentColumns = ["id"],
        childColumns = ["categoryId"],
        onDelete = ForeignKey.RESTRICT,
      )
    ],
  indices = [Index("categoryId")],
)
data class LoanEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val title: String,
  val monthlyAmountRial: Long,
  val startEpochDay: Long,
  val endEpochDay: Long,
  val categoryId: Long,
  val bankName: String? = null,
  val note: String = "",
  val createdAtMillis: Long = System.currentTimeMillis(),
)
