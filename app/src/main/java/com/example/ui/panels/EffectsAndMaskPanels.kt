package com.example.ui.panels

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalStrings
import com.example.model.*
import com.example.ui.theme.*

@Composable
fun EffectsPanel(
    clip: TimelineClip?,
    userPresets: List<UserEffectPreset>,
    onAddEffect: (EffectType) -> Unit,
    onUpdateEffect: (EffectInstance) -> Unit,
    onRemoveEffect: (String) -> Unit,
    onCopyEffects: () -> Unit,
    onPasteEffects: () -> Unit,
    onSaveUserPreset: (String) -> Unit
) {
    val s = LocalStrings.current
    var selectedCategory by remember { mutableStateOf(EffectCategory.LIGHT) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Categories
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(EffectCategory.entries) { cat ->
                val title = when (cat) {
                    EffectCategory.LIGHT -> s.catLight
                    EffectCategory.BLUR -> s.catBlur
                    EffectCategory.DISTORTION -> s.catDistortion
                    EffectCategory.COLOR -> s.catColor
                    EffectCategory.CINEMATIC -> s.catCinematic
                    EffectCategory.TRANSITION -> s.catTransition
                }
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(title, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        // Effects Catalog in Category
        val catEffects = remember(selectedCategory) {
            EffectType.entries.filter { it.category == selectedCategory }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(catEffects) { fxType ->
                AssistChip(
                    onClick = { onAddEffect(fxType) },
                    label = { Text("+ ${s.effectName(fxType)}", style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        if (userPresets.isNotEmpty() && clip != null) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(userPresets) { preset ->
                    AssistChip(
                        onClick = { preset.effects.forEach { onAddEffect(it.type) } },
                        label = { Text("★ ${preset.name}", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        if (clip != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = onCopyEffects, modifier = Modifier.height(30.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text(s.copyEffects, style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(onClick = onPasteEffects, modifier = Modifier.height(30.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text(s.pasteEffects, style = MaterialTheme.typography.labelSmall)
                    }
                }
                if (clip.effects.isNotEmpty()) {
                    FilledTonalButton(onClick = { showSaveDialog = true }, modifier = Modifier.height(30.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Text(s.saveEffectPreset, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            // Active Effect Stack
            clip.effects.forEach { fx ->
                Surface(
                    color = StudioPanelElevated,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = fx.enabled,
                                    onCheckedChange = { onUpdateEffect(fx.copy(enabled = it)) }
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(s.effectName(fx.type), style = MaterialTheme.typography.titleSmall, color = StudioTextPrimary)
                            }
                            IconButton(onClick = { onRemoveEffect(fx.id) }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Default.Delete, s.delete, tint = StudioPlayheadRed, modifier = Modifier.size(18.dp))
                            }
                        }

                        Text("${s.intensity}: ${(fx.intensity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = fx.intensity,
                            onValueChange = { onUpdateEffect(fx.copy(intensity = it)) }
                        )

                        // Flash & Transition Duration / Color / Fade Curves
                        if (fx.type == EffectType.FLASH || fx.type == EffectType.WHITE_FLASH ||
                            fx.type == EffectType.BLACK_FLASH || fx.type.category == EffectCategory.TRANSITION
                        ) {
                            Text("${s.durationMsLabel}: ${fx.durationUs / 1000L} ms", style = MaterialTheme.typography.labelSmall, color = StudioAmber)
                            Slider(
                                value = (fx.durationUs / 1000f).coerceIn(80f, 2500f),
                                onValueChange = { onUpdateEffect(fx.copy(durationUs = (it * 1000f).toLong())) },
                                valueRange = 80f..2500f
                            )
                            if (fx.type == EffectType.FLASH || fx.type == EffectType.TRANSITION_FLASH) {
                                Text(s.flashColor, style = MaterialTheme.typography.labelSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(0xFFFFFFFF, 0xFF000000, 0xFF00E5FF, 0xFFFF3D5A, 0xFFFFB020).forEach { hex ->
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color(hex))
                                                .border(if (fx.colorHex == hex) 2.dp else 1.dp, Color.White, CircleShape)
                                                .clickable { onUpdateEffect(fx.copy(colorHex = hex)) }
                                        )
                                    }
                                }
                                Text("${s.fadeInRatio}: ${(fx.fadeInRatio * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                                Slider(
                                    value = fx.fadeInRatio,
                                    onValueChange = { onUpdateEffect(fx.copy(fadeInRatio = it)) },
                                    valueRange = 0.02f..0.5f
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text(s.saveEffectPreset) },
            text = {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    singleLine = true,
                    modifier = Modifier.trackTextFocus()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (presetName.isNotBlank()) onSaveUserPreset(presetName.trim())
                    showSaveDialog = false
                }) { Text(s.save) }
            },
            dismissButton = { TextButton(onClick = { showSaveDialog = false }) { Text(s.cancel) } }
        )
    }
}

@Composable
fun MaskPanel(
    clip: TimelineClip,
    selectedMaskId: String?,
    isEditingOnPreview: Boolean,
    onSelectMask: (String) -> Unit,
    onAddMask: (MaskType) -> Unit,
    onUpdateMask: (MaskShape) -> Unit,
    onRemoveMask: (String) -> Unit,
    onToggleEditOnPreview: () -> Unit
) {
    val s = LocalStrings.current
    val activeMask = clip.masks.firstOrNull { it.id == selectedMaskId } ?: clip.masks.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(s.addMask, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(MaskType.entries) { mType ->
                AssistChip(
                    onClick = { onAddMask(mType) },
                    label = { Text("+ ${s.maskName(mType)}", style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        if (clip.masks.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(clip.masks, key = { it.id }) { m ->
                    InputChip(
                        selected = m.id == activeMask?.id,
                        onClick = { onSelectMask(m.id) },
                        label = { Text(s.maskName(m.type), style = MaterialTheme.typography.labelSmall) },
                        trailingIcon = {
                            Icon(Icons.Default.Close, null, modifier = Modifier.size(14.dp).clickable { onRemoveMask(m.id) })
                        }
                    )
                }
            }
        }

        if (activeMask != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = activeMask.invert, onCheckedChange = { onUpdateMask(activeMask.copy(invert = it)) })
                    Spacer(Modifier.width(6.dp))
                    Text(s.invertMask, style = MaterialTheme.typography.bodySmall)
                }
                FilterChip(
                    selected = isEditingOnPreview,
                    onClick = onToggleEditOnPreview,
                    label = { Text(s.editMaskOnPreview, style = MaterialTheme.typography.labelSmall) },
                    leadingIcon = { Icon(Icons.Default.TouchApp, null, modifier = Modifier.size(15.dp)) },
                    modifier = Modifier.testTag("toggle_mask_preview_edit_btn")
                )
            }

            Text("${s.feather}: ${(activeMask.feather * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
            Slider(value = activeMask.feather, onValueChange = { onUpdateMask(activeMask.copy(feather = it)) }, valueRange = 0f..0.5f)

            Text("${s.expansion}: ${(activeMask.expansion * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
            Slider(value = activeMask.expansion, onValueChange = { onUpdateMask(activeMask.copy(expansion = it)) }, valueRange = -0.5f..0.5f)

            Text("${s.opacity}: ${(activeMask.opacity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
            Slider(value = activeMask.opacity, onValueChange = { onUpdateMask(activeMask.copy(opacity = it)) }, valueRange = 0f..1f)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Scale X: ${String.format("%.2f", activeMask.scaleX)}", style = MaterialTheme.typography.labelSmall)
                    Slider(value = activeMask.scaleX, onValueChange = { onUpdateMask(activeMask.copy(scaleX = it)) }, valueRange = 0.05f..1.5f)
                }
                Column(Modifier.weight(1f)) {
                    Text("Scale Y: ${String.format("%.2f", activeMask.scaleY)}", style = MaterialTheme.typography.labelSmall)
                    Slider(value = activeMask.scaleY, onValueChange = { onUpdateMask(activeMask.copy(scaleY = it)) }, valueRange = 0.05f..1.5f)
                }
            }
            Text("Rotation: ${activeMask.rotationDeg.toInt()}°", style = MaterialTheme.typography.labelSmall)
            Slider(value = activeMask.rotationDeg, onValueChange = { onUpdateMask(activeMask.copy(rotationDeg = it)) }, valueRange = -180f..180f)
        }
    }
}
