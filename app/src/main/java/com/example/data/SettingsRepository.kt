package com.example.data

import android.content.Context
import android.view.KeyEvent
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "kinocut_settings")

class SettingsRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val WORKSPACE_MODE = stringPreferencesKey("workspace_mode")
        val LAST_PROJECT_ID = stringPreferencesKey("last_project_id")
        val SHORTCUTS = stringPreferencesKey("shortcuts_json")
        val ACTIVE_LAYOUT = stringPreferencesKey("active_layout_json")
    }

    val languageFlow: Flow<AppLanguage> = context.dataStore.data.map { prefs ->
        runCatching { AppLanguage.valueOf(prefs[Keys.LANGUAGE] ?: AppLanguage.RU.name) }
            .getOrDefault(AppLanguage.RU)
    }

    val workspaceModeFlow: Flow<WorkspaceMode> = context.dataStore.data.map { prefs ->
        runCatching { WorkspaceMode.valueOf(prefs[Keys.WORKSPACE_MODE] ?: WorkspaceMode.AUTO.name) }
            .getOrDefault(WorkspaceMode.AUTO)
    }

    val lastProjectIdFlow: Flow<String?> = context.dataStore.data.map { prefs ->
        prefs[Keys.LAST_PROJECT_ID]
    }

    val shortcutsFlow: Flow<List<ShortcutBinding>> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.SHORTCUTS]
        if (raw.isNullOrBlank()) defaultShortcuts()
        else runCatching { json.decodeFromString<List<ShortcutBinding>>(raw) }
            .getOrDefault(defaultShortcuts())
    }

    val activeLayoutFlow: Flow<WorkspaceLayout> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.ACTIVE_LAYOUT]
        if (raw.isNullOrBlank()) WorkspaceLayout(name = "Premiere Pro Default")
        else runCatching { json.decodeFromString<WorkspaceLayout>(raw) }
            .getOrDefault(WorkspaceLayout(name = "Premiere Pro Default"))
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setWorkspaceMode(mode: WorkspaceMode) {
        context.dataStore.edit { it[Keys.WORKSPACE_MODE] = mode.name }
    }

    suspend fun setLastProjectId(projectId: String?) {
        context.dataStore.edit { prefs ->
            if (projectId == null) prefs.remove(Keys.LAST_PROJECT_ID)
            else prefs[Keys.LAST_PROJECT_ID] = projectId
        }
    }

    suspend fun saveShortcuts(bindings: List<ShortcutBinding>) {
        context.dataStore.edit { it[Keys.SHORTCUTS] = json.encodeToString(bindings) }
    }

    suspend fun saveActiveLayout(layout: WorkspaceLayout) {
        context.dataStore.edit { it[Keys.ACTIVE_LAYOUT] = json.encodeToString(layout) }
    }

    companion object {
        fun defaultShortcuts(): List<ShortcutBinding> = listOf(
            ShortcutBinding(ShortcutAction.PLAY_PAUSE, KeyEvent.KEYCODE_SPACE, displayCombo = "Space"),
            ShortcutBinding(ShortcutAction.UNDO, KeyEvent.KEYCODE_Z, ctrl = true, displayCombo = "Ctrl+Z"),
            ShortcutBinding(ShortcutAction.REDO, KeyEvent.KEYCODE_Z, ctrl = true, shift = true, displayCombo = "Ctrl+Shift+Z"),
            ShortcutBinding(ShortcutAction.COPY, KeyEvent.KEYCODE_C, ctrl = true, displayCombo = "Ctrl+C"),
            ShortcutBinding(ShortcutAction.PASTE, KeyEvent.KEYCODE_V, ctrl = true, displayCombo = "Ctrl+V"),
            ShortcutBinding(ShortcutAction.CUT, KeyEvent.KEYCODE_X, ctrl = true, displayCombo = "Ctrl+X"),
            ShortcutBinding(ShortcutAction.SELECT_ALL, KeyEvent.KEYCODE_A, ctrl = true, displayCombo = "Ctrl+A"),
            ShortcutBinding(ShortcutAction.DELETE_SELECTED, KeyEvent.KEYCODE_FORWARD_DEL, displayCombo = "Delete"),
            ShortcutBinding(ShortcutAction.SPLIT_AT_PLAYHEAD, KeyEvent.KEYCODE_S, displayCombo = "S"),
            ShortcutBinding(ShortcutAction.TOOL_SELECT, KeyEvent.KEYCODE_V, displayCombo = "V"),
            ShortcutBinding(ShortcutAction.TOOL_RAZOR, KeyEvent.KEYCODE_C, displayCombo = "C"),
            ShortcutBinding(ShortcutAction.ADD_MARKER, KeyEvent.KEYCODE_M, displayCombo = "M"),
            ShortcutBinding(ShortcutAction.MARK_IN, KeyEvent.KEYCODE_I, displayCombo = "I"),
            ShortcutBinding(ShortcutAction.MARK_OUT, KeyEvent.KEYCODE_O, displayCombo = "O"),
            ShortcutBinding(ShortcutAction.REVERSE_PLAY, KeyEvent.KEYCODE_J, displayCombo = "J"),
            ShortcutBinding(ShortcutAction.PAUSE_KEY, KeyEvent.KEYCODE_K, displayCombo = "K"),
            ShortcutBinding(ShortcutAction.FORWARD_PLAY, KeyEvent.KEYCODE_L, displayCombo = "L"),
            ShortcutBinding(ShortcutAction.ZOOM_IN, KeyEvent.KEYCODE_EQUALS, displayCombo = "+"),
            ShortcutBinding(ShortcutAction.ZOOM_OUT, KeyEvent.KEYCODE_MINUS, displayCombo = "-"),
            ShortcutBinding(ShortcutAction.GO_START, KeyEvent.KEYCODE_MOVE_HOME, displayCombo = "Home"),
            ShortcutBinding(ShortcutAction.GO_END, KeyEvent.KEYCODE_MOVE_END, displayCombo = "End"),
            ShortcutBinding(ShortcutAction.PREV_FRAME, KeyEvent.KEYCODE_DPAD_LEFT, displayCombo = "Left"),
            ShortcutBinding(ShortcutAction.NEXT_FRAME, KeyEvent.KEYCODE_DPAD_RIGHT, displayCombo = "Right"),
            ShortcutBinding(ShortcutAction.SAVE_PROJECT, KeyEvent.KEYCODE_S, ctrl = true, displayCombo = "Ctrl+S"),
            ShortcutBinding(ShortcutAction.NEW_PROJECT, KeyEvent.KEYCODE_N, ctrl = true, displayCombo = "Ctrl+N"),
            ShortcutBinding(ShortcutAction.OPEN_PROJECT, KeyEvent.KEYCODE_O, ctrl = true, displayCombo = "Ctrl+O"),
            ShortcutBinding(ShortcutAction.EXPORT_PROJECT, KeyEvent.KEYCODE_E, ctrl = true, displayCombo = "Ctrl+E"),
        )
    }
}
