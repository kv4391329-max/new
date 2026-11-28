package com.example.asr

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process
import com.example.data.VoiceSettings
import com.k2fsa.sherpa.onnx.EndpointConfig
import com.k2fsa.sherpa.onnx.EndpointRule
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sqrt

data class VoiceEngineState(
  val isListening: Boolean = false,
  val isLoadingModel: Boolean = false,
  val confirmedText: String = "",
  val draftText: String = "",
  val rmsLevel: Float = 0f,
  val equalizerBars: List<Float> = List(7) { 0.08f },
  val errorMessage: String? = null,
)

class SherpaVoiceEngine(context: Context) {

  private val appContext = context.applicationContext
  private val modelManager = ModelManager(appContext)
  private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  private val _state = MutableStateFlow(VoiceEngineState())
  val state: StateFlow<VoiceEngineState> = _state.asStateFlow()

  private val recognizerLock = Any()
  @Volatile private var recognizer: OnlineRecognizer? = null
  @Volatile private var activeStream: OnlineStream? = null

  private val isRecordingFlag = AtomicBoolean(false)
  private var recordingThread: Thread? = null
  private var idleReleaseJob: Job? = null
  private var modelInitJob: Job? = null

  @Volatile private var currentSettings: VoiceSettings = VoiceSettings()
  @Volatile private var currentIsNumericField: Boolean = false
  @Volatile private var lastRawDraft: String = ""

  private val pendingPreBufferLock = Any()
  private val pendingPreBuffer = ArrayDeque<FloatArray>(MAX_PREBUFFER_CHUNKS)

  fun startSession(
    settings: VoiceSettings,
    isNumericField: Boolean,
    autoStart: Boolean,
    clearExistingText: Boolean = true,
  ) {
    idleReleaseJob?.cancel()
    idleReleaseJob = null
    currentSettings = settings
    currentIsNumericField = isNumericField

    if (clearExistingText) {
      lastRawDraft = ""
      _state.update {
        it.copy(
          confirmedText = "",
          draftText = "",
          rmsLevel = 0f,
          equalizerBars = List(7) { 0.08f },
          errorMessage = null,
        )
      }
    }

    ensureRecognizerLoadedAsync()

    if (autoStart) {
      startRecording()
    } else {
      _state.update { it.copy(isListening = false, rmsLevel = 0f, equalizerBars = List(7) { 0.08f }) }
    }
  }

  fun updateSettings(settings: VoiceSettings) {
    currentSettings = settings
  }

  fun toggleListening() {
    if (isRecordingFlag.get()) {
      pauseListening()
    } else {
      startRecording()
    }
  }

  fun startRecording() {
    if (isRecordingFlag.get()) return
    idleReleaseJob?.cancel()
    idleReleaseJob = null
    ensureRecognizerLoadedAsync()

    isRecordingFlag.set(true)
    _state.update { it.copy(isListening = true, errorMessage = null) }

    val thread =
      Thread(
        { runAudioAndDecodeLoop() },
        "RuVoiceAudioThread",
      )
    recordingThread = thread
    thread.start()
  }

  fun pauseListening() {
    if (!isRecordingFlag.getAndSet(false)) return
    joinRecordingThread()
    finalizePendingDraftLocked()
    _state.update {
      it.copy(
        isListening = false,
        rmsLevel = 0f,
        equalizerBars = List(7) { 0.08f },
      )
    }
  }

  fun consumeFinalCommitText(): String {
    val current = _state.value
    val commitText =
      RussianTextPostProcessor.buildCommitText(
        confirmed = current.confirmedText,
        draft = current.draftText,
        autoPunctuation = currentSettings.autoPunctuationEnabled,
        isNumericField = currentIsNumericField,
      )
    stopAndClear(scheduleModelUnload = true)
    return commitText
  }

  fun stopAndClear(scheduleModelUnload: Boolean = true) {
    isRecordingFlag.set(false)
    joinRecordingThread()

    synchronized(pendingPreBufferLock) { pendingPreBuffer.clear() }
    synchronized(recognizerLock) {
      activeStream?.release()
      activeStream = null
    }

    lastRawDraft = ""
    _state.value = VoiceEngineState()

    if (scheduleModelUnload) {
      scheduleIdleModelRelease()
    }
  }

