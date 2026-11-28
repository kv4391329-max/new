package com.example.engine

import com.example.model.*
import java.util.UUID
import kotlin.math.abs

data class EvaluatedClipValues(
    val posX: Float,
    val posY: Float,
    val scaleX: Float,
    val scaleY: Float,
    val rotationDeg: Float,
    val anchorX: Float,
    val anchorY: Float,
    val opacity: Float,
    val volume: Float,
    val blur: Float,
    val brightness: Float,
    val contrast: Float,
    val saturation: Float,
    val temperature: Float
)

object AnimationEngine {

    fun defaultValueFor(clip: TimelineClip, prop: AnimatableProperty): Float = when (prop) {
        AnimatableProperty.POSITION_X -> clip.transform.posX
        AnimatableProperty.POSITION_Y -> clip.transform.posY
        AnimatableProperty.SCALE_X -> clip.transform.scaleX
        AnimatableProperty.SCALE_Y -> clip.transform.scaleY
        AnimatableProperty.ROTATION -> clip.transform.rotationDeg
        AnimatableProperty.ANCHOR_X -> clip.transform.anchorX
        AnimatableProperty.ANCHOR_Y -> clip.transform.anchorY
        AnimatableProperty.OPACITY -> clip.transform.opacity
        AnimatableProperty.VOLUME -> clip.audioConfig.volume
        AnimatableProperty.BLUR -> 0f
        AnimatableProperty.BRIGHTNESS -> clip.colorGrading.brightness
        AnimatableProperty.CONTRAST -> clip.colorGrading.contrast
        AnimatableProperty.SATURATION -> clip.colorGrading.saturation
        AnimatableProperty.TEMPERATURE -> clip.colorGrading.temperature
        AnimatableProperty.EFFECT_INTENSITY -> clip.effects.firstOrNull()?.intensity ?: 0.7f
        AnimatableProperty.MASK_EXPANSION -> clip.masks.firstOrNull()?.expansion ?: 0f
        AnimatableProperty.MASK_FEATHER -> clip.masks.firstOrNull()?.feather ?: 0.08f
        AnimatableProperty.MASK_POS_X -> clip.masks.firstOrNull()?.posX ?: 0.5f
        AnimatableProperty.MASK_POS_Y -> clip.masks.firstOrNull()?.posY ?: 0.5f
    }

    fun evaluateProperty(
        clip: TimelineClip,
        prop: AnimatableProperty,
        clipLocalTimeUs: Long,
        targetId: String? = null
    ): Float {
        val base = defaultValueFor(clip, prop)
        val keys = clip.keyframes
            .filter { it.property == prop && (targetId == null || it.targetId == targetId) }
            .sortedBy { it.timeOffsetUs }
        if (keys.isEmpty()) return base
        if (clipLocalTimeUs <= keys.first().timeOffsetUs) return keys.first().value
        if (clipLocalTimeUs >= keys.last().timeOffsetUs) return keys.last().value

        for (i in 0 until keys.lastIndex) {
            val k0 = keys[i]
            val k1 = keys[i + 1]
            if (clipLocalTimeUs in k0.timeOffsetUs..k1.timeOffsetUs) {
                val span = (k1.timeOffsetUs - k0.timeOffsetUs).coerceAtLeast(1L)
                val t = ((clipLocalTimeUs - k0.timeOffsetUs).toDouble() / span.toDouble()).toFloat().coerceIn(0f, 1f)
                val eased = ease(t, k0.interpolation, k0.cp1x, k0.cp1y, k0.cp2x, k0.cp2y)
                return k0.value + (k1.value - k0.value) * eased
            }
        }
        return base
    }

