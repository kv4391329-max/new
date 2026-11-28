package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.i18n.LocalStrings
import com.example.model.*
import com.example.ui.components.PreviewMonitor
import com.example.ui.components.TimelinePanel
import com.example.ui.panels.*
import com.example.ui.theme.*
import com.example.viewmodel.EditorViewModel
import com.example.viewmodel.MobileInspectorTab

@Composable
fun MobileEditorScreen(
    vm: EditorViewModel,
    project: VideoProject,
    onBackToHub: () -> Unit
) {
    val s = LocalStrings.current
    val previewBmp by vm.previewBitmap.collectAsState()
    val selectedIds by vm.selectedClipIds.collectAsState()
    val selectedClip by vm.selectedClip.collectAsState()
    val selectedMaskId by vm.selectedMaskId.collectAsState()
    val activeTool by vm.activeTool.collectAsState()
    val snapEnabled by vm.snapEnabled.collectAsState()
    val zoom by vm.timelineZoomPxPerSec.collectAsState()
    val isPlaying by vm.isPlaying.collectAsState()
    val playbackRate by vm.playbackRate.collectAsState()
    val canUndo by vm.canUndo.collectAsState()
    val canRedo by vm.canRedo.collectAsState()
    val mobileTab by vm.mobileTab.collectAsState()
    val velocityPresets by vm.velocityPresets.collectAsState()
    val effectPresets by vm.effectPresets.collectAsState()
    val colorPresets by vm.colorPresets.collectAsState()
    val textPresets by vm.textPresets.collectAsState()
    val isAnalyzingBeats by vm.isAnalyzingBeats.collectAsState()
    val lastBpm by vm.lastDetectedBpm.collectAsState()
    val isListeningSpeech by vm.isListeningSpeech.collectAsState()
    val partialTranscript by vm.partialTranscript.collectAsState()

    BackHandler {
        if (mobileTab != MobileInspectorTab.NONE) vm.setMobileTab(MobileInspectorTab.NONE)
        else onBackToHub()
    }

    Scaffold(
        containerColor = StudioObsidian,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Top Mobile Studio Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .background(StudioPanelDark)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = onBackToHub, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, s.openProject, tint = StudioTextPrimary)
                    }
                    Text(
                        text = project.settings.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = StudioTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = { vm.setWorkspaceMode(WorkspaceMode.DEX) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.DesktopWindows, s.modeDex, tint = StudioTextSecondary, modifier = Modifier.size(18.dp))
                    }
                    TextButton(
                        onClick = vm::toggleLanguage,
                        contentPadding = PaddingValues(horizontal = 6.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text(s.languageCode, style = MaterialTheme.typography.labelSmall, color = StudioCyan)
                    }
                    Button(
                        onClick = { vm.setShowExportDialog(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = Color(0xFF002026)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(34.dp).testTag("mobile_export_btn")
                    ) {
                        Text(s.menuExport, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Preview Monitor
            PreviewMonitor(
                project = project,
                previewBitmap = previewBmp,
                selectedClip = selectedClip,
                selectedMaskId = selectedMaskId,
                activeTool = activeTool,
                isPlaying = isPlaying,
                playbackRate = playbackRate,
                isCompact = true,
                onTogglePlay = vm::togglePlayPause,
                onStepFrame = vm::stepFrame,
                onShuttleReverse = vm::shuttleReverse,
                onShuttleForward = vm::shuttleForward,
                onSeekStart = { vm.seekTo(0L) },
                onSeekEnd = { vm.seekTo(project.totalDurationUs) },
                onTransformSelected = { px, py, zoomDelta, rotDelta ->
                    vm.updateSelectedClip { c ->
                        c.copy(transform = c.transform.copy(
                            posX = px,
                            posY = py,
                            scaleX = (c.transform.scaleX * zoomDelta).coerceIn(0.1f, 5f),
                            scaleY = (c.transform.scaleY * zoomDelta).coerceIn(0.1f, 5f),
                            rotationDeg = c.transform.rotationDeg + rotDelta
                        ))
                    }
                },
                onUpdateMaskPoint = { maskId, ptIdx, nx, ny ->
                    vm.updateSelectedClip { c ->
                        c.copy(masks = c.masks.map { m ->
                            if (m.id == maskId) m.copy(points = m.points.mapIndexed { i, p -> if (i == ptIdx) p.copy(x = nx, y = ny) else p })
                            else m
                        })
                    }
                },
                onUpdateMaskCenter = { maskId, nx, ny ->
                    vm.updateSelectedClip { c ->
                        c.copy(masks = c.masks.map { m -> if (m.id == maskId) m.copy(posX = nx, posY = ny) else m })
                    }
                },
                onUpdateCrop = { crop -> vm.updateSelectedClip { it.copy(crop = crop) } },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(if (mobileTab == MobileInspectorTab.NONE) 0.44f else 0.30f)
            )

            // Timeline Area
            TimelinePanel(
                project = project,
                selectedClipIds = selectedIds,
                activeTool = activeTool,
                snapEnabled = snapEnabled,
                zoomPxPerSec = zoom,
                canUndo = canUndo,
                canRedo = canRedo,
                onSeek = vm::seekTo,
                onSelectClip = vm::selectClip,
                onSplitAt = vm::splitClipAt,
                onSplitPlayhead = vm::splitSelectedOrAtPlayhead,
                onMoveClip = vm::moveClip,
                onTrimStart = vm::trimClipStart,
                onTrimEnd = vm::trimClipEnd,
                onDuplicateClip = vm::duplicateSelected,
                onDeleteClip = vm::deleteSelected,
                onFreezeFrame = vm::freezeFrameSelected,
                onToggleReverse = vm::toggleReverseSelected,
                onReplayClip = vm::replaySelected,
                onToggleLink = vm::toggleLinkSelected,
                onZoom = vm::zoomTimeline,
                onToggleSnap = vm::toggleSnap,
                onAddMarker = { vm.addMarkerAtPlayhead() },
                onUndo = vm::undo,
                onRedo = vm::redo,
                onAddTrack = vm::addTrack,
                onToggleTrackLock = vm::toggleTrackLock,
                onToggleTrackHide = vm::toggleTrackHide,
                onToggleTrackMute = vm::toggleTrackMute,
                onSetTool = vm::setActiveTool,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(if (mobileTab == MobileInspectorTab.NONE) 0.56f else 0.30f)
            )

            // Expandable Bottom Inspector Panel (Velocity, Keyframes, Effects, Mask, Color, Audio, Text, Media, Transform)
            AnimatedVisibility(
                visible = mobileTab != MobileInspectorTab.NONE,
                modifier = Modifier.weight(0.40f)
            ) {
                Surface(
                    color = StudioPanelDark,
                    border = BorderStroke(1.dp, StudioBorder),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(StudioPanelElevated)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = mobileTabTitle(mobileTab, s),
                                style = MaterialTheme.typography.titleSmall,
                                color = StudioCyan
                            )
                            IconButton(onClick = { vm.setMobileTab(MobileInspectorTab.NONE) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.KeyboardArrowDown, s.close, tint = StudioTextSecondary)
                            }
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            MobileInspectorContent(
                                tab = mobileTab,
                                vm = vm,
                                project = project,
                                selectedClip = selectedClip,
                                selectedMaskId = selectedMaskId,
                                activeTool = activeTool,
                                velocityPresets = velocityPresets,
                                effectPresets = effectPresets,
                                colorPresets = colorPresets,
                                textPresets = textPresets,
                                isAnalyzingBeats = isAnalyzingBeats,
                                lastBpm = lastBpm,
                                isListeningSpeech = isListeningSpeech,
                                partialTranscript = partialTranscript
                            )
                        }
                    }
                }
            }

            // CapCut-style Scrollable Bottom Pro Action Bar
            MobileToolBar(
                activeTab = mobileTab,
                onSelectTab = vm::setMobileTab
            )
        }
    }
}

