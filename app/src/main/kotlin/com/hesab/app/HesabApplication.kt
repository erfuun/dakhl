package com.hesab.app

import android.app.Application
import com.hesab.app.data.HesabRepository
import com.hesab.app.data.RoomHesabRepository
import com.hesab.app.data.local.HesabDatabase
import com.hesab.app.quicknote.NightlyReminderScheduler

class HesabApplication : Application() {
  val database: HesabDatabase by lazy { HesabDatabase.getInstance(this) }
  val repository: HesabRepository by lazy { RoomHesabRepository(database.hesabDao()) }

  override fun onCreate() {
    super.onCreate()
    NightlyReminderScheduler.syncSchedule(this)
  }
}
