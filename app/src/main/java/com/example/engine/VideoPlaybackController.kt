package com.example.engine

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.ExoPlayer
import com.example.model.*

/**
 * Coordinates hardware audio/video ExoPlayer streams synced to the Timeline Playhead,
 * applying live velocity playback speed and track audio mute/volume/ducking levels.
 */
class VideoPlaybackController(context: Context) {
    private val audioPlayers = mutableMapOf<String, ExoPlayer>()
    private val appContext = context.applicationContext

    fun syncAudioPlayback(
        project: VideoProject,
        playheadUs: Long,
        isPlaying: Boolean,
        playbackRateMultiplier: Float
    ) {
        val trackMap = project.tracks.associateBy { it.id }
        val activeAudioClips = project.clips.filter { clip ->
            val track = trackMap[clip.trackId]
            track != null && !track.isMuted &&
                (clip.type == ClipType.AUDIO || clip.type == ClipType.VIDEO) &&
                clip.assetId != null &&
                playheadUs in clip.startTimeUs until clip.endTimeUs
        }

        val activeIds = activeAudioClips.map { it.id }.toSet()
        // Pause & release inactive players
        val iterator = audioPlayers.entries.iterator()
        while (iterator.hasNext()) {
            val (clipId, player) = iterator.next()
            if (clipId !in activeIds) {
                player.pause()
                player.release()
                iterator.remove()
            }
        }

        if (!isPlaying) {
            audioPlayers.values.forEach { if (it.isPlaying) it.pause() }
            return
        }

        for (clip in activeAudioClips) {
            val track = trackMap[clip.trackId] ?: continue
            val asset = project.assets.firstOrNull { it.id == clip.assetId } ?: continue
            val gain = AudioEngine.computeEffectiveClipGain(project, clip, track, playheadUs)
            val player = audioPlayers.getOrPut(clip.id) {
                ExoPlayer.Builder(appContext).build().apply {
                    setMediaItem(MediaItem.fromUri(Uri.parse(asset.uriString)))
                    prepare()
                }
            }
            val localOutUs = (playheadUs - clip.startTimeUs).coerceIn(0L, clip.durationUs)
            val targetSrcMs = (clip.sourceStartUs + VelocityEngine.mapOutputTimeToSourceOffsetUs(
                localOutUs, clip.durationUs, clip.sourceDurationUs, clip.velocity, clip.isReversed
            )) / 1000L

            if (kotlin.math.abs(player.currentPosition - targetSrcMs) > 280L) {
                player.seekTo(targetSrcMs.coerceAtLeast(0L))
            }
            val normU = (localOutUs.toFloat() / clip.durationUs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            val velSpeed = VelocityEngine.evaluateSpeed(clip.velocity, normU)
            val finalSpeed = (velSpeed * kotlin.math.abs(playbackRateMultiplier)).coerceIn(0.1f, 8f)
            player.playbackParameters = PlaybackParameters(finalSpeed)
            player.volume = gain.coerceIn(0f, 1f)
            if (!player.isPlaying) player.play()
        }
    }

    fun releaseAll() {
        audioPlayers.values.forEach { runCatching { it.release() } }
        audioPlayers.clear()
    }
}
