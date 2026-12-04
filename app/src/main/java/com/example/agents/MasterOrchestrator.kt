package com.example.agents

import com.example.core.EncryptedCredentialsStore
import com.example.data.ai.GeminiControllerService
import com.example.data.local.StudioRepository
import com.example.domain.AgentId
import com.example.domain.AgentTaskRecord
import com.example.domain.ChatMessageRecord
import com.example.domain.ChatRole
import com.example.domain.JobStatus
import com.example.domain.PipelineCatalog
import com.example.domain.ProviderType
import com.example.domain.StudioCharacter
import com.example.domain.StudioProject
import com.example.domain.StudioScene
import kotlinx.coroutines.CancellationException

class MasterOrchestrator(
    private val gemini: GeminiControllerService,
    private val repo: StudioRepository,
    private val creds: EncryptedCredentialsStore,
    val scriptAgent: ScriptAgent,
    val characterAgent: CharacterAgent,
    val animationAgent: AnimationAgent,
    val voiceAgent: VoiceAgent,
    val imageAgent: ImageAgent,
    val videoAgent: VideoAgent,
    val editingAgent: VideoEditingAgent,
    val thumbnailAgent: ThumbnailAgent,
    val productionManager: ProductionManagerAgent
) {

    suspend fun launchProductionFromInstruction(
        userId: String,
        instruction: String,
        preferredLanguage: String,
        styleHint: String,
        requireApprovalForExternal: Boolean
    ): Result<String> {
        return try {
            val plan = gemini.planProduction(instruction, preferredLanguage, styleHint)
            val stepStatuses = PipelineCatalog.defaultStepStatuses().toMutableList()
            stepStatuses[0] = JobStatus.COMPLETED.name // 1. Idea Understood
            stepStatuses[1] = JobStatus.RUNNING.name   // 2. Story/Script starting

            val project = StudioProject(
                title = plan.projectTitle,
                prompt = instruction,
                language = plan.detectedLanguage,
                visualStyle = plan.visualStyle,
                status = JobStatus.RUNNING.name,
                storySummary = plan.storySummary,
                currentStepIndex = 1L,
                pipelineStepStatuses = stepStatuses
            )
            val projectId = repo.createProject(project).getOrThrow()
            val savedProject = project.copy(id = projectId)

            repo.addChatMessage(
                ChatMessageRecord(
                    projectId = projectId,
                    role = ChatRole.USER.name,
                    senderLabel = "Director",
                    text = instruction,
                    language = plan.detectedLanguage
                )
            )
            repo.addChatMessage(
                ChatMessageRecord(
                    projectId = projectId,
                    role = ChatRole.CONTROLLER.name,
                    senderLabel = AgentId.CONTROLLER.enName,
                    text = plan.controllerReply,
                    language = plan.detectedLanguage
                )
            )

            // Queue planned tasks in Firestore so live dashboard & Master Controller reflect real queue
            val taskIds = mutableMapOf<String, String>()
            plan.tasks.forEach { spec ->
                val taskId = repo.createAgentTask(
                    AgentTaskRecord(
                        projectId = projectId,
                        agentId = spec.agentId,
                        title = spec.title,
                        description = spec.description,
                        status = JobStatus.QUEUED.name,
                        requiresApproval = spec.requiresApproval,
                        approved = !spec.requiresApproval || !requireApprovalForExternal
                    )
                ).getOrNull().orEmpty()
                if (taskId.isNotBlank()) taskIds[spec.agentId] = taskId
            }

            // Execute Core Pipeline Steps 2-5, 7, 11, 13-audit automatically with real status tracking
            val createdScenes = executeWithRetry(taskIds[AgentId.SCRIPT.name]) {
                scriptAgent.execute(savedProject, instruction).getOrThrow()
            }
            stepStatuses[1] = JobStatus.COMPLETED.name
            stepStatuses[2] = JobStatus.COMPLETED.name
            stepStatuses[3] = JobStatus.COMPLETED.name

            val updatedProjAfterScript = savedProject.copy(
                storySummary = savedProject.storySummary,
                pipelineStepStatuses = stepStatuses
            )

            val createdChars = executeWithRetry(taskIds[AgentId.CHARACTER.name]) {
                characterAgent.createProfiles(updatedProjAfterScript).getOrThrow()
            }
            stepStatuses[4] = JobStatus.COMPLETED.name

            // Generate 1st character reference image or mark ready
            if (createdChars.isNotEmpty()) {
                stepStatuses[5] = JobStatus.RUNNING.name
                val charImgRes = characterAgent.generateReferenceImage(userId, createdChars.first(), plan.visualStyle)
                stepStatuses[5] = if (charImgRes.isSuccess) JobStatus.COMPLETED.name else JobStatus.FAILED.name
                taskIds[AgentId.IMAGE.name]?.let { tid ->
                    repo.updateAgentTask(
                        tid,
                        mapOf(
                            "status" to stepStatuses[5],
                            "outputSummary" to (charImgRes.getOrNull()?.localImagePath ?: ""),
                            "errorMessage" to (charImgRes.exceptionOrNull()?.localizedMessage ?: "")
                        )
                    )
                }
            }

            executeWithRetry(taskIds[AgentId.ANIMATION.name]) {
                animationAgent.buildAnimationAndPrompts(updatedProjAfterScript, createdScenes, createdChars).getOrThrow()
            }
            stepStatuses[6] = JobStatus.COMPLETED.name

            // External Video step: mark WAITING_APPROVAL or WAITING_CONNECTION honestly!
            val videoConnected = videoAgent.isExternalVideoConfigured()
            stepStatuses[7] = if (!videoConnected) {
                JobStatus.WAITING_CONNECTION.name
            } else if (requireApprovalForExternal) {
                JobStatus.WAITING_APPROVAL.name
            } else {
                JobStatus.QUEUED.name
            }
            taskIds[AgentId.VIDEO.name]?.let { tid ->
                repo.updateAgentTask(
                    tid,
                    mapOf(
                        "status" to stepStatuses[7],
                        "outputSummary" to "Prepared ${createdScenes.size} Google Flow & video prompts.",
                        "errorMessage" to if (!videoConnected) "Waiting for external video provider connection." else ""
                    )
                )
            }

            // Voice step: if ElevenLabs key missing, mark WAITING_APPROVAL/READY for user choice (ElevenLabs or Device TTS)
            val elevenConfigured = creds.hasApiKey(ProviderType.ELEVENLABS) && creds.isProviderEnabled(ProviderType.ELEVENLABS, true)
            stepStatuses[8] = if (elevenConfigured && requireApprovalForExternal) {
                JobStatus.WAITING_APPROVAL.name
            } else if (!elevenConfigured) {
                JobStatus.WAITING_CONNECTION.name
            } else {
                JobStatus.QUEUED.name
            }
            taskIds[AgentId.VOICE.name]?.let { tid ->
                repo.updateAgentTask(
                    tid,
                    mapOf(
                        "status" to stepStatuses[8],
                        "outputSummary" to if (elevenConfigured) "Ready for ElevenLabs synthesis (approval required)." else "ElevenLabs waiting for key; built-in Device TTS available in Voice Studio."
                    )
                )
            }

            // Editing & Thumbnail plans
            val editRes = executeWithRetry(taskIds[AgentId.EDITING.name]) {
                editingAgent.prepareEditingPlan(updatedProjAfterScript, createdScenes).getOrThrow()
            }
            stepStatuses[9] = JobStatus.IDLE.name
            stepStatuses[10] = JobStatus.COMPLETED.name

            // Generate 16:9 Thumbnail via Nano Banana
            stepStatuses[11] = JobStatus.RUNNING.name
            val thumbRes = thumbnailAgent.generateThumbnail(userId, updatedProjAfterScript, editRes.second, "16:9")
            stepStatuses[11] = if (thumbRes.isSuccess) JobStatus.COMPLETED.name else JobStatus.FAILED.name
            taskIds[AgentId.THUMBNAIL.name]?.let { tid ->
                repo.updateAgentTask(
                    tid,
                    mapOf(
                        "status" to stepStatuses[11],
                        "outputSummary" to (thumbRes.getOrNull() ?: editRes.second),
                        "errorMessage" to (thumbRes.exceptionOrNull()?.localizedMessage ?: "")
                    )
                )
            }

            // Production Manager final audit
            executeWithRetry(taskIds[AgentId.PRODUCTION_MANAGER.name]) {
                productionManager.auditAndCompileReport(updatedProjAfterScript, createdScenes, createdChars, 1).getOrThrow()
            }
            stepStatuses[12] = JobStatus.COMPLETED.name
            stepStatuses[13] = JobStatus.IDLE.name

            val finalProjectStatus = if (stepStatuses.any { it == JobStatus.WAITING_APPROVAL.name }) {
                JobStatus.WAITING_APPROVAL.name
            } else {
                JobStatus.COMPLETED.name
            }

            repo.updateProjectFields(
                projectId,
                mapOf(
                    "status" to finalProjectStatus,
                    "currentStepIndex" to 12L,
                    "pipelineStepStatuses" to stepStatuses
                )
            )
            Result.success(projectId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun <T> executeWithRetry(
        taskId: String?,
        block: suspend () -> T
    ): T {
        var attempt = 0
        var lastError: Exception? = null
        while (attempt < 2) {
            try {
                if (taskId != null) {
                    repo.updateAgentTask(
                        taskId,
                        mapOf(
                            "status" to JobStatus.RUNNING.name,
                            "retryCount" to attempt.toLong(),
                            "errorMessage" to ""
                        )
                    )
                }
                val result = block()
                if (taskId != null) {
                    repo.updateAgentTask(
                        taskId,
                        mapOf(
                            "status" to JobStatus.COMPLETED.name,
                            "outputSummary" to "Completed successfully on attempt ${attempt + 1}"
                        )
                    )
                }
                return result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                attempt++
            }
        }
        if (taskId != null) {
            repo.updateAgentTask(
                taskId,
                mapOf(
                    "status" to JobStatus.FAILED.name,
                    "retryCount" to attempt.toLong(),
                    "errorMessage" to (lastError?.localizedMessage ?: "Agent task failed.")
                )
            )
        }
        throw lastError ?: IllegalStateException("Task failed")
    }

    suspend fun runSinglePipelineStep(
        userId: String,
        project: StudioProject,
        scenes: List<StudioScene>,
        characters: List<StudioCharacter>,
        stepIndex: Int
    ): Result<Unit> {
        val statuses = project.pipelineStepStatuses.toMutableList()
        while (statuses.size < 14) statuses.add(JobStatus.IDLE.name)

        return try {
            statuses[stepIndex] = JobStatus.RUNNING.name
            repo.updateProjectFields(project.id, mapOf("pipelineStepStatuses" to statuses))

            when (stepIndex) {
                0, 1, 2, 3 -> {
                    scriptAgent.execute(project, project.prompt).getOrThrow()
                    statuses[0] = JobStatus.COMPLETED.name
                    statuses[1] = JobStatus.COMPLETED.name
                    statuses[2] = JobStatus.COMPLETED.name
                    statuses[3] = JobStatus.COMPLETED.name
                }
                4 -> {
                    characterAgent.createProfiles(project).getOrThrow()
                    statuses[4] = JobStatus.COMPLETED.name
                }
                5 -> {
                    val target = characters.firstOrNull { it.projectId == project.id } ?: characters.firstOrNull()
                        ?: throw IllegalStateException("Create character profiles first (Step 5).")
                    characterAgent.generateReferenceImage(userId, target, project.visualStyle).getOrThrow()
                    statuses[5] = JobStatus.COMPLETED.name
                }
                6 -> {
                    animationAgent.buildAnimationAndPrompts(project, scenes, characters).getOrThrow()
                    statuses[6] = JobStatus.COMPLETED.name
                }
                7 -> {
                    if (!videoAgent.isExternalVideoConfigured()) {
                        statuses[7] = JobStatus.WAITING_CONNECTION.name
                    } else {
                        val firstScene = scenes.firstOrNull() ?: throw IllegalStateException("No scenes available.")
                        videoAgent.submitSceneToProvider(project, firstScene).getOrThrow()
                        statuses[7] = JobStatus.COMPLETED.name
                    }
                }
                8 -> {
                    val firstScene = scenes.firstOrNull() ?: throw IllegalStateException("No scenes available.")
                    voiceAgent.generateSceneVoiceover(userId, project, firstScene, "", preferElevenLabs = false).getOrThrow()
                    statuses[8] = JobStatus.COMPLETED.name
                }
                9, 10 -> {
                    editingAgent.prepareEditingPlan(project, scenes).getOrThrow()
                    statuses[stepIndex] = JobStatus.COMPLETED.name
                }
                11 -> {
                    thumbnailAgent.generateThumbnail(userId, project, project.thumbnailConcept.ifBlank { project.title }, "16:9").getOrThrow()
                    statuses[11] = JobStatus.COMPLETED.name
                }
                12 -> {
                    productionManager.auditAndCompileReport(project, scenes, characters, scenes.size).getOrThrow()
                    statuses[12] = JobStatus.COMPLETED.name
                }
                13 -> {
                    editingAgent.exportPackage(project, scenes, project.editingHandoffFormat).getOrThrow()
                    statuses[13] = JobStatus.COMPLETED.name
                }
            }

            repo.updateProjectFields(
                project.id,
                mapOf(
                    "pipelineStepStatuses" to statuses,
                    "currentStepIndex" to stepIndex.toLong(),
                    "status" to JobStatus.COMPLETED.name
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            statuses[stepIndex] = JobStatus.FAILED.name
            repo.updateProjectFields(project.id, mapOf("pipelineStepStatuses" to statuses))
            Result.failure(e)
        }
    }
}
