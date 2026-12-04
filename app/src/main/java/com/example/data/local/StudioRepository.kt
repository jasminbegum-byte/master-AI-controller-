package com.example.data.local

import android.content.Context
import com.example.domain.AgentId
import com.example.domain.AgentTaskRecord
import com.example.domain.AssetType
import com.example.domain.ChatMessageRecord
import com.example.domain.ChatRole
import com.example.domain.JobStatus
import com.example.domain.StudioAsset
import com.example.domain.StudioCharacter
import com.example.domain.StudioProject
import com.example.domain.StudioScene
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class StudioRepository(
    private val dao: StudioDao
) {
    constructor(context: Context) : this(
        StudioRoomDatabase.getInstance(context).studioDao()
    )

    fun observeProjects(uid: String = "local_director"): Flow<List<StudioProject>> =
        dao.observeProjects().map { list -> list.map { it.toDomain() } }

    fun observeScenes(uid: String = "local_director", projectId: String): Flow<List<StudioScene>> =
        dao.observeScenes(projectId).map { list -> list.map { it.toDomain() } }

    fun observeCharacters(uid: String = "local_director"): Flow<List<StudioCharacter>> =
        dao.observeCharacters().map { list -> list.map { it.toDomain() } }

    fun observeAssets(uid: String = "local_director"): Flow<List<StudioAsset>> =
        dao.observeAssets().map { list -> list.map { it.toDomain() } }

    fun observeAgentTasks(uid: String = "local_director"): Flow<List<AgentTaskRecord>> =
        dao.observeAgentTasks().map { list -> list.map { it.toDomain() } }

    fun observeChatMessages(uid: String = "local_director"): Flow<List<ChatMessageRecord>> =
        dao.observeChatMessages().map { list -> list.map { it.toDomain() } }

    suspend fun createProject(project: StudioProject): Result<String> {
        return try {
            val id = project.id.ifBlank { UUID.randomUUID().toString() }
            val now = System.currentTimeMillis()
            dao.upsertProject(
                StudioProjectEntity(
                    id = id,
                    userId = project.userId.ifBlank { "local_director" },
                    title = project.title.take(120).ifBlank { "Untitled Production" },
                    prompt = project.prompt.take(4000),
                    language = if (project.language in listOf("bn", "en")) project.language else "bn",
                    visualStyle = project.visualStyle.take(40).ifBlank { "Cinematic" },
                    status = JobStatus.safeValueOf(project.status).name,
                    storySummary = project.storySummary.take(30000),
                    scriptText = project.scriptText.take(60000),
                    animationPlan = project.animationPlan.take(20000),
                    editingHandoffFormat = project.editingHandoffFormat.take(40),
                    editingNotes = project.editingNotes.take(20000),
                    thumbnailConcept = project.thumbnailConcept.take(10000),
                    productionReport = project.productionReport.take(20000),
                    currentStepIndex = project.currentStepIndex.coerceIn(0L, 20L),
                    pipelineStepStatuses = project.pipelineStepStatuses.take(14),
                    createdAt = now,
                    updatedAt = now
                )
            )
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @Suppress("UNCHECKED_CAST")
    suspend fun updateProjectFields(projectId: String, updates: Map<String, Any>): Result<Unit> {
        return try {
            require(projectId.isNotBlank()) { "Project ID cannot be blank" }
            val current = dao.getProjectById(projectId)
                ?: return Result.failure(IllegalStateException("Project not found: $projectId"))
            val updated = current.copy(
                title = (updates["title"] as? String)?.take(120)?.ifBlank { current.title } ?: current.title,
                prompt = (updates["prompt"] as? String)?.take(4000) ?: current.prompt,
                language = (updates["language"] as? String)?.takeIf { it in listOf("bn", "en") } ?: current.language,
                visualStyle = (updates["visualStyle"] as? String)?.take(40) ?: current.visualStyle,
                status = (updates["status"] as? String)?.let { JobStatus.safeValueOf(it).name } ?: current.status,
                storySummary = (updates["storySummary"] as? String)?.take(30000) ?: current.storySummary,
                scriptText = (updates["scriptText"] as? String)?.take(60000) ?: current.scriptText,
                animationPlan = (updates["animationPlan"] as? String)?.take(20000) ?: current.animationPlan,
                editingHandoffFormat = (updates["editingHandoffFormat"] as? String)?.take(40) ?: current.editingHandoffFormat,
                editingNotes = (updates["editingNotes"] as? String)?.take(20000) ?: current.editingNotes,
                thumbnailConcept = (updates["thumbnailConcept"] as? String)?.take(10000) ?: current.thumbnailConcept,
                productionReport = (updates["productionReport"] as? String)?.take(20000) ?: current.productionReport,
                currentStepIndex = (updates["currentStepIndex"] as? Number)?.toLong()?.coerceIn(0L, 20L) ?: current.currentStepIndex,
                pipelineStepStatuses = (updates["pipelineStepStatuses"] as? List<String>)?.take(14) ?: current.pipelineStepStatuses,
                updatedAt = System.currentTimeMillis()
            )
            dao.upsertProject(updated)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun duplicateProject(source: StudioProject, scenes: List<StudioScene>): Result<String> {
        val copyTitle = "${source.title.take(105)} (Copy)"
        val now = System.currentTimeMillis()
        val copyProject = source.copy(
            id = "",
            title = copyTitle,
            createdAt = now,
            updatedAt = now
        )
        val createdResult = createProject(copyProject)
        val newProjectId = createdResult.getOrElse { return Result.failure(it) }
        scenes.forEach { scene ->
            upsertScene(newProjectId, scene.copy(id = "", projectId = newProjectId, createdAt = now, updatedAt = now))
        }
        return Result.success(newProjectId)
    }

    suspend fun deleteProjectWithChildren(projectId: String): Result<Unit> {
        return try {
            require(projectId.isNotBlank()) { "Project ID cannot be blank" }
            dao.deleteScenesForProject(projectId)
            dao.deleteProjectById(projectId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun upsertScene(projectId: String, scene: StudioScene): Result<String> {
        return try {
            require(projectId.isNotBlank()) { "Project ID cannot be blank" }
            val now = System.currentTimeMillis()
            val id = scene.id.ifBlank { UUID.randomUUID().toString() }
            val existingCreated = if (scene.id.isNotBlank()) dao.getSceneById(scene.id)?.createdAt else null
            dao.upsertScene(
                StudioSceneEntity(
                    id = id,
                    userId = scene.userId.ifBlank { "local_director" },
                    projectId = projectId,
                    sceneNumber = scene.sceneNumber.coerceIn(1L, 200L),
                    title = scene.title.take(150).ifBlank { "Scene ${scene.sceneNumber}" },
                    narration = scene.narration.take(5000),
                    dialogue = scene.dialogue.take(5000),
                    visualDescription = scene.visualDescription.take(5000),
                    animationNotes = scene.animationNotes.take(5000),
                    videoPrompt = scene.videoPrompt.take(5000),
                    flowPrompt = scene.flowPrompt.take(5000),
                    durationSeconds = scene.durationSeconds.coerceIn(1L, 600L),
                    transition = scene.transition.take(60),
                    captionText = scene.captionText.take(1000),
                    voiceStatus = JobStatus.safeValueOf(scene.voiceStatus).name,
                    videoStatus = JobStatus.safeValueOf(scene.videoStatus).name,
                    localAudioPath = scene.localAudioPath?.take(500),
                    localImagePath = scene.localImagePath?.take(500),
                    localVideoPath = scene.localVideoPath?.take(500),
                    createdAt = existingCreated ?: now,
                    updatedAt = now
                )
            )
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun clearProjectScenes(projectId: String): Result<Unit> {
        return try {
            dao.deleteScenesForProject(projectId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveCharacter(character: StudioCharacter): Result<String> {
        return try {
            val now = System.currentTimeMillis()
            val id = character.id.ifBlank { UUID.randomUUID().toString() }
            val existingCreated = if (character.id.isNotBlank()) dao.getCharacterById(character.id)?.createdAt else null
            dao.upsertCharacter(
                StudioCharacterEntity(
                    id = id,
                    userId = character.userId.ifBlank { "local_director" },
                    projectId = character.projectId?.take(128),
                    name = character.name.take(100).ifBlank { "Character" },
                    role = character.role.take(100),
                    personality = character.personality.take(2000),
                    appearancePrompt = character.appearancePrompt.take(3000),
                    voiceStyle = character.voiceStyle.take(200),
                    localImagePath = character.localImagePath?.take(500),
                    createdAt = existingCreated ?: now,
                    updatedAt = now
                )
            )
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteCharacter(characterId: String): Result<Unit> {
        return try {
            dao.deleteCharacterById(characterId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addAsset(asset: StudioAsset): Result<String> {
        return try {
            val now = System.currentTimeMillis()
            val id = asset.id.ifBlank { UUID.randomUUID().toString() }
            dao.upsertAsset(
                StudioAssetEntity(
                    id = id,
                    userId = asset.userId.ifBlank { "local_director" },
                    projectId = asset.projectId.take(128),
                    assetType = AssetType.safeValueOf(asset.assetType).name,
                    title = asset.title.take(150).ifBlank { "Studio Asset" },
                    promptOrSource = asset.promptOrSource.take(3000),
                    providerName = asset.providerName.take(100),
                    localFilePath = asset.localFilePath.take(500),
                    mimeType = asset.mimeType.take(100),
                    aspectRatio = asset.aspectRatio.take(20),
                    createdAt = now,
                    updatedAt = now
                )
            )
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteAsset(assetId: String): Result<Unit> {
        return try {
            dao.deleteAssetById(assetId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createAgentTask(task: AgentTaskRecord): Result<String> {
        return try {
            val now = System.currentTimeMillis()
            val id = task.id.ifBlank { UUID.randomUUID().toString() }
            dao.upsertAgentTask(
                AgentTaskEntity(
                    id = id,
                    userId = task.userId.ifBlank { "local_director" },
                    projectId = task.projectId.take(128),
                    agentId = task.agentId.take(50).ifBlank { AgentId.CONTROLLER.name },
                    title = task.title.take(200).ifBlank { "Agent Task" },
                    description = task.description.take(2000),
                    status = JobStatus.safeValueOf(task.status).name,
                    requiresApproval = task.requiresApproval,
                    approved = task.approved,
                    retryCount = task.retryCount.coerceIn(0L, 20L),
                    outputSummary = task.outputSummary.take(10000),
                    errorMessage = task.errorMessage.take(2000),
                    createdAt = now,
                    updatedAt = now
                )
            )
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateAgentTask(taskId: String, updates: Map<String, Any>): Result<Unit> {
        return try {
            val current = dao.getAgentTaskById(taskId)
                ?: return Result.failure(IllegalStateException("Task not found: $taskId"))
            dao.upsertAgentTask(
                current.copy(
                    status = (updates["status"] as? String)?.let { JobStatus.safeValueOf(it).name } ?: current.status,
                    approved = (updates["approved"] as? Boolean) ?: current.approved,
                    retryCount = (updates["retryCount"] as? Number)?.toLong()?.coerceIn(0L, 20L) ?: current.retryCount,
                    outputSummary = (updates["outputSummary"] as? String)?.take(10000) ?: current.outputSummary,
                    errorMessage = (updates["errorMessage"] as? String)?.take(2000) ?: current.errorMessage,
                    updatedAt = System.currentTimeMillis()
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addChatMessage(message: ChatMessageRecord): Result<String> {
        return try {
            val now = System.currentTimeMillis()
            val id = message.id.ifBlank { UUID.randomUUID().toString() }
            dao.insertChatMessage(
                ChatMessageEntity(
                    id = id,
                    userId = message.userId.ifBlank { "local_director" },
                    projectId = message.projectId.take(128),
                    role = ChatRole.safeValueOf(message.role).name,
                    senderLabel = message.senderLabel.take(80).ifBlank { "Studio" },
                    text = message.text.take(20000).ifBlank { "..." },
                    language = if (message.language in listOf("bn", "en")) message.language else "bn",
                    createdAt = now,
                    updatedAt = now
                )
            )
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun clearChatHistory(): Result<Unit> {
        return try {
            dao.clearChatMessages()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun testDatabaseConnectivity(): Result<String> {
        return try {
            val count = dao.countProjects()
            Result.success("Local Room SQLite active ($count projects saved on device)")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
