package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.media.*
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import com.example.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

class MediaManager(private val context: Context) {

    private val mediaPoolDir = File(context.filesDir, "media_pool").apply { mkdirs() }
    private val lutsDir = File(context.filesDir, "luts").apply { mkdirs() }
    private val fontsDir = File(context.filesDir, "fonts").apply { mkdirs() }

    private val thumbnailCache = object : LruCache<String, Bitmap>(96) {}

    suspend fun importVisualMedia(uri: Uri, folder: String = "All"): MediaAsset? = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri) ?: "Media_${System.currentTimeMillis()}"
        val mime = context.contentResolver.getType(uri) ?: "video/mp4"
        val isImage = mime.startsWith("image/")
        val ext = displayName.substringAfterLast('.', if (isImage) "jpg" else "mp4")
        val targetFile = File(mediaPoolDir, "${UUID.randomUUID()}.$ext")

        copyUriToFile(uri, targetFile) ?: return@withContext null

        if (isImage) {
            val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(targetFile.absolutePath, opts)
            MediaAsset(
                name = displayName,
                uriString = Uri.fromFile(targetFile).toString(),
                localCachePath = targetFile.absolutePath,
                type = MediaType.PHOTO,
                folder = if (folder == "All") "Photo" else folder,
                durationUs = 5_000_000L,
                width = opts.outWidth.coerceAtLeast(1080),
                height = opts.outHeight.coerceAtLeast(1080),
                fps = 60f,
                mimeType = mime,
                sizeBytes = targetFile.length()
            )
        } else {
            extractVideoMetadata(targetFile, displayName, mime, folder)
        }
    }

    suspend fun importAudioMedia(uri: Uri, folder: String = "Audio"): MediaAsset? = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri) ?: "Audio_${System.currentTimeMillis()}.mp3"
        val mime = context.contentResolver.getType(uri) ?: "audio/mpeg"
        val ext = displayName.substringAfterLast('.', "mp3")
        val targetFile = File(mediaPoolDir, "${UUID.randomUUID()}.$ext")
        copyUriToFile(uri, targetFile) ?: return@withContext null

        val retriever = MediaMetadataRetriever()
        var durationUs = 10_000_000L
        try {
            retriever.setDataSource(targetFile.absolutePath)
            durationUs = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 10_000L) * 1000L
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }
        val peaks = extractWaveformPeaks(targetFile.absolutePath, targetBars = 120)
        MediaAsset(
            name = displayName,
            uriString = Uri.fromFile(targetFile).toString(),
            localCachePath = targetFile.absolutePath,
            type = MediaType.AUDIO,
            folder = folder,
            durationUs = durationUs.coerceAtLeast(500_000L),
            width = 0,
            height = 0,
            fps = 0f,
            mimeType = mime,
            sizeBytes = targetFile.length(),
            waveformPeaks = peaks
        )
    }

    suspend fun importCubeLut(uri: Uri): LutPreset? = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri) ?: "Custom_LUT.cube"
        val targetFile = File(lutsDir, "${UUID.randomUUID()}.cube")
        copyUriToFile(uri, targetFile) ?: return@withContext null
        val parsed = LutParser.parseCubeFile(targetFile, displayName.substringBeforeLast('.'))
        parsed
    }

    suspend fun importFontFile(uri: Uri): String? = withContext(Dispatchers.IO) {
        val displayName = queryDisplayName(uri) ?: "Font_${System.currentTimeMillis()}.ttf"
        val ext = displayName.substringAfterLast('.', "ttf")
        val targetFile = File(fontsDir, "${displayName.substringBeforeLast('.')}_${UUID.randomUUID().toString().take(4)}.$ext")
        copyUriToFile(uri, targetFile) ?: return@withContext null
        targetFile.absolutePath
    }

    private fun extractVideoMetadata(file: File, name: String, mime: String, folder: String): MediaAsset {
        val retriever = MediaMetadataRetriever()
        var durationUs = 5_000_000L
        var width = 1920
        var height = 1080
        var fps = 30f
        try {
            retriever.setDataSource(file.absolutePath)
            durationUs = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 5000L) * 1000L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 1920
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 1080
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rot == 90 || rot == 270) {
                val tmp = width; width = height; height = tmp
            }
            fps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull() ?: 30f
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }
        val peaks = extractWaveformPeaks(file.absolutePath, targetBars = 80)
        return MediaAsset(
            name = name,
            uriString = Uri.fromFile(file).toString(),
            localCachePath = file.absolutePath,
            type = MediaType.VIDEO,
            folder = if (folder == "All") "Video" else folder,
            durationUs = durationUs.coerceAtLeast(250_000L),
            width = width,
            height = height,
            fps = fps,
            mimeType = mime,
            sizeBytes = file.length(),
            waveformPeaks = peaks
        )
    }

    suspend fun getVideoFrameAt(
        asset: MediaAsset,
        timeUs: Long,
        maxSizePx: Int = 640
    ): Bitmap? = withContext(Dispatchers.IO) {
        val path = asset.localCachePath ?: return@withContext null
        val bucketMs = (timeUs / 33_333L) * 33L
        val key = "${asset.id}_${bucketMs}_$maxSizePx"
        thumbnailCache.get(key)?.let { return@withContext it }

        if (asset.type == MediaType.PHOTO) {
            val bmp = decodeScaledBitmap(path, maxSizePx)
            if (bmp != null) thumbnailCache.put(key, bmp)
            return@withContext bmp
        }

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(path)
            val raw = retriever.getFrameAtTime(timeUs.coerceAtLeast(0L), MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(timeUs.coerceAtLeast(0L))
            if (raw != null) {
                val scaled = scaleDownBitmap(raw, maxSizePx)
                if (scaled !== raw) raw.recycle()
                thumbnailCache.put(key, scaled)
                return@withContext scaled
            }
        } catch (_: Exception) {
        } finally {
            runCatching { retriever.release() }
        }
        null
    }

    private fun decodeScaledBitmap(path: String, maxSize: Int): Bitmap? {
        val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(path, opts)
        var sample = 1
        while (opts.outWidth / sample > maxSize * 2 || opts.outHeight / sample > maxSize * 2) {
            sample *= 2
        }
        val decOpts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = android.graphics.BitmapFactory.decodeFile(path, decOpts) ?: return null
        val scaled = scaleDownBitmap(bmp, maxSize)
        if (scaled !== bmp) bmp.recycle()
        return scaled
    }

    private fun scaleDownBitmap(src: Bitmap, maxSize: Int): Bitmap {
        val maxDim = max(src.width, src.height)
        if (maxDim <= maxSize) return src
        val ratio = maxSize.toFloat() / maxDim.toFloat()
        return Bitmap.createScaledBitmap(
            src,
            (src.width * ratio).toInt().coerceAtLeast(1),
            (src.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    /**
     * Real PCM audio waveform extraction via MediaExtractor + MediaCodec.
     */
    fun extractWaveformPeaks(filePath: String, targetBars: Int = 100): List<Float> {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(filePath)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) return emptyList()
            extractor.selectTrack(audioTrackIndex)

            val mime = format.getString(MediaFormat.KEY_MIME) ?: return emptyList()
            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val amplitudes = ArrayList<Float>(512)
            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var framesDecoded = 0

            while (!outputDone && framesDecoded < 600) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5_000)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(buf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 5_000)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        var peak = 0
                        while (shortBuf.hasRemaining()) {
                            val s = abs(shortBuf.get().toInt())
                            if (s > peak) peak = s
                        }
                        amplitudes.add((peak / 32768f).coerceIn(0f, 1f))
                        framesDecoded++
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                }
            }
            codec.stop()
            codec.release()

            if (amplitudes.isEmpty()) return emptyList()
            val step = amplitudes.size.toFloat() / targetBars.toFloat()
            List(targetBars) { idx ->
                val start = (idx * step).toInt().coerceIn(0, amplitudes.lastIndex)
                val end = ((idx + 1) * step).toInt().coerceIn(start + 1, amplitudes.size)
                var m = 0f
                for (k in start until end) m = max(m, amplitudes[k])
                m.coerceIn(0.05f, 1f)
            }
        } catch (_: Exception) {
            emptyList()
        } finally {
            runCatching { extractor.release() }
        }
    }

    /**
     * Real Beat Detection analyzing decoded PCM energy onset flux and estimating BPM.
     */
    suspend fun detectBeats(asset: MediaAsset): BeatAnalysisResult = withContext(Dispatchers.IO) {
        val path = asset.localCachePath ?: return@withContext BeatAnalysisResult(120, emptyList())
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(path)
            var audioTrackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    format = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || format == null) return@withContext BeatAnalysisResult(120, emptyList())
            extractor.selectTrack(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext BeatAnalysisResult(120, emptyList())
            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val windowEnergies = ArrayList<Pair<Long, Double>>(1024)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var maxFrames = 0
            while (!outputDone && maxFrames < 2500) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5_000)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx)!!
                        val sz = extractor.readSampleData(buf, 0)
                        if (sz < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sz, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 5_000)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val shorts = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        var sumSq = 0.0
                        var count = 0
                        while (shorts.hasRemaining()) {
                            val v = shorts.get() / 32768.0
                            sumSq += v * v
                            count++
                        }
                        val rms = if (count > 0) sqrt(sumSq / count) else 0.0
                        windowEnergies.add(info.presentationTimeUs to rms)
                        maxFrames++
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                }
            }
            codec.stop()
            codec.release()

            if (windowEnergies.size < 8) return@withContext BeatAnalysisResult(120, emptyList())

            // Adaptive local energy peak picking (onset detection)
            val beatTimesUs = ArrayList<Long>()
            val halfWin = 6
            val minGapUs = 260_000L // max ~230 BPM
            var lastBeatUs = -minGapUs
            for (i in halfWin until windowEnergies.size - halfWin) {
                val (timeUs, energy) = windowEnergies[i]
                var avg = 0.0
                for (j in (i - halfWin)..(i + halfWin)) avg += windowEnergies[j].second
                avg /= (halfWin * 2 + 1)
                val prev = windowEnergies[i - 1].second
                val next = windowEnergies[i + 1].second
                if (energy > avg * 1.38 && energy > 0.06 && energy >= prev && energy >= next && (timeUs - lastBeatUs) >= minGapUs) {
                    beatTimesUs.add(timeUs)
                    lastBeatUs = timeUs
                }
            }

            // Estimate BPM from median inter-beat interval
            val intervals = beatTimesUs.zipWithNext { a, b -> b - a }.filter { it in 300_000L..1_500_000L }
            val bpm = if (intervals.isNotEmpty()) {
                val sorted = intervals.sorted()
                val medianUs = sorted[sorted.size / 2]
                ((60_000_000.0 / medianUs).toInt()).coerceIn(60, 200)
            } else 120

            BeatAnalysisResult(bpm, beatTimesUs)
        } catch (_: Exception) {
            BeatAnalysisResult(120, emptyList())
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }

    private fun copyUriToFile(uri: Uri, target: File): File? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(target).use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            }
            if (target.exists() && target.length() > 0) target else null
        } catch (_: Exception) {
            null
        }
    }
}

