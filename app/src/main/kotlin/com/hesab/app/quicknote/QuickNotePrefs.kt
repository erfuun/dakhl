package com.hesab.app.quicknote

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

object QuickNotePrefs {
  private const val PREFS_NAME = "hesab_quick_note_prefs"
  private const val KEY_NOTIFICATION_ENABLED = "notification_enabled"
  private const val KEY_NIGHTLY_REMINDER_ENABLED = "nightly_reminder_enabled"
  private const val KEY_NIGHTLY_REMINDER_TRIGGER = "nightly_reminder_trigger_millis"
  private const val KEY_OVERLAY_ENABLED = "overlay_enabled"

  const val NIGHTLY_REMINDER_HOUR = 21
  const val NIGHTLY_REMINDER_MINUTE = 0

  fun isNotificationEnabled(context: Context): Boolean =
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_NOTIFICATION_ENABLED, false)

  fun setNotificationEnabled(context: Context, enabled: Boolean) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_NOTIFICATION_ENABLED, enabled)
      .apply()
  }

  fun isNightlyReminderEnabled(context: Context): Boolean =
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_NIGHTLY_REMINDER_ENABLED, false)

  fun setNightlyReminderEnabled(context: Context, enabled: Boolean) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_NIGHTLY_REMINDER_ENABLED, enabled)
      .apply()
    NightlyReminderScheduler.syncSchedule(context)
  }

  /** When the scheduled nightly reminder is due, or null if none is scheduled. */
  fun getNightlyReminderTrigger(context: Context): Long? =
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getLong(KEY_NIGHTLY_REMINDER_TRIGGER, -1L)
      .takeIf { it > 0L }

  fun setNightlyReminderTrigger(context: Context, triggerMillis: Long?) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putLong(KEY_NIGHTLY_REMINDER_TRIGGER, triggerMillis ?: -1L)
      .apply()
  }

  fun isOverlayEnabled(context: Context): Boolean =
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_OVERLAY_ENABLED, false)

  fun setOverlayEnabled(context: Context, enabled: Boolean) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_OVERLAY_ENABLED, enabled)
      .apply()
  }

  fun hasOverlayPermission(context: Context): Boolean = Settings.canDrawOverlays(context)

  fun hasPostNotificationPermission(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }

  fun openOverlaySettings(context: Context) {
    val intent =
      Intent(
          Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
          Uri.parse("package:${context.packageName}"),
        )
        .apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    context.startActivity(intent)
  }
}
