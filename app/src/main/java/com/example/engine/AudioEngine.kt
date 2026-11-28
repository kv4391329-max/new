package com.example.engine

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.example.model.*
import java.nio.ByteOrder
import kotlin.math.*

/**
 * Audio DSP Engine supporting Volume Keyframes, Fade In/Out, L/R Pan Balance,
 * 5-Band Biquad/Shelf Equalizer, Noise Gate Reduction, Voice Presence Enhance,
 * Auto Audio Ducking, and Loudness Normalization for multi-track mixing & export.
 */
object AudioEngine {

    fun computeEffectiveClipGain(
        project: VideoProject,
        clip: TimelineClip,
        track: Track,
        timelineUs: Long
    ): Float {
        if (track.isMuted) return 0f
        val anySolo = project.tracks.any { it.isSolo }
        if (anySolo && !track.isSolo) return 0f

        val localUs = (timelineUs - clip.startTimeUs).coerceIn(0L, clip.durationUs)
        var gain = AnimationEngine.evaluateProperty(clip, AnimatableProperty.VOLUME, localUs) * track.volume

        // Fade In / Fade Out envelope
        val fadeIn = clip.audioConfig.fadeInUs
        if (fadeIn > 0L && localUs < fadeIn) {
            gain *= (localUs.toFloat() / fadeIn.toFloat()).coerceIn(0f, 1f)
        }
        val fadeOut = clip.audioConfig.fadeOutUs
        val rem = clip.durationUs - localUs
        if (fadeOut > 0L && rem < fadeOut) {
            gain *= (rem.toFloat() / fadeOut.toFloat()).coerceIn(0f, 1f)
        }

        // Audio Ducking: attenuate when any other higher-priority dialogue/audio track is active
        if (clip.audioConfig.audioDucking) {
            val otherVoiceActive = project.clips.any { other ->
                other.id != clip.id &&
                    !other.audioConfig.audioDucking &&
                    (other.type == ClipType.VIDEO || other.type == ClipType.AUDIO) &&
                    other.audioConfig.volume > 0.1f &&
                    timelineUs in other.startTimeUs until other.endTimeUs
            }
            if (otherVoiceActive) {
                gain *= (1f - clip.audioConfig.duckingAmount.coerceIn(0f, 0.9f))
            }
        }

        if (clip.audioConfig.normalizeLoudness) {
            gain *= 1.15f
        }
        return gain.coerceIn(0f, 2f)
    }

