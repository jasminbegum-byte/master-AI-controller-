package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.agents.AnimationAgent
import com.example.agents.CharacterAgent
import com.example.agents.ImageAgent
import com.example.agents.MasterOrchestrator
import com.example.agents.ProductionManagerAgent
import com.example.agents.ScriptAgent
import com.example.agents.ThumbnailAgent
import com.example.agents.VideoAgent
import com.example.agents.VideoEditingAgent
import com.example.agents.VoiceAgent
import com.example.core.AppLanguage
import com.example.core.EncryptedCredentialsStore
import com.example.core.MediaFileStorage
import com.example.core.PreferencesManager
import com.example.core.StudioPreferences
import com.example.core.WorkspaceMode
import com.example.data.ai.AndroidVoiceEngine
import com.example.data.ai.ElevenLabsClient
import com.example.data.ai.ExternalProviderAdapters
import com.example.data.ai.GeminiControllerService
import com.example.data.local.StudioRepository
import com.example.domain.AgentId
import com.example.domain.AgentTaskRecord
import com.example.domain.AssetType
import com.example.domain.ChatMessageRecord
import com.example.domain.ChatRole
import com.example.domain.ElevenLabsVoice
import com.example.domain.JobStatus
import com.example.domain.PipelineCatalog
import com.example.domain.ProviderConnectionState
import com.example.domain.ProviderType
import com.example.domain.StudioAsset
import com.example.domain.StudioCharacter
import com.example.domain.StudioProject
import com.example.domain.StudioScene
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "StudioViewModel"

sealed interface StreamUiState<out T> {
    data object Loading : StreamUiState<Nothing>
    data class Success<T>(val data: T) : StreamUiState<T>
    data class Error(val message: String) : StreamUiState<Nothing>
}

enum class StudioDestination {
    DASHBOARD,
    CONTROLLER,
    AGENTS,
    CHAT,
    VIDEO_STUDIO,
    ANIMATION_STUDIO,
    VOICE_STUDIO,
    IMAGE_STUDIO,
    EDITING_STUDIO,
    THUMBNAIL_STUDIO,
    LIBRARY,
    PROVIDERS,
    SETTINGS
}

