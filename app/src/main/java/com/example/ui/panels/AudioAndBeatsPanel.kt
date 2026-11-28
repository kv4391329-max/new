package com.example.ui.panels

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalStrings
import com.example.model.*
import com.example.ui.theme.*

@Composable
fun AudioAndBeatsPanel(
    clip: TimelineClip,
    isAnalyzingBeats: Boolean,
    detectedBpm: Int?,
    onUpdateAudio: (AudioConfig) -> Unit,
    onRunBeatDetection: () -> Unit
) {
    val s = LocalStrings.current
    val aud = clip.audioConfig

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Beat Detection Header Card
        Surface(
            color = StudioPanelElevated,
            shape = MaterialTheme.shapes.medium
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(s.detectBeats, style = MaterialTheme.typography.titleSmall, color = StudioAmber)
                    if (detectedBpm != null) {
                        Text("$detectedBpm ${s.bpmDetected}", style = MaterialTheme.typography.labelMedium, color = StudioEmerald)
                    }
                }
                Button(
                    onClick = onRunBeatDetection,
                    enabled = !isAnalyzingBeats,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioAmber, contentColor = StudioObsidian)
                ) {
                    if (isAnalyzingBeats) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = StudioObsidian)
                        Spacer(Modifier.width(6.dp))
                        Text(s.analyzingBeats, style = MaterialTheme.typography.labelSmall)
                    } else {
                        Icon(Icons.Default.GraphicEq, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("BPM", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // Volume & Fades
        Text("${s.volume}: ${(aud.volume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
        Slider(value = aud.volume, onValueChange = { onUpdateAudio(aud.copy(volume = it)) }, valueRange = 0f..2f)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("${s.fadeIn}: ${aud.fadeInUs / 1000L}ms", style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = (aud.fadeInUs / 1_000_000f).coerceIn(0f, 5f),
                    onValueChange = { onUpdateAudio(aud.copy(fadeInUs = (it * 1_000_000f).toLong())) },
                    valueRange = 0f..5f
                )
            }
            Column(Modifier.weight(1f)) {
                Text("${s.fadeOut}: ${aud.fadeOutUs / 1000L}ms", style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = (aud.fadeOutUs / 1_000_000f).coerceIn(0f, 5f),
                    onValueChange = { onUpdateAudio(aud.copy(fadeOutUs = (it * 1_000_000f).toLong())) },
                    valueRange = 0f..5f
                )
            }
        }

        Text("${s.panBalance}: ${String.format("%.2f", aud.pan)}", style = MaterialTheme.typography.labelSmall)
        Slider(value = aud.pan, onValueChange = { onUpdateAudio(aud.copy(pan = it)) }, valueRange = -1f..1f)

        Text("${s.noiseReduction}: ${(aud.noiseReduction * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
        Slider(value = aud.noiseReduction, onValueChange = { onUpdateAudio(aud.copy(noiseReduction = it)) }, valueRange = 0f..1f)

        Text("${s.voiceEnhance}: ${(aud.voiceEnhance * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
        Slider(value = aud.voiceEnhance, onValueChange = { onUpdateAudio(aud.copy(voiceEnhance = it)) }, valueRange = 0f..1f)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(s.audioDucking, style = MaterialTheme.typography.bodySmall)
            Switch(checked = aud.audioDucking, onCheckedChange = { onUpdateAudio(aud.copy(audioDucking = it)) })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(s.normalizeLoudness, style = MaterialTheme.typography.bodySmall)
            Switch(checked = aud.normalizeLoudness, onCheckedChange = { onUpdateAudio(aud.copy(normalizeLoudness = it)) })
        }

        // 5-Band Equalizer
        Text(s.equalizer, style = MaterialTheme.typography.titleSmall, color = StudioCyan)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            aud.eqBands.forEachIndexed { idx, band ->
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${band.gainDb.toInt()}dB", style = MaterialTheme.typography.labelSmall, color = StudioAmber)
                    Slider(
                        value = band.gainDb,
                        onValueChange = { db ->
                            val updated = aud.eqBands.mapIndexed { i, b -> if (i == idx) b.copy(gainDb = db) else b }
                            onUpdateAudio(aud.copy(eqBands = updated))
                        },
                        valueRange = -12f..12f
                    )
                    Text(
                        if (band.freqHz >= 1000) "${band.freqHz / 1000}k" else "${band.freqHz}",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextMuted
                    )
                }
            }
        }
    }
}
