package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.example.ui.screens.MainBrowserScreen
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.BrowserViewModel

class MainActivity : ComponentActivity() {
  private val viewModel: BrowserViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      MyApplicationTheme(darkTheme = true) { // Force classy dark theme for iOS glassmorphism feel
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = Color(0xFF0F1221) // iOS 26 deep slate backdrop fallback
        ) {
          MainBrowserScreen(viewModel = viewModel)
        }
      }
    }
  }
}
