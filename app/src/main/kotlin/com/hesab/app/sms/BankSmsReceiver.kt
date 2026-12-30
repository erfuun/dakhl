package com.hesab.app.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.hesab.app.HesabApplication
import com.hesab.app.quicknote.QuickNoteDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BankSmsReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
    if (!AutoTrackPrefs.isEnabled(context)) return

    val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent)
    if (messages.isNullOrEmpty()) return

    val sender = messages.first().originatingAddress.orEmpty()
    if (!SmsSenderPrefs.shouldProcessSender(context, sender)) return
    val timestamp = messages.first().timestampMillis
    val fullBody = buildString {
      for (part in messages) {
        append(part.messageBody.orEmpty())
      }
    }

    val origin = SmsSenderPrefs.originOf(context, sender)
    val parsed = BankSmsParser.parse(sender, fullBody, timestamp, origin = origin) ?: return

    val pendingResult = goAsync()
    val app = context.applicationContext as? HesabApplication
    if (app == null) {
      pendingResult.finish()
      return
    }

    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        val saved = app.repository.saveParsedSmsTransactionAndGetEntity(parsed)
        if (saved != null) {
          QuickNoteDispatcher.onTransactionCaptured(context.applicationContext, saved)
        }
      } finally {
        pendingResult.finish()
      }
    }
  }
}
