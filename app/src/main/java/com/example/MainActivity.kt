package com.example

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.SettingsScreen
import com.example.ui.SettingsViewModel
import com.example.ui.theme.RuVoiceImeTheme

class MainActivity : ComponentActivity() {

  private val viewModel: SettingsViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    setContent {
      val uiState by viewModel.uiState.collectAsStateWithLifecycle()
      val lifecycleOwner = LocalLifecycleOwner.current

      val micPermissionLauncher =
        rememberLauncherForActivityResult(
          contract = ActivityResultContracts.RequestPermission(),
          onResult = { viewModel.refreshSystemStatus() },
        )

      DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
          if (event == Lifecycle.Event.ON_RESUME) {
            viewModel.refreshSystemStatus()
          }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
      }

      RuVoiceImeTheme {
        SettingsScreen(
          uiState = uiState,
          onRequestMicPermission = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
          onOpenImeSettings = {
            startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
          },
          onAutoStartChanged = viewModel::setAutoStartOnOpen,
          onHapticChanged = viewModel::setHapticFeedbackEnabled,
          onAutoPunctuationChanged = viewModel::setAutoPunctuationEnabled,
          onSilenceTimeoutChanged = viewModel::setAutoStopSilenceSeconds,
        )
      }
    }
  }
}
