package com.example.engine

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.*
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

sealed class ExportResultState {
    data object Idle : ExportResultState()
    data class Running(val progress: Float) : ExportResultState()
    data class Success(val outputPath: String, val galleryUri: Uri?, val srtPath: String?) : ExportResultState()
    data class Error(val message: String) : ExportResultState()
    data object Cancelled : ExportResultState()
}

class ExportEngine(
    private val context: Context,
    private val mediaManager: MediaManager
) {
    private val cancelFlag = AtomicBoolean(false)

    fun cancel() {
        cancelFlag.set(true)
    }

    fun estimateFileSizeBytes(project: VideoProject, settings: ExportSettings): Long {
        val durationSec = (project.totalDurationUs / 1_000_000.0).coerceAtLeast(1.0)
        val videoBps = settings.bitrateMbps * 1_000_000.0
        val audioBps = settings.audioQuality.bitrateBps.toDouble()
        return (((videoBps + audioBps) / 8.0) * durationSec).toLong()
    }

    fun resolveExportDimensions(project: VideoProject, settings: ExportSettings): Pair<Int, Int> {
        return ProjectSettings.computeDimensions(
            aspect = project.settings.aspectRatio,
            resPreset = settings.resolution,
            customW = project.settings.widthPx,
            customH = project.settings.heightPx
        )
    }

    suspend fun exportProject(
        project: VideoProject,
        settings: ExportSettings,
        onProgress: (Float) -> Unit
    ): ExportResultState = withContext(Dispatchers.IO) {
        cancelFlag.set(false)
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = project.settings.name.replace(Regex("[^a-zA-Z0-9_\\-а-яА-Я]"), "_").ifBlank { "KinoCut" }
        val outFile = File(exportsDir, "${safeName}_${System.currentTimeMillis()}.${settings.format.extension}")

        val (width, height) = resolveExportDimensions(project, settings)
        val fps = settings.fps.coerceIn(24, 120)
        val durationUs = project.totalDurationUs.coerceAtLeast(500_000L)
        val frameStepUs = 1_000_000L / fps
        val totalFrames = ((durationUs / frameStepUs).toInt()).coerceAtLeast(1)

        var videoEncoder: MediaCodec? = null
        var audioEncoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var inputSurface: android.view.Surface? = null

        val frameRetrievers = HashMap<String, MediaMetadataRetriever>()
        val photoCache = HashMap<String, Bitmap>()

        try {
            ExportForegroundService.update(context, project.settings.name, 0)

            // Pre-open retrievers for video assets for fast seek during export
            project.assets.filter { it.type == MediaType.VIDEO && it.localCachePath != null }.forEach { asset ->
                runCatching {
                    val r = MediaMetadataRetriever()
                    r.setDataSource(asset.localCachePath)
                    frameRetrievers[asset.id] = r
                }
            }

            // Configure Hardware Video Encoder (H.264 / H.265 with fallback to H.264)
            val chosenMime = selectSupportedVideoMime(settings.codec.mimeType)
            val videoFormat = MediaFormat.createVideoFormat(chosenMime, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, (settings.bitrateMbps * 1_000_000).toInt().coerceAtLeast(1_500_000))
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            videoEncoder = MediaCodec.createEncoderByType(chosenMime)
            videoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = videoEncoder.createInputSurface()
            videoEncoder.start()

            // Mix Audio PCM in memory & configure AAC encoder if project has audio clips
            val hasAudio = project.clips.any { it.type == ClipType.AUDIO || it.type == ClipType.VIDEO }
            val sampleRate = settings.audioQuality.sampleRate
            val mixedPcm = if (hasAudio) AudioEngine.mixProjectAudioToStereoPcm(project, sampleRate, durationUs) else ShortArray(0)

            if (mixedPcm.isNotEmpty()) {
                val audioFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 2).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, settings.audioQuality.bitrateBps)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
                }
                audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
                audioEncoder.configure(audioFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                audioEncoder.start()
            }

            val activeMuxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = activeMuxer
            var videoTrackIdx = -1
            var audioTrackIdx = -1
            var muxerStarted = false

            // Pre-encode AAC audio packets so audioFormat is known before muxer.start()
            val encodedAudioPackets = ArrayList<Pair<ByteArray, MediaCodec.BufferInfo>>()
            var encodedAudioFormat: MediaFormat? = null
            if (audioEncoder != null && mixedPcm.isNotEmpty()) {
                val aInfo = MediaCodec.BufferInfo()
                var sampleCursor = 0
                val samplesPerChunk = 1024 * 2
                var inputDone = false
                var outputDone = false
                while (!outputDone && !cancelFlag.get()) {
                    if (!inputDone) {
                        val inIdx = audioEncoder.dequeueInputBuffer(5_000)
                        if (inIdx >= 0) {
                            val buf = audioEncoder.getInputBuffer(inIdx)!!
                            buf.clear()
                            if (sampleCursor >= mixedPcm.size) {
                                audioEncoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val count = minOf(samplesPerChunk, mixedPcm.size - sampleCursor, buf.remaining() / 2)
                                val ptsUs = ((sampleCursor / 2).toLong() * 1_000_000L) / sampleRate
                                for (k in 0 until count) {
                                    val s = mixedPcm[sampleCursor + k]
                                    buf.put((s.toInt() and 0xFF).toByte())
                                    buf.put(((s.toInt() shr 8) and 0xFF).toByte())
                                }
                                audioEncoder.queueInputBuffer(inIdx, 0, count * 2, ptsUs, 0)
                                sampleCursor += count
                            }
                        }
                    }
                    val outIdx = audioEncoder.dequeueOutputBuffer(aInfo, 5_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            encodedAudioFormat = audioEncoder.outputFormat
                            audioTrackIdx = activeMuxer.addTrack(encodedAudioFormat)
                        }
                        outIdx >= 0 -> {
                            val outBuf = audioEncoder.getOutputBuffer(outIdx)
                            if (outBuf != null && aInfo.size > 0 && (aInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                                outBuf.position(aInfo.offset)
                                outBuf.limit(aInfo.offset + aInfo.size)
                                val bytes = ByteArray(aInfo.size)
                                outBuf.get(bytes)
                                val copyInfo = MediaCodec.BufferInfo().apply {
                                    set(0, aInfo.size, aInfo.presentationTimeUs, aInfo.flags)
                                }
                                encodedAudioPackets.add(bytes to copyInfo)
                            }
                            audioEncoder.releaseOutputBuffer(outIdx, false)
                            if ((aInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                        }
                    }
                }
            }

            val vInfo = MediaCodec.BufferInfo()
            val frameProvider: (MediaAsset, Long) -> Bitmap? = { asset, srcUs ->
                if (asset.type == MediaType.PHOTO) {
                    photoCache.getOrPut(asset.id) {
                        val path = asset.localCachePath
                        if (path != null) {
                            decodeScaledBitmap(path, width, height)
                                ?: Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
                        } else {
                            Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
                        }
                    }
                } else {
                    val r = frameRetrievers[asset.id]
                    r?.getFrameAtTime(srcUs.coerceAtLeast(0L), MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
            }

            // Encode Video Frames
            for (frameIdx in 0 until totalFrames) {
                if (cancelFlag.get()) {
                    outFile.delete()
                    return@withContext ExportResultState.Cancelled
                }
                val ptsUs = frameIdx * frameStepUs
                val canvas = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    inputSurface.lockHardwareCanvas()
                } else {
                    inputSurface.lockCanvas(null)
                }
                try {
                    RenderingCompositor.renderProjectFrame(
                        project = project,
                        playheadUs = ptsUs,
                        outWidth = width,
                        outHeight = height,
                        frameProvider = frameProvider,
                        targetCanvas = canvas
                    )
                } finally {
                    inputSurface.unlockCanvasAndPost(canvas)
                }

                drainVideoEncoder(videoEncoder, vInfo, activeMuxer, { fmt ->
                    videoTrackIdx = activeMuxer.addTrack(fmt)
                    activeMuxer.start()
                    muxerStarted = true
                }, { videoTrackIdx }, { muxerStarted }, endOfStream = false)

                val p = ((frameIdx + 1).toFloat() / totalFrames.toFloat()) * 0.92f
                onProgress(p)
                if (frameIdx % 12 == 0) {
                    ExportForegroundService.update(context, project.settings.name, (p * 100).toInt())
                }
            }

            videoEncoder.signalEndOfInputStream()
            drainVideoEncoder(videoEncoder, vInfo, activeMuxer, { fmt ->
                videoTrackIdx = activeMuxer.addTrack(fmt)
                activeMuxer.start()
                muxerStarted = true
            }, { videoTrackIdx }, { muxerStarted }, endOfStream = true)

            if (muxerStarted && audioTrackIdx >= 0) {
                for ((bytes, info) in encodedAudioPackets) {
                    activeMuxer.writeSampleData(audioTrackIdx, ByteBuffer.wrap(bytes), info)
                }
            }

            onProgress(0.98f)
            if (muxerStarted) {
                runCatching { activeMuxer.stop() }
            }
            runCatching { activeMuxer.release() }
            muxer = null

            // Export SRT sidecar if project has subtitles
            var srtPath: String? = null
            if (settings.exportSubtitlesSrt && project.subtitles.isNotEmpty()) {
                val srtFile = File(exportsDir, "${safeName}.srt")
                AutoCaptionEngine.exportSubtitlesToSrt(project.subtitles, srtFile)
                srtPath = srtFile.absolutePath
            }

            // Save to Android Gallery via MediaStore
            val galleryUri = if (settings.saveToGallery) {
                saveVideoToGallery(outFile, "${safeName}.${settings.format.extension}")
            } else null

            onProgress(1f)
            ExportResultState.Success(outFile.absolutePath, galleryUri, srtPath)
        } catch (e: Exception) {
            ExportResultState.Error(e.message ?: "Hardware encoder error")
        } finally {
            ExportForegroundService.stop(context)
            frameRetrievers.values.forEach { runCatching { it.release() } }
            photoCache.values.forEach { runCatching { if (!it.isRecycled) it.recycle() } }
            runCatching { inputSurface?.release() }
            runCatching { videoEncoder?.stop(); videoEncoder?.release() }
            runCatching { audioEncoder?.stop(); audioEncoder?.release() }
            runCatching { muxer?.release() }
        }
    }

    private fun decodeScaledBitmap(path: String, reqW: Int, reqH: Int): Bitmap? {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(path, bounds)
        var sample = 1
        while (bounds.outWidth / sample > reqW * 2 && bounds.outHeight / sample > reqH * 2) {
            sample *= 2
        }
        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        return android.graphics.BitmapFactory.decodeFile(path, opts)
    }

    private fun drainVideoEncoder(
        encoder: MediaCodec,
        info: MediaCodec.BufferInfo,
        muxer: MediaMuxer,
        onFormat: (MediaFormat) -> Unit,
        getTrackIdx: () -> Int,
        isMuxerStarted: () -> Boolean,
        endOfStream: Boolean
    ) {
        while (true) {
            val outIdx = encoder.dequeueOutputBuffer(info, if (endOfStream) 10_000 else 0)
            if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream) break
            } else if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                onFormat(encoder.outputFormat)
            } else if (outIdx >= 0) {
                val buf = encoder.getOutputBuffer(outIdx)
                if (buf != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && isMuxerStarted()) {
                    buf.position(info.offset)
                    buf.limit(info.offset + info.size)
                    muxer.writeSampleData(getTrackIdx(), buf, info)
                }
                encoder.releaseOutputBuffer(outIdx, false)
                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
            }
        }
    }

    private fun selectSupportedVideoMime(preferred: String): String {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        val hasPreferred = list.codecInfos.any { info ->
            info.isEncoder && info.supportedTypes.any { it.equals(preferred, ignoreCase = true) }
        }
        return if (hasPreferred) preferred else MediaFormat.MIMETYPE_VIDEO_AVC
    }

    private fun saveVideoToGallery(file: File, displayName: String): Uri? {
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/KinoCutPro")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { inp -> inp.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        } catch (_: Exception) {
            null
        }
    }
}
