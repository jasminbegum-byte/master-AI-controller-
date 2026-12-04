package com.example.agents

import android.graphics.Bitmap
import com.example.core.EncryptedCredentialsStore
import com.example.core.MediaFileStorage
import com.example.data.ai.AndroidVoiceEngine
import com.example.data.ai.ElevenLabsClient
import com.example.data.ai.ExternalProviderAdapters
import com.example.data.ai.GeminiControllerService
import com.example.data.local.StudioRepository
import com.example.domain.AssetType
import com.example.domain.JobStatus
import com.example.domain.ProviderType
import com.example.domain.StudioAsset
import com.example.domain.StudioCharacter
import com.example.domain.StudioProject
import com.example.domain.StudioScene
import java.io.File

class ScriptAgent(
    private val gemini: GeminiControllerService,
    private val repo: StudioRepository
) {
    suspend fun execute(
        project: StudioProject,
        instruction: String
    ): Result<List<StudioScene>> {
        return try {
            val result = gemini.generateScriptAndScenes(
                title = project.title,
                instruction = instruction.ifBlank { project.prompt },
                language = project.language,
                style = project.visualStyle,
                storySummary = project.storySummary
            )
            repo.updateProjectFields(
                project.id,
                mapOf(
                    "storySummary" to result.storySummary,
                    "scriptText" to result.scriptText
                )
            )
            repo.clearProjectScenes(project.id)
            val savedScenes = mutableListOf<StudioScene>()
            result.scenes.forEach { spec ->
                val scene = StudioScene(
                    projectId = project.id,
                    sceneNumber = spec.sceneNumber.toLong(),
                    title = spec.title,
                    narration = spec.narration,
                    dialogue = spec.dialogue,
                    visualDescription = spec.visualDescription,
                    durationSeconds = spec.durationSeconds.toLong(),
                    transition = spec.transition,
                    captionText = spec.captionText
                )
                val id = repo.upsertScene(project.id, scene).getOrNull().orEmpty()
                savedScenes.add(scene.copy(id = id))
            }
            Result.success(savedScenes)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

class CharacterAgent(
    private val gemini: GeminiControllerService,
    private val repo: StudioRepository,
    private val mediaStorage: MediaFileStorage
) {
    suspend fun createProfiles(project: StudioProject): Result<List<StudioCharacter>> {
        return try {
            val specs = gemini.generateCharacters(
                title = project.title,
                storySummary = project.storySummary.ifBlank { project.prompt },
                language = project.language,
                style = project.visualStyle
            )
            val created = mutableListOf<StudioCharacter>()
            specs.forEach { spec ->
                val character = StudioCharacter(
                    projectId = project.id,
                    name = spec.name,
                    role = spec.role,
                    personality = spec.personality,
                    appearancePrompt = spec.appearancePrompt,
                    voiceStyle = spec.voiceStyle
                )
                val id = repo.saveCharacter(character).getOrNull().orEmpty()
                created.add(character.copy(id = id))
            }
            Result.success(created)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun generateReferenceImage(
        userId: String,
        character: StudioCharacter,
        visualStyle: String
    ): Result<StudioCharacter> {
        return try {
            val prompt = "Character design portrait sheet, $visualStyle style, ${character.appearancePrompt}, clean studio lighting, consistent facial features"
            val bitmap = gemini.generateStudioImage(prompt, "1:1")
            val path = mediaStorage.saveBitmap(
                userId = userId,
                projectId = character.projectId.orEmpty(),
                prefix = "char_${character.name.take(12).replace(" ", "_")}",
                bitmap = bitmap
            )
            val updated = character.copy(localImagePath = path)
            repo.saveCharacter(updated)
            repo.addAsset(
                StudioAsset(
                    projectId = character.projectId.orEmpty(),
                    assetType = AssetType.IMAGE.name,
                    title = "Character: ${character.name}",
                    promptOrSource = prompt,
                    providerName = "Gemini Nano Banana 2.1",
                    localFilePath = path,
                    mimeType = "image/png",
                    aspectRatio = "1:1"
                )
            )
            Result.success(updated)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

class AnimationAgent(
    private val gemini: GeminiControllerService,
    private val repo: StudioRepository
) {
    suspend fun buildAnimationAndPrompts(
        project: StudioProject,
        scenes: List<StudioScene>,
        characters: List<StudioCharacter>
    ): Result<String> {
        return try {
            val plan = gemini.generateAnimationAndVideoPrompts(project, scenes, characters)
            repo.updateProjectFields(
                project.id,
                mapOf("animationPlan" to plan.animationPlan)
            )
            scenes.forEach { scene ->
                val match = plan.sceneUpdates.firstOrNull { it.sceneNumber.toLong() == scene.sceneNumber }
                if (match != null) {
                    repo.upsertScene(
                        project.id,
                        scene.copy(
                            animationNotes = match.animationNotes,
                            videoPrompt = match.videoPrompt,
                            flowPrompt = match.flowPrompt
                        )
                    )
                }
            }
            Result.success(plan.animationPlan)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

class VoiceAgent(
    private val elevenLabs: ElevenLabsClient,
    private val voiceEngine: AndroidVoiceEngine,
    private val creds: EncryptedCredentialsStore,
    private val mediaStorage: MediaFileStorage,
    private val repo: StudioRepository
) {
    suspend fun generateSceneVoiceover(
        userId: String,
        project: StudioProject,
        scene: StudioScene,
        elevenLabsVoiceId: String,
        preferElevenLabs: Boolean
    ): Result<String> {
        val text = listOf(scene.narration, scene.dialogue)
            .filter { it.isNotBlank() }
            .joinToString("\n")
        if (text.isBlank()) {
            return Result.failure(IllegalArgumentException("Scene ${scene.sceneNumber} has no narration or dialogue text."))
        }

        val apiKey = creds.getApiKey(ProviderType.ELEVENLABS)
        val endpoint = creds.getEndpoint(ProviderType.ELEVENLABS, ProviderType.ELEVENLABS.defaultEndpoint)
        val elevenEnabled = creds.isProviderEnabled(ProviderType.ELEVENLABS, true)

        if (preferElevenLabs && elevenEnabled && apiKey.isNotBlank() && elevenLabsVoiceId.isNotBlank()) {
            val audioBytesResult = elevenLabs.synthesizeSpeech(endpoint, apiKey, elevenLabsVoiceId, text)
            val bytes = audioBytesResult.getOrElse { err ->
                repo.upsertScene(project.id, scene.copy(voiceStatus = JobStatus.FAILED.name))
                return Result.failure(err)
            }
            val savedPath = mediaStorage.saveAudioBytes(
                userId = userId,
                projectId = project.id,
                prefix = "scene_${scene.sceneNumber}_elevenlabs",
                bytes = bytes,
                extension = "mp3"
            )
            repo.upsertScene(
                project.id,
                scene.copy(localAudioPath = savedPath, voiceStatus = JobStatus.COMPLETED.name)
            )
            repo.addAsset(
                StudioAsset(
                    projectId = project.id,
                    assetType = AssetType.AUDIO.name,
                    title = "Scene ${scene.sceneNumber} Voice (ElevenLabs)",
                    promptOrSource = text.take(400),
                    providerName = "ElevenLabs multilingual_v2",
                    localFilePath = savedPath,
                    mimeType = "audio/mpeg",
                    aspectRatio = "audio"
                )
            )
            return Result.success(savedPath)
        }

        // Built-in Android Speech Synthesis fallback (real WAV file written to storage)
        val placeholderPath = mediaStorage.saveAudioBytes(
            userId = userId,
            projectId = project.id,
            prefix = "scene_${scene.sceneNumber}_tts",
            bytes = ByteArray(0),
            extension = "wav"
        )
        val targetFile = File(placeholderPath)
        val synthResult = voiceEngine.synthesizeToWavFile(text, project.language, targetFile)
        return synthResult.fold(
            onSuccess = { outFile ->
                repo.upsertScene(
                    project.id,
                    scene.copy(localAudioPath = outFile.absolutePath, voiceStatus = JobStatus.COMPLETED.name)
                )
                repo.addAsset(
                    StudioAsset(
                        projectId = project.id,
                        assetType = AssetType.AUDIO.name,
                        title = "Scene ${scene.sceneNumber} Voice (Device TTS)",
                        promptOrSource = text.take(400),
                        providerName = "Android Neural TTS (${project.language})",
                        localFilePath = outFile.absolutePath,
                        mimeType = "audio/wav",
                        aspectRatio = "audio"
                    )
                )
                Result.success(outFile.absolutePath)
            },
            onFailure = { err ->
                mediaStorage.deleteFileSafely(placeholderPath)
                repo.upsertScene(project.id, scene.copy(voiceStatus = JobStatus.FAILED.name))
                Result.failure(err)
            }
        )
    }
}

class ImageAgent(
    private val gemini: GeminiControllerService,
    private val mediaStorage: MediaFileStorage,
    private val repo: StudioRepository
) {
    suspend fun generateImageAsset(
        userId: String,
        projectId: String,
        title: String,
        prompt: String,
        aspectRatio: String,
        assetType: AssetType = AssetType.IMAGE
    ): Result<String> {
        return try {
            val bitmap = gemini.generateStudioImage(prompt, aspectRatio)
            val path = mediaStorage.saveBitmap(userId, projectId, assetType.name.lowercase(), bitmap)
            repo.addAsset(
                StudioAsset(
                    projectId = projectId,
                    assetType = assetType.name,
                    title = title.ifBlank { "Generated Image" },
                    promptOrSource = prompt,
                    providerName = "Gemini Nano Banana 2.1",
                    localFilePath = path,
                    mimeType = "image/png",
                    aspectRatio = aspectRatio
                )
            )
            Result.success(path)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun editImageAsset(
        userId: String,
        projectId: String,
        title: String,
        sourceBitmap: Bitmap,
        editInstruction: String,
        aspectRatio: String
    ): Result<String> {
        return try {
            val bitmap = gemini.editStudioImage(sourceBitmap, editInstruction, aspectRatio)
            val path = mediaStorage.saveBitmap(userId, projectId, "edited", bitmap)
            repo.addAsset(
                StudioAsset(
                    projectId = projectId,
                    assetType = AssetType.IMAGE.name,
                    title = title.ifBlank { "Edited Image" },
                    promptOrSource = editInstruction,
                    providerName = "Gemini Nano Banana 2.1 (Edit)",
                    localFilePath = path,
                    mimeType = "image/png",
                    aspectRatio = aspectRatio
                )
            )
            Result.success(path)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

class VideoAgent(
    private val adapters: ExternalProviderAdapters,
    private val creds: EncryptedCredentialsStore,
    private val repo: StudioRepository
) {
    fun isExternalVideoConfigured(): Boolean {
        val enabled = creds.isProviderEnabled(ProviderType.EXTERNAL_VIDEO, true)
        val key = creds.getApiKey(ProviderType.EXTERNAL_VIDEO)
        val endpoint = creds.getEndpoint(ProviderType.EXTERNAL_VIDEO, "")
        return enabled && key.isNotBlank() && endpoint.isNotBlank()
    }

    suspend fun submitSceneToProvider(project: StudioProject, scene: StudioScene): Result<String> {
        val endpoint = creds.getEndpoint(ProviderType.EXTERNAL_VIDEO, "")
        val apiKey = creds.getApiKey(ProviderType.EXTERNAL_VIDEO)
        if (!creds.isProviderEnabled(ProviderType.EXTERNAL_VIDEO, true) || endpoint.isBlank() || apiKey.isBlank()) {
            repo.upsertScene(project.id, scene.copy(videoStatus = JobStatus.WAITING_CONNECTION.name))
            return Result.failure(
                IllegalStateException("Video provider waiting for connection. Configure endpoint & API key in Provider Connections, or copy the Google Flow prompt.")
            )
        }
        repo.upsertScene(project.id, scene.copy(videoStatus = JobStatus.RUNNING.name))
        val prompt = scene.videoPrompt.ifBlank { scene.flowPrompt.ifBlank { scene.visualDescription } }
        val result = adapters.submitVideoJob(
            endpointUrl = endpoint,
            apiKey = apiKey,
            prompt = prompt,
            durationSeconds = scene.durationSeconds.toInt()
        )
        return result.fold(
            onSuccess = { resp ->
                repo.upsertScene(project.id, scene.copy(videoStatus = JobStatus.COMPLETED.name))
                Result.success(resp)
            },
            onFailure = { err ->
                repo.upsertScene(project.id, scene.copy(videoStatus = JobStatus.FAILED.name))
                Result.failure(err)
            }
        )
    }
}

class VideoEditingAgent(
    private val gemini: GeminiControllerService,
    private val repo: StudioRepository,
    private val mediaStorage: MediaFileStorage
) {
    suspend fun prepareEditingPlan(
        project: StudioProject,
        scenes: List<StudioScene>
    ): Result<Pair<String, String>> {
        return try {
            val res = gemini.generateEditingAndThumbnailPlan(project, scenes)
            repo.updateProjectFields(
                project.id,
                mapOf(
                    "editingNotes" to res.editingNotes,
                    "thumbnailConcept" to res.thumbnailConcept
                )
            )
            Result.success(res.editingNotes to res.thumbnailConcept)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportPackage(
        project: StudioProject,
        scenes: List<StudioScene>,
        format: String
    ): Result<File> {
        return try {
            val file = mediaStorage.exportProductionPackage(project, scenes, format)
            repo.addAsset(
                StudioAsset(
                    projectId = project.id,
                    assetType = AssetType.EXPORT.name,
                    title = "${project.title} ($format)",
                    promptOrSource = "Exported $format handoff package",
                    providerName = "AI Video Editing Agent",
                    localFilePath = file.absolutePath,
                    mimeType = "text/plain",
                    aspectRatio = "package"
                )
            )
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

class ThumbnailAgent(
    private val imageAgent: ImageAgent
) {
    suspend fun generateThumbnail(
        userId: String,
        project: StudioProject,
        conceptPrompt: String,
        aspectRatio: String
    ): Result<String> {
        val fullPrompt = "High-impact YouTube & Cinema Thumbnail, ${project.visualStyle} style, dramatic rim lighting, expressive composition, $conceptPrompt"
        return imageAgent.generateImageAsset(
            userId = userId,
            projectId = project.id,
            title = "Thumbnail (${project.title}, $aspectRatio)",
            prompt = fullPrompt,
            aspectRatio = aspectRatio,
            assetType = AssetType.THUMBNAIL
        )
    }
}

class ProductionManagerAgent(
    private val gemini: GeminiControllerService,
    private val repo: StudioRepository
) {
    suspend fun auditAndCompileReport(
        project: StudioProject,
        scenes: List<StudioScene>,
        characters: List<StudioCharacter>,
        assetCount: Int
    ): Result<String> {
        return try {
            val report = gemini.auditProduction(project, scenes, characters, assetCount)
            repo.updateProjectFields(project.id, mapOf("productionReport" to report))
            Result.success(report)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
