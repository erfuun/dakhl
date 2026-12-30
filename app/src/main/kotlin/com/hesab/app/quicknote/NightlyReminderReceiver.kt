package com.hesab.app.quicknote

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.hesab.app.HesabApplication
import com.hesab.app.data.model.TransactionType
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NightlyReminderReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val appContext = context.applicationContext
    when (intent.action) {
      Intent.ACTION_BOOT_COMPLETED,
      Intent.ACTION_TIME_CHANGED,
      Intent.ACTION_TIMEZONE_CHANGED,
      Intent.ACTION_MY_PACKAGE_REPLACED -> {
        NightlyReminderScheduler.syncSchedule(appContext)
        return
      }
      NightlyReminderScheduler.ACTION_NIGHTLY_REMINDER -> {
        if (!QuickNotePrefs.isNightlyReminderEnabled(appContext)) return
        val app = appContext as? HesabApplication ?: return
        if (!NightlyReminderScheduler.claimDueReminder(appContext)) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
          try {
            val todayEpochDay = LocalDate.now().toEpochDay()
            val unnotedExpenses =
              app.repository.getUnnotedTransactionsForDay(todayEpochDay).filter {
                it.type == TransactionType.EXPENSE
              }
            if (unnotedExpenses.isNotEmpty()) {
              QuickNoteNotifier.showNightlyReminderNotification(appContext, unnotedExpenses)
            }
          } finally {
            pendingResult.finish()
          }
        }
      }
    }
  }
}
