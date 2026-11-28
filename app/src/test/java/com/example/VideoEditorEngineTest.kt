package com.example

import com.example.engine.*
import com.example.i18n.AppStringsProvider
import com.example.model.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class VideoEditorEngineTest {

    @Test
    fun `velocity engine normal reverse and curve integration`() {
        val normal2x = VelocityConfig(mode = VelocityMode.NORMAL, normalSpeed = 2.0f)
        assertEquals(2_500_000L, VelocityEngine.computeOutputDurationUs(5_000_000L, normal2x))

        val midOffset = VelocityEngine.mapOutputTimeToSourceOffsetUs(1_250_000L, 2_500_000L, 5_000_000L, normal2x, isReversed = false)
        assertEquals(2_500_000L, midOffset)

        val revOffset = VelocityEngine.mapOutputTimeToSourceOffsetUs(0L, 2_500_000L, 5_000_000L, normal2x, isReversed = true)
        assertEquals(5_000_000L, revOffset)

        val montagePts = VelocityEngine.presetPoints(VelocityPresetType.MONTAGE)
        val curveCfg = VelocityConfig(mode = VelocityMode.VELOCITY_CURVE, preset = VelocityPresetType.MONTAGE, points = montagePts)
        val curveDur = VelocityEngine.computeOutputDurationUs(4_000_000L, curveCfg)
        assertTrue("Curve output duration must be positive", curveDur > 500_000L)

        val src0 = VelocityEngine.mapOutputTimeToSourceOffsetUs(0L, curveDur, 4_000_000L, curveCfg, isReversed = false)
        val srcEnd = VelocityEngine.mapOutputTimeToSourceOffsetUs(curveDur, curveDur, 4_000_000L, curveCfg, isReversed = false)
        assertTrue(src0 < 100_000L)
        assertTrue(srcEnd >= 3_900_000L)
    }

    @Test
    fun `animation engine evaluates linear ease and bezier keyframes`() {
        var clip = TimelineClip(
            trackId = "t1",
            name = "Clip",
            type = ClipType.VIDEO,
            startTimeUs = 0L,
            durationUs = 4_000_000L,
            sourceDurationUs = 4_000_000L
        )
        clip = AnimationEngine.upsertKeyframe(clip, AnimatableProperty.SCALE_X, 0L, 1.0f, KeyframeInterpolation.LINEAR)
        clip = AnimationEngine.upsertKeyframe(clip, AnimatableProperty.SCALE_X, 2_000_000L, 3.0f, KeyframeInterpolation.BEZIER)

        val midVal = AnimationEngine.evaluateProperty(clip, AnimatableProperty.SCALE_X, 1_000_000L)
        assertEquals(2.0f, midVal, 0.05f)

        val endVal = AnimationEngine.evaluateProperty(clip, AnimatableProperty.SCALE_X, 3_500_000L)
        assertEquals(3.0f, endVal, 0.01f)

        val firstId = clip.keyframes.first().id
        val shifted = AnimationEngine.shiftKeyframes(clip, setOf(firstId), 500_000L)
        assertEquals(500_000L, shifted.keyframes.first { it.id == firstId }.timeOffsetUs)
    }

    @Test
    fun `timeline engine add split trim move link freeze and undo redo`() {
        val base = VideoProject(settings = ProjectSettings(name = "Test"))
        val asset = MediaAsset(name = "cam.mp4", uriString = "file:///cam.mp4", type = MediaType.VIDEO, durationUs = 6_000_000L)
        var project = base.copy(assets = listOf(asset))

        val undoRedo = UndoRedoManager()
        undoRedo.pushState(project)

        val (pAdded, clip) = TimelineEngine.addMediaToTimeline(project, asset, 0L)
        project = pAdded
        assertEquals(1, project.clips.size)
        assertEquals(6_000_000L, clip.durationUs)

        // Split at 2s
        undoRedo.pushState(project)
        project = TimelineEngine.splitClipAt(project, clip.id, 2_000_000L)
        assertEquals(2, project.clips.size)
        assertEquals(2_000_000L, project.clips[0].durationUs)
        assertEquals(4_000_000L, project.clips[1].durationUs)
        assertEquals(2_000_000L, project.clips[1].sourceStartUs)

        // Trim end to 3s
        project = TimelineEngine.trimClipEnd(project, project.clips[0].id, 3_000_000L, snapEnabled = false)
        assertEquals(3_000_000L, project.clips[0].durationUs)

        // Link audio & video on first clip
        project = TimelineEngine.toggleLinkAudioVideo(project, project.clips[0].id)
        assertEquals(3, project.clips.size)
        val linkedVideo = project.clips.first { it.id == project.clips[0].id }
        assertNotNull(linkedVideo.linkedClipId)

        // Move linked video clip -> linked audio moves together
        project = TimelineEngine.moveClip(project, linkedVideo.id, 1_000_000L, snapEnabled = false)
        val movedPartner = project.clips.first { it.id == linkedVideo.linkedClipId }
        assertEquals(1_000_000L, movedPartner.startTimeUs)

        // Freeze frame
        val (pFreeze, freezeClip) = TimelineEngine.createFreezeFrame(project, linkedVideo.id, 1_500_000L)
        assertNotNull(freezeClip)
        assertTrue(freezeClip!!.isFreezeFrame)
        assertEquals(4, pFreeze.clips.size)

        // Undo back to single clip
        val undone = undoRedo.undo(pFreeze)
        assertNotNull(undone)
        assertEquals(1, undone!!.clips.size)
        assertTrue(undoRedo.canRedo)
    }

    @Test
    fun `lut parser and auto captions srt export work accurately`() {
        val tempDir = createTempDirectory("kinocut_test").toFile()
        try {
            val cubeFile = File(tempDir, "test.cube")
            cubeFile.writeText(
                """
                TITLE "Test Warm"
                LUT_3D_SIZE 2
                0.0 0.0 0.0
                1.0 0.0 0.0
                0.0 1.0 0.0
                1.0 1.0 0.0
                0.0 0.0 1.0
                1.0 0.0 1.0
                0.0 1.0 1.0
                1.0 1.0 1.0
                """.trimIndent()
            )
            val lut = LutParser.parseCubeFile(cubeFile, "fallback")
            assertNotNull(lut)
            assertEquals("Test Warm", lut!!.name)
            assertEquals(2, lut.size)

            val rgb = LutParser.applyLutToRgb(lut, 1f, 0f, 0f, 1f)
            assertEquals(1f, rgb[0], 0.01f)
            assertEquals(0f, rgb[1], 0.01f)

            val (segments, clips) = AutoCaptionEngine.generateTimedCaptions(
                transcript = "Привет мир KinoCut Pro",
                startTimeUs = 0L,
                totalDurationUs = 4_000_000L,
                trackId = "t_text",
                splitByWord = true
            )
            assertEquals(4, segments.size)
            assertEquals(4, clips.size)

            val srtFile = File(tempDir, "subs.srt")
            AutoCaptionEngine.exportSubtitlesToSrt(segments, srtFile)
            val srtText = srtFile.readText()
            assertTrue(srtText.contains("00:00:00,000 -->"))
            assertTrue(srtText.contains("KinoCut"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `video project json serialization and language switching work`() {
        val ru = AppStringsProvider.get(AppLanguage.RU)
        val en = AppStringsProvider.get(AppLanguage.EN)
        assertEquals("RU", ru.languageCode)
        assertEquals("EN", en.languageCode)
        assertNotEquals(ru.newProject, en.newProject)

        val (w, h) = ProjectSettings.computeDimensions(AspectRatioPreset.RATIO_16_9, ResolutionPreset.UHD_4K, 0, 0)
        assertEquals(3840, w)
        assertEquals(2160, h)

        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val orig = VideoProject(
            settings = ProjectSettings(
                name = "Cinema Reel",
                aspectRatio = AspectRatioPreset.RATIO_9_16,
                resolutionPreset = ResolutionPreset.UHD_4K,
                fps = 60
            ),
            markers = listOf(Marker(timeUs = 1_000_000L, label = "Beat 1"))
        )
        val encoded = json.encodeToString(orig)
        val decoded = json.decodeFromString<VideoProject>(encoded)
        assertEquals(orig.settings.name, decoded.settings.name)
        assertEquals(60, decoded.settings.fps)
        assertEquals(1, decoded.markers.size)
    }
}
