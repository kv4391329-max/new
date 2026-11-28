package com.example.model

import kotlinx.serialization.Serializable
import java.util.UUID

// ---------------- ANIMATION & KEYFRAMES ----------------

enum class AnimatableProperty {
    POSITION_X, POSITION_Y,
    SCALE_X, SCALE_Y,
    ROTATION,
    ANCHOR_X, ANCHOR_Y,
    OPACITY,
    VOLUME,
    BLUR,
    BRIGHTNESS, CONTRAST, SATURATION, TEMPERATURE,
    EFFECT_INTENSITY,
    MASK_EXPANSION, MASK_FEATHER, MASK_POS_X, MASK_POS_Y
}

enum class KeyframeInterpolation {
    LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT, BEZIER, CUSTOM_CURVE
}

@Serializable
data class Keyframe(
    val id: String = UUID.randomUUID().toString(),
    val property: AnimatableProperty,
    val timeOffsetUs: Long, // relative to clip start
    val value: Float,
    val interpolation: KeyframeInterpolation = KeyframeInterpolation.EASE_IN_OUT,
    val cp1x: Float = 0.42f,
    val cp1y: Float = 0f,
    val cp2x: Float = 0.58f,
    val cp2y: Float = 1f,
    val targetId: String? = null // optional effectId or maskId
)

// ---------------- SPEED & VELOCITY ----------------

enum class VelocityMode { NORMAL, SLOW_MOTION, VELOCITY_CURVE }

enum class FrameInterpolationMode { NONE, FRAME_BLENDING, OPTICAL_FLOW }

enum class VelocityPresetType {
    MONTAGE, SMOOTH, SPEED_RAMP, SLOW_IN, SLOW_OUT,
    FAST_IN, FAST_OUT, FLASH_TRANSITION, CINEMATIC, CUSTOM
}

@Serializable
data class VelocityPoint(
    val id: String = UUID.randomUUID().toString(),
    val timeNorm: Float, // 0f..1f across clip
    val speed: Float,    // 0.1f..10.0f
    val handleInX: Float = -0.08f,
    val handleInY: Float = 0f,
    val handleOutX: Float = 0.08f,
    val handleOutY: Float = 0f,
    val easing: KeyframeInterpolation = KeyframeInterpolation.BEZIER
)

@Serializable
data class VelocityConfig(
    val mode: VelocityMode = VelocityMode.NORMAL,
    val normalSpeed: Float = 1f,
    val slowMotionSpeed: Float = 0.5f,
    val sourceFps: Int = 60,
    val frameInterpolation: FrameInterpolationMode = FrameInterpolationMode.FRAME_BLENDING,
    val interpolationQuality: Float = 0.85f,
    val preset: VelocityPresetType = VelocityPresetType.CUSTOM,
    val points: List<VelocityPoint> = listOf(
        VelocityPoint(id = "vp_start", timeNorm = 0f, speed = 1f),
        VelocityPoint(id = "vp_end", timeNorm = 1f, speed = 1f)
    ),
    val syncAudioPitch: Boolean = true
)

@Serializable
data class UserVelocityPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val points: List<VelocityPoint>
)

// ---------------- EFFECTS & TRANSITIONS ----------------

enum class EffectCategory {
    LIGHT, BLUR, DISTORTION, COLOR, CINEMATIC, TRANSITION
}

enum class EffectType(val category: EffectCategory) {
    // Light
    FLASH(EffectCategory.LIGHT),
    WHITE_FLASH(EffectCategory.LIGHT),
    BLACK_FLASH(EffectCategory.LIGHT),
    LIGHT_LEAK(EffectCategory.LIGHT),
    LENS_FLARE(EffectCategory.LIGHT),
    GLOW(EffectCategory.LIGHT),
    BLOOM(EffectCategory.LIGHT),
    LIGHT_RAYS(EffectCategory.LIGHT),
    GLARE(EffectCategory.LIGHT),
    STROBE(EffectCategory.LIGHT),
    FLICKER(EffectCategory.LIGHT),

    // Blur
    GAUSSIAN_BLUR(EffectCategory.BLUR),
    MOTION_BLUR(EffectCategory.BLUR),
    DIRECTIONAL_BLUR(EffectCategory.BLUR),
    RADIAL_BLUR(EffectCategory.BLUR),
    ZOOM_BLUR(EffectCategory.BLUR),
    LENS_BLUR(EffectCategory.BLUR),

