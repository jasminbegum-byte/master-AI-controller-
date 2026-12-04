package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.domain.ChatMessageRecord
import com.example.domain.ChatRole
import com.example.domain.StudioCharacter
import com.example.domain.StudioProject
import com.example.domain.StudioScene
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiControllerService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val IMAGE_MODEL = "gemini-nano-banana-2.1"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class PlannedTaskSpec(
    val agentId: String,
    val title: String,
    val description: String,
    val requiresApproval: Boolean
)

data class ControllerPlanResult(
    val projectTitle: String,
    val detectedLanguage: String,
    val visualStyle: String,
    val storySummary: String,
    val controllerReply: String,
    val tasks: List<PlannedTaskSpec>
)

data class GeneratedSceneSpec(
    val sceneNumber: Int,
    val title: String,
    val narration: String,
    val dialogue: String,
    val visualDescription: String,
    val durationSeconds: Int,
    val transition: String,
    val captionText: String
)

data class ScriptGenerationResult(
    val storySummary: String,
    val scriptText: String,
    val scenes: List<GeneratedSceneSpec>
)

data class GeneratedCharacterSpec(
    val name: String,
    val role: String,
    val personality: String,
    val appearancePrompt: String,
    val voiceStyle: String
)

data class ScenePromptUpdate(
    val sceneNumber: Int,
    val animationNotes: String,
    val videoPrompt: String,
    val flowPrompt: String
)

data class AnimationVideoPlanResult(
    val animationPlan: String,
    val sceneUpdates: List<ScenePromptUpdate>
)

data class EditingThumbnailResult(
    val editingNotes: String,
    val thumbnailConcept: String
)

class GeminiControllerService {

    private val systemPrompt = content {
        text(
            "You are MASTER AI CONTROLLER, the central AI orchestrator of MASTER AI STUDIO. " +
                "You understand and respond naturally in both Bengali (বাংলা) and English. " +
                "Never fabricate completed actions. Always produce structured, production-ready film, script, animation, voice, and editing deliverables."
        )
    }

