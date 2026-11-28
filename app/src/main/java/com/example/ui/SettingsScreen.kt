package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicNone
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning

@Composable
fun SettingsScreen(
  uiState: SettingsUiState,
  onRequestMicPermission: () -> Unit,
  onOpenImeSettings: () -> Unit,
  onAutoStartChanged: (Boolean) -> Unit,
  onHapticChanged: (Boolean) -> Unit,
  onAutoPunctuationChanged: (Boolean) -> Unit,
  onSilenceTimeoutChanged: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  var testInputText by remember { mutableStateOf("") }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    contentWindowInsets = WindowInsets.safeDrawing,
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPadding ->
    Box(
      modifier = Modifier.fillMaxSize().padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier.widthIn(max = 600.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Header banner
        HeaderCard()

        // Status 1: Microphone Permission
        StatusActionCard(
          icon = Icons.Rounded.Mic,
          title = stringResource(R.string.status_mic_title),
          statusText =
            if (uiState.hasMicPermission) {
              stringResource(R.string.status_mic_granted)
            } else {
              stringResource(R.string.status_mic_denied)
            },
          isReady = uiState.hasMicPermission,
          actionLabel = if (uiState.hasMicPermission) null else stringResource(R.string.action_grant_mic),
          actionTestTag = "grant_mic_button",
          onAction = onRequestMicPermission,
        )

        // Status 2: Enable IME in Android Settings
        StatusActionCard(
          icon = Icons.Rounded.Keyboard,
          title = stringResource(R.string.status_ime_title),
          statusText =
            if (uiState.isImeEnabled) {
              stringResource(R.string.status_ime_enabled)
            } else {
              stringResource(R.string.status_ime_disabled)
            },
          isReady = uiState.isImeEnabled,
          actionLabel = stringResource(R.string.action_enable_ime),
          actionTestTag = "enable_ime_button",
          isPrimaryButton = !uiState.isImeEnabled,
          onAction = onOpenImeSettings,
        )

        // 2-step Samsung Keyboard Voice Input setup guide
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
              text = stringResource(R.string.guide_title),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = stringResource(R.string.guide_step_1),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = stringResource(R.string.guide_step_2),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(2.dp))
            OutlinedButton(
              onClick = onOpenImeSettings,
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_voice_guide_button"),
              shape = RoundedCornerShape(14.dp),
            ) {
              Text(text = stringResource(R.string.action_open_voice_hint))
            }
          }
        }

        // Settings switches & silence timeout
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
          Column(modifier = Modifier.padding(vertical = 8.dp)) {
            Text(
              text = stringResource(R.string.section_preferences),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            )

            PreferenceSwitchRow(
              icon = Icons.Rounded.MicNone,
              title = stringResource(R.string.pref_auto_start_title),
              subtitle = stringResource(R.string.pref_auto_start_desc),
              checked = uiState.settings.autoStartOnOpen,
              testTag = "switch_auto_start",
              onCheckedChange = onAutoStartChanged,
            )

            HorizontalDivider(
              modifier = Modifier.padding(horizontal = 18.dp),
              color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
            )

            PreferenceSwitchRow(
              icon = Icons.Rounded.Vibration,
              title = stringResource(R.string.pref_haptic_title),
              subtitle = stringResource(R.string.pref_haptic_desc),
              checked = uiState.settings.hapticFeedbackEnabled,
              testTag = "switch_haptic",
              onCheckedChange = onHapticChanged,
            )

            HorizontalDivider(
              modifier = Modifier.padding(horizontal = 18.dp),
              color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
            )

            PreferenceSwitchRow(
              icon = Icons.Rounded.AutoFixHigh,
              title = stringResource(R.string.pref_auto_punctuation_title),
              subtitle = stringResource(R.string.pref_auto_punctuation_desc),
              checked = uiState.settings.autoPunctuationEnabled,
              testTag = "switch_auto_punctuation",
              onCheckedChange = onAutoPunctuationChanged,
            )

            HorizontalDivider(
              modifier = Modifier.padding(horizontal = 18.dp),
              color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
            )

            SilenceTimeoutRow(
              selectedSeconds = uiState.settings.autoStopSilenceSeconds,
              onSelectSeconds = onSilenceTimeoutChanged,
            )
          }
        }

        // Quick Test Field
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        ) {
          Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = stringResource(R.string.test_field_title),
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            OutlinedTextField(
              value = testInputText,
              onValueChange = { testInputText = it },
              placeholder = { Text(stringResource(R.string.test_field_placeholder)) },
              modifier = Modifier.fillMaxWidth().testTag("test_voice_input_field"),
              shape = RoundedCornerShape(14.dp),
              minLines = 2,
              maxLines = 4,
            )
          }
        }

        // Privacy Footer
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.Security,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
          )
          Text(
            text = stringResource(R.string.privacy_footer),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun HeaderCard() {
  val gradient =
    Brush.linearGradient(
      colors =
        listOf(
          MaterialTheme.colorScheme.primaryContainer,
          MaterialTheme.colorScheme.secondaryContainer,
        )
    )
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(24.dp))
        .background(gradient)
        .padding(20.dp)
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Box(
        modifier =
          Modifier.size(52.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Rounded.GraphicEq,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.size(28.dp),
        )
      }
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        Text(
          text = stringResource(R.string.settings_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
        )
      }
    }
  }
}

