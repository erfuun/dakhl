package com.hesab.app.data

import com.hesab.app.data.local.CategoryEntity
import com.hesab.app.data.local.DefaultCategories
import com.hesab.app.data.local.HesabDao
import com.hesab.app.data.local.LoanEntity
import com.hesab.app.data.local.LoanInstallmentEntity
import com.hesab.app.data.local.LoanWithInstallments
import com.hesab.app.data.local.TransactionEntity
import com.hesab.app.data.local.TransactionWithCategory
import com.hesab.app.data.model.TransactionType
import com.hesab.app.sms.BankSmsParser
import com.hesab.app.sms.MessageOrigin
import com.hesab.app.sms.ParsedBankSms
import com.hesab.app.util.toPersianDigits
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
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
  val origin: MessageOrigin = MessageOrigin.UNVERIFIED,
)

data class NoteChange(val transactionId: Long, val note: String)

sealed interface DeleteCategoryResult {
  data object Deleted : DeleteCategoryResult
  data object HasTransactions : DeleteCategoryResult
  data object LastCategoryOfType : DeleteCategoryResult
}

interface HesabRepository {
  /** Notes saved with [updateTransactionNote], for a transaction sheet that is already open. */
  val noteChanges: Flow<NoteChange>
    get() = emptyFlow()

  suspend fun ensureDefaultCategories()

  fun observeTransactionsInRange(
    startEpochDay: Long,
    endEpochDay: Long,
  ): Flow<List<TransactionWithCategory>>

  fun observeCategories(): Flow<List<CategoryEntity>>

  suspend fun saveTransaction(transaction: TransactionEntity)

  suspend fun saveParsedSmsTransaction(parsed: ParsedBankSms): Boolean

  suspend fun saveParsedSmsTransactionAndGetEntity(parsed: ParsedBankSms): TransactionEntity? = null

  suspend fun getTransactionWithCategory(transactionId: Long): TransactionWithCategory? = null

  suspend fun updateTransactionNote(transactionId: Long, note: String): Boolean = false

  suspend fun getUnnotedTransactionsForDay(epochDay: Long): List<TransactionEntity> = emptyList()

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

  fun observeLoans(): Flow<List<LoanWithInstallments>>

  suspend fun saveLoan(loan: LoanEntity): Long

  suspend fun deleteLoan(loan: LoanEntity)

  suspend fun markInstallmentPaid(installmentId: Long): Boolean

  suspend fun unmarkInstallmentPaid(installmentId: Long)
}

class RoomHesabRepository(private val dao: HesabDao) : HesabRepository {
  private val smsImportMutex = Mutex()
  private val mutableNoteChanges = MutableSharedFlow<NoteChange>(extraBufferCapacity = 16)

  override val noteChanges: Flow<NoteChange> = mutableNoteChanges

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
      val insertedId = dao.insertTransaction(transaction)
      val saved = transaction.copy(id = insertedId)
      if (saved.type == TransactionType.EXPENSE) {
        smsImportMutex.withLock { autoLinkTransactionToMatchingInstallment(saved) }
      }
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
    saveParsedSmsTransactionAndGetEntity(parsed) != null

  override suspend fun saveParsedSmsTransactionAndGetEntity(
    parsed: ParsedBankSms
  ): TransactionEntity? =
    smsImportMutex.withLock {
      ensureDefaultCategories()
      if (dao.countBySmsHash(parsed.smsHash) > 0) return@withLock null
      if (
        dao.countSimilarTransactions(
          amountRial = parsed.amountRial,
          type = parsed.type,
          timestampMillis = parsed.timestampMillis,
          windowMillis = DUPLICATE_WINDOW_MILLIS,
        ) > 0
      ) {
        return@withLock null
      }
      if (tryMergeSmsIntoPaidLoanTransaction(parsed)) {
        return@withLock null
      }
      val categories = dao.getCategoriesByType(parsed.type)
      val matched =
        categories.firstOrNull { it.name == parsed.suggestedCategoryName }
          ?: categories.firstOrNull()
          ?: return@withLock null
      val entity =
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
      val insertedId = dao.insertTransaction(entity)
      val saved = entity.copy(id = insertedId)
      if (parsed.type == TransactionType.EXPENSE) {
        autoLinkTransactionToMatchingInstallment(saved)
      }
      saved
    }

