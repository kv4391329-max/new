package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.engine.AnimationEngine
import com.example.i18n.LocalStrings
import com.example.model.*
import com.example.ui.components.PreviewMonitor
import com.example.ui.components.TimelinePanel
import com.example.ui.panels.*
import com.example.ui.theme.*
import com.example.viewmodel.DeXRightTab
import com.example.viewmodel.EditorViewModel

@Composable
fun DeXEditorScreen(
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
    val rightTab by vm.dexRightTab.collectAsState()
    val activeLayout by vm.activeLayout.collectAsState()
    val savedLayouts by vm.workspaceLayouts.collectAsState()
    val velocityPresets by vm.velocityPresets.collectAsState()
    val effectPresets by vm.effectPresets.collectAsState()
    val colorPresets by vm.colorPresets.collectAsState()
    val textPresets by vm.textPresets.collectAsState()
    val isAnalyzingBeats by vm.isAnalyzingBeats.collectAsState()
    val lastBpm by vm.lastDetectedBpm.collectAsState()
    val isListeningSpeech by vm.isListeningSpeech.collectAsState()
    val partialTranscript by vm.partialTranscript.collectAsState()

    var leftWeight by remember(activeLayout) { mutableStateOf(activeLayout.leftPanelWeight.coerceIn(0.15f, 0.35f)) }
    var rightWeight by remember(activeLayout) { mutableStateOf(activeLayout.rightPanelWeight.coerceIn(0.18f, 0.40f)) }
    var timelineFrac by remember(activeLayout) { mutableStateOf(activeLayout.timelineHeightFraction.coerceIn(0.24f, 0.55f)) }
    var showLeftPanel by remember(activeLayout) { mutableStateOf(activeLayout.showMediaBrowser) }
    var showRightPanel by remember(activeLayout) { mutableStateOf(activeLayout.showPropertiesPanel) }
    var showSaveLayoutDialog by remember { mutableStateOf(false) }
    var layoutNameInput by remember { mutableStateOf("") }

    BackHandler { onBackToHub() }

    Scaffold(
        containerColor = StudioObsidian,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Premiere Pro Desktop Top Menu Bar
            DeXTopMenuBar(
                projectName = project.settings.name,
                showLeftPanel = showLeftPanel,
                showRightPanel = showRightPanel,
                savedLayouts = savedLayouts,
                onNewProject = { vm.setShowNewProjectDialog(true) },
                onOpenHub = onBackToHub,
                onSaveProject = vm::saveProjectNow,
                onExport = { vm.setShowExportDialog(true) },
                onUndo = vm::undo,
                onRedo = vm::redo,
                onCopy = vm::copySelectedClips,
                onPaste = vm::pasteClipsAtPlayhead,
                onCut = vm::cutSelectedClips,
                onSelectAll = vm::selectAllClips,
                onToggleLeft = { showLeftPanel = !showLeftPanel },
                onToggleRight = { showRightPanel = !showRightPanel },
                onSaveLayout = { showSaveLayoutDialog = true },
                onApplyLayout = vm::applyLayout,
                onSplit = vm::splitSelectedOrAtPlayhead,
                onDuplicate = vm::duplicateSelected,
                onFreezeFrame = vm::freezeFrameSelected,
                onReverse = vm::toggleReverseSelected,
                onReplay = vm::replaySelected,
                onLinkUnlink = vm::toggleLinkSelected,
                onAddTrack = vm::addTrack,
                onAddMarker = { vm.addMarkerAtPlayhead() },
                onOpenEffects = { showRightPanel = true; vm.setDexRightTab(DeXRightTab.EFFECTS) },
                onOpenAudio = { showRightPanel = true; vm.setDexRightTab(DeXRightTab.AUDIO) },
                onDetectBeats = vm::runBeatDetectionOnSelected,
                onAddText = { vm.addTextClip("KinoCut Pro"); showRightPanel = true; vm.setDexRightTab(DeXRightTab.TEXT) },
                onShowShortcuts = { vm.setShowShortcutsDialog(true) },
                onToggleLanguage = vm::toggleLanguage,
                onSwitchToMobile = { vm.setWorkspaceMode(WorkspaceMode.MOBILE) }
            )

            HorizontalDivider(color = StudioBorder)

            // Central 3-Pane Desktop Area (Left: Media/Project | Center: Preview | Right: Inspector)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f - timelineFrac)
            ) {
                if (showLeftPanel) {
                    Column(
                        modifier = Modifier
                            .weight(leftWeight)
                            .fillMaxHeight()
                            .background(StudioPanelDark)
                    ) {
                        PanelTitleHeader(title = "${s.mediaBrowser} / ${s.projectPanel}", onHide = { showLeftPanel = false })
                        MediaBrowserPanel(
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
                            modifier = Modifier.weight(1f).fillMaxWidth()
                        )
                    }
                    // Resizable Left Splitter Handle
                    VerticalSplitter { dxFrac -> leftWeight = (leftWeight + dxFrac).coerceIn(0.15f, 0.35f) }
                }

                // Center Preview Monitor
                val centerWeight = (1f - (if (showLeftPanel) leftWeight else 0f) - (if (showRightPanel) rightWeight else 0f)).coerceAtLeast(0.3f)
                Column(
                    modifier = Modifier
                        .weight(centerWeight)
                        .fillMaxHeight()
                ) {
                    PreviewMonitor(
                        project = project,
                        previewBitmap = previewBmp,
                        selectedClip = selectedClip,
                        selectedMaskId = selectedMaskId,
                        activeTool = activeTool,
                        isPlaying = isPlaying,
                        playbackRate = playbackRate,
                        isCompact = false,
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
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (showRightPanel) {
                    // Resizable Right Splitter Handle
                    VerticalSplitter { dxFrac -> rightWeight = (rightWeight - dxFrac).coerceIn(0.18f, 0.42f) }

                    Column(
                        modifier = Modifier
                            .weight(rightWeight)
                            .fillMaxHeight()
                            .background(StudioPanelDark)
                    ) {
                        PanelTitleHeader(title = "${s.propertiesPanel} / ${s.effectsPanel}", onHide = { showRightPanel = false })
                        // Inspector Category Tabs
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(StudioPanelElevated)
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            DeXRightTab.entries.forEach { tab ->
                                val label = when (tab) {
                                    DeXRightTab.PROPERTIES -> s.transformTitle
                                    DeXRightTab.EFFECTS -> s.effectsPanel
                                    DeXRightTab.COLOR -> s.colorTitle
                                    DeXRightTab.SPEED -> s.speedControl
                                    DeXRightTab.KEYFRAMES -> s.keyframesTitle
                                    DeXRightTab.MASK -> s.maskTitle
                                    DeXRightTab.AUDIO -> s.audioTitle
                                    DeXRightTab.TEXT -> s.textTitle
                                }
                                FilterChip(
                                    selected = rightTab == tab,
                                    onClick = { vm.setDexRightTab(tab) },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                                    modifier = Modifier.height(28.dp)
                                )
                            }
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            when (rightTab) {
                                DeXRightTab.PROPERTIES -> selectedClip?.let {
                                    TransformAndOverlayPanel(
                                        clip = it,
                                        isCropEditingOnPreview = activeTool == EditorTool.CROP_EDIT,
                                        onUpdateClip = { upd -> vm.updateSelectedClip { upd } },
                                        onToggleCropOnPreview = {
                                            vm.setActiveTool(if (activeTool == EditorTool.CROP_EDIT) EditorTool.SELECT else EditorTool.CROP_EDIT)
                                        }
                                    )
                                } ?: EmptyPanelHint(s.noClipSelected)
                                DeXRightTab.EFFECTS -> EffectsPanel(
                                    clip = selectedClip,
                                    userPresets = effectPresets,
                                    onAddEffect = vm::addEffectToSelected,
                                    onUpdateEffect = vm::updateEffect,
                                    onRemoveEffect = vm::removeEffect,
                                    onCopyEffects = vm::copyEffects,
                                    onPasteEffects = vm::pasteEffects,
                                    onSaveUserPreset = vm::saveUserEffectPreset
                                )
                                DeXRightTab.COLOR -> selectedClip?.let {
                                    ColorGradingPanel(
                                        project = project,
                                        clip = it,
                                        userPresets = colorPresets,
                                        onUpdateGrading = { g -> vm.updateSelectedClip { c -> c.copy(colorGrading = g) } },
                                        onImportLut = vm::importCubeLutUri,
                                        onSaveUserPreset = vm::saveUserColorPreset
                                    )
                                } ?: EmptyPanelHint(s.noClipSelected)
                                DeXRightTab.SPEED -> selectedClip?.let {
                                    VelocityEditorPanel(it, velocityPresets, vm::applyVelocityConfig, vm::saveUserVelocityPreset)
                                } ?: EmptyPanelHint(s.noClipSelected)
                                DeXRightTab.KEYFRAMES -> selectedClip?.let {
                                    KeyframeGraphPanel(
                                        project = project,
                                        clip = it,
                                        onAddOrUpdateKeyframe = vm::addOrUpdateKeyframeAtPlayhead,
                                        onDeleteKeyframe = vm::deleteKeyframe,
                                        onCopyKeyframes = vm::copyClipKeyframes,
                                        onPasteKeyframes = vm::pasteClipKeyframes,
                                        onUpdateInterpolation = vm::updateKeyframeInterpolation,
                                        onShiftSelectedKeyframes = { ids, d -> vm.updateSelectedClip { c -> AnimationEngine.shiftKeyframes(c, ids, d) } }
                                    )
                                } ?: EmptyPanelHint(s.noClipSelected)
                                DeXRightTab.MASK -> selectedClip?.let {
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
                                } ?: EmptyPanelHint(s.noClipSelected)
                                DeXRightTab.AUDIO -> selectedClip?.let {
                                    AudioAndBeatsPanel(
                                        clip = it,
                                        isAnalyzingBeats = isAnalyzingBeats,
                                        detectedBpm = lastBpm,
                                        onUpdateAudio = { a -> vm.updateSelectedClip { c -> c.copy(audioConfig = a) } },
                                        onRunBeatDetection = vm::runBeatDetectionOnSelected
                                    )
                                } ?: EmptyPanelHint(s.noClipSelected)
                                DeXRightTab.TEXT -> TextAndCaptionsPanel(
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
                            }
                        }
                    }
                }
            }

            // Horizontal Resizable Divider between Central Workspace and Bottom Timeline
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .background(StudioBorder)
                    .pointerInput(Unit) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            timelineFrac = (timelineFrac - (drag.y / 900f)).coerceIn(0.24f, 0.56f)
                        }
                    }
            )

            // Bottom Full-Width Multi-Track Timeline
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
                    .weight(timelineFrac)
            )
        }
    }

    if (showSaveLayoutDialog) {
        AlertDialog(
            onDismissRequest = { showSaveLayoutDialog = false },
            title = { Text(s.saveLayout) },
            text = { OutlinedTextField(value = layoutNameInput, onValueChange = { layoutNameInput = it }, singleLine = true) },
            confirmButton = {
                Button(onClick = {
                    if (layoutNameInput.isNotBlank()) {
                        vm.saveLayout(
                            WorkspaceLayout(
                                name = layoutNameInput.trim(),
                                leftPanelWeight = leftWeight,
                                rightPanelWeight = rightWeight,
                                timelineHeightFraction = timelineFrac,
                                showMediaBrowser = showLeftPanel,
                                showPropertiesPanel = showRightPanel
                            )
                        )
                    }
                    showSaveLayoutDialog = false
                }) { Text(s.save) }
            },
            dismissButton = { TextButton(onClick = { showSaveLayoutDialog = false }) { Text(s.cancel) } }
        )
    }
}

