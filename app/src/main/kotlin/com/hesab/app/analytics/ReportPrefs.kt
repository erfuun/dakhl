package com.hesab.app.analytics

import android.content.Context

object ReportPrefs {
  private const val PREFS_NAME = "hesab_reports"
  private const val KEY_MONTH_START_DAY = "month_start_day"

  private fun prefs(context: Context) =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun getMonthStartDay(context: Context): Int =
    prefs(context).getInt(KEY_MONTH_START_DAY, 1).coerceIn(1, 29)

  fun setMonthStartDay(context: Context, day: Int) {
    prefs(context).edit().putInt(KEY_MONTH_START_DAY, day.coerceIn(1, 29)).apply()
  }
}
