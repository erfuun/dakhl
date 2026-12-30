package com.hesab.app.quicknote

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
import com.hesab.app.data.local.TransactionEntity
import com.hesab.app.data.model.TransactionType

object QuickNoteDispatcher {

  /** Asks for a note only for expenses. Income is recorded without asking. */
  fun onTransactionCaptured(context: Context, transaction: TransactionEntity) {
    if (transaction.type != TransactionType.EXPENSE) return

    val appContext = context.applicationContext
    if (canShowOverlay(appContext)) {
      QuickNoteOverlayController.show(appContext, transaction)
    } else if (QuickNotePrefs.isNotificationEnabled(appContext)) {
      QuickNoteNotifier.showTransactionNotification(appContext, transaction)
    }
  }

  fun canShowOverlay(context: Context): Boolean =
    isScreenOnAndUnlocked(context) &&
      QuickNotePrefs.isOverlayEnabled(context) &&
      QuickNotePrefs.hasOverlayPermission(context)

  private fun isScreenOnAndUnlocked(context: Context): Boolean {
    val powerManager = context.getSystemService(PowerManager::class.java)
    val keyguardManager = context.getSystemService(KeyguardManager::class.java)
    val isInteractive = powerManager?.isInteractive == true
    val isLocked = keyguardManager?.isKeyguardLocked == true
    return isInteractive && !isLocked
  }
}
