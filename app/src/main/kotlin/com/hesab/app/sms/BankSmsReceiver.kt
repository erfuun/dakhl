package com.hesab.app.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.hesab.app.HesabApplication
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
    val timestamp = messages.first().timestampMillis
    val fullBody = buildString {
      for (part in messages) {
        append(part.messageBody.orEmpty())
      }
    }

    val reading = BankMessageIntake.read(context, sender, fullBody, timestamp)
    if (reading == BankMessageReading.NotTransaction) return

    val pendingResult = goAsync()
    val app = context.applicationContext as? HesabApplication
    if (app == null) {
      pendingResult.finish()
      return
    }

    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        BankMessageIntake.handle(app, sender, fullBody, reading)
      } finally {
        pendingResult.finish()
      }
    }
  }
}
