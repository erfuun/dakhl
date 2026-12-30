package com.hesab.app.quicknote

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.hesab.app.MainActivity
import com.hesab.app.R
import com.hesab.app.data.local.TransactionEntity
import com.hesab.app.data.model.TransactionType
import com.hesab.app.util.CurrencyUnit
import com.hesab.app.util.formatAmount

object QuickNoteNotifier {
  private const val CHANNEL_TRANSACTION_NOTE = "dakhl_quick_note_tx"

  const val EXTRA_OPEN_TRANSACTION_ID = "extra_open_transaction_id"
  const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
  const val KEY_QUICK_NOTE_REPLY = "key_quick_note_reply"
  const val ACTION_SAVE_INLINE_NOTE = "com.hesab.app.action.SAVE_INLINE_NOTE"

  private const val TX_NOTIFICATION_BASE_ID = 41000

  private fun ensureChannels(context: Context) {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return
    val txChannel =
      NotificationChannel(
          CHANNEL_TRANSACTION_NOTE,
          "یادداشت سریع تراکنش‌ها",
          NotificationManager.IMPORTANCE_HIGH,
        )
        .apply {
          description = "اعلان برای ثبت یادداشت تراکنش‌های خودکار"
        }
    manager.createNotificationChannel(txChannel)
  }

  private fun notificationIdForTransaction(txId: Long): Int =
    TX_NOTIFICATION_BASE_ID + ((txId.toInt() and 0x0FFF).coerceAtLeast(1))

  fun showTransactionNotification(context: Context, transaction: TransactionEntity) {
    if (!QuickNotePrefs.hasPostNotificationPermission(context)) return
    ensureChannels(context)

    val notificationId = notificationIdForTransaction(transaction.id)
    val amountText = formatAmount(transaction.amountRial, CurrencyUnit.TOMAN, includeUnit = true)
    val typeLabel = if (transaction.type == TransactionType.EXPENSE) "خرید جدید" else "واریز جدید"
    val bankSuffix = transaction.bankName?.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
    val title = "$typeLabel$bankSuffix"
    val content = "$amountText — برای ثبت یادداشت لمس کنید"

    val openIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(EXTRA_OPEN_TRANSACTION_ID, transaction.id)
      }
    val contentPendingIntent =
      PendingIntent.getActivity(
        context,
        notificationId,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val builder =
      NotificationCompat.Builder(context, CHANNEL_TRANSACTION_NOTE)
        .setSmallIcon(R.drawable.ic_launcher_monochrome)
        .setContentTitle(title)
        .setContentText(content)
        .setStyle(NotificationCompat.BigTextStyle().bigText(content))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setAutoCancel(true)
        .setContentIntent(contentPendingIntent)

    if (transaction.id > 0L) {
      builder.addAction(buildInlineNoteAction(context, transaction.id, notificationId))
    }

    post(context, notificationId, builder.build())
  }

  fun showSavedConfirmation(context: Context, notificationId: Int, savedNote: String) {
    if (!QuickNotePrefs.hasPostNotificationPermission(context)) return
    ensureChannels(context)
    val notification =
      NotificationCompat.Builder(context, CHANNEL_TRANSACTION_NOTE)
        .setSmallIcon(R.drawable.ic_launcher_monochrome)
        .setContentTitle("یادداشت ذخیره شد ✓")
        .setContentText(savedNote)
        .setAutoCancel(true)
        .setTimeoutAfter(2500L)
        .setSilent(true)
        .build()
    post(context, notificationId, notification)
  }

  /** Lint can't see that callers check [QuickNotePrefs.hasPostNotificationPermission] first. */
  @SuppressLint("MissingPermission")
  private fun post(context: Context, notificationId: Int, notification: Notification) {
    runCatching { NotificationManagerCompat.from(context).notify(notificationId, notification) }
  }

  private fun buildInlineNoteAction(
    context: Context,
    transactionId: Long,
    notificationId: Int,
  ): NotificationCompat.Action {
    val remoteInput =
      RemoteInput.Builder(KEY_QUICK_NOTE_REPLY)
        .setLabel("یادداشت را بنویسید...")
        .build()

    val replyIntent =
      Intent(context, QuickNoteActionReceiver::class.java).apply {
        action = ACTION_SAVE_INLINE_NOTE
        putExtra(EXTRA_OPEN_TRANSACTION_ID, transactionId)
        putExtra(EXTRA_NOTIFICATION_ID, notificationId)
      }
    val replyPendingIntent =
      PendingIntent.getBroadcast(
        context,
        notificationId + 10000,
        replyIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
      )

    return NotificationCompat.Action.Builder(
        R.drawable.ic_launcher_monochrome,
        "افزودن یادداشت",
        replyPendingIntent,
      )
      .addRemoteInput(remoteInput)
      .setAllowGeneratedReplies(false)
      .build()
  }
}