  override suspend fun getTransactionWithCategory(transactionId: Long): TransactionWithCategory? =
    dao.getTransactionWithCategoryById(transactionId)

  override suspend fun updateTransactionNote(transactionId: Long, note: String): Boolean =
    smsImportMutex.withLock {
      val trimmed = note.trim()
      if (transactionId <= 0L || trimmed.isEmpty()) return@withLock false
      val existing = dao.getTransactionById(transactionId) ?: return@withLock false
      dao.updateTransaction(existing.copy(note = trimmed))
      mutableNoteChanges.tryEmit(NoteChange(transactionId, trimmed))
      true
    }

  override suspend fun getUnnotedTransactionsForDay(epochDay: Long): List<TransactionEntity> =
    dao.getTransactionsForEpochDay(epochDay).filter { isAutoGeneratedSmsNote(it.note) }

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
        val parsed = BankSmsParser.parse(msg.sender, msg.body, msg.timestampMillis, origin = msg.origin)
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
        // A note written by the user confirms the transaction, whatever the parser thinks of the message
        val matchesRejectedTimestamp =
          isAutoGeneratedSmsNote(tx.note) &&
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
        if (tryMergeSmsIntoPaidLoanTransaction(parsed)) {
          continue
        }
        val categoryId = resolveCategoryId(parsed) ?: continue
        val entity =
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
        val insertedId = dao.insertTransaction(entity)
        if (parsed.type == TransactionType.EXPENSE) {
          autoLinkTransactionToMatchingInstallment(entity.copy(id = insertedId))
        }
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

  override suspend fun deleteTransaction(transaction: TransactionEntity) {
    smsImportMutex.withLock {
      val linked = dao.getInstallmentByLinkedTransactionId(transaction.id)
      if (linked != null) {
        dao.updateInstallment(
          linked.copy(isPaid = false, paidAtMillis = null, linkedTransactionId = null)
        )
      }
      dao.deleteTransaction(transaction)
    }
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
    val txCount = dao.countTransactionsForCategory(category.id)
    val loanCount = dao.countLoansForCategory(category.id)
    if (txCount > 0 || loanCount > 0) return DeleteCategoryResult.HasTransactions
    val sameTypeCategories = dao.getCategoriesByType(category.type)
    if (sameTypeCategories.size <= 1) return DeleteCategoryResult.LastCategoryOfType
    dao.deleteCategory(category)
    return DeleteCategoryResult.Deleted
  }

  override fun observeLoans(): Flow<List<LoanWithInstallments>> = dao.observeLoansWithInstallments()

  override suspend fun saveLoan(loan: LoanEntity): Long =
    smsImportMutex.withLock {
      ensureDefaultCategories()
      val cleaned =
        loan.copy(
          title = loan.title.trim(),
          bankName = loan.bankName?.trim()?.takeIf { it.isNotEmpty() },
          note = loan.note.trim(),
        )
      val loanId =
        if (cleaned.id == 0L) {
          dao.insertLoan(cleaned)
        } else {
          dao.updateLoan(cleaned)
          cleaned.id
        }
      val savedLoan = cleaned.copy(id = loanId)
      val schedule =
        LoanScheduleEngine.generateSchedule(savedLoan.startEpochDay, savedLoan.endEpochDay)
      val existingInstallments = dao.getInstallmentsForLoan(loanId)
      val existingByYearMonth =
        existingInstallments.associateBy { it.jalaliYear to it.jalaliMonth }
      val keptIds = mutableSetOf<Long>()
      val toInsert = mutableListOf<LoanInstallmentEntity>()

      for (item in schedule) {
        val prev = existingByYearMonth[item.jalaliYear to item.jalaliMonth]
        if (prev != null) {
          keptIds += prev.id
          val updated =
            prev.copy(
              installmentNumber = item.installmentNumber,
              dueEpochDay = item.dueEpochDay,
              amountRial = savedLoan.monthlyAmountRial,
            )
          if (updated != prev) {
            dao.updateInstallment(updated)
          }
        } else {
          toInsert +=
            LoanInstallmentEntity(
              loanId = loanId,
              installmentNumber = item.installmentNumber,
              jalaliYear = item.jalaliYear,
              jalaliMonth = item.jalaliMonth,
              dueEpochDay = item.dueEpochDay,
              amountRial = savedLoan.monthlyAmountRial,
            )
        }
      }

      val toDeleteIds = existingInstallments.map { it.id }.filter { it !in keptIds }
      if (toDeleteIds.isNotEmpty()) {
        dao.deleteInstallmentsByIds(toDeleteIds)
      }
      if (toInsert.isNotEmpty()) {
        dao.insertInstallments(toInsert)
      }

      autoMatchExistingTransactionsForLoan(savedLoan)
      loanId
    }

