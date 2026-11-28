package com.example.data

import com.example.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

data class ProjectSummary(
    val id: String,
    val name: String,
    val resolutionLabel: String,
    val fps: Int,
    val aspectLabel: String,
    val durationUs: Long,
    val clipCount: Int,
    val updatedAtMs: Long
)

class ProjectRepository(
    private val projectDao: ProjectDao,
    private val presetDao: PresetDao
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val projectsFlow: Flow<List<ProjectSummary>> = projectDao.observeAllProjects().map { list ->
        list.map { entity ->
            ProjectSummary(
                id = entity.id,
                name = entity.name,
                resolutionLabel = "${entity.resolutionLabel} (${entity.aspectLabel})",
                fps = entity.fps,
                aspectLabel = entity.aspectLabel,
                durationUs = entity.durationUs,
                clipCount = entity.clipCount,
                updatedAtMs = entity.updatedAtMs
            )
        }
    }

    val velocityPresetsFlow: Flow<List<UserVelocityPreset>> = presetDao.observeAllPresets().map { list ->
        list.filter { it.category == "VELOCITY" }.mapNotNull {
            runCatching { json.decodeFromString<UserVelocityPreset>(it.payloadJson) }.getOrNull()
        }
    }

    val effectPresetsFlow: Flow<List<UserEffectPreset>> = presetDao.observeAllPresets().map { list ->
        list.filter { it.category == "EFFECT" }.mapNotNull {
            runCatching { json.decodeFromString<UserEffectPreset>(it.payloadJson) }.getOrNull()
        }
    }

    val colorPresetsFlow: Flow<List<UserColorPreset>> = presetDao.observeAllPresets().map { list ->
        list.filter { it.category == "COLOR" }.mapNotNull {
            runCatching { json.decodeFromString<UserColorPreset>(it.payloadJson) }.getOrNull()
        }
    }

    val textPresetsFlow: Flow<List<UserTextPreset>> = presetDao.observeAllPresets().map { list ->
        list.filter { it.category == "TEXT" }.mapNotNull {
            runCatching { json.decodeFromString<UserTextPreset>(it.payloadJson) }.getOrNull()
        }
    }

    val workspaceLayoutsFlow: Flow<List<WorkspaceLayout>> = presetDao.observeAllPresets().map { list ->
        list.filter { it.category == "WORKSPACE" }.mapNotNull {
            runCatching { json.decodeFromString<WorkspaceLayout>(it.payloadJson) }.getOrNull()
        }
    }

    suspend fun createProject(settings: ProjectSettings): VideoProject {
        val project = VideoProject(settings = settings)
        saveProject(project)
        return project
    }

    suspend fun loadProject(id: String): VideoProject? {
        val entity = projectDao.getProjectById(id) ?: return null
        return runCatching { json.decodeFromString<VideoProject>(entity.projectJson) }.getOrNull()
    }

    suspend fun loadMostRecentProject(): VideoProject? {
        val entity = projectDao.getMostRecentProject() ?: return null
        return runCatching { json.decodeFromString<VideoProject>(entity.projectJson) }.getOrNull()
    }

    suspend fun saveProject(project: VideoProject) {
        val stamped = project.copy(updatedAtMs = System.currentTimeMillis())
        val payload = json.encodeToString(stamped)
        val resText = "${stamped.settings.widthPx}×${stamped.settings.heightPx}"
        projectDao.upsertProject(
            ProjectEntity(
                id = stamped.id,
                name = stamped.settings.name,
                resolutionLabel = resText,
                fps = stamped.settings.fps,
                aspectLabel = stamped.settings.aspectRatio.label,
                durationUs = stamped.totalDurationUs,
                clipCount = stamped.clips.size,
                updatedAtMs = stamped.updatedAtMs,
                createdAtMs = stamped.createdAtMs,
                projectJson = payload
            )
        )
    }

    suspend fun renameProject(id: String, newName: String) {
        val existing = loadProject(id) ?: return
        val updated = existing.copy(settings = existing.settings.copy(name = newName.trim().ifEmpty { existing.settings.name }))
        saveProject(updated)
    }

    suspend fun duplicateProject(id: String, suffix: String = "Copy"): VideoProject? {
        val existing = loadProject(id) ?: return null
        val duplicated = existing.copy(
            id = UUID.randomUUID().toString(),
            settings = existing.settings.copy(name = "${existing.settings.name} ($suffix)"),
            createdAtMs = System.currentTimeMillis(),
            updatedAtMs = System.currentTimeMillis()
        )
        saveProject(duplicated)
        return duplicated
    }

    suspend fun deleteProject(id: String) {
        projectDao.deleteProjectById(id)
    }

    suspend fun saveVelocityPreset(preset: UserVelocityPreset) {
        presetDao.upsertPreset(
            UserPresetEntity(preset.id, "VELOCITY", preset.name, json.encodeToString(preset), System.currentTimeMillis())
        )
    }

    suspend fun saveEffectPreset(preset: UserEffectPreset) {
        presetDao.upsertPreset(
            UserPresetEntity(preset.id, "EFFECT", preset.name, json.encodeToString(preset), System.currentTimeMillis())
        )
    }

    suspend fun saveColorPreset(preset: UserColorPreset) {
        presetDao.upsertPreset(
            UserPresetEntity(preset.id, "COLOR", preset.name, json.encodeToString(preset), System.currentTimeMillis())
        )
    }

    suspend fun saveTextPreset(preset: UserTextPreset) {
        presetDao.upsertPreset(
            UserPresetEntity(preset.id, "TEXT", preset.name, json.encodeToString(preset), System.currentTimeMillis())
        )
    }

    suspend fun saveWorkspaceLayout(layout: WorkspaceLayout) {
        presetDao.upsertPreset(
            UserPresetEntity(layout.id, "WORKSPACE", layout.name, json.encodeToString(layout), System.currentTimeMillis())
        )
    }

    suspend fun deletePreset(id: String) {
        presetDao.deletePreset(id)
    }
}
