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
import com.hesab.app.data.local.UncertainMessageEntity
import com.hesab.app.data.model.TransactionType
import com.hesab.app.sms.BankMessageDoubt
import com.hesab.app.util.CurrencyUnit
import com.hesab.app.util.formatAmount
import com.hesab.app.util.isolateDirection
import com.hesab.app.util.toPersianDigits

object QuickNoteNotifier {
  private const val CHANNEL_TRANSACTION_NOTE = "dakhl_quick_note_tx"
  private const val CHANNEL_NIGHTLY_REMINDER = "dakhl_nightly_reminder"
  private const val CHANNEL_UNCERTAIN_MESSAGES = "dakhl_uncertain_messages"

  const val EXTRA_REVIEW_MESSAGES = "extra_review_messages"
  const val EXTRA_OPEN_TRANSACTION_ID = "extra_open_transaction_id"
  const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
  const val KEY_QUICK_NOTE_REPLY = "key_quick_note_reply"
  const val ACTION_SAVE_INLINE_NOTE = "com.hesab.app.action.SAVE_INLINE_NOTE"

  private const val NIGHTLY_REMINDER_NOTIFICATION_ID = -1
  private const val UNCERTAIN_MESSAGES_NOTIFICATION_ID = -2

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
    val nightlyChannel =
      NotificationChannel(
          CHANNEL_NIGHTLY_REMINDER,
          "یادآوری شبانه تراکنش‌ها",
          NotificationManager.IMPORTANCE_DEFAULT,
        )
        .apply {
          description = "یادآوری ساعت ۲۱ برای تراکنش‌های بدون یادداشت امروز"
        }
    val uncertainChannel =
      NotificationChannel(
          CHANNEL_UNCERTAIN_MESSAGES,
          "پیام‌های نیازمند تأیید",
          NotificationManager.IMPORTANCE_DEFAULT,
        )
        .apply {
          description = "پرسش درباره پیام‌هایی که شاید تراکنش بانکی باشند"
        }
    manager.createNotificationChannel(txChannel)
    manager.createNotificationChannel(nightlyChannel)
    manager.createNotificationChannel(uncertainChannel)
  }

  /** Also the request code of its intents. The app's other notifications must use negative IDs. */
  private fun notificationIdForTransaction(txId: Long): Int = txId.toInt()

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

  fun showNightlyReminderNotification(context: Context, unnoted: List<TransactionEntity>) {
    if (unnoted.isEmpty()) return
    if (!QuickNotePrefs.hasPostNotificationPermission(context)) return
    ensureChannels(context)

    val single = unnoted.singleOrNull()
    val title = "یادآوری یادداشت تراکنش‌های امروز"
    val body =
      if (single != null) {
        val amount = formatAmount(single.amountRial, CurrencyUnit.TOMAN, includeUnit = true)
        val bank = single.bankName?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
        "۱ تراکنش امروز به مبلغ $amount$bank هنوز یادداشت ندارد."
      } else {
        val countFa = toPersianDigits(unnoted.size.toString())
        "$countFa تراکنش امروز هنوز یادداشت ندارند. برای ثبت یادداشت بزنید."
      }

    val openIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        if (single != null) {
          putExtra(EXTRA_OPEN_TRANSACTION_ID, single.id)
        } else {
          putExtra(EXTRA_OPEN_TRANSACTION_ID, unnoted.first().id)
        }
      }
    val contentPendingIntent =
      PendingIntent.getActivity(
        context,
        NIGHTLY_REMINDER_NOTIFICATION_ID,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val builder =
      NotificationCompat.Builder(context, CHANNEL_NIGHTLY_REMINDER)
        .setSmallIcon(R.drawable.ic_launcher_monochrome)
        .setContentTitle(title)
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setAutoCancel(true)
        .setContentIntent(contentPendingIntent)

    if (single != null && single.id > 0L) {
      builder.addAction(
        buildInlineNoteAction(context, single.id, NIGHTLY_REMINDER_NOTIFICATION_ID)
      )
    }

    post(context, NIGHTLY_REMINDER_NOTIFICATION_ID, builder.build())
  }

  /** Only opens the app: the user should read the message before trusting its sender. */
  fun showUncertainMessages(context: Context, pending: List<UncertainMessageEntity>) {
    if (pending.isEmpty() || !QuickNotePrefs.hasPostNotificationPermission(context)) return
    ensureChannels(context)

    val single = pending.singleOrNull()
    val title =
      if (single != null) "آیا این پیام تراکنش بانکی است؟"
      else "${toPersianDigits(pending.size.toString())} پیام نیاز به تأیید شما دارد"
    val content =
      if (single != null && BankMessageDoubt.AMOUNT !in single.doubts) {
        val amount = formatAmount(single.amountRial, CurrencyUnit.TOMAN, includeUnit = true)
        "${isolateDirection(single.sender)} • $amount — برای بررسی لمس کنید"
      } else {
        "تا وقتی پاسخ ندهید ثبت نمی‌شود — برای بررسی لمس کنید"
      }

    val openIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(EXTRA_REVIEW_MESSAGES, true)
      }
    val contentPendingIntent =
      PendingIntent.getActivity(
        context,
        UNCERTAIN_MESSAGES_NOTIFICATION_ID,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    val notification =
      NotificationCompat.Builder(context, CHANNEL_UNCERTAIN_MESSAGES)
        .setSmallIcon(R.drawable.ic_launcher_monochrome)
        .setContentTitle(title)
        .setContentText(content)
        .setStyle(NotificationCompat.BigTextStyle().bigText(content))
        .setCategory(NotificationCompat.CATEGORY_REMINDER)
        .setAutoCancel(true)
        .setContentIntent(contentPendingIntent)
        .build()
    post(context, UNCERTAIN_MESSAGES_NOTIFICATION_ID, notification)
  }

  fun cancelUncertainMessages(context: Context) {
    NotificationManagerCompat.from(context).cancel(UNCERTAIN_MESSAGES_NOTIFICATION_ID)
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

  fun cancelTransactionNotification(context: Context, txId: Long) {
    if (txId <= 0L) return
    NotificationManagerCompat.from(context).cancel(notificationIdForTransaction(txId))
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
        notificationId,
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