  override suspend fun deleteLoan(loan: LoanEntity) {
    smsImportMutex.withLock { dao.deleteLoan(loan) }
  }

  override suspend fun markInstallmentPaid(installmentId: Long): Boolean =
    smsImportMutex.withLock {
      val installment = dao.getInstallmentById(installmentId) ?: return@withLock false
      if (installment.isPaid) return@withLock false
      val loan = dao.getLoanById(installment.loanId) ?: return@withLock false

      val alreadyLinkedTxIds =
        dao.getAllInstallments().mapNotNull { it.linkedTransactionId }.toSet()
      val matchingExistingTx =
        dao.getTransactionsByType(TransactionType.EXPENSE).firstOrNull { tx ->
          tx.id !in alreadyLinkedTxIds &&
            LoanScheduleEngine.matchesTransaction(
              loan = loan,
              installment = installment,
              txType = tx.type,
              txAmountRial = tx.amountRial,
              txEpochDay = tx.epochDay,
              txBankName = tx.bankName,
              txNote = tx.note,
            )
        }

      if (matchingExistingTx != null) {
        dao.updateInstallment(
          installment.copy(
            isPaid = true,
            paidAtMillis = matchingExistingTx.createdAtMillis,
            linkedTransactionId = matchingExistingTx.id,
          )
        )
        return@withLock true
      }

      val now = System.currentTimeMillis()
      val newTxId =
        dao.insertTransaction(
          TransactionEntity(
            amountRial = installment.amountRial,
            type = TransactionType.EXPENSE,
            categoryId = loan.categoryId,
            note = formatManualLoanPaymentNote(loan.title, installment.installmentNumber),
            epochDay = installment.dueEpochDay,
            createdAtMillis = now,
            smsHash = null,
            bankName = loan.bankName,
          )
        )
      dao.updateInstallment(
        installment.copy(
          isPaid = true,
          paidAtMillis = now,
          linkedTransactionId = newTxId,
        )
      )
      true
    }

  override suspend fun unmarkInstallmentPaid(installmentId: Long) {
    smsImportMutex.withLock {
      val installment = dao.getInstallmentById(installmentId) ?: return@withLock
      if (!installment.isPaid) return@withLock
      val linkedId = installment.linkedTransactionId
      dao.updateInstallment(
        installment.copy(
          isPaid = false,
          paidAtMillis = null,
          linkedTransactionId = null,
        )
      )
      if (linkedId != null) {
        val linkedTx = dao.getTransactionById(linkedId)
        if (linkedTx != null && linkedTx.smsHash == null && linkedTx.note.startsWith(MANUAL_LOAN_NOTE_PREFIX)) {
          dao.deleteTransaction(linkedTx)
        }
      }
    }
  }

