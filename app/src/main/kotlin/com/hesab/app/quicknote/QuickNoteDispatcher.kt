package com.hesab.app.quicknote

import android.content.Context
import com.hesab.app.data.local.TransactionEntity
import com.hesab.app.data.model.TransactionType

object QuickNoteDispatcher {

  /** Asks for a note only for expenses. Income is recorded without asking. */
  fun onTransactionCaptured(context: Context, transaction: TransactionEntity) {
    if (transaction.type != TransactionType.EXPENSE) return

    val appContext = context.applicationContext
    if (QuickNotePrefs.isNotificationEnabled(appContext)) {
      QuickNoteNotifier.showTransactionNotification(appContext, transaction)
    }
  }
}
