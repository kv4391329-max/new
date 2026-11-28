package com.example.ui.panels

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.engine.AnimationEngine
import com.example.i18n.LocalStrings
import com.example.i18n.formatTimecode
import com.example.model.*
import com.example.ui.theme.*

@Composable
fun KeyframeGraphPanel(
    project: VideoProject,
    clip: TimelineClip,
    onAddOrUpdateKeyframe: (AnimatableProperty, Float, KeyframeInterpolation) -> Unit,
    onDeleteKeyframe: (String) -> Unit,
    onCopyKeyframes: () -> Unit,
    onPasteKeyframes: () -> Unit,
    onUpdateInterpolation: (String, KeyframeInterpolation, Float, Float, Float, Float) -> Unit,
    onShiftSelectedKeyframes: (Set<String>, Long) -> Unit
) {
    val s = LocalStrings.current
    var selectedProp by remember { mutableStateOf(AnimatableProperty.SCALE_X) }
    val localUs = (project.playheadUs - clip.startTimeUs).coerceIn(0L, clip.durationUs)
    val currentVal = AnimationEngine.evaluateProperty(clip, selectedProp, localUs)
    val propKeys = clip.keyframes.filter { it.property == selectedProp }.sortedBy { it.timeOffsetUs }
    var selectedKfId by remember(selectedProp, clip.id) { mutableStateOf(propKeys.firstOrNull()?.id) }
    val selectedKf = propKeys.firstOrNull { it.id == selectedKfId } ?: propKeys.firstOrNull()

    val (minV, maxV) = when (selectedProp) {
        AnimatableProperty.POSITION_X, AnimatableProperty.POSITION_Y -> -1.5f to 1.5f
        AnimatableProperty.SCALE_X, AnimatableProperty.SCALE_Y -> 0.1f to 4f
        AnimatableProperty.ROTATION -> -360f to 360f
        AnimatableProperty.OPACITY, AnimatableProperty.BLUR -> 0f to 1f
        AnimatableProperty.VOLUME -> 0f to 2f
        else -> -1f to 1f
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Property Selector
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(AnimatableProperty.entries) { prop ->
                val count = clip.keyframes.count { it.property == prop }
                FilterChip(
                    selected = selectedProp == prop,
                    onClick = { selectedProp = prop },
                    label = {
                        Text(
                            s.propertyName(prop) + if (count > 0) " ($count)" else "",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                )
            }
        }

        // Value Slider & Add Keyframe at Playhead
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${s.propertyName(selectedProp)}: ${String.format("%.2f", currentVal)}",
                style = MaterialTheme.typography.labelMedium,
                color = StudioCyan
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalButton(
                    onClick = {
                        onAddOrUpdateKeyframe(selectedProp, currentVal, selectedKf?.interpolation ?: KeyframeInterpolation.EASE_IN_OUT)
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(Icons.Default.Diamond, null, tint = StudioAmber, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(s.addKeyframe, style = MaterialTheme.typography.labelSmall)
                }
                IconButton(onClick = onCopyKeyframes, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.ContentCopy, s.copyKeyframes, modifier = Modifier.size(16.dp))
                }
                IconButton(onClick = onPasteKeyframes, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.ContentPaste, s.pasteKeyframes, modifier = Modifier.size(16.dp))
                }
            }
        }

        Slider(
            value = currentVal.coerceIn(minV, maxV),
            onValueChange = { v ->
                onAddOrUpdateKeyframe(selectedProp, v, selectedKf?.interpolation ?: KeyframeInterpolation.EASE_IN_OUT)
            },
            valueRange = minV..maxV
        )

        // Keyframe Timeline Strip
        if (propKeys.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(propKeys, key = { it.id }) { kf ->
                    val isSel = kf.id == selectedKf?.id
                    InputChip(
                        selected = isSel,
                        onClick = { selectedKfId = kf.id },
                        label = {
                            Text(
                                "${formatTimecode(kf.timeOffsetUs, project.settings.fps)} (${String.format("%.2f", kf.value)})",
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        trailingIcon = {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = s.delete,
                                modifier = Modifier.size(14.dp).clickable { onDeleteKeyframe(kf.id) }
                            )
                        }
                    )
                }
            }
        }

        // Shift Selected Keyframe Time
        if (selectedKf != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(
                    onClick = { onShiftSelectedKeyframes(setOf(selectedKf.id), -100_000L) },
                    modifier = Modifier.height(30.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) { Text("-100ms", style = MaterialTheme.typography.labelSmall) }
                OutlinedButton(
                    onClick = { onShiftSelectedKeyframes(setOf(selectedKf.id), 100_000L) },
                    modifier = Modifier.height(30.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) { Text("+100ms", style = MaterialTheme.typography.labelSmall) }
            }

            // Interpolation Mode
            Text(s.interpolation, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(KeyframeInterpolation.entries) { mode ->
                    FilterChip(
                        selected = selectedKf.interpolation == mode,
                        onClick = {
                            onUpdateInterpolation(selectedKf.id, mode, selectedKf.cp1x, selectedKf.cp1y, selectedKf.cp2x, selectedKf.cp2y)
                        },
                        label = { Text(mode.name, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            // Interactive Cubic Bezier Graph Editor
            Text(s.graphEditor, style = MaterialTheme.typography.labelSmall, color = StudioCyan)
            BezierGraphEditorCanvas(
                kf = selectedKf,
                onUpdateHandles = { x1, y1, x2, y2 ->
                    onUpdateInterpolation(selectedKf.id, KeyframeInterpolation.BEZIER, x1, y1, x2, y2)
                }
            )
        }
    }
}

@Composable
private fun BezierGraphEditorCanvas(
    kf: Keyframe,
    onUpdateHandles: (Float, Float, Float, Float) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp)
            .background(StudioObsidian, RoundedCornerShape(10.dp))
            .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
            .pointerInput(kf.id, kf.cp1x, kf.cp1y, kf.cp2x, kf.cp2y) {
                var dragHandle = 0
                detectDragGestures(
                    onDragStart = { pos ->
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val d1 = (pos.x - kf.cp1x * w).let { it * it } + (pos.y - (1f - kf.cp1y) * h).let { it * it }
                        val d2 = (pos.x - kf.cp2x * w).let { it * it } + (pos.y - (1f - kf.cp2y) * h).let { it * it }
                        dragHandle = if (d1 <= d2) 1 else 2
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val nx = (change.position.x / size.width).coerceIn(0f, 1f)
                        val ny = (1f - (change.position.y / size.height)).coerceIn(0f, 1f)
                        if (dragHandle == 1) onUpdateHandles(nx, ny, kf.cp2x, kf.cp2y)
                        else onUpdateHandles(kf.cp1x, kf.cp1y, nx, ny)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            val w = size.width
            val h = size.height
            drawLine(StudioBorderSubtle, Offset(0f, h), Offset(w, 0f), 1f)

            val path = Path().apply {
                moveTo(0f, h)
                val samples = 48
                for (i in 1..samples) {
                    val t = i.toFloat() / samples
                    val yVal = AnimationEngine.ease(t, kf.interpolation, kf.cp1x, kf.cp1y, kf.cp2x, kf.cp2y)
                    lineTo(t * w, (1f - yVal) * h)
                }
            }
            drawPath(path, StudioCyan, style = Stroke(width = 3.dp.toPx()))

            val p1 = Offset(kf.cp1x * w, (1f - kf.cp1y) * h)
            val p2 = Offset(kf.cp2x * w, (1f - kf.cp2y) * h)
            drawLine(StudioAmber, Offset(0f, h), p1, 2f)
            drawLine(StudioAmber, Offset(w, 0f), p2, 2f)
            drawCircle(StudioAmber, 6.dp.toPx(), p1)
            drawCircle(StudioAmber, 6.dp.toPx(), p2)
        }
    }
}
