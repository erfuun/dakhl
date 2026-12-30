package com.hesab.app.quicknote

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.hesab.app.HesabApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class QuickNoteActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != QuickNoteNotifier.ACTION_SAVE_INLINE_NOTE) return
    val txId = intent.getLongExtra(QuickNoteNotifier.EXTRA_OPEN_TRANSACTION_ID, -1L)
    val notificationId = intent.getIntExtra(QuickNoteNotifier.EXTRA_NOTIFICATION_ID, -1)
    val noteText =
      RemoteInput.getResultsFromIntent(intent)
        ?.getCharSequence(QuickNoteNotifier.KEY_QUICK_NOTE_REPLY)
        ?.toString()
        ?.trim()
        .orEmpty()

    if (txId <= 0L || noteText.isEmpty()) return

    val app = context.applicationContext as? HesabApplication ?: return
    val pendingResult = goAsync()
    CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
      try {
        val updated = app.repository.updateTransactionNote(txId, noteText)
        if (updated && notificationId > 0) {
          QuickNoteNotifier.showSavedConfirmation(context, notificationId, noteText)
        }
      } finally {
        pendingResult.finish()
      }
    }
  }
}