class StudioViewModel(
    private val appContext: Context,
    private val currentUserId: String,
    private val repo: StudioRepository,
    private val prefs: PreferencesManager,
    private val creds: EncryptedCredentialsStore,
    private val mediaStorage: MediaFileStorage,
    private val gemini: GeminiControllerService,
    private val elevenLabs: ElevenLabsClient,
    private val externalAdapters: ExternalProviderAdapters,
    val voiceEngine: AndroidVoiceEngine
) : ViewModel() {

    private val scriptAgent = ScriptAgent(gemini, repo)
    private val characterAgent = CharacterAgent(gemini, repo, mediaStorage)
    private val animationAgent = AnimationAgent(gemini, repo)
    private val voiceAgent = VoiceAgent(elevenLabs, voiceEngine, creds, mediaStorage, repo)
    private val imageAgent = ImageAgent(gemini, mediaStorage, repo)
    private val videoAgent = VideoAgent(externalAdapters, creds, repo)
    private val editingAgent = VideoEditingAgent(gemini, repo, mediaStorage)
    private val thumbnailAgent = ThumbnailAgent(imageAgent)
    private val productionManager = ProductionManagerAgent(gemini, repo)

    private val orchestrator = MasterOrchestrator(
        gemini = gemini,
        repo = repo,
        creds = creds,
        scriptAgent = scriptAgent,
        characterAgent = characterAgent,
        animationAgent = animationAgent,
        voiceAgent = voiceAgent,
        imageAgent = imageAgent,
        videoAgent = videoAgent,
        editingAgent = editingAgent,
        thumbnailAgent = thumbnailAgent,
        productionManager = productionManager
    )

    val preferences: StateFlow<StudioPreferences> = prefs.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), StudioPreferences())

    private val _selectedProjectId = MutableStateFlow("")
    val selectedProjectId: StateFlow<String> = _selectedProjectId.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _busyLabel = MutableStateFlow("")
    val busyLabel: StateFlow<String> = _busyLabel.asStateFlow()

    private val _streamingChatReply = MutableStateFlow("")
    val streamingChatReply: StateFlow<String> = _streamingChatReply.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    private val _elevenLabsVoices = MutableStateFlow<List<ElevenLabsVoice>>(emptyList())
    val elevenLabsVoices: StateFlow<List<ElevenLabsVoice>> = _elevenLabsVoices.asStateFlow()

    private val _selectedElevenVoiceId = MutableStateFlow("")
    val selectedElevenVoiceId: StateFlow<String> = _selectedElevenVoiceId.asStateFlow()

    private val _providerStates = MutableStateFlow<Map<ProviderType, ProviderConnectionState>>(buildInitialProviderMap())
    val providerStates: StateFlow<Map<ProviderType, ProviderConnectionState>> = _providerStates.asStateFlow()

    private fun <T> Flow<List<T>>.asSafeStream(label: String): StateFlow<StreamUiState<List<T>>> =
        this.map<List<T>, StreamUiState<List<T>>> { StreamUiState.Success(it) }
            .catch { error ->
                if (error is CancellationException) throw error
                Log.w(TAG, "Error observing $label", error)
                emit(StreamUiState.Error(error.message ?: "Failed to load $label"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), StreamUiState.Loading)

    val projectsState: StateFlow<StreamUiState<List<StudioProject>>> =
        repo.observeProjects(currentUserId).asSafeStream("projects")

    val charactersState: StateFlow<StreamUiState<List<StudioCharacter>>> =
        repo.observeCharacters(currentUserId).asSafeStream("characters")

    val assetsState: StateFlow<StreamUiState<List<StudioAsset>>> =
        repo.observeAssets(currentUserId).asSafeStream("assets")

    val agentTasksState: StateFlow<StreamUiState<List<AgentTaskRecord>>> =
        repo.observeAgentTasks(currentUserId).asSafeStream("agentTasks")

    val chatMessagesState: StateFlow<StreamUiState<List<ChatMessageRecord>>> =
        repo.observeChatMessages(currentUserId).asSafeStream("chatMessages")

    val activeProject: StateFlow<StudioProject?> = combine(
        projectsState,
        _selectedProjectId,
        preferences
    ) { state, selectedId, pref ->
        val list = (state as? StreamUiState.Success)?.data.orEmpty()
        val idToUse = selectedId.ifBlank { pref.activeProjectId }
        list.firstOrNull { it.id == idToUse } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeScenesState: StateFlow<StreamUiState<List<StudioScene>>> =
        activeProject.flatMapLatest { proj ->
            if (proj == null || proj.id.isBlank()) {
                flowOf(StreamUiState.Success(emptyList()))
            } else {
                repo.observeScenes(currentUserId, proj.id)
                    .map<List<StudioScene>, StreamUiState<List<StudioScene>>> { StreamUiState.Success(it) }
                    .catch { error ->
                        if (error is CancellationException) throw error
                        Log.w(TAG, "Error observing scenes", error)
                        emit(StreamUiState.Error(error.message ?: "Failed to load scenes"))
                    }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), StreamUiState.Loading)

    init {
        refreshProviderSnapshot()
    }

    override fun onCleared() {
        super.onCleared()
        voiceEngine.release()
    }

    private fun buildInitialProviderMap(): Map<ProviderType, ProviderConnectionState> {
        return ProviderType.entries.associateWith { type ->
            val enabled = creds.isProviderEnabled(type, defaultEnabled = true)
            val hasKey = !type.requiresApiKey || creds.hasApiKey(type)
            val endpoint = creds.getEndpoint(type, type.defaultEndpoint)
            val status = when {
                !enabled -> JobStatus.IDLE
                !type.requiresApiKey -> JobStatus.COMPLETED
                hasKey && endpoint.isNotBlank() -> JobStatus.QUEUED
                else -> JobStatus.WAITING_CONNECTION
            }
            ProviderConnectionState(
                type = type,
                status = status,
                enabled = enabled,
                hasKey = hasKey,
                endpointUrl = endpoint,
                usageSummary = when (type) {
                    ProviderType.GEMINI_AI -> "Models: gemini-4-hydrogen + gemini-3.5-flash-lite + nano-banana-2.1"
                    ProviderType.LOCAL_DB -> "On-Device Room SQLite Database (No Sign-In Required)"
                    else -> if (hasKey) "Credentials stored securely; tap Test Connection" else "Waiting for API key & connection"
                }
            )
        }
    }

    fun refreshProviderSnapshot() {
        _providerStates.value = buildInitialProviderMap()
    }

    fun dismissFeedback() {
        _feedbackMessage.value = null
        _errorBanner.value = null
    }

    fun selectProject(projectId: String) {
        _selectedProjectId.value = projectId
        viewModelScope.launch { prefs.setActiveProjectId(projectId) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { prefs.setLanguage(language) }
    }

    fun setWorkspaceMode(mode: WorkspaceMode?) {
        viewModelScope.launch { prefs.setWorkspaceMode(mode) }
    }

    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { prefs.setDarkTheme(enabled) }
    }

    fun setAutoSpeakChat(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoSpeakChat(enabled) }
    }

    fun setRequireApproval(require: Boolean) {
        viewModelScope.launch { prefs.setRequireApprovalBeforeExternal(require) }
    }

    fun selectElevenLabsVoice(voiceId: String) {
        _selectedElevenVoiceId.value = voiceId
    }

    // --- MASTER CONTROLLER & FULL PIPELINE ---
    fun launchMasterProduction(instruction: String, styleHint: String = "Cinematic") {
        if (instruction.isBlank()) {
            _errorBanner.value = "Please enter an instruction or film idea."
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Master AI Controller orchestrating agents..."
            _errorBanner.value = null
            try {
                val res = orchestrator.launchProductionFromInstruction(
                    userId = currentUserId,
                    instruction = instruction.trim(),
                    preferredLanguage = preferences.value.language.code,
                    styleHint = styleHint,
                    requireApprovalForExternal = preferences.value.requireApprovalBeforeExternal
                )
                res.fold(
                    onSuccess = { newProjectId ->
                        _selectedProjectId.value = newProjectId
                        prefs.setActiveProjectId(newProjectId)
                        _feedbackMessage.value = "Production pipeline orchestrated for \"$newProjectId\"."
                    },
                    onFailure = { err ->
                        _errorBanner.value = err.localizedMessage ?: "Master Controller orchestration failed."
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    fun runPipelineStep(stepIndex: Int) {
        val proj = activeProject.value ?: run {
            _errorBanner.value = "Create or select a project first."
            return
        }
        val scenes = (activeScenesState.value as? StreamUiState.Success)?.data.orEmpty()
        val chars = (charactersState.value as? StreamUiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Running Step ${stepIndex + 1}..."
            try {
                val res = orchestrator.runSinglePipelineStep(currentUserId, proj, scenes, chars, stepIndex)
                res.fold(
                    onSuccess = { _feedbackMessage.value = "Step ${stepIndex + 1} completed." },
                    onFailure = { _errorBanner.value = it.localizedMessage ?: "Step ${stepIndex + 1} failed." }
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    fun setPipelineStepStatus(stepIndex: Int, status: JobStatus) {
        val proj = activeProject.value ?: return
        val list = proj.pipelineStepStatuses.toMutableList()
        while (list.size < 14) list.add(JobStatus.IDLE.name)
        list[stepIndex] = status.name
        viewModelScope.launch {
            repo.updateProjectFields(proj.id, mapOf("pipelineStepStatuses" to list))
        }
    }

    fun approveOrRetryTask(task: AgentTaskRecord, approveOnly: Boolean) {
        viewModelScope.launch {
            if (approveOnly) {
                repo.updateAgentTask(
                    task.id,
                    mapOf("approved" to true, "status" to JobStatus.QUEUED.name)
                )
                _feedbackMessage.value = "Approved task: ${task.title}"
            } else {
                val proj = activeProject.value ?: return@launch
                val idx = when (task.agentId) {
                    AgentId.SCRIPT.name -> 2
                    AgentId.CHARACTER.name -> 4
                    AgentId.ANIMATION.name -> 6
                    AgentId.VOICE.name -> 8
                    AgentId.IMAGE.name -> 5
                    AgentId.VIDEO.name -> 7
                    AgentId.EDITING.name -> 10
                    AgentId.THUMBNAIL.name -> 11
                    else -> 12
                }
                repo.updateAgentTask(
                    task.id,
                    mapOf("retryCount" to (task.retryCount + 1).coerceAtMost(20L), "status" to JobStatus.RUNNING.name)
                )
                runPipelineStep(idx)
            }
        }
    }

    // --- AI CHAT ---
    fun sendChatMessage(messageText: String) {
        val text = messageText.trim()
        if (text.isBlank()) return
        val lang = preferences.value.language.code
        val proj = activeProject.value
        val history = (chatMessagesState.value as? StreamUiState.Success)?.data.orEmpty()

        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Master AI Controller thinking..."
            _streamingChatReply.value = ""
            try {
                repo.addChatMessage(
                    ChatMessageRecord(
                        projectId = proj?.id.orEmpty(),
                        role = ChatRole.USER.name,
                        senderLabel = "You",
                        text = text,
                        language = lang
                    )
                )
                val fullReply = gemini.chatStream(
                    historyMessages = history,
                    userMessage = text,
                    projectContext = proj
                ) { partial ->
                    _streamingChatReply.value = partial
                }
                _streamingChatReply.value = ""
                if (fullReply.isNotBlank()) {
                    repo.addChatMessage(
                        ChatMessageRecord(
                            projectId = proj?.id.orEmpty(),
                            role = ChatRole.CONTROLLER.name,
                            senderLabel = "Master AI Controller",
                            text = fullReply,
                            language = lang
                        )
                    )
                    if (preferences.value.autoSpeakChat) {
                        voiceEngine.speak(fullReply, lang)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat failed", e)
                _streamingChatReply.value = ""
                _errorBanner.value = e.localizedMessage ?: "AI chat failed."
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            repo.clearChatHistory()
            _feedbackMessage.value = "Conversation history cleared."
        }
    }

    // --- SPECIALIZED STUDIO ACTIONS ---
    fun createBlankProject(title: String, prompt: String, language: String, style: String) {
        viewModelScope.launch {
            val res = repo.createProject(
                StudioProject(
                    title = title.ifBlank { "New Studio Project" },
                    prompt = prompt,
                    language = language,
                    visualStyle = style,
                    status = JobStatus.IDLE.name
                )
            )
            res.fold(
                onSuccess = { id ->
                    selectProject(id)
                    _feedbackMessage.value = "Project created."
                },
                onFailure = { _errorBanner.value = it.localizedMessage ?: "Failed to create project." }
            )
        }
    }

    fun renameProject(project: StudioProject, newTitle: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch {
            repo.updateProjectFields(project.id, mapOf("title" to newTitle.trim().take(120)))
            _feedbackMessage.value = "Project renamed."
        }
    }

    fun duplicateProject(project: StudioProject) {
        val scenes = (activeScenesState.value as? StreamUiState.Success)?.data
            ?.filter { it.projectId == project.id }.orEmpty()
        viewModelScope.launch {
            val res = repo.duplicateProject(project, scenes)
            res.fold(
                onSuccess = { newId ->
                    selectProject(newId)
                    _feedbackMessage.value = "Project duplicated."
                },
                onFailure = { _errorBanner.value = it.localizedMessage ?: "Duplicate failed." }
            )
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repo.deleteProjectWithChildren(projectId)
            _feedbackMessage.value = "Project deleted."
        }
    }

    fun updateProjectTextFields(projectId: String, updates: Map<String, Any>) {
        viewModelScope.launch {
            repo.updateProjectFields(projectId, updates).fold(
                onSuccess = { _feedbackMessage.value = "Saved project changes." },
                onFailure = { _errorBanner.value = it.localizedMessage ?: "Save failed." }
            )
        }
    }

    fun updateScene(scene: StudioScene) {
        viewModelScope.launch {
            repo.upsertScene(scene.projectId, scene).fold(
                onSuccess = { _feedbackMessage.value = "Scene ${scene.sceneNumber} updated." },
                onFailure = { _errorBanner.value = it.localizedMessage ?: "Scene update failed." }
            )
        }
    }

    fun moveSceneOrder(scenes: List<StudioScene>, index: Int, direction: Int) {
        val targetIdx = index + direction
        if (index !in scenes.indices || targetIdx !in scenes.indices) return
        val a = scenes[index]
        val b = scenes[targetIdx]
        viewModelScope.launch {
            repo.upsertScene(a.projectId, a.copy(sceneNumber = b.sceneNumber))
            repo.upsertScene(b.projectId, b.copy(sceneNumber = a.sceneNumber))
        }
    }

    fun generateSceneVoiceover(scene: StudioScene, preferElevenLabs: Boolean) {
        val proj = activeProject.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Generating voiceover for Scene ${scene.sceneNumber}..."
            try {
                val res = voiceAgent.generateSceneVoiceover(
                    userId = currentUserId,
                    project = proj,
                    scene = scene,
                    elevenLabsVoiceId = _selectedElevenVoiceId.value,
                    preferElevenLabs = preferElevenLabs
                )
                res.fold(
                    onSuccess = { path ->
                        _feedbackMessage.value = "Voiceover saved (${File(path).name})."
                    },
                    onFailure = { err ->
                        _errorBanner.value = err.localizedMessage ?: "Voice synthesis failed."
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    fun generateImageInStudio(title: String, prompt: String, aspectRatio: String, isThumbnail: Boolean = false) {
        if (prompt.isBlank()) {
            _errorBanner.value = "Enter an image prompt first."
            return
        }
        val pid = activeProject.value?.id.orEmpty()
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Generating image with Gemini Nano Banana 2.1 (30-60s)..."
            try {
                val res = imageAgent.generateImageAsset(
                    userId = currentUserId,
                    projectId = pid,
                    title = title,
                    prompt = prompt,
                    aspectRatio = aspectRatio,
                    assetType = if (isThumbnail) AssetType.THUMBNAIL else AssetType.IMAGE
                )
                res.fold(
                    onSuccess = { _feedbackMessage.value = "Image generated and saved to library." },
                    onFailure = { _errorBanner.value = it.localizedMessage ?: "Image generation failed." }
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    fun editPickedImage(sourceUri: Uri, editInstruction: String, aspectRatio: String) {
        if (editInstruction.isBlank()) {
            _errorBanner.value = "Enter editing instructions."
            return
        }
        val pid = activeProject.value?.id.orEmpty()
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Editing image with Gemini Nano Banana 2.1..."
            try {
                val bitmap: Bitmap = withContext(Dispatchers.IO) {
                    appContext.contentResolver.openInputStream(sourceUri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    } ?: throw IllegalStateException("Cannot decode selected image.")
                }
                val res = imageAgent.editImageAsset(
                    userId = currentUserId,
                    projectId = pid,
                    title = "Edited: ${editInstruction.take(40)}",
                    sourceBitmap = bitmap,
                    editInstruction = editInstruction,
                    aspectRatio = aspectRatio
                )
                res.fold(
                    onSuccess = { _feedbackMessage.value = "Edited image saved to library." },
                    onFailure = { _errorBanner.value = it.localizedMessage ?: "Image editing failed." }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _errorBanner.value = e.localizedMessage ?: "Image editing failed."
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    fun importUserMedia(uri: Uri, assetType: AssetType, titlePrefix: String, attachToScene: StudioScene? = null) {
        val pid = activeProject.value?.id.orEmpty()
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Importing media into private studio storage..."
            try {
                val defaultExt = if (assetType == AssetType.VIDEO) "mp4" else "png"
                val (path, mime) = mediaStorage.importUriToPrivateStorage(
                    userId = currentUserId,
                    projectId = pid,
                    uri = uri,
                    prefix = titlePrefix,
                    defaultExtension = defaultExt
                )
                repo.addAsset(
                    StudioAsset(
                        projectId = pid,
                        assetType = assetType.name,
                        title = "$titlePrefix (${File(path).name})",
                        promptOrSource = "Imported from device",
                        providerName = "Local Import",
                        localFilePath = path,
                        mimeType = mime,
                        aspectRatio = "original"
                    )
                )
                if (attachToScene != null && pid.isNotBlank()) {
                    val updated = when (assetType) {
                        AssetType.VIDEO -> attachToScene.copy(localVideoPath = path, videoStatus = JobStatus.COMPLETED.name)
                        AssetType.AUDIO -> attachToScene.copy(localAudioPath = path, voiceStatus = JobStatus.COMPLETED.name)
                        else -> attachToScene.copy(localImagePath = path)
                    }
                    repo.upsertScene(pid, updated)
                }
                _feedbackMessage.value = "Media imported successfully."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _errorBanner.value = e.localizedMessage ?: "Media import failed."
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    fun submitSceneToVideoProvider(scene: StudioScene) {
        val proj = activeProject.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Submitting Scene ${scene.sceneNumber} to Video Provider..."
            try {
                videoAgent.submitSceneToProvider(proj, scene).fold(
                    onSuccess = { _feedbackMessage.value = "Video job submitted: $it" },
                    onFailure = { _errorBanner.value = it.localizedMessage ?: "Video submission failed." }
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    fun generateCharacterReference(character: StudioCharacter) {
        val style = activeProject.value?.visualStyle ?: "Cinematic"
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Generating reference sheet for ${character.name}..."
            try {
                characterAgent.generateReferenceImage(currentUserId, character, style).fold(
                    onSuccess = { _feedbackMessage.value = "Reference image generated for ${character.name}." },
                    onFailure = { _errorBanner.value = it.localizedMessage ?: "Character image failed." }
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    fun saveCustomCharacter(name: String, role: String, personality: String, appearancePrompt: String, voiceStyle: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repo.saveCharacter(
                StudioCharacter(
                    projectId = activeProject.value?.id,
                    name = name.trim(),
                    role = role.trim(),
                    personality = personality.trim(),
                    appearancePrompt = appearancePrompt.trim(),
                    voiceStyle = voiceStyle.trim()
                )
            ).fold(
                onSuccess = { _feedbackMessage.value = "Character saved to Character Library." },
                onFailure = { _errorBanner.value = it.localizedMessage ?: "Failed to save character." }
            )
        }
    }

    fun deleteCharacter(character: StudioCharacter) {
        viewModelScope.launch {
            mediaStorage.deleteFileSafely(character.localImagePath)
            repo.deleteCharacter(character.id)
            _feedbackMessage.value = "Character deleted."
        }
    }

    fun deleteAsset(asset: StudioAsset) {
        viewModelScope.launch {
            mediaStorage.deleteFileSafely(asset.localFilePath)
            repo.deleteAsset(asset.id)
            _feedbackMessage.value = "Asset deleted."
        }
    }

    fun exportProjectHandoff(format: String, onShareReady: (File) -> Unit) {
        val proj = activeProject.value ?: run {
            _errorBanner.value = "Select a project to export."
            return
        }
        val scenes = (activeScenesState.value as? StreamUiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            _isBusy.value = true
            _busyLabel.value = "Preparing $format export package..."
            try {
                repo.updateProjectFields(proj.id, mapOf("editingHandoffFormat" to format))
                editingAgent.exportPackage(proj, scenes, format).fold(
                    onSuccess = { file ->
                        _feedbackMessage.value = "Exported ${file.name} ($format)"
                        onShareReady(file)
                    },
                    onFailure = { _errorBanner.value = it.localizedMessage ?: "Export failed." }
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isBusy.value = false
                _busyLabel.value = ""
            }
        }
    }

    // --- PROVIDER CONNECTIONS ---
    fun updateProviderCredentials(type: ProviderType, endpoint: String, apiKey: String, enabled: Boolean) {
        creds.saveEndpoint(type, endpoint)
        if (apiKey.isNotBlank()) creds.saveApiKey(type, apiKey)
        creds.setProviderEnabled(type, enabled)
        refreshProviderSnapshot()
        _feedbackMessage.value = "${type.titleEn} configuration saved securely."
    }

    fun clearProviderKey(type: ProviderType) {
        creds.clearApiKey(type)
        refreshProviderSnapshot()
        _feedbackMessage.value = "Cleared credentials for ${type.titleEn}."
    }

    fun toggleProviderEnabled(type: ProviderType, enabled: Boolean) {
        creds.setProviderEnabled(type, enabled)
        refreshProviderSnapshot()
    }

    fun testProviderConnection(type: ProviderType) {
        viewModelScope.launch {
            val timestamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
            val current = _providerStates.value[type] ?: return@launch
            _providerStates.value = _providerStates.value + (type to current.copy(status = JobStatus.RUNNING, lastError = ""))

            val result: Result<String> = when (type) {
                ProviderType.GEMINI_AI -> gemini.testConnection()
                ProviderType.LOCAL_DB -> repo.testDatabaseConnectivity()
                ProviderType.ELEVENLABS -> {
                    val key = creds.getApiKey(type)
                    val ep = creds.getEndpoint(type, type.defaultEndpoint)
                    val usageRes = elevenLabs.testAndFetchUsage(ep, key)
                    if (usageRes.isSuccess) {
                        val voices = elevenLabs.fetchVoices(ep, key).getOrDefault(emptyList())
                        _elevenLabsVoices.value = voices
                        if (_selectedElevenVoiceId.value.isBlank() && voices.isNotEmpty()) {
                            _selectedElevenVoiceId.value = voices.first().voiceId
                        }
                    }
                    usageRes
                }
                ProviderType.EXTERNAL_IMAGE,
                ProviderType.EXTERNAL_VIDEO,
                ProviderType.EXTERNAL_AUDIO -> {
                    val key = creds.getApiKey(type)
                    val ep = creds.getEndpoint(type, type.defaultEndpoint)
                    externalAdapters.testHttpEndpoint(ep, key)
                }
            }

            val updated = result.fold(
                onSuccess = { info ->
                    current.copy(
                        status = JobStatus.COMPLETED,
                        hasKey = !type.requiresApiKey || creds.hasApiKey(type),
                        usageSummary = info,
                        lastError = "",
                        lastCheckedAt = timestamp
                    )
                },
                onFailure = { err ->
                    val needsConfig = type.requiresApiKey && !creds.hasApiKey(type)
                    current.copy(
                        status = if (needsConfig) JobStatus.WAITING_CONNECTION else JobStatus.FAILED,
                        hasKey = !type.requiresApiKey || creds.hasApiKey(type),
                        lastError = err.localizedMessage ?: "Connection failed",
                        lastCheckedAt = timestamp
                    )
                }
            )
            _providerStates.value = _providerStates.value + (type to updated)
        }
    }

    companion object {
        fun provideFactory(
            appContext: Context,
            currentUserId: String = "local_director"
        ): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val ctx = appContext.applicationContext
                    StudioViewModel(
                        appContext = ctx,
                        currentUserId = currentUserId,
                        repo = StudioRepository(ctx),
                        prefs = PreferencesManager(ctx),
                        creds = EncryptedCredentialsStore(ctx),
                        mediaStorage = MediaFileStorage(ctx),
                        gemini = GeminiControllerService(),
                        elevenLabs = ElevenLabsClient(),
                        externalAdapters = ExternalProviderAdapters(),
                        voiceEngine = AndroidVoiceEngine(ctx)
                    )
                }
            }
    }
}
