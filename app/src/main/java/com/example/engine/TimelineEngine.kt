package com.example.engine

import com.example.model.*
import java.util.UUID
import kotlin.math.abs

class UndoRedoManager(private val maxHistory: Int = 80) {
    private val undoStack = ArrayDeque<VideoProject>()
    private val redoStack = ArrayDeque<VideoProject>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun pushState(previousProject: VideoProject) {
        if (undoStack.lastOrNull() == previousProject) return
        undoStack.addLast(previousProject)
        while (undoStack.size > maxHistory) undoStack.removeFirst()
        redoStack.clear()
    }

    fun undo(current: VideoProject): VideoProject? {
        val prev = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(current)
        return prev
    }

    fun redo(current: VideoProject): VideoProject? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(current)
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}

object TimelineEngine {

    fun frameDurationUs(fps: Int): Long = (1_000_000L / fps.coerceAtLeast(1)).coerceAtLeast(1_000L)

    fun snapTimeUs(
        candidateUs: Long,
        project: VideoProject,
        excludeClipIds: Set<String> = emptySet(),
        snapEnabled: Boolean = true,
        thresholdUs: Long = 160_000L
    ): Long {
        if (!snapEnabled) return candidateUs.coerceAtLeast(0L)
        val targets = buildList {
            add(0L)
            add(project.playheadUs)
            project.inPointUs?.let { add(it) }
            project.outPointUs?.let { add(it) }
            project.markers.forEach { add(it.timeUs) }
            project.clips.filter { it.id !in excludeClipIds }.forEach {
                add(it.startTimeUs)
                add(it.endTimeUs)
            }
        }
        val nearest = targets.minByOrNull { abs(it - candidateUs) } ?: return candidateUs.coerceAtLeast(0L)
        return if (abs(nearest - candidateUs) <= thresholdUs) nearest.coerceAtLeast(0L)
        else candidateUs.coerceAtLeast(0L)
    }

    fun findOrCreateTrackFor(project: VideoProject, clipType: ClipType): Pair<VideoProject, Track> {
        val targetType = when (clipType) {
            ClipType.VIDEO -> TrackType.VIDEO
            ClipType.IMAGE -> TrackType.OVERLAY
            ClipType.AUDIO -> TrackType.AUDIO
            ClipType.TEXT -> TrackType.TEXT
            ClipType.ADJUSTMENT -> TrackType.ADJUSTMENT
            ClipType.EFFECT -> TrackType.EFFECT
        }
        val existing = project.tracks.firstOrNull { it.type == targetType && !it.isLocked }
            ?: project.tracks.firstOrNull { it.type == TrackType.VIDEO && !it.isLocked }
        if (existing != null) return project to existing

        val newTrack = Track(
            id = UUID.randomUUID().toString(),
            name = "${targetType.name.take(3)}${project.tracks.count { it.type == targetType } + 1}",
            type = targetType,
            index = project.tracks.size
        )
        return project.copy(tracks = project.tracks + newTrack) to newTrack
    }

    fun addMediaToTimeline(
        project: VideoProject,
        asset: MediaAsset,
        atTimeUs: Long = project.playheadUs,
        targetTrackId: String? = null
    ): Pair<VideoProject, TimelineClip> {
        val clipType = when (asset.type) {
            MediaType.VIDEO -> ClipType.VIDEO
            MediaType.PHOTO -> ClipType.IMAGE
            MediaType.AUDIO -> ClipType.AUDIO
            else -> ClipType.IMAGE
        }
        val (projWithTrack, resolvedTrack) = if (targetTrackId != null) {
            val found = project.tracks.firstOrNull { it.id == targetTrackId }
            if (found != null) project to found else findOrCreateTrackFor(project, clipType)
        } else {
            // If adding VIDEO and V1 already has something at playhead, put at end of V1 for convenience unless overlay track requested
            val v1 = project.tracks.firstOrNull { it.type == TrackType.VIDEO }
            if (clipType == ClipType.VIDEO && v1 != null && !v1.isLocked) {
                project to v1
            } else {
                findOrCreateTrackFor(project, clipType)
            }
        }

        val trackClips = projWithTrack.clips.filter { it.trackId == resolvedTrack.id }
        val nonOverlappingStart = if (atTimeUs == 0L && trackClips.isNotEmpty() && resolvedTrack.type == TrackType.VIDEO) {
            trackClips.maxOf { it.endTimeUs }
        } else {
            val candidate = atTimeUs.coerceAtLeast(0L)
            val collides = trackClips.any { candidate in it.startTimeUs until it.endTimeUs }
            if (collides) trackClips.maxOf { it.endTimeUs } else candidate
        }

        val duration = if (asset.type == MediaType.PHOTO) 5_000_000L else asset.durationUs.coerceAtLeast(500_000L)
        val newClip = TimelineClip(
            id = UUID.randomUUID().toString(),
            trackId = resolvedTrack.id,
            assetId = asset.id,
            name = asset.name,
            type = clipType,
            startTimeUs = nonOverlappingStart,
            durationUs = duration,
            sourceStartUs = 0L,
            sourceDurationUs = duration,
            velocity = VelocityConfig(sourceFps = asset.fps.toInt().coerceIn(24, 120))
        )
        return projWithTrack.copy(clips = projWithTrack.clips + newClip) to newClip
    }

