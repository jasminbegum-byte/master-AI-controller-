package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.example.domain.AgentTaskRecord
import com.example.domain.ChatMessageRecord
import com.example.domain.StudioAsset
import com.example.domain.StudioCharacter
import com.example.domain.StudioProject
import com.example.domain.StudioScene
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray

class StudioTypeConverters {
    @TypeConverter
    fun fromStringList(value: List<String>): String {
        val arr = JSONArray()
        value.forEach { arr.put(it) }
        return arr.toString()
    }

    @TypeConverter
    fun toStringList(json: String): List<String> {
        return try {
            val arr = JSONArray(json)
            List(arr.length()) { idx -> arr.optString(idx) }
        } catch (_: Exception) {
            emptyList()
        }
    }
}

@Entity(tableName = "studio_projects")
data class StudioProjectEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val prompt: String,
    val language: String,
    val visualStyle: String,
    val status: String,
    val storySummary: String,
    val scriptText: String,
    val animationPlan: String,
    val editingHandoffFormat: String,
    val editingNotes: String,
    val thumbnailConcept: String,
    val productionReport: String,
    val currentStepIndex: Long,
    val pipelineStepStatuses: List<String>,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "studio_scenes")
data class StudioSceneEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val projectId: String,
    val sceneNumber: Long,
    val title: String,
    val narration: String,
    val dialogue: String,
    val visualDescription: String,
    val animationNotes: String,
    val videoPrompt: String,
    val flowPrompt: String,
    val durationSeconds: Long,
    val transition: String,
    val captionText: String,
    val voiceStatus: String,
    val videoStatus: String,
    val localAudioPath: String?,
    val localImagePath: String?,
    val localVideoPath: String?,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "studio_characters")
data class StudioCharacterEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val projectId: String?,
    val name: String,
    val role: String,
    val personality: String,
    val appearancePrompt: String,
    val voiceStyle: String,
    val localImagePath: String?,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "studio_assets")
data class StudioAssetEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val projectId: String,
    val assetType: String,
    val title: String,
    val promptOrSource: String,
    val providerName: String,
    val localFilePath: String,
    val mimeType: String,
    val aspectRatio: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "agent_tasks")
