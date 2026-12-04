package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.AppLanguage
import com.example.core.StudioStrings
import com.example.domain.JobStatus
import com.example.domain.PipelineCatalog
import com.example.domain.StudioProject
import com.example.domain.StudioScene
import com.example.ui.StudioDestination
import com.example.ui.components.EmptyStageCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.CinemaAmber

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    lang: AppLanguage,
    isComputerMode: Boolean,
    activeProject: StudioProject?,
    scenes: List<StudioScene>,
    projectCount: Int,
    assetCount: Int,
    connectedProviderCount: Int,
    isBusy: Boolean,
    onLaunchProduction: (String, String) -> Unit,
    onRunStep: (Int) -> Unit,
    onSetStepStatus: (Int, JobStatus) -> Unit,
    onEditProjectScript: (String, String, String) -> Unit,
    onNavigate: (StudioDestination) -> Unit
) {
    var instruction by rememberSaveable { mutableStateOf("") }
    var selectedStyle by rememberSaveable { mutableStateOf("Cinematic") }
    var showEditDialog by remember { mutableStateOf(false) }

    val styles = listOf("Cinematic", "2D", "3D", "Cartoon", "Realistic")

    if (showEditDialog && activeProject != null) {
        var editedStory by remember(activeProject.id) { mutableStateOf(activeProject.storySummary) }
        var editedScript by remember(activeProject.id) { mutableStateOf(activeProject.scriptText) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text(StudioStrings.label(lang, "Edit Story & Script", "গল্প ও স্ক্রিপ্ট সম্পাদনা")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editedStory,
                        onValueChange = { editedStory = it },
                        label = { Text(StudioStrings.label(lang, "Story Summary", "গল্পের সারসংক্ষেপ")) },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editedScript,
                        onValueChange = { editedScript = it },
                        label = { Text(StudioStrings.label(lang, "Full Script", "সম্পূর্ণ স্ক্রিপ্ট")) },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onEditProjectScript(activeProject.id, editedStory, editedScript)
                    showEditDialog = false
                }) {
                    Text(StudioStrings.label(lang, "Save", "সংরক্ষণ"))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text(StudioStrings.label(lang, "Cancel", "বাতিল"))
                }
            }
        )
    }

    if (isComputerMode) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    HeroLauncherCard(
                        lang = lang,
                        instruction = instruction,
                        onInstructionChange = { instruction = it },
                        styles = styles,
                        selectedStyle = selectedStyle,
                        onStyleSelect = { selectedStyle = it },
                        isBusy = isBusy,
                        onLaunch = {
                            onLaunchProduction(instruction, selectedStyle)
                            instruction = ""
                        }
                    )
                }
                item {
                    MetricsStrip(lang, projectCount, scenes.size, assetCount, connectedProviderCount)
                }
                item {
                    ActiveProjectOverviewCard(
                        lang = lang,
                        project = activeProject,
                        scenes = scenes,
                        onEditClick = { showEditDialog = true },
                        onNavigate = onNavigate
                    )
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1.1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    PipelineSectionCard(
                        lang = lang,
                        project = activeProject,
                        isBusy = isBusy,
                        onRunStep = onRunStep,
                        onSetStepStatus = onSetStepStatus,
                        onEditClick = { showEditDialog = true }
                    )
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                HeroLauncherCard(
                    lang = lang,
                    instruction = instruction,
                    onInstructionChange = { instruction = it },
                    styles = styles,
                    selectedStyle = selectedStyle,
                    onStyleSelect = { selectedStyle = it },
                    isBusy = isBusy,
                    onLaunch = {
                        onLaunchProduction(instruction, selectedStyle)
                        instruction = ""
                    }
                )
            }
            item {
                MetricsStrip(lang, projectCount, scenes.size, assetCount, connectedProviderCount)
            }
            item {
                ActiveProjectOverviewCard(
                    lang = lang,
                    project = activeProject,
                    scenes = scenes,
                    onEditClick = { showEditDialog = true },
                    onNavigate = onNavigate
                )
            }
            item {
                PipelineSectionCard(
                    lang = lang,
                    project = activeProject,
                    isBusy = isBusy,
                    onRunStep = onRunStep,
                    onSetStepStatus = onSetStepStatus,
                    onEditClick = { showEditDialog = true }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroLauncherCard(
    lang: AppLanguage,
    instruction: String,
    onInstructionChange: (String) -> Unit,
    styles: List<String>,
    selectedStyle: String,
    onStyleSelect: (String) -> Unit,
    isBusy: Boolean,
    onLaunch: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Image(
                    painter = painterResource(id = R.drawable.img_studio_hero_1796352981973),
                    contentDescription = "Master AI Studio Command",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(132.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
                Surface(
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(
                            text = "MASTER AI CONTROLLER",
                            style = MaterialTheme.typography.labelSmall,
                            color = CinemaAmber
                        )
                        Text(
                            text = StudioStrings.label(
                                lang,
                                "One Command -> Complete AI Production",
                                "একটি নির্দেশনা -> সম্পূর্ণ এআই প্রোডাকশন"
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = instruction,
                onValueChange = onInstructionChange,
                label = {
                    Text(
                        StudioStrings.label(
                            lang,
                            "Instruct Master AI Controller (Bengali or English)",
                            "মাস্টার এআই কন্ট্রোলারকে নির্দেশনা দিন (বাংলা বা ইংরেজি)"
                        )
                    )
                },
                placeholder = {
                    Text("একটি মায়ের পুরনো চিঠি নিয়ে বাংলা সিনেমাটিক শর্ট ফিল্ম তৈরি করো")
                },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("master_instruction_input")
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = {
                        onInstructionChange(
                            if (lang == AppLanguage.BN) {
                                "একটি মায়ের পুরনো চিঠি নিয়ে বাংলা সিনেমাটিক শর্ট ফিল্ম তৈরি করো।"
                            } else {
                                "Create a Bengali cinematic short film about a mother's old letter."
                            }
                        )
                    }
                ) {
                    Text(
                        StudioStrings.label(
                            lang,
                            "Use Sample: Mother's Old Letter",
                            "উদাহরণ: মায়ের পুরনো চিঠি"
                        )
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                styles.forEach { style ->
                    FilterChip(
                        selected = selectedStyle == style,
                        onClick = { onStyleSelect(style) },
                        label = { Text(style) }
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onLaunch,
                enabled = !isBusy && instruction.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("launch_production_button")
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    StudioStrings.label(
                        lang,
                        "Orchestrate Full Production",
                        "সম্পূর্ণ প্রোডাকশন শুরু করুন"
                    )
                )
            }
        }
    }
}

@Composable
private fun MetricsStrip(
    lang: AppLanguage,
    projects: Int,
    scenes: Int,
    assets: Int,
    providers: Int
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        MetricChip(StudioStrings.label(lang, "Projects", "প্রজেক্ট"), projects.toString(), Modifier.weight(1f))
        MetricChip(StudioStrings.label(lang, "Scenes", "দৃশ্য"), scenes.toString(), Modifier.weight(1f))
        MetricChip(StudioStrings.label(lang, "Assets", "অ্যাসেট"), assets.toString(), Modifier.weight(1f))
        MetricChip(StudioStrings.label(lang, "Providers", "প্রোভাইডার"), "$providers/6", Modifier.weight(1f))
    }
}

@Composable
private fun MetricChip(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = CinemaAmber)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveProjectOverviewCard(
    lang: AppLanguage,
    project: StudioProject?,
    scenes: List<StudioScene>,
    onEditClick: () -> Unit,
    onNavigate: (StudioDestination) -> Unit
) {
    if (project == null) {
        EmptyStageCard(
            title = StudioStrings.label(lang, "No Active Production Yet", "এখনো কোনো সক্রিয় প্রজেক্ট নেই"),
            subtitle = StudioStrings.label(
                lang,
                "Give Master AI Controller one prompt above to generate story, scenes, characters, prompts, and thumbnail.",
                "উপরে একটি নির্দেশনা দিন — মাস্টার কন্ট্রোলার গল্প, স্ক্রিপ্ট, দৃশ্য, চরিত্র ও থাম্বনেইল তৈরি করবে।"
            )
        )
        return
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.MovieCreation, contentDescription = null, tint = CinemaAmber)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                StatusPill(JobStatus.safeValueOf(project.status), lang)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "${project.visualStyle} • ${if (project.language == "bn") "বাংলা" else "English"} • ${scenes.size} scenes",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )
            if (project.storySummary.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = project.storySummary,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 5
                )
            }
            if (project.productionReport.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Text(
                        text = project.productionReport,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(10.dp),
                        maxLines = 6
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(onClick = onEditClick) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(StudioStrings.label(lang, "Edit Script", "স্ক্রিপ্ট এডিট"))
                }
                OutlinedButton(onClick = { onNavigate(StudioDestination.VOICE_STUDIO) }) {
                    Text(StudioStrings.label(lang, "Voiceovers", "ভয়েসওভার"))
                }
                OutlinedButton(onClick = { onNavigate(StudioDestination.EDITING_STUDIO) }) {
                    Text(StudioStrings.label(lang, "Timeline & Export", "টাইমলাইন ও এক্সপোর্ট"))
                }
            }
        }
    }
}

@Composable
private fun PipelineSectionCard(
    lang: AppLanguage,
    project: StudioProject?,
    isBusy: Boolean,
    onRunStep: (Int) -> Unit,
    onSetStepStatus: (Int, JobStatus) -> Unit,
    onEditClick: () -> Unit
) {
    val titles = if (lang == AppLanguage.BN) PipelineCatalog.stepsBn else PipelineCatalog.stepsEn
    val statuses = project?.pipelineStepStatuses ?: PipelineCatalog.defaultStepStatuses()

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = StudioStrings.label(lang, "14-Step Production Pipeline", "১৪-ধাপের প্রোডাকশন পাইপলাইন"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            titles.forEachIndexed { idx, stepTitle ->
                val status = JobStatus.safeValueOf(statuses.getOrNull(idx))
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stepTitle, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            StatusPill(status, lang)
                        }
                        if (project != null) {
                            Row {
                                if (status == JobStatus.WAITING_APPROVAL) {
                                    IconButton(
                                        onClick = { onRunStep(idx) },
                                        enabled = !isBusy
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = "Approve & run step")
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        if (idx in 1..2) onEditClick() else onRunStep(idx)
                                    },
                                    enabled = !isBusy
                                ) {
                                    Icon(
                                        imageVector = if (status == JobStatus.COMPLETED) Icons.Default.Refresh else Icons.Default.PlayArrow,
                                        contentDescription = "Run or repeat step"
                                    )
                                }
                                IconButton(
                                    onClick = { onSetStepStatus(idx, JobStatus.COMPLETED) },
                                    enabled = !isBusy
                                ) {
                                    Icon(Icons.Default.SkipNext, contentDescription = "Skip or mark done")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
