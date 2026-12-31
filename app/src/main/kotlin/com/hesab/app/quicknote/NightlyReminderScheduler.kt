package com.hesab.app.quicknote

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

object NightlyReminderScheduler {
  const val ACTION_NIGHTLY_REMINDER = "com.hesab.app.action.NIGHTLY_UNNOTED_REMINDER"
  private const val REQUEST_CODE = 49001

  /** Runs on every process start, so it must not push back a reminder that is due but undelivered. */
  fun syncSchedule(context: Context) {
    val appContext = context.applicationContext
    if (QuickNotePrefs.isNightlyReminderEnabled(appContext)) {
      schedule(
        appContext,
        resolveTriggerMillis(
          nowMillis = System.currentTimeMillis(),
          scheduledMillis = QuickNotePrefs.getNightlyReminderTrigger(appContext),
        ),
      )
    } else {
      cancel(appContext)
    }
  }

  /**
   * Called when the alarm is delivered. Schedules the next day and returns whether to remind now.
   * Returns false for a repeat delivery, which happens when [syncSchedule] re-armed the overdue
   * alarm while the process was starting to receive it.
   */
  fun claimDueReminder(context: Context): Boolean {
    val appContext = context.applicationContext
    val now = System.currentTimeMillis()
    val scheduled = QuickNotePrefs.getNightlyReminderTrigger(appContext)
    if (scheduled != null && scheduled > now) return false
    schedule(appContext, nextReminderTriggerMillis(now))
    return true
  }

  private fun schedule(appContext: Context, triggerAt: Long) {
    val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
    QuickNotePrefs.setNightlyReminderTrigger(appContext, triggerAt)
    alarmManager.setAndAllowWhileIdle(
      AlarmManager.RTC_WAKEUP,
      triggerAt,
      buildPendingIntent(appContext),
    )
  }

  fun cancel(context: Context) {
    val appContext = context.applicationContext
    QuickNotePrefs.setNightlyReminderTrigger(appContext, null)
    val alarmManager = appContext.getSystemService(AlarmManager::class.java) ?: return
    alarmManager.cancel(buildPendingIntent(appContext))
  }

  /** Keeps [scheduledMillis] if it came due earlier today, otherwise picks the next reminder time. */
  fun resolveTriggerMillis(
    nowMillis: Long,
    scheduledMillis: Long?,
    zoneId: ZoneId = ZoneId.systemDefault(),
  ): Long {
    if (scheduledMillis != null && scheduledMillis <= nowMillis) {
      val scheduledDay = Instant.ofEpochMilli(scheduledMillis).atZone(zoneId).toLocalDate()
      val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
      if (scheduledDay == today) return scheduledMillis
    }
    return nextReminderTriggerMillis(nowMillis, zoneId)
  }

  fun nextReminderTriggerMillis(
    nowMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault(),
    hour: Int = QuickNotePrefs.NIGHTLY_REMINDER_HOUR,
    minute: Int = QuickNotePrefs.NIGHTLY_REMINDER_MINUTE,
  ): Long {
    val now = Instant.ofEpochMilli(nowMillis).atZone(zoneId)
    var candidate =
      ZonedDateTime.of(
        now.year,
        now.monthValue,
        now.dayOfMonth,
        hour,
        minute,
        0,
        0,
        zoneId,
      )
    if (!candidate.isAfter(now)) {
      candidate = candidate.plusDays(1)
    }
    return candidate.toInstant().toEpochMilli()
  }

  private fun buildPendingIntent(context: Context): PendingIntent {
    val intent =
      Intent(context, NightlyReminderReceiver::class.java).apply {
        action = ACTION_NIGHTLY_REMINDER
      }
    return PendingIntent.getBroadcast(
      context,
      REQUEST_CODE,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }
}
