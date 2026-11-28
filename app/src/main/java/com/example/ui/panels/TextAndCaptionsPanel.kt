package com.example.ui.panels

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.i18n.LocalStrings
import com.example.model.*
import com.example.ui.theme.*
import java.io.File

@Composable
fun TextAndCaptionsPanel(
    project: VideoProject,
    selectedClip: TimelineClip?,
    userTextPresets: List<UserTextPreset>,
    isListeningSpeech: Boolean,
    partialTranscript: String,
    onAddTextClip: (String) -> Unit,
    onUpdateTextClip: (TextStyleConfig, TextAnimationConfig) -> Unit,
    onSaveTextPreset: (String) -> Unit,
    onStartSpeechRecognition: () -> Unit,
    onGenerateCaptions: (transcript: String, splitByWord: Boolean) -> Unit
) {
    val s = LocalStrings.current
    val context = LocalContext.current
    var subTab by remember { mutableStateOf(0) } // 0=Text Edit, 1=Animations, 2=Auto Captions
    var captionInput by remember(partialTranscript) { mutableStateOf(partialTranscript) }
    var splitByWord by remember { mutableStateOf(true) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }

    val micPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onStartSpeechRecognition()
    }

    val textClip = selectedClip?.takeIf { it.type == ClipType.TEXT && it.textStyle != null }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(
                onClick = { onAddTextClip("KinoCut Studio") },
                colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioObsidian),
                modifier = Modifier.height(34.dp).testTag("add_text_clip_btn"),
                contentPadding = PaddingValues(horizontal = 12.dp)
            ) {
                Text(s.addText, style = MaterialTheme.typography.labelSmall)
            }
            FilterChip(selected = subTab == 0, onClick = { subTab = 0 }, label = { Text(s.typography, style = MaterialTheme.typography.labelSmall) })
            FilterChip(selected = subTab == 1, onClick = { subTab = 1 }, label = { Text(s.textAnimation, style = MaterialTheme.typography.labelSmall) })
            FilterChip(selected = subTab == 2, onClick = { subTab = 2 }, label = { Text(s.autoCaptions, style = MaterialTheme.typography.labelSmall) })
        }

        if (userTextPresets.isNotEmpty() && textClip != null) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(userTextPresets) { preset ->
                    AssistChip(
                        onClick = { onUpdateTextClip(preset.style.copy(text = textClip.textStyle!!.text), preset.animation) },
                        label = { Text("★ ${preset.name}", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        when (subTab) {
            0 -> {
                if (textClip == null) {
                    Text(s.noClipSelected, style = MaterialTheme.typography.bodySmall, color = StudioTextMuted)
                } else {
                    val style = textClip.textStyle!!
                    val anim = textClip.textAnimation ?: TextAnimationConfig()
                    OutlinedTextField(
                        value = style.text,
                        onValueChange = { onUpdateTextClip(style.copy(text = it), anim) },
                        label = { Text(s.textTitle) },
                        modifier = Modifier.fillMaxWidth().trackTextFocus().testTag("text_clip_input")
                    )

                    // Fonts (bundled + user imported)
                    if (project.customFontPaths.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(project.customFontPaths) { path ->
                                FilterChip(
                                    selected = style.customFontPath == path,
                                    onClick = { onUpdateTextClip(style.copy(customFontPath = path, fontName = File(path).nameWithoutExtension), anim) },
                                    label = { Text(File(path).nameWithoutExtension, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }

                    // Bold / Italic / Underline / Case / Align
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item { FilterChip(selected = style.isBold, onClick = { onUpdateTextClip(style.copy(isBold = !style.isBold), anim) }, label = { Text("B") }) }
                        item { FilterChip(selected = style.isItalic, onClick = { onUpdateTextClip(style.copy(isItalic = !style.isItalic), anim) }, label = { Text("I") }) }
                        item { FilterChip(selected = style.isUnderline, onClick = { onUpdateTextClip(style.copy(isUnderline = !style.isUnderline), anim) }, label = { Text("U") }) }
                        item {
                            FilterChip(
                                selected = style.textCase == TextCaseMode.UPPERCASE,
                                onClick = {
                                    val next = if (style.textCase == TextCaseMode.UPPERCASE) TextCaseMode.NORMAL else TextCaseMode.UPPERCASE
                                    onUpdateTextClip(style.copy(textCase = next), anim)
                                },
                                label = { Text("AA") }
                            )
                        }
                        item { FilterChip(selected = style.alignH == TextAlignH.LEFT, onClick = { onUpdateTextClip(style.copy(alignH = TextAlignH.LEFT), anim) }, label = { Text("L") }) }
                        item { FilterChip(selected = style.alignH == TextAlignH.CENTER, onClick = { onUpdateTextClip(style.copy(alignH = TextAlignH.CENTER), anim) }, label = { Text("C") }) }
                        item { FilterChip(selected = style.alignH == TextAlignH.RIGHT, onClick = { onUpdateTextClip(style.copy(alignH = TextAlignH.RIGHT), anim) }, label = { Text("R") }) }
                    }

                    Text("Size: ${style.fontSizeSp.toInt()}sp", style = MaterialTheme.typography.labelSmall)
                    Slider(value = style.fontSizeSp, onValueChange = { onUpdateTextClip(style.copy(fontSizeSp = it), anim) }, valueRange = 14f..110f)

                    Text("Letter Spacing: ${String.format("%.2f", style.letterSpacing)}", style = MaterialTheme.typography.labelSmall)
                    Slider(value = style.letterSpacing, onValueChange = { onUpdateTextClip(style.copy(letterSpacing = it), anim) }, valueRange = -0.05f..0.4f)

                    // Fill Color + Gradient + Stroke + Glow + Shadow + Background
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf(0xFFFFFFFF, 0xFF00E5FF, 0xFFFFB020, 0xFFFF3D5A, 0xFF2CE69B, 0xFF000000).forEach { hex ->
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color(hex))
                                    .border(if (style.fillColorHex == hex) 2.dp else 1.dp, StudioCyan, CircleShape)
                                    .clickable { onUpdateTextClip(style.copy(fillColorHex = hex, useGradientFill = false), anim) }
                            )
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item { FilterChip(selected = style.useGradientFill, onClick = { onUpdateTextClip(style.copy(useGradientFill = !style.useGradientFill), anim) }, label = { Text("Gradient", style = MaterialTheme.typography.labelSmall) }) }
                        item { FilterChip(selected = style.strokeEnabled, onClick = { onUpdateTextClip(style.copy(strokeEnabled = !style.strokeEnabled), anim) }, label = { Text("Stroke", style = MaterialTheme.typography.labelSmall) }) }
                        item { FilterChip(selected = style.glowEnabled, onClick = { onUpdateTextClip(style.copy(glowEnabled = !style.glowEnabled), anim) }, label = { Text("Glow", style = MaterialTheme.typography.labelSmall) }) }
                        item { FilterChip(selected = style.shadowEnabled, onClick = { onUpdateTextClip(style.copy(shadowEnabled = !style.shadowEnabled), anim) }, label = { Text("Shadow", style = MaterialTheme.typography.labelSmall) }) }
                        item { FilterChip(selected = style.backgroundEnabled, onClick = { onUpdateTextClip(style.copy(backgroundEnabled = !style.backgroundEnabled), anim) }, label = { Text("BG Box", style = MaterialTheme.typography.labelSmall) }) }
                    }

                    FilledTonalButton(onClick = { showSaveDialog = true }) {
                        Text(s.saveTextPreset, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            1 -> {
                if (textClip == null) {
                    Text(s.noClipSelected, style = MaterialTheme.typography.bodySmall, color = StudioTextMuted)
                } else {
                    val style = textClip.textStyle!!
                    val anim = textClip.textAnimation ?: TextAnimationConfig()
                    Text("In Animation", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(TextAnimationType.entries) { tAnim ->
                            FilterChip(
                                selected = anim.inAnimation == tAnim,
                                onClick = { onUpdateTextClip(style, anim.copy(inAnimation = tAnim)) },
                                label = { Text(s.textAnimName(tAnim), style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Text("${s.durationMsLabel}: ${anim.durationMs} ms", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = anim.durationMs.toFloat(),
                        onValueChange = { onUpdateTextClip(style, anim.copy(durationMs = it.toLong())) },
                        valueRange = 120f..2500f
                    )
                    Text("${s.intensity}: ${(anim.intensity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = anim.intensity,
                        onValueChange = { onUpdateTextClip(style, anim.copy(intensity = it)) }
                    )
                }
            }

            2 -> {
                // Auto Captions + SpeechRecognizer + Word Splitting
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = {
                            val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            if (hasMic) onStartSpeechRecognition()
                            else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isListeningSpeech) StudioPlayheadRed else StudioCyan,
                            contentColor = Color.Black
                        )
                    ) {
                        Icon(if (isListeningSpeech) Icons.Default.Stop else Icons.Default.Mic, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(s.generateCaptions, style = MaterialTheme.typography.labelSmall)
                    }
                }
                OutlinedTextField(
                    value = captionInput,
                    onValueChange = { captionInput = it },
                    label = { Text(s.subtitleEditor) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().trackTextFocus().testTag("auto_caption_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = splitByWord, onCheckedChange = { splitByWord = it })
                        Text(s.splitByWord, style = MaterialTheme.typography.bodySmall)
                    }
                    FilledTonalButton(
                        onClick = { if (captionInput.isNotBlank()) onGenerateCaptions(captionInput, splitByWord) }
                    ) {
                        Text(s.apply, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text(s.saveTextPreset) },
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
                    if (presetName.isNotBlank()) onSaveTextPreset(presetName.trim())
                    showSaveDialog = false
                }) { Text(s.save) }
            },
            dismissButton = { TextButton(onClick = { showSaveDialog = false }) { Text(s.cancel) } }
        )
    }
}
