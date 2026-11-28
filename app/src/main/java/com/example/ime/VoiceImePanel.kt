package com.example.ime

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.asr.VoiceEngineState

@Composable
fun VoiceImePanel(
  state: VoiceEngineState,
  hasMicPermission: Boolean,
  hapticEnabled: Boolean,
  onToggleListening: () -> Unit,
  onCancel: () -> Unit,
  onConfirm: () -> Unit,
  onOpenSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val view = LocalView.current

  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    color = MaterialTheme.colorScheme.surface,
    tonalElevation = 6.dp,
    shadowElevation = 12.dp,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .navigationBarsPadding()
          .height(280.dp)
          .padding(horizontal = 20.dp, vertical = 14.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Subtle top handle bar
      Box(
        modifier =
          Modifier.width(36.dp)
            .height(4.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
      )

      Spacer(modifier = Modifier.height(10.dp))

      if (!hasMicPermission) {
        MissingPermissionContent(
          onOpenSettings = onOpenSettings,
          onCancel = onCancel,
          modifier = Modifier.weight(1f),
        )
      } else {
        // 1. Live transcript area (scrollable)
        TranscriptDisplay(
          confirmedText = state.confirmedText,
          draftText = state.draftText,
          isListening = state.isListening,
          isLoadingModel = state.isLoadingModel,
          errorMessage = state.errorMessage,
          modifier = Modifier.fillMaxWidth().weight(1f),
        )

        Spacer(modifier = Modifier.height(8.dp))

        // 2. Live 7-bar audio equalizer
        VoiceEqualizerWave(
          bars = state.equalizerBars,
          isListening = state.isListening,
          modifier = Modifier.fillMaxWidth().height(34.dp),
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 3. Bottom action row: Cancel (X) — Pulsating Mic — OK (✓)
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          FilledTonalIconButton(
            onClick = onCancel,
            modifier = Modifier.size(52.dp).minimumInteractiveComponentSize().testTag("ime_cancel_button"),
            colors =
              IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
              ),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = stringResource(R.string.cd_cancel),
              modifier = Modifier.size(26.dp),
            )
          }

          PulsatingMicButton(
            isListening = state.isListening,
            rmsLevel = state.rmsLevel,
            onClick = {
              if (hapticEnabled && !state.isListening) {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
              }
              onToggleListening()
            },
          )

          FilledIconButton(
            onClick = {
              if (hapticEnabled) {
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
              }
              onConfirm()
            },
            modifier = Modifier.size(52.dp).minimumInteractiveComponentSize().testTag("ime_confirm_button"),
            colors =
              IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
              ),
          ) {
            Icon(
              imageVector = Icons.Rounded.Check,
              contentDescription = stringResource(R.string.cd_confirm),
              modifier = Modifier.size(26.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun TranscriptDisplay(
  confirmedText: String,
  draftText: String,
  isListening: Boolean,
  isLoadingModel: Boolean,
  errorMessage: String?,
  modifier: Modifier = Modifier,
) {
  val scrollState = rememberScrollState()
  val hasContent = confirmedText.isNotBlank() || draftText.isNotBlank()

  LaunchedEffect(confirmedText, draftText) {
    scrollState.animateScrollTo(scrollState.maxValue)
  }

  Box(
    modifier =
      modifier
        .clip(RoundedCornerShape(16.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
        .padding(horizontal = 14.dp, vertical = 10.dp)
        .verticalScroll(scrollState),
    contentAlignment = if (hasContent) Alignment.TopStart else Alignment.Center,
  ) {
    when {
      errorMessage != null -> {
        Text(
          text = stringResource(R.string.ime_model_error),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.error,
          textAlign = TextAlign.Center,
        )
      }
      hasContent -> {
        val annotated =
          buildAnnotatedString {
            if (confirmedText.isNotBlank()) {
              withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface)) {
                append(confirmedText)
              }
            }
            if (confirmedText.isNotBlank() && draftText.isNotBlank()) {
              append(" ")
            }
            if (draftText.isNotBlank()) {
              withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                append(draftText)
              }
            }
          }
        Text(
          text = annotated,
          style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 25.sp),
          modifier = Modifier.fillMaxWidth().testTag("ime_transcript_text"),
        )
      }
      isLoadingModel && !isListening -> {
        Text(
          text = stringResource(R.string.ime_loading_model),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
      }
      isListening -> {
        Text(
          text = stringResource(R.string.ime_listening_hint),
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
          textAlign = TextAlign.Center,
        )
      }
      else -> {
        Text(
          text = stringResource(R.string.ime_paused_hint),
          style = MaterialTheme.typography.bodyLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}

@Composable
private fun VoiceEqualizerWave(
  bars: List<Float>,
  isListening: Boolean,
  modifier: Modifier = Modifier,
) {
  val primaryColor = MaterialTheme.colorScheme.primary
  val secondaryColor = MaterialTheme.colorScheme.secondary
  val idleColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)

  val animatedBars =
    bars.mapIndexed { index, target ->
      val clamped = if (isListening) target.coerceIn(0.10f, 1.0f) else 0.10f
      animateFloatAsState(
        targetValue = clamped,
        animationSpec =
          spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
          ),
        label = "eq_bar_$index",
      ).value
    }

  Canvas(modifier = modifier) {
    val barCount = animatedBars.size
    val barWidth = 6.dp.toPx()
    val gap = 10.dp.toPx()
    val totalWidth = barCount * barWidth + (barCount - 1) * gap
    val startX = (size.width - totalWidth) / 2f
    val centerY = size.height / 2f
    val maxBarHeight = size.height * 0.92f
    val minBarHeight = 5.dp.toPx()

    val activeBrush = Brush.verticalGradient(colors = listOf(secondaryColor, primaryColor))

    animatedBars.forEachIndexed { idx, level ->
      val barHeight = (minBarHeight + (maxBarHeight - minBarHeight) * level).coerceAtMost(size.height)
      val x = startX + idx * (barWidth + gap)
      val y = centerY - barHeight / 2f
      val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

      if (isListening) {
        drawRoundRect(
          brush = activeBrush,
          topLeft = Offset(x, y),
          size = Size(barWidth, barHeight),
          cornerRadius = corner,
        )
      } else {
        drawRoundRect(
          color = idleColor,
          topLeft = Offset(x, y),
          size = Size(barWidth, barHeight),
          cornerRadius = corner,
        )
      }
    }
  }
}

@Composable
private fun PulsatingMicButton(
  isListening: Boolean,
  rmsLevel: Float,
  onClick: () -> Unit,
) {
  val infiniteTransition = rememberInfiniteTransition(label = "mic_pulse_transition")
  val ringProgress1 by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "ring_1",
    )
  val ringProgress2 by
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 1f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1500, delayMillis = 750, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "ring_2",
    )
  val breathScale by
    infiniteTransition.animateFloat(
      initialValue = 0.96f,
      targetValue = 1.04f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "mic_breath",
    )

  val smoothRms by
    animateFloatAsState(
      targetValue = if (isListening) rmsLevel.coerceIn(0f, 1f) else 0f,
      animationSpec =
        spring(
          dampingRatio = Spring.DampingRatioMediumBouncy,
          stiffness = Spring.StiffnessMediumLow,
        ),
      label = "mic_rms_spring",
    )

  val buttonScale = if (isListening) 1f + smoothRms * 0.16f else 1f
  val iconScale = if (isListening) breathScale + smoothRms * 0.08f else 1f

  val primaryColor = MaterialTheme.colorScheme.primary
  val secondaryColor = MaterialTheme.colorScheme.secondary
  val pausedContainer = MaterialTheme.colorScheme.surfaceVariant
  val pausedContent = MaterialTheme.colorScheme.onSurfaceVariant

  Box(
    modifier = Modifier.size(104.dp),
    contentAlignment = Alignment.Center,
  ) {
    // Expanding concentric wave rings driven by voice amplitude
    Canvas(modifier = Modifier.fillMaxSize()) {
      if (isListening) {
        val baseRadius = 35.dp.toPx()
        val maxExpand = 18.dp.toPx() + smoothRms * 12.dp.toPx()

        val r1 = baseRadius + ringProgress1 * maxExpand
        val a1 = ((1f - ringProgress1) * (0.28f + smoothRms * 0.45f)).coerceIn(0f, 0.75f)
        drawCircle(
          color = primaryColor.copy(alpha = a1),
          radius = r1,
          style = Stroke(width = 2.5.dp.toPx()),
        )

        val r2 = baseRadius + ringProgress2 * maxExpand
        val a2 = ((1f - ringProgress2) * (0.22f + smoothRms * 0.40f)).coerceIn(0f, 0.70f)
        drawCircle(
          color = secondaryColor.copy(alpha = a2),
          radius = r2,
          style = Stroke(width = 2.dp.toPx()),
        )

        // Immediate RMS glow halo
        drawCircle(
          color = primaryColor.copy(alpha = 0.12f + smoothRms * 0.22f),
          radius = baseRadius + smoothRms * 11.dp.toPx(),
        )
      }
    }

    val interactionSource = remember { MutableInteractionSource() }
    Box(
      modifier =
        Modifier.size(72.dp)
          .graphicsLayer {
            scaleX = buttonScale
            scaleY = buttonScale
          }
          .clip(CircleShape)
          .background(
            if (isListening) {
              Brush.linearGradient(colors = listOf(primaryColor, secondaryColor))
            } else {
              Brush.linearGradient(colors = listOf(pausedContainer, pausedContainer))
            }
          )
          .clickable(
            interactionSource = interactionSource,
            indication = ripple(bounded = true, color = Color.White),
            onClick = onClick,
          )
          .testTag("ime_mic_button"),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = if (isListening) Icons.Rounded.Mic else Icons.Rounded.MicOff,
        contentDescription =
          if (isListening) stringResource(R.string.cd_mic_pause) else stringResource(R.string.cd_mic_start),
        tint = if (isListening) MaterialTheme.colorScheme.onPrimary else pausedContent,
        modifier =
          Modifier.size(32.dp).graphicsLayer {
            scaleX = iconScale
            scaleY = iconScale
          },
      )
    }
  }
}

@Composable
private fun MissingPermissionContent(
  onOpenSettings: () -> Unit,
  onCancel: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp),
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = stringResource(R.string.ime_permission_required_title),
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurface,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = stringResource(R.string.ime_permission_required_subtitle),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(16.dp))
    Row(
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FilledTonalIconButton(
        onClick = onCancel,
        modifier = Modifier.size(48.dp).testTag("ime_permission_cancel_button"),
      ) {
        Icon(
          imageVector = Icons.Rounded.Close,
          contentDescription = stringResource(R.string.cd_cancel),
        )
      }
      Button(
        onClick = onOpenSettings,
        modifier = Modifier.height(48.dp).testTag("ime_open_settings_button"),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
      ) {
        Icon(
          imageVector = Icons.Rounded.Settings,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = stringResource(R.string.ime_open_settings), fontWeight = FontWeight.SemiBold)
      }
    }
  }
}
