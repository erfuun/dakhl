package com.hesab.app.sms

import android.content.Context
import com.hesab.app.HesabApplication
import com.hesab.app.quicknote.QuickNoteDispatcher
import com.hesab.app.quicknote.QuickNoteNotifier

/** Handles an incoming SMS or notification: records it, asks the user about it, or ignores it. */
internal object BankMessageIntake {
  fun read(
    context: Context,
    sender: String,
    body: String,
    timestampMillis: Long,
  ): BankMessageReading {
    val access = SmsSenderPrefs.accessOf(context, sender)
    if (access == SenderAccess.BLOCKED) return BankMessageReading.NotTransaction
    val origin = SmsSenderPrefs.originOf(context, sender)
    return BankSmsParser.read(sender, body, timestampMillis, origin = origin).withAccess(access)
  }

  suspend fun handle(
    app: HesabApplication,
    sender: String,
    body: String,
    reading: BankMessageReading,
  ) {
    when (reading) {
      BankMessageReading.NotTransaction -> Unit
      is BankMessageReading.Transaction -> {
        val saved = app.repository.saveParsedSmsTransactionAndGetEntity(reading.parsed)
        if (saved != null) QuickNoteDispatcher.onTransactionCaptured(app, saved)
        // This may have answered a question about the same message, asked when its notification came
        if (app.repository.getPendingUncertainMessages().isEmpty()) {
          QuickNoteNotifier.cancelUncertainMessages(app)
        }
      }
      is BankMessageReading.Unsure ->
        if (app.repository.addUncertainMessage(sender, body, reading)) {
          QuickNoteNotifier.showUncertainMessages(
            app,
            app.repository.getPendingUncertainMessages(),
          )
        }
    }
  }
}