  fun releaseAllImmediately() {
    idleReleaseJob?.cancel()
    modelInitJob?.cancel()
    stopAndClear(scheduleModelUnload = false)
    synchronized(recognizerLock) {
      recognizer?.release()
      recognizer = null
    }
  }

  private fun ensureRecognizerLoadedAsync() {
    if (recognizer != null) return
    if (modelInitJob?.isActive == true) return

    _state.update { it.copy(isLoadingModel = true, errorMessage = null) }
    modelInitJob =
      engineScope.launch(Dispatchers.IO) {
        try {
          val paths = modelManager.ensureModelExtracted()
          val numThreads = minOf(4, maxOf(2, Runtime.getRuntime().availableProcessors() / 2))
          val modelConfig =
            OnlineModelConfig(
              transducer =
                OnlineTransducerModelConfig(
                  encoder = paths.encoderPath,
                  decoder = paths.decoderPath,
                  joiner = paths.joinerPath,
                ),
              tokens = paths.tokensPath,
              numThreads = numThreads,
              debug = false,
              provider = "cpu",
              modelType = "zipformer2",
            )
          val recognizerConfig =
            OnlineRecognizerConfig(
              featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
              modelConfig = modelConfig,
              endpointConfig =
                EndpointConfig(
                  rule1 =
                    EndpointRule(
                      mustContainNonSilence = false,
                      minTrailingSilence = 2.4f,
                      minUtteranceLength = 0.0f,
                    ),
                  rule2 =
                    EndpointRule(
                      mustContainNonSilence = true,
                      minTrailingSilence = 1.1f,
                      minUtteranceLength = 0.0f,
                    ),
                  rule3 =
                    EndpointRule(
                      mustContainNonSilence = false,
                      minTrailingSilence = 0.0f,
                      minUtteranceLength = 25.0f,
                    ),
                ),
              enableEndpoint = true,
              decodingMethod = "greedy_search",
            )
          val created = OnlineRecognizer(assetManager = null, config = recognizerConfig)
          synchronized(recognizerLock) {
            recognizer = created
            if (isRecordingFlag.get() && activeStream == null) {
              activeStream = created.createStream()
            }
          }
          _state.update { it.copy(isLoadingModel = false) }
        } catch (t: Throwable) {
          isRecordingFlag.set(false)
          _state.update {
            it.copy(
              isLoadingModel = false,
              isListening = false,
              errorMessage = t.localizedMessage ?: "Model initialization failed",
            )
          }
        }
      }
  }

  @SuppressLint("MissingPermission")
  private fun runAudioAndDecodeLoop() {
    Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)

    val minBufferBytes =
      AudioRecord.getMinBufferSize(
        SAMPLE_RATE,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
      )
    if (minBufferBytes <= 0) {
      isRecordingFlag.set(false)
      _state.update { it.copy(isListening = false, errorMessage = "AudioRecord unavailable") }
      return
    }

    val chunkSamples = CHUNK_SAMPLES // 800 samples = 50 ms at 16 kHz
    val bufferSizeBytes = maxOf(minBufferBytes * 2, chunkSamples * 2 * 4)

    val audioRecord =
      try {
        AudioRecord(
          MediaRecorder.AudioSource.VOICE_RECOGNITION,
          SAMPLE_RATE,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
          bufferSizeBytes,
        )
      } catch (se: SecurityException) {
        isRecordingFlag.set(false)
        _state.update { it.copy(isListening = false, errorMessage = "Missing microphone permission") }
        return
      }