@Composable
private fun StatusActionCard(
  icon: ImageVector,
  title: String,
  statusText: String,
  isReady: Boolean,
  actionLabel: String?,
  actionTestTag: String,
  isPrimaryButton: Boolean = true,
  onAction: () -> Unit,
) {
  val statusColor: Color = if (isReady) StatusSuccess else StatusWarning

  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(20.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.padding(18.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          modifier = Modifier.weight(1f),
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
          )
          Column {
            Text(
              text = title,
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = statusText,
              style = MaterialTheme.typography.bodyMedium,
              color = statusColor,
              fontWeight = FontWeight.Medium,
            )
          }
        }
        Icon(
          imageVector = if (isReady) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
          contentDescription = statusText,
          tint = statusColor,
          modifier = Modifier.size(24.dp),
        )
      }

      if (actionLabel != null) {
        if (isPrimaryButton) {
          Button(
            onClick = onAction,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag(actionTestTag),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
          ) {
            Text(text = actionLabel, fontWeight = FontWeight.SemiBold)
          }
        } else {
          OutlinedButton(
            onClick = onAction,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag(actionTestTag),
            shape = RoundedCornerShape(14.dp),
          ) {
            Text(text = actionLabel)
          }
        }
      }
    }
  }
}

@Composable
private fun PreferenceSwitchRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  checked: Boolean,
  testTag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(22.dp),
    )
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.minimumInteractiveComponentSize().testTag(testTag),
    )
  }
}

@Composable
private fun SilenceTimeoutRow(
  selectedSeconds: Int,
  onSelectSeconds: (Int) -> Unit,
) {
  val options =
    listOf(
      0 to stringResource(R.string.silence_off),
      2 to stringResource(R.string.silence_2s),
      3 to stringResource(R.string.silence_3s),
      5 to stringResource(R.string.silence_5s),
    )

  Column(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Icon(
        imageVector = Icons.Rounded.Timer,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(22.dp),
      )
      Column {
        Text(
          text = stringResource(R.string.pref_silence_timeout_title),
          style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = stringResource(R.string.pref_silence_timeout_desc),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      options.forEach { (seconds, label) ->
        val selected = selectedSeconds == seconds
        FilterChip(
          selected = selected,
          onClick = { onSelectSeconds(seconds) },
          label = { Text(text = label) },
          modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("silence_chip_$seconds"),
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
              selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
        )
      }
    }
  }
}
