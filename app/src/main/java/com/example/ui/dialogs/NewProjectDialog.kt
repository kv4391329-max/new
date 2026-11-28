package com.example.ui.dialogs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.i18n.LocalStrings
import com.example.model.*
import com.example.ui.theme.*

@Composable
fun NewProjectDialog(
    onDismiss: () -> Unit,
    onCreate: (ProjectSettings) -> Unit
) {
    val s = LocalStrings.current
    var name by remember { mutableStateOf(if (s.languageCode == "RU") "Новый проект" else "Untitled Sequence") }
    var aspect by remember { mutableStateOf(AspectRatioPreset.RATIO_9_16) }
    var resPreset by remember { mutableStateOf(ResolutionPreset.FHD_1080P) }
    var customW by remember { mutableStateOf("1920") }
    var customH by remember { mutableStateOf("1080") }
    var fps by remember { mutableStateOf(60) }
    var bgMode by remember { mutableStateOf(BackgroundMode.BLACK) }
    var bgColorHex by remember { mutableStateOf(0xFF101828L) }

    val computedDims = ProjectSettings.computeDimensions(
        aspect, resPreset, customW.toIntOrNull() ?: 1920, customH.toIntOrNull() ?: 1080
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = StudioPanelDark,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .padding(vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(s.projectSettings, style = MaterialTheme.typography.headlineSmall, color = StudioTextPrimary)

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(s.projectName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("project_name_input")
                )

                // Aspect Ratio
                Text(s.aspectRatio, style = MaterialTheme.typography.titleSmall, color = StudioTextSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(AspectRatioPreset.entries) { preset ->
                        FilterChip(
                            selected = aspect == preset,
                            onClick = { aspect = preset },
                            label = { Text(preset.label) }
                        )
                    }
                }

                // Resolution
                Text("${s.resolution} (${computedDims.first}×${computedDims.second})", style = MaterialTheme.typography.titleSmall, color = StudioTextSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ResolutionPreset.entries) { preset ->
                        FilterChip(
                            selected = resPreset == preset,
                            onClick = { resPreset = preset },
                            label = { Text(preset.label) }
                        )
                    }
                }

                if (resPreset == ResolutionPreset.CUSTOM || aspect == AspectRatioPreset.CUSTOM) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = customW,
                            onValueChange = { customW = it.filter(Char::isDigit) },
                            label = { Text(s.customWidth) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = customH,
                            onValueChange = { customH = it.filter(Char::isDigit) },
                            label = { Text(s.customHeight) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // FPS
                Text(s.frameRate, style = MaterialTheme.typography.titleSmall, color = StudioTextSecondary)
                val fpsOptions = listOf(24, 25, 30, 50, 60, 120)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(fpsOptions) { f ->
                        FilterChip(
                            selected = fps == f,
                            onClick = { fps = f },
                            label = { Text("$f FPS") }
                        )
                    }
                }

                // Background Mode
                Text(s.background, style = MaterialTheme.typography.titleSmall, color = StudioTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = bgMode == BackgroundMode.BLACK,
                        onClick = { bgMode = BackgroundMode.BLACK },
                        label = { Text(s.blackBg) }
                    )
                    FilterChip(
                        selected = bgMode == BackgroundMode.TRANSPARENT,
                        onClick = { bgMode = BackgroundMode.TRANSPARENT },
                        label = { Text(s.transparentBg) }
                    )
                    FilterChip(
                        selected = bgMode == BackgroundMode.COLOR,
                        onClick = { bgMode = BackgroundMode.COLOR },
                        label = { Text(s.customColorBg) }
                    )
                }

                if (bgMode == BackgroundMode.COLOR) {
                    val palette = listOf(0xFF0B132B, 0xFF1C2541, 0xFF3A0CA3, 0xFF1E293B, 0xFF7F1D1D, 0xFFFFFFFF)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        palette.forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                                    .clickable { bgColorHex = hex }
                                    .then(
                                        if (bgColorHex == hex) Modifier.padding(2.dp) else Modifier
                                    )
                            )
                        }
                    }
                }

                HorizontalDivider(color = StudioBorder)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) { Text(s.cancel) }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            onCreate(
                                ProjectSettings(
                                    name = name.trim().ifEmpty { "KinoCut Sequence" },
                                    aspectRatio = aspect,
                                    resolutionPreset = resPreset,
                                    widthPx = computedDims.first,
                                    heightPx = computedDims.second,
                                    fps = fps,
                                    backgroundMode = bgMode,
                                    backgroundColorHex = if (bgMode == BackgroundMode.BLACK) 0xFF000000 else bgColorHex
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = Color(0xFF002026)),
                        modifier = Modifier.height(48.dp).testTag("create_project_confirm")
                    ) {
                        Text(s.createProject, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
