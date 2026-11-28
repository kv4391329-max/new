package com.example.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val resolutionLabel: String,
    val fps: Int,
    val aspectLabel: String,
    val durationUs: Long,
    val clipCount: Int,
    val updatedAtMs: Long,
    val createdAtMs: Long,
    val projectJson: String
)

@Entity(tableName = "user_presets")
data class UserPresetEntity(
    @PrimaryKey val id: String,
    val category: String, // VELOCITY, EFFECT, COLOR, TEXT, WORKSPACE
    val name: String,
    val payloadJson: String,
    val createdAtMs: Long
)

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAtMs DESC")
    fun observeAllProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): ProjectEntity?

    @Query("SELECT * FROM projects ORDER BY updatedAtMs DESC LIMIT 1")
    suspend fun getMostRecentProject(): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(entity: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)
}

@Dao
interface PresetDao {
    @Query("SELECT * FROM user_presets ORDER BY createdAtMs DESC")
    fun observeAllPresets(): Flow<List<UserPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreset(preset: UserPresetEntity)

    @Query("DELETE FROM user_presets WHERE id = :id")
    suspend fun deletePreset(id: String)
}

@Database(
    entities = [ProjectEntity::class, UserPresetEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun presetDao(): PresetDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "kinocut_pro.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
