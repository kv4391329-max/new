package com.example.ui.components

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalStrings
import com.example.i18n.formatTimecode
import com.example.model.*
import com.example.ui.theme.*
import kotlin.math.roundToInt

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TimelinePanel(
    project: VideoProject,
    selectedClipIds: Set<String>,
    activeTool: EditorTool,
    snapEnabled: Boolean,
    zoomPxPerSec: Float,
    canUndo: Boolean,
    canRedo: Boolean,
    onSeek: (Long) -> Unit,
    onSelectClip: (clipId: String, additive: Boolean) -> Unit,
    onSplitAt: (clipId: String, timeUs: Long) -> Unit,
    onSplitPlayhead: () -> Unit,
    onMoveClip: (clipId: String, newStartUs: Long, newTrackId: String?) -> Unit,
    onTrimStart: (clipId: String, newStartUs: Long) -> Unit,
    onTrimEnd: (clipId: String, newEndUs: Long) -> Unit,
    onDuplicateClip: () -> Unit,
    onDeleteClip: () -> Unit,
    onFreezeFrame: () -> Unit,
    onToggleReverse: () -> Unit,
    onReplayClip: () -> Unit,
    onToggleLink: () -> Unit,
    onZoom: (Float) -> Unit,
    onToggleSnap: () -> Unit,
    onAddMarker: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onAddTrack: (TrackType) -> Unit,
    onToggleTrackLock: (String) -> Unit,
    onToggleTrackHide: (String) -> Unit,
    onToggleTrackMute: (String) -> Unit,
    onSetTool: (EditorTool) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    val density = LocalDensity.current
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()

    val pxPerUs = zoomPxPerSec / 1_000_000f
    val totalSec = ((project.totalDurationUs + 10_000_000L) / 1_000_000f).coerceAtLeast(15f)
    val timelineWidthDp: Dp = with(density) { (totalSec * zoomPxPerSec).toDp() }
    val headerWidth = 86.dp
    val trackHeight = 48.dp

    Column(
        modifier = modifier
            .background(StudioPanelDark)
            .border(1.dp, StudioBorder)
    ) {
        // Timeline Mini-Toolbar (Tools, Undo/Redo, Split, Zoom, Snap, Marker, +Track)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .background(StudioPanelElevated)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(34.dp).testTag("undo_btn")) {
                Icon(Icons.Default.Undo, s.undo, tint = if (canUndo) StudioTextPrimary else StudioTextMuted, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size(34.dp).testTag("redo_btn")) {
                Icon(Icons.Default.Redo, s.redo, tint = if (canRedo) StudioTextPrimary else StudioTextMuted, modifier = Modifier.size(18.dp))
            }
            VerticalDivider(modifier = Modifier.height(22.dp), color = StudioBorder)

            FilterChip(
                selected = activeTool == EditorTool.SELECT,
                onClick = { onSetTool(EditorTool.SELECT) },
                label = { Text(s.selectTool, style = MaterialTheme.typography.labelSmall) },
                leadingIcon = { Icon(Icons.Default.NearMe, null, modifier = Modifier.size(14.dp)) },
                modifier = Modifier.height(28.dp)
            )
            FilterChip(
                selected = activeTool == EditorTool.RAZOR,
                onClick = { onSetTool(EditorTool.RAZOR) },
                label = { Text(s.razorTool, style = MaterialTheme.typography.labelSmall) },
                leadingIcon = { Icon(Icons.Default.ContentCut, null, modifier = Modifier.size(14.dp)) },
                modifier = Modifier.height(28.dp)
            )
            AssistChip(
                onClick = onSplitPlayhead,
                label = { Text(s.split, style = MaterialTheme.typography.labelSmall) },
                leadingIcon = { Icon(Icons.Default.CallSplit, null, modifier = Modifier.size(14.dp)) },
                modifier = Modifier.height(28.dp).testTag("split_playhead_btn")
            )

            FilterChip(
                selected = snapEnabled,
                onClick = onToggleSnap,
                label = { Text(s.snapping, style = MaterialTheme.typography.labelSmall) },
                leadingIcon = { Icon(Icons.Default.GridOn, null, modifier = Modifier.size(14.dp)) },
                modifier = Modifier.height(28.dp)
            )
            AssistChip(
                onClick = onAddMarker,
                label = { Text(s.addMarker, style = MaterialTheme.typography.labelSmall) },
                leadingIcon = { Icon(Icons.Default.BookmarkAdd, null, modifier = Modifier.size(14.dp)) },
                modifier = Modifier.height(28.dp)
            )

            IconButton(onClick = { onZoom(0.8f) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.ZoomOut, s.zoomOut, tint = StudioTextSecondary, modifier = Modifier.size(17.dp))
            }
            IconButton(onClick = { onZoom(1.25f) }, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Default.ZoomIn, s.zoomIn, tint = StudioTextSecondary, modifier = Modifier.size(17.dp))
            }

            var addTrackMenu by remember { mutableStateOf(false) }
            Box {
                AssistChip(
                    onClick = { addTrackMenu = true },
                    label = { Text("+ ${s.addTrack}", style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.height(28.dp)
                )
                DropdownMenu(expanded = addTrackMenu, onDismissRequest = { addTrackMenu = false }) {
                    TrackType.entries.forEach { t ->
                        DropdownMenuItem(
                            text = { Text(t.name) },
                            onClick = { onAddTrack(t); addTrackMenu = false }
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = StudioBorder)

        // Ruler + Tracks Body
        Row(modifier = Modifier.fillMaxSize()) {
            // Left Track Headers Column
            Column(
                modifier = Modifier
                    .width(headerWidth)
                    .fillMaxHeight()
                    .background(StudioPanelElevated)
            ) {
                // Ruler Spacer
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .background(StudioObsidian),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "${project.settings.fps}p",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioCyan
                    )
                }
                Column(modifier = Modifier.verticalScroll(vScroll)) {
                    project.tracks.forEach { track ->
                        TrackHeaderRow(
                            track = track,
                            height = trackHeight,
                            onLock = { onToggleTrackLock(track.id) },
                            onHide = { onToggleTrackHide(track.id) },
                            onMute = { onToggleTrackMute(track.id) }
                        )
                    }
                }
            }

            // Scrollable + Pinch/Wheel Zoomable Timeline Tracks Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoom, _ ->
                            if (zoom != 1f) onZoom(zoom)
                        }
                    }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val ev = awaitPointerEvent()
                                if (ev.type == PointerEventType.Scroll) {
                                    val dy = ev.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                    if (dy != 0f) {
                                        onZoom(if (dy < 0f) 1.12f else 0.89f)
                                    }
                                }
                            }
                        }
                    }
            ) {
                Box(
                    modifier = Modifier
                        .horizontalScroll(hScroll)
                        .width(timelineWidthDp)
                        .fillMaxHeight()
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Time Ruler (Tap or Drag to Scrub Playhead)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                                .background(StudioObsidian)
                                .pointerInput(zoomPxPerSec) {
                                    detectTapGestures { pos ->
                                        onSeek((pos.x / pxPerUs).toLong())
                                    }
                                }
                                .pointerInput(zoomPxPerSec) {
                                    detectDragGestures { change, _ ->
                                        change.consume()
                                        onSeek((change.position.x / pxPerUs).toLong())
                                    }
                                }
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val stepSec = when {
                                    zoomPxPerSec > 140f -> 1
                                    zoomPxPerSec > 60f -> 2
                                    else -> 5
                                }
                                var sec = 0
                                while (sec <= totalSec.toInt()) {
                                    val x = sec * zoomPxPerSec
                                    drawLine(StudioBorder, Offset(x, size.height * 0.45f), Offset(x, size.height), 1.5f)
                                    sec += stepSec
                                }
                                // In / Out Range Bar
                                val inX = (project.inPointUs ?: 0L) * pxPerUs
                                val outX = (project.outPointUs ?: 0L) * pxPerUs
                                if (project.inPointUs != null && project.outPointUs != null && outX > inX) {
                                    drawRect(
                                        StudioCyan.copy(alpha = 0.25f),
                                        topLeft = Offset(inX, 0f),
                                        size = androidx.compose.ui.geometry.Size(outX - inX, 6.dp.toPx())
                                    )
                                }
                                // Beat & User Markers
                                project.markers.forEach { m ->
                                    val mx = m.timeUs * pxPerUs
                                    drawLine(Color(m.colorHex), Offset(mx, 0f), Offset(mx, size.height), strokeWidth = 3f)
                                }
                            }
                            // Timecode labels at major ticks
                            val stepSec = when {
                                zoomPxPerSec > 140f -> 1
                                zoomPxPerSec > 60f -> 2
                                else -> 5
                            }
                            for (sec in 0..totalSec.toInt() step stepSec) {
                                val xDp = with(density) { (sec * zoomPxPerSec).toDp() }
                                Text(
                                    text = "${sec}s",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StudioTextMuted,
                                    modifier = Modifier.offset(x = xDp + 3.dp, y = 2.dp)
                                )
                            }
                        }

                        // Tracks Stack
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(vScroll)
                        ) {
                            val sortedTracks = project.tracks
                            sortedTracks.forEach { track ->
                                val trackClips = project.clips.filter { it.trackId == track.id }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(trackHeight)
                                        .background(if (track.isHidden) StudioObsidian.copy(alpha = 0.6f) else StudioPanelDark)
                                        .border(0.5.dp, StudioBorderSubtle)
                                ) {
                                    trackClips.forEach { clip ->
                                        val asset = clip.assetId?.let { id -> project.assets.firstOrNull { it.id == id } }
                                        TimelineClipBlock(
                                            clip = clip,
                                            asset = asset,
                                            track = track,
                                            pxPerUs = pxPerUs,
                                            trackHeight = trackHeight,
                                            isSelected = clip.id in selectedClipIds,
                                            activeTool = activeTool,
                                            allTracks = sortedTracks,
                                            onSelect = { additive -> onSelectClip(clip.id, additive) },
                                            onSplitAt = { tUs -> onSplitAt(clip.id, tUs) },
                                            onMove = { newStart, newTrack -> onMoveClip(clip.id, newStart, newTrack) },
                                            onTrimStart = { newStart -> onTrimStart(clip.id, newStart) },
                                            onTrimEnd = { newEnd -> onTrimEnd(clip.id, newEnd) },
                                            onDuplicate = onDuplicateClip,
                                            onDelete = onDeleteClip,
                                            onFreezeFrame = onFreezeFrame,
                                            onToggleReverse = onToggleReverse,
                                            onReplay = onReplayClip,
                                            onToggleLink = onToggleLink
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Playhead Line Overlay
                    val playheadPx = (project.playheadUs * pxPerUs).roundToInt()
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(playheadPx - 1, 0) }
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(StudioPlayheadRed)
                    )
                    // Playhead Cap
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(playheadPx - 7, 0) }
                            .size(14.dp, 14.dp)
                            .clip(RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                            .background(StudioPlayheadRed)
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackHeaderRow(
    track: Track,
    height: Dp,
    onLock: () -> Unit,
    onHide: () -> Unit,
    onMute: () -> Unit
) {
    val badgeColor = when (track.type) {
        TrackType.VIDEO -> TrackVideoColor
        TrackType.AUDIO -> TrackAudioColor
        TrackType.TEXT -> TrackTextColor
        TrackType.OVERLAY -> TrackOverlayColor
        TrackType.ADJUSTMENT -> TrackAdjustmentColor
        TrackType.EFFECT -> TrackEffectColor
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .border(0.5.dp, StudioBorderSubtle)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Surface(color = badgeColor, shape = RoundedCornerShape(4.dp)) {
            Text(
                text = track.name,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
            IconButton(onClick = onLock, modifier = Modifier.size(22.dp)) {
                Icon(
                    if (track.isLocked) Icons.Default.Lock else Icons.Outlined.LockOpen,
                    null,
                    tint = if (track.isLocked) StudioAmber else StudioTextMuted,
                    modifier = Modifier.size(13.dp)
                )
            }
            if (track.type == TrackType.AUDIO) {
                IconButton(onClick = onMute, modifier = Modifier.size(22.dp)) {
                    Icon(
                        if (track.isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                        null,
                        tint = if (track.isMuted) StudioPlayheadRed else StudioTextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                }
            } else {
                IconButton(onClick = onHide, modifier = Modifier.size(22.dp)) {
                    Icon(
                        if (track.isHidden) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        null,
                        tint = if (track.isHidden) StudioPlayheadRed else StudioTextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TimelineClipBlock(
    clip: TimelineClip,
    asset: MediaAsset?,
    track: Track,
    pxPerUs: Float,
    trackHeight: Dp,
    isSelected: Boolean,
    activeTool: EditorTool,
    allTracks: List<Track>,
    onSelect: (Boolean) -> Unit,
    onSplitAt: (Long) -> Unit,
    onMove: (Long, String?) -> Unit,
    onTrimStart: (Long) -> Unit,
    onTrimEnd: (Long) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onFreezeFrame: () -> Unit,
    onToggleReverse: () -> Unit,
    onReplay: () -> Unit,
    onToggleLink: () -> Unit
) {
    val s = LocalStrings.current
    val density = LocalDensity.current
    val leftPx = (clip.startTimeUs * pxPerUs).roundToInt()
    val widthPx = (clip.durationUs * pxPerUs).roundToInt().coerceAtLeast(26)
    val widthDp = with(density) { widthPx.toDp() }
    val trackHeightPx = with(density) { trackHeight.toPx() }

    val baseColor = when (clip.type) {
        ClipType.VIDEO -> TrackVideoColor
        ClipType.AUDIO -> TrackAudioColor
        ClipType.TEXT -> TrackTextColor
        ClipType.IMAGE -> TrackOverlayColor
        ClipType.ADJUSTMENT -> TrackAdjustmentColor
        ClipType.EFFECT -> TrackEffectColor
    }

    var contextMenuOpen by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .offset { IntOffset(leftPx, 2) }
            .width(widthDp)
            .height(trackHeight - 4.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(baseColor.copy(alpha = if (track.isLocked) 0.55f else 0.92f))
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) StudioCyan else Color.White.copy(alpha = 0.2f),
                shape = RoundedCornerShape(6.dp)
            )
            .pointerInput(clip.id) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                            onSelect(false)
                            contextMenuOpen = true
                        }
                    }
                }
            }
            .pointerInput(clip.id, activeTool, pxPerUs) {
                detectTapGestures(
                    onTap = { tapOffset ->
                        if (activeTool == EditorTool.RAZOR) {
                            val tapTimeUs = clip.startTimeUs + (tapOffset.x / pxPerUs).toLong()
                            onSplitAt(tapTimeUs)
                        } else {
                            onSelect(false)
                        }
                    },
                    onLongPress = {
                        onSelect(false)
                        contextMenuOpen = true
                    }
                )
            }
            .pointerInput(clip.id, pxPerUs, track.id) {
                var accumX = 0f
                var accumY = 0f
                detectDragGestures(
                    onDragStart = { accumX = 0f; accumY = 0f; onSelect(false) },
                    onDrag = { change, drag ->
                        change.consume()
                        accumX += drag.x
                        accumY += drag.y
                    },
                    onDragEnd = {
                        val deltaUs = (accumX / pxPerUs).toLong()
                        val trackDelta = (accumY / trackHeightPx).roundToInt()
                        val curIdx = allTracks.indexOfFirst { it.id == track.id }
                        val targetTrackId = if (curIdx >= 0 && trackDelta != 0) {
                            allTracks.getOrNull((curIdx + trackDelta).coerceIn(0, allTracks.lastIndex))?.id
                        } else track.id
                        onMove((clip.startTimeUs + deltaUs).coerceAtLeast(0L), targetTrackId)
                    }
                )
            }
            .testTag("timeline_clip_${clip.id}")
    ) {
        // Real PCM Audio Waveform inside Audio or Video clips
        if (asset != null && asset.waveformPeaks.isNotEmpty()) {
            Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 4.dp)) {
                val peaks = asset.waveformPeaks
                val barW = size.width / peaks.size.coerceAtLeast(1)
                peaks.forEachIndexed { idx, amp ->
                    val barH = size.height * amp * 0.75f
                    drawLine(
                        color = StudioEmerald.copy(alpha = 0.55f),
                        start = Offset(idx * barW, size.height),
                        end = Offset(idx * barW, size.height - barH),
                        strokeWidth = maxOf(1.5f, barW * 0.7f)
                    )
                }
            }
        }

        // Clip Name + Badges
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (clip.linkedClipId != null) {
                Icon(Icons.Default.Link, null, tint = StudioCyan, modifier = Modifier.size(11.dp))
            }
            Text(
                text = clip.name,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (clip.velocity.mode == VelocityMode.VELOCITY_CURVE) {
                Text("⚡", style = MaterialTheme.typography.labelSmall)
            } else if (clip.velocity.normalSpeed != 1f) {
                Text("${clip.velocity.normalSpeed}x", style = MaterialTheme.typography.labelSmall, color = StudioAmber)
            }
        }

        // Keyframe diamonds along bottom of clip
        if (clip.keyframes.isNotEmpty()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                clip.keyframes.forEach { kf ->
                    val kx = (kf.timeOffsetUs * pxPerUs).coerceIn(4f, size.width - 4f)
                    val ky = size.height - 7f
                    drawCircle(StudioAmber, radius = 3.5f, center = Offset(kx, ky))
                }
            }
        }

        // Left & Right Trim Handles when Selected
        if (isSelected && !track.isLocked) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(12.dp)
                    .fillMaxHeight()
                    .background(StudioCyan)
                    .pointerInput(clip.id, pxPerUs) {
                        var dragX = 0f
                        detectDragGestures(
                            onDragStart = { dragX = 0f },
                            onDrag = { change, drag -> change.consume(); dragX += drag.x },
                            onDragEnd = { onTrimStart(clip.startTimeUs + (dragX / pxPerUs).toLong()) }
                        )
                    }
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(12.dp)
                    .fillMaxHeight()
                    .background(StudioCyan)
                    .pointerInput(clip.id, pxPerUs) {
                        var dragX = 0f
                        detectDragGestures(
                            onDragStart = { dragX = 0f },
                            onDrag = { change, drag -> change.consume(); dragX += drag.x },
                            onDragEnd = { onTrimEnd(clip.endTimeUs + (dragX / pxPerUs).toLong()) }
                        )
                    }
            )
        }

        DropdownMenu(expanded = contextMenuOpen, onDismissRequest = { contextMenuOpen = false }) {
            DropdownMenuItem(text = { Text(s.duplicate) }, onClick = { contextMenuOpen = false; onDuplicate() })
            DropdownMenuItem(text = { Text(s.freezeFrame) }, onClick = { contextMenuOpen = false; onFreezeFrame() })
            DropdownMenuItem(text = { Text(s.reverse) }, onClick = { contextMenuOpen = false; onToggleReverse() })
            DropdownMenuItem(text = { Text(s.replay) }, onClick = { contextMenuOpen = false; onReplay() })
            DropdownMenuItem(text = { Text(s.linkUnlink) }, onClick = { contextMenuOpen = false; onToggleLink() })
            DropdownMenuItem(text = { Text(s.delete, color = StudioPlayheadRed) }, onClick = { contextMenuOpen = false; onDelete() })
        }
    }
}
