package com.example.model

import kotlinx.serialization.Serializable
import java.util.UUID

enum class AppLanguage { RU, EN }

enum class WorkspaceMode { AUTO, MOBILE, DEX }

enum class AspectRatioPreset(val label: String, val widthRatio: Int, val heightRatio: Int) {
    RATIO_16_9("16:9", 16, 9),
    RATIO_9_16("9:16", 9, 16),
    RATIO_1_1("1:1", 1, 1),
    RATIO_4_3("4:3", 4, 3),
    RATIO_3_4("3:4", 3, 4),
    RATIO_2_1("2:1", 2, 1),
    RATIO_5_8("5:8", 5, 8),
    RATIO_235_1("2.35:1", 235, 100),
    CUSTOM("Custom", 16, 9)
}

enum class ResolutionPreset(val label: String, val shortSide: Int) {
    HD_720P("720p", 720),
    FHD_1080P("1080p", 1080),
    QHD_1440P("1440p", 1440),
    UHD_4K("4K", 2160),
    CUSTOM("Custom", 1080)
}

enum class BackgroundMode { BLACK, TRANSPARENT, COLOR }

@Serializable
data class ProjectSettings(
    val name: String = "Новый проект",
    val aspectRatio: AspectRatioPreset = AspectRatioPreset.RATIO_9_16,
    val resolutionPreset: ResolutionPreset = ResolutionPreset.FHD_1080P,
    val widthPx: Int = 1080,
    val heightPx: Int = 1920,
    val fps: Int = 60,
    val backgroundMode: BackgroundMode = BackgroundMode.BLACK,
    val backgroundColorHex: Long = 0xFF000000
) {
    companion object {
        fun computeDimensions(
            aspect: AspectRatioPreset,
            resPreset: ResolutionPreset,
            customW: Int,
            customH: Int
        ): Pair<Int, Int> {
            if (resPreset == ResolutionPreset.CUSTOM || aspect == AspectRatioPreset.CUSTOM) {
                val w = (customW.coerceIn(240, 4096) / 2) * 2
                val h = (customH.coerceIn(240, 4096) / 2) * 2
                return w to h
            }
            val shortSide = resPreset.shortSide
            val wr = aspect.widthRatio.toDouble()
            val hr = aspect.heightRatio.toDouble()
            val (rawW, rawH) = if (wr >= hr) {
                val h = shortSide
                val w = (h * (wr / hr)).toInt()
                w to h
            } else {
                val w = shortSide
                val h = (w * (hr / wr)).toInt()
                w to h
            }
            // MediaCodec encoders require even dimensions
            return ((rawW / 2) * 2) to ((rawH / 2) * 2)
        }
    }
}

enum class MediaType { VIDEO, PHOTO, AUDIO, LUT, FONT }

@Serializable
data class MediaAsset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val uriString: String,
    val localCachePath: String? = null,
    val type: MediaType,
    val folder: String = "All",
    val durationUs: Long = 5_000_000L,
    val width: Int = 1920,
    val height: Int = 1080,
    val fps: Float = 30f,
    val mimeType: String = "video/mp4",
    val sizeBytes: Long = 0L,
    val waveformPeaks: List<Float> = emptyList(),
    val addedAtMs: Long = System.currentTimeMillis()
)

enum class TrackType { VIDEO, OVERLAY, TEXT, ADJUSTMENT, EFFECT, AUDIO }

@Serializable
data class Track(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val type: TrackType,
    val index: Int = 0,
    val isLocked: Boolean = false,
    val isHidden: Boolean = false,
    val isMuted: Boolean = false,
    val isSolo: Boolean = false,
    val volume: Float = 1f
)

enum class ClipType { VIDEO, IMAGE, AUDIO, TEXT, ADJUSTMENT, EFFECT }

enum class BlendModeType {
    NORMAL, MULTIPLY, SCREEN, OVERLAY, DARKEN, LIGHTEN,
    COLOR_DODGE, COLOR_BURN, DIFFERENCE, SOFT_LIGHT, HARD_LIGHT, ADD
}

enum class FitMode { FIT, FILL, STRETCH }

@Serializable
data class TransformConfig(
    val posX: Float = 0f, // normalized -1f..1f of canvas width
    val posY: Float = 0f, // normalized -1f..1f of canvas height
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationDeg: Float = 0f,
    val anchorX: Float = 0.5f,
    val anchorY: Float = 0.5f,
    val opacity: Float = 1f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val fitMode: FitMode = FitMode.FIT
)

@Serializable
data class CropConfig(
    val left: Float = 0f,   // 0..0.45
    val top: Float = 0f,    // 0..0.45
    val right: Float = 1f,  // 0.55..1
    val bottom: Float = 1f, // 0.55..1
    val aspectPreset: AspectRatioPreset = AspectRatioPreset.CUSTOM
)

@Serializable
data class ChromaKeyConfig(
    val enabled: Boolean = false,
    val mode: String = "AUTO_BG", // AUTO_BG, CHROMA_GREEN, CHROMA_BLUE, CUSTOM_COLOR, LUMA
    val keyColorHex: Long = 0xFF00FF00,
    val tolerance: Float = 0.32f,
    val edgeFeather: Float = 0.12f,
    val spillSuppression: Float = 0.5f
)

