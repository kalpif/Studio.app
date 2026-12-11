package com.example.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val ratio: String,
    val sceneCount: Int,
    val isCurrent: Boolean = false,
    val jsonContent: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_templates")
data class CustomTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String,
    val emoji: String,
    val theme: String,
    val ratio: String,
    val jsonContent: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_looks")
data class CustomLookEntity(
    @PrimaryKey val id: String,
    val name: String,
    val subStyle: String,
    val bg: String,
    val bg2: String,
    val ink: String,
    val accent: String,
    val accent2: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "series")
data class SeriesEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val channelName: String,
    val handle: String,
    val theme: String,
    val font: String,
    val ratio: String,
    val episodeCount: Int = 1,
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface StudioDao {
    @Query("SELECT * FROM projects WHERE isCurrent = 1 LIMIT 1")
    suspend fun getCurrentProject(): ProjectEntity?

    @Query("SELECT * FROM projects WHERE isCurrent = 0 ORDER BY updatedAt DESC")
    fun observeSavedSlots(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE isCurrent = 0 ORDER BY updatedAt DESC")
    suspend fun getSavedSlotsOnce(): List<ProjectEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(entity: ProjectEntity): Long

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProject(id: Long)

    @Query("SELECT * FROM custom_templates ORDER BY createdAt DESC")
    fun observeCustomTemplates(): Flow<List<CustomTemplateEntity>>

    @Query("SELECT * FROM custom_templates ORDER BY createdAt DESC")
    suspend fun getCustomTemplatesOnce(): List<CustomTemplateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomTemplate(entity: CustomTemplateEntity): Long

    @Query("DELETE FROM custom_templates WHERE id = :id")
    suspend fun deleteCustomTemplate(id: Long)

    @Query("SELECT * FROM custom_looks ORDER BY createdAt DESC")
    fun observeCustomLooks(): Flow<List<CustomLookEntity>>

    @Query("SELECT * FROM custom_looks ORDER BY createdAt DESC")
    suspend fun getCustomLooksOnce(): List<CustomLookEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomLook(entity: CustomLookEntity)

    @Query("DELETE FROM custom_looks WHERE id = :id")
    suspend fun deleteCustomLook(id: String)

    @Query("SELECT * FROM series ORDER BY updatedAt DESC")
    fun observeSeries(): Flow<List<SeriesEntity>>

    @Query("SELECT * FROM series ORDER BY updatedAt DESC")
    suspend fun getSeriesOnce(): List<SeriesEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSeries(entity: SeriesEntity): Long

    @Query("DELETE FROM series WHERE id = :id")
    suspend fun deleteSeries(id: Long)
}

@Database(
    entities = [
        ProjectEntity::class,
        CustomTemplateEntity::class,
        CustomLookEntity::class,
        SeriesEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun studioDao(): StudioDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "bangla_motion_studio.db"
                ).build().also { INSTANCE = it }
            }
    }
}