  private suspend fun autoMatchExistingTransactionsForLoan(loan: LoanEntity) {
    val allInstallments = dao.getAllInstallments()
    val linkedTxIds = allInstallments.mapNotNull { it.linkedTransactionId }.toMutableSet()
    val unpaidForLoan =
      allInstallments.filter { it.loanId == loan.id && !it.isPaid }.sortedBy { it.installmentNumber }
    if (unpaidForLoan.isEmpty()) return

    val excludedCategoryIds = dao.getExcludedCategoryIds().toSet()
    val expenses =
      dao.getTransactionsByType(TransactionType.EXPENSE).filterNot {
        it.excludeFromTotals ?: (it.categoryId in excludedCategoryIds)
      }
    for (installment in unpaidForLoan) {
      val match =
        expenses.firstOrNull { tx ->
          tx.id !in linkedTxIds &&
            LoanScheduleEngine.matchesTransaction(
              loan = loan,
              installment = installment,
              txType = tx.type,
              txAmountRial = tx.amountRial,
              txEpochDay = tx.epochDay,
              txBankName = tx.bankName,
              txNote = tx.note,
            )
        }
      if (match != null) {
        linkedTxIds += match.id
        dao.updateInstallment(
          installment.copy(
            isPaid = true,
            paidAtMillis = match.createdAtMillis,
            linkedTransactionId = match.id,
          )
        )
      }
    }
  }

  private suspend fun autoLinkTransactionToMatchingInstallment(tx: TransactionEntity) {
    if (tx.id == 0L || tx.type != TransactionType.EXPENSE) return
    val isExcluded = tx.excludeFromTotals ?: (tx.categoryId in dao.getExcludedCategoryIds())
    if (isExcluded) return
    val loansById = dao.getAllLoans().associateBy { it.id }
    if (loansById.isEmpty()) return

    val unpaidInstallments = dao.getAllInstallments().filter { !it.isPaid }
    val match =
      unpaidInstallments.firstOrNull { installment ->
        val loan = loansById[installment.loanId] ?: return@firstOrNull false
        LoanScheduleEngine.matchesTransaction(
          loan = loan,
          installment = installment,
          txType = tx.type,
          txAmountRial = tx.amountRial,
          txEpochDay = tx.epochDay,
          txBankName = tx.bankName,
          txNote = tx.note,
        )
      }
    if (match != null) {
      dao.updateInstallment(
        match.copy(
          isPaid = true,
          paidAtMillis = tx.createdAtMillis,
          linkedTransactionId = tx.id,
        )
      )
    }
  }

  private suspend fun tryMergeSmsIntoPaidLoanTransaction(parsed: ParsedBankSms): Boolean {
    if (parsed.type != TransactionType.EXPENSE) return false
    val loansById = dao.getAllLoans().associateBy { it.id }
    if (loansById.isEmpty()) return false

    val paidInstallments =
      dao.getAllInstallments().filter { it.isPaid && it.linkedTransactionId != null }
    for (installment in paidInstallments) {
      val loan = loansById[installment.loanId] ?: continue
      if (
        !LoanScheduleEngine.matchesTransaction(
          loan = loan,
          installment = installment,
          txType = parsed.type,
          txAmountRial = parsed.amountRial,
          txEpochDay = parsed.epochDay,
          txBankName = parsed.bankName,
          txNote = parsed.note,
        )
      ) {
        continue
      }
      val linkedId = installment.linkedTransactionId ?: continue
      val existingTx = dao.getTransactionById(linkedId) ?: continue
      // Only absorb SMS into a manually created loan payment (avoid absorbing into another SMS tx)
      if (existingTx.smsHash == null) {
        dao.updateTransaction(
          existingTx.copy(
            smsHash = parsed.smsHash,
            smsSender = parsed.sender,
            bankName = parsed.bankName ?: existingTx.bankName,
            createdAtMillis = parsed.timestampMillis,
            epochDay = parsed.epochDay,
          )
        )
        dao.updateInstallment(installment.copy(paidAtMillis = parsed.timestampMillis))
        return true
      }
    }
    return false
  }

  private fun formatManualLoanPaymentNote(loanTitle: String, installmentNumber: Int): String =
    "${MANUAL_LOAN_NOTE_PREFIX}$loanTitle (${toPersianDigits(installmentNumber.toString())})"

  companion object {
    private const val DUPLICATE_WINDOW_MILLIS = 5 * 60_000L
    private const val REJECTED_TIMESTAMP_WINDOW_MILLIS = 15_000L
    private const val MANUAL_LOAN_NOTE_PREFIX = "قسط "
  }
}
