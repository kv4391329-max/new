package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalStrings
import com.example.i18n.formatTimecode
import com.example.model.*
import com.example.ui.theme.*

@Composable
fun PreviewMonitor(
    project: VideoProject,
    previewBitmap: Bitmap?,
    selectedClip: TimelineClip?,
    selectedMaskId: String?,
    activeTool: EditorTool,
    isPlaying: Boolean,
    playbackRate: Float,
    isCompact: Boolean,
    onTogglePlay: () -> Unit,
    onStepFrame: (Int) -> Unit,
    onShuttleReverse: () -> Unit,
    onShuttleForward: () -> Unit,
    onSeekStart: () -> Unit,
    onSeekEnd: () -> Unit,
    onTransformSelected: (posX: Float, posY: Float, scale: Float, rotation: Float) -> Unit,
    onUpdateMaskPoint: (maskId: String, pointIndex: Int, newX: Float, newY: Float) -> Unit,
    onUpdateMaskCenter: (maskId: String, newPosX: Float, newPosY: Float) -> Unit,
    onUpdateCrop: (CropConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    val aspect = (project.settings.widthPx.toFloat() / project.settings.heightPx.coerceAtLeast(1).toFloat())
        .coerceIn(0.35f, 2.8f)

    Column(
        modifier = modifier
            .background(StudioObsidian)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Canvas Frame Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
            Box(
                modifier = Modifier
                    .aspectRatio(aspect, matchHeightConstraintsFirst = true)
                    .clip(RoundedCornerShape(6.dp))
                    .border(1.dp, StudioBorder, RoundedCornerShape(6.dp))
                    .onSizeChanged { canvasSize = it }
            ) {
                // Transparent Checkerboard if project bg is Transparent
                if (project.settings.backgroundMode == BackgroundMode.TRANSPARENT) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cell = 16.dp.toPx()
                        val cols = (size.width / cell).toInt() + 1
                        val rows = (size.height / cell).toInt() + 1
                        for (r in 0..rows) {
                            for (c in 0..cols) {
                                val light = (r + c) % 2 == 0
                                drawRect(
                                    color = if (light) Color(0xFF2B303A) else Color(0xFF1C2027),
                                    topLeft = Offset(c * cell, r * cell),
                                    size = Size(cell, cell)
                                )
                            }
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize().background(Color.Black))
                }

                // Composited Preview Frame
                if (previewBitmap != null) {
                    Image(
                        bitmap = previewBitmap.asImageBitmap(),
                        contentDescription = s.previewMonitor,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds
                    )
                }

                // Interactive Manipulation Overlay (Transform / Mask / Crop)
                val activeMask = selectedClip?.masks?.firstOrNull { it.id == selectedMaskId }
                    ?: selectedClip?.masks?.firstOrNull()

                if (selectedClip != null) {
                    if (activeTool == EditorTool.MASK_EDIT && activeMask != null) {
                        MaskPreviewOverlay(
                            mask = activeMask,
                            canvasSize = canvasSize,
                            onMovePoint = { idx, nx, ny -> onUpdateMaskPoint(activeMask.id, idx, nx, ny) },
                            onMoveCenter = { nx, ny -> onUpdateMaskCenter(activeMask.id, nx, ny) }
                        )
                    } else if (activeTool == EditorTool.CROP_EDIT) {
                        CropPreviewOverlay(
                            crop = selectedClip.crop,
                            canvasSize = canvasSize,
                            onUpdateCrop = onUpdateCrop
                        )
                    } else if (selectedClip.type != ClipType.AUDIO) {
                        // Direct Touch/Mouse Drag & Pinch-Zoom Transform on Preview
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(selectedClip.id) {
                                    detectTransformGestures { _, pan, zoom, rotation ->
                                        val w = canvasSize.width.coerceAtLeast(1).toFloat()
                                        val h = canvasSize.height.coerceAtLeast(1).toFloat()
                                        val dx = (pan.x / (w * 0.5f))
                                        val dy = (pan.y / (h * 0.5f))
                                        onTransformSelected(
                                            (selectedClip.transform.posX + dx).coerceIn(-2f, 2f),
                                            (selectedClip.transform.posY + dy).coerceIn(-2f, 2f),
                                            zoom,
                                            rotation
                                        )
                                    }
                                }
                        )
                    }
                }
            }

            // Live Playback Rate & Resolution Badge
            Surface(
                color = StudioObsidian.copy(alpha = 0.72f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
            ) {
                Text(
                    text = "${project.settings.widthPx}×${project.settings.heightPx} • ${project.settings.fps}p" +
                        if (isPlaying && playbackRate != 1f) " (${playbackRate}x)" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextSecondary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        // Transport & Timecode Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = formatTimecode(project.playheadUs, project.settings.fps),
                style = MaterialTheme.typography.labelMedium,
                color = StudioCyan,
                modifier = Modifier.testTag("preview_timecode")
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isCompact) 2.dp else 6.dp)
            ) {
                IconButton(onClick = onSeekStart, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.FirstPage, "Start", tint = StudioTextSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { onStepFrame(-1) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.ChevronLeft, "Prev Frame", tint = StudioTextSecondary, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onShuttleReverse, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.FastRewind, "Reverse", tint = StudioTextSecondary, modifier = Modifier.size(18.dp))
                }
                FilledIconButton(
                    onClick = onTogglePlay,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = StudioCyan,
                        contentColor = Color(0xFF002026)
                    ),
                    modifier = Modifier.size(40.dp).testTag("play_pause_button")
                ) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play"
                    )
                }
                IconButton(onClick = onShuttleForward, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.FastForward, "Forward", tint = StudioTextSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { onStepFrame(1) }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.ChevronRight, "Next Frame", tint = StudioTextSecondary, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onSeekEnd, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.LastPage, "End", tint = StudioTextSecondary, modifier = Modifier.size(18.dp))
                }
            }

            Text(
                text = formatTimecode(project.totalDurationUs, project.settings.fps),
                style = MaterialTheme.typography.labelMedium,
                color = StudioTextMuted
            )
        }
    }
}

