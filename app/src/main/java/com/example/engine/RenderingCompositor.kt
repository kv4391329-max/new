package com.example.engine

import android.graphics.*
import android.os.Build
import com.example.model.*
import kotlin.math.*

/**
 * Unified non-destructive Frame Compositor used by both the Preview Monitor
 * (for frame-accurate multi-layer compositing) and the Hardware Export Engine.
 */
object RenderingCompositor {

    fun renderProjectFrame(
        project: VideoProject,
        playheadUs: Long,
        outWidth: Int,
        outHeight: Int,
        frameProvider: (asset: MediaAsset, sourceTimeUs: Long) -> Bitmap?,
        targetCanvas: Canvas
    ) {
        val w = outWidth.toFloat()
        val h = outHeight.toFloat()

        // 1. Project background
        when (project.settings.backgroundMode) {
            BackgroundMode.BLACK -> targetCanvas.drawColor(Color.BLACK)
            BackgroundMode.TRANSPARENT -> {
                targetCanvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
            }
            BackgroundMode.COLOR -> {
                targetCanvas.drawColor(project.settings.backgroundColorHex.toInt())
            }
        }

        val trackMap = project.tracks.associateBy { it.id }
        // Render bottom-to-top (highest track index = bottom base video, lowest index = top overlays/text)
        val sortedTracks = project.tracks.sortedByDescending { it.index }

        // Gather active adjustment & effect layer clips
        val globalAdjustClips = project.clips.filter { clip ->
            val t = trackMap[clip.trackId]
            t != null && !t.isHidden &&
                (clip.type == ClipType.ADJUSTMENT || clip.type == ClipType.EFFECT) &&
                playheadUs in clip.startTimeUs until clip.endTimeUs
        }

        for (track in sortedTracks) {
            if (track.isHidden || track.type == TrackType.AUDIO) continue
            val activeClips = project.clips.filter {
                it.trackId == track.id && playheadUs in it.startTimeUs until it.endTimeUs
            }
            for (clip in activeClips) {
                when (clip.type) {
                    ClipType.VIDEO, ClipType.IMAGE -> {
                        renderVisualClip(
                            project = project,
                            clip = clip,
                            playheadUs = playheadUs,
                            canvasW = w,
                            canvasH = h,
                            frameProvider = frameProvider,
                            extraEffects = globalAdjustClips.flatMap { it.effects },
                            extraGrading = globalAdjustClips.firstOrNull { it.type == ClipType.ADJUSTMENT }?.colorGrading,
                            targetCanvas = targetCanvas
                        )
                    }
                    ClipType.TEXT -> {
                        renderTextClip(
                            clip = clip,
                            playheadUs = playheadUs,
                            canvasW = w,
                            canvasH = h,
                            targetCanvas = targetCanvas
                        )
                    }
                    ClipType.EFFECT -> {
                        renderEffectsOverlay(
                            effects = clip.effects,
                            clipLocalUs = playheadUs - clip.startTimeUs,
                            clipDurationUs = clip.durationUs,
                            w = w,
                            h = h,
                            canvas = targetCanvas
                        )
                    }
                    ClipType.ADJUSTMENT -> {
                        // Already folded into visual clips below; render any vignette/fade overlay if no video clip below
                        if (project.clips.none { (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE) && playheadUs in it.startTimeUs until it.endTimeUs }) {
                            renderEffectsOverlay(clip.effects, playheadUs - clip.startTimeUs, clip.durationUs, w, h, targetCanvas)
                        }
                    }
                    ClipType.AUDIO -> Unit
                }
            }
        }
    }

