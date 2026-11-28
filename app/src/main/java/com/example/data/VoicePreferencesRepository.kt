package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.voiceDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "ru_voice_ime_prefs")

data class VoiceSettings(
  val autoStartOnOpen: Boolean = true,
  val hapticFeedbackEnabled: Boolean = true,
  val autoStopSilenceSeconds: Int = 3,
  val autoPunctuationEnabled: Boolean = true,
)

class VoicePreferencesRepository(private val context: Context) {

  private object Keys {
    val AUTO_START = booleanPreferencesKey("auto_start_on_open")
    val HAPTIC = booleanPreferencesKey("haptic_feedback_enabled")
    val SILENCE_SECONDS = intPreferencesKey("auto_stop_silence_seconds")
    val AUTO_PUNCTUATION = booleanPreferencesKey("auto_punctuation_enabled")
  }

  val settingsFlow: Flow<VoiceSettings> =
    context.voiceDataStore.data.map { prefs ->
      VoiceSettings(
        autoStartOnOpen = prefs[Keys.AUTO_START] ?: true,
        hapticFeedbackEnabled = prefs[Keys.HAPTIC] ?: true,
        autoStopSilenceSeconds = prefs[Keys.SILENCE_SECONDS] ?: 3,
        autoPunctuationEnabled = prefs[Keys.AUTO_PUNCTUATION] ?: true,
      )
    }

  suspend fun getCurrentSettings(): VoiceSettings = settingsFlow.first()

  suspend fun setAutoStartOnOpen(enabled: Boolean) {
    context.voiceDataStore.edit { it[Keys.AUTO_START] = enabled }
  }

  suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
    context.voiceDataStore.edit { it[Keys.HAPTIC] = enabled }
  }

  suspend fun setAutoStopSilenceSeconds(seconds: Int) {
    context.voiceDataStore.edit { it[Keys.SILENCE_SECONDS] = seconds.coerceIn(0, 10) }
  }

  suspend fun setAutoPunctuationEnabled(enabled: Boolean) {
    context.voiceDataStore.edit { it[Keys.AUTO_PUNCTUATION] = enabled }
  }
}