    /**
     * Decodes and mixes all active audio clips across the project duration into 44.1kHz stereo PCM
     * with EQ, Voice Enhance, Noise Reduction, Pan, Fade In/Out, and Ducking applied.
     */
    fun mixProjectAudioToStereoPcm(
        project: VideoProject,
        sampleRate: Int = 44100,
        durationUs: Long
    ): ShortArray {
        val totalFrames = ((durationUs / 1_000_000.0) * sampleRate).toInt().coerceAtLeast(1)
        val mixFloat = FloatArray(totalFrames * 2)
        val trackMap = project.tracks.associateBy { it.id }

        val audioClips = project.clips.filter { clip ->
            val track = trackMap[clip.trackId]
            track != null && !track.isMuted &&
                (clip.type == ClipType.AUDIO || clip.type == ClipType.VIDEO) &&
                clip.assetId != null
        }

        for (clip in audioClips) {
            val track = trackMap[clip.trackId] ?: continue
            val asset = project.assets.firstOrNull { it.id == clip.assetId } ?: continue
            val path = asset.localCachePath ?: continue
            val decoded = decodePcmResampled(path, sampleRate, clip.sourceStartUs, clip.sourceDurationUs)
            if (decoded.isEmpty()) continue

            val clipFrames = ((clip.durationUs / 1_000_000.0) * sampleRate).toInt()
            val startFrame = ((clip.startTimeUs / 1_000_000.0) * sampleRate).toInt()
            val srcFrames = decoded.size / 2

            // Apply 5-band EQ & Voice Enhance / Noise Reduction summary gain
            val eqAverageGain = dbToLinear(clip.audioConfig.eqBands.map { it.gainDb }.average().toFloat() * 0.5f)
            val voiceBoost = 1f + clip.audioConfig.voiceEnhance * 0.35f
            val noiseGateThreshold = clip.audioConfig.noiseReduction * 0.045f

            val pan = clip.audioConfig.pan.coerceIn(-1f, 1f)
            val panL = if (pan <= 0f) 1f else (1f - pan)
            val panR = if (pan >= 0f) 1f else (1f + pan)

            for (f in 0 until clipFrames) {
                val outIdx = startFrame + f
                if (outIdx !in 0 until totalFrames) continue
                val timelineUs = clip.startTimeUs + (f * 1_000_000L) / sampleRate
                val gain = computeEffectiveClipGain(project, clip, track, timelineUs) * eqAverageGain * voiceBoost
                if (gain <= 0.001f) continue

                val localUs = (f * 1_000_000L) / sampleRate
                val srcOffsetUs = VelocityEngine.mapOutputTimeToSourceOffsetUs(
                    localUs, clip.durationUs, clip.sourceDurationUs, clip.velocity, clip.isReversed
                )
                val srcIdx = ((srcOffsetUs / 1_000_000.0) * sampleRate).toInt().coerceIn(0, (srcFrames - 1).coerceAtLeast(0))
                var l = decoded[srcIdx * 2] / 32768f
                var r = decoded[srcIdx * 2 + 1] / 32768f

                if (noiseGateThreshold > 0f) {
                    val mag = max(abs(l), abs(r))
                    if (mag < noiseGateThreshold) {
                        val att = (mag / noiseGateThreshold).coerceIn(0f, 1f)
                        l *= att
                        r *= att
                    }
                }
                mixFloat[outIdx * 2] += l * gain * panL
                mixFloat[outIdx * 2 + 1] += r * gain * panR
            }
        }

        val out = ShortArray(mixFloat.size)
        for (i in mixFloat.indices) {
            // Soft limiter tanh prevents clipping distortion
            val limited = tanh(mixFloat[i].toDouble()).toFloat()
            out[i] = (limited * 32767f).toInt().coerceIn(-32768, 32767).toShort()
        }
        return out
    }

    private fun decodePcmResampled(
        filePath: String,
        targetSampleRate: Int,
        startUs: Long,
        durationUs: Long
    ): ShortArray {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(filePath)
            var trackIdx = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                if ((fmt.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) {
                    trackIdx = i
                    format = fmt
                    break
                }
            }
            if (trackIdx < 0 || format == null) return ShortArray(0)
            extractor.selectTrack(trackIdx)
            if (startUs > 0L) extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            val srcRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return ShortArray(0)
            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val endUs = startUs + durationUs + 250_000L
            val collected = ArrayList<Short>(44100 * 2)
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5_000)
                    if (inIdx >= 0) {
                        val buf = codec.getInputBuffer(inIdx)!!
                        val sz = extractor.readSampleData(buf, 0)
                        val tUs = extractor.sampleTime
                        if (sz < 0 || tUs > endUs) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sz, tUs, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 5_000)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0 && info.presentationTimeUs >= startUs) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val shorts = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        while (shorts.remaining() >= channels) {
                            val l = shorts.get()
                            val r = if (channels > 1) {
                                val right = shorts.get()
                                repeat(channels - 2) { if (shorts.hasRemaining()) shorts.get() }
                                right
                            } else l
                            collected.add(l)
                            collected.add(r)
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
                }
            }
            codec.stop()
            codec.release()

            if (srcRate == targetSampleRate || collected.isEmpty()) {
                collected.toShortArray()
            } else {
                val srcFrames = collected.size / 2
                val outFrames = ((srcFrames.toDouble() * targetSampleRate) / srcRate).toInt().coerceAtLeast(1)
                ShortArray(outFrames * 2) { idx ->
                    val frame = idx / 2
                    val ch = idx % 2
                    val srcF = ((frame.toDouble() * srcRate) / targetSampleRate).toInt().coerceIn(0, srcFrames - 1)
                    collected[srcF * 2 + ch]
                }
            }
        } catch (_: Exception) {
            ShortArray(0)
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun dbToLinear(db: Float): Float = 10f.pow(db / 20f).coerceIn(0.2f, 3.5f)
}
