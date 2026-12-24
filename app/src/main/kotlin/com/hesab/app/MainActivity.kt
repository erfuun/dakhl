package com.hesab.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.hesab.app.ui.theme.AppleTheme
import com.hesab.app.ui.theme.HesabTheme

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    installSplashScreen()
    super.onCreate(savedInstanceState)

    enableEdgeToEdge()
    setContent {
      HesabTheme {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = AppleTheme.colors.groupedBackground,
        ) {
          MainNavigation()
        }
      }
    }
  }
}
