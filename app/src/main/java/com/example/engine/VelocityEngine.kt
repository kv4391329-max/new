package com.example.engine

import android.graphics.Bitmap
import android.graphics.Color
import com.example.model.*
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object VelocityEngine {

    fun presetPoints(preset: VelocityPresetType): List<VelocityPoint> = when (preset) {
        VelocityPresetType.MONTAGE -> listOf(
            VelocityPoint("p1", 0.00f, 3.5f),
            VelocityPoint("p2", 0.22f, 0.45f),
            VelocityPoint("p3", 0.50f, 0.45f),
            VelocityPoint("p4", 0.72f, 4.2f),
            VelocityPoint("p5", 1.00f, 1.0f)
        )
        VelocityPresetType.SMOOTH -> listOf(
            VelocityPoint("p1", 0.00f, 1.0f),
            VelocityPoint("p2", 0.35f, 2.2f),
            VelocityPoint("p3", 0.65f, 0.5f),
            VelocityPoint("p4", 1.00f, 1.0f)
        )
        VelocityPresetType.SPEED_RAMP -> listOf(
            VelocityPoint("p1", 0.00f, 0.6f),
            VelocityPoint("p2", 0.35f, 4.8f),
            VelocityPoint("p3", 0.65f, 0.4f),
            VelocityPoint("p4", 1.00f, 1.2f)
        )
        VelocityPresetType.SLOW_IN -> listOf(
            VelocityPoint("p1", 0.00f, 0.3f),
            VelocityPoint("p2", 0.40f, 0.6f),
            VelocityPoint("p3", 1.00f, 1.8f)
        )
        VelocityPresetType.SLOW_OUT -> listOf(
            VelocityPoint("p1", 0.00f, 1.8f),
            VelocityPoint("p2", 0.60f, 0.5f),
            VelocityPoint("p3", 1.00f, 0.25f)
        )
        VelocityPresetType.FAST_IN -> listOf(
            VelocityPoint("p1", 0.00f, 4.5f),
            VelocityPoint("p2", 0.35f, 1.0f),
            VelocityPoint("p3", 1.00f, 0.8f)
        )
        VelocityPresetType.FAST_OUT -> listOf(
            VelocityPoint("p1", 0.00f, 0.9f),
            VelocityPoint("p2", 0.65f, 1.1f),
            VelocityPoint("p3", 1.00f, 4.8f)
        )
        VelocityPresetType.FLASH_TRANSITION -> listOf(
            VelocityPoint("p1", 0.00f, 5.5f),
            VelocityPoint("p2", 0.18f, 0.35f),
            VelocityPoint("p3", 0.82f, 0.35f),
            VelocityPoint("p4", 1.00f, 5.5f)
        )
        VelocityPresetType.CINEMATIC -> listOf(
            VelocityPoint("p1", 0.00f, 0.8f),
            VelocityPoint("p2", 0.50f, 0.55f),
            VelocityPoint("p3", 1.00f, 0.8f)
        )
        VelocityPresetType.CUSTOM -> listOf(
            VelocityPoint("p1", 0.00f, 1.0f),
            VelocityPoint("p2", 0.50f, 1.5f),
            VelocityPoint("p3", 1.00f, 1.0f)
        )
    }

    /**
     * Evaluate instantaneous speed multiplier at normalized source/curve coordinate u in [0, 1].
     */
    fun evaluateSpeed(config: VelocityConfig, u: Float): Float {
        return when (config.mode) {
            VelocityMode.NORMAL -> config.normalSpeed.coerceIn(0.1f, 16f)
            VelocityMode.SLOW_MOTION -> config.slowMotionSpeed.coerceIn(0.05f, 1f)
            VelocityMode.VELOCITY_CURVE -> evaluateCurveAt(config.points, u.coerceIn(0f, 1f))
        }
    }

    fun evaluateCurveAt(points: List<VelocityPoint>, u: Float): Float {
        if (points.isEmpty()) return 1f
        val sorted = points.sortedBy { it.timeNorm }
        if (u <= sorted.first().timeNorm) return sorted.first().speed.coerceIn(0.1f, 10f)
        if (u >= sorted.last().timeNorm) return sorted.last().speed.coerceIn(0.1f, 10f)

        for (i in 0 until sorted.lastIndex) {
            val p0 = sorted[i]
            val p1 = sorted[i + 1]
            if (u in p0.timeNorm..p1.timeNorm) {
                val span = (p1.timeNorm - p0.timeNorm).coerceAtLeast(1e-4f)
                val t = ((u - p0.timeNorm) / span).coerceIn(0f, 1f)
                return when (p0.easing) {
                    KeyframeInterpolation.LINEAR -> p0.speed + (p1.speed - p0.speed) * t
                    KeyframeInterpolation.EASE_IN -> p0.speed + (p1.speed - p0.speed) * (t * t)
                    KeyframeInterpolation.EASE_OUT -> p0.speed + (p1.speed - p0.speed) * (1f - (1f - t) * (1f - t))
                    KeyframeInterpolation.EASE_IN_OUT -> {
                        val s = t * t * (3f - 2f * t)
                        p0.speed + (p1.speed - p0.speed) * s
                    }
                    KeyframeInterpolation.BEZIER, KeyframeInterpolation.CUSTOM_CURVE -> {
                        // Cubic Hermite / Bezier vertical interpolation using handles
                        val c1y = (p0.speed + p0.handleOutY).coerceIn(0.1f, 10f)
                        val c2y = (p1.speed + p1.handleInY).coerceIn(0.1f, 10f)
                        val omt = 1f - t
                        val y = omt * omt * omt * p0.speed +
                            3f * omt * omt * t * c1y +
                            3f * omt * t * t * c2y +
                            t * t * t * p1.speed
                        y.coerceIn(0.1f, 10f)
                    }
                }
            }
        }
        return 1f
    }

    /**
     * Calculates output clip duration in microseconds given sourceDurationUs and VelocityConfig.
     * Integrates dt_out = dt_src / v(u) over 128 samples.
     */
    fun computeOutputDurationUs(sourceDurationUs: Long, config: VelocityConfig): Long {
        if (sourceDurationUs <= 0L) return 100_000L
        return when (config.mode) {
            VelocityMode.NORMAL -> (sourceDurationUs / config.normalSpeed.coerceIn(0.1f, 16f)).toLong().coerceAtLeast(50_000L)
            VelocityMode.SLOW_MOTION -> (sourceDurationUs / config.slowMotionSpeed.coerceIn(0.05f, 1f)).toLong().coerceAtLeast(50_000L)
            VelocityMode.VELOCITY_CURVE -> {
                val steps = 128
                var totalNormalizedTime = 0.0
                for (i in 0 until steps) {
                    val u = (i + 0.5f) / steps
                    val v = evaluateCurveAt(config.points, u).toDouble().coerceAtLeast(0.1)
                    totalNormalizedTime += (1.0 / steps) / v
                }
                (sourceDurationUs * totalNormalizedTime).toLong().coerceAtLeast(50_000L)
            }
        }
    }

    /**
     * Maps output timeline local time (0..clipDurationUs) to source media offset (0..sourceDurationUs).
     */
    fun mapOutputTimeToSourceOffsetUs(
        clipLocalOutUs: Long,
        clipDurationUs: Long,
        sourceDurationUs: Long,
        config: VelocityConfig,
        isReversed: Boolean
    ): Long {
        if (clipDurationUs <= 0L || sourceDurationUs <= 0L) return 0L
        val outFrac = (clipLocalOutUs.toDouble() / clipDurationUs.toDouble()).coerceIn(0.0, 1.0)
        val srcFrac = when (config.mode) {
            VelocityMode.NORMAL, VelocityMode.SLOW_MOTION -> outFrac
            VelocityMode.VELOCITY_CURVE -> {
                val steps = 128
                val weights = DoubleArray(steps)
                var sum = 0.0
                for (i in 0 until steps) {
                    val u = (i + 0.5f) / steps
                    val w = 1.0 / evaluateCurveAt(config.points, u).toDouble().coerceAtLeast(0.1)
                    weights[i] = w
                    sum += w
                }
                val target = outFrac * sum
                var acc = 0.0
                var resultU = 1.0
                for (i in 0 until steps) {
                    if (acc + weights[i] >= target) {
                        val localFrac = ((target - acc) / weights[i]).coerceIn(0.0, 1.0)
                        resultU = (i + localFrac) / steps
                        break
                    }
                    acc += weights[i]
                }
                resultU
            }
        }
        val effectiveFrac = if (isReversed) 1.0 - srcFrac else srcFrac
        return (effectiveFrac * sourceDurationUs).toLong().coerceIn(0L, sourceDurationUs)
    }

    /**
     * Frame Blending & lightweight Optical Flow block-displacement frame interpolation
     * between two decoded adjacent frames.
     */
    fun interpolateFrames(
        frameA: Bitmap,
        frameB: Bitmap,
        alpha: Float,
        mode: FrameInterpolationMode
    ): Bitmap {
        if (mode == FrameInterpolationMode.NONE || alpha <= 0.02f) return frameA
        if (alpha >= 0.98f) return frameB
        val w = min(frameA.width, frameB.width)
        val h = min(frameA.height, frameB.height)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val pxA = IntArray(w * h)
        val pxB = IntArray(w * h)
        val pxOut = IntArray(w * h)
        frameA.getPixels(pxA, 0, w, 0, 0, w, h)
        frameB.getPixels(pxB, 0, w, 0, 0, w, h)

        if (mode == FrameInterpolationMode.FRAME_BLENDING) {
            val inv = 1f - alpha
            for (i in pxOut.indices) {
                val a = pxA[i]
                val b = pxB[i]
                val r = ((Color.red(a) * inv) + (Color.red(b) * alpha)).toInt().coerceIn(0, 255)
                val g = ((Color.green(a) * inv) + (Color.green(b) * alpha)).toInt().coerceIn(0, 255)
                val bl = ((Color.blue(a) * inv) + (Color.blue(b) * alpha)).toInt().coerceIn(0, 255)
                pxOut[i] = Color.argb(255, r, g, bl)
            }
        } else {
            // Optical Flow: 8x8 block matching motion vector field (+/- 6px search)
            val blockSize = 8
            val searchRange = 6
            val inv = 1f - alpha
            for (by in 0 until h step blockSize) {
                for (bx in 0 until w step blockSize) {
                    var bestDx = 0
                    var bestDy = 0
                    var bestSad = Long.MAX_VALUE
                    for (dy in -searchRange..searchRange step 2) {
                        for (dx in -searchRange..searchRange step 2) {
                            var sad = 0L
                            for (y in by until min(by + blockSize, h) step 2) {
                                val yB = (y + dy).coerceIn(0, h - 1)
                                for (x in bx until min(bx + blockSize, w) step 2) {
                                    val xB = (x + dx).coerceIn(0, w - 1)
                                    val cA = pxA[y * w + x]
                                    val cB = pxB[yB * w + xB]
                                    sad += abs(Color.red(cA) - Color.red(cB)) +
                                        abs(Color.green(cA) - Color.green(cB)) +
                                        abs(Color.blue(cA) - Color.blue(cB))
                                }
                            }
                            if (sad < bestSad) {
                                bestSad = sad
                                bestDx = dx
                                bestDy = dy
                            }
                        }
                    }
                    val shiftAx = (-bestDx * alpha).toInt()
                    val shiftAy = (-bestDy * alpha).toInt()
                    val shiftBx = (bestDx * inv).toInt()
                    val shiftBy = (bestDy * inv).toInt()
                    for (y in by until min(by + blockSize, h)) {
                        for (x in bx until min(bx + blockSize, w)) {
                            val ax = (x - shiftAx).coerceIn(0, w - 1)
                            val ay = (y - shiftAy).coerceIn(0, h - 1)
                            val bxx = (x + shiftBx).coerceIn(0, w - 1)
                            val byy = (y + shiftBy).coerceIn(0, h - 1)
                            val cA = pxA[ay * w + ax]
                            val cB = pxB[byy * w + bxx]
                            val r = ((Color.red(cA) * inv) + (Color.red(cB) * alpha)).toInt().coerceIn(0, 255)
                            val g = ((Color.green(cA) * inv) + (Color.green(cB) * alpha)).toInt().coerceIn(0, 255)
                            val bl = ((Color.blue(cA) * inv) + (Color.blue(cB) * alpha)).toInt().coerceIn(0, 255)
                            pxOut[y * w + x] = Color.argb(255, r, g, bl)
                        }
                    }
                }
            }
        }
        out.setPixels(pxOut, 0, w, 0, 0, w, h)
        return out
    }
}