    // Distortion
    CHROMATIC_ABERRATION(EffectCategory.DISTORTION),
    RGB_SPLIT(EffectCategory.DISTORTION),
    GLITCH(EffectCategory.DISTORTION),
    WAVE_DISTORTION(EffectCategory.DISTORTION),
    DISPLACEMENT(EffectCategory.DISTORTION),
    SHAKE(EffectCategory.DISTORTION),
    LENS_DISTORTION(EffectCategory.DISTORTION),

    // Color Effects
    COLOR_CORRECTION(EffectCategory.COLOR),
    COLOR_GRADING(EffectCategory.COLOR),
    CURVES_FX(EffectCategory.COLOR),
    HSL_FX(EffectCategory.COLOR),
    HUE_SHIFT(EffectCategory.COLOR),
    TINT_FX(EffectCategory.COLOR),
    VIGNETTE_FX(EffectCategory.COLOR),
    GRAIN_FX(EffectCategory.COLOR),
    SHARPEN_FX(EffectCategory.COLOR),
    NOISE_FX(EffectCategory.COLOR),

    // Cinematic
    FILM_GRAIN(EffectCategory.CINEMATIC),
    FILM_BURN(EffectCategory.CINEMATIC),
    VHS(EffectCategory.CINEMATIC),
    RETRO_FILM(EffectCategory.CINEMATIC),
    CINEMATIC_GLOW(EffectCategory.CINEMATIC),
    CAMERA_SHAKE(EffectCategory.CINEMATIC),
    HANDHELD_MOVEMENT(EffectCategory.CINEMATIC),

    // Transitions
    TRANSITION_FADE(EffectCategory.TRANSITION),
    TRANSITION_DISSOLVE(EffectCategory.TRANSITION),
    TRANSITION_FLASH(EffectCategory.TRANSITION),
    TRANSITION_ZOOM(EffectCategory.TRANSITION),
    TRANSITION_SWIPE(EffectCategory.TRANSITION),
    TRANSITION_GLITCH(EffectCategory.TRANSITION),
    TRANSITION_BLUR(EffectCategory.TRANSITION),
    TRANSITION_LIGHT_LEAK(EffectCategory.TRANSITION),
    TRANSITION_WHIP_PAN(EffectCategory.TRANSITION)
}

@Serializable
data class EffectInstance(
    val id: String = UUID.randomUUID().toString(),
    val type: EffectType,
    val enabled: Boolean = true,
    val intensity: Float = 0.7f,
    val startOffsetUs: Long = 0L,
    val durationUs: Long = 600_000L, // especially relevant for flashes & transitions
    val colorHex: Long = 0xFFFFFFFF,
    val fadeInRatio: Float = 0.15f,
    val fadeOutRatio: Float = 0.65f,
    val speedParam: Float = 1f,
    val angleDeg: Float = 0f,
    val radius: Float = 0.5f,
    val frequency: Float = 4f
)

@Serializable
data class UserEffectPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val effects: List<EffectInstance>
)

// ---------------- MASKS ----------------

enum class MaskType {
    RECTANGLE, CIRCLE, ELLIPSE, LINEAR, RADIAL, POLYGON, FREEHAND, CUSTOM_BEZIER
}

@Serializable
data class MaskPoint(
    val x: Float, // 0f..1f normalized in frame
    val y: Float,
    val handleInX: Float = -0.05f,
    val handleInY: Float = 0f,
    val handleOutX: Float = 0.05f,
    val handleOutY: Float = 0f
)

