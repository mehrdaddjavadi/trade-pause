package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.core.designsystem.TradePausePalette
import com.example.core.designsystem.TradePauseTheme
import com.example.core.designsystem.TradePauseThemeMode
import com.example.core.di.TradePauseApplication
import com.example.core.navigation.TradePauseAppRoot
import com.example.ui.components.TradePauseBrandLogo

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val container = (application as TradePauseApplication).container

    setContent {
      val prefs by container.repository.preferencesFlow.collectAsState(initial = null)
      val currentPrefs = prefs
      TradePauseTheme(themeMode = currentPrefs?.themeMode ?: TradePauseThemeMode.DARK) {
        if (currentPrefs == null) {
          Box(
            modifier = Modifier.fillMaxSize().background(TradePausePalette.DeepNavy),
            contentAlignment = Alignment.Center,
          ) {
            TradePauseBrandLogo(size = 84.dp)
          }
        } else {
          TradePauseAppRoot(
            container = container,
            onboardingCompleted = currentPrefs.onboardingCompleted,
          )
        }
      }
    }
  }
}