@Composable
private fun MobileToolBar(
    activeTab: MobileInspectorTab,
    onSelectTab: (MobileInspectorTab) -> Unit
) {
    val s = LocalStrings.current
    val items = listOf(
        Triple(MobileInspectorTab.MEDIA, Icons.Default.AddPhotoAlternate, s.mediaBrowser),
        Triple(MobileInspectorTab.EDIT, Icons.Default.ContentCut, s.menuClip),
        Triple(MobileInspectorTab.SPEED, Icons.Default.Speed, s.speedControl),
        Triple(MobileInspectorTab.KEYFRAMES, Icons.Default.Diamond, s.keyframesTitle),
        Triple(MobileInspectorTab.EFFECTS, Icons.Default.AutoAwesome, s.effectsPanel),
        Triple(MobileInspectorTab.MASK, Icons.Default.BlurCircular, s.maskTitle),
        Triple(MobileInspectorTab.COLOR, Icons.Default.Palette, s.colorTitle),
        Triple(MobileInspectorTab.AUDIO, Icons.Default.GraphicEq, s.audioTitle),
        Triple(MobileInspectorTab.TEXT, Icons.Default.Title, s.textTitle),
        Triple(MobileInspectorTab.TRANSFORM, Icons.Default.Transform, s.transformTitle)
    )
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .background(StudioPanelElevated)
            .border(0.5.dp, StudioBorder)
            .padding(vertical = 4.dp, horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items(items) { (tab, icon, label) ->
            val selected = activeTab == tab
            Column(
                modifier = Modifier
                    .widthIn(min = 62.dp)
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(icon, label, tint = if (selected) StudioCyan else StudioTextSecondary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.height(2.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = if (selected) StudioCyan else StudioTextSecondary, maxLines = 1)
            }
        }
    }
}

@Composable
private fun MobileInspectorContent(
    tab: MobileInspectorTab,
    vm: EditorViewModel,
    project: VideoProject,
    selectedClip: TimelineClip?,
    selectedMaskId: String?,
    activeTool: EditorTool,
    velocityPresets: List<UserVelocityPreset>,
    effectPresets: List<UserEffectPreset>,
    colorPresets: List<UserColorPreset>,
    textPresets: List<UserTextPreset>,
    isAnalyzingBeats: Boolean,
    lastBpm: Int?,
    isListeningSpeech: Boolean,
    partialTranscript: String
) {
    val s = LocalStrings.current
    when (tab) {
        MobileInspectorTab.MEDIA -> MediaBrowserPanel(
            project = project,
            hasSelectedClip = selectedClip != null,
            onImportVisual = { vm.importVisualUris(it) },
            onImportAudio = { vm.importAudioUris(it) },
            onImportLut = vm::importCubeLutUri,
            onImportFont = vm::importFontUri,
            onAddAssetToTimeline = vm::addAssetToTimeline,
            onReplaceSelectedWithAsset = vm::replaceSelectedClipAsset,
            onRenameAsset = vm::renameAsset,
            onDuplicateAsset = vm::duplicateAsset,
            onDeleteAsset = vm::deleteAsset,
            onAddSolidMatte = vm::addSolidColorMatteClip,
            onAddAdjustmentLayer = { vm.addAdjustmentOrEffectLayer(false) },
            onAddEffectLayer = { vm.addAdjustmentOrEffectLayer(true) },
            modifier = Modifier.fillMaxSize()
        )
        MobileInspectorTab.EDIT -> {
            if (selectedClip == null) {
                Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    Text(s.noClipSelected, color = StudioTextMuted)
                }
            } else {
                LazyRow(
                    modifier = Modifier.fillMaxSize().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item { AssistChip(onClick = vm::splitSelectedOrAtPlayhead, label = { Text(s.split) }) }
                    item { AssistChip(onClick = vm::duplicateSelected, label = { Text(s.duplicate) }) }
                    item { AssistChip(onClick = vm::freezeFrameSelected, label = { Text(s.freezeFrame) }) }
                    item { AssistChip(onClick = vm::toggleReverseSelected, label = { Text(s.reverse) }) }
                    item { AssistChip(onClick = vm::replaySelected, label = { Text(s.replay) }) }
                    item { AssistChip(onClick = vm::toggleLinkSelected, label = { Text(s.linkUnlink) }) }
                    item { AssistChip(onClick = vm::deleteSelected, label = { Text(s.delete, color = StudioPlayheadRed) }) }
                }
            }
        }
        MobileInspectorTab.SPEED -> selectedClip?.let {
            VelocityEditorPanel(it, velocityPresets, vm::applyVelocityConfig, vm::saveUserVelocityPreset)
        } ?: EmptyClipPrompt(s.noClipSelected)
        MobileInspectorTab.KEYFRAMES -> selectedClip?.let {
            KeyframeGraphPanel(
                project = project,
                clip = it,
                onAddOrUpdateKeyframe = vm::addOrUpdateKeyframeAtPlayhead,
                onDeleteKeyframe = vm::deleteKeyframe,
                onCopyKeyframes = vm::copyClipKeyframes,
                onPasteKeyframes = vm::pasteClipKeyframes,
                onUpdateInterpolation = vm::updateKeyframeInterpolation,
                onShiftSelectedKeyframes = { ids, delta -> vm.updateSelectedClip { c -> com.example.engine.AnimationEngine.shiftKeyframes(c, ids, delta) } }
            )
        } ?: EmptyClipPrompt(s.noClipSelected)
        MobileInspectorTab.EFFECTS -> EffectsPanel(
            clip = selectedClip,
            userPresets = effectPresets,
            onAddEffect = vm::addEffectToSelected,
            onUpdateEffect = vm::updateEffect,
            onRemoveEffect = vm::removeEffect,
            onCopyEffects = vm::copyEffects,
            onPasteEffects = vm::pasteEffects,
            onSaveUserPreset = vm::saveUserEffectPreset
        )
        MobileInspectorTab.MASK -> selectedClip?.let {
            MaskPanel(
                clip = it,
                selectedMaskId = selectedMaskId,
                isEditingOnPreview = activeTool == EditorTool.MASK_EDIT,
                onSelectMask = vm::selectMask,
                onAddMask = vm::addMaskToSelected,
                onUpdateMask = vm::updateMask,
                onRemoveMask = vm::removeMask,
                onToggleEditOnPreview = {
                    vm.setActiveTool(if (activeTool == EditorTool.MASK_EDIT) EditorTool.SELECT else EditorTool.MASK_EDIT)
                }
            )
        } ?: EmptyClipPrompt(s.noClipSelected)
        MobileInspectorTab.COLOR -> selectedClip?.let {
            ColorGradingPanel(
                project = project,
                clip = it,
                userPresets = colorPresets,
                onUpdateGrading = { g -> vm.updateSelectedClip { c -> c.copy(colorGrading = g) } },
                onImportLut = vm::importCubeLutUri,
                onSaveUserPreset = vm::saveUserColorPreset
            )
        } ?: EmptyClipPrompt(s.noClipSelected)
        MobileInspectorTab.AUDIO -> selectedClip?.let {
            AudioAndBeatsPanel(
                clip = it,
                isAnalyzingBeats = isAnalyzingBeats,
                detectedBpm = lastBpm,
                onUpdateAudio = { a -> vm.updateSelectedClip { c -> c.copy(audioConfig = a) } },
                onRunBeatDetection = vm::runBeatDetectionOnSelected
            )
        } ?: EmptyClipPrompt(s.noClipSelected)
        MobileInspectorTab.TEXT, MobileInspectorTab.CAPTIONS -> TextAndCaptionsPanel(
            project = project,
            selectedClip = selectedClip,
            userTextPresets = textPresets,
            isListeningSpeech = isListeningSpeech,
            partialTranscript = partialTranscript,
            onAddTextClip = vm::addTextClip,
            onUpdateTextClip = { st, an -> vm.updateSelectedClip { c -> c.copy(textStyle = st, textAnimation = an) } },
            onSaveTextPreset = vm::saveUserTextPreset,
            onStartSpeechRecognition = vm::startSpeechToCaptions,
            onGenerateCaptions = vm::generateCaptionsFromText
        )
        MobileInspectorTab.TRANSFORM -> selectedClip?.let {
            TransformAndOverlayPanel(
                clip = it,
                isCropEditingOnPreview = activeTool == EditorTool.CROP_EDIT,
                onUpdateClip = { updated -> vm.updateSelectedClip { updated } },
                onToggleCropOnPreview = {
                    vm.setActiveTool(if (activeTool == EditorTool.CROP_EDIT) EditorTool.SELECT else EditorTool.CROP_EDIT)
                }
            )
        } ?: EmptyClipPrompt(s.noClipSelected)
        MobileInspectorTab.NONE -> Unit
    }
}

@Composable
private fun EmptyClipPrompt(msg: String) {
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Text(msg, style = MaterialTheme.typography.bodySmall, color = StudioTextMuted)
    }
}

private fun mobileTabTitle(tab: MobileInspectorTab, s: com.example.i18n.AppStrings): String = when (tab) {
    MobileInspectorTab.MEDIA -> s.mediaBrowser
    MobileInspectorTab.EDIT -> s.menuClip
    MobileInspectorTab.SPEED -> s.speedControl
    MobileInspectorTab.KEYFRAMES -> s.keyframesTitle
    MobileInspectorTab.EFFECTS -> s.effectsPanel
    MobileInspectorTab.MASK -> s.maskTitle
    MobileInspectorTab.COLOR -> s.colorTitle
    MobileInspectorTab.AUDIO -> s.audioTitle
    MobileInspectorTab.TEXT -> s.textTitle
    MobileInspectorTab.TRANSFORM -> s.transformTitle
    MobileInspectorTab.CAPTIONS -> s.autoCaptions
    MobileInspectorTab.NONE -> ""
}
