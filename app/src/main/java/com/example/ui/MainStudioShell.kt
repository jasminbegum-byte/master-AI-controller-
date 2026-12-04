package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppLanguage
import com.example.core.MediaFileStorage
import com.example.core.StudioStrings
import com.example.core.WorkspaceMode
import com.example.domain.AssetType
import com.example.domain.JobStatus
import com.example.domain.ProviderType
import com.example.ui.components.StudioBannerStack
import com.example.ui.screens.AiAgentsDirectoryScreen
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.AnimationStudioScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EditingStudioScreen
import com.example.ui.screens.ImageStudioScreen
import com.example.ui.screens.MasterControllerScreen
import com.example.ui.screens.ProjectLibraryScreen
import com.example.ui.screens.ProviderConnectionsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ThumbnailStudioScreen
import com.example.ui.screens.VideoStudioScreen
import com.example.ui.screens.VoiceStudioScreen
import com.example.ui.theme.CinemaAmber

private data class NavEntry(
    val dest: StudioDestination,
    val icon: ImageVector,
    val label: (AppLanguage) -> String
)

private val allDestinations = listOf(
    NavEntry(StudioDestination.DASHBOARD, Icons.Default.Dashboard, StudioStrings::navDashboard),
    NavEntry(StudioDestination.CONTROLLER, Icons.Default.Hub, StudioStrings::navController),
    NavEntry(StudioDestination.AGENTS, Icons.Default.SmartToy, StudioStrings::navAgents),
    NavEntry(StudioDestination.CHAT, Icons.Default.Chat, StudioStrings::navChat),
    NavEntry(StudioDestination.VIDEO_STUDIO, Icons.Default.Movie, StudioStrings::navVideo),
    NavEntry(StudioDestination.ANIMATION_STUDIO, Icons.Default.Animation, StudioStrings::navAnimation),
    NavEntry(StudioDestination.VOICE_STUDIO, Icons.Default.GraphicEq, StudioStrings::navVoice),
    NavEntry(StudioDestination.IMAGE_STUDIO, Icons.Default.Brush, StudioStrings::navImage),
    NavEntry(StudioDestination.EDITING_STUDIO, Icons.Default.ContentCut, StudioStrings::navEditing),
    NavEntry(StudioDestination.THUMBNAIL_STUDIO, Icons.Default.Image, StudioStrings::navThumbnail),
    NavEntry(StudioDestination.LIBRARY, Icons.Default.FolderCopy, StudioStrings::navLibrary),
    NavEntry(StudioDestination.PROVIDERS, Icons.Default.Sync, StudioStrings::navProviders),
    NavEntry(StudioDestination.SETTINGS, Icons.Default.Settings, StudioStrings::navSettings)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainStudioShell(
    viewModel: StudioViewModel
) {
    val context = LocalContext.current
    val mediaStorage = remember(context) { MediaFileStorage(context) }

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val projectsState by viewModel.projectsState.collectAsStateWithLifecycle()
    val scenesState by viewModel.activeScenesState.collectAsStateWithLifecycle()
    val charactersState by viewModel.charactersState.collectAsStateWithLifecycle()
    val assetsState by viewModel.assetsState.collectAsStateWithLifecycle()
    val tasksState by viewModel.agentTasksState.collectAsStateWithLifecycle()
    val chatState by viewModel.chatMessagesState.collectAsStateWithLifecycle()
    val activeProject by viewModel.activeProject.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val busyLabel by viewModel.busyLabel.collectAsStateWithLifecycle()
    val feedback by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingChatReply.collectAsStateWithLifecycle()
    val providerStates by viewModel.providerStates.collectAsStateWithLifecycle()
    val elevenVoices by viewModel.elevenLabsVoices.collectAsStateWithLifecycle()
    val selectedElevenVoiceId by viewModel.selectedElevenVoiceId.collectAsStateWithLifecycle()

    var currentDestination by rememberSaveable { mutableStateOf(StudioDestination.DASHBOARD) }
    var showStudiosSheet by remember { mutableStateOf(false) }

    BackHandler(enabled = currentDestination != StudioDestination.DASHBOARD) {
        currentDestination = StudioDestination.DASHBOARD
    }

    val projects = (projectsState as? StreamUiState.Success)?.data.orEmpty()
    val scenes = (scenesState as? StreamUiState.Success)?.data.orEmpty()
    val characters = (charactersState as? StreamUiState.Success)?.data.orEmpty()
    val assets = (assetsState as? StreamUiState.Success)?.data.orEmpty()
    val tasks = (tasksState as? StreamUiState.Success)?.data.orEmpty()
    val chatMessages = (chatState as? StreamUiState.Success)?.data.orEmpty()

    val streamError = listOf(projectsState, scenesState, charactersState, assetsState, tasksState, chatState)
        .filterIsInstance<StreamUiState.Error>()
        .firstOrNull()?.message

    val lang = prefs.language
    val connectedCount = providerStates.values.count { it.status == JobStatus.COMPLETED }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val autoComputer = maxWidth >= 840.dp
        val isComputerMode = when (prefs.workspaceModeOverride) {
            WorkspaceMode.COMPUTER -> true
            WorkspaceMode.MOBILE -> false
            null -> autoComputer
        }

        if (showStudiosSheet) {
            ModalBottomSheet(onDismissRequest = { showStudiosSheet = false }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        StudioStrings.label(lang, "All Studios & Workspaces", "সব স্টুডিও ও ওয়ার্কস্পেস"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    allDestinations.forEach { entry ->
                        NavigationDrawerItem(
                            icon = { Icon(entry.icon, contentDescription = null) },
                            label = { Text(entry.label(lang)) },
                            selected = currentDestination == entry.dest,
                            onClick = {
                                currentDestination = entry.dest
                                showStudiosSheet = false
                            }
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
        }

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    title = {
                        Column {
                            Text(
                                text = "MASTER AI STUDIO",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = CinemaAmber,
                                maxLines = 1
                            )
                            Text(
                                text = allDestinations.first { it.dest == currentDestination }.label(lang),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = {
                                viewModel.setLanguage(
                                    if (lang == AppLanguage.BN) AppLanguage.EN else AppLanguage.BN
                                )
                            },
                            modifier = Modifier.testTag("language_toggle_button")
                        ) {
                            Text(if (lang == AppLanguage.BN) "EN" else "বাংলা")
                        }
                        IconButton(
                            onClick = {
                                viewModel.setWorkspaceMode(
                                    if (isComputerMode) WorkspaceMode.MOBILE else WorkspaceMode.COMPUTER
                                )
                            },
                            modifier = Modifier.testTag("workspace_mode_toggle")
                        ) {
                            Icon(
                                imageVector = if (isComputerMode) Icons.Default.PhoneAndroid else Icons.Default.Computer,
                                contentDescription = if (isComputerMode) "Switch to Mobile Mode" else "Switch to Computer Mode"
                            )
                        }
                    }
                )
            },
            bottomBar = {
                if (!isComputerMode) {
                    NavigationBar {
                        val mobilePrimary = listOf(
                            StudioDestination.DASHBOARD,
                            StudioDestination.CONTROLLER,
                            StudioDestination.CHAT,
                            StudioDestination.LIBRARY
                        )
                        mobilePrimary.forEach { dest ->
                            val entry = allDestinations.first { it.dest == dest }
                            NavigationBarItem(
                                selected = currentDestination == dest,
                                onClick = { currentDestination = dest },
                                icon = { Icon(entry.icon, contentDescription = entry.label(lang)) },
                                label = {
                                    Text(
                                        entry.label(lang),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                        NavigationBarItem(
                            selected = currentDestination !in mobilePrimary,
                            onClick = { showStudiosSheet = true },
                            icon = { Icon(Icons.Default.Apps, contentDescription = "More studios") },
                            label = {
                                Text(
                                    StudioStrings.label(lang, "Studios", "স্টুডিও"),
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isComputerMode) {
                    NavigationRail(
                        modifier = Modifier
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    ) {
                        allDestinations.forEach { entry ->
                            NavigationRailItem(
                                selected = currentDestination == entry.dest,
                                onClick = { currentDestination = entry.dest },
                                icon = { Icon(entry.icon, contentDescription = entry.label(lang)) },
                                label = {
                                    Text(
                                        entry.label(lang),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    StudioBannerStack(
                        isBusy = isBusy,
                        busyLabel = busyLabel,
                        feedbackMessage = feedback,
                        errorBanner = errorBanner ?: streamError,
                        onDismiss = { viewModel.dismissFeedback() }
                    )

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (currentDestination) {
                            StudioDestination.DASHBOARD -> DashboardScreen(
                                lang = lang,
                                isComputerMode = isComputerMode,
                                activeProject = activeProject,
                                scenes = scenes,
                                projectCount = projects.size,
                                assetCount = assets.size,
                                connectedProviderCount = connectedCount,
                                isBusy = isBusy,
                                onLaunchProduction = { prompt, style ->
                                    viewModel.launchMasterProduction(prompt, style)
                                },
                                onRunStep = { idx -> viewModel.runPipelineStep(idx) },
                                onSetStepStatus = { idx, st -> viewModel.setPipelineStepStatus(idx, st) },
                                onEditProjectScript = { pid, story, script ->
                                    viewModel.updateProjectTextFields(
                                        pid,
                                        mapOf("storySummary" to story, "scriptText" to script)
                                    )
                                },
                                onNavigate = { currentDestination = it }
                            )
                            StudioDestination.CONTROLLER -> MasterControllerScreen(
                                lang = lang,
                                isComputerMode = isComputerMode,
                                tasks = tasks,
                                isBusy = isBusy,
                                onApproveOrRetryTask = { t, approve -> viewModel.approveOrRetryTask(t, approve) },
                                onNavigate = { currentDestination = it }
                            )
                            StudioDestination.AGENTS -> AiAgentsDirectoryScreen(
                                lang = lang,
                                tasks = tasks,
                                isBusy = isBusy,
                                hasActiveProject = activeProject != null,
                                onRunStep = { idx -> viewModel.runPipelineStep(idx) },
                                onNavigate = { currentDestination = it }
                            )
                            StudioDestination.CHAT -> AiChatScreen(
                                lang = lang,
                                messages = chatMessages,
                                streamingReply = streamingReply,
                                isBusy = isBusy,
                                autoSpeak = prefs.autoSpeakChat,
                                voiceEngine = viewModel.voiceEngine,
                                onToggleAutoSpeak = { viewModel.setAutoSpeakChat(it) },
                                onSendMessage = { viewModel.sendChatMessage(it) },
                                onClearHistory = { viewModel.clearChatHistory() }
                            )
                            StudioDestination.VIDEO_STUDIO -> VideoStudioScreen(
                                lang = lang,
                                activeProject = activeProject,
                                scenes = scenes,
                                videoAssets = assets.filter { it.assetType == AssetType.VIDEO.name },
                                videoProviderState = providerStates[ProviderType.EXTERNAL_VIDEO],
                                isBusy = isBusy,
                                onSubmitSceneToProvider = { viewModel.submitSceneToVideoProvider(it) },
                                onImportVideo = { uri, scene ->
                                    viewModel.importUserMedia(uri, AssetType.VIDEO, "video_clip", scene)
                                },
                                onGeneratePrompts = { viewModel.runPipelineStep(6) },
                                onOpenProviders = { currentDestination = StudioDestination.PROVIDERS }
                            )
                            StudioDestination.ANIMATION_STUDIO -> AnimationStudioScreen(
                                lang = lang,
                                activeProject = activeProject,
                                scenes = scenes,
                                isBusy = isBusy,
                                onUpdateStyleAndPlan = { pid, style, plan ->
                                    viewModel.updateProjectTextFields(
                                        pid,
                                        mapOf("visualStyle" to style, "animationPlan" to plan)
                                    )
                                },
                                onGenerateAnimationPlan = { viewModel.runPipelineStep(6) },
                                onUpdateSceneAnimation = { viewModel.updateScene(it) }
                            )
                            StudioDestination.VOICE_STUDIO -> VoiceStudioScreen(
                                lang = lang,
                                scenes = scenes,
                                audioAssets = assets.filter { it.assetType == AssetType.AUDIO.name },
                                elevenProviderState = providerStates[ProviderType.ELEVENLABS],
                                elevenVoices = elevenVoices,
                                selectedElevenVoiceId = selectedElevenVoiceId,
                                voiceEngine = viewModel.voiceEngine,
                                isBusy = isBusy,
                                onSelectElevenVoice = { viewModel.selectElevenLabsVoice(it) },
                                onGenerateSceneVoice = { scene, useEleven ->
                                    viewModel.generateSceneVoiceover(scene, useEleven)
                                },
                                onOpenProviders = { currentDestination = StudioDestination.PROVIDERS }
                            )
                            StudioDestination.IMAGE_STUDIO -> ImageStudioScreen(
                                lang = lang,
                                imageAssets = assets,
                                isBusy = isBusy,
                                onGenerateImage = { title, prompt, ratio ->
                                    viewModel.generateImageInStudio(title, prompt, ratio, isThumbnail = false)
                                },
                                onEditPickedImage = { uri, instr, ratio ->
                                    viewModel.editPickedImage(uri, instr, ratio)
                                }
                            )
                            StudioDestination.EDITING_STUDIO -> EditingStudioScreen(
                                lang = lang,
                                activeProject = activeProject,
                                scenes = scenes,
                                isBusy = isBusy,
                                onUpdateScene = { viewModel.updateScene(it) },
                                onMoveScene = { list, idx, dir -> viewModel.moveSceneOrder(list, idx, dir) },
                                onPrepareEditingPlan = { viewModel.runPipelineStep(10) },
                                onExportHandoff = { format ->
                                    viewModel.exportProjectHandoff(format) { file ->
                                        val shareIntent = mediaStorage.createShareIntent(file)
                                        context.startActivity(
                                            android.content.Intent.createChooser(shareIntent, "Export $format")
                                        )
                                    }
                                }
                            )
                            StudioDestination.THUMBNAIL_STUDIO -> ThumbnailStudioScreen(
                                lang = lang,
                                activeProject = activeProject,
                                thumbnailAssets = assets,
                                isBusy = isBusy,
                                onGenerateThumbnail = { title, prompt, ratio ->
                                    viewModel.generateImageInStudio(title, prompt, ratio, isThumbnail = true)
                                }
                            )
                            StudioDestination.LIBRARY -> ProjectLibraryScreen(
                                lang = lang,
                                projects = projects,
                                activeProjectId = activeProject?.id.orEmpty(),
                                characters = characters,
                                assets = assets,
                                voiceEngine = viewModel.voiceEngine,
                                isBusy = isBusy,
                                onSelectProject = {
                                    viewModel.selectProject(it)
                                    currentDestination = StudioDestination.DASHBOARD
                                },
                                onCreateProject = { t, p, l, s -> viewModel.createBlankProject(t, p, l, s) },
                                onRenameProject = { p, n -> viewModel.renameProject(p, n) },
                                onDuplicateProject = { viewModel.duplicateProject(it) },
                                onDeleteProject = { viewModel.deleteProject(it) },
                                onSaveCharacter = { n, r, per, app, v ->
                                    viewModel.saveCustomCharacter(n, r, per, app, v)
                                },
                                onGenerateCharacterImage = { viewModel.generateCharacterReference(it) },
                                onDeleteCharacter = { viewModel.deleteCharacter(it) },
                                onDeleteAsset = { viewModel.deleteAsset(it) }
                            )
                            StudioDestination.PROVIDERS -> ProviderConnectionsScreen(
                                lang = lang,
                                providerStates = providerStates,
                                onSaveCredentials = { type, ep, key, en ->
                                    viewModel.updateProviderCredentials(type, ep, key, en)
                                },
                                onClearKey = { viewModel.clearProviderKey(it) },
                                onToggleEnabled = { type, en -> viewModel.toggleProviderEnabled(type, en) },
                                onTestConnection = { viewModel.testProviderConnection(it) }
                            )
                            StudioDestination.SETTINGS -> SettingsScreen(
                                lang = lang,
                                prefs = prefs,
                                effectiveComputerMode = isComputerMode,
                                onSetLanguage = { viewModel.setLanguage(it) },
                                onSetWorkspaceMode = { viewModel.setWorkspaceMode(it) },
                                onSetDarkTheme = { viewModel.setDarkTheme(it) },
                                onSetRequireApproval = { viewModel.setRequireApproval(it) }
                            )
                        }
                    }
                }
            }
        }
    }
}
