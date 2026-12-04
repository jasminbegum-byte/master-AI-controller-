package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppLanguage
import com.example.core.StudioStrings
import com.example.data.ai.AndroidVoiceEngine
import com.example.domain.AssetType
import com.example.domain.ElevenLabsVoice
import com.example.domain.JobStatus
import com.example.domain.ProviderConnectionState
import com.example.domain.StudioAsset
import com.example.domain.StudioScene
import com.example.ui.components.AudioPlayerChip
import com.example.ui.components.EmptyStageCard
import com.example.ui.components.LocalImagePreview
import com.example.ui.components.StatusPill
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.NeuralCyan

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceStudioScreen(
    lang: AppLanguage,
    scenes: List<StudioScene>,
    audioAssets: List<StudioAsset>,
    elevenProviderState: ProviderConnectionState?,
    elevenVoices: List<ElevenLabsVoice>,
    selectedElevenVoiceId: String,
    voiceEngine: AndroidVoiceEngine,
    isBusy: Boolean,
    onSelectElevenVoice: (String) -> Unit,
    onGenerateSceneVoice: (StudioScene, Boolean) -> Unit,
    onOpenProviders: () -> Unit
) {
    val playingPath by voiceEngine.playingPath.collectAsStateWithLifecycle()
    val deviceVoices by voiceEngine.availableVoices.collectAsStateWithLifecycle()

    var preferElevenLabs by rememberSaveable { mutableStateOf(false) }
    var previewText by rememberSaveable {
        mutableStateOf("মায়ের পুরনো চিঠিটা আজও আমার টেবিলের কোণে রাখা আছে।")
    }
    var showElevenMenu by remember { mutableStateOf(false) }
    var showDeviceMenu by remember { mutableStateOf(false) }

    val elevenConnected = elevenProviderState?.status == JobStatus.COMPLETED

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
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = CinemaAmber)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            StudioStrings.label(lang, "AI Voice Studio (Bengali & English)", "এআই ভয়েস স্টুডিও (বাংলা ও ইংরেজি)"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(elevenProviderState?.status ?: JobStatus.WAITING_CONNECTION, lang)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                StudioStrings.label(
                                    lang,
                                    "Use ElevenLabs API (when connected)",
                                    "ইলেভেনল্যাবস এপিআই ব্যবহার করুন"
                                ),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                if (elevenConnected) {
                                    elevenProviderState?.usageSummary.orEmpty()
                                } else {
                                    StudioStrings.label(
                                        lang,
                                        "ElevenLabs not connected — Device Bengali/English Neural TTS works immediately.",
                                        "ইলেভেনল্যাবস সংযুক্ত নয় — বিল্ট-ইন বাংলা/ইংরেজি TTS সরাসরি ব্যবহারযোগ্য।"
                                    )
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = preferElevenLabs && elevenConnected,
                            onCheckedChange = { preferElevenLabs = it },
                            enabled = elevenConnected
                        )
                    }

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenProviders) {
                            Text(StudioStrings.label(lang, "ElevenLabs Setup", "ইলেভেনল্যাবস সেটআপ"))
                        }
                        if (elevenVoices.isNotEmpty()) {
                            OutlinedButton(onClick = { showElevenMenu = true }) {
                                Text(
                                    elevenVoices.firstOrNull { it.voiceId == selectedElevenVoiceId }?.name
                                        ?: "ElevenLabs Voices (${elevenVoices.size})"
                                )
                            }
                            DropdownMenu(expanded = showElevenMenu, onDismissRequest = { showElevenMenu = false }) {
                                elevenVoices.forEach { v ->
                                    DropdownMenuItem(
                                        text = { Text("${v.name} (${v.category})") },
                                        onClick = {
                                            onSelectElevenVoice(v.voiceId)
                                            showElevenMenu = false
                                        }
                                    )
                                }
                            }
                        }
                        OutlinedButton(onClick = { showDeviceMenu = true }) {
                            Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(StudioStrings.label(lang, "Device Voices (${deviceVoices.size})", "ডিভাইস ভয়েস (${deviceVoices.size})"))
                        }
                        DropdownMenu(expanded = showDeviceMenu, onDismissRequest = { showDeviceMenu = false }) {
                            deviceVoices.take(20).forEach { v ->
                                DropdownMenuItem(
                                    text = { Text("${v.localeTag} • ${v.name}") },
                                    onClick = {
                                        voiceEngine.selectVoiceByName(v.name)
                                        showDeviceMenu = false
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = previewText,
                        onValueChange = { previewText = it },
                        label = { Text(StudioStrings.label(lang, "Voice Preview Line", "ভয়েস প্রিভিউ টেক্সট")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { voiceEngine.speak(previewText, lang.code) }) {
                            Text(StudioStrings.label(lang, "Preview Voice", "ভয়েস শুনুন"))
                        }
                        OutlinedButton(onClick = { voiceEngine.stopSpeaking() }) {
                            Text(StudioStrings.label(lang, "Stop", "থামান"))
                        }
                    }
                }
            }
        }

        if (scenes.isEmpty()) {
            item {
                EmptyStageCard(
                    title = StudioStrings.label(lang, "No Scene Narrations Yet", "এখনো কোনো দৃশ্য বর্ণনা নেই"),
                    subtitle = StudioStrings.label(
                        lang,
                        "Create a script first to synthesize Bengali or English voiceovers scene by scene.",
                        "দৃশ্যভিত্তিক ভয়েসওভার তৈরি করতে আগে স্ক্রিপ্ট তৈরি করুন।"
                    )
                )
            }
        } else {
            items(scenes, key = { it.id }) { scene ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Scene ${scene.sceneNumber}: ${scene.title}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(JobStatus.safeValueOf(scene.voiceStatus), lang)
                        }
                        if (scene.narration.isNotBlank()) {
                            Text(scene.narration, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (scene.dialogue.isNotBlank()) {
                            Text(scene.dialogue, style = MaterialTheme.typography.bodyMedium, color = NeuralCyan)
                        }
                        AudioPlayerChip(
                            label = "Scene ${scene.sceneNumber} Audio",
                            filePath = scene.localAudioPath,
                            currentlyPlayingPath = playingPath,
                            onPlay = { voiceEngine.playAudioFile(it) },
                            onStop = { voiceEngine.stopAudioPlayback() }
                        )
                        Button(
                            onClick = { onGenerateSceneVoice(scene, preferElevenLabs && elevenConnected) },
                            enabled = !isBusy
                        ) {
                            Text(
                                if (preferElevenLabs && elevenConnected) {
                                    StudioStrings.label(lang, "Synthesize via ElevenLabs", "ইলেভেনল্যাবসে তৈরি করুন")
                                } else {
                                    StudioStrings.label(lang, "Synthesize Voiceover File", "ভয়েসওভার ফাইল তৈরি করুন")
                                }
                            )
                        }
                    }
                }
            }
        }

        if (audioAssets.isNotEmpty()) {
            item {
                Text(
                    StudioStrings.label(lang, "Saved Audio Files (${audioAssets.size})", "সংরক্ষিত অডিও (${audioAssets.size})"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(audioAssets, key = { it.id }) { asset ->
                AudioPlayerChip(
                    label = "${asset.title} (${asset.providerName})",
                    filePath = asset.localFilePath,
                    currentlyPlayingPath = playingPath,
                    onPlay = { voiceEngine.playAudioFile(it) },
                    onStop = { voiceEngine.stopAudioPlayback() }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImageStudioScreen(
    lang: AppLanguage,
    imageAssets: List<StudioAsset>,
    isBusy: Boolean,
    onGenerateImage: (String, String, String) -> Unit,
    onEditPickedImage: (Uri, String, String) -> Unit
) {
    var title by rememberSaveable { mutableStateOf("") }
    var prompt by rememberSaveable { mutableStateOf("") }
    var aspectRatio by rememberSaveable { mutableStateOf("16:9") }
    var pickedImageUri by remember { mutableStateOf<Uri?>(null) }

    val ratios = listOf("16:9", "1:1", "9:16", "4:3", "3:4")

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        pickedImageUri = uri
    }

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
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Brush, contentDescription = null, tint = CinemaAmber)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            StudioStrings.label(lang, "AI Image Studio (Nano Banana 2.1)", "এআই ইমেজ স্টুডিও"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text(StudioStrings.label(lang, "Asset Title", "ছবির নাম")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        label = {
                            Text(
                                if (pickedImageUri != null) {
                                    StudioStrings.label(lang, "Image Editing Instruction", "ছবি এডিটের নির্দেশনা")
                                } else {
                                    StudioStrings.label(lang, "Visual Generation Prompt", "ইমেজ জেনারেশন প্রম্পট")
                                }
                            )
                        },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ratios.forEach { r ->
                            FilterChip(
                                selected = aspectRatio == r,
                                onClick = { aspectRatio = r },
                                label = { Text(r) }
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val uri = pickedImageUri
                                if (uri != null) {
                                    onEditPickedImage(uri, prompt, aspectRatio)
                                } else {
                                    onGenerateImage(title.ifBlank { "Studio Art" }, prompt, aspectRatio)
                                }
                            },
                            enabled = !isBusy && prompt.isNotBlank()
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (pickedImageUri != null) {
                                    StudioStrings.label(lang, "Edit Selected Photo", "সিলেক্ট করা ছবি এডিট করুন")
                                } else {
                                    StudioStrings.label(lang, "Generate Image", "ছবি তৈরি করুন")
                                }
                            )
                        }
                        OutlinedButton(onClick = {
                            imagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (pickedImageUri != null) {
                                    StudioStrings.label(lang, "Change Photo", "ছবি পরিবর্তন")
                                } else {
                                    StudioStrings.label(lang, "Pick Photo to Edit", "এডিটের জন্য ছবি বাছুন")
                                }
                            )
                        }
                        if (pickedImageUri != null) {
                            OutlinedButton(onClick = { pickedImageUri = null }) {
                                Text(StudioStrings.label(lang, "Clear Photo", "বাতিল"))
                            }
                        }
                    }
                }
            }
        }

        val visualAssets = imageAssets.filter {
            it.assetType == AssetType.IMAGE.name || it.assetType == AssetType.THUMBNAIL.name
        }
        if (visualAssets.isEmpty()) {
            item {
                EmptyStageCard(
                    title = StudioStrings.label(lang, "Image Library Empty", "ইমেজ লাইব্রেরি খালি"),
                    subtitle = StudioStrings.label(
                        lang,
                        "Generate backgrounds, scene frames, or character art with Gemini Nano Banana 2.1.",
                        "ব্যাকগ্রাউন্ড, দৃশ্য বা চরিত্রের ছবি তৈরি করুন।"
                    )
                )
            }
        } else {
            items(visualAssets, key = { it.id }) { asset ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(asset.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "${asset.aspectRatio} • ${asset.providerName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeuralCyan
                        )
                        LocalImagePreview(
                            filePath = asset.localFilePath,
                            contentDescription = asset.title,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp)
                        )
                    }
                }
            }
        }
    }
}
