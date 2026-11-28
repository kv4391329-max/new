package com.example.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.VoicePreferencesRepository
import com.example.data.VoiceSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
  val hasMicPermission: Boolean = false,
  val isImeEnabled: Boolean = false,
  val settings: VoiceSettings = VoiceSettings(),
)

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

  private val repository = VoicePreferencesRepository(application)

  private val hasMicPermissionFlow = MutableStateFlow(checkMicPermission())
  private val isImeEnabledFlow = MutableStateFlow(checkImeEnabled())

  val uiState: StateFlow<SettingsUiState> =
    combine(
        hasMicPermissionFlow,
        isImeEnabledFlow,
        repository.settingsFlow,
      ) { hasMic, imeEnabled, settings ->
        SettingsUiState(
          hasMicPermission = hasMic,
          isImeEnabled = imeEnabled,
          settings = settings,
        )
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue =
          SettingsUiState(
            hasMicPermission = hasMicPermissionFlow.value,
            isImeEnabled = isImeEnabledFlow.value,
          ),
      )

  fun refreshSystemStatus() {
    hasMicPermissionFlow.value = checkMicPermission()
    isImeEnabledFlow.value = checkImeEnabled()
  }

  fun setAutoStartOnOpen(enabled: Boolean) {
    viewModelScope.launch { repository.setAutoStartOnOpen(enabled) }
  }

  fun setHapticFeedbackEnabled(enabled: Boolean) {
    viewModelScope.launch { repository.setHapticFeedbackEnabled(enabled) }
  }

  fun setAutoStopSilenceSeconds(seconds: Int) {
    viewModelScope.launch { repository.setAutoStopSilenceSeconds(seconds) }
  }

  fun setAutoPunctuationEnabled(enabled: Boolean) {
    viewModelScope.launch { repository.setAutoPunctuationEnabled(enabled) }
  }

  private fun checkMicPermission(): Boolean =
    ContextCompat.checkSelfPermission(getApplication(), Manifest.permission.RECORD_AUDIO) ==
      PackageManager.PERMISSION_GRANTED

  private fun checkImeEnabled(): Boolean {
    val app = getApplication<Application>()
    val imm = app.getSystemService(InputMethodManager::class.java) ?: return false
    val packageName = app.packageName
    return imm.enabledInputMethodList.any { it.packageName == packageName }
  }
}