    private fun renderVisualClip(
        project: VideoProject,
        clip: TimelineClip,
        playheadUs: Long,
        canvasW: Float,
        canvasH: Float,
        frameProvider: (MediaAsset, Long) -> Bitmap?,
        extraEffects: List<EffectInstance>,
        extraGrading: ColorGradingConfig?,
        targetCanvas: Canvas
    ) {
        val localOutUs = (playheadUs - clip.startTimeUs).coerceIn(0L, clip.durationUs)
        val eval = AnimationEngine.evaluateAll(clip, localOutUs)

        // Resolve source bitmap (or solid matte if assetId == null)
        var bitmap: Bitmap? = null
        var ownsBitmap = false
        val asset = clip.assetId?.let { id -> project.assets.firstOrNull { it.id == id } }
        if (asset != null) {
            val sourceOffset = if (clip.isFreezeFrame) {
                clip.freezeFrameTimeUs
            } else {
                clip.sourceStartUs + VelocityEngine.mapOutputTimeToSourceOffsetUs(
                    localOutUs, clip.durationUs, clip.sourceDurationUs, clip.velocity, clip.isReversed
                )
            }
            bitmap = frameProvider(asset, sourceOffset)
        } else {
            // Solid Color Matte clip
            val solid = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            solid.eraseColor(Color.rgb(24, 34, 52))
            bitmap = solid
            ownsBitmap = true
        }
        if (bitmap == null) return

        var working = bitmap
        // Apply pixel-level Chroma Key / Background Removal if enabled
        if (clip.chromaKey.enabled) {
            working = applyChromaKeyRemoval(working, clip.chromaKey)
            if (working !== bitmap && ownsBitmap) bitmap.recycle()
            ownsBitmap = true
        }

        // Apply LUT if selected
        val grading = mergeColorGrading(clip.colorGrading, extraGrading, eval)
        val lut = grading.activeLutId?.let { lutId ->
            (LutParser.builtInLuts() + project.customLuts).firstOrNull { it.id == lutId }
        }
        if (lut != null) {
            val lutApplied = applyLutToBitmap(working, lut, grading.lutIntensity)
            if (ownsBitmap && working !== bitmap) working.recycle()
            working = lutApplied
            ownsBitmap = true
        }

        val allEffects = clip.effects.filter { it.enabled } + extraEffects.filter { it.enabled }
        val blurAmount = (eval.blur + maxBlurFromEffects(allEffects)).coerceIn(0f, 1.5f)
        if (blurAmount > 0.02f) {
            val blurred = applyFastBlur(working, blurAmount)
            if (ownsBitmap && working !== bitmap) working.recycle()
            working = blurred
            ownsBitmap = true
        }

        // Save layer for masks & blend modes
        val layerBounds = RectF(0f, 0f, canvasW, canvasH)
        val layerPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (eval.opacity * 255).toInt().coerceIn(0, 255)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                blendMode = mapBlendMode(clip.blendMode)
            }
        }
        val outerSave = targetCanvas.saveLayer(layerBounds, layerPaint)

        // Apply Transform + Crop
        val bmpW = working.width.toFloat()
        val bmpH = working.height.toFloat()
        val cropL = (clip.crop.left.coerceIn(0f, 0.45f) * bmpW).toInt()
        val cropT = (clip.crop.top.coerceIn(0f, 0.45f) * bmpH).toInt()
        val cropR = (clip.crop.right.coerceIn(0.55f, 1f) * bmpW).toInt().coerceAtLeast(cropL + 2)
        val cropB = (clip.crop.bottom.coerceIn(0.55f, 1f) * bmpH).toInt().coerceAtLeast(cropT + 2)
        val srcRect = Rect(cropL, cropT, cropR, cropB)

        val croppedW = (cropR - cropL).toFloat()
        val croppedH = (cropB - cropT).toFloat()
        val fitScale = when (clip.transform.fitMode) {
            FitMode.FIT -> min(canvasW / croppedW, canvasH / croppedH)
            FitMode.FILL -> max(canvasW / croppedW, canvasH / croppedH)
            FitMode.STRETCH -> 1f
        }
        val drawW = if (clip.transform.fitMode == FitMode.STRETCH) canvasW else croppedW * fitScale
        val drawH = if (clip.transform.fitMode == FitMode.STRETCH) canvasH else croppedH * fitScale

        val shakeOffset = computeShakeOffset(allEffects, localOutUs, canvasW, canvasH)

        targetCanvas.save()
        val cx = canvasW * 0.5f + eval.posX * (canvasW * 0.5f) + shakeOffset.first
        val cy = canvasH * 0.5f + eval.posY * (canvasH * 0.5f) + shakeOffset.second
        targetCanvas.translate(cx, cy)
        val pivotX = (eval.anchorX - 0.5f) * drawW
        val pivotY = (eval.anchorY - 0.5f) * drawH
        targetCanvas.rotate(eval.rotationDeg, pivotX, pivotY)
        val sx = eval.scaleX * (if (clip.transform.flipHorizontal) -1f else 1f)
        val sy = eval.scaleY * (if (clip.transform.flipVertical) -1f else 1f)
        targetCanvas.scale(sx, sy, pivotX, pivotY)

        val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = buildColorMatrixFilter(grading, allEffects, localOutUs)
        }

        val dstRect = RectF(-drawW / 2f, -drawH / 2f, drawW / 2f, drawH / 2f)
        targetCanvas.drawBitmap(working, srcRect, dstRect, drawPaint)

        // Chromatic Aberration / RGB Split real visual pass
        val rgbSplit = allEffects.firstOrNull {
            it.type == EffectType.RGB_SPLIT || it.type == EffectType.CHROMATIC_ABERRATION || it.type == EffectType.GLITCH
        }
        if (rgbSplit != null) {
            val shiftPx = rgbSplit.intensity * 18f
            val rPaint = Paint(drawPaint).apply {
                alpha = 110
                colorFilter = PorterDuffColorFilter(Color.argb(120, 255, 40, 80), PorterDuff.Mode.ADD)
            }
            val bPaint = Paint(drawPaint).apply {
                alpha = 110
                colorFilter = PorterDuffColorFilter(Color.argb(120, 40, 220, 255), PorterDuff.Mode.ADD)
            }
            targetCanvas.drawBitmap(working, srcRect, RectF(dstRect.left - shiftPx, dstRect.top, dstRect.right - shiftPx, dstRect.bottom), rPaint)
            targetCanvas.drawBitmap(working, srcRect, RectF(dstRect.left + shiftPx, dstRect.top, dstRect.right + shiftPx, dstRect.bottom), bPaint)
        }
        targetCanvas.restore()

        // Apply Vignette & Fade & Film Grain from Color Grading
        if (grading.vignette > 0.01f) {
            drawVignette(targetCanvas, canvasW, canvasH, grading.vignette)
        }
        if (grading.grain > 0.01f) {
            drawFilmGrain(targetCanvas, canvasW, canvasH, grading.grain, localOutUs)
        }

        // Apply Clip Effects Overlays (Flash, Light Leak, Lens Flare, VHS, Transitions)
        renderEffectsOverlay(allEffects, localOutUs, clip.durationUs, canvasW, canvasH, targetCanvas)

        // Apply Masks via DST_IN / DST_OUT compositing
        val activeMasks = clip.masks.filter { it.enabled }
        if (activeMasks.isNotEmpty()) {
            applyMasksToLayer(targetCanvas, activeMasks, clip, localOutUs, canvasW, canvasH)
        }

        targetCanvas.restoreToCount(outerSave)
        if (ownsBitmap && working !== bitmap) working.recycle()
    }

    private fun applyMasksToLayer(
        canvas: Canvas,
        masks: List<MaskShape>,
        clip: TimelineClip,
        localUs: Long,
        w: Float,
        h: Float
    ) {
        val animExp = AnimationEngine.evaluateProperty(clip, AnimatableProperty.MASK_EXPANSION, localUs)
        val animFeather = AnimationEngine.evaluateProperty(clip, AnimatableProperty.MASK_FEATHER, localUs)
        val animPosX = AnimationEngine.evaluateProperty(clip, AnimatableProperty.MASK_POS_X, localUs)
        val animPosY = AnimationEngine.evaluateProperty(clip, AnimatableProperty.MASK_POS_Y, localUs)

        for ((idx, mask) in masks.withIndex()) {
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(if (mask.invert) PorterDuff.Mode.DST_OUT else PorterDuff.Mode.DST_IN)
                alpha = (mask.opacity * 255).toInt().coerceIn(0, 255)
                val featherPx = ((if (idx == 0) animFeather else mask.feather) * min(w, h) * 0.25f)
                if (featherPx >= 1f) {
                    maskFilter = BlurMaskFilter(featherPx.coerceIn(1f, 80f), BlurMaskFilter.Blur.NORMAL)
                }
            }

            val cx = (if (idx == 0) animPosX else mask.posX) * w
            val cy = (if (idx == 0) animPosY else mask.posY) * h
            val exp = (if (idx == 0) animExp else mask.expansion) * min(w, h) * 0.35f
            val mw = (mask.scaleX * w * 0.5f + exp).coerceAtLeast(12f)
            val mh = (mask.scaleY * h * 0.5f + exp).coerceAtLeast(12f)

            val saveMask = canvas.saveLayer(0f, 0f, w, h, maskPaint)
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            canvas.save()
            canvas.rotate(mask.rotationDeg, cx, cy)
            when (mask.type) {
                MaskType.RECTANGLE -> {
                    val r = mask.cornerRadius * min(mw, mh)
                    canvas.drawRoundRect(cx - mw, cy - mh, cx + mw, cy + mh, r, r, fillPaint)
                }
                MaskType.CIRCLE -> {
                    val rad = min(mw, mh)
                    canvas.drawCircle(cx, cy, rad, fillPaint)
                }
                MaskType.ELLIPSE -> {
                    canvas.drawOval(cx - mw, cy - mh, cx + mw, cy + mh, fillPaint)
                }
                MaskType.LINEAR -> {
                    val grad = LinearGradient(
                        cx, cy - mh * 0.3f, cx, cy + mh * 0.3f,
                        Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP
                    )
                    fillPaint.shader = grad
                    canvas.drawRect(-w, -h, w * 2f, h * 2f, fillPaint)
                }
                MaskType.RADIAL -> {
                    val rad = max(mw, mh).coerceAtLeast(20f)
                    val grad = RadialGradient(
                        cx, cy, rad,
                        intArrayOf(Color.WHITE, Color.WHITE, Color.TRANSPARENT),
                        floatArrayOf(0f, 0.55f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    fillPaint.shader = grad
                    canvas.drawCircle(cx, cy, rad, fillPaint)
                }
                MaskType.POLYGON, MaskType.FREEHAND, MaskType.CUSTOM_BEZIER -> {
                    val path = buildMaskPolygonPath(mask, w, h)
                    canvas.drawPath(path, fillPaint)
                }
            }
            canvas.restore()
            canvas.restoreToCount(saveMask)
        }
    }

    fun buildMaskPolygonPath(mask: MaskShape, w: Float, h: Float): Path {
        val path = Path()
        val pts = mask.points
        if (pts.isEmpty()) return path
        path.moveTo(pts.first().x * w, pts.first().y * h)
        if (mask.type == MaskType.CUSTOM_BEZIER) {
            for (i in pts.indices) {
                val p0 = pts[i]
                val p1 = pts[(i + 1) % pts.size]
                path.cubicTo(
                    (p0.x + p0.handleOutX) * w, (p0.y + p0.handleOutY) * h,
                    (p1.x + p1.handleInX) * w, (p1.y + p1.handleInY) * h,
                    p1.x * w, p1.y * h
                )
            }
        } else {
            for (i in 1 until pts.size) {
                path.lineTo(pts[i].x * w, pts[i].y * h)
            }
            path.close()
        }
        return path
    }

    fun renderEffectsOverlay(
        effects: List<EffectInstance>,
        clipLocalUs: Long,
        clipDurationUs: Long,
        w: Float,
        h: Float,
        canvas: Canvas
    ) {
        val tSec = clipLocalUs / 1_000_000f
        for (fx in effects) {
            if (!fx.enabled) continue
            val inten = fx.intensity.coerceIn(0f, 1f)
            when (fx.type) {
                EffectType.FLASH, EffectType.WHITE_FLASH, EffectType.BLACK_FLASH, EffectType.TRANSITION_FLASH -> {
                    val fxDur = fx.durationUs.coerceAtLeast(80_000L)
                    val end = fx.startOffsetUs + fxDur
                    if (clipLocalUs in fx.startOffsetUs..end) {
                        val p = ((clipLocalUs - fx.startOffsetUs).toFloat() / fxDur.toFloat()).coerceIn(0f, 1f)
                        val fadeIn = fx.fadeInRatio.coerceIn(0.02f, 0.5f)
                        val env = if (p < fadeIn) p / fadeIn else ((1f - p) / (1f - fadeIn)).coerceIn(0f, 1f)
                        val color = when (fx.type) {
                            EffectType.WHITE_FLASH -> Color.WHITE
                            EffectType.BLACK_FLASH -> Color.BLACK
                            else -> fx.colorHex.toInt()
                        }
                        val paint = Paint().apply {
                            this.color = color
                            alpha = (env * inten * 255).toInt().coerceIn(0, 255)
                        }
                        canvas.drawRect(0f, 0f, w, h, paint)
                    }
                }
                EffectType.STROBE, EffectType.FLICKER -> {
                    val wave = (sin(tSec * fx.frequency * 6.283f) * 0.5f + 0.5f)
                    if (wave > 0.6f) {
                        val p = Paint().apply {
                            color = fx.colorHex.toInt()
                            alpha = ((wave - 0.6f) * 2.5f * inten * 180).toInt().coerceIn(0, 220)
                        }
                        canvas.drawRect(0f, 0f, w, h, p)
                    }
                }
                EffectType.LIGHT_LEAK, EffectType.TRANSITION_LIGHT_LEAK, EffectType.FILM_BURN -> {
                    val cx = w * (0.25f + 0.5f * sin(tSec * 1.1f) * 0.5f)
                    val cy = h * 0.25f
                    val grad = RadialGradient(
                        cx, cy, max(w, h) * 0.7f,
                        intArrayOf(
                            Color.argb((inten * 210).toInt(), 255, 110, 40),
                            Color.argb((inten * 130).toInt(), 255, 45, 95),
                            Color.TRANSPARENT
                        ),
                        floatArrayOf(0f, 0.45f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    val paint = Paint().apply { shader = grad }
                    canvas.drawRect(0f, 0f, w, h, paint)
                }
                EffectType.LENS_FLARE, EffectType.GLOW, EffectType.BLOOM, EffectType.LIGHT_RAYS, EffectType.GLARE, EffectType.CINEMATIC_GLOW -> {
                    val cx = w * 0.72f
                    val cy = h * 0.28f
                    val grad = RadialGradient(
                        cx, cy, max(w, h) * (0.35f + fx.radius * 0.4f),
                        intArrayOf(
                            Color.argb((inten * 170).toInt(), 255, 250, 220),
                            Color.argb((inten * 85).toInt(), 0, 229, 255),
                            Color.TRANSPARENT
                        ),
                        floatArrayOf(0f, 0.35f, 1f),
                        Shader.TileMode.CLAMP
                    )
                    val p = Paint().apply { shader = grad }
                    canvas.drawRect(0f, 0f, w, h, p)
                }
                EffectType.VHS, EffectType.RETRO_FILM -> {
                    val linePaint = Paint().apply {
                        color = Color.argb((inten * 55).toInt(), 255, 255, 255)
                        strokeWidth = 2f
                    }
                    var y = (tSec * 40f) % 8f
                    while (y < h) {
                        canvas.drawLine(0f, y, w, y, linePaint)
                        y += 8f
                    }
                }
                EffectType.VIGNETTE_FX -> drawVignette(canvas, w, h, inten)
                EffectType.FILM_GRAIN, EffectType.GRAIN_FX, EffectType.NOISE_FX -> drawFilmGrain(canvas, w, h, inten, clipLocalUs)
                EffectType.TRANSITION_FADE, EffectType.TRANSITION_DISSOLVE -> {
                    val dur = fx.durationUs.coerceAtLeast(100_000L)
                    if (clipLocalUs < dur) {
                        val alphaFade = (1f - (clipLocalUs.toFloat() / dur.toFloat())).coerceIn(0f, 1f)
                        canvas.drawColor(Color.argb((alphaFade * 255 * inten).toInt(), 0, 0, 0))
                    } else if (clipDurationUs - clipLocalUs < dur) {
                        val alphaFade = (1f - ((clipDurationUs - clipLocalUs).toFloat() / dur.toFloat())).coerceIn(0f, 1f)
                        canvas.drawColor(Color.argb((alphaFade * 255 * inten).toInt(), 0, 0, 0))
                    }
                }
                EffectType.TRANSITION_SWIPE, EffectType.TRANSITION_WHIP_PAN -> {
                    val dur = fx.durationUs.coerceAtLeast(100_000L)
                    if (clipLocalUs < dur) {
                        val prog = (clipLocalUs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                        val barX = w * prog
                        val wipePaint = Paint().apply { color = Color.BLACK }
                        canvas.drawRect(barX, 0f, w, h, wipePaint)
                    }
                }
                else -> Unit
            }
        }
    }

    fun renderTextClip(
        clip: TimelineClip,
        playheadUs: Long,
        canvasW: Float,
        canvasH: Float,
        targetCanvas: Canvas
    ) {
        val style = clip.textStyle ?: return
        val anim = clip.textAnimation ?: TextAnimationConfig()
        val localUs = (playheadUs - clip.startTimeUs).coerceIn(0L, clip.durationUs)
        val eval = AnimationEngine.evaluateAll(clip, localUs)

        val rawText = when (style.textCase) {
            TextCaseMode.NORMAL -> style.text
            TextCaseMode.UPPERCASE -> style.text.uppercase()
            TextCaseMode.LOWERCASE -> style.text.lowercase()
        }
        if (rawText.isEmpty()) return

        // Evaluate Text Animation progress
        val animDurUs = (anim.durationMs * 1000L).coerceIn(100_000L, clip.durationUs)
        val inProg = (localUs.toFloat() / animDurUs.toFloat()).coerceIn(0f, 1f)
        val outStartUs = (clip.durationUs - animDurUs).coerceAtLeast(0L)
        val outProg = if (localUs > outStartUs) ((localUs - outStartUs).toFloat() / animDurUs.toFloat()).coerceIn(0f, 1f) else 0f
        val easedIn = AnimationEngine.ease(inProg, anim.easing)

        var animAlpha = eval.opacity * style.opacity
        var animScale = 1f
        var animOffsetX = 0f
        var animOffsetY = 0f
        var visibleText = rawText
        val tSec = localUs / 1_000_000f

        when (anim.inAnimation) {
            TextAnimationType.FADE_IN -> animAlpha *= easedIn
            TextAnimationType.SLIDE_IN -> { animOffsetY += (1f - easedIn) * canvasH * 0.12f; animAlpha *= easedIn }
            TextAnimationType.POP_UP, TextAnimationType.SCALE_IN -> {
                animScale *= 0.4f + 0.6f * easedIn
                animAlpha *= easedIn
            }
            TextAnimationType.BOUNCE -> {
                val bounce = abs(sin(easedIn * Math.PI * 2.5)).toFloat() * (1f - easedIn) * 35f
                animOffsetY -= bounce
                animAlpha *= easedIn
            }
            TextAnimationType.JUMP -> {
                animOffsetY -= sin(easedIn * Math.PI).toFloat() * 48f * anim.intensity
            }
            TextAnimationType.TYPEWRITER, TextAnimationType.CHARACTER_REVEAL -> {
                val chars = (rawText.length * easedIn).toInt().coerceIn(0, rawText.length)
                visibleText = rawText.take(chars)
            }
            TextAnimationType.CURSOR_REVEAL -> {
                val chars = (rawText.length * easedIn).toInt().coerceIn(0, rawText.length)
                val cursor = if ((tSec * 3f).toInt() % 2 == 0) "|" else ""
                visibleText = rawText.take(chars) + if (chars < rawText.length) cursor else ""
            }
            TextAnimationType.WORD_REVEAL -> {
                val words = rawText.split(" ")
                val count = (words.size * easedIn).toInt().coerceIn(1, words.size)
                visibleText = words.take(count).joinToString(" ")
            }
            TextAnimationType.SHAKE -> {
                animOffsetX += sin(tSec * 45f) * 10f * anim.intensity
                animOffsetY += cos(tSec * 39f) * 8f * anim.intensity
            }
            TextAnimationType.FLOATING -> {
                animOffsetY += sin(tSec * 3.2f) * 14f * anim.intensity
            }
            TextAnimationType.FLICKER -> {
                if (sin(tSec * 38f) > 0.45f) animAlpha *= 0.35f
            }
            TextAnimationType.GLITCH -> {
                if (sin(tSec * 27f) > 0.7f) animOffsetX += 14f * anim.intensity
            }
            else -> Unit
        }
        if (anim.outAnimation == TextAnimationType.FADE_OUT && outProg > 0f) {
            animAlpha *= (1f - outProg)
        } else if (anim.outAnimation == TextAnimationType.SLIDE_OUT && outProg > 0f) {
            animOffsetY += outProg * canvasH * 0.12f
            animAlpha *= (1f - outProg)
        } else if (anim.outAnimation == TextAnimationType.SCALE_OUT && outProg > 0f) {
            animScale *= (1f - outProg * 0.6f)
            animAlpha *= (1f - outProg)
        }

        val scaleFactor = canvasW / 1080f
        val fontSizePx = style.fontSizeSp * 2.4f * scaleFactor
        val typefaceStyle = when {
            style.isBold && style.isItalic -> Typeface.BOLD_ITALIC
            style.isBold -> Typeface.BOLD
            style.isItalic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val baseTypeface = if (!style.customFontPath.isNullOrBlank()) {
            runCatching { Typeface.createFromFile(style.customFontPath) }.getOrDefault(Typeface.SANS_SERIF)
        } else {
            Typeface.SANS_SERIF
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = fontSizePx
            typeface = Typeface.create(baseTypeface, typefaceStyle)
            letterSpacing = style.letterSpacing + if (anim.inAnimation == TextAnimationType.TRACKING_ANIM) (1f - easedIn) * 0.3f else 0f
            isUnderlineText = style.isUnderline
            textAlign = when (style.alignH) {
                TextAlignH.LEFT -> Paint.Align.LEFT
                TextAlignH.CENTER -> Paint.Align.CENTER
                TextAlignH.RIGHT -> Paint.Align.RIGHT
            }
        }

        val lines = visibleText.split("\n")
        val lineHeight = fontSizePx * style.lineHeightMultiplier
        val maxLineW = lines.maxOfOrNull { textPaint.measureText(it) } ?: 0f
        val totalTextH = lines.size * lineHeight

        targetCanvas.save()
        val cx = canvasW * 0.5f + eval.posX * (canvasW * 0.5f) + animOffsetX
        val baseY = when (style.alignV) {
            TextAlignV.TOP -> canvasH * 0.16f
            TextAlignV.CENTER -> canvasH * 0.5f
            TextAlignV.BOTTOM -> canvasH * 0.82f
        } + eval.posY * (canvasH * 0.5f) + animOffsetY

        targetCanvas.translate(cx, baseY)
        targetCanvas.rotate(eval.rotationDeg)
        targetCanvas.scale(eval.scaleX * animScale, eval.scaleY * animScale)

        // Optional background box
        if (style.backgroundEnabled) {
            val pad = style.backgroundPadding * scaleFactor * 1.4f
            val bgLeft = when (style.alignH) {
                TextAlignH.LEFT -> -pad
                TextAlignH.CENTER -> -maxLineW / 2f - pad
                TextAlignH.RIGHT -> -maxLineW - pad
            }
            val bgRight = bgLeft + maxLineW + pad * 2f
            val bgTop = -totalTextH / 2f - pad
            val bgBottom = totalTextH / 2f + pad
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = style.backgroundColorHex.toInt()
                alpha = (style.backgroundOpacity * animAlpha * 255).toInt().coerceIn(0, 255)
            }
            val r = style.backgroundRadius * scaleFactor
            targetCanvas.drawRoundRect(bgLeft, bgTop, bgRight, bgBottom, r, r, bgPaint)
        }

        val startY = -totalTextH / 2f + fontSizePx * 0.82f
        for ((i, line) in lines.withIndex()) {
            val ly = startY + i * lineHeight
            if (style.glowEnabled) {
                val glowPaint = Paint(textPaint).apply {
                    color = style.glowColorHex.toInt()
                    alpha = (animAlpha * 180).toInt().coerceIn(0, 255)
                    maskFilter = BlurMaskFilter((style.glowRadius * scaleFactor).coerceAtLeast(2f), BlurMaskFilter.Blur.OUTER)
                }
                targetCanvas.drawText(line, 0f, ly, glowPaint)
            }
            if (style.shadowEnabled) {
                textPaint.setShadowLayer(
                    style.shadowBlur * scaleFactor,
                    style.shadowOffsetX * scaleFactor,
                    style.shadowOffsetY * scaleFactor,
                    style.shadowColorHex.toInt()
                )
            } else {
                textPaint.clearShadowLayer()
            }
            if (style.strokeEnabled && style.strokeWidth > 0f) {
                val strokePaint = Paint(textPaint).apply {
                    this.style = Paint.Style.STROKE
                    strokeWidth = style.strokeWidth * scaleFactor * 1.6f
                    strokeJoin = Paint.Join.ROUND
                    color = style.strokeColorHex.toInt()
                    alpha = (animAlpha * 255).toInt().coerceIn(0, 255)
                }
                targetCanvas.drawText(line, 0f, ly, strokePaint)
            }
            val fillPaint = Paint(textPaint).apply {
                this.style = Paint.Style.FILL
                if (style.useGradientFill) {
                    shader = LinearGradient(
                        -maxLineW / 2f, ly - fontSizePx, maxLineW / 2f, ly,
                        style.gradientStartHex.toInt(), style.gradientEndHex.toInt(),
                        Shader.TileMode.CLAMP
                    )
                } else {
                    color = style.fillColorHex.toInt()
                }
                alpha = (animAlpha * 255).toInt().coerceIn(0, 255)
            }
            targetCanvas.drawText(line, 0f, ly, fillPaint)
        }
        targetCanvas.restore()
    }

    private fun mergeColorGrading(
        base: ColorGradingConfig,
        adj: ColorGradingConfig?,
        eval: EvaluatedClipValues
    ): ColorGradingConfig {
        return base.copy(
            brightness = (eval.brightness + (adj?.brightness ?: 0f)).coerceIn(-1f, 1f),
            contrast = (eval.contrast + (adj?.contrast ?: 0f)).coerceIn(-1f, 1f),
            saturation = (eval.saturation + (adj?.saturation ?: 0f)).coerceIn(-1f, 1f),
            temperature = (eval.temperature + (adj?.temperature ?: 0f)).coerceIn(-1f, 1f),
            exposure = (base.exposure + (adj?.exposure ?: 0f)).coerceIn(-2f, 2f),
            vignette = (base.vignette + (adj?.vignette ?: 0f)).coerceIn(0f, 1f),
            grain = (base.grain + (adj?.grain ?: 0f)).coerceIn(0f, 1f),
            activeLutId = adj?.activeLutId ?: base.activeLutId
        )
    }

    private fun buildColorMatrixFilter(
        grading: ColorGradingConfig,
        effects: List<EffectInstance>,
        localUs: Long
    ): ColorMatrixColorFilter {
        val cm = ColorMatrix()

        // Exposure + Brightness + Highlights/Shadows approximation
        val expMul = 2f.pow(grading.exposure)
        val brightOffset = (grading.brightness * 120f) + (grading.shadows * 25f) + (grading.whites * 20f) + (grading.blacks * 20f)
        val c = 1f + grading.contrast + (grading.highlights * 0.25f)
        val t = (1f - c) * 128f + brightOffset
        cm.postConcat(ColorMatrix(floatArrayOf(
            c * expMul, 0f, 0f, 0f, t,
            0f, c * expMul, 0f, 0f, t,
            0f, 0f, c * expMul, 0f, t,
            0f, 0f, 0f, 1f, 0f
        )))

        // Saturation + Vibrance
        val sat = (1f + grading.saturation + grading.vibrance * 0.5f).coerceIn(0f, 2.5f)
        val satMatrix = ColorMatrix().apply { setSaturation(sat) }
        cm.postConcat(satMatrix)

        // Temperature & Tint
        val warm = grading.temperature * 35f
        val tintShift = grading.tint * 25f
        cm.postConcat(ColorMatrix(floatArrayOf(
            1f, 0f, 0f, 0f, warm,
            0f, 1f, 0f, 0f, -tintShift * 0.5f,
            0f, 0f, 1f, 0f, -warm,
            0f, 0f, 0f, 1f, 0f
        )))

        // Color Hue Shift FX
        val hueFx = effects.firstOrNull { it.type == EffectType.HUE_SHIFT }
        if (hueFx != null) {
            val angle = (hueFx.intensity * 180f) + (localUs / 1_000_000f) * 30f * hueFx.speedParam
            val rad = Math.toRadians(angle.toDouble())
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            cm.postConcat(ColorMatrix(floatArrayOf(
                0.213f + cosA * 0.787f - sinA * 0.213f, 0.715f - cosA * 0.715f - sinA * 0.715f, 0.072f - cosA * 0.072f + sinA * 0.928f, 0f, 0f,
                0.213f - cosA * 0.213f + sinA * 0.143f, 0.715f + cosA * 0.285f + sinA * 0.140f, 0.072f - cosA * 0.072f - sinA * 0.283f, 0f, 0f,
                0.213f - cosA * 0.213f - sinA * 0.787f, 0.715f - cosA * 0.715f + sinA * 0.715f, 0.072f + cosA * 0.928f + sinA * 0.072f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )))
        }
        return ColorMatrixColorFilter(cm)
    }

    private fun applyLutToBitmap(src: Bitmap, lut: LutPreset, intensity: Float): Bitmap {
        val w = src.width
        val h = src.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val c = px[i]
            val a = Color.alpha(c)
            if (a == 0) continue
            val mapped = LutParser.applyLutToRgb(
                lut,
                Color.red(c) / 255f,
                Color.green(c) / 255f,
                Color.blue(c) / 255f,
                intensity
            )
            px[i] = Color.argb(
                a,
                (mapped[0] * 255f).toInt().coerceIn(0, 255),
                (mapped[1] * 255f).toInt().coerceIn(0, 255),
                (mapped[2] * 255f).toInt().coerceIn(0, 255)
            )
        }
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun applyChromaKeyRemoval(src: Bitmap, key: ChromaKeyConfig): Bitmap {
        val w = src.width
        val h = src.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)

        // For AUTO_BG, sample corner background color dynamically so real portraits/objects isolate cleanly!
        val targetColor = if (key.mode == "AUTO_BG" && px.isNotEmpty()) px[0] else key.keyColorHex.toInt()
        val kr = Color.red(targetColor) / 255f
        val kg = Color.green(targetColor) / 255f
        val kb = Color.blue(targetColor) / 255f
        val tol = key.tolerance.coerceIn(0.05f, 0.85f)
        val feather = key.edgeFeather.coerceIn(0.01f, 0.4f)

        for (i in px.indices) {
            val c = px[i]
            val r = Color.red(c) / 255f
            val g = Color.green(c) / 255f
            val b = Color.blue(c) / 255f
            val dist = sqrt((r - kr) * (r - kr) + (g - kg) * (g - kg) + (b - kb) * (b - kb)) / 1.732f
            val alpha = when {
                dist < tol -> 0f
                dist < tol + feather -> (dist - tol) / feather
                else -> 1f
            }
            px[i] = Color.argb((alpha * 255).toInt().coerceIn(0, 255), Color.red(c), Color.green(c), Color.blue(c))
        }
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun computeShakeOffset(effects: List<EffectInstance>, localUs: Long, w: Float, h: Float): Pair<Float, Float> {
        val shake = effects.firstOrNull {
            it.type == EffectType.SHAKE || it.type == EffectType.CAMERA_SHAKE || it.type == EffectType.HANDHELD_MOVEMENT
        } ?: return 0f to 0f
        val t = localUs / 1_000_000f
        val amp = shake.intensity * (if (shake.type == EffectType.HANDHELD_MOVEMENT) 0.015f else 0.04f)
        val freq = if (shake.type == EffectType.HANDHELD_MOVEMENT) 3.5f else 18f * shake.speedParam
        return (sin(t * freq) * w * amp) to (cos(t * freq * 1.3f) * h * amp)
    }

    private fun maxBlurFromEffects(effects: List<EffectInstance>): Float {
        return effects.filter {
            it.type.category == EffectCategory.BLUR || it.type == EffectType.TRANSITION_BLUR
        }.maxOfOrNull { it.intensity } ?: 0f
    }

    /**
     * Multi-step bilinear downscale + upscale blur compatible with Android hardware Canvases.
     */
    private fun applyFastBlur(src: Bitmap, blurAmount: Float): Bitmap {
        val factor = (1f + blurAmount * 14f).coerceIn(1.5f, 18f)
        val downW = (src.width / factor).toInt().coerceAtLeast(8)
        val downH = (src.height / factor).toInt().coerceAtLeast(8)
        val small = Bitmap.createScaledBitmap(src, downW, downH, true)
        val restored = Bitmap.createScaledBitmap(small, src.width, src.height, true)
        if (small !== restored) small.recycle()
        return restored
    }

    private fun drawVignette(canvas: Canvas, w: Float, h: Float, amount: Float) {
        val grad = RadialGradient(
            w / 2f, h / 2f, max(w, h) * 0.72f,
            intArrayOf(Color.TRANSPARENT, Color.argb((amount * 210).toInt().coerceIn(0, 230), 0, 0, 0)),
            floatArrayOf(0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, w, h, Paint().apply { shader = grad })
    }

    private fun drawFilmGrain(canvas: Canvas, w: Float, h: Float, amount: Float, seedUs: Long) {
        val paint = Paint().apply {
            color = Color.argb((amount * 75).toInt().coerceIn(0, 100), 230, 230, 230)
            strokeWidth = 2f
        }
        var s = (seedUs / 16_000L).toInt() * 1103515245 + 12345
        repeat(180) {
            s = s * 1103515245 + 12345
            val x = ((s ushr 16) and 0x7FFF) / 32767f * w
            s = s * 1103515245 + 12345
            val y = ((s ushr 16) and 0x7FFF) / 32767f * h
            canvas.drawPoint(x, y, paint)
        }
    }

    private fun mapBlendMode(mode: BlendModeType): BlendMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        when (mode) {
            BlendModeType.NORMAL -> BlendMode.SRC_OVER
            BlendModeType.MULTIPLY -> BlendMode.MULTIPLY
            BlendModeType.SCREEN -> BlendMode.SCREEN
            BlendModeType.OVERLAY -> BlendMode.OVERLAY
            BlendModeType.DARKEN -> BlendMode.DARKEN
            BlendModeType.LIGHTEN -> BlendMode.LIGHTEN
            BlendModeType.COLOR_DODGE -> BlendMode.COLOR_DODGE
            BlendModeType.COLOR_BURN -> BlendMode.COLOR_BURN
            BlendModeType.DIFFERENCE -> BlendMode.DIFFERENCE
            BlendModeType.SOFT_LIGHT -> BlendMode.SOFT_LIGHT
            BlendModeType.HARD_LIGHT -> BlendMode.HARD_LIGHT
            BlendModeType.ADD -> BlendMode.PLUS
        }
    } else BlendMode.SRC_OVER
}