    private val primaryChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.LOW }
            },
            systemInstruction = systemPrompt
        )
    }

    private val fallbackChatModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
            },
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Gemini model timed out; failing over to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary Gemini model hit transient error; failing over to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun structuredConfig(schema: Schema, level: ThinkingLevel, maxTokens: Int = 8192) =
        generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig { thinkingLevel = level }
        }

    private suspend fun generateStructuredJson(schema: Schema, prompt: String, maxTokens: Int = 8192): JSONObject {
        val primary by lazy {
            Firebase.ai.generativeModel(
                modelName = PRIMARY_MODEL,
                generationConfig = structuredConfig(schema, ThinkingLevel.LOW, maxTokens),
                systemInstruction = systemPrompt
            )
        }
        val fallback by lazy {
            Firebase.ai.generativeModel(
                modelName = FALLBACK_MODEL,
                generationConfig = structuredConfig(schema, ThinkingLevel.MINIMAL, maxTokens),
                systemInstruction = systemPrompt
            )
        }
        val jsonString = runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString()
        }
        if (jsonString.isBlank()) {
            throw IllegalStateException("Gemini returned an empty JSON response.")
        }
        return JSONObject(jsonString)
    }

    suspend fun testConnection(): Result<String> {
        return try {
            val response = runWithFallback(primaryChatModel, fallbackChatModel) { model ->
                model.generateContent("Reply with OK")
            }
            val text = response.text.orEmpty().trim()
            if (text.isBlank()) {
                Result.failure(IllegalStateException("Gemini returned an empty ping response."))
            } else {
                Result.success("Connected ($PRIMARY_MODEL -> $FALLBACK_MODEL failover ready)")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini connection test failed", e)
            Result.failure(e)
        }
    }

    suspend fun chatStream(
        historyMessages: List<ChatMessageRecord>,
        userMessage: String,
        projectContext: StudioProject?,
        onChunk: (String) -> Unit
    ): String {
        val contextPrefix = if (projectContext != null) {
            "Active Project: \"${projectContext.title}\" | Language: ${projectContext.language} | " +
                "Style: ${projectContext.visualStyle} | Status: ${projectContext.status}\n" +
                "Story: ${projectContext.storySummary.take(600)}\n\n"
        } else ""

        val history: List<Content> = historyMessages.takeLast(12).map { msg ->
            val role = if (msg.role == ChatRole.USER.name) "user" else "model"
            content(role) { text(msg.text) }
        }

        return runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val chat = model.startChat(history = history)
            val accumulated = StringBuilder()
            chat.sendMessageStream(contextPrefix + userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    suspend fun planProduction(instruction: String, preferredLanguage: String, styleHint: String): ControllerPlanResult {
        val schema = Schema.obj(
            properties = mapOf(
                "projectTitle" to Schema.string("Concise production title in the instruction's language"),
                "detectedLanguage" to Schema.enumeration(listOf("bn", "en"), "bn if Bengali, en if English"),
                "visualStyle" to Schema.enumeration(
                    listOf("Cinematic", "2D", "3D", "Cartoon", "Realistic"),
                    "Best matching animation/visual style"
                ),
                "storySummary" to Schema.string("Rich narrative premise and emotional arc"),
                "controllerReply" to Schema.string("Natural response from Master AI Controller explaining the plan in user's language"),
                "tasks" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "agentId" to Schema.enumeration(
                                listOf("SCRIPT", "CHARACTER", "ANIMATION", "VOICE", "IMAGE", "VIDEO", "EDITING", "THUMBNAIL", "PRODUCTION_MANAGER")
                            ),
                            "title" to Schema.string("Short task title"),
                            "description" to Schema.string("Specific task instruction"),
                            "requiresApproval" to Schema.boolean("True for external paid API actions such as external video/ElevenLabs submission")
                        )
                    ),
                    description = "Ordered list of tasks assigned to specialized agents"
                )
            )
        )
        val prompt = """
            Analyze this user production request and create a complete Master AI Controller orchestration plan.
            User Request: "$instruction"
            Preferred UI Language: $preferredLanguage
            Preferred Style Hint: $styleHint
            If the request is in Bengali or asks for Bengali content, set detectedLanguage="bn" and write projectTitle, storySummary, and controllerReply in natural Bengali (বাংলা).
            Assign tasks across SCRIPT, CHARACTER, ANIMATION, VOICE, IMAGE, VIDEO, EDITING, THUMBNAIL, and PRODUCTION_MANAGER.
        """.trimIndent()

        val json = generateStructuredJson(schema, prompt, maxTokens = 4096)
        val tasksArr = json.getJSONArray("tasks")
        val tasks = (0 until tasksArr.length()).map { i ->
            val obj = tasksArr.getJSONObject(i)
            PlannedTaskSpec(
                agentId = obj.getString("agentId"),
                title = obj.getString("title"),
                description = obj.getString("description"),
                requiresApproval = obj.optBoolean("requiresApproval", false)
            )
        }
        return ControllerPlanResult(
            projectTitle = json.getString("projectTitle"),
            detectedLanguage = json.optString("detectedLanguage", preferredLanguage),
            visualStyle = json.optString("visualStyle", styleHint),
            storySummary = json.getString("storySummary"),
            controllerReply = json.getString("controllerReply"),
            tasks = tasks
        )
    }

    suspend fun generateScriptAndScenes(
        title: String,
        instruction: String,
        language: String,
        style: String,
        storySummary: String
    ): ScriptGenerationResult {
        val schema = Schema.obj(
            properties = mapOf(
                "storySummary" to Schema.string("Complete story synopsis"),
                "scriptText" to Schema.string("Full formatted screenplay with scene headers, narration, and dialogue"),
                "scenes" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "sceneNumber" to Schema.integer("Sequential 1-based scene number"),
                            "title" to Schema.string("Scene title"),
                            "narration" to Schema.string("Voiceover narration text in target language"),
                            "dialogue" to Schema.string("Character dialogue in target language"),
                            "visualDescription" to Schema.string("Detailed shot visual description"),
                            "durationSeconds" to Schema.integer("Estimated duration 4 to 20 seconds"),
                            "transition" to Schema.string("Transition effect such as Cross Dissolve, Cut, Fade to Black"),
                            "captionText" to Schema.string("On-screen subtitle/caption line")
                        )
                    ),
                    description = "4 to 6 cinematic scenes"
                )
            )
        )
        val langLabel = if (language == "bn") "Bengali (বাংলা)" else "English"
        val prompt = """
            Act as AI Script Agent.
            Project Title: "$title"
            Request: "$instruction"
            Language for script, narration, dialogue, and captions: $langLabel
            Visual Style: $style
            Story Premise: "$storySummary"
            Generate a cohesive story, full formatted screenplay, and 4 to 6 sequential scenes maintaining strict character and plot continuity.
        """.trimIndent()

        val json = generateStructuredJson(schema, prompt, maxTokens = 8192)
        val arr = json.getJSONArray("scenes")
        val scenes = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            GeneratedSceneSpec(
                sceneNumber = o.optInt("sceneNumber", i + 1),
                title = o.getString("title"),
                narration = o.optString("narration", ""),
                dialogue = o.optString("dialogue", ""),
                visualDescription = o.optString("visualDescription", ""),
                durationSeconds = o.optInt("durationSeconds", 6).coerceIn(2, 60),
                transition = o.optString("transition", "Cross Dissolve"),
                captionText = o.optString("captionText", "")
            )
        }
        return ScriptGenerationResult(
            storySummary = json.getString("storySummary"),
            scriptText = json.getString("scriptText"),
            scenes = scenes
        )
    }

    suspend fun generateCharacters(
        title: String,
        storySummary: String,
        language: String,
        style: String
    ): List<GeneratedCharacterSpec> {
        val schema = Schema.obj(
            properties = mapOf(
                "characters" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "name" to Schema.string("Character name"),
                            "role" to Schema.string("Role in story"),
                            "personality" to Schema.string("Personality and emotional arc"),
                            "appearancePrompt" to Schema.string("Detailed English visual prompt for consistent character image generation including clothing, age, lighting, and $style style"),
                            "voiceStyle" to Schema.string("Recommended voice timbre, age, and emotion")
                        )
                    )
                )
            )
        )
        val prompt = """
            Act as AI Character Agent.
            Project: "$title" | Language: $language | Style: $style
            Story: "$storySummary"
            Create 2 to 4 original characters with consistent visual appearance prompts (in English for image generators) and voice style profiles.
        """.trimIndent()

        val json = generateStructuredJson(schema, prompt, maxTokens = 4096)
        val arr = json.getJSONArray("characters")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            GeneratedCharacterSpec(
                name = o.getString("name"),
                role = o.optString("role", "Lead"),
                personality = o.optString("personality", ""),
                appearancePrompt = o.optString("appearancePrompt", ""),
                voiceStyle = o.optString("voiceStyle", "")
            )
        }
    }

    suspend fun generateAnimationAndVideoPrompts(
        project: StudioProject,
        scenes: List<StudioScene>,
        characters: List<StudioCharacter>
    ): AnimationVideoPlanResult {
        val schema = Schema.obj(
            properties = mapOf(
                "animationPlan" to Schema.string("Overall animation direction, color palette, camera grammar, and frame-rate/style guide"),
                "sceneUpdates" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "sceneNumber" to Schema.integer("Matching scene number"),
                            "animationNotes" to Schema.string("Camera movement, character motion, and lighting cues"),
                            "videoPrompt" to Schema.string("High-detail English text-to-video / image-to-video prompt keeping character consistency"),
                            "flowPrompt" to Schema.string("Google Flow compatible structured shot prompt with subject, camera motion, lighting, lens, and mood")
                        )
                    )
                )
            )
        )
        val charDigest = characters.joinToString("\n") { "- ${it.name}: ${it.appearancePrompt}" }
        val sceneDigest = scenes.joinToString("\n") {
            "Scene ${it.sceneNumber} (${it.title}): ${it.visualDescription} | Narration: ${it.narration}"
        }
        val prompt = """
            Act as AI Animation Agent and AI Video Agent.
            Project: "${project.title}" | Style: ${project.visualStyle}
            Characters:
            $charDigest
            
            Scenes:
            $sceneDigest
            
            Create an overall animation plan and per-scene animation notes, standard video-generation prompts, and Google Flow-compatible shot prompts.
        """.trimIndent()

        val json = generateStructuredJson(schema, prompt, maxTokens = 8192)
        val arr = json.getJSONArray("sceneUpdates")
        val updates = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            ScenePromptUpdate(
                sceneNumber = o.optInt("sceneNumber", i + 1),
                animationNotes = o.optString("animationNotes", ""),
                videoPrompt = o.optString("videoPrompt", ""),
                flowPrompt = o.optString("flowPrompt", "")
            )
        }
        return AnimationVideoPlanResult(
            animationPlan = json.getString("animationPlan"),
            sceneUpdates = updates
        )
    }

    suspend fun generateEditingAndThumbnailPlan(
        project: StudioProject,
        scenes: List<StudioScene>
    ): EditingThumbnailResult {
        val schema = Schema.obj(
            properties = mapOf(
                "editingNotes" to Schema.string("Timeline pacing, audio ducking, LUT/color grade, captions, and CapCut/DaVinci/Premiere/Shotcut assembly plan"),
                "thumbnailConcept" to Schema.string("Compelling portrait and landscape thumbnail visual concepts, typography hook, and image generation prompt")
            )
        )
        val sceneSummary = scenes.joinToString("\n") {
            "Scene ${it.sceneNumber}: ${it.title} (${it.durationSeconds}s, ${it.transition})"
        }
        val prompt = """
            Act as AI Video Editing Agent & AI Thumbnail Agent.
            Project: "${project.title}" | Language: ${project.language} | Style: ${project.visualStyle}
            Handoff Target: ${project.editingHandoffFormat}
            Scenes:
            $sceneSummary
            Provide a complete editing timeline & post-production plan plus high-CTR portrait/landscape thumbnail concepts.
        """.trimIndent()
        val json = generateStructuredJson(schema, prompt, maxTokens = 4096)
        return EditingThumbnailResult(
            editingNotes = json.getString("editingNotes"),
            thumbnailConcept = json.getString("thumbnailConcept")
        )
    }

    suspend fun auditProduction(
        project: StudioProject,
        scenes: List<StudioScene>,
        characters: List<StudioCharacter>,
        assetCount: Int
    ): String {
        val missingVoice = scenes.count { it.localAudioPath.isNullOrBlank() }
        val missingVisual = scenes.count { it.localImagePath.isNullOrBlank() && it.localVideoPath.isNullOrBlank() }
        val prompt = """
            Act as AI Production Manager. Audit this production and produce a concise actionable report in ${if (project.language == "bn") "Bengali (বাংলা)" else "English"}:
            Title: ${project.title}
            Total Scenes: ${scenes.size}
            Characters: ${characters.size}
            Saved Media Assets: $assetCount
            Scenes Missing Voiceover File: $missingVoice
            Scenes Missing Visual/Video File: $missingVisual
            Script Length: ${project.scriptText.length} chars
            Animation Plan Ready: ${project.animationPlan.isNotBlank()}
            Editing Notes Ready: ${project.editingNotes.isNotBlank()}
            Thumbnail Concept Ready: ${project.thumbnailConcept.isNotBlank()}
            Summarize readiness, highlight missing assets honestly, and list next steps before final export.
        """.trimIndent()
        val response = runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buf.append(chunk.text.orEmpty())
            }
            buf.toString()
        }
        return response.ifBlank { "Audit completed: ${scenes.size} scenes, $missingVoice missing audio, $missingVisual missing visuals." }
    }

    suspend fun generateStudioImage(
        prompt: String,
        aspectRatioLabel: String = "16:9"
    ): Bitmap {
        val ratio = when (aspectRatioLabel) {
            "1:1" -> AspectRatio.SQUARE_1x1
            "9:16" -> AspectRatio.PORTRAIT_9x16
            "4:3" -> AspectRatio.LANDSCAPE_4x3
            "3:4" -> AspectRatio.PORTRAIT_3x4
            else -> AspectRatio.LANDSCAPE_16x9
        }
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(ratio)
                .setImageSize(ImageSize.SIZE_1K)
                .build()
        }
        val model = Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL,
            generationConfig = config
        )
        return withTimeout(IMAGE_TIMEOUT_MS) {
            val response = model.generateContent(prompt)
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: throw IllegalStateException("Gemini image model returned no image bytes.")
        }
    }

    suspend fun editStudioImage(
        inputBitmap: Bitmap,
        editInstruction: String,
        aspectRatioLabel: String = "16:9"
    ): Bitmap {
        val ratio = when (aspectRatioLabel) {
            "1:1" -> AspectRatio.SQUARE_1x1
            "9:16" -> AspectRatio.PORTRAIT_9x16
            "4:3" -> AspectRatio.LANDSCAPE_4x3
            "3:4" -> AspectRatio.PORTRAIT_3x4
            else -> AspectRatio.LANDSCAPE_16x9
        }
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(ratio)
                .setImageSize(ImageSize.SIZE_1K)
                .build()
        }
        val model = Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL,
            generationConfig = config
        )
        return withTimeout(IMAGE_TIMEOUT_MS) {
            val response = model.generateContent(
                content {
                    image(inputBitmap)
                    text(editInstruction)
                }
            )
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: throw IllegalStateException("Gemini image editing returned no image.")
        }
    }
}
