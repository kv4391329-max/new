package com.example.ui.panels

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalStrings
import com.example.model.*
import com.example.ui.theme.*

@Composable
fun TransformAndOverlayPanel(
    clip: TimelineClip,
    isCropEditingOnPreview: Boolean,
    onUpdateClip: (TimelineClip) -> Unit,
    onToggleCropOnPreview: () -> Unit
) {
    val s = LocalStrings.current
    val t = clip.transform
    val ck = clip.chromaKey

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Fit / Fill / Flip / Preview Crop
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                FilterChip(selected = t.fitMode == FitMode.FIT, onClick = { onUpdateClip(clip.copy(transform = t.copy(fitMode = FitMode.FIT))) }, label = { Text(s.fitCanvas, style = MaterialTheme.typography.labelSmall) })
            }
            item {
                FilterChip(selected = t.fitMode == FitMode.FILL, onClick = { onUpdateClip(clip.copy(transform = t.copy(fitMode = FitMode.FILL))) }, label = { Text(s.fillCanvas, style = MaterialTheme.typography.labelSmall) })
            }
            item {
                FilterChip(
                    selected = t.flipHorizontal,
                    onClick = { onUpdateClip(clip.copy(transform = t.copy(flipHorizontal = !t.flipHorizontal))) },
                    leadingIcon = { Icon(Icons.Default.Flip, null, modifier = Modifier.size(14.dp)) },
                    label = { Text(s.flipH, style = MaterialTheme.typography.labelSmall) }
                )
            }
            item {
                FilterChip(
                    selected = t.flipVertical,
                    onClick = { onUpdateClip(clip.copy(transform = t.copy(flipVertical = !t.flipVertical))) },
                    label = { Text(s.flipV, style = MaterialTheme.typography.labelSmall) }
                )
            }
            item {
                FilterChip(
                    selected = isCropEditingOnPreview,
                    onClick = onToggleCropOnPreview,
                    leadingIcon = { Icon(Icons.Default.Crop, null, modifier = Modifier.size(14.dp)) },
                    label = { Text(s.crop, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Pos X: ${String.format("%.2f", t.posX)}", style = MaterialTheme.typography.labelSmall)
                Slider(value = t.posX, onValueChange = { onUpdateClip(clip.copy(transform = t.copy(posX = it))) }, valueRange = -1.5f..1.5f)
            }
            Column(Modifier.weight(1f)) {
                Text("Pos Y: ${String.format("%.2f", t.posY)}", style = MaterialTheme.typography.labelSmall)
                Slider(value = t.posY, onValueChange = { onUpdateClip(clip.copy(transform = t.copy(posY = it))) }, valueRange = -1.5f..1.5f)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Scale X: ${String.format("%.2f", t.scaleX)}", style = MaterialTheme.typography.labelSmall)
                Slider(value = t.scaleX, onValueChange = { onUpdateClip(clip.copy(transform = t.copy(scaleX = it, scaleY = it))) }, valueRange = 0.1f..4f)
            }
            Column(Modifier.weight(1f)) {
                Text("Rotation: ${t.rotationDeg.toInt()}°", style = MaterialTheme.typography.labelSmall)
                Slider(value = t.rotationDeg, onValueChange = { onUpdateClip(clip.copy(transform = t.copy(rotationDeg = it))) }, valueRange = -180f..180f)
            }
        }

        Text("${s.opacity}: ${(t.opacity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
        Slider(value = t.opacity, onValueChange = { onUpdateClip(clip.copy(transform = t.copy(opacity = it))) }, valueRange = 0f..1f)

        // Blend Mode
        Text(s.blendMode, style = MaterialTheme.typography.labelSmall, color = StudioCyan)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(BlendModeType.entries) { bm ->
                FilterChip(
                    selected = clip.blendMode == bm,
                    onClick = { onUpdateClip(clip.copy(blendMode = bm)) },
                    label = { Text(bm.name, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        // Remove Background / Chroma Key
        Surface(color = StudioPanelElevated, shape = MaterialTheme.shapes.medium) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.removeBackground, style = MaterialTheme.typography.titleSmall, color = StudioEmerald)
                    Switch(checked = ck.enabled, onCheckedChange = { onUpdateClip(clip.copy(chromaKey = ck.copy(enabled = it))) })
                }
                if (ck.enabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("AUTO_BG" to "Auto", "CHROMA_GREEN" to "Green", "CHROMA_BLUE" to "Blue").forEach { (m, label) ->
                            FilterChip(
                                selected = ck.mode == m,
                                onClick = {
                                    val hex = when (m) {
                                        "CHROMA_GREEN" -> 0xFF00FF00
                                        "CHROMA_BLUE" -> 0xFF0000FF
                                        else -> ck.keyColorHex
                                    }
                                    onUpdateClip(clip.copy(chromaKey = ck.copy(mode = m, keyColorHex = hex)))
                                },
                                label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Text("${s.chromaTolerance}: ${(ck.tolerance * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = ck.tolerance,
                        onValueChange = { onUpdateClip(clip.copy(chromaKey = ck.copy(tolerance = it))) },
                        valueRange = 0.05f..0.8f
                    )
                }
            }
        }
    }
}
