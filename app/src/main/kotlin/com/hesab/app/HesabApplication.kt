package com.hesab.app

import android.app.Application
import com.hesab.app.data.HesabRepository
import com.hesab.app.data.RoomHesabRepository
import com.hesab.app.data.local.HesabDatabase

class HesabApplication : Application() {
  val database: HesabDatabase by lazy { HesabDatabase.getInstance(this) }
  val repository: HesabRepository by lazy { RoomHesabRepository(database.hesabDao()) }
}