    if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
      audioRecord.release()
      isRecordingFlag.set(false)
      _state.update { it.copy(isListening = false, errorMessage = "Microphone initialization failed") }
      return
    }

    val pcmBuffer = ShortArray(chunkSamples)
    var lastActivityMs = System.currentTimeMillis()
    var hadAnySpeechOrText = false
    var smoothedRms = 0f

    try {
      audioRecord.startRecording()

      while (isRecordingFlag.get()) {
        val readCount = audioRecord.read(pcmBuffer, 0, pcmBuffer.size)
        if (readCount <= 0) continue

        val floatChunk = FloatArray(readCount)
        var sumSq = 0.0
        for (i in 0 until readCount) {
          val normalized = pcmBuffer[i] / 32768.0f
          floatChunk[i] = normalized
          sumSq += normalized * normalized
        }

        val rawRms = sqrt(sumSq / readCount).toFloat()
        val db = 20.0 * log10(rawRms.toDouble() + 1e-6)
        val normRms = ((db + 52.0) / 42.0).toFloat().coerceIn(0f, 1f)
        smoothedRms = smoothedRms * 0.45f + normRms * 0.55f

        val bars = computeEqualizerBars(floatChunk, readCount, smoothedRms)

        val now = System.currentTimeMillis()
        if (normRms > SPEECH_RMS_THRESHOLD) {
          lastActivityMs = now
          hadAnySpeechOrText = true
        }

        val currentRecognizer = recognizer
        if (currentRecognizer == null) {
          synchronized(pendingPreBufferLock) {
            if (pendingPreBuffer.size >= MAX_PREBUFFER_CHUNKS) {
              pendingPreBuffer.removeFirst()
            }
            pendingPreBuffer.addLast(floatChunk)
          }
          _state.update { it.copy(rmsLevel = smoothedRms, equalizerBars = bars) }
        } else {
          val textChanged = processAudioWithRecognizer(currentRecognizer, floatChunk)
          if (textChanged) {
            lastActivityMs = now
            hadAnySpeechOrText = true
          }
          _state.update { it.copy(rmsLevel = smoothedRms, equalizerBars = bars) }
        }

        val silenceTimeoutSec = currentSettings.autoStopSilenceSeconds
        if (silenceTimeoutSec > 0 && hadAnySpeechOrText) {
          val elapsedSilenceMs = now - lastActivityMs
          if (elapsedSilenceMs >= silenceTimeoutSec * 1000L) {
            isRecordingFlag.set(false)
            finalizePendingDraftLocked()
            _state.update {
              it.copy(
                isListening = false,
                rmsLevel = 0f,
                equalizerBars = List(7) { 0.08f },
              )
            }
            break
          }
        }
      }
    } finally {
      try {
        if (audioRecord.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
          audioRecord.stop()
        }
      } catch (_: IllegalStateException) {
      }
      audioRecord.release()
    }
  }

  private fun processAudioWithRecognizer(rec: OnlineRecognizer, floatChunk: FloatArray): Boolean {
    var textChanged = false
    synchronized(recognizerLock) {
      val stream = activeStream ?: rec.createStream().also { activeStream = it }

      // Drain any audio buffered while model was warming up
      val buffered = mutableListOf<FloatArray>()
      synchronized(pendingPreBufferLock) {
        while (pendingPreBuffer.isNotEmpty()) {
          buffered.add(pendingPreBuffer.removeFirst())
        }
      }
      for (chunk in buffered) {
        stream.acceptWaveform(chunk, SAMPLE_RATE)
      }
      stream.acceptWaveform(floatChunk, SAMPLE_RATE)

      while (rec.isReady(stream)) {
        rec.decode(stream)
      }

      val rawText = rec.getResult(stream).text.trim()
      if (rawText != lastRawDraft) {
        lastRawDraft = rawText
        textChanged = true
      }

      val settings = currentSettings
      val isNumeric = currentIsNumericField

      if (rec.isEndpoint(stream)) {
        if (rawText.isNotBlank()) {
          val formattedFinal =
            RussianTextPostProcessor.formatFinalSegment(
              rawText = rawText,
              autoPunctuation = settings.autoPunctuationEnabled,
              isNumericField = isNumeric,
              addTerminalPunctuation = true,
            )
          _state.update { current ->
            val combinedConfirmed =
              listOf(current.confirmedText, formattedFinal)
                .filter { it.isNotBlank() }
                .joinToString(" ")
            current.copy(confirmedText = combinedConfirmed, draftText = "")
          }
        } else {
          _state.update { it.copy(draftText = "") }
        }
        lastRawDraft = ""
        rec.reset(stream)
      } else {
        val currentConfirmed = _state.value.confirmedText
        val formattedPartial =
          RussianTextPostProcessor.formatPartialSegment(
            rawText = rawText,
            autoPunctuation = settings.autoPunctuationEnabled,
            isNumericField = isNumeric,
            capitalizeStart = true,
          )
        _state.update {
          it.copy(confirmedText = currentConfirmed, draftText = formattedPartial)
        }
      }
    }
    return textChanged
  }

  private fun finalizePendingDraftLocked() {
    synchronized(recognizerLock) {
      val rec = recognizer ?: return
      val stream = activeStream ?: return
      val rawText = rec.getResult(stream).text.trim()
      if (rawText.isNotBlank()) {
        val formatted =
          RussianTextPostProcessor.formatFinalSegment(
            rawText = rawText,
            autoPunctuation = currentSettings.autoPunctuationEnabled,
            isNumericField = currentIsNumericField,
            addTerminalPunctuation = true,
          )
        _state.update { current ->
          val combinedConfirmed =
            listOf(current.confirmedText, formatted)
              .filter { it.isNotBlank() }
              .joinToString(" ")
          current.copy(confirmedText = combinedConfirmed, draftText = "")
        }
      } else {
        _state.update { it.copy(draftText = "") }
      }
      lastRawDraft = ""
      rec.reset(stream)
    }
  }

  private fun joinRecordingThread() {
    val thread = recordingThread ?: return
    recordingThread = null
    if (thread != Thread.currentThread()) {
      try {
        thread.join(350)
      } catch (_: InterruptedException) {
      }
    }
  }

  private fun scheduleIdleModelRelease() {
    idleReleaseJob?.cancel()
    idleReleaseJob =
      engineScope.launch(Dispatchers.IO) {
        delay(IDLE_MODEL_TTL_MS)
        if (!isRecordingFlag.get()) {
          synchronized(recognizerLock) {
            activeStream?.release()
            activeStream = null
            recognizer?.release()
            recognizer = null
          }
        }
      }
  }

  /**
   * Computes 7 lightweight frequency-weighted equalizer bar levels (0f..1f) without heavy FFT allocations.
   */
  private fun computeEqualizerBars(samples: FloatArray, count: Int, overallRms: Float): List<Float> {
    if (overallRms < 0.04f || count < 64) {
      return List(7) { 0.08f }
    }
    val targetFreqs = floatArrayOf(140f, 280f, 520f, 950f, 1600f, 2600f, 4000f)
    val bars = ArrayList<Float>(7)
    val n = minOf(count, 256)
    for (bandIdx in targetFreqs.indices) {
      val k = (targetFreqs[bandIdx] * n / SAMPLE_RATE).coerceAtLeast(1f)
      val omega = (2.0 * PI * k / n).toFloat()
      val coeff = 2.0f * cos(omega)
      var q0: Float
      var q1 = 0f
      var q2 = 0f
      for (i in 0 until n) {
        q0 = coeff * q1 - q2 + samples[i]
        q2 = q1
        q1 = q0
      }
      val magnitude = sqrt((q1 * q1 + q2 * q2 - q1 * q2 * coeff).coerceAtLeast(0f)) / (n * 0.5f)
      val shaped = ((magnitude * 4.5f) * 0.65f + overallRms * 0.55f).coerceIn(0.08f, 1.0f)
      bars.add(shaped)
    }
    return bars
  }

  companion object {
    private const val SAMPLE_RATE = 16000
    private const val CHUNK_SAMPLES = 800 // 50 ms
    private const val MAX_PREBUFFER_CHUNKS = 40 // up to 2.0 s while cold-loading
    private const val SPEECH_RMS_THRESHOLD = 0.16f
    private const val IDLE_MODEL_TTL_MS = 15_000L
  }
}