@Serializable
data class MaskShape(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Mask 1",
    val type: MaskType = MaskType.RECTANGLE,
    val enabled: Boolean = true,
    val feather: Float = 0.08f,
    val expansion: Float = 0f,
    val opacity: Float = 1f,
    val invert: Boolean = false,
    val posX: Float = 0.5f,
    val posY: Float = 0.5f,
    val rotationDeg: Float = 0f,
    val scaleX: Float = 0.6f,
    val scaleY: Float = 0.6f,
    val cornerRadius: Float = 0.05f,
    val points: List<MaskPoint> = defaultPointsFor(type)
) {
    companion object {
        fun defaultPointsFor(type: MaskType): List<MaskPoint> = when (type) {
            MaskType.POLYGON -> listOf(
                MaskPoint(0.5f, 0.2f),
                MaskPoint(0.8f, 0.45f),
                MaskPoint(0.7f, 0.8f),
                MaskPoint(0.3f, 0.8f),
                MaskPoint(0.2f, 0.45f)
            )
            MaskType.CUSTOM_BEZIER, MaskType.FREEHAND -> listOf(
                MaskPoint(0.25f, 0.35f, -0.05f, 0.08f, 0.08f, -0.08f),
                MaskPoint(0.75f, 0.35f, -0.08f, -0.08f, 0.05f, 0.08f),
                MaskPoint(0.75f, 0.72f, 0.05f, -0.08f, -0.08f, 0.08f),
                MaskPoint(0.25f, 0.72f, 0.08f, 0.08f, -0.05f, -0.08f)
            )
            else -> listOf(
                MaskPoint(0.25f, 0.25f),
                MaskPoint(0.75f, 0.25f),
                MaskPoint(0.75f, 0.75f),
                MaskPoint(0.25f, 0.75f)
            )
        }
    }
}

// ---------------- COLOR GRADING & LUT ----------------

@Serializable
data class RgbCurvePoint(val x: Float, val y: Float)

@Serializable
data class ColorWheelValue(val hueDeg: Float = 0f, val strength: Float = 0f, val luma: Float = 0f)

@Serializable
data class HslChannelAdjust(
    val hueShift: Float = 0f,     // -180..180
    val saturation: Float = 0f,   // -1..1
    val luminance: Float = 0f     // -1..1
)

@Serializable
data class ColorGradingConfig(
    val exposure: Float = 0f,      // -2..2
    val brightness: Float = 0f,    // -1..1
    val contrast: Float = 0f,      // -1..1
    val highlights: Float = 0f,    // -1..1
    val shadows: Float = 0f,       // -1..1
    val whites: Float = 0f,        // -1..1
    val blacks: Float = 0f,        // -1..1
    val temperature: Float = 0f,   // -1..1 (cool..warm)
    val tint: Float = 0f,          // -1..1 (green..magenta)
    val saturation: Float = 0f,    // -1..1
    val vibrance: Float = 0f,      // -1..1
    val sharpness: Float = 0f,     // 0..1
    val fade: Float = 0f,          // 0..1
    val vignette: Float = 0f,      // 0..1
    val grain: Float = 0f,         // 0..1
    val whiteBalanceKelvin: Int = 6500,
    val liftWheel: ColorWheelValue = ColorWheelValue(),
    val gammaWheel: ColorWheelValue = ColorWheelValue(),
    val gainWheel: ColorWheelValue = ColorWheelValue(),
    val masterCurve: List<RgbCurvePoint> = listOf(RgbCurvePoint(0f, 0f), RgbCurvePoint(0.5f, 0.5f), RgbCurvePoint(1f, 1f)),
    val redCurve: List<RgbCurvePoint> = listOf(RgbCurvePoint(0f, 0f), RgbCurvePoint(1f, 1f)),
    val greenCurve: List<RgbCurvePoint> = listOf(RgbCurvePoint(0f, 0f), RgbCurvePoint(1f, 1f)),
    val blueCurve: List<RgbCurvePoint> = listOf(RgbCurvePoint(0f, 0f), RgbCurvePoint(1f, 1f)),
    val hslRed: HslChannelAdjust = HslChannelAdjust(),
    val hslGreen: HslChannelAdjust = HslChannelAdjust(),
    val hslBlue: HslChannelAdjust = HslChannelAdjust(),
    val colorMixerRedToGreen: Float = 0f,
    val colorMixerGreenToBlue: Float = 0f,
    val colorMixerBlueToRed: Float = 0f,
    val activeLutId: String? = null,
    val lutIntensity: Float = 0.85f
)

@Serializable
data class LutPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val filePath: String? = null, // .cube file on disk for user-imported LUTs
    val isBuiltIn: Boolean = false,
    val size: Int = 17,
    val flatRgbTable: List<Float> = emptyList() // flattened RGB triplets
)

@Serializable
data class UserColorPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val grading: ColorGradingConfig
)

