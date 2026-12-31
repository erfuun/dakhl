package com.hesab.app.sms

import android.app.Notification
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.hesab.app.HesabApplication
import com.hesab.app.quicknote.QuickNoteDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Used in addition to the default SMS app, in case Android doesn't report one. */
private val COMMON_SMS_APPS =
  setOf("com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms")

/** Words that Iranian banks use in the package names of their apps. */
private val BANK_APP_WORDS =
  listOf(
    "bank",
    "mellat",
    "melli",
    "saman",
    "pasargad",
    "tejarat",
    "saderat",
    "sepah",
    "keshavarzi",
    "ayandeh",
    "refah",
    "maskan",
    "parsian",
    "resalat",
    "karafarin",
    "wepod",
    "mobillet",
  )

/**
 * Whether bank messages can come from this app: an SMS app or a bank's own app. Others, such as mail,
 * chat and shopping apps, also mention purchases and amounts.
 */
internal fun canShowBankMessages(packageName: String, defaultSmsApp: String?): Boolean =
  packageName == defaultSmsApp ||
    packageName in COMMON_SMS_APPS ||
    BANK_APP_WORDS.any { packageName.lowercase().contains(it) }

class BankNotificationListenerService : NotificationListenerService() {
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

  override fun onNotificationPosted(sbn: StatusBarNotification?) {
    if (sbn == null) return
    if (sbn.packageName == packageName) return
    if (!AutoTrackPrefs.isNotificationEnabled(this)) return
    if (!canShowBankMessages(sbn.packageName, Telephony.Sms.getDefaultSmsPackage(this))) return

    val extras = sbn.notification?.extras ?: return
    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
    val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().trim()
    val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
    val body = if (bigText.isNotEmpty()) bigText else text
    if (body.isEmpty()) return
    if (!SmsSenderPrefs.shouldProcessSender(this, title)) return

    val origin = SmsSenderPrefs.originOf(this, title)
    val parsed = BankSmsParser.parse(title, body, sbn.postTime, origin = origin) ?: return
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
