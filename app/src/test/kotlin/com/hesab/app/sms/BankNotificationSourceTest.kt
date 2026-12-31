package com.hesab.app.sms

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BankNotificationSourceTest {
  private val smsApp = "com.example.sms"

  @Test
  fun acceptsSmsAppsAndBankApps() {
    assertTrue(canShowBankMessages(smsApp, smsApp))
    assertTrue(canShowBankMessages("com.google.android.apps.messaging", null))
    assertTrue(canShowBankMessages("com.example.mobilebank", smsApp))
  }

  @Test
  fun ignoresAppsThatOnlyMentionPurchases() {
    for (app in
      listOf(
        "com.google.android.gm",
        "org.telegram.messenger",
        "com.whatsapp",
        "com.google.android.youtube",
        "com.example.shop",
      )) {
      assertFalse(app, canShowBankMessages(app, smsApp))
    }
  }
}