// ---------------- AUDIO ----------------

@Serializable
data class EqualizerBand(
    val freqHz: Int,
    val gainDb: Float = 0f // -12..12
)

@Serializable
data class AudioConfig(
    val volume: Float = 1f, // 0..2
    val fadeInUs: Long = 0L,
    val fadeOutUs: Long = 0L,
    val pan: Float = 0f,    // -1 left .. +1 right
    val noiseReduction: Float = 0f, // 0..1
    val voiceEnhance: Float = 0f,   // 0..1
    val audioDucking: Boolean = false,
    val duckingAmount: Float = 0.45f,
    val normalizeLoudness: Boolean = false,
    val eqBands: List<EqualizerBand> = listOf(
        EqualizerBand(60, 0f),
        EqualizerBand(230, 0f),
        EqualizerBand(910, 0f),
        EqualizerBand(3600, 0f),
        EqualizerBand(14000, 0f)
    )
)

// ---------------- TEXT & SUBTITLES ----------------

enum class TextAlignH { LEFT, CENTER, RIGHT }
enum class TextAlignV { TOP, CENTER, BOTTOM }
enum class TextCaseMode { NORMAL, UPPERCASE, LOWERCASE }

enum class TextAnimationType {
    NONE,
    FADE_IN, FADE_OUT,
    SLIDE_IN, SLIDE_OUT,
    TYPEWRITER, JUMP, BOUNCE, POP_UP,
    SCALE_IN, SCALE_OUT,
    CURSOR_REVEAL, CHARACTER_REVEAL, WORD_REVEAL,
    TRACKING_ANIM, SHAKE, FLOATING, WIPE,
    BLUR_IN, GLITCH, FLICKER
}

@Serializable
data class TextStyleConfig(
    val text: String = "KinoCut Title",
    val fontName: String = "Space Grotesk",
    val customFontPath: String? = null,
    val fontSizeSp: Float = 44f,
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val isUnderline: Boolean = false,
    val letterSpacing: Float = 0.02f,
    val lineHeightMultiplier: Float = 1.2f,
    val paragraphSpacing: Float = 8f,
    val textCase: TextCaseMode = TextCaseMode.NORMAL,
    val alignH: TextAlignH = TextAlignH.CENTER,
    val alignV: TextAlignV = TextAlignV.CENTER,
    val boxWidthRatio: Float = 0.85f,
    val fillColorHex: Long = 0xFFFFFFFF,
    val useGradientFill: Boolean = false,
    val gradientStartHex: Long = 0xFF00E5FF,
    val gradientEndHex: Long = 0xFFFF4D6D,
    val opacity: Float = 1f,
    val strokeEnabled: Boolean = true,
    val strokeColorHex: Long = 0xFF000000,
    val strokeWidth: Float = 4f,
    val glowEnabled: Boolean = false,
    val glowColorHex: Long = 0xFF00E5FF,
    val glowRadius: Float = 12f,
    val shadowEnabled: Boolean = true,
    val shadowColorHex: Long = 0xAA000000,
    val shadowBlur: Float = 8f,
    val shadowOffsetX: Float = 3f,
    val shadowOffsetY: Float = 4f,
    val backgroundEnabled: Boolean = false,
    val backgroundColorHex: Long = 0xFF10131A,
    val backgroundOpacity: Float = 0.78f,
    val backgroundPadding: Float = 16f,
    val backgroundRadius: Float = 12f
)

@Serializable
data class TextAnimationConfig(
    val inAnimation: TextAnimationType = TextAnimationType.POP_UP,
    val outAnimation: TextAnimationType = TextAnimationType.FADE_OUT,
    val loopAnimation: TextAnimationType = TextAnimationType.NONE,
    val durationMs: Long = 450L,
    val speed: Float = 1f,
    val intensity: Float = 0.8f,
    val easing: KeyframeInterpolation = KeyframeInterpolation.EASE_OUT
)

@Serializable
data class UserTextPreset(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val style: TextStyleConfig,
    val animation: TextAnimationConfig
)

@Serializable
data class SubtitleSegment(
    val id: String = UUID.randomUUID().toString(),
    val clipId: String,
    val startTimeUs: Long,
    val endTimeUs: Long,
    val text: String,
    val words: List<String> = emptyList()
)
