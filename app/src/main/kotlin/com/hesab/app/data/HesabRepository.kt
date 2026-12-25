package com.hesab.app.data

import com.hesab.app.data.local.CategoryEntity
import com.hesab.app.data.local.DefaultCategories
import com.hesab.app.data.local.HesabDao
import com.hesab.app.data.local.TransactionEntity
import com.hesab.app.data.local.TransactionWithCategory
import com.hesab.app.data.model.TransactionType
import com.hesab.app.sms.BankSmsParser
import com.hesab.app.sms.ParsedBankSms
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SmsSyncResult(
  val added: Int = 0,
  val updated: Int = 0,
  val removed: Int = 0,
) {
  val hasChanges: Boolean
    get() = added > 0 || updated > 0 || removed > 0
}

data class ScannedSmsMessage(
  val sender: String,
  val body: String,
  val timestampMillis: Long,
)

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

  suspend fun reconcileSmsTransactions(
    scannedMessages: List<ScannedSmsMessage>,
    sinceMillis: Long?,
    isSenderAllowed: (String) -> Boolean,
  ): SmsSyncResult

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
      val toSave =
        if (transaction.smsSender == null && transaction.smsHash != null) {
          val existing = dao.getTransactionById(transaction.id)
          if (existing?.smsSender != null) transaction.copy(smsSender = existing.smsSender)
          else transaction
        } else {
          transaction
        }
      dao.updateTransaction(toSave)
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
          smsSender = parsed.sender,
        )
      )
      true
    }

  override suspend fun reconcileSmsTransactions(
    scannedMessages: List<ScannedSmsMessage>,
    sinceMillis: Long?,
    isSenderAllowed: (String) -> Boolean,
  ): SmsSyncResult =
    smsImportMutex.withLock {
      ensureDefaultCategories()

      val existingAuto = dao.getAutoTrackedTransactions()
      val matchedIds = mutableSetOf<Long>()
      val toDeleteIds = mutableSetOf<Long>()

      // 1. Remove auto-tracked transactions whose stored sender is no longer allowed
      for (tx in existingAuto) {
        val storedSender = tx.smsSender
        if (storedSender != null && !isSenderAllowed(storedSender)) {
          toDeleteIds += tx.id
        }
      }

      // 2. Classify scanned inbox SMS messages into valid, disallowed-but-parseable, and rejected
      val validParsed = mutableListOf<ParsedBankSms>()
      val disallowedParsed = mutableListOf<ParsedBankSms>()
      val rejectedTimestamps = mutableListOf<Long>()

      for (msg in scannedMessages) {
        val allowed = isSenderAllowed(msg.sender)
        val parsed = BankSmsParser.parse(msg.sender, msg.body, msg.timestampMillis)
        when {
          allowed && parsed != null -> validParsed += parsed
          !allowed && parsed != null -> {
            disallowedParsed += parsed
            rejectedTimestamps += msg.timestampMillis
          }
          else -> rejectedTimestamps += msg.timestampMillis
        }
      }

      // 3. Match valid parsed messages against existing auto-tracked transactions (update or add)
      val pendingUpdates = mutableListOf<TransactionEntity>()
      val pendingInserts = mutableListOf<ParsedBankSms>()
      val activeHashes =
        existingAuto.filter { it.id !in toDeleteIds }.mapNotNull { it.smsHash }.toMutableSet()
      var updatedCount = 0

      for (parsed in validParsed) {
        val candidates = existingAuto.filter { it.id !in matchedIds && it.id !in toDeleteIds }
        val match =
          candidates.firstOrNull { it.smsHash == parsed.smsHash }
            ?: candidates.firstOrNull { it.createdAtMillis == parsed.timestampMillis }
            ?: candidates.firstOrNull {
              it.amountRial == parsed.amountRial &&
                it.type == parsed.type &&
                abs(it.createdAtMillis - parsed.timestampMillis) <= DUPLICATE_WINDOW_MILLIS
            }

        if (match != null) {
          matchedIds += match.id
          val newCategoryId =
            if (match.type != parsed.type) {
              resolveCategoryId(parsed) ?: match.categoryId
            } else {
              match.categoryId
            }
          val newNote =
            if (isAutoGeneratedSmsNote(match.note)) parsed.note else match.note
          val desiredHash =
            if (parsed.smsHash != match.smsHash && parsed.smsHash in activeHashes) {
              match.smsHash
            } else {
              parsed.smsHash
            }
          val updatedEntity =
            match.copy(
              amountRial = parsed.amountRial,
              type = parsed.type,
              categoryId = newCategoryId,
              note = newNote,
              epochDay = parsed.epochDay,
              smsHash = desiredHash,
              bankName = parsed.bankName,
              smsSender = parsed.sender ?: match.smsSender,
            )

          val visibleChanged =
            match.amountRial != updatedEntity.amountRial ||
              match.type != updatedEntity.type ||
              match.categoryId != updatedEntity.categoryId ||
              match.note != updatedEntity.note ||
              match.epochDay != updatedEntity.epochDay ||
              match.bankName != updatedEntity.bankName
          val metadataChanged =
            match.smsHash != updatedEntity.smsHash || match.smsSender != updatedEntity.smsSender

          if (visibleChanged || metadataChanged) {
            if (match.smsHash != null) activeHashes -= match.smsHash
            if (desiredHash != null) activeHashes += desiredHash
            pendingUpdates += updatedEntity
            if (visibleChanged) {
              updatedCount++
            }
          }
        } else {
          // Skip duplicates within the same scan batch
          val duplicateInBatch =
            pendingInserts.any { existing ->
              existing.smsHash == parsed.smsHash ||
                (existing.amountRial == parsed.amountRial &&
                  existing.type == parsed.type &&
                  abs(existing.timestampMillis - parsed.timestampMillis) <= DUPLICATE_WINDOW_MILLIS)
            }
          if (!duplicateInBatch && parsed.smsHash !in activeHashes) {
            pendingInserts += parsed
            activeHashes += parsed.smsHash
          }
        }
      }

      // 4. Remove unmatched auto-tracked transactions in the scanned window that correspond to
      //    now-disallowed senders or newly-rejected messages (e.g. previously imported OTPs)
      for (tx in existingAuto) {
        if (tx.id in matchedIds || tx.id in toDeleteIds) continue
        if (sinceMillis != null && tx.createdAtMillis < sinceMillis) continue

        val matchesDisallowed =
          disallowedParsed.any { p ->
            tx.smsHash == p.smsHash ||
              (tx.amountRial == p.amountRial &&
                tx.type == p.type &&
                abs(tx.createdAtMillis - p.timestampMillis) <= DUPLICATE_WINDOW_MILLIS)
          }
        val matchesRejectedTimestamp =
          rejectedTimestamps.any { ts ->
            abs(tx.createdAtMillis - ts) <= REJECTED_TIMESTAMP_WINDOW_MILLIS
          }

        if (matchesDisallowed || matchesRejectedTimestamp) {
          toDeleteIds += tx.id
        }
      }

      // 5. Execute deletes first, then updates, then inserts (avoiding smsHash unique collisions)
      if (toDeleteIds.isNotEmpty()) {
        dao.deleteTransactionsByIds(toDeleteIds.toList())
      }
      for (entity in pendingUpdates) {
        dao.updateTransaction(entity)
      }
      var addedCount = 0
      for (parsed in pendingInserts) {
        if (dao.countBySmsHash(parsed.smsHash) > 0) continue
        if (
          dao.countSimilarTransactions(
            amountRial = parsed.amountRial,
            type = parsed.type,
            timestampMillis = parsed.timestampMillis,
            windowMillis = DUPLICATE_WINDOW_MILLIS,
          ) > 0
        ) {
          continue
        }
        val categoryId = resolveCategoryId(parsed) ?: continue
        dao.insertTransaction(
          TransactionEntity(
            amountRial = parsed.amountRial,
            type = parsed.type,
            categoryId = categoryId,
            note = parsed.note,
            epochDay = parsed.epochDay,
            createdAtMillis = parsed.timestampMillis,
            smsHash = parsed.smsHash,
            bankName = parsed.bankName,
            smsSender = parsed.sender,
          )
        )
        addedCount++
      }

      SmsSyncResult(
        added = addedCount,
        updated = updatedCount,
        removed = toDeleteIds.size,
      )
    }

  private suspend fun resolveCategoryId(parsed: ParsedBankSms): Long? {
    val categories = dao.getCategoriesByType(parsed.type)
    return (categories.firstOrNull { it.name == parsed.suggestedCategoryName }
        ?: categories.firstOrNull())
      ?.id
  }

  private fun isAutoGeneratedSmsNote(note: String): Boolean {
    val trimmed = note.trim()
    return trimmed.isEmpty() ||
      trimmed == "پیامک بانکی خودکار" ||
      trimmed.endsWith("• پیامک خودکار")
  }

  companion object {
    private const val DUPLICATE_WINDOW_MILLIS = 5 * 60_000L
    private const val REJECTED_TIMESTAMP_WINDOW_MILLIS = 15_000L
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
