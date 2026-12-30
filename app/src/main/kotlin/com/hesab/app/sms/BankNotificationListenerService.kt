package com.hesab.app.sms

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.hesab.app.HesabApplication
import com.hesab.app.quicknote.QuickNoteDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class BankNotificationListenerService : NotificationListenerService() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun onNotificationPosted(sbn: StatusBarNotification?) {
    if (sbn == null) return
    if (sbn.packageName == packageName) return
    if (!AutoTrackPrefs.isNotificationEnabled(this)) return

    val extras = sbn.notification?.extras ?: return
    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
    val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().trim()
    val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
    val body = if (bigText.isNotEmpty()) bigText else text
    if (body.isEmpty()) return
    if (!SmsSenderPrefs.shouldProcessSender(this, title)) return

    val parsed = BankSmsParser.parse(title, body, sbn.postTime) ?: return
    val app = applicationContext as? HesabApplication ?: return

    serviceScope.launch {
      val saved = app.repository.saveParsedSmsTransactionAndGetEntity(parsed)
      if (saved != null) {
        QuickNoteDispatcher.onTransactionCaptured(applicationContext, saved)
      }
    }
  }

  override fun onDestroy() {
    serviceScope.cancel()
    super.onDestroy()
  }
}
