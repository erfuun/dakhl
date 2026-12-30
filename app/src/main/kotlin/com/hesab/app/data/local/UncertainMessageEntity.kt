package com.hesab.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.hesab.app.data.model.TransactionType
import com.hesab.app.sms.BankMessageDoubt

enum class UncertainMessageStatus {
  PENDING,
  RECORDED,
  REJECTED,
}

/** A message that may be a bank transaction, waiting for the user's answer or already answered. */
@Entity(tableName = "uncertain_messages")
data class UncertainMessageEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val sender: String,
  /** Cleared once answered. [messageKey] is enough to recognize the message again. */
  val body: String,
  val receivedAtMillis: Long,
  /** The best guess, for the user to check. */
  val amountRial: Long,
  val type: TransactionType,
  val doubts: Set<BankMessageDoubt>,
  val messageKey: String,
  val status: UncertainMessageStatus = UncertainMessageStatus.PENDING,
  /** The transaction the user confirmed. SMS sync must not change or remove it. */
  val transactionId: Long? = null,
) {
  val isAnsweredByUser: Boolean
    get() = status == UncertainMessageStatus.REJECTED || transactionId != null
}