    fun splitClipAt(project: VideoProject, clipId: String, splitTimeUs: Long): VideoProject {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project
        val track = project.tracks.firstOrNull { it.id == clip.trackId }
        if (track?.isLocked == true) return project
        val minPartUs = 100_000L
        if (splitTimeUs <= clip.startTimeUs + minPartUs || splitTimeUs >= clip.endTimeUs - minPartUs) return project

        val leftDuration = splitTimeUs - clip.startTimeUs
        val rightDuration = clip.endTimeUs - splitTimeUs
        val frac = leftDuration.toDouble() / clip.durationUs.toDouble()
        val splitSourceDelta = (clip.sourceDurationUs * frac).toLong()

        val leftClip = clip.copy(
            durationUs = leftDuration,
            sourceDurationUs = splitSourceDelta.coerceAtLeast(50_000L),
            keyframes = clip.keyframes.filter { it.timeOffsetUs <= leftDuration }
        )
        val rightClip = clip.copy(
            id = UUID.randomUUID().toString(),
            startTimeUs = splitTimeUs,
            durationUs = rightDuration,
            sourceStartUs = clip.sourceStartUs + splitSourceDelta,
            sourceDurationUs = (clip.sourceDurationUs - splitSourceDelta).coerceAtLeast(50_000L),
            keyframes = clip.keyframes
                .filter { it.timeOffsetUs >= leftDuration }
                .map { it.copy(id = UUID.randomUUID().toString(), timeOffsetUs = it.timeOffsetUs - leftDuration) }
        )

        val updatedClips = project.clips.flatMap {
            if (it.id == clipId) listOf(leftClip, rightClip) else listOf(it)
        }
        return project.copy(clips = updatedClips)
    }

    fun trimClipStart(project: VideoProject, clipId: String, newStartUs: Long, snapEnabled: Boolean): VideoProject {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project
        if (project.tracks.firstOrNull { it.id == clip.trackId }?.isLocked == true) return project
        val snapped = snapTimeUs(newStartUs, project, setOf(clipId), snapEnabled)
        val minDuration = 120_000L
        val clampedStart = snapped.coerceIn(0L, clip.endTimeUs - minDuration)
        val delta = clampedStart - clip.startTimeUs
        val newDuration = (clip.endTimeUs - clampedStart).coerceAtLeast(minDuration)
        val updated = clip.copy(
            startTimeUs = clampedStart,
            durationUs = newDuration,
            sourceStartUs = (clip.sourceStartUs + delta).coerceAtLeast(0L),
            sourceDurationUs = if (clip.type == ClipType.VIDEO || clip.type == ClipType.AUDIO) {
                (clip.sourceDurationUs - delta).coerceAtLeast(minDuration)
            } else newDuration,
            keyframes = clip.keyframes.mapNotNull { kf ->
                val shifted = kf.timeOffsetUs - delta
                if (shifted in 0L..newDuration) kf.copy(timeOffsetUs = shifted) else null
            }
        )
        return project.copy(clips = project.clips.map { if (it.id == clipId) updated else it })
    }

    fun trimClipEnd(project: VideoProject, clipId: String, newEndUs: Long, snapEnabled: Boolean): VideoProject {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project
        if (project.tracks.firstOrNull { it.id == clip.trackId }?.isLocked == true) return project
        val snapped = snapTimeUs(newEndUs, project, setOf(clipId), snapEnabled)
        val minDuration = 120_000L
        val clampedEnd = snapped.coerceAtLeast(clip.startTimeUs + minDuration)
        val newDuration = clampedEnd - clip.startTimeUs
        val updated = clip.copy(
            durationUs = newDuration,
            sourceDurationUs = if (clip.type == ClipType.IMAGE || clip.type == ClipType.TEXT || clip.type == ClipType.ADJUSTMENT || clip.type == ClipType.EFFECT) {
                newDuration
            } else {
                (clip.sourceDurationUs + (newDuration - clip.durationUs)).coerceAtLeast(minDuration)
            },
            keyframes = clip.keyframes.filter { it.timeOffsetUs <= newDuration }
        )
        return project.copy(clips = project.clips.map { if (it.id == clipId) updated else it })
    }

