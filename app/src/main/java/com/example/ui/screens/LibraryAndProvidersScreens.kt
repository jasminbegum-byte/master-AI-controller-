package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppLanguage
import com.example.core.StudioPreferences
import com.example.core.StudioStrings
import com.example.core.WorkspaceMode
import com.example.data.ai.AndroidVoiceEngine
import com.example.domain.AssetType
import com.example.domain.JobStatus
import com.example.domain.ProviderConnectionState
import com.example.domain.ProviderType
import com.example.domain.StudioAsset
import com.example.domain.StudioCharacter
import com.example.domain.StudioProject
import com.example.ui.components.AudioPlayerChip
import com.example.ui.components.EmptyStageCard
import com.example.ui.components.LocalImagePreview
import com.example.ui.components.StatusPill
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NeuralCyan

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectLibraryScreen(
    lang: AppLanguage,
    projects: List<StudioProject>,
    activeProjectId: String,
    characters: List<StudioCharacter>,
    assets: List<StudioAsset>,
    voiceEngine: AndroidVoiceEngine,
    isBusy: Boolean,
    onSelectProject: (String) -> Unit,
    onCreateProject: (String, String, String, String) -> Unit,
    onRenameProject: (StudioProject, String) -> Unit,
    onDuplicateProject: (StudioProject) -> Unit,
    onDeleteProject: (String) -> Unit,
    onSaveCharacter: (String, String, String, String, String) -> Unit,
    onGenerateCharacterImage: (StudioCharacter) -> Unit,
    onDeleteCharacter: (StudioCharacter) -> Unit,
    onDeleteAsset: (StudioAsset) -> Unit
) {
    val playingPath by voiceEngine.playingPath.collectAsStateWithLifecycle()
    var selectedTab by remember { mutableIntStateOf(0) }
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var projectToRename by remember { mutableStateOf<StudioProject?>(null) }
    var projectToDelete by remember { mutableStateOf<StudioProject?>(null) }
    var showNewCharacterDialog by remember { mutableStateOf(false) }

    val tabs = listOf(
        StudioStrings.label(lang, "Projects", "প্রজেক্ট"),
        StudioStrings.label(lang, "Characters", "চরিত্র"),
        StudioStrings.label(lang, "Images", "ছবি"),
        StudioStrings.label(lang, "Audio", "অডিও"),
        StudioStrings.label(lang, "Videos & Exports", "ভিডিও ও এক্সপোর্ট")
    )

    if (showNewProjectDialog) {
        var title by remember { mutableStateOf("") }
        var prompt by remember { mutableStateOf("") }
        var style by remember { mutableStateOf("Cinematic") }
        AlertDialog(
            onDismissRequest = { showNewProjectDialog = false },
            title = { Text(StudioStrings.label(lang, "New Production Project", "নতুন প্রজেক্ট")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(StudioStrings.label(lang, "Project Title", "প্রজেক্টের নাম")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        label = { Text(StudioStrings.label(lang, "Concept / Brief", "মূল ধারণা")) },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreateProject(title, prompt, lang.code, style)
                    showNewProjectDialog = false
                }) { Text(StudioStrings.label(lang, "Create", "তৈরি করুন")) }
            },
            dismissButton = {
                TextButton(onClick = { showNewProjectDialog = false }) {
                    Text(StudioStrings.label(lang, "Cancel", "বাতিল"))
                }
            }
        )
    }

    projectToRename?.let { proj ->
        var newName by remember(proj.id) { mutableStateOf(proj.title) }
        AlertDialog(
            onDismissRequest = { projectToRename = null },
            title = { Text(StudioStrings.label(lang, "Rename Project", "নাম পরিবর্তন")) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onRenameProject(proj, newName)
                    projectToRename = null
                }) { Text(StudioStrings.label(lang, "Save", "সংরক্ষণ")) }
            },
            dismissButton = {
                TextButton(onClick = { projectToRename = null }) {
                    Text(StudioStrings.label(lang, "Cancel", "বাতিল"))
                }
            }
        )
    }

    projectToDelete?.let { proj ->
        AlertDialog(
            onDismissRequest = { projectToDelete = null },
            title = { Text(StudioStrings.label(lang, "Delete Project?", "প্রজেক্ট মুছবেন?")) },
            text = {
                Text(
                    StudioStrings.label(
                        lang,
                        "Confirm deleting \"${proj.title}\" and all its scenes from Firestore.",
                        "\"${proj.title}\" এবং এর সব দৃশ্য স্থায়ীভাবে মুছে ফেলা হবে।"
                    )
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonError),
                    onClick = {
                        onDeleteProject(proj.id)
                        projectToDelete = null
                    }
                ) { Text(StudioStrings.label(lang, "Delete", "মুছুন")) }
            },
            dismissButton = {
                TextButton(onClick = { projectToDelete = null }) {
                    Text(StudioStrings.label(lang, "Cancel", "বাতিল"))
                }
            }
        )
    }

    if (showNewCharacterDialog) {
        var name by remember { mutableStateOf("") }
        var role by remember { mutableStateOf("Protagonist") }
        var personality by remember { mutableStateOf("") }
        var appearance by remember { mutableStateOf("") }
        var voice by remember { mutableStateOf("Warm emotional Bengali tone") }
        AlertDialog(
            onDismissRequest = { showNewCharacterDialog = false },
            title = { Text(StudioStrings.label(lang, "New Character Profile", "নতুন চরিত্র")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Role") }, singleLine = true)
                    OutlinedTextField(value = personality, onValueChange = { personality = it }, label = { Text("Personality") }, maxLines = 2)
                    OutlinedTextField(value = appearance, onValueChange = { appearance = it }, label = { Text("Visual Prompt") }, maxLines = 3)
                    OutlinedTextField(value = voice, onValueChange = { voice = it }, label = { Text("Voice Style") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveCharacter(name, role, personality, appearance, voice)
                    showNewCharacterDialog = false
                }) { Text(StudioStrings.label(lang, "Save", "সংরক্ষণ")) }
            },
            dismissButton = {
                TextButton(onClick = { showNewCharacterDialog = false }) {
                    Text(StudioStrings.label(lang, "Cancel", "বাতিল"))
                }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 12.dp) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    item {
                        Button(
                            onClick = { showNewProjectDialog = true },
                            modifier = Modifier.testTag("new_project_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(StudioStrings.label(lang, "New Project", "নতুন প্রজেক্ট"))
                        }
                    }
                    if (projects.isEmpty()) {
                        item {
                            EmptyStageCard(
                                title = StudioStrings.label(lang, "No Saved Projects", "কোনো প্রজেক্ট নেই"),
                                subtitle = StudioStrings.label(
                                    lang,
                                    "Create a blank project or launch one from the Dashboard.",
                                    "নতুন প্রজেক্ট তৈরি করুন অথবা ড্যাশবোর্ড থেকে শুরু করুন।"
                                )
                            )
                        }
                    } else {
                        items(projects, key = { it.id }) { proj ->
                            val isActive = proj.id == activeProjectId
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = if (isActive) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                ),
                                border = BorderStroke(
                                    1.dp,
                                    if (isActive) CinemaAmber else MaterialTheme.colorScheme.outline
                                )
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(proj.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                            Text("${proj.visualStyle} • ${proj.language}", style = MaterialTheme.typography.labelSmall, color = NeuralCyan)
                                        }
                                        StatusPill(JobStatus.safeValueOf(proj.status), lang)
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (!isActive) {
                                            Button(onClick = { onSelectProject(proj.id) }) {
                                                Text(StudioStrings.label(lang, "Open", "খুলুন"))
                                            }
                                        }
                                        IconButton(onClick = { projectToRename = proj }) {
                                            Icon(Icons.Default.DriveFileRenameOutline, contentDescription = "Rename project")
                                        }
                                        IconButton(onClick = { onDuplicateProject(proj) }) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate project")
                                        }
                                        IconButton(onClick = { projectToDelete = proj }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete project", tint = CrimsonError)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        Button(onClick = { showNewCharacterDialog = true }) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(StudioStrings.label(lang, "Add Character", "নতুন চরিত্র"))
                        }
                    }
                    items(characters, key = { it.id }) { ch ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${ch.name} (${ch.role})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                        Text(ch.voiceStyle, style = MaterialTheme.typography.labelSmall, color = NeuralCyan)
                                    }
                                    IconButton(onClick = { onDeleteCharacter(ch) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete character", tint = CrimsonError)
                                    }
                                }
                                if (ch.personality.isNotBlank()) Text(ch.personality, style = MaterialTheme.typography.bodyMedium)
                                if (!ch.localImagePath.isNullOrBlank()) {
                                    LocalImagePreview(
                                        filePath = ch.localImagePath,
                                        contentDescription = ch.name,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(170.dp)
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onGenerateCharacterImage(ch) },
                                    enabled = !isBusy
                                ) {
                                    Text(StudioStrings.label(lang, "Generate Reference Image", "রেফারেন্স ছবি তৈরি"))
                                }
                            }
                        }
                    }
                }
                2 -> {
                    val imgs = assets.filter { it.assetType == AssetType.IMAGE.name || it.assetType == AssetType.THUMBNAIL.name }
                    items(imgs, key = { it.id }) { asset ->
                        AssetCardRow(asset, onDeleteAsset) {
                            LocalImagePreview(
                                filePath = asset.localFilePath,
                                contentDescription = asset.title,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                            )
                        }
                    }
                }
                3 -> {
                    val audios = assets.filter { it.assetType == AssetType.AUDIO.name }
                    items(audios, key = { it.id }) { asset ->
                        AssetCardRow(asset, onDeleteAsset) {
                            AudioPlayerChip(
                                label = asset.title,
                                filePath = asset.localFilePath,
                                currentlyPlayingPath = playingPath,
                                onPlay = { voiceEngine.playAudioFile(it) },
                                onStop = { voiceEngine.stopAudioPlayback() }
                            )
                        }
                    }
                }
                4 -> {
                    val vidAndExp = assets.filter { it.assetType == AssetType.VIDEO.name || it.assetType == AssetType.EXPORT.name }
                    items(vidAndExp, key = { it.id }) { asset ->
                        AssetCardRow(asset, onDeleteAsset) {
                            Text(asset.localFilePath, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssetCardRow(
    asset: StudioAsset,
    onDelete: (StudioAsset) -> Unit,
    previewContent: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(asset.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("${asset.assetType} • ${asset.providerName}", style = MaterialTheme.typography.labelSmall, color = NeuralCyan)
                }
                IconButton(onClick = { onDelete(asset) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete asset", tint = CrimsonError)
                }
            }
            previewContent()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProviderConnectionsScreen(
    lang: AppLanguage,
    providerStates: Map<ProviderType, ProviderConnectionState>,
    onSaveCredentials: (ProviderType, String, String, Boolean) -> Unit,
    onClearKey: (ProviderType) -> Unit,
    onToggleEnabled: (ProviderType, Boolean) -> Unit,
    onTestConnection: (ProviderType) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                StudioStrings.label(lang, "AI Provider Connections", "এআই প্রোভাইডার সংযোগসমূহ"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                StudioStrings.label(
                    lang,
                    "Credentials are encrypted in Android Keystore. Connections are never faked.",
                    "এপিআই কী Android Keystore-এ এনক্রিপ্টেড থাকে। কোনো ভুয়া সংযোগ দেখানো হয় না।"
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        items(ProviderType.entries, key = { it.name }) { type ->
            val state = providerStates[type] ?: ProviderConnectionState(type)
            var endpointDraft by remember(type.name, state.endpointUrl) { mutableStateOf(state.endpointUrl) }
            var keyDraft by remember(type.name) { mutableStateOf("") }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (lang == AppLanguage.BN) type.titleBn else type.titleEn,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (state.lastCheckedAt.isNotBlank()) {
                                Text("Checked: ${state.lastCheckedAt}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        StatusPill(state.status, lang)
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = state.enabled,
                            onCheckedChange = { onToggleEnabled(type, it) }
                        )
                    }

                    if (state.usageSummary.isNotBlank()) {
                        Text(state.usageSummary, style = MaterialTheme.typography.bodyMedium, color = EmeraldSuccess)
                    }
                    if (state.lastError.isNotBlank()) {
                        Text(state.lastError, style = MaterialTheme.typography.bodyMedium, color = CrimsonError)
                    }

                    if (type.requiresApiKey) {
                        OutlinedTextField(
                            value = endpointDraft,
                            onValueChange = { endpointDraft = it },
                            label = { Text("Endpoint / Base URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = keyDraft,
                            onValueChange = { keyDraft = it },
                            label = {
                                Text(
                                    if (state.hasKey) "API Key Stored (enter new key to replace)"
                                    else "Enter API Key"
                                )
                            },
                            visualTransformation = PasswordVisualTransformation(),
                            leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (type.requiresApiKey && (keyDraft.isNotBlank() || endpointDraft != state.endpointUrl)) {
                                    onSaveCredentials(type, endpointDraft, keyDraft, state.enabled)
                                    keyDraft = ""
                                }
                                onTestConnection(type)
                            },
                            enabled = state.enabled,
                            modifier = Modifier.testTag("test_provider_${type.name}")
                        ) {
                            Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(StudioStrings.label(lang, "Test Connection", "সংযোগ পরীক্ষা"))
                        }
                        if (type.requiresApiKey && state.hasKey) {
                            OutlinedButton(onClick = { onClearKey(type) }) {
                                Text(StudioStrings.label(lang, "Clear Key", "কী মুছুন"))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    lang: AppLanguage,
    prefs: StudioPreferences,
    effectiveComputerMode: Boolean,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetWorkspaceMode: (WorkspaceMode?) -> Unit,
    onSetDarkTheme: (Boolean) -> Unit,
    onSetRequireApproval: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        StudioStrings.label(lang, "Workspace Mode", "ওয়ার্কস্পেস মোড"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        StudioStrings.label(
                            lang,
                            "Switch seamlessly between Mobile Mode and Computer Mode without losing project state.",
                            "প্রজেক্টের কোনো ডেটা না হারিয়ে মোবাইল মোড ও কম্পিউটার মোডের মধ্যে পরিবর্তন করুন।"
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = prefs.workspaceModeOverride == null,
                            onClick = { onSetWorkspaceMode(null) },
                            label = { Text(StudioStrings.label(lang, "Auto (${if (effectiveComputerMode) "Computer" else "Mobile"})", "অটো")) }
                        )
                        FilterChip(
                            selected = prefs.workspaceModeOverride == WorkspaceMode.MOBILE,
                            onClick = { onSetWorkspaceMode(WorkspaceMode.MOBILE) },
                            label = { Text(StudioStrings.label(lang, "Mobile Mode", "মোবাইল মোড")) }
                        )
                        FilterChip(
                            selected = prefs.workspaceModeOverride == WorkspaceMode.COMPUTER,
                            onClick = { onSetWorkspaceMode(WorkspaceMode.COMPUTER) },
                            label = { Text(StudioStrings.label(lang, "Computer Mode", "কম্পিউটার মোড")) }
                        )
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        StudioStrings.label(lang, "Language & Controls", "ভাষা ও নিরাপত্তা"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = lang == AppLanguage.BN,
                            onClick = { onSetLanguage(AppLanguage.BN) },
                            label = { Text("বাংলা (Bengali)") }
                        )
                        FilterChip(
                            selected = lang == AppLanguage.EN,
                            onClick = { onSetLanguage(AppLanguage.EN) },
                            label = { Text("English") }
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            StudioStrings.label(lang, "Dark Obsidian Studio Theme", "ডার্ক অবসিডিয়ান থিম"),
                            modifier = Modifier.weight(1f)
                        )
                        Switch(checked = prefs.darkTheme, onCheckedChange = onSetDarkTheme)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(StudioStrings.label(lang, "Require Approval Before External Calls", "এক্সটার্নাল এপিআই-এর আগে অনুমোদন নিন"))
                            Text(
                                StudioStrings.label(
                                    lang,
                                    "Prevents automated paid API calls without confirmation.",
                                    "অনুমতি ছাড়া কোনো পেইড এপিআই কল করবে না।"
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = prefs.requireApprovalBeforeExternal, onCheckedChange = onSetRequireApproval)
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = EmeraldSuccess)
                        Text(
                            StudioStrings.label(lang, "Private Local Studio", "প্রাইভেট লোকাল স্টুডিও"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        StudioStrings.label(
                            lang,
                            "Sign-in is disabled. Projects, scenes, characters, and assets are saved locally in private Room storage.",
                            "সাইন-ইন বন্ধ করা হয়েছে। আপনার প্রজেক্ট, দৃশ্য, চরিত্র এবং অ্যাসেট নিরাপদে ডিভাইসের লোকাল স্টোরেজে সংরক্ষিত থাকে।"
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
