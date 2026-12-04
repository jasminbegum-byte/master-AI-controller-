package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.AppLanguage
import com.example.core.StudioStrings
import com.example.domain.AssetType
import com.example.domain.StudioAsset
import com.example.domain.StudioProject
import com.example.domain.StudioScene
import com.example.ui.components.EmptyStageCard
import com.example.ui.components.LocalImagePreview
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NeuralCyan

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditingStudioScreen(
    lang: AppLanguage,
    activeProject: StudioProject?,
    scenes: List<StudioScene>,
    isBusy: Boolean,
    onUpdateScene: (StudioScene) -> Unit,
    onMoveScene: (List<StudioScene>, Int, Int) -> Unit,
    onPrepareEditingPlan: () -> Unit,
    onExportHandoff: (String) -> Unit
) {
    val handoffTargets = listOf("CapCut", "DaVinci Resolve", "Adobe Premiere Pro", "Shotcut", "Full JSON")
    var selectedTarget by remember(activeProject?.id) {
        mutableStateOf(activeProject?.editingHandoffFormat?.ifBlank { "CapCut" } ?: "CapCut")
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (activeProject == null) {
            item {
                EmptyStageCard(
                    title = StudioStrings.label(lang, "No Timeline Project Loaded", "এডিটিং টাইমলাইন খালি"),
                    subtitle = StudioStrings.label(
                        lang,
                        "Select a project to arrange scenes, edit captions/transitions, and export NLE handoffs.",
                        "দৃশ্য সাজানো, ক্যাপশন/ট্রানজিশন ও CapCut/DaVinci/Premiere এক্সপোর্টের জন্য প্রজেক্ট বাছুন।"
                    )
                )
            }
        } else {
            item {
                val totalSeconds = scenes.sumOf { it.durationSeconds }
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.ContentCut, contentDescription = null, tint = CinemaAmber)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                StudioStrings.label(lang, "Timeline & NLE Handoff", "টাইমলাইন ও এক্সপোর্ট হ্যান্ডঅফ"),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text("${totalSeconds}s", style = MaterialTheme.typography.labelLarge, color = NeuralCyan)
                        }
                        if (scenes.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(scenes, key = { it.id }) { sc ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, CinemaAmber.copy(alpha = 0.45f)),
                                        modifier = Modifier.width((sc.durationSeconds.toInt() * 18).coerceIn(96, 220).dp)
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text("S${sc.sceneNumber} (${sc.durationSeconds}s)", style = MaterialTheme.typography.labelSmall, color = CinemaAmber)
                                            Text(sc.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                            Text(
                                                text = buildString {
                                                    append(if (!sc.localAudioPath.isNullOrBlank()) "Audio OK " else "No Audio ")
                                                    append("• ")
                                                    append(if (!sc.localVideoPath.isNullOrBlank() || !sc.localImagePath.isNullOrBlank()) "Visual OK" else "Prompt Only")
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = EmeraldSuccess
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (activeProject.editingNotes.isNotBlank()) {
                            Text(activeProject.editingNotes, style = MaterialTheme.typography.bodyMedium)
                        }
                        Text(
                            StudioStrings.label(lang, "Export Handoff Format:", "এক্সপোর্ট ফরম্যাট:"),
                            style = MaterialTheme.typography.labelLarge
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            handoffTargets.forEach { target ->
                                FilterChip(
                                    selected = selectedTarget == target,
                                    onClick = { selectedTarget = target },
                                    label = { Text(target) }
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onExportHandoff(selectedTarget) },
                                enabled = !isBusy
                            ) {
                                Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(StudioStrings.label(lang, "Export & Share $selectedTarget", "$selectedTarget এক্সপোর্ট"))
                            }
                            OutlinedButton(
                                onClick = onPrepareEditingPlan,
                                enabled = !isBusy
                            ) {
                                Text(StudioStrings.label(lang, "AI Editing Plan", "এআই এডিটিং প্ল্যান"))
                            }
                        }
                    }
                }
            }

            itemsIndexed(scenes, key = { _, s -> s.id }) { index, scene ->
                var caption by remember(scene.id, scene.captionText) { mutableStateOf(scene.captionText) }
                var transition by remember(scene.id, scene.transition) { mutableStateOf(scene.transition) }
                var durationStr by remember(scene.id, scene.durationSeconds) { mutableStateOf(scene.durationSeconds.toString()) }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Track ${scene.sceneNumber}: ${scene.title}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onMoveScene(scenes, index, -1) },
                                enabled = index > 0
                            ) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "Move scene earlier")
                            }
                            IconButton(
                                onClick = { onMoveScene(scenes, index, 1) },
                                enabled = index < scenes.lastIndex
                            ) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = "Move scene later")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = durationStr,
                                onValueChange = { durationStr = it.filter { c -> c.isDigit() } },
                                label = { Text("Sec") },
                                singleLine = true,
                                modifier = Modifier.width(88.dp)
                            )
                            OutlinedTextField(
                                value = transition,
                                onValueChange = { transition = it },
                                label = { Text(StudioStrings.label(lang, "Transition", "ট্রানজিশন")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = caption,
                            onValueChange = { caption = it },
                            label = { Text(StudioStrings.label(lang, "Subtitle / Caption", "সাবটাইটেল / ক্যাপশন")) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedButton(onClick = {
                            onUpdateScene(
                                scene.copy(
                                    durationSeconds = (durationStr.toLongOrNull() ?: scene.durationSeconds).coerceIn(1L, 600L),
                                    transition = transition,
                                    captionText = caption
                                )
                            )
                        }) {
                            Text(StudioStrings.label(lang, "Apply Timeline Edits", "টাইমলাইন সেভ"))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThumbnailStudioScreen(
    lang: AppLanguage,
    activeProject: StudioProject?,
    thumbnailAssets: List<StudioAsset>,
    isBusy: Boolean,
    onGenerateThumbnail: (String, String, String) -> Unit
) {
    var conceptPrompt by remember(activeProject?.id, activeProject?.thumbnailConcept) {
        mutableStateOf(
            activeProject?.thumbnailConcept?.ifBlank {
                "Emotional close-up of an old handwritten Bengali letter under warm lantern light, cinematic depth of field"
            } ?: ""
        )
    }
    var overlayText by rememberSaveable { mutableStateOf("মায়ের পুরনো চিঠি") }
    var aspectRatio by rememberSaveable { mutableStateOf("16:9") }

    val thumbs = thumbnailAssets.filter { it.assetType == AssetType.THUMBNAIL.name }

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
                        Icon(Icons.Default.Image, contentDescription = null, tint = CinemaAmber)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            StudioStrings.label(lang, "AI Thumbnail Studio", "এআই থাম্বনেইল স্টুডিও"),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    OutlinedTextField(
                        value = overlayText,
                        onValueChange = { overlayText = it },
                        label = { Text(StudioStrings.label(lang, "Thumbnail Headline Text", "থাম্বনেইল শিরোনাম")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = conceptPrompt,
                        onValueChange = { conceptPrompt = it },
                        label = { Text(StudioStrings.label(lang, "Thumbnail Concept Prompt", "থাম্বনেইল কনসেপ্ট প্রম্পট")) },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("16:9", "9:16", "1:1").forEach { ratio ->
                            FilterChip(
                                selected = aspectRatio == ratio,
                                onClick = { aspectRatio = ratio },
                                label = { Text(if (ratio == "16:9") "Landscape 16:9" else if (ratio == "9:16") "Portrait 9:16" else "Square 1:1") }
                            )
                        }
                    }
                    Button(
                        onClick = {
                            onGenerateThumbnail(
                                "Thumbnail ($aspectRatio): ${overlayText.ifBlank { "Concept" }}",
                                "$conceptPrompt, dramatic thumbnail composition leaving clean focal contrast for title '$overlayText'",
                                aspectRatio
                            )
                        },
                        enabled = !isBusy && conceptPrompt.isNotBlank()
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(StudioStrings.label(lang, "Generate Thumbnail", "থাম্বনেইল তৈরি করুন"))
                    }
                }
            }
        }

        if (thumbs.isEmpty()) {
            item {
                EmptyStageCard(
                    title = StudioStrings.label(lang, "No Thumbnails Yet", "এখনো কোনো থাম্বনেইল নেই"),
                    subtitle = StudioStrings.label(
                        lang,
                        "Generate landscape 16:9 or portrait 9:16 thumbnails with live text overlay preview.",
                        "ল্যান্ডস্কেপ ১৬:৯ অথবা পোর্ট্রেট ৯:১৬ থাম্বনেইল তৈরি করুন।"
                    )
                )
            }
        } else {
            items(thumbs, key = { it.id }) { thumb ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(thumb.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Box(modifier = Modifier.fillMaxWidth()) {
                            LocalImagePreview(
                                filePath = thumb.localFilePath,
                                contentDescription = thumb.title,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (thumb.aspectRatio == "9:16") 300.dp else 190.dp)
                            )
                            if (overlayText.isNotBlank()) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = overlayText,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = CinemaAmber,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
