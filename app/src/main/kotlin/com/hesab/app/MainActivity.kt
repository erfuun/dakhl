package com.hesab.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.hesab.app.quicknote.QuickNoteNotifier
import com.hesab.app.ui.theme.AppleTheme
import com.hesab.app.ui.theme.HesabTheme

class MainActivity : ComponentActivity() {
  private var pendingOpenTransactionId by mutableStateOf<Long?>(null)
  private var isReviewRequested by mutableStateOf(false)

  override fun onCreate(savedInstanceState: Bundle?) {
    installSplashScreen()
    super.onCreate(savedInstanceState)
    readRequests(intent)

    enableEdgeToEdge()
    setContent {
      HesabTheme {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = AppleTheme.colors.groupedBackground,
        ) {
          MainNavigation(
            pendingOpenTransactionId = pendingOpenTransactionId,
            onConsumePendingTransactionId = { pendingOpenTransactionId = null },
            isReviewRequested = isReviewRequested,
            onConsumeReviewRequest = { isReviewRequested = false },
          )
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    readRequests(intent)
  }

  private fun readRequests(intent: Intent?) {
    val txId = intent?.getLongExtra(QuickNoteNotifier.EXTRA_OPEN_TRANSACTION_ID, -1L) ?: -1L
    if (txId > 0L) {
      pendingOpenTransactionId = txId
      intent?.removeExtra(QuickNoteNotifier.EXTRA_OPEN_TRANSACTION_ID)
    }
    if (intent?.getBooleanExtra(QuickNoteNotifier.EXTRA_REVIEW_MESSAGES, false) == true) {
      isReviewRequested = true
      intent.removeExtra(QuickNoteNotifier.EXTRA_REVIEW_MESSAGES)
    }
  }
}