@Composable
private fun DeXTopMenuBar(
    projectName: String,
    showLeftPanel: Boolean,
    showRightPanel: Boolean,
    savedLayouts: List<WorkspaceLayout>,
    onNewProject: () -> Unit,
    onOpenHub: () -> Unit,
    onSaveProject: () -> Unit,
    onExport: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onCut: () -> Unit,
    onSelectAll: () -> Unit,
    onToggleLeft: () -> Unit,
    onToggleRight: () -> Unit,
    onSaveLayout: () -> Unit,
    onApplyLayout: (WorkspaceLayout) -> Unit,
    onSplit: () -> Unit,
    onDuplicate: () -> Unit,
    onFreezeFrame: () -> Unit,
    onReverse: () -> Unit,
    onReplay: () -> Unit,
    onLinkUnlink: () -> Unit,
    onAddTrack: (TrackType) -> Unit,
    onAddMarker: () -> Unit,
    onOpenEffects: () -> Unit,
    onOpenAudio: () -> Unit,
    onDetectBeats: () -> Unit,
    onAddText: () -> Unit,
    onShowShortcuts: () -> Unit,
    onToggleLanguage: () -> Unit,
    onSwitchToMobile: () -> Unit
) {
    val s = LocalStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(38.dp)
            .background(StudioPanelDark)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Surface(color = StudioCyan.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
            Text(
                text = "KinoCut DeX",
                style = MaterialTheme.typography.labelSmall,
                color = StudioCyan,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        Spacer(Modifier.width(6.dp))

        // File
        MenuDropdown(s.menuFile) { close ->
            DropdownMenuItem(text = { Text("${s.newProject} (Ctrl+N)") }, onClick = { close(); onNewProject() })
            DropdownMenuItem(text = { Text("${s.openProject} (Ctrl+O)") }, onClick = { close(); onOpenHub() })
            DropdownMenuItem(text = { Text("${s.save} (Ctrl+S)") }, onClick = { close(); onSaveProject() })
            DropdownMenuItem(text = { Text("${s.menuExport} (Ctrl+E)") }, onClick = { close(); onExport() })
        }
        // Edit
        MenuDropdown(s.menuEdit) { close ->
            DropdownMenuItem(text = { Text("${s.undo} (Ctrl+Z)") }, onClick = { close(); onUndo() })
            DropdownMenuItem(text = { Text("${s.redo} (Ctrl+Shift+Z)") }, onClick = { close(); onRedo() })
            DropdownMenuItem(text = { Text("Cut (Ctrl+X)") }, onClick = { close(); onCut() })
            DropdownMenuItem(text = { Text("Copy (Ctrl+C)") }, onClick = { close(); onCopy() })
            DropdownMenuItem(text = { Text("Paste (Ctrl+V)") }, onClick = { close(); onPaste() })
            DropdownMenuItem(text = { Text("Select All (Ctrl+A)") }, onClick = { close(); onSelectAll() })
        }
        // View
        MenuDropdown(s.menuView) { close ->
            DropdownMenuItem(text = { Text((if (showLeftPanel) "✓ " else "") + s.mediaBrowser) }, onClick = { close(); onToggleLeft() })
            DropdownMenuItem(text = { Text((if (showRightPanel) "✓ " else "") + s.propertiesPanel) }, onClick = { close(); onToggleRight() })
            DropdownMenuItem(text = { Text(s.saveLayout) }, onClick = { close(); onSaveLayout() })
            savedLayouts.forEach { layout ->
                DropdownMenuItem(text = { Text("↳ ${layout.name}") }, onClick = { close(); onApplyLayout(layout) })
            }
            DropdownMenuItem(text = { Text(s.modeMobile) }, onClick = { close(); onSwitchToMobile() })
        }
        // Clip
        MenuDropdown(s.menuClip) { close ->
            DropdownMenuItem(text = { Text("${s.split} (S)") }, onClick = { close(); onSplit() })
            DropdownMenuItem(text = { Text(s.duplicate) }, onClick = { close(); onDuplicate() })
            DropdownMenuItem(text = { Text(s.freezeFrame) }, onClick = { close(); onFreezeFrame() })
            DropdownMenuItem(text = { Text(s.reverse) }, onClick = { close(); onReverse() })
            DropdownMenuItem(text = { Text(s.replay) }, onClick = { close(); onReplay() })
            DropdownMenuItem(text = { Text(s.linkUnlink) }, onClick = { close(); onLinkUnlink() })
        }
        // Sequence
        MenuDropdown(s.menuSequence) { close ->
            DropdownMenuItem(text = { Text("${s.addMarker} (M)") }, onClick = { close(); onAddMarker() })
            DropdownMenuItem(text = { Text("+ Video Track") }, onClick = { close(); onAddTrack(TrackType.VIDEO) })
            DropdownMenuItem(text = { Text("+ Audio Track") }, onClick = { close(); onAddTrack(TrackType.AUDIO) })
            DropdownMenuItem(text = { Text("+ Text Track") }, onClick = { close(); onAddTrack(TrackType.TEXT) })
            DropdownMenuItem(text = { Text("+ Overlay Track") }, onClick = { close(); onAddTrack(TrackType.OVERLAY) })
        }
        // Effects
        MenuButton(s.menuEffects, onOpenEffects)
        // Audio
        MenuDropdown(s.menuAudio) { close ->
            DropdownMenuItem(text = { Text(s.audioTitle) }, onClick = { close(); onOpenAudio() })
            DropdownMenuItem(text = { Text(s.detectBeats) }, onClick = { close(); onDetectBeats() })
        }
        // Text
        MenuButton(s.menuText, onAddText)
        // Export
        MenuButton(s.menuExport, onExport, highlight = true)
        // Settings
        MenuDropdown(s.menuSettings) { close ->
            DropdownMenuItem(text = { Text(s.keyboardShortcuts) }, onClick = { close(); onShowShortcuts() })
            DropdownMenuItem(text = { Text("${s.switchLanguage} (${s.languageCode})") }, onClick = { close(); onToggleLanguage() })
        }

        Spacer(Modifier.weight(1f))
        Text(projectName, style = MaterialTheme.typography.labelSmall, color = StudioTextMuted, modifier = Modifier.padding(horizontal = 8.dp))
    }
}

@Composable
private fun MenuDropdown(title: String, content: @Composable ColumnScope.(close: () -> Unit) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(
            onClick = { expanded = true },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            modifier = Modifier.height(32.dp)
        ) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = StudioTextPrimary)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            content { expanded = false }
        }
    }
}

@Composable
private fun MenuButton(title: String, onClick: () -> Unit, highlight: Boolean = false) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
        modifier = Modifier.height(32.dp)
    ) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = if (highlight) StudioCyan else StudioTextPrimary)
    }
}

@Composable
private fun PanelTitleHeader(title: String, onHide: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(30.dp)
            .background(StudioPanelElevated)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = StudioTextSecondary)
        IconButton(onClick = onHide, modifier = Modifier.size(22.dp)) {
            Icon(Icons.Default.Close, null, tint = StudioTextMuted, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun VerticalSplitter(onDragDeltaFraction: (Float) -> Unit) {
    Box(
        modifier = Modifier
            .width(6.dp)
            .fillMaxHeight()
            .background(StudioBorder)
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    onDragDeltaFraction(drag.x / 1200f)
                }
            }
    )
}

@Composable
private fun EmptyPanelHint(msg: String) {
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Text(msg, style = MaterialTheme.typography.bodySmall, color = StudioTextMuted)
    }
}
