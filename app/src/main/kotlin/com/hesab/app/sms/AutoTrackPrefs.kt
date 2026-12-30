package com.hesab.app.sms

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object AutoTrackPrefs {
  private const val PREFS_NAME = "hesab_auto_track"
  private const val KEY_SMS_ENABLED = "sms_auto_track_enabled"
  private const val KEY_NOTIFICATION_ENABLED = "notification_auto_track_enabled"

  fun isEnabled(context: Context): Boolean =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_SMS_ENABLED, true)

  fun setEnabled(context: Context, enabled: Boolean) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_SMS_ENABLED, enabled)
      .apply()
  }

  fun isNotificationEnabled(context: Context): Boolean =
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getBoolean(KEY_NOTIFICATION_ENABLED, true)

  fun setNotificationEnabled(context: Context, enabled: Boolean) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_NOTIFICATION_ENABLED, enabled)
      .apply()
  }

  fun hasReceiveSmsPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECEIVE_SMS) ==
      PackageManager.PERMISSION_GRANTED

  fun hasSmsPermissions(context: Context): Boolean {
    val receive = hasReceiveSmsPermission(context)
    val read =
      ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_SMS) ==
        PackageManager.PERMISSION_GRANTED
    return receive && read
  }

  fun hasNotificationAccess(context: Context): Boolean =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

  fun isAnyAutoTrackActive(context: Context): Boolean =
    (hasReceiveSmsPermission(context) && isEnabled(context)) ||
      (hasNotificationAccess(context) && isNotificationEnabled(context))

  fun openNotificationListenerSettings(context: Context) {
    val intent =
      Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    context.startActivity(intent)
  }
}