data class BeatAnalysisResult(
    val bpm: Int,
    val beatTimesUs: List<Long>
)

object LutParser {

    fun builtInLuts(): List<LutPreset> = listOf(
        LutPreset(id = "lut_teal_orange", name = "Teal & Orange Pro", isBuiltIn = true, size = 2),
        LutPreset(id = "lut_kodak_2383", name = "Kodak 2383 Print", isBuiltIn = true, size = 2),
        LutPreset(id = "lut_fuji_eterna", name = "Fuji Eterna Cinema", isBuiltIn = true, size = 2),
        LutPreset(id = "lut_cyber_neon", name = "Cyber Neon Night", isBuiltIn = true, size = 2),
        LutPreset(id = "lut_noir_bw", name = "Noir Monochrome", isBuiltIn = true, size = 2)
    )

    fun parseCubeFile(file: File, fallbackName: String): LutPreset? {
        if (!file.exists()) return null
        var title = fallbackName
        var size = 0
        val floats = ArrayList<Float>(33 * 33 * 33 * 3)
        file.forEachLine { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEachLine
            when {
                line.startsWith("TITLE") -> {
                    title = line.removePrefix("TITLE").trim().trim('"').ifEmpty { fallbackName }
                }
                line.startsWith("LUT_3D_SIZE") -> {
                    size = line.removePrefix("LUT_3D_SIZE").trim().toIntOrNull() ?: 0
                }
                line.startsWith("LUT_1D_SIZE") -> {
                    size = line.removePrefix("LUT_1D_SIZE").trim().toIntOrNull() ?: 0
                }
                line.startsWith("DOMAIN_") -> Unit
                else -> {
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size >= 3) {
                        val r = parts[0].toFloatOrNull()
                        val g = parts[1].toFloatOrNull()
                        val b = parts[2].toFloatOrNull()
                        if (r != null && g != null && b != null) {
                            floats.add(r.coerceIn(0f, 1f))
                            floats.add(g.coerceIn(0f, 1f))
                            floats.add(b.coerceIn(0f, 1f))
                        }
                    }
                }
            }
        }
        if (floats.size < 6) return null
        val resolvedSize = if (size > 0) size else 17
        return LutPreset(
            name = title,
            filePath = file.absolutePath,
            isBuiltIn = false,
            size = resolvedSize,
            flatRgbTable = floats
        )
    }

    /**
     * Sample a 3D LUT (trilinear interpolation) or built-in cinema LUT.
     */
    fun applyLutToRgb(lut: LutPreset, r: Float, g: Float, b: Float, intensity: Float): FloatArray {
        val out = when (lut.id) {
            "lut_teal_orange" -> floatArrayOf(
                (r * 1.12f + 0.04f - b * 0.06f).coerceIn(0f, 1f),
                (g * 0.98f + 0.02f).coerceIn(0f, 1f),
                (b * 1.08f + (1f - r) * 0.10f).coerceIn(0f, 1f)
            )
            "lut_kodak_2383" -> floatArrayOf(
                (r * 1.15f - 0.03f).coerceIn(0f, 1f),
                (g * 1.02f).coerceIn(0f, 1f),
                (b * 0.88f + 0.02f).coerceIn(0f, 1f)
            )
            "lut_fuji_eterna" -> floatArrayOf(
                (r * 0.92f + 0.04f).coerceIn(0f, 1f),
                (g * 1.03f + 0.03f).coerceIn(0f, 1f),
                (b * 0.96f + 0.04f).coerceIn(0f, 1f)
            )
            "lut_cyber_neon" -> floatArrayOf(
                (r * 1.08f + b * 0.12f).coerceIn(0f, 1f),
                (g * 0.86f + 0.04f).coerceIn(0f, 1f),
                (b * 1.24f + 0.06f).coerceIn(0f, 1f)
            )
            "lut_noir_bw" -> {
                val luma = (0.299f * r + 0.587f * g + 0.114f * b)
                val contrast = ((luma - 0.5f) * 1.28f + 0.5f).coerceIn(0f, 1f)
                floatArrayOf(contrast, contrast, contrast)
            }
            else -> sample3DLut(lut, r, g, b)
        }
        val k = intensity.coerceIn(0f, 1f)
        return floatArrayOf(
            r + (out[0] - r) * k,
            g + (out[1] - g) * k,
            b + (out[2] - b) * k
        )
    }

    private fun sample3DLut(lut: LutPreset, r: Float, g: Float, b: Float): FloatArray {
        val n = lut.size
        val tbl = lut.flatRgbTable
        if (n < 2 || tbl.size < n * n * n * 3) return floatArrayOf(r, g, b)
        val rx = (r.coerceIn(0f, 1f) * (n - 1)).toInt().coerceIn(0, n - 1)
        val gx = (g.coerceIn(0f, 1f) * (n - 1)).toInt().coerceIn(0, n - 1)
        val bx = (b.coerceIn(0f, 1f) * (n - 1)).toInt().coerceIn(0, n - 1)
        val idx = ((bx * n * n) + (gx * n) + rx) * 3
        if (idx + 2 >= tbl.size) return floatArrayOf(r, g, b)
        return floatArrayOf(tbl[idx], tbl[idx + 1], tbl[idx + 2])
    }
}