@Composable
private fun MaskPreviewOverlay(
    mask: MaskShape,
    canvasSize: IntSize,
    onMovePoint: (Int, Float, Float) -> Unit,
    onMoveCenter: (Float, Float) -> Unit
) {
    val w = canvasSize.width.coerceAtLeast(1).toFloat()
    val h = canvasSize.height.coerceAtLeast(1).toFloat()
    val showPoints = mask.type == MaskType.POLYGON || mask.type == MaskType.FREEHAND || mask.type == MaskType.CUSTOM_BEZIER

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (showPoints && mask.points.isNotEmpty()) {
                val p = Path()
                p.moveTo(mask.points.first().x * size.width, mask.points.first().y * size.height)
                mask.points.drop(1).forEach { pt -> p.lineTo(pt.x * size.width, pt.y * size.height) }
                p.close()
                drawPath(p, color = StudioCyan, style = Stroke(width = 2.dp.toPx()))
            } else {
                val cx = mask.posX * size.width
                val cy = mask.posY * size.height
                val rx = mask.scaleX * size.width * 0.5f
                val ry = mask.scaleY * size.height * 0.5f
                drawRect(
                    color = StudioCyan,
                    topLeft = Offset(cx - rx, cy - ry),
                    size = Size(rx * 2f, ry * 2f),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        if (showPoints) {
            mask.points.forEachIndexed { idx, pt ->
                Box(
                    modifier = Modifier
                        .offset(
                            x = (pt.x * w / androidx.compose.ui.platform.LocalDensity.current.density).dp - 12.dp,
                            y = (pt.y * h / androidx.compose.ui.platform.LocalDensity.current.density).dp - 12.dp
                        )
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(StudioCyan.copy(alpha = 0.85f))
                        .border(2.dp, Color.White, CircleShape)
                        .pointerInput(mask.id, idx) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val nx = (pt.x + dragAmount.x / w).coerceIn(0f, 1f)
                                val ny = (pt.y + dragAmount.y / h).coerceIn(0f, 1f)
                                onMovePoint(idx, nx, ny)
                            }
                        }
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .offset(
                        x = (mask.posX * w / androidx.compose.ui.platform.LocalDensity.current.density).dp - 14.dp,
                        y = (mask.posY * h / androidx.compose.ui.platform.LocalDensity.current.density).dp - 14.dp
                    )
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(StudioAmber.copy(alpha = 0.85f))
                    .border(2.dp, Color.White, CircleShape)
                    .pointerInput(mask.id) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onMoveCenter(
                                (mask.posX + dragAmount.x / w).coerceIn(0f, 1f),
                                (mask.posY + dragAmount.y / h).coerceIn(0f, 1f)
                            )
                        }
                    }
            )
        }
    }
}

@Composable
private fun CropPreviewOverlay(
    crop: CropConfig,
    canvasSize: IntSize,
    onUpdateCrop: (CropConfig) -> Unit
) {
    val w = canvasSize.width.coerceAtLeast(1).toFloat()
    val h = canvasSize.height.coerceAtLeast(1).toFloat()
    val density = androidx.compose.ui.platform.LocalDensity.current.density

    Box(modifier = Modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                color = StudioAmber,
                topLeft = Offset(crop.left * size.width, crop.top * size.height),
                size = Size((crop.right - crop.left) * size.width, (crop.bottom - crop.top) * size.height),
                style = Stroke(width = 2.dp.toPx())
            )
        }
        // Top-left handle
        Box(
            modifier = Modifier
                .offset(x = (crop.left * w / density).dp - 12.dp, y = (crop.top * h / density).dp - 12.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(StudioAmber)
                .pointerInput(crop) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        onUpdateCrop(
                            crop.copy(
                                left = (crop.left + drag.x / w).coerceIn(0f, crop.right - 0.1f),
                                top = (crop.top + drag.y / h).coerceIn(0f, crop.bottom - 0.1f)
                            )
                        )
                    }
                }
        )
        // Bottom-right handle
        Box(
            modifier = Modifier
                .offset(x = (crop.right * w / density).dp - 12.dp, y = (crop.bottom * h / density).dp - 12.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(StudioAmber)
                .pointerInput(crop) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        onUpdateCrop(
                            crop.copy(
                                right = (crop.right + drag.x / w).coerceIn(crop.left + 0.1f, 1f),
                                bottom = (crop.bottom + drag.y / h).coerceIn(crop.top + 0.1f, 1f)
                            )
                        )
                    }
                }
        )
    }
}
