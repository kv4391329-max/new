package com.example.ui.panels

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.engine.VelocityEngine
import com.example.i18n.LocalStrings
import com.example.model.*
import com.example.ui.theme.*
import java.util.UUID
import kotlin.math.abs

@Composable
fun VelocityEditorPanel(
    clip: TimelineClip,
    userPresets: List<UserVelocityPreset>,
    onApplyVelocity: (VelocityConfig) -> Unit,
    onSaveUserPreset: (String) -> Unit
) {
    val s = LocalStrings.current
    val vel = clip.velocity
    var customSpeedText by remember(clip.id, vel.normalSpeed) { mutableStateOf(vel.normalSpeed.toString()) }
    var selectedPointId by remember(clip.id) { mutableStateOf(vel.points.firstOrNull()?.id) }
    var presetName by remember { mutableStateOf("") }
    var showSaveDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Mode Tabs: Normal | Slow Motion | Velocity Curve
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = vel.mode == VelocityMode.NORMAL,
                onClick = { onApplyVelocity(vel.copy(mode = VelocityMode.NORMAL)) },
                label = { Text(s.normalSpeed, style = MaterialTheme.typography.labelSmall) }
            )
            FilterChip(
                selected = vel.mode == VelocityMode.SLOW_MOTION,
                onClick = { onApplyVelocity(vel.copy(mode = VelocityMode.SLOW_MOTION)) },
                label = { Text(s.slowMotion, style = MaterialTheme.typography.labelSmall) }
            )
            FilterChip(
                selected = vel.mode == VelocityMode.VELOCITY_CURVE,
                onClick = { onApplyVelocity(vel.copy(mode = VelocityMode.VELOCITY_CURVE)) },
                label = { Text(s.velocityCurve, style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.testTag("velocity_curve_tab")
            )
        }

        when (vel.mode) {
            VelocityMode.NORMAL -> {
                val speeds = listOf(0.1f, 0.25f, 0.5f, 0.6f, 0.7f, 0.8f, 0.9f, 1f, 1.5f, 2f, 3f, 4f, 5f, 9f)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(speeds) { sp ->
                        FilterChip(
                            selected = abs(vel.normalSpeed - sp) < 0.02f,
                            onClick = {
                                customSpeedText = sp.toString()
                                onApplyVelocity(vel.copy(normalSpeed = sp))
                            },
                            label = { Text("${sp}x") }
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = customSpeedText,
                        onValueChange = { customSpeedText = it },
                        label = { Text(s.customSpeedInput) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).trackTextFocus().testTag("custom_speed_input")
                    )
                    Button(
                        onClick = {
                            val parsed = customSpeedText.replace(',', '.').toFloatOrNull()
                            if (parsed != null && parsed in 0.05f..16f) {
                                onApplyVelocity(vel.copy(normalSpeed = parsed))
                            }
                        },
                        modifier = Modifier.testTag("apply_custom_speed_btn")
                    ) {
                        Text(s.apply)
                    }
                }
            }

            VelocityMode.SLOW_MOTION -> {
                Text("${s.slowMotion}: ${String.format("%.2fx", vel.slowMotionSpeed)}", style = MaterialTheme.typography.bodySmall, color = StudioCyan)
                Slider(
                    value = vel.slowMotionSpeed,
                    onValueChange = { onApplyVelocity(vel.copy(slowMotionSpeed = it)) },
                    valueRange = 0.05f..1f
                )
                Text("${s.frameRate}: ${vel.sourceFps} FPS", style = MaterialTheme.typography.bodySmall, color = StudioTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(24, 30, 60, 120, 240).forEach { fps ->
                        FilterChip(
                            selected = vel.sourceFps == fps,
                            onClick = { onApplyVelocity(vel.copy(sourceFps = fps)) },
                            label = { Text("$fps") }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = vel.frameInterpolation == FrameInterpolationMode.NONE,
                        onClick = { onApplyVelocity(vel.copy(frameInterpolation = FrameInterpolationMode.NONE)) },
                        label = { Text(s.noInterpolation, style = MaterialTheme.typography.labelSmall) }
                    )
                    FilterChip(
                        selected = vel.frameInterpolation == FrameInterpolationMode.FRAME_BLENDING,
                        onClick = { onApplyVelocity(vel.copy(frameInterpolation = FrameInterpolationMode.FRAME_BLENDING)) },
                        label = { Text(s.frameBlending, style = MaterialTheme.typography.labelSmall) }
                    )
                    FilterChip(
                        selected = vel.frameInterpolation == FrameInterpolationMode.OPTICAL_FLOW,
                        onClick = { onApplyVelocity(vel.copy(frameInterpolation = FrameInterpolationMode.OPTICAL_FLOW)) },
                        label = { Text(s.opticalFlow, style = MaterialTheme.typography.labelSmall) }
                    )
                }
                Text("${s.interpolationQuality}: ${(vel.interpolationQuality * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = vel.interpolationQuality,
                    onValueChange = { onApplyVelocity(vel.copy(interpolationQuality = it)) }
                )
            }

            VelocityMode.VELOCITY_CURVE -> {
                // Presets Strip
                Text(s.velocityPresets, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(VelocityPresetType.entries) { preset ->
                        FilterChip(
                            selected = vel.preset == preset,
                            onClick = {
                                val pts = VelocityEngine.presetPoints(preset)
                                selectedPointId = pts.firstOrNull()?.id
                                onApplyVelocity(vel.copy(preset = preset, points = pts))
                            },
                            label = { Text(s.velocityPresetName(preset), style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                    items(userPresets) { up ->
                        AssistChip(
                            onClick = {
                                onApplyVelocity(vel.copy(preset = VelocityPresetType.CUSTOM, points = up.points))
                            },
                            label = { Text(up.name, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                // Interactive After Effects-style Velocity Curve Graph Editor
                VelocityGraphCanvas(
                    points = vel.points,
                    selectedPointId = selectedPointId,
                    onSelectPoint = { selectedPointId = it },
                    onUpdatePoint = { updated ->
                        onApplyVelocity(vel.copy(
                            preset = VelocityPresetType.CUSTOM,
                            points = vel.points.map { if (it.id == updated.id) updated else it }.sortedBy { it.timeNorm }
                        ))
                    },
                    onAddPointAt = { tNorm, spd ->
                        val newPt = VelocityPoint(id = UUID.randomUUID().toString(), timeNorm = tNorm, speed = spd)
                        selectedPointId = newPt.id
                        onApplyVelocity(vel.copy(
                            preset = VelocityPresetType.CUSTOM,
                            points = (vel.points + newPt).sortedBy { it.timeNorm }
                        ))
                    }
                )

                // Selected Point Controls + Bezier Handles + Ease
                val selPt = vel.points.firstOrNull { it.id == selectedPointId }
                if (selPt != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "t=${(selPt.timeNorm * 100).toInt()}% • ${String.format("%.2fx", selPt.speed)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = StudioCyan
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val mid = VelocityPoint(timeNorm = 0.5f, speed = 2.0f)
                                    selectedPointId = mid.id
                                    onApplyVelocity(vel.copy(points = (vel.points + mid).sortedBy { it.timeNorm }))
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(30.dp)
                            ) { Text(s.addPoint, style = MaterialTheme.typography.labelSmall) }

                            if (vel.points.size > 2) {
                                OutlinedButton(
                                    onClick = {
                                        val nextPts = vel.points.filterNot { it.id == selPt.id }
                                        selectedPointId = nextPts.firstOrNull()?.id
                                        onApplyVelocity(vel.copy(points = nextPts))
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(30.dp)
                                ) { Text(s.deletePoint, style = MaterialTheme.typography.labelSmall, color = StudioPlayheadRed) }
                            }
                        }
                    }

                    Slider(
                        value = selPt.speed,
                        onValueChange = { newSpd ->
                            onApplyVelocity(vel.copy(
                                preset = VelocityPresetType.CUSTOM,
                                points = vel.points.map { if (it.id == selPt.id) it.copy(speed = newSpd) else it }
                            ))
                        },
                        valueRange = 0.1f..8.0f
                    )

                    // Bezier Handle & Easing Controls
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(KeyframeInterpolation.entries) { interp ->
                            FilterChip(
                                selected = selPt.easing == interp,
                                onClick = {
                                    onApplyVelocity(vel.copy(
                                        points = vel.points.map { if (it.id == selPt.id) it.copy(easing = interp) else it }
                                    ))
                                },
                                label = { Text(interp.name, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Ease In Handle: ${String.format("%.2f", selPt.handleInY)}", style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = selPt.handleInY,
                                onValueChange = { v ->
                                    onApplyVelocity(vel.copy(points = vel.points.map { if (it.id == selPt.id) it.copy(handleInY = v) else it }))
                                },
                                valueRange = -2f..2f
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Ease Out Handle: ${String.format("%.2f", selPt.handleOutY)}", style = MaterialTheme.typography.labelSmall)
                            Slider(
                                value = selPt.handleOutY,
                                onValueChange = { v ->
                                    onApplyVelocity(vel.copy(points = vel.points.map { if (it.id == selPt.id) it.copy(handleOutY = v) else it }))
                                },
                                valueRange = -2f..2f
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = vel.syncAudioPitch,
                            onCheckedChange = { onApplyVelocity(vel.copy(syncAudioPitch = it)) }
                        )
                        Text(s.syncAudio, style = MaterialTheme.typography.bodySmall)
                    }
                    FilledTonalButton(onClick = { showSaveDialog = true }) {
                        Text(s.saveCurvePreset, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text(s.saveCurvePreset) },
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
private fun VelocityGraphCanvas(
    points: List<VelocityPoint>,
    selectedPointId: String?,
    onSelectPoint: (String) -> Unit,
    onUpdatePoint: (VelocityPoint) -> Unit,
    onAddPointAt: (Float, Float) -> Unit
) {
    val maxSpeed = 8.0f
    val minSpeed = 0.1f

    fun speedToY(spd: Float, h: Float): Float {
        val norm = ((spd - minSpeed) / (maxSpeed - minSpeed)).coerceIn(0f, 1f)
        return h * (1f - norm * 0.86f - 0.07f)
    }

    fun yToSpeed(y: Float, h: Float): Float {
        val norm = (1f - ((y / h) - 0.07f) / 0.86f).coerceIn(0f, 1f)
        return (minSpeed + norm * (maxSpeed - minSpeed)).coerceIn(minSpeed, maxSpeed)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp)
            .background(StudioObsidian, RoundedCornerShape(10.dp))
            .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
            .pointerInput(points) {
                detectTapGestures(
                    onDoubleTap = { pos ->
                        val t = (pos.x / size.width).coerceIn(0.05f, 0.95f)
                        val sp = yToSpeed(pos.y, size.height.toFloat())
                        onAddPointAt(t, sp)
                    },
                    onTap = { pos ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val nearest = points.minByOrNull { pt ->
                            val dx = pt.timeNorm * w - pos.x
                            val dy = speedToY(pt.speed, h) - pos.y
                            dx * dx + dy * dy
                        }
                        if (nearest != null) onSelectPoint(nearest.id)
                    }
                )
            }
            .pointerInput(points, selectedPointId) {
                var activePtId: String? = null
                detectDragGestures(
                    onDragStart = { pos ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val hit = points.minByOrNull { pt ->
                            val dx = pt.timeNorm * w - pos.x
                            val dy = speedToY(pt.speed, h) - pos.y
                            dx * dx + dy * dy
                        }
                        activePtId = hit?.id
                        if (hit != null) onSelectPoint(hit.id)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val pt = points.firstOrNull { it.id == activePtId } ?: return@detectDragGestures
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val isEndpoint = pt.timeNorm <= 0.001f || pt.timeNorm >= 0.999f
                        val newT = if (isEndpoint) pt.timeNorm else (change.position.x / w).coerceIn(0.03f, 0.97f)
                        val newSpd = yToSpeed(change.position.y, h)
                        onUpdatePoint(pt.copy(timeNorm = newT, speed = newSpd))
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Grid lines (1x, 2x, 4x, 6x)
            listOf(1f, 2f, 4f, 6f).forEach { spd ->
                val y = speedToY(spd, h)
                drawLine(
                    color = if (spd == 1f) StudioCyan.copy(alpha = 0.35f) else StudioBorderSubtle,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = if (spd == 1f) 1.8f else 1f
                )
            }
            listOf(0.25f, 0.5f, 0.75f).forEach { t ->
                drawLine(StudioBorderSubtle, Offset(t * w, 0f), Offset(t * w, h), 1f)
            }

            // Sample continuous Velocity Curve
            val path = Path()
            val samples = 72
            for (i in 0..samples) {
                val u = i.toFloat() / samples
                val spd = VelocityEngine.evaluateCurveAt(points, u)
                val x = u * w
                val y = speedToY(spd, h)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = StudioCyan, style = Stroke(width = 3.dp.toPx()))

            // Bezier handles & Keyframe dots
            points.forEach { pt ->
                val px = pt.timeNorm * w
                val py = speedToY(pt.speed, h)
                val isSel = pt.id == selectedPointId

                if (isSel) {
                    val hInX = ((pt.timeNorm + pt.handleInX) * w).coerceIn(0f, w)
                    val hInY = speedToY((pt.speed + pt.handleInY).coerceIn(minSpeed, maxSpeed), h)
                    val hOutX = ((pt.timeNorm + pt.handleOutX) * w).coerceIn(0f, w)
                    val hOutY = speedToY((pt.speed + pt.handleOutY).coerceIn(minSpeed, maxSpeed), h)
                    drawLine(StudioAmber, Offset(px, py), Offset(hInX, hInY), 1.5f)
                    drawLine(StudioAmber, Offset(px, py), Offset(hOutX, hOutY), 1.5f)
                    drawCircle(StudioAmber, 4.dp.toPx(), Offset(hInX, hInY))
                    drawCircle(StudioAmber, 4.dp.toPx(), Offset(hOutX, hOutY))
                }
                drawCircle(
                    color = if (isSel) StudioAmber else Color.White,
                    radius = if (isSel) 7.dp.toPx() else 5.dp.toPx(),
                    center = Offset(px, py)
                )
            }
        }
    }
}
