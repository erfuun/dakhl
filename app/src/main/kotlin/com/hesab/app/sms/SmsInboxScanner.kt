package com.hesab.app.sms

import android.content.Context
import android.provider.Telephony
import com.hesab.app.data.HesabRepository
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
  suspend fun scanRecentBankSms(
    context: Context,
    repository: HesabRepository,
    daysBack: Int = 30,
  ): Int =
    withContext(Dispatchers.IO) {
      if (!AutoTrackPrefs.hasSmsPermissions(context)) return@withContext 0

      val sinceMillis = System.currentTimeMillis() - daysBack * 24L * 60L * 60L * 1000L
      val projection =
        arrayOf(
          Telephony.Sms.ADDRESS,
          Telephony.Sms.BODY,
          Telephony.Sms.DATE,
        )
      val selection = "${Telephony.Sms.DATE} >= ?"
      val selectionArgs = arrayOf(sinceMillis.toString())

      var importedCount = 0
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
            if (!SmsSenderPrefs.shouldProcessSender(context, sender)) continue
            val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
            val timestamp =
              if (dateIdx >= 0) cursor.getLong(dateIdx) else System.currentTimeMillis()

            val parsed = BankSmsParser.parse(sender, body, timestamp) ?: continue
            if (repository.saveParsedSmsTransaction(parsed)) {
              importedCount++
            }
          }
        }
      importedCount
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
