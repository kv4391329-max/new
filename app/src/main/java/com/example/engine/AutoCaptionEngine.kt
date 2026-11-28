package com.example.engine

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.model.*
import java.io.File
import java.util.Locale
import java.util.UUID

object AutoCaptionEngine {

    fun isSpeechRecognitionAvailable(context: Context): Boolean =
        SpeechRecognizer.isRecognitionAvailable(context)

    fun startDictation(
        context: Context,
        languageCode: String,
        onPartial: (String) -> Unit,
        onResult: (String) -> Unit,
        onError: (String) -> Unit
    ): SpeechRecognizer? {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError("Speech recognition service unavailable on this device")
            return null
        }
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        val localeTag = if (languageCode == "RU") "ru-RU" else "en-US"
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                onError("SpeechRecognizer error code: $error")
            }
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) onResult(text)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (text.isNotBlank()) onPartial(text)
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        recognizer.startListening(intent)
        return recognizer
    }

    /**
     * Converts a recognized transcript or phrase into timed SubtitleSegments & Text TimelineClips,
     * either as full sentences or split word-by-word for dynamic Reels/TikTok captions.
     */
    fun generateTimedCaptions(
        transcript: String,
        startTimeUs: Long,
        totalDurationUs: Long,
        trackId: String,
        splitByWord: Boolean,
        style: TextStyleConfig = defaultCaptionStyle(),
        animation: TextAnimationConfig = TextAnimationConfig(inAnimation = TextAnimationType.POP_UP, durationMs = 180L)
    ): Pair<List<SubtitleSegment>, List<TimelineClip>> {
        val clean = transcript.trim()
        if (clean.isEmpty()) return emptyList<SubtitleSegment>() to emptyList()

        val chunks = if (splitByWord) {
            clean.split(Regex("\\s+")).filter { it.isNotBlank() }
        } else {
            // Split into short 3-4 word phrases
            val words = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
            words.chunked(3).map { it.joinToString(" ") }
        }
        if (chunks.isEmpty()) return emptyList<SubtitleSegment>() to emptyList()

        val durPerChunk = (totalDurationUs.coerceAtLeast(chunks.size * 350_000L) / chunks.size).coerceAtLeast(300_000L)
        val segments = ArrayList<SubtitleSegment>()
        val clips = ArrayList<TimelineClip>()

        chunks.forEachIndexed { idx, chunkText ->
            val segStart = startTimeUs + idx * durPerChunk
            val segEnd = segStart + durPerChunk
            val clipId = UUID.randomUUID().toString()
            segments.add(
                SubtitleSegment(
                    clipId = clipId,
                    startTimeUs = segStart,
                    endTimeUs = segEnd,
                    text = chunkText,
                    words = chunkText.split(" ")
                )
            )
            clips.add(
                TimelineClip(
                    id = clipId,
                    trackId = trackId,
                    name = "CC: ${chunkText.take(18)}",
                    type = ClipType.TEXT,
                    startTimeUs = segStart,
                    durationUs = durPerChunk,
                    sourceDurationUs = durPerChunk,
                    textStyle = style.copy(text = chunkText),
                    textAnimation = animation
                )
            )
        }
        return segments to clips
    }

    fun exportSubtitlesToSrt(segments: List<SubtitleSegment>, outFile: File): File {
        val sb = StringBuilder()
        segments.sortedBy { it.startTimeUs }.forEachIndexed { index, seg ->
            sb.append(index + 1).append('\n')
            sb.append(formatSrtTime(seg.startTimeUs)).append(" --> ").append(formatSrtTime(seg.endTimeUs)).append('\n')
            sb.append(seg.text).append("\n\n")
        }
        outFile.writeText(sb.toString(), Charsets.UTF_8)
        return outFile
    }

    private fun formatSrtTime(us: Long): String {
        val msTotal = (us / 1000L).coerceAtLeast(0L)
        val h = msTotal / 3_600_000
        val m = (msTotal % 3_600_000) / 60_000
        val s = (msTotal % 60_000) / 1000
        val ms = msTotal % 1000
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, ms)
    }

    fun defaultCaptionStyle(): TextStyleConfig = TextStyleConfig(
        text = "Caption",
        fontSizeSp = 36f,
        isBold = true,
        alignV = TextAlignV.BOTTOM,
        fillColorHex = 0xFFFFFFFF,
        strokeEnabled = true,
        strokeColorHex = 0xFF000000,
        strokeWidth = 5f,
        backgroundEnabled = true,
        backgroundColorHex = 0xFF090B0F,
        backgroundOpacity = 0.72f,
        backgroundPadding = 12f,
        backgroundRadius = 10f
    )
}
