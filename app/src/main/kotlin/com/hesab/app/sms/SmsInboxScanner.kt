package com.hesab.app.sms

import android.content.Context
import android.provider.Telephony
import com.hesab.app.data.HesabRepository
import com.hesab.app.data.ScannedSmsMessage
import com.hesab.app.data.SmsSyncResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class RecentSenderMessage(
  val body: String,
  val timestampMillis: Long,
)

data class RecentSmsSender(
  val displayAddress: String,
  val normalizedAddress: String,
  val messageCount: Int,
  val recentMessages: List<RecentSenderMessage> = emptyList(),
)

object SmsInboxScanner {
  suspend fun syncRecentBankSms(
    context: Context,
    repository: HesabRepository,
    daysBack: Int = 30,
  ): SmsSyncResult {
    // The user may have changed the sender lists since these questions were asked
    repository.rejectUncertainMessagesFrom(SmsSenderPrefs.getBlockedSenders(context))
    val recorded = repository.recordUncertainMessagesFrom(SmsSenderPrefs.getAllowedSenders(context))
    val result = reconcileInbox(context, repository, daysBack)
    return result.copy(added = result.added + recorded)
  }

  private suspend fun reconcileInbox(
    context: Context,
    repository: HesabRepository,
    daysBack: Int,
  ): SmsSyncResult =
    withContext(Dispatchers.IO) {
      val isSenderAllowed: (String) -> Boolean = { sender ->
        SmsSenderPrefs.shouldProcessSender(context, sender)
      }
      if (!AutoTrackPrefs.hasSmsPermissions(context)) {
        return@withContext repository.reconcileSmsTransactions(
          scannedMessages = emptyList(),
          sinceMillis = null,
          isSenderAllowed = isSenderAllowed,
        )
      }

      val sinceMillis = System.currentTimeMillis() - daysBack * 24L * 60L * 60L * 1000L
      val projection =
        arrayOf(
          Telephony.Sms.ADDRESS,
          Telephony.Sms.BODY,
          Telephony.Sms.DATE,
        )
      val selection = "${Telephony.Sms.DATE} >= ?"
      val selectionArgs = arrayOf(sinceMillis.toString())

      val scannedMessages = mutableListOf<ScannedSmsMessage>()
      context.contentResolver
        .query(
          Telephony.Sms.Inbox.CONTENT_URI,
          projection,
          selection,
          selectionArgs,
          "${Telephony.Sms.DATE} DESC",
        )
        ?.use { cursor ->
          val addressIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
          val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
          val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
          while (cursor.moveToNext()) {
            val sender = if (addressIdx >= 0) cursor.getString(addressIdx).orEmpty() else ""
            val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
            val timestamp =
              if (dateIdx >= 0) cursor.getLong(dateIdx) else System.currentTimeMillis()
            scannedMessages +=
              ScannedSmsMessage(
                sender = sender,
                body = body,
                timestampMillis = timestamp,
                origin = SmsSenderPrefs.originOf(context, sender),
                access = SmsSenderPrefs.accessOf(context, sender),
              )
          }
        }

      repository.reconcileSmsTransactions(
        scannedMessages = scannedMessages,
        sinceMillis = sinceMillis,
        isSenderAllowed = isSenderAllowed,
      )
    }

  suspend fun listRecentSenders(
    context: Context,
    daysBack: Int = 30,
    limit: Int = 25,
    maxMessagesPerSender: Int = 3,
  ): List<RecentSmsSender> =
    withContext(Dispatchers.IO) {
      if (!AutoTrackPrefs.hasSmsPermissions(context)) return@withContext emptyList()

      val sinceMillis = System.currentTimeMillis() - daysBack * 24L * 60L * 60L * 1000L
      val projection =
        arrayOf(
          Telephony.Sms.ADDRESS,
          Telephony.Sms.BODY,
          Telephony.Sms.DATE,
        )
      val selection = "${Telephony.Sms.DATE} >= ?"
      val selectionArgs = arrayOf(sinceMillis.toString())

      class Accumulator(
        val displayAddress: String,
        var count: Int = 0,
        val messages: MutableList<RecentSenderMessage> = mutableListOf(),
      )

      val bySender = linkedMapOf<String, Accumulator>()
      context.contentResolver
        .query(
          Telephony.Sms.Inbox.CONTENT_URI,
          projection,
          selection,
          selectionArgs,
          "${Telephony.Sms.DATE} DESC",
        )
        ?.use { cursor ->
          val addressIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
          val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
          val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
          while (cursor.moveToNext()) {
            val raw = if (addressIdx >= 0) cursor.getString(addressIdx).orEmpty().trim() else ""
            val normalized = SmsSenderFilter.normalizeSender(raw)
            if (normalized.isEmpty()) continue
            val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty().trim() else ""
            val timestamp =
              if (dateIdx >= 0) cursor.getLong(dateIdx) else System.currentTimeMillis()

            val acc = bySender.getOrPut(normalized) { Accumulator(displayAddress = raw) }
            acc.count += 1
            if (acc.messages.size < maxMessagesPerSender && body.isNotEmpty()) {
              acc.messages += RecentSenderMessage(body = body, timestampMillis = timestamp)
            }
          }
        }

      bySender.entries
        .map { (normalized, acc) ->
          RecentSmsSender(
            displayAddress = acc.displayAddress,
            normalizedAddress = normalized,
            messageCount = acc.count,
            recentMessages = acc.messages,
          )
        }
        .sortedByDescending { it.messageCount }
        .take(limit)
    }
}