@Serializable
data class TimelineClip(
    val id: String = UUID.randomUUID().toString(),
    val trackId: String,
    val assetId: String? = null,
    val linkedClipId: String? = null,
    val name: String,
    val type: ClipType,
    val startTimeUs: Long = 0L,
    val durationUs: Long = 5_000_000L,
    val sourceStartUs: Long = 0L,
    val sourceDurationUs: Long = 5_000_000L,
    val isReversed: Boolean = false,
    val isFreezeFrame: Boolean = false,
    val freezeFrameTimeUs: Long = 0L,
    val blendMode: BlendModeType = BlendModeType.NORMAL,
    val transform: TransformConfig = TransformConfig(),
    val crop: CropConfig = CropConfig(),
    val chromaKey: ChromaKeyConfig = ChromaKeyConfig(),
    val velocity: VelocityConfig = VelocityConfig(),
    val keyframes: List<Keyframe> = emptyList(),
    val effects: List<EffectInstance> = emptyList(),
    val masks: List<MaskShape> = emptyList(),
    val colorGrading: ColorGradingConfig = ColorGradingConfig(),
    val audioConfig: AudioConfig = AudioConfig(),
    val textStyle: TextStyleConfig? = null,
    val textAnimation: TextAnimationConfig? = null
) {
    val endTimeUs: Long get() = startTimeUs + durationUs
}

@Serializable
data class Marker(
    val id: String = UUID.randomUUID().toString(),
    val timeUs: Long,
    val label: String = "",
    val colorHex: Long = 0xFF00E5FF,
    val isBeatMarker: Boolean = false
)

@Serializable
data class VideoProject(
    val id: String = UUID.randomUUID().toString(),
    val settings: ProjectSettings = ProjectSettings(),
    val assets: List<MediaAsset> = emptyList(),
    val tracks: List<Track> = defaultTracks(),
    val clips: List<TimelineClip> = emptyList(),
    val markers: List<Marker> = emptyList(),
    val subtitles: List<SubtitleSegment> = emptyList(),
    val customLuts: List<LutPreset> = emptyList(),
    val customFontPaths: List<String> = emptyList(),
    val inPointUs: Long? = null,
    val outPointUs: Long? = null,
    val playheadUs: Long = 0L,
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val totalDurationUs: Long
        get() = maxOf(
            10_000_000L,
            clips.maxOfOrNull { it.endTimeUs } ?: 0L
        )

    companion object {
        fun defaultTracks(): List<Track> = listOf(
            Track(id = "track_text_1", name = "T1", type = TrackType.TEXT, index = 0),
            Track(id = "track_fx_1", name = "FX1", type = TrackType.EFFECT, index = 1),
            Track(id = "track_adj_1", name = "ADJ1", type = TrackType.ADJUSTMENT, index = 2),
            Track(id = "track_ovl_1", name = "O1", type = TrackType.OVERLAY, index = 3),
            Track(id = "track_vid_1", name = "V1", type = TrackType.VIDEO, index = 4),
            Track(id = "track_aud_1", name = "A1", type = TrackType.AUDIO, index = 5),
            Track(id = "track_aud_2", name = "A2", type = TrackType.AUDIO, index = 6)
        )
    }
}

enum class EditorTool { SELECT, RAZOR, HAND, MASK_EDIT, CROP_EDIT }

enum class VideoCodecOption(val label: String, val mimeType: String) {
    H264("H.264 / AVC", "video/avc"),
    H265("H.265 / HEVC", "video/hevc")
}

enum class ExportFormatOption(val label: String, val extension: String) {
    MP4("MP4", "mp4"),
    MOV("MOV (QuickTime-compat MP4)", "mov")
}

enum class AudioQualityOption(val label: String, val bitrateBps: Int, val sampleRate: Int) {
    STANDARD("192 kbps AAC", 192_000, 44100),
    HIGH("256 kbps AAC", 256_000, 48000),
    STUDIO("320 kbps AAC", 320_000, 48000)
}

@Serializable
data class ExportSettings(
    val resolution: ResolutionPreset = ResolutionPreset.FHD_1080P,
    val fps: Int = 60,
    val bitrateMbps: Float = 24f,
    val codec: VideoCodecOption = VideoCodecOption.H264,
    val format: ExportFormatOption = ExportFormatOption.MP4,
    val audioQuality: AudioQualityOption = AudioQualityOption.STUDIO,
    val saveToGallery: Boolean = true,
    val exportSubtitlesSrt: Boolean = true
)

@Serializable
data class WorkspaceLayout(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val leftPanelWeight: Float = 0.22f,
    val rightPanelWeight: Float = 0.26f,
    val timelineHeightFraction: Float = 0.36f,
    val showMediaBrowser: Boolean = true,
    val showPropertiesPanel: Boolean = true,
    val showEffectsPanel: Boolean = true
)

enum class ShortcutAction {
    PLAY_PAUSE,
    UNDO,
    REDO,
    COPY,
    PASTE,
    CUT,
    SELECT_ALL,
    DELETE_SELECTED,
    SPLIT_AT_PLAYHEAD,
    TOOL_SELECT,
    TOOL_RAZOR,
    ADD_MARKER,
    MARK_IN,
    MARK_OUT,
    REVERSE_PLAY,
    PAUSE_KEY,
    FORWARD_PLAY,
    ZOOM_IN,
    ZOOM_OUT,
    GO_START,
    GO_END,
    PREV_FRAME,
    NEXT_FRAME,
    SAVE_PROJECT,
    NEW_PROJECT,
    OPEN_PROJECT,
    EXPORT_PROJECT
}

@Serializable
data class ShortcutBinding(
    val action: ShortcutAction,
    val keyCode: Int,
    val ctrl: Boolean = false,
    val shift: Boolean = false,
    val alt: Boolean = false,
    val displayCombo: String
)
