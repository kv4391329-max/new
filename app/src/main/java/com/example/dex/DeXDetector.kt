package com.example.dex

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.view.InputDevice
import android.view.KeyEvent
import androidx.compose.ui.input.key.*
import com.example.model.ShortcutAction
import com.example.model.ShortcutBinding
import com.example.model.WorkspaceMode

data class DeXEnvironmentState(
    val isSamsungDeXDetected: Boolean,
    val hasHardwareKeyboard: Boolean,
    val hasMousePointer: Boolean,
    val isLargeScreen: Boolean
)

object DeXDetector {

    fun detect(context: Context, configuration: Configuration, widthDp: Int): DeXEnvironmentState {
        // 1. Check Samsung DeX reflection flag (Configuration.SEM_DESKTOP_MODE_ENABLED)
        var semDex = false
        try {
            val field = configuration.javaClass.getField("semDesktopModeEnabled")
            val enabledConst = configuration.javaClass.getField("SEM_DESKTOP_MODE_ENABLED").getInt(null)
            semDex = field.getInt(configuration) == enabledConst
        } catch (_: Exception) {
        }

        // 2. Check UiModeManager desk mode
        val uiModeMgr = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        val isDeskUiMode = uiModeMgr?.currentModeType == Configuration.UI_MODE_TYPE_DESK ||
            (configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) == Configuration.UI_MODE_TYPE_DESK

        // 3. Check external display (e.g. HDMI / DeX wireless display)
        val displayMgr = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val hasExternalDisplay = (displayMgr?.displays?.size ?: 1) > 1

        // 4. Check connected hardware keyboard & mouse
        val deviceIds = InputDevice.getDeviceIds()
        var hasKeyboard = false
        var hasMouse = false
        for (id in deviceIds) {
            val dev = InputDevice.getDevice(id) ?: continue
            if (!dev.isVirtual && (dev.sources and InputDevice.SOURCE_KEYBOARD) == InputDevice.SOURCE_KEYBOARD &&
                dev.keyboardType == InputDevice.KEYBOARD_TYPE_ALPHABETIC
            ) {
                hasKeyboard = true
            }
            if (!dev.isVirtual && (dev.sources and InputDevice.SOURCE_MOUSE) == InputDevice.SOURCE_MOUSE) {
                hasMouse = true
            }
        }

        val isLargeScreen = widthDp >= 840
        val detected = semDex || isDeskUiMode || (hasExternalDisplay && isLargeScreen) || (isLargeScreen && (hasKeyboard || hasMouse))
        return DeXEnvironmentState(
            isSamsungDeXDetected = detected,
            hasHardwareKeyboard = hasKeyboard,
            hasMousePointer = hasMouse,
            isLargeScreen = isLargeScreen
        )
    }

    fun shouldUseDeXWorkspace(mode: WorkspaceMode, env: DeXEnvironmentState): Boolean = when (mode) {
        WorkspaceMode.DEX -> true
        WorkspaceMode.MOBILE -> false
        WorkspaceMode.AUTO -> env.isSamsungDeXDetected || env.isLargeScreen
    }
}

object ShortcutDispatcher {
    fun matchShortcut(
        event: androidx.compose.ui.input.key.KeyEvent,
        bindings: List<ShortcutBinding>,
        isTextFieldFocused: Boolean
    ): ShortcutAction? {
        if (event.type != KeyEventType.KeyDown) return null
        if (event.nativeKeyEvent.repeatCount > 0) return null

        val code = event.nativeKeyEvent.keyCode
        val ctrl = event.isCtrlPressed
        val shift = event.isShiftPressed
        val alt = event.isAltPressed

        // Never hijack typing inside an active TextField unless Ctrl is pressed!
        if (isTextFieldFocused && !ctrl) return null

        // Special support for Backspace also triggering DELETE_SELECTED
        val effectiveCode = if (code == KeyEvent.KEYCODE_DEL && !ctrl && !shift && !alt) {
            KeyEvent.KEYCODE_FORWARD_DEL
        } else if (code == KeyEvent.KEYCODE_NUMPAD_ADD) {
            KeyEvent.KEYCODE_EQUALS
        } else if (code == KeyEvent.KEYCODE_NUMPAD_SUBTRACT) {
            KeyEvent.KEYCODE_MINUS
        } else code

        return bindings.firstOrNull { b ->
            b.keyCode == effectiveCode && b.ctrl == ctrl && b.shift == shift && b.alt == alt
        }?.action
    }
}
