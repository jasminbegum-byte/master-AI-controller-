package com.example.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.AppLanguage
import com.example.core.StudioStrings
import com.example.domain.AssetType
import com.example.domain.JobStatus
import com.example.domain.ProviderConnectionState
import com.example.domain.StudioAsset
import com.example.domain.StudioProject
import com.example.domain.StudioScene
import com.example.ui.components.EmptyStageCard
import com.example.ui.components.LocalImagePreview
import com.example.ui.components.StatusPill
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.NeuralCyan
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoStudioScreen(
    lang: AppLanguage,
    activeProject: StudioProject?,
    scenes: List<StudioScene>,
    videoAssets: List<StudioAsset>,
    videoProviderState: ProviderConnectionState?,
    isBusy: Boolean,
    onSubmitSceneToProvider: (StudioScene) -> Unit,
    onImportVideo: (Uri, StudioScene?) -> Unit,
    onGeneratePrompts: () -> Unit,
    onOpenProviders: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var targetSceneForImport by remember { mutableStateOf<StudioScene?>(null) }
    var previewVideoPath by remember { mutableStateOf<String?>(null) }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onImportVideo(uri, targetSceneForImport)
        }
        targetSceneForImport = null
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
                        Icon(Icons.Default.Movie, contentDescription = null, tint = CinemaAmber)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            StudioStrings.label(lang, "Video Studio & Google Flow Prep", "ভিডিও স্টুডিও ও গুগল ফ্লো"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(videoProviderState?.status ?: JobStatus.WAITING_CONNECTION, lang)
                    }
                    Text(
                        text = videoProviderState?.usageSummary?.ifBlank {
                            StudioStrings.label(
                                lang,
                                "Connect an external video API in Provider Connections, or copy Google Flow prompts & import rendered MP4 clips.",
                                "প্রোভাইডার কানেকশনসে এক্সটার্নাল ভিডিও এপিআই যুক্ত করুন অথবা গুগল ফ্লো প্রম্পট কপি করে MP4 ক্লিপ ইম্পোর্ট করুন।"
                            )
                        }.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onOpenProviders) {
                            Text(StudioStrings.label(lang, "Configure Video API", "ভিডিও এপিআই সেটআপ"))
                        }
                        if (activeProject != null) {
                            OutlinedButton(onClick = onGeneratePrompts, enabled = !isBusy) {
                                Text(StudioStrings.label(lang, "Refresh Flow Prompts", "ফ্লো প্রম্পট আপডেট"))
                            }
                        }
                        OutlinedButton(onClick = {
                            targetSceneForImport = null
                            videoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        }) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(StudioStrings.label(lang, "Import Video Clip", "ভিডিও ইম্পোর্ট"))
                        }
                    }
                }
            }
        }

        if (!previewVideoPath.isNullOrBlank() && File(previewVideoPath!!).exists()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, CinemaAmber.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            StudioStrings.label(lang, "Video Preview", "ভিডিও প্রিভিউ"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    val mc = MediaController(ctx)
                                    mc.setAnchorView(this)
                                    setMediaController(mc)
                                    setVideoPath(previewVideoPath)
                                    start()
                                }
                            },
                            update = { vv ->
                                vv.setVideoPath(previewVideoPath)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                }
            }
        }

        if (scenes.isEmpty()) {
            item {
                EmptyStageCard(
                    title = StudioStrings.label(lang, "No Video Scenes Yet", "এখনো কোনো ভিডিও দৃশ্য নেই"),
                    subtitle = StudioStrings.label(
                        lang,
                        "Generate a project script first to prepare scene-by-scene video and Google Flow prompts.",
                        "প্রথমে একটি প্রজেক্ট স্ক্রিপ্ট তৈরি করুন।"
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
                            StatusPill(JobStatus.safeValueOf(scene.videoStatus), lang)
                        }
                        if (scene.videoPrompt.isNotBlank()) {
                            Text("Video Prompt:", style = MaterialTheme.typography.labelSmall, color = CinemaAmber)
                            Text(scene.videoPrompt, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (scene.flowPrompt.isNotBlank()) {
                            Text("Google Flow Prompt:", style = MaterialTheme.typography.labelSmall, color = NeuralCyan)
                            Text(scene.flowPrompt, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (!scene.localImagePath.isNullOrBlank()) {
                            LocalImagePreview(
                                filePath = scene.localImagePath,
                                contentDescription = "Scene image",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(onClick = {
                                val text = scene.flowPrompt.ifBlank { scene.videoPrompt.ifBlank { scene.visualDescription } }
                                clipboard.setText(AnnotatedString(text))
                            }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(StudioStrings.label(lang, "Copy Flow Prompt", "প্রম্পট কপি"))
                            }
                            Button(
                                onClick = { onSubmitSceneToProvider(scene) },
                                enabled = !isBusy
                            ) {
                                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(StudioStrings.label(lang, "Submit Job", "জব পাঠান"))
                            }
                            OutlinedButton(onClick = {
                                targetSceneForImport = scene
                                videoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                )
                            }) {
                                Text(StudioStrings.label(lang, "Attach Clip", "ক্লিপ যুক্ত করুন"))
                            }
                            if (!scene.localVideoPath.isNullOrBlank()) {
                                OutlinedButton(onClick = { previewVideoPath = scene.localVideoPath }) {
                                    Text(StudioStrings.label(lang, "Preview", "প্রিভিউ"))
                                }
                            }
                        }
                    }
                }
            }
        }

        if (videoAssets.isNotEmpty()) {
            item {
                Text(
                    StudioStrings.label(lang, "Imported Video Clips (${videoAssets.size})", "ইম্পোর্টেড ভিডিও (${videoAssets.size})"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(videoAssets, key = { it.id }) { asset ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(asset.title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        OutlinedButton(onClick = { previewVideoPath = asset.localFilePath }) {
                            Text(StudioStrings.label(lang, "Play", "প্লে"))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnimationStudioScreen(
    lang: AppLanguage,
    activeProject: StudioProject?,
    scenes: List<StudioScene>,
    isBusy: Boolean,
    onUpdateStyleAndPlan: (String, String, String) -> Unit,
    onGenerateAnimationPlan: () -> Unit,
    onUpdateSceneAnimation: (StudioScene) -> Unit
) {
    val styles = listOf("2D", "3D", "Cartoon", "Realistic", "Cinematic")
    var selectedStyle by remember(activeProject?.id) {
        mutableStateOf(activeProject?.visualStyle ?: "Cinematic")
    }
    var editablePlan by remember(activeProject?.id, activeProject?.animationPlan) {
        mutableStateOf(activeProject?.animationPlan.orEmpty())
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (activeProject == null) {
            item {
                EmptyStageCard(
                    title = StudioStrings.label(lang, "Select or Create a Project", "প্রজেক্ট নির্বাচন করুন"),
                    subtitle = StudioStrings.label(
                        lang,
                        "Animation Studio builds 2D, 3D, Cartoon, Realistic, and Cinematic motion plans.",
                        "অ্যানিমেশন স্টুডিও ২ডি, ৩ডি, কার্টুন ও সিনেমাটিক মোশন প্ল্যান তৈরি করে।"
                    )
                )
            }
        } else {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Animation, contentDescription = null, tint = NeuralCyan)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                StudioStrings.label(lang, "Animation Direction & Style", "অ্যানিমেশন স্টাইল ও পরিকল্পনা"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            styles.forEach { st ->
                                FilterChip(
                                    selected = selectedStyle == st,
                                    onClick = { selectedStyle = st },
                                    label = { Text(st) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = editablePlan,
                            onValueChange = { editablePlan = it },
                            label = { Text(StudioStrings.label(lang, "Animation Plan", "অ্যানিমেশন প্ল্যান")) },
                            minLines = 3,
                            maxLines = 8,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    onUpdateStyleAndPlan(activeProject.id, selectedStyle, editablePlan)
                                }
                            ) {
                                Text(StudioStrings.label(lang, "Save Plan", "প্ল্যান সংরক্ষণ"))
                            }
                            OutlinedButton(
                                onClick = onGenerateAnimationPlan,
                                enabled = !isBusy
                            ) {
                                Text(StudioStrings.label(lang, "AI Generate Plan", "এআই প্ল্যান তৈরি"))
                            }
                        }
                    }
                }
            }
            items(scenes, key = { it.id }) { scene ->
                var notes by remember(scene.id, scene.animationNotes) { mutableStateOf(scene.animationNotes) }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Scene ${scene.sceneNumber}: ${scene.title}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text(StudioStrings.label(lang, "Motion, Camera & I2V Notes", "মোশন ও ক্যামেরা নোটস")) },
                            minLines = 2,
                            maxLines = 5,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(onClick = { onUpdateSceneAnimation(scene.copy(animationNotes = notes)) }) {
                            Text(StudioStrings.label(lang, "Update Scene Motion", "দৃশ্য মোশন সেভ"))
                        }
                    }
                }
            }
        }
    }
}
