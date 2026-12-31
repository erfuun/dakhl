package com.hesab.app.quicknote

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

object QuickNotePrefs {
  private const val PREFS_NAME = "hesab_quick_note_prefs"
  private const val KEY_NOTIFICATION_ENABLED = "notification_enabled"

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

  fun hasPostNotificationPermission(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
}