    fun moveClip(
        project: VideoProject,
        clipId: String,
        newStartUs: Long,
        newTrackId: String? = null,
        snapEnabled: Boolean = true
    ): VideoProject {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project
        if (project.tracks.firstOrNull { it.id == clip.trackId }?.isLocked == true) return project
        val targetTrackId = newTrackId ?: clip.trackId
        if (project.tracks.firstOrNull { it.id == targetTrackId }?.isLocked == true) return project

        val snappedStart = snapTimeUs(newStartUs, project, setOf(clipId), snapEnabled)
        val delta = snappedStart - clip.startTimeUs

        val updatedClips = project.clips.map { c ->
            when {
                c.id == clipId -> c.copy(startTimeUs = snappedStart, trackId = targetTrackId)
                clip.linkedClipId != null && c.id == clip.linkedClipId ->
                    c.copy(startTimeUs = (c.startTimeUs + delta).coerceAtLeast(0L))
                else -> c
            }
        }
        return project.copy(clips = updatedClips)
    }

    fun duplicateClip(project: VideoProject, clipId: String): Pair<VideoProject, TimelineClip?> {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project to null
        val dup = clip.copy(
            id = UUID.randomUUID().toString(),
            startTimeUs = clip.endTimeUs,
            linkedClipId = null,
            keyframes = clip.keyframes.map { it.copy(id = UUID.randomUUID().toString()) },
            effects = clip.effects.map { it.copy(id = UUID.randomUUID().toString()) },
            masks = clip.masks.map { it.copy(id = UUID.randomUUID().toString()) }
        )
        return project.copy(clips = project.clips + dup) to dup
    }

    fun deleteClips(project: VideoProject, clipIds: Set<String>): VideoProject {
        val unlockedIds = clipIds.filter { id ->
            val c = project.clips.firstOrNull { it.id == id } ?: return@filter false
            project.tracks.firstOrNull { it.id == c.trackId }?.isLocked != true
        }.toSet()
        return project.copy(
            clips = project.clips.filterNot { it.id in unlockedIds }.map { c ->
                if (c.linkedClipId in unlockedIds) c.copy(linkedClipId = null) else c
            }
        )
    }

    fun createFreezeFrame(project: VideoProject, clipId: String, atTimeUs: Long): Pair<VideoProject, TimelineClip?> {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project to null
        val localUs = (atTimeUs - clip.startTimeUs).coerceIn(0L, clip.durationUs)
        val sourceFreezeUs = clip.sourceStartUs + VelocityEngine.mapOutputTimeToSourceOffsetUs(
            localUs, clip.durationUs, clip.sourceDurationUs, clip.velocity, clip.isReversed
        )
        val freezeClip = clip.copy(
            id = UUID.randomUUID().toString(),
            name = "${clip.name} [Freeze]",
            startTimeUs = clip.endTimeUs,
            durationUs = 3_000_000L,
            isFreezeFrame = true,
            freezeFrameTimeUs = sourceFreezeUs,
            linkedClipId = null
        )
        return project.copy(clips = project.clips + freezeClip) to freezeClip
    }

    fun createReplayClip(project: VideoProject, clipId: String): Pair<VideoProject, TimelineClip?> {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project to null
        val replayClip = clip.copy(
            id = UUID.randomUUID().toString(),
            name = "${clip.name} [Replay]",
            startTimeUs = clip.endTimeUs,
            isReversed = false,
            linkedClipId = null
        )
        return project.copy(clips = project.clips + replayClip) to replayClip
    }

    fun toggleLinkAudioVideo(project: VideoProject, clipId: String): VideoProject {
        val clip = project.clips.firstOrNull { it.id == clipId } ?: return project
        if (clip.linkedClipId != null) {
            val partnerId = clip.linkedClipId
            return project.copy(clips = project.clips.map {
                if (it.id == clipId || it.id == partnerId) it.copy(linkedClipId = null) else it
            })
        }
        // Extract linked audio track clip if video clip has an asset
        if (clip.type == ClipType.VIDEO && clip.assetId != null) {
            val (projWithAudioTrack, audioTrack) = findOrCreateTrackFor(project, ClipType.AUDIO)
            val audioClipId = UUID.randomUUID().toString()
            val audioClip = TimelineClip(
                id = audioClipId,
                trackId = audioTrack.id,
                assetId = clip.assetId,
                linkedClipId = clip.id,
                name = "${clip.name} (Audio)",
                type = ClipType.AUDIO,
                startTimeUs = clip.startTimeUs,
                durationUs = clip.durationUs,
                sourceStartUs = clip.sourceStartUs,
                sourceDurationUs = clip.sourceDurationUs,
                velocity = clip.velocity,
                audioConfig = clip.audioConfig
            )
            val updatedClips = projWithAudioTrack.clips.map {
                if (it.id == clip.id) it.copy(linkedClipId = audioClipId, audioConfig = it.audioConfig.copy(volume = 0f))
                else it
            } + audioClip
            return projWithAudioTrack.copy(clips = updatedClips)
        }
        return project
    }
}
