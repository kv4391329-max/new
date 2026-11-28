package com.example.ime

import android.Manifest
import android.content.ComponentCallbacks2
import android.content.Intent
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.example.MainActivity
import com.example.asr.RussianTextPostProcessor
import com.example.asr.SherpaVoiceEngine
import com.example.data.VoicePreferencesRepository
import com.example.data.VoiceSettings
import com.example.ui.theme.RuVoiceImeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class VoiceInputMethodService :
  InputMethodService(),
  LifecycleOwner,
  ViewModelStoreOwner,
  SavedStateRegistryOwner {

  private val lifecycleRegistry = LifecycleRegistry(this)
  private val store = ViewModelStore()
  private val savedStateRegistryController = SavedStateRegistryController.create(this)

  override val lifecycle: Lifecycle
    get() = lifecycleRegistry

  override val viewModelStore: ViewModelStore
    get() = store

  override val savedStateRegistry: SavedStateRegistry
    get() = savedStateRegistryController.savedStateRegistry

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private lateinit var preferencesRepository: VoicePreferencesRepository
  private lateinit var voiceEngine: SherpaVoiceEngine

  private var latestSettings by mutableStateOf(VoiceSettings())
  private var hasMicPermission by mutableStateOf(false)
  private var inputRootView: View? = null

  override fun onCreate() {
    super.onCreate()
    savedStateRegistryController.performRestore(null)
    lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

    preferencesRepository = VoicePreferencesRepository(applicationContext)
    voiceEngine = SherpaVoiceEngine(applicationContext)

    serviceScope.launch {
      preferencesRepository.settingsFlow.collectLatest { settings ->
        latestSettings = settings
        voiceEngine.updateSettings(settings)
      }
    }
  }

  override fun onEvaluateFullscreenMode(): Boolean = false

  override fun onCreateInputView(): View {
    attachLifecycleOwnersToDecorView()
    val composeView =
      ComposeView(this).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        setViewTreeLifecycleOwner(this@VoiceInputMethodService)
        setViewTreeViewModelStoreOwner(this@VoiceInputMethodService)
        setViewTreeSavedStateRegistryOwner(this@VoiceInputMethodService)
        setContent {
          val engineState by voiceEngine.state.collectAsStateWithLifecycle()
          RuVoiceImeTheme {
            VoiceImePanel(
              state = engineState,
              hasMicPermission = hasMicPermission,
              hapticEnabled = latestSettings.hapticFeedbackEnabled,
              onToggleListening = { voiceEngine.toggleListening() },
              onCancel = { cancelAndReturn() },
              onConfirm = { commitAndReturn() },
              onOpenSettings = { openSettingsActivity() },
            )
          }
        }
      }
    inputRootView = composeView
    return composeView
  }

  override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
    super.onStartInputView(info, restarting)
    attachLifecycleOwnersToDecorView()

    if (lifecycleRegistry.currentState < Lifecycle.State.STARTED) {
      lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
    }
    if (lifecycleRegistry.currentState < Lifecycle.State.RESUMED) {
      lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    hasMicPermission =
      ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

    if (!hasMicPermission) {
      voiceEngine.stopAndClear(scheduleModelUnload = true)
      return
    }

    val settings = latestSettings
    if (settings.autoStartOnOpen && settings.hapticFeedbackEnabled) {
      inputRootView?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    val isNumeric = RussianTextPostProcessor.isNumericInputField(info)
    voiceEngine.startSession(
      settings = settings,
      isNumericField = isNumeric,
      autoStart = settings.autoStartOnOpen,
      clearExistingText = true,
    )
  }

  override fun onFinishInputView(finishingInput: Boolean) {
    voiceEngine.stopAndClear(scheduleModelUnload = true)
    if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
      lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
    }
    if (lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.STARTED)) {
      lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
    }
    super.onFinishInputView(finishingInput)
  }

  override fun onWindowHidden() {
    voiceEngine.stopAndClear(scheduleModelUnload = true)
    super.onWindowHidden()
  }

  override fun onTrimMemory(level: Int) {
    super.onTrimMemory(level)
    if (
      level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND &&
        !voiceEngine.state.value.isListening
    ) {
      voiceEngine.releaseAllImmediately()
    }
  }

  override fun onDestroy() {
    voiceEngine.releaseAllImmediately()
    serviceScope.cancel()
    lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
    store.clear()
    super.onDestroy()
  }

  private fun commitAndReturn() {
    val text = voiceEngine.consumeFinalCommitText()
    if (text.isNotEmpty()) {
      currentInputConnection?.commitText(text, 1)
    }
    returnToPreviousKeyboard()
  }

  private fun cancelAndReturn() {
    voiceEngine.stopAndClear(scheduleModelUnload = true)
    returnToPreviousKeyboard()
  }

  private fun returnToPreviousKeyboard() {
    val switched = switchToPreviousInputMethod()
    if (!switched) {
      val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
      val token = window?.window?.attributes?.token
      if (token != null) {
        @Suppress("DEPRECATION")
        val fallback = imm?.switchToLastInputMethod(token) ?: false
        if (!fallback) {
          switchToNextInputMethod(false)
        }
      }
    }
  }

  private fun openSettingsActivity() {
    voiceEngine.stopAndClear(scheduleModelUnload = true)
    val intent =
      Intent(this, MainActivity::class.java).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
      }
    startActivity(intent)
  }

  private fun attachLifecycleOwnersToDecorView() {
    val decorView = window?.window?.decorView ?: return
    decorView.setViewTreeLifecycleOwner(this)
    decorView.setViewTreeViewModelStoreOwner(this)
    decorView.setViewTreeSavedStateRegistryOwner(this)
  }
}
