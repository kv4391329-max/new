package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.speech.SpeechRecognizer
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import com.example.engine.*
import com.example.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.File
import java.util.UUID

enum class MobileInspectorTab {
    NONE, MEDIA, EDIT, SPEED, KEYFRAMES, EFFECTS, MASK, COLOR, AUDIO, TEXT, TRANSFORM, CAPTIONS
}

enum class DeXRightTab {
    PROPERTIES, EFFECTS, COLOR, SPEED, KEYFRAMES, MASK, AUDIO, TEXT
}

class EditorViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getInstance(application)
    val projectRepo = ProjectRepository(db.projectDao(), db.presetDao())
    val settingsRepo = SettingsRepository(application)
    val mediaManager = MediaManager(application)
    val exportEngine = ExportEngine(application, mediaManager)
    private val playbackController = VideoPlaybackController(application)
    private val undoRedo = UndoRedoManager()

    // Global App Settings
    val language: StateFlow<AppLanguage> = settingsRepo.languageFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppLanguage.RU)

    val workspaceMode: StateFlow<WorkspaceMode> = settingsRepo.workspaceModeFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, WorkspaceMode.AUTO)

    val shortcuts: StateFlow<List<ShortcutBinding>> = settingsRepo.shortcutsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsRepository.defaultShortcuts())

    val activeLayout: StateFlow<WorkspaceLayout> = settingsRepo.activeLayoutFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, WorkspaceLayout(name = "Premiere Pro Default"))

    val projectSummaries: StateFlow<List<ProjectSummary>> = projectRepo.projectsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val velocityPresets: StateFlow<List<UserVelocityPreset>> = projectRepo.velocityPresetsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val effectPresets: StateFlow<List<UserEffectPreset>> = projectRepo.effectPresetsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val colorPresets: StateFlow<List<UserColorPreset>> = projectRepo.colorPresetsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val textPresets: StateFlow<List<UserTextPreset>> = projectRepo.textPresetsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val workspaceLayouts: StateFlow<List<WorkspaceLayout>> = projectRepo.workspaceLayoutsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val lastProjectId: StateFlow<String?> = settingsRepo.lastProjectIdFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // Active Editor State (Shared across Mobile & Samsung DeX)
    private val _project = MutableStateFlow<VideoProject?>(null)
    val project: StateFlow<VideoProject?> = _project.asStateFlow()

    private val _selectedClipIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedClipIds: StateFlow<Set<String>> = _selectedClipIds.asStateFlow()

    private val _selectedMaskId = MutableStateFlow<String?>(null)
    val selectedMaskId: StateFlow<String?> = _selectedMaskId.asStateFlow()

    private val _activeTool = MutableStateFlow(EditorTool.SELECT)
    val activeTool: StateFlow<EditorTool> = _activeTool.asStateFlow()

    private val _snapEnabled = MutableStateFlow(true)
    val snapEnabled: StateFlow<Boolean> = _snapEnabled.asStateFlow()

    private val _timelineZoomPxPerSec = MutableStateFlow(64f)
    val timelineZoomPxPerSec: StateFlow<Float> = _timelineZoomPxPerSec.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _playbackRate = MutableStateFlow(1f)
    val playbackRate: StateFlow<Float> = _playbackRate.asStateFlow()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val _mobileTab = MutableStateFlow(MobileInspectorTab.NONE)
    val mobileTab: StateFlow<MobileInspectorTab> = _mobileTab.asStateFlow()

    private val _dexRightTab = MutableStateFlow(DeXRightTab.PROPERTIES)
    val dexRightTab: StateFlow<DeXRightTab> = _dexRightTab.asStateFlow()

    private val _previewBitmap = MutableStateFlow<Bitmap?>(null)
    val previewBitmap: StateFlow<Bitmap?> = _previewBitmap.asStateFlow()

    private val _exportState = MutableStateFlow<ExportResultState>(ExportResultState.Idle)
    val exportState: StateFlow<ExportResultState> = _exportState.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isAnalyzingBeats = MutableStateFlow(false)
    val isAnalyzingBeats: StateFlow<Boolean> = _isAnalyzingBeats.asStateFlow()

    private val _lastDetectedBpm = MutableStateFlow<Int?>(null)
    val lastDetectedBpm: StateFlow<Int?> = _lastDetectedBpm.asStateFlow()

    private val _isListeningSpeech = MutableStateFlow(false)
    val isListeningSpeech: StateFlow<Boolean> = _isListeningSpeech.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    // UI Modal triggers (so Keyboard shortcuts Ctrl+N / Ctrl+O / Ctrl+E work everywhere)
    private val _showNewProjectDialog = MutableStateFlow(false)
    val showNewProjectDialog: StateFlow<Boolean> = _showNewProjectDialog.asStateFlow()

    private val _showExportDialog = MutableStateFlow(false)
    val showExportDialog: StateFlow<Boolean> = _showExportDialog.asStateFlow()

    private val _showShortcutsDialog = MutableStateFlow(false)
    val showShortcutsDialog: StateFlow<Boolean> = _showShortcutsDialog.asStateFlow()

    // Clipboards
    private var copiedClips: List<TimelineClip> = emptyList()
    private var copiedKeyframes: List<Keyframe> = emptyList()
    private var copiedEffects: List<EffectInstance> = emptyList()
    private var speechRecognizer: SpeechRecognizer? = null

    private var autoSaveJob: Job? = null
    private var playbackJob: Job? = null
    private var previewRenderJob: Job? = null
    private var exportJob: Job? = null

    val selectedClip: StateFlow<TimelineClip?> = combine(_project, _selectedClipIds) { proj, ids ->
        val firstId = ids.firstOrNull() ?: return@combine null
        proj?.clips?.firstOrNull { it.id == firstId }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun toggleLanguage() {
        viewModelScope.launch {
            val next = if (language.value == AppLanguage.RU) AppLanguage.EN else AppLanguage.RU
            settingsRepo.setLanguage(next)
        }
    }

    fun setWorkspaceMode(mode: WorkspaceMode) {
        viewModelScope.launch { settingsRepo.setWorkspaceMode(mode) }
    }

    fun setShowNewProjectDialog(show: Boolean) { _showNewProjectDialog.value = show }
    fun setShowExportDialog(show: Boolean) { _showExportDialog.value = show }
    fun setShowShortcutsDialog(show: Boolean) { _showShortcutsDialog.value = show }
    fun clearStatusBanner() { _statusBanner.value = null }
    fun setMobileTab(tab: MobileInspectorTab) {
        _mobileTab.value = if (_mobileTab.value == tab) MobileInspectorTab.NONE else tab
    }
    fun setDexRightTab(tab: DeXRightTab) { _dexRightTab.value = tab }
    fun setActiveTool(tool: EditorTool) { _activeTool.value = tool }
    fun toggleSnap() { _snapEnabled.value = !_snapEnabled.value }
    fun selectMask(maskId: String?) { _selectedMaskId.value = maskId }

    // ---------------- PROJECT MANAGEMENT ----------------

    fun createAndOpenProject(settings: ProjectSettings, onOpened: () -> Unit = {}) {
        viewModelScope.launch {
            val created = projectRepo.createProject(settings)
            openProjectInternal(created)
            _showNewProjectDialog.value = false
            onOpened()
        }
    }

    fun openProject(id: String, onOpened: () -> Unit = {}) {
        viewModelScope.launch {
            val loaded = projectRepo.loadProject(id) ?: return@launch
            openProjectInternal(loaded)
            onOpened()
        }
    }

    fun restoreLastSession(onOpened: () -> Unit = {}) {
        viewModelScope.launch {
            val id = lastProjectId.value
            val loaded = (if (id != null) projectRepo.loadProject(id) else null)
                ?: projectRepo.loadMostRecentProject()
                ?: return@launch
            openProjectInternal(loaded)
            onOpened()
        }
    }

    private suspend fun openProjectInternal(proj: VideoProject) {
        pausePlayback()
        undoRedo.clear()
        _canUndo.value = false
        _canRedo.value = false
        _selectedClipIds.value = emptySet()
        _selectedMaskId.value = null
        _project.value = proj
        settingsRepo.setLastProjectId(proj.id)
        schedulePreviewRender()
    }

    fun closeProjectToHub() {
        pausePlayback()
        playbackController.releaseAll()
        _project.value?.let { current ->
            viewModelScope.launch { projectRepo.saveProject(current) }
        }
        _project.value = null
    }

    fun saveProjectNow() {
        val current = _project.value ?: return
        viewModelScope.launch {
            projectRepo.saveProject(current)
            _statusBanner.value = if (language.value == AppLanguage.RU) "Проект сохранён" else "Project saved"
        }
    }

    fun renameProject(id: String, newName: String) {
        viewModelScope.launch {
            projectRepo.renameProject(id, newName)
            if (_project.value?.id == id) {
                _project.value = _project.value?.let { it.copy(settings = it.settings.copy(name = newName)) }
            }
        }
    }

    fun duplicateProject(id: String) {
        viewModelScope.launch {
            val suffix = if (language.value == AppLanguage.RU) "Копия" else "Copy"
            projectRepo.duplicateProject(id, suffix)
        }
    }

    fun deleteProject(id: String) {
        viewModelScope.launch {
            projectRepo.deleteProject(id)
            if (lastProjectId.value == id) settingsRepo.setLastProjectId(null)
        }
    }

    // ---------------- CORE MUTATION + UNDO/REDO + AUTOSAVE ----------------

    private fun updateProject(recordUndo: Boolean = true, transform: (VideoProject) -> VideoProject) {
        val current = _project.value ?: return
        val next = transform(current)
        if (next == current) return
        if (recordUndo) {
            undoRedo.pushState(current)
            _canUndo.value = undoRedo.canUndo
            _canRedo.value = undoRedo.canRedo
        }
        _project.value = next
        scheduleAutoSave(next)
        schedulePreviewRender()
    }

    fun undo() {
        val current = _project.value ?: return
        val prev = undoRedo.undo(current) ?: return
        _project.value = prev
        _canUndo.value = undoRedo.canUndo
        _canRedo.value = undoRedo.canRedo
        scheduleAutoSave(prev)
        schedulePreviewRender()
    }

    fun redo() {
        val current = _project.value ?: return
        val next = undoRedo.redo(current) ?: return
        _project.value = next
        _canUndo.value = undoRedo.canUndo
        _canRedo.value = undoRedo.canRedo
        scheduleAutoSave(next)
        schedulePreviewRender()
    }

    private fun scheduleAutoSave(proj: VideoProject) {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(650L)
            projectRepo.saveProject(proj)
        }
    }

    // ---------------- PLAYBACK & PREVIEW ----------------

    fun togglePlayPause() {
        if (_isPlaying.value) pausePlayback() else startPlayback(1f)
    }

    fun startPlayback(rate: Float = 1f) {
        val proj = _project.value ?: return
        if (proj.playheadUs >= proj.totalDurationUs && rate > 0f) {
            seekTo(0L)
        }
        _playbackRate.value = rate
        _isPlaying.value = true
        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            var lastTickNs = System.nanoTime()
            val fps = proj.settings.fps.coerceIn(24, 120)
            val tickMs = (1000L / fps.coerceAtMost(30)).coerceAtLeast(16L)
            while (_isPlaying.value) {
                val p = _project.value ?: break
                val nowNs = System.nanoTime()
                val deltaUs = ((nowNs - lastTickNs) / 1000L).coerceIn(1_000L, 100_000L)
                lastTickNs = nowNs
                val nextUs = (p.playheadUs + (deltaUs * _playbackRate.value).toLong())
                if (nextUs >= p.totalDurationUs && _playbackRate.value > 0f) {
                    _project.value = p.copy(playheadUs = p.totalDurationUs)
                    pausePlayback()
                    break
                } else if (nextUs <= 0L && _playbackRate.value < 0f) {
                    _project.value = p.copy(playheadUs = 0L)
                    pausePlayback()
                    break
                } else {
                    _project.value = p.copy(playheadUs = nextUs)
                }
                playbackController.syncAudioPlayback(p, nextUs, true, _playbackRate.value)
                renderFrameImmediate(p, nextUs, preview = true)
                delay(tickMs)
            }
        }
    }

    fun pausePlayback() {
        _isPlaying.value = false
        playbackJob?.cancel()
        _project.value?.let { playbackController.syncAudioPlayback(it, it.playheadUs, false, 1f) }
    }

    fun shuttleReverse() {
        val next = when {
            !_isPlaying.value || _playbackRate.value > 0f -> -1f
            _playbackRate.value == -1f -> -2f
            else -> -4f
        }
        startPlayback(next)
    }

    fun shuttleForward() {
        val next = when {
            !_isPlaying.value || _playbackRate.value < 0f -> 1f
            _playbackRate.value == 1f -> 2f
            else -> 4f
        }
        startPlayback(next)
    }

    fun seekTo(timeUs: Long) {
        val proj = _project.value ?: return
        val clamped = timeUs.coerceIn(0L, proj.totalDurationUs)
        _project.value = proj.copy(playheadUs = clamped)
        if (!_isPlaying.value) {
            schedulePreviewRender()
        }
    }

    fun stepFrame(deltaFrames: Int) {
        pausePlayback()
        val proj = _project.value ?: return
        val frameUs = TimelineEngine.frameDurationUs(proj.settings.fps)
        seekTo(proj.playheadUs + deltaFrames * frameUs)
    }

    private fun schedulePreviewRender() {
        val proj = _project.value ?: return
        previewRenderJob?.cancel()
        previewRenderJob = viewModelScope.launch {
            renderFrameImmediate(proj, proj.playheadUs, preview = true)
        }
    }

    private suspend fun renderFrameImmediate(proj: VideoProject, timeUs: Long, preview: Boolean) =
        withContext(Dispatchers.Default) {
            val aspect = proj.settings.widthPx.toFloat() / proj.settings.heightPx.coerceAtLeast(1).toFloat()
            val targetH = if (preview) 540 else proj.settings.heightPx
            val targetW = ((targetH * aspect).toInt()).coerceIn(180, 1280)
            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val frameCache = HashMap<String, Bitmap?>()
            RenderingCompositor.renderProjectFrame(
                project = proj,
                playheadUs = timeUs,
                outWidth = targetW,
                outHeight = targetH,
                frameProvider = { asset, srcUs ->
                    val bucket = "${asset.id}_${srcUs / 33_333L}"
                    if (frameCache.containsKey(bucket)) frameCache[bucket]
                    else {
                        val fetched = runBlocking { mediaManager.getVideoFrameAt(asset, srcUs, 640) }
                        frameCache[bucket] = fetched
                        fetched
                    }
                },
                targetCanvas = canvas
            )
            _previewBitmap.value = bmp
        }

    // ---------------- MEDIA BROWSER ----------------

    fun importVisualUris(uris: List<Uri>, autoAddToTimeline: Boolean = true) {
        viewModelScope.launch {
            val imported = uris.mapNotNull { mediaManager.importVisualMedia(it) }
            if (imported.isEmpty()) return@launch
            updateProject { proj ->
                var next = proj.copy(assets = proj.assets + imported)
                if (autoAddToTimeline) {
                    imported.forEach { asset ->
                        val (p, clip) = TimelineEngine.addMediaToTimeline(next, asset, next.playheadUs)
                        next = p
                        _selectedClipIds.value = setOf(clip.id)
                    }
                }
                next
            }
        }
    }

    fun importAudioUris(uris: List<Uri>, autoAddToTimeline: Boolean = true) {
        viewModelScope.launch {
            val imported = uris.mapNotNull { mediaManager.importAudioMedia(it) }
            if (imported.isEmpty()) return@launch
            updateProject { proj ->
                var next = proj.copy(assets = proj.assets + imported)
                if (autoAddToTimeline) {
                    imported.forEach { asset ->
                        val (p, clip) = TimelineEngine.addMediaToTimeline(next, asset, next.playheadUs)
                        next = p
                        _selectedClipIds.value = setOf(clip.id)
                    }
                }
                next
            }
        }
    }

    fun importCubeLutUri(uri: Uri) {
        viewModelScope.launch {
            val lut = mediaManager.importCubeLut(uri) ?: return@launch
            updateProject { proj ->
                proj.copy(customLuts = proj.customLuts + lut)
            }
            // Also apply to selected clip immediately for instant feedback
            selectedClip.value?.let { clip ->
                updateSelectedClip { it.copy(colorGrading = it.colorGrading.copy(activeLutId = lut.id)) }
            }
        }
    }

    fun importFontUri(uri: Uri) {
        viewModelScope.launch {
            val fontPath = mediaManager.importFontFile(uri) ?: return@launch
            updateProject { proj ->
                proj.copy(customFontPaths = proj.customFontPaths + fontPath)
            }
            selectedClip.value?.takeIf { it.type == ClipType.TEXT }?.let {
                updateSelectedClip { clip ->
                    clip.copy(textStyle = clip.textStyle?.copy(customFontPath = fontPath, fontName = File(fontPath).nameWithoutExtension))
                }
            }
        }
    }

    fun addAssetToTimeline(asset: MediaAsset) {
        updateProject { proj ->
            val (next, clip) = TimelineEngine.addMediaToTimeline(proj, asset, proj.playheadUs)
            _selectedClipIds.value = setOf(clip.id)
            next
        }
    }

    fun addSolidColorMatteClip() {
        updateProject { proj ->
            val (p, track) = TimelineEngine.findOrCreateTrackFor(proj, ClipType.VIDEO)
            val clip = TimelineClip(
                trackId = track.id,
                name = if (language.value == AppLanguage.RU) "Подложка" else "Color Matte",
                type = ClipType.VIDEO,
                startTimeUs = p.playheadUs,
                durationUs = 4_000_000L,
                sourceDurationUs = 4_000_000L
            )
            _selectedClipIds.value = setOf(clip.id)
            p.copy(clips = p.clips + clip)
        }
    }

    fun addAdjustmentOrEffectLayer(isEffectLayer: Boolean) {
        updateProject { proj ->
            val clipType = if (isEffectLayer) ClipType.EFFECT else ClipType.ADJUSTMENT
            val (p, track) = TimelineEngine.findOrCreateTrackFor(proj, clipType)
            val clip = TimelineClip(
                trackId = track.id,
                name = if (isEffectLayer) "FX Layer" else "Adjustment",
                type = clipType,
                startTimeUs = p.playheadUs,
                durationUs = 4_000_000L,
                sourceDurationUs = 4_000_000L,
                effects = if (isEffectLayer) listOf(EffectInstance(type = EffectType.GLOW, intensity = 0.65f)) else emptyList()
            )
            _selectedClipIds.value = setOf(clip.id)
            p.copy(clips = p.clips + clip)
        }
    }

    fun renameAsset(assetId: String, newName: String) {
        updateProject { proj ->
            proj.copy(assets = proj.assets.map { if (it.id == assetId) it.copy(name = newName) else it })
        }
    }

    fun duplicateAsset(asset: MediaAsset) {
        updateProject { proj ->
            val dup = asset.copy(id = UUID.randomUUID().toString(), name = "${asset.name} (Copy)")
            proj.copy(assets = proj.assets + dup)
        }
    }

    fun deleteAsset(assetId: String) {
        updateProject { proj ->
            proj.copy(assets = proj.assets.filterNot { it.id == assetId })
        }
    }

    fun replaceSelectedClipAsset(newAsset: MediaAsset) {
        val clipId = _selectedClipIds.value.firstOrNull() ?: return
        updateProject { proj ->
            proj.copy(clips = proj.clips.map { c ->
                if (c.id == clipId) c.copy(assetId = newAsset.id, name = newAsset.name, sourceStartUs = 0L, sourceDurationUs = newAsset.durationUs)
                else c
            })
        }
    }

    // ---------------- TIMELINE ACTIONS ----------------

    fun selectClip(clipId: String, additive: Boolean = false) {
        _selectedClipIds.value = if (additive) {
            val cur = _selectedClipIds.value
            if (clipId in cur) cur - clipId else cur + clipId
        } else {
            setOf(clipId)
        }
        _selectedMaskId.value = _project.value?.clips?.firstOrNull { it.id == clipId }?.masks?.firstOrNull()?.id
    }

    fun selectAllClips() {
        val proj = _project.value ?: return
        _selectedClipIds.value = proj.clips.map { it.id }.toSet()
    }

    fun splitSelectedOrAtPlayhead() {
        val proj = _project.value ?: return
        val targets = if (_selectedClipIds.value.isNotEmpty()) {
            proj.clips.filter { it.id in _selectedClipIds.value && proj.playheadUs in (it.startTimeUs + 100_000L)..(it.endTimeUs - 100_000L) }
        } else {
            proj.clips.filter { proj.playheadUs in (it.startTimeUs + 100_000L)..(it.endTimeUs - 100_000L) }
        }
        if (targets.isEmpty()) return
        updateProject { p ->
            var next = p
            targets.forEach { next = TimelineEngine.splitClipAt(next, it.id, p.playheadUs) }
            next
        }
    }

    fun splitClipAt(clipId: String, timeUs: Long) {
        updateProject { TimelineEngine.splitClipAt(it, clipId, timeUs) }
    }

    fun trimClipStart(clipId: String, newStartUs: Long) {
        updateProject(recordUndo = true) { TimelineEngine.trimClipStart(it, clipId, newStartUs, _snapEnabled.value) }
    }

    fun trimClipEnd(clipId: String, newEndUs: Long) {
        updateProject(recordUndo = true) { TimelineEngine.trimClipEnd(it, clipId, newEndUs, _snapEnabled.value) }
    }

    fun moveClip(clipId: String, newStartUs: Long, newTrackId: String? = null) {
        updateProject(recordUndo = true) { TimelineEngine.moveClip(it, clipId, newStartUs, newTrackId, _snapEnabled.value) }
    }

    fun duplicateSelected() {
        val id = _selectedClipIds.value.firstOrNull() ?: return
        updateProject { proj ->
            val (next, dup) = TimelineEngine.duplicateClip(proj, id)
            if (dup != null) _selectedClipIds.value = setOf(dup.id)
            next
        }
    }

    fun deleteSelected() {
        if (_selectedClipIds.value.isEmpty()) return
        val toDelete = _selectedClipIds.value
        updateProject { TimelineEngine.deleteClips(it, toDelete) }
        _selectedClipIds.value = emptySet()
    }

    fun copySelectedClips() {
        val proj = _project.value ?: return
        copiedClips = proj.clips.filter { it.id in _selectedClipIds.value }
    }

    fun cutSelectedClips() {
        copySelectedClips()
        deleteSelected()
    }

    fun pasteClipsAtPlayhead() {
        if (copiedClips.isEmpty()) return
        updateProject { proj ->
            val minStart = copiedClips.minOf { it.startTimeUs }
            val pasted = copiedClips.map { c ->
                c.copy(
                    id = UUID.randomUUID().toString(),
                    startTimeUs = (proj.playheadUs + (c.startTimeUs - minStart)).coerceAtLeast(0L),
                    linkedClipId = null
                )
            }
            _selectedClipIds.value = pasted.map { it.id }.toSet()
            proj.copy(clips = proj.clips + pasted)
        }
    }

    fun toggleLinkSelected() {
        val id = _selectedClipIds.value.firstOrNull() ?: return
        updateProject { TimelineEngine.toggleLinkAudioVideo(it, id) }
    }

    fun freezeFrameSelected() {
        val id = _selectedClipIds.value.firstOrNull() ?: return
        updateProject { proj ->
            val (next, freeze) = TimelineEngine.createFreezeFrame(proj, id, proj.playheadUs)
            if (freeze != null) _selectedClipIds.value = setOf(freeze.id)
            next
        }
    }

    fun toggleReverseSelected() {
        updateSelectedClip { it.copy(isReversed = !it.isReversed) }
    }

    fun replaySelected() {
        val id = _selectedClipIds.value.firstOrNull() ?: return
        updateProject { proj ->
            val (next, rep) = TimelineEngine.createReplayClip(proj, id)
            if (rep != null) _selectedClipIds.value = setOf(rep.id)
            next
        }
    }

    fun addTrack(type: TrackType) {
        updateProject { proj ->
            val num = proj.tracks.count { it.type == type } + 1
            val prefix = when (type) {
                TrackType.VIDEO -> "V"
                TrackType.AUDIO -> "A"
                TrackType.TEXT -> "T"
                TrackType.OVERLAY -> "O"
                TrackType.ADJUSTMENT -> "ADJ"
                TrackType.EFFECT -> "FX"
            }
            val newTrack = Track(name = "$prefix$num", type = type, index = proj.tracks.size)
            proj.copy(tracks = proj.tracks + newTrack)
        }
    }

    fun toggleTrackLock(trackId: String) {
        updateProject { proj -> proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(isLocked = !it.isLocked) else it }) }
    }

    fun toggleTrackHide(trackId: String) {
        updateProject { proj -> proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(isHidden = !it.isHidden) else it }) }
    }

    fun toggleTrackMute(trackId: String) {
        updateProject { proj -> proj.copy(tracks = proj.tracks.map { if (it.id == trackId) it.copy(isMuted = !it.isMuted) else it }) }
    }

    fun zoomTimeline(factor: Float) {
        _timelineZoomPxPerSec.value = (_timelineZoomPxPerSec.value * factor).coerceIn(16f, 360f)
    }

    fun addMarkerAtPlayhead(label: String = "") {
        updateProject { proj ->
            val m = Marker(timeUs = proj.playheadUs, label = label.ifBlank { "M${proj.markers.size + 1}" })
            proj.copy(markers = (proj.markers + m).sortedBy { it.timeUs })
        }
    }

    fun removeMarker(markerId: String) {
        updateProject { proj -> proj.copy(markers = proj.markers.filterNot { it.id == markerId }) }
    }

    fun setInPoint() {
        updateProject { proj -> proj.copy(inPointUs = proj.playheadUs) }
    }

    fun setOutPoint() {
        updateProject { proj -> proj.copy(outPointUs = proj.playheadUs) }
    }

    // ---------------- SELECTED CLIP MUTATIONS ----------------

    fun updateSelectedClip(transform: (TimelineClip) -> TimelineClip) {
        val id = _selectedClipIds.value.firstOrNull() ?: return
        updateProject { proj ->
            proj.copy(clips = proj.clips.map { if (it.id == id) transform(it) else it })
        }
    }

    // Speed & Velocity
    fun applyVelocityConfig(config: VelocityConfig) {
        val clip = selectedClip.value ?: return
        val newDur = VelocityEngine.computeOutputDurationUs(clip.sourceDurationUs, config)
        updateProject { proj ->
            proj.copy(clips = proj.clips.map { c ->
                when {
                    c.id == clip.id -> c.copy(velocity = config, durationUs = newDur)
                    clip.linkedClipId != null && c.id == clip.linkedClipId -> c.copy(velocity = config, durationUs = newDur)
                    else -> c
                }
            })
        }
    }

    fun saveUserVelocityPreset(name: String) {
        val clip = selectedClip.value ?: return
        viewModelScope.launch {
            projectRepo.saveVelocityPreset(UserVelocityPreset(name = name, points = clip.velocity.points))
        }
    }

    // Keyframes
    fun addOrUpdateKeyframeAtPlayhead(property: AnimatableProperty, value: Float, interpolation: KeyframeInterpolation = KeyframeInterpolation.EASE_IN_OUT) {
        val proj = _project.value ?: return
        val clip = selectedClip.value ?: return
        val localUs = (proj.playheadUs - clip.startTimeUs).coerceIn(0L, clip.durationUs)
        updateSelectedClip { AnimationEngine.upsertKeyframe(it, property, localUs, value, interpolation) }
    }

    fun deleteKeyframe(keyframeId: String) {
        updateSelectedClip { c -> c.copy(keyframes = c.keyframes.filterNot { it.id == keyframeId }) }
    }

    fun copyClipKeyframes() {
        copiedKeyframes = selectedClip.value?.keyframes.orEmpty()
    }

    fun pasteClipKeyframes() {
        if (copiedKeyframes.isEmpty()) return
        updateSelectedClip { c ->
            val cloned = copiedKeyframes.map { it.copy(id = UUID.randomUUID().toString(), timeOffsetUs = it.timeOffsetUs.coerceIn(0L, c.durationUs)) }
            c.copy(keyframes = (c.keyframes + cloned).sortedBy { it.timeOffsetUs })
        }
    }

    fun updateKeyframeInterpolation(keyframeId: String, interp: KeyframeInterpolation, cp1x: Float, cp1y: Float, cp2x: Float, cp2y: Float) {
        updateSelectedClip { c ->
            c.copy(keyframes = c.keyframes.map { k ->
                if (k.id == keyframeId) k.copy(interpolation = interp, cp1x = cp1x, cp1y = cp1y, cp2x = cp2x, cp2y = cp2y) else k
            })
        }
    }

    // Effects
    fun addEffectToSelected(type: EffectType) {
        val proj = _project.value ?: return
        val clip = selectedClip.value
        if (clip == null) {
            // Auto-create an FX layer if nothing selected!
            updateProject { p ->
                val (wp, track) = TimelineEngine.findOrCreateTrackFor(p, ClipType.EFFECT)
                val fxClip = TimelineClip(
                    trackId = track.id,
                    name = type.name,
                    type = ClipType.EFFECT,
                    startTimeUs = wp.playheadUs,
                    durationUs = 2_000_000L,
                    sourceDurationUs = 2_000_000L,
                    effects = listOf(EffectInstance(type = type))
                )
                _selectedClipIds.value = setOf(fxClip.id)
                wp.copy(clips = wp.clips + fxClip)
            }
            return
        }
        val localOffset = (proj.playheadUs - clip.startTimeUs).coerceIn(0L, (clip.durationUs - 300_000L).coerceAtLeast(0L))
        val fx = EffectInstance(
            type = type,
            startOffsetUs = if (type.category == EffectCategory.LIGHT || type.category == EffectCategory.TRANSITION) localOffset else 0L,
            durationUs = if (type == EffectType.FLASH || type == EffectType.WHITE_FLASH || type == EffectType.BLACK_FLASH) 450_000L else 700_000L
        )
        updateSelectedClip { it.copy(effects = it.effects + fx) }
    }

    fun updateEffect(effect: EffectInstance) {
        updateSelectedClip { c -> c.copy(effects = c.effects.map { if (it.id == effect.id) effect else it }) }
    }

    fun removeEffect(effectId: String) {
        updateSelectedClip { c -> c.copy(effects = c.effects.filterNot { it.id == effectId }) }
    }

    fun copyEffects() {
        copiedEffects = selectedClip.value?.effects.orEmpty()
    }

    fun pasteEffects() {
        if (copiedEffects.isEmpty()) return
        updateSelectedClip { c -> c.copy(effects = c.effects + copiedEffects.map { it.copy(id = UUID.randomUUID().toString()) }) }
    }

    fun saveUserEffectPreset(name: String) {
        val fx = selectedClip.value?.effects.orEmpty()
        if (fx.isEmpty()) return
        viewModelScope.launch { projectRepo.saveEffectPreset(UserEffectPreset(name = name, effects = fx)) }
    }

    // Masks
    fun addMaskToSelected(type: MaskType) {
        val newMask = MaskShape(
            name = "${type.name.lowercase().replaceFirstChar { it.uppercase() }} Mask",
            type = type,
            points = MaskShape.defaultPointsFor(type)
        )
        updateSelectedClip { it.copy(masks = it.masks + newMask) }
        _selectedMaskId.value = newMask.id
    }

    fun updateMask(mask: MaskShape) {
        updateSelectedClip { c -> c.copy(masks = c.masks.map { if (it.id == mask.id) mask else it }) }
    }

    fun removeMask(maskId: String) {
        updateSelectedClip { c -> c.copy(masks = c.masks.filterNot { it.id == maskId }) }
        if (_selectedMaskId.value == maskId) _selectedMaskId.value = null
    }

    // Color
    fun saveUserColorPreset(name: String) {
        val grading = selectedClip.value?.colorGrading ?: return
        viewModelScope.launch { projectRepo.saveColorPreset(UserColorPreset(name = name, grading = grading)) }
    }

    // Audio & Beats Detection
    fun runBeatDetectionOnSelected() {
        val proj = _project.value ?: return
        val clip = selectedClip.value
        val asset = clip?.assetId?.let { id -> proj.assets.firstOrNull { it.id == id } }
            ?: proj.assets.firstOrNull { it.type == MediaType.AUDIO || it.type == MediaType.VIDEO }
            ?: return
        val clipStart = clip?.startTimeUs ?: 0L

        viewModelScope.launch {
            _isAnalyzingBeats.value = true
            val result = mediaManager.detectBeats(asset)
            _lastDetectedBpm.value = result.bpm
            val beatMarkers = result.beatTimesUs.mapIndexed { idx, tUs ->
                Marker(
                    timeUs = clipStart + tUs,
                    label = "♩${idx + 1}",
                    colorHex = 0xFFFFB020,
                    isBeatMarker = true
                )
            }
            updateProject { p ->
                val kept = p.markers.filterNot { it.isBeatMarker }
                p.copy(markers = (kept + beatMarkers).sortedBy { it.timeUs })
            }
            _isAnalyzingBeats.value = false
        }
    }

    // Text & Auto Captions
    fun addTextClip(initialText: String = "KinoCut Pro") {
        updateProject { proj ->
            val (p, track) = TimelineEngine.findOrCreateTrackFor(proj, ClipType.TEXT)
            val clip = TimelineClip(
                trackId = track.id,
                name = initialText.take(20),
                type = ClipType.TEXT,
                startTimeUs = p.playheadUs,
                durationUs = 4_000_000L,
                sourceDurationUs = 4_000_000L,
                textStyle = TextStyleConfig(text = initialText),
                textAnimation = TextAnimationConfig()
            )
            _selectedClipIds.value = setOf(clip.id)
            p.copy(clips = p.clips + clip)
        }
    }

    fun saveUserTextPreset(name: String) {
        val clip = selectedClip.value ?: return
        val style = clip.textStyle ?: return
        val anim = clip.textAnimation ?: TextAnimationConfig()
        viewModelScope.launch { projectRepo.saveTextPreset(UserTextPreset(name = name, style = style, animation = anim)) }
    }

    fun startSpeechToCaptions() {
        if (_isListeningSpeech.value) {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
            speechRecognizer = null
            _isListeningSpeech.value = false
            return
        }
        _partialTranscript.value = ""
        _isListeningSpeech.value = true
        speechRecognizer = AutoCaptionEngine.startDictation(
            context = getApplication(),
            languageCode = language.value.name,
            onPartial = { _partialTranscript.value = it },
            onResult = { finalTxt ->
                _partialTranscript.value = finalTxt
                _isListeningSpeech.value = false
                generateCaptionsFromText(finalTxt, splitByWord = true)
            },
            onError = { err ->
                _isListeningSpeech.value = false
                _statusBanner.value = err
            }
        )
    }

    fun generateCaptionsFromText(transcript: String, splitByWord: Boolean) {
        val proj = _project.value ?: return
        updateProject { p ->
            val (wp, textTrack) = TimelineEngine.findOrCreateTrackFor(p, ClipType.TEXT)
            val (segs, clips) = AutoCaptionEngine.generateTimedCaptions(
                transcript = transcript,
                startTimeUs = wp.playheadUs,
                totalDurationUs = 5_000_000L,
                trackId = textTrack.id,
                splitByWord = splitByWord
            )
            wp.copy(
                clips = wp.clips + clips,
                subtitles = wp.subtitles + segs
            )
        }
    }

    // Export
    fun startExport(settings: ExportSettings) {
        val proj = _project.value ?: return
        pausePlayback()
        exportJob?.cancel()
        exportJob = viewModelScope.launch {
            _exportState.value = ExportResultState.Running(0f)
            val res = exportEngine.exportProject(proj, settings) { progress ->
                _exportState.value = ExportResultState.Running(progress)
            }
            _exportState.value = res
        }
    }

    fun cancelExport() {
        exportEngine.cancel()
        exportJob?.cancel()
        _exportState.value = ExportResultState.Cancelled
    }

    fun resetExportState() {
        _exportState.value = ExportResultState.Idle
    }

    // DeX Layouts & Shortcuts
    fun saveLayout(layout: WorkspaceLayout) {
        viewModelScope.launch {
            settingsRepo.saveActiveLayout(layout)
            projectRepo.saveWorkspaceLayout(layout)
        }
    }

    fun applyLayout(layout: WorkspaceLayout) {
        viewModelScope.launch { settingsRepo.saveActiveLayout(layout) }
    }

    fun updateShortcut(binding: ShortcutBinding) {
        viewModelScope.launch {
            val updated = shortcuts.value.map { if (it.action == binding.action) binding else it }
            settingsRepo.saveShortcuts(updated)
        }
    }

    fun resetShortcutsToDefault() {
        viewModelScope.launch { settingsRepo.saveShortcuts(SettingsRepository.defaultShortcuts()) }
    }

    fun dispatchShortcutAction(action: ShortcutAction) {
        when (action) {
            ShortcutAction.PLAY_PAUSE -> togglePlayPause()
            ShortcutAction.UNDO -> undo()
            ShortcutAction.REDO -> redo()
            ShortcutAction.COPY -> copySelectedClips()
            ShortcutAction.PASTE -> pasteClipsAtPlayhead()
            ShortcutAction.CUT -> cutSelectedClips()
            ShortcutAction.SELECT_ALL -> selectAllClips()
            ShortcutAction.DELETE_SELECTED -> deleteSelected()
            ShortcutAction.SPLIT_AT_PLAYHEAD -> splitSelectedOrAtPlayhead()
            ShortcutAction.TOOL_SELECT -> setActiveTool(EditorTool.SELECT)
            ShortcutAction.TOOL_RAZOR -> setActiveTool(EditorTool.RAZOR)
            ShortcutAction.ADD_MARKER -> addMarkerAtPlayhead()
            ShortcutAction.MARK_IN -> setInPoint()
            ShortcutAction.MARK_OUT -> setOutPoint()
            ShortcutAction.REVERSE_PLAY -> shuttleReverse()
            ShortcutAction.PAUSE_KEY -> pausePlayback()
            ShortcutAction.FORWARD_PLAY -> shuttleForward()
            ShortcutAction.ZOOM_IN -> zoomTimeline(1.25f)
            ShortcutAction.ZOOM_OUT -> zoomTimeline(0.8f)
            ShortcutAction.GO_START -> seekTo(0L)
            ShortcutAction.GO_END -> _project.value?.let { seekTo(it.totalDurationUs) }
            ShortcutAction.PREV_FRAME -> stepFrame(-1)
            ShortcutAction.NEXT_FRAME -> stepFrame(1)
            ShortcutAction.SAVE_PROJECT -> saveProjectNow()
            ShortcutAction.NEW_PROJECT -> _showNewProjectDialog.value = true
            ShortcutAction.OPEN_PROJECT -> closeProjectToHub()
            ShortcutAction.EXPORT_PROJECT -> _showExportDialog.value = true
        }
    }

    override fun onCleared() {
        super.onCleared()
        playbackController.releaseAll()
        speechRecognizer?.destroy()
    }
}
