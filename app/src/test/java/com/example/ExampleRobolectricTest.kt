package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.asr.VoiceEngineState
import com.example.data.VoiceSettings
import com.example.ime.VoiceImePanel
import com.example.ui.SettingsScreen
import com.example.ui.SettingsUiState
import com.example.ui.theme.RuVoiceImeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun `app name and no internet permission in manifest`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Русский Голос", context.getString(R.string.app_name))

    val pkgInfo =
      context.packageManager.getPackageInfo(
        context.packageName,
        PackageManager.GET_PERMISSIONS,
      )
    val perms = pkgInfo.requestedPermissions?.toList().orEmpty()
    assertTrue(Manifest.permission.RECORD_AUDIO in perms)
    assertTrue(Manifest.permission.INTERNET !in perms)
  }

  @Test
  fun `ime panel renders transcript and triggers confirm and cancel`() {
    var cancelled = false
    var confirmed = false
    var toggled = false

    composeTestRule.setContent {
      RuVoiceImeTheme {
        VoiceImePanel(
          state =
            VoiceEngineState(
              isListening = true,
              confirmedText = "Привет,",
              draftText = "как дела",
              rmsLevel = 0.5f,
            ),
          hasMicPermission = true,
          hapticEnabled = false,
          onToggleListening = { toggled = true },
          onCancel = { cancelled = true },
          onConfirm = { confirmed = true },
          onOpenSettings = {},
        )
      }
    }

    composeTestRule.onNodeWithTag("ime_transcript_text").assertIsDisplayed()
    composeTestRule.onNodeWithTag("ime_mic_button").performClick()
    composeTestRule.onNodeWithTag("ime_confirm_button").performClick()
    composeTestRule.onNodeWithTag("ime_cancel_button").performClick()

    assertTrue(toggled)
    assertTrue(confirmed)
    assertTrue(cancelled)
  }

  @Test
  fun `settings screen shows permission and silence options`() {
    var selectedTimeout = -1

    composeTestRule.setContent {
      RuVoiceImeTheme {
        SettingsScreen(
          uiState =
            SettingsUiState(
              hasMicPermission = false,
              isImeEnabled = false,
              settings = VoiceSettings(),
            ),
          onRequestMicPermission = {},
          onOpenImeSettings = {},
          onAutoStartChanged = {},
          onHapticChanged = {},
          onAutoPunctuationChanged = {},
          onSilenceTimeoutChanged = { selectedTimeout = it },
        )
      }
    }

    composeTestRule.onNodeWithTag("grant_mic_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("enable_ime_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("silence_chip_5").performScrollTo().performClick()
    assertEquals(5, selectedTimeout)
  }
}
