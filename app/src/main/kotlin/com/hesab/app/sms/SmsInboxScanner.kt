package com.hesab.app.sms

import android.content.Context
import android.provider.Telephony
import com.hesab.app.data.HesabRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
}