    fun evaluateAll(clip: TimelineClip, clipLocalTimeUs: Long): EvaluatedClipValues = EvaluatedClipValues(
        posX = evaluateProperty(clip, AnimatableProperty.POSITION_X, clipLocalTimeUs),
        posY = evaluateProperty(clip, AnimatableProperty.POSITION_Y, clipLocalTimeUs),
        scaleX = evaluateProperty(clip, AnimatableProperty.SCALE_X, clipLocalTimeUs),
        scaleY = evaluateProperty(clip, AnimatableProperty.SCALE_Y, clipLocalTimeUs),
        rotationDeg = evaluateProperty(clip, AnimatableProperty.ROTATION, clipLocalTimeUs),
        anchorX = evaluateProperty(clip, AnimatableProperty.ANCHOR_X, clipLocalTimeUs),
        anchorY = evaluateProperty(clip, AnimatableProperty.ANCHOR_Y, clipLocalTimeUs),
        opacity = evaluateProperty(clip, AnimatableProperty.OPACITY, clipLocalTimeUs).coerceIn(0f, 1f),
        volume = evaluateProperty(clip, AnimatableProperty.VOLUME, clipLocalTimeUs).coerceIn(0f, 2f),
        blur = evaluateProperty(clip, AnimatableProperty.BLUR, clipLocalTimeUs).coerceIn(0f, 1f),
        brightness = evaluateProperty(clip, AnimatableProperty.BRIGHTNESS, clipLocalTimeUs).coerceIn(-1f, 1f),
        contrast = evaluateProperty(clip, AnimatableProperty.CONTRAST, clipLocalTimeUs).coerceIn(-1f, 1f),
        saturation = evaluateProperty(clip, AnimatableProperty.SATURATION, clipLocalTimeUs).coerceIn(-1f, 1f),
        temperature = evaluateProperty(clip, AnimatableProperty.TEMPERATURE, clipLocalTimeUs).coerceIn(-1f, 1f)
    )

    fun ease(
        t: Float,
        mode: KeyframeInterpolation,
        cp1x: Float = 0.42f,
        cp1y: Float = 0f,
        cp2x: Float = 0.58f,
        cp2y: Float = 1f
    ): Float {
        val x = t.coerceIn(0f, 1f)
        return when (mode) {
            KeyframeInterpolation.LINEAR -> x
            KeyframeInterpolation.EASE_IN -> x * x * x
            KeyframeInterpolation.EASE_OUT -> 1f - (1f - x) * (1f - x) * (1f - x)
            KeyframeInterpolation.EASE_IN_OUT -> if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).let { it * it * it } / 2f
            KeyframeInterpolation.BEZIER, KeyframeInterpolation.CUSTOM_CURVE -> cubicBezierYForX(x, cp1x, cp1y, cp2x, cp2y)
        }
    }

    /**
     * Newton-Raphson + bisection solver for standard cubic Bezier easing curve B(u) = (x, y).
     */
    private fun cubicBezierYForX(targetX: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        if (targetX <= 0f) return 0f
        if (targetX >= 1f) return 1f
        var lo = 0f
        var hi = 1f
        var u = targetX
        repeat(12) {
            val bx = cubicBezier1D(u, x1, x2)
            if (abs(bx - targetX) < 1e-4f) return cubicBezier1D(u, y1, y2)
            if (bx < targetX) lo = u else hi = u
            u = (lo + hi) * 0.5f
        }
        return cubicBezier1D(u, y1, y2)
    }

    private fun cubicBezier1D(t: Float, p1: Float, p2: Float): Float {
        val omt = 1f - t
        return 3f * omt * omt * t * p1 + 3f * omt * t * t * p2 + t * t * t
    }

    fun upsertKeyframe(
        clip: TimelineClip,
        property: AnimatableProperty,
        timeOffsetUs: Long,
        value: Float,
        interpolation: KeyframeInterpolation = KeyframeInterpolation.EASE_IN_OUT,
        targetId: String? = null
    ): TimelineClip {
        val clampedTime = timeOffsetUs.coerceIn(0L, clip.durationUs)
        val existingIdx = clip.keyframes.indexOfFirst {
            it.property == property && it.targetId == targetId && abs(it.timeOffsetUs - clampedTime) < 25_000L
        }
        val updated = clip.keyframes.toMutableList()
        if (existingIdx >= 0) {
            updated[existingIdx] = updated[existingIdx].copy(value = value, interpolation = interpolation)
        } else {
            updated.add(
                Keyframe(
                    id = UUID.randomUUID().toString(),
                    property = property,
                    timeOffsetUs = clampedTime,
                    value = value,
                    interpolation = interpolation,
                    targetId = targetId
                )
            )
        }
        return clip.copy(keyframes = updated.sortedBy { it.timeOffsetUs })
    }

    fun shiftKeyframes(clip: TimelineClip, keyframeIds: Set<String>, deltaUs: Long): TimelineClip {
        val updated = clip.keyframes.map { kf ->
            if (kf.id in keyframeIds) {
                kf.copy(timeOffsetUs = (kf.timeOffsetUs + deltaUs).coerceIn(0L, clip.durationUs))
            } else kf
        }.sortedBy { it.timeOffsetUs }
        return clip.copy(keyframes = updated)
    }
}