data class AgentTaskEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val projectId: String,
    val agentId: String,
    val title: String,
    val description: String,
    val status: String,
    val requiresApproval: Boolean,
    val approved: Boolean,
    val retryCount: Long,
    val outputSummary: String,
    val errorMessage: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val projectId: String,
    val role: String,
    val senderLabel: String,
    val text: String,
    val language: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface StudioDao {
    @Query("SELECT * FROM studio_projects ORDER BY updatedAt DESC, createdAt DESC")
    fun observeProjects(): Flow<List<StudioProjectEntity>>

    @Query("SELECT * FROM studio_projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): StudioProjectEntity?

    @Query("SELECT COUNT(*) FROM studio_projects")
    suspend fun countProjects(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(entity: StudioProjectEntity)

    @Query("DELETE FROM studio_projects WHERE id = :projectId")
    suspend fun deleteProjectById(projectId: String)

    @Query("SELECT * FROM studio_scenes WHERE projectId = :projectId ORDER BY sceneNumber ASC")
    fun observeScenes(projectId: String): Flow<List<StudioSceneEntity>>

    @Query("SELECT * FROM studio_scenes WHERE id = :id LIMIT 1")
    suspend fun getSceneById(id: String): StudioSceneEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScene(entity: StudioSceneEntity)

    @Query("DELETE FROM studio_scenes WHERE projectId = :projectId")
    suspend fun deleteScenesForProject(projectId: String)

    @Query("SELECT * FROM studio_characters ORDER BY createdAt DESC")
    fun observeCharacters(): Flow<List<StudioCharacterEntity>>

    @Query("SELECT * FROM studio_characters WHERE id = :id LIMIT 1")
    suspend fun getCharacterById(id: String): StudioCharacterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCharacter(entity: StudioCharacterEntity)

    @Query("DELETE FROM studio_characters WHERE id = :characterId")
    suspend fun deleteCharacterById(characterId: String)

    @Query("SELECT * FROM studio_assets ORDER BY createdAt DESC")
    fun observeAssets(): Flow<List<StudioAssetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAsset(entity: StudioAssetEntity)

    @Query("DELETE FROM studio_assets WHERE id = :assetId")
    suspend fun deleteAssetById(assetId: String)

    @Query("SELECT * FROM agent_tasks ORDER BY createdAt DESC")
    fun observeAgentTasks(): Flow<List<AgentTaskEntity>>

    @Query("SELECT * FROM agent_tasks WHERE id = :id LIMIT 1")
    suspend fun getAgentTaskById(id: String): AgentTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAgentTask(entity: AgentTaskEntity)

    @Query("SELECT * FROM chat_messages ORDER BY createdAt ASC")
    fun observeChatMessages(): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChatMessage(entity: ChatMessageEntity)

    @Query("DELETE FROM chat_messages")
    suspend fun clearChatMessages()
}

@Database(
    entities = [
        StudioProjectEntity::class,
        StudioSceneEntity::class,
        StudioCharacterEntity::class,
        StudioAssetEntity::class,
        AgentTaskEntity::class,
        ChatMessageEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(StudioTypeConverters::class)
abstract class StudioRoomDatabase : RoomDatabase() {
    abstract fun studioDao(): StudioDao

    companion object {
        @Volatile
        private var INSTANCE: StudioRoomDatabase? = null

        fun getInstance(context: Context): StudioRoomDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudioRoomDatabase::class.java,
                    "master_ai_studio.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

fun StudioProjectEntity.toDomain() = StudioProject(
    id = id,
    userId = userId,
    title = title,
    prompt = prompt,
    language = language,
    visualStyle = visualStyle,
    status = status,
    storySummary = storySummary,
    scriptText = scriptText,
    animationPlan = animationPlan,
    editingHandoffFormat = editingHandoffFormat,
    editingNotes = editingNotes,
    thumbnailConcept = thumbnailConcept,
    productionReport = productionReport,
    currentStepIndex = currentStepIndex,
    pipelineStepStatuses = pipelineStepStatuses,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun StudioSceneEntity.toDomain() = StudioScene(
    id = id,
    userId = userId,
    projectId = projectId,
    sceneNumber = sceneNumber,
    title = title,
    narration = narration,
    dialogue = dialogue,
    visualDescription = visualDescription,
    animationNotes = animationNotes,
    videoPrompt = videoPrompt,
    flowPrompt = flowPrompt,
    durationSeconds = durationSeconds,
    transition = transition,
    captionText = captionText,
    voiceStatus = voiceStatus,
    videoStatus = videoStatus,
    localAudioPath = localAudioPath,
    localImagePath = localImagePath,
    localVideoPath = localVideoPath,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun StudioCharacterEntity.toDomain() = StudioCharacter(
    id = id,
    userId = userId,
    projectId = projectId,
    name = name,
    role = role,
    personality = personality,
    appearancePrompt = appearancePrompt,
    voiceStyle = voiceStyle,
    localImagePath = localImagePath,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun StudioAssetEntity.toDomain() = StudioAsset(
    id = id,
    userId = userId,
    projectId = projectId,
    assetType = assetType,
    title = title,
    promptOrSource = promptOrSource,
    providerName = providerName,
    localFilePath = localFilePath,
    mimeType = mimeType,
    aspectRatio = aspectRatio,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun AgentTaskEntity.toDomain() = AgentTaskRecord(
    id = id,
    userId = userId,
    projectId = projectId,
    agentId = agentId,
    title = title,
    description = description,
    status = status,
    requiresApproval = requiresApproval,
    approved = approved,
    retryCount = retryCount,
    outputSummary = outputSummary,
    errorMessage = errorMessage,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun ChatMessageEntity.toDomain() = ChatMessageRecord(
    id = id,
    userId = userId,
    projectId = projectId,
    role = role,
    senderLabel = senderLabel,
    text = text,
    language = language,
    createdAt = createdAt,
    updatedAt = updatedAt
)
