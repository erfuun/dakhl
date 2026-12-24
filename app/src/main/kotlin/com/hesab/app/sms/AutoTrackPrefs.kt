package com.hesab.app.sms

import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

object AutoTrackPrefs {
  private const val PREFS_NAME = "hesab_auto_track"
  private const val KEY_ENABLED = "sms_auto_track_enabled"

  fun isEnabled(context: Context): Boolean =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

  fun setEnabled(context: Context, enabled: Boolean) {
    context
      .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putBoolean(KEY_ENABLED, enabled)
      .apply()
  }

  fun hasSmsPermissions(context: Context): Boolean {
    val receive =
      ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECEIVE_SMS) ==
        PackageManager.PERMISSION_GRANTED
    val read =
      ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_SMS) ==
        PackageManager.PERMISSION_GRANTED
    return receive && read
  }
}
