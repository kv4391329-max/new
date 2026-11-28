package com.example.ui.dialogs

import android.view.KeyEvent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.engine.ExportResultState
import com.example.i18n.LocalStrings
import com.example.model.*
import com.example.ui.theme.*

@Composable
fun ExportDialog(
    project: VideoProject,
    exportState: ExportResultState,
    estimateSizeBytes: (ExportSettings) -> Long,
    onStartExport: (ExportSettings) -> Unit,
    onCancelExport: () -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalStrings.current
    var settings by remember {
        mutableStateOf(
            ExportSettings(
                resolution = project.settings.resolutionPreset.let {
                    if (it == ResolutionPreset.CUSTOM) ResolutionPreset.FHD_1080P else it
                },
                fps = project.settings.fps
            )
        )
    }

    val estMb = estimateSizeBytes(settings) / (1024f * 1024f)

    Dialog(
        onDismissRequest = { if (exportState !is ExportResultState.Running) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = StudioPanelDark,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 540.dp)
                .padding(vertical = 24.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.exportTitle, style = MaterialTheme.typography.headlineSmall, color = StudioTextPrimary)
                    if (exportState !is ExportResultState.Running) {
                        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, s.close) }
                    }
                }

                when (exportState) {
                    is ExportResultState.Running -> {
                        Text(s.exportingProgress, style = MaterialTheme.typography.titleSmall, color = StudioCyan)
                        LinearProgressIndicator(
                            progress = { exportState.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(10.dp),
                            color = StudioCyan
                        )
                        Text("${(exportState.progress * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = StudioTextPrimary)
                        Button(
                            onClick = onCancelExport,
                            colors = ButtonDefaults.buttonColors(containerColor = StudioPlayheadRed),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Text(s.cancelExport)
                        }
                    }

                    is ExportResultState.Success -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Default.CheckCircle, null, tint = StudioEmerald, modifier = Modifier.size(32.dp))
                            Column {
                                Text(s.exportSuccess, style = MaterialTheme.typography.titleMedium, color = StudioEmerald)
                                Text(exportState.outputPath, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
                            }
                        }
                        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                            Text(s.close)
                        }
                    }

                    is ExportResultState.Error -> {
                        Text("${s.exportFailed}: ${exportState.message}", style = MaterialTheme.typography.bodyMedium, color = StudioPlayheadRed)
                        Button(onClick = { onStartExport(settings) }, modifier = Modifier.fillMaxWidth()) {
                            Text(s.startExport)
                        }
                    }

                    else -> {
                        // Resolution
                        Text(s.resolution, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf(ResolutionPreset.HD_720P, ResolutionPreset.FHD_1080P, ResolutionPreset.QHD_1440P, ResolutionPreset.UHD_4K)) { res ->
                                FilterChip(
                                    selected = settings.resolution == res,
                                    onClick = { settings = settings.copy(resolution = res) },
                                    label = { Text(if (res == ResolutionPreset.QHD_1440P) "2K" else res.label) }
                                )
                            }
                        }

                        // FPS
                        Text(s.frameRate, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(listOf(24, 25, 30, 50, 60, 120)) { f ->
                                FilterChip(
                                    selected = settings.fps == f,
                                    onClick = { settings = settings.copy(fps = f) },
                                    label = { Text("$f FPS") }
                                )
                            }
                        }

                        // Codec & Format
                        Text(s.codec, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            VideoCodecOption.entries.forEach { c ->
                                FilterChip(
                                    selected = settings.codec == c,
                                    onClick = { settings = settings.copy(codec = c) },
                                    label = { Text(c.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Text(s.format, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ExportFormatOption.entries.forEach { fmt ->
                                FilterChip(
                                    selected = settings.format == fmt,
                                    onClick = { settings = settings.copy(format = fmt) },
                                    label = { Text(fmt.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Text("${s.bitrateMbps}: ${settings.bitrateMbps.toInt()} Mbps", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                        Slider(
                            value = settings.bitrateMbps,
                            onValueChange = { settings = settings.copy(bitrateMbps = it) },
                            valueRange = 4f..80f
                        )

                        Text(s.audioQuality, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(AudioQualityOption.entries) { aq ->
                                FilterChip(
                                    selected = settings.audioQuality == aq,
                                    onClick = { settings = settings.copy(audioQuality = aq) },
                                    label = { Text(aq.label, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(s.saveToGallery, style = MaterialTheme.typography.bodySmall)
                            Switch(checked = settings.saveToGallery, onCheckedChange = { settings = settings.copy(saveToGallery = it) })
                        }

                        Surface(color = StudioPanelElevated, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(s.estimatedSize, style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
                                Text(String.format("~%.1f MB", estMb), style = MaterialTheme.typography.labelMedium, color = StudioCyan)
                            }
                        }

                        Button(
                            onClick = { onStartExport(settings) },
                            colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = Color(0xFF002026)),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("start_export_btn")
                        ) {
                            Text(s.startExport, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun KeyboardShortcutsDialog(
    bindings: List<ShortcutBinding>,
    onUpdateBinding: (ShortcutBinding) -> Unit,
    onResetDefaults: () -> Unit,
    onDismiss: () -> Unit
) {
    val s = LocalStrings.current
    var capturingAction by remember { mutableStateOf<ShortcutAction?>(null) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(capturingAction) {
        if (capturingAction != null) focusRequester.requestFocus()
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            color = StudioPanelDark,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 600.dp)
                .fillMaxHeight(0.82f)
                .focusRequester(focusRequester)
                .focusable()
                .onPreviewKeyEvent { ev ->
                    val target = capturingAction
                    if (target != null && ev.type == KeyEventType.KeyDown) {
                        val code = ev.nativeKeyEvent.keyCode
                        if (code != KeyEvent.KEYCODE_CTRL_LEFT && code != KeyEvent.KEYCODE_CTRL_RIGHT &&
                            code != KeyEvent.KEYCODE_SHIFT_LEFT && code != KeyEvent.KEYCODE_SHIFT_RIGHT &&
                            code != KeyEvent.KEYCODE_ALT_LEFT && code != KeyEvent.KEYCODE_ALT_RIGHT
                        ) {
                            val keyLabel = KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_")
                            val combo = buildString {
                                if (ev.isCtrlPressed) append("Ctrl+")
                                if (ev.isShiftPressed) append("Shift+")
                                if (ev.isAltPressed) append("Alt+")
                                append(keyLabel)
                            }
                            onUpdateBinding(
                                ShortcutBinding(
                                    action = target,
                                    keyCode = code,
                                    ctrl = ev.isCtrlPressed,
                                    shift = ev.isShiftPressed,
                                    alt = ev.isAltPressed,
                                    displayCombo = combo
                                )
                            )
                            capturingAction = null
                            return@onPreviewKeyEvent true
                        }
                    }
                    false
                }
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(s.keyboardShortcuts, style = MaterialTheme.typography.headlineSmall, color = StudioTextPrimary)
                    Row {
                        TextButton(onClick = onResetDefaults) { Text("Reset") }
                        IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, s.close) }
                    }
                }

                HorizontalDivider(color = StudioBorder)
                Spacer(Modifier.height(8.dp))

                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(bindings, key = { it.action }) { b ->
                        val isCapturing = capturingAction == b.action
                        Surface(
                            color = if (isCapturing) StudioCyan.copy(alpha = 0.14f) else StudioPanelElevated,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, if (isCapturing) StudioCyan else StudioBorderSubtle)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { capturingAction = if (isCapturing) null else b.action }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(s.shortcutName(b.action), style = MaterialTheme.typography.bodyMedium, color = StudioTextPrimary)
                                Surface(color = StudioObsidian, shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = if (isCapturing) "..." else b.displayCombo,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isCapturing) StudioAmber else StudioCyan,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
