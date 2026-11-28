package com.example.ui.panels

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.engine.LutParser
import com.example.i18n.LocalStrings
import com.example.model.*
import com.example.ui.theme.*

@Composable
fun ColorGradingPanel(
    project: VideoProject,
    clip: TimelineClip,
    userPresets: List<UserColorPreset>,
    onUpdateGrading: (ColorGradingConfig) -> Unit,
    onImportLut: (Uri) -> Unit,
    onSaveUserPreset: (String) -> Unit
) {
    val s = LocalStrings.current
    val g = clip.colorGrading
    var subTab by remember { mutableStateOf(0) } // 0=Basic, 1=Wheels/Curves, 2=HSL/Mixer, 3=LUT
    var showSaveDialog by remember { mutableStateOf(false) }
    var presetName by remember { mutableStateOf("") }

    val lutLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportLut(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { FilterChip(selected = subTab == 0, onClick = { subTab = 0 }, label = { Text(s.colorTitle, style = MaterialTheme.typography.labelSmall) }) }
            item { FilterChip(selected = subTab == 1, onClick = { subTab = 1 }, label = { Text(s.rgbCurves, style = MaterialTheme.typography.labelSmall) }) }
            item { FilterChip(selected = subTab == 2, onClick = { subTab = 2 }, label = { Text(s.hslMixer, style = MaterialTheme.typography.labelSmall) }) }
            item { FilterChip(selected = subTab == 3, onClick = { subTab = 3 }, label = { Text(s.lutSection, style = MaterialTheme.typography.labelSmall) }) }
        }

        if (userPresets.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(userPresets) { up ->
                    AssistChip(onClick = { onUpdateGrading(up.grading) }, label = { Text("★ ${up.name}", style = MaterialTheme.typography.labelSmall) })
                }
            }
        }

        when (subTab) {
            0 -> {
                ColorSlider(s.exposure, g.exposure, -2f..2f) { onUpdateGrading(g.copy(exposure = it)) }
                ColorSlider(s.brightness, g.brightness, -1f..1f) { onUpdateGrading(g.copy(brightness = it)) }
                ColorSlider(s.contrast, g.contrast, -1f..1f) { onUpdateGrading(g.copy(contrast = it)) }
                ColorSlider(s.highlights, g.highlights, -1f..1f) { onUpdateGrading(g.copy(highlights = it)) }
                ColorSlider(s.shadows, g.shadows, -1f..1f) { onUpdateGrading(g.copy(shadows = it)) }
                ColorSlider(s.whites, g.whites, -1f..1f) { onUpdateGrading(g.copy(whites = it)) }
                ColorSlider(s.blacks, g.blacks, -1f..1f) { onUpdateGrading(g.copy(blacks = it)) }
                ColorSlider(s.temperature, g.temperature, -1f..1f) { onUpdateGrading(g.copy(temperature = it)) }
                ColorSlider(s.tint, g.tint, -1f..1f) { onUpdateGrading(g.copy(tint = it)) }
                ColorSlider(s.saturation, g.saturation, -1f..1f) { onUpdateGrading(g.copy(saturation = it)) }
                ColorSlider(s.vibrance, g.vibrance, -1f..1f) { onUpdateGrading(g.copy(vibrance = it)) }
                ColorSlider(s.sharpness, g.sharpness, 0f..1f) { onUpdateGrading(g.copy(sharpness = it)) }
                ColorSlider(s.fade, g.fade, 0f..1f) { onUpdateGrading(g.copy(fade = it)) }
                ColorSlider(s.vignette, g.vignette, 0f..1f) { onUpdateGrading(g.copy(vignette = it)) }
                ColorSlider(s.grain, g.grain, 0f..1f) { onUpdateGrading(g.copy(grain = it)) }
            }

            1 -> {
                Text(s.colorWheels, style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    ColorWheelWidget("Lift", g.liftWheel) { onUpdateGrading(g.copy(liftWheel = it)) }
                    ColorWheelWidget("Gamma", g.gammaWheel) { onUpdateGrading(g.copy(gammaWheel = it)) }
                    ColorWheelWidget("Gain", g.gainWheel) { onUpdateGrading(g.copy(gainWheel = it)) }
                }

                Text(s.rgbCurves, style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                val midY = g.masterCurve.getOrNull(1)?.y ?: 0.5f
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .background(StudioObsidian, RoundedCornerShape(8.dp))
                        .border(1.dp, StudioBorder, RoundedCornerShape(8.dp))
                        .padding(8.dp)
                ) {
                    drawLine(StudioBorderSubtle, Offset(0f, size.height), Offset(size.width, 0f), 1.5f)
                    val path = Path().apply {
                        moveTo(0f, size.height)
                        quadraticTo(size.width * 0.5f, (1f - midY) * size.height, size.width, 0f)
                    }
                    drawPath(path, StudioCyan, style = Stroke(3.dp.toPx()))
                }
                ColorSlider("Midtone Curve", midY, 0.1f..0.9f) { newMid ->
                    val updated = listOf(RgbCurvePoint(0f, 0f), RgbCurvePoint(0.5f, newMid), RgbCurvePoint(1f, 1f))
                    onUpdateGrading(g.copy(masterCurve = updated, contrast = (newMid - 0.5f) * 1.4f))
                }
            }

            2 -> {
                Text("HSL Red Hue / Sat", style = MaterialTheme.typography.labelSmall, color = StudioPlayheadRed)
                ColorSlider("Hue", g.hslRed.hueShift, -60f..60f) {
                    onUpdateGrading(g.copy(hslRed = g.hslRed.copy(hueShift = it)))
                }
                ColorSlider("Sat", g.hslRed.saturation, -1f..1f) {
                    onUpdateGrading(g.copy(hslRed = g.hslRed.copy(saturation = it)))
                }
                Text("Color Mixer", style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                ColorSlider("R -> G", g.colorMixerRedToGreen, -0.5f..0.5f) { onUpdateGrading(g.copy(colorMixerRedToGreen = it)) }
                ColorSlider("G -> B", g.colorMixerGreenToBlue, -0.5f..0.5f) { onUpdateGrading(g.copy(colorMixerGreenToBlue = it)) }
                ColorSlider("B -> R", g.colorMixerBlueToRed, -0.5f..0.5f) { onUpdateGrading(g.copy(colorMixerBlueToRed = it)) }
            }

            3 -> {
                val allLuts = LutParser.builtInLuts() + project.customLuts
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(onClick = { lutLauncher.launch(arrayOf("*/*")) }) {
                        Text(s.importLutCube, style = MaterialTheme.typography.labelSmall)
                    }
                    if (g.activeLutId != null) {
                        TextButton(onClick = { onUpdateGrading(g.copy(activeLutId = null)) }) {
                            Text("Reset LUT", color = StudioPlayheadRed, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(allLuts, key = { it.id }) { lut ->
                        FilterChip(
                            selected = g.activeLutId == lut.id,
                            onClick = { onUpdateGrading(g.copy(activeLutId = if (g.activeLutId == lut.id) null else lut.id)) },
                            label = { Text(lut.name, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                if (g.activeLutId != null) {
                    ColorSlider(s.lutIntensity, g.lutIntensity, 0f..1f) {
                        onUpdateGrading(g.copy(lutIntensity = it))
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { onUpdateGrading(ColorGradingConfig()) }) {
                Text("Reset Color", color = StudioTextSecondary)
            }
            FilledTonalButton(onClick = { showSaveDialog = true }) {
                Text(s.saveColorPreset, style = MaterialTheme.typography.labelSmall)
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text(s.saveColorPreset) },
            text = { OutlinedTextField(value = presetName, onValueChange = { presetName = it }, singleLine = true) },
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
private fun ColorSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
            Text(String.format("%.2f", value), style = MaterialTheme.typography.labelSmall, color = StudioCyan)
        }
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun ColorWheelWidget(label: String, value: ColorWheelValue, onChange: (ColorWheelValue) -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(
                    Brush.sweepGradient(
                        listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)
                    )
                )
                .border(1.dp, StudioBorder, CircleShape)
                .clickable {
                    onChange(value.copy(hueDeg = (value.hueDeg + 45f) % 360f, strength = if (value.strength == 0f) 0.35f else 0f))
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(StudioPanelDark.copy(alpha = 0.85f))
            )
        }
        Text("$label ${value.hueDeg.toInt()}°", style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
    }
}
