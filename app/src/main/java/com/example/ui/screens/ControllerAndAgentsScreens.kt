package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.AppLanguage
import com.example.core.StudioStrings
import com.example.domain.AgentId
import com.example.domain.AgentTaskRecord
import com.example.domain.JobStatus
import com.example.ui.StudioDestination
import com.example.ui.components.EmptyStageCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.CreativeViolet
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.NeuralCyan
import com.example.ui.theme.WarningGold
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun MasterControllerScreen(
    lang: AppLanguage,
    isComputerMode: Boolean,
    tasks: List<AgentTaskRecord>,
    isBusy: Boolean,
    onApproveOrRetryTask: (AgentTaskRecord, Boolean) -> Unit,
    onNavigate: (StudioDestination) -> Unit
) {
    val agentStatuses: Map<AgentId, JobStatus> = AgentId.entries.associateWith { agent ->
        if (agent == AgentId.CONTROLLER) {
            if (isBusy) JobStatus.RUNNING else if (tasks.isEmpty()) JobStatus.IDLE else JobStatus.COMPLETED
        } else {
            val latest = tasks.firstOrNull { it.agentId == agent.name }
            JobStatus.safeValueOf(latest?.status)
        }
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
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    ControllerTopologyCard(lang, agentStatuses, onNavigate)
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1.1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text(
                        StudioStrings.label(lang, "Live Agent Task Queue", "লাইভ এজেন্ট টাস্ক কিউ"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (tasks.isEmpty()) {
                    item {
                        EmptyStageCard(
                            title = StudioStrings.label(lang, "Task Queue Empty", "টাস্ক কিউ খালি"),
                            subtitle = StudioStrings.label(
                                lang,
                                "Launch a production from the Dashboard to watch Master Controller dispatch tasks.",
                                "ড্যাশবোর্ড থেকে একটি প্রোডাকশন শুরু করলে এখানে সব এজেন্টের কাজের অবস্থা দেখাবে।"
                            )
                        )
                    }
                } else {
                    items(tasks, key = { it.id }) { task ->
                        AgentTaskCard(lang, task, isBusy, onApproveOrRetryTask)
                    }
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                ControllerTopologyCard(lang, agentStatuses, onNavigate)
            }
            item {
                Text(
                    StudioStrings.label(lang, "Live Agent Task Queue", "লাইভ এজেন্ট টাস্ক কিউ"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            if (tasks.isEmpty()) {
                item {
                    EmptyStageCard(
                        title = StudioStrings.label(lang, "Task Queue Empty", "টাস্ক কিউ খালি"),
                        subtitle = StudioStrings.label(
                            lang,
                            "Launch a production from the Dashboard to watch Master Controller dispatch tasks.",
                            "ড্যাশবোর্ড থেকে একটি প্রোডাকশন শুরু করলে এখানে সব এজেন্টের কাজের অবস্থা দেখাবে।"
                        )
                    )
                }
            } else {
                items(tasks, key = { it.id }) { task ->
                    AgentTaskCard(lang, task, isBusy, onApproveOrRetryTask)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ControllerTopologyCard(
    lang: AppLanguage,
    agentStatuses: Map<AgentId, JobStatus>,
    onNavigate: (StudioDestination) -> Unit
) {
    val subAgents = AgentId.entries.filter { it != AgentId.CONTROLLER }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Hub, contentDescription = null, tint = CinemaAmber)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = StudioStrings.label(
                        lang,
                        "Master AI Controller & Agent Mesh",
                        "মাস্টার এআই কন্ট্রোলার ও এজেন্ট নেটওয়ার্ক"
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(12.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
            ) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = minOf(size.width, size.height) * 0.37f
                subAgents.forEachIndexed { idx, agent ->
                    val angle = (idx * (2 * Math.PI / subAgents.size)) - Math.PI / 2
                    val nodePos = Offset(
                        x = center.x + (radius * cos(angle)).toFloat(),
                        y = center.y + (radius * sin(angle)).toFloat()
                    )
                    val color = statusColor(agentStatuses[agent] ?: JobStatus.IDLE)
                    drawLine(
                        color = color.copy(alpha = 0.55f),
                        start = center,
                        end = nodePos,
                        strokeWidth = 3f
                    )
                    drawCircle(color = color, radius = 16f, center = nodePos)
                    drawCircle(
                        color = Color.White.copy(alpha = 0.35f),
                        radius = 16f,
                        center = nodePos,
                        style = Stroke(width = 2f)
                    )
                }
                val ctrlColor = statusColor(agentStatuses[AgentId.CONTROLLER] ?: JobStatus.IDLE)
                drawCircle(color = ctrlColor.copy(alpha = 0.22f), radius = 44f, center = center)
                drawCircle(color = ctrlColor, radius = 26f, center = center)
            }
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                subAgents.forEach { agent ->
                    val st = agentStatuses[agent] ?: JobStatus.IDLE
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, statusColor(st).copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (lang == AppLanguage.BN) agent.bnName else agent.enName,
                                style = MaterialTheme.typography.labelLarge
                            )
                            StatusPill(st, lang)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { onNavigate(StudioDestination.AGENTS) }) {
                Text(StudioStrings.label(lang, "Open All 9 Agent Workbenches", "৯টি এজেন্ট ওয়ার্কবেঞ্চ দেখুন"))
            }
        }
    }
}

@Composable
private fun AgentTaskCard(
    lang: AppLanguage,
    task: AgentTaskRecord,
    isBusy: Boolean,
    onApproveOrRetryTask: (AgentTaskRecord, Boolean) -> Unit
) {
    val status = JobStatus.safeValueOf(task.status)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(task.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(task.agentId, style = MaterialTheme.typography.labelSmall, color = NeuralCyan)
                }
                StatusPill(status, lang)
            }
            if (task.description.isNotBlank()) {
                Text(task.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (task.outputSummary.isNotBlank()) {
                Text(task.outputSummary, style = MaterialTheme.typography.bodyMedium)
            }
            if (task.errorMessage.isNotBlank()) {
                Text(task.errorMessage, style = MaterialTheme.typography.bodyMedium, color = CrimsonError)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (status == JobStatus.WAITING_APPROVAL && !task.approved) {
                    Button(
                        onClick = { onApproveOrRetryTask(task, true) },
                        enabled = !isBusy
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(StudioStrings.label(lang, "Approve", "অনুমোদন"))
                    }
                }
                if (status == JobStatus.FAILED || status == JobStatus.WAITING_CONNECTION || status == JobStatus.QUEUED) {
                    OutlinedButton(
                        onClick = { onApproveOrRetryTask(task, false) },
                        enabled = !isBusy
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(StudioStrings.label(lang, "Run / Retry", "পুনরায় চালান"))
                    }
                }
            }
        }
    }
}

@Composable
fun AiAgentsDirectoryScreen(
    lang: AppLanguage,
    tasks: List<AgentTaskRecord>,
    isBusy: Boolean,
    hasActiveProject: Boolean,
    onRunStep: (Int) -> Unit,
    onNavigate: (StudioDestination) -> Unit
) {
    val agents = AgentId.entries.filter { it != AgentId.CONTROLLER }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = StudioStrings.label(lang, "Specialized AI Agents (9)", "বিশেষায়িত এআই এজেন্টসমূহ (৯টি)"),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }
        items(agents, key = { it.name }) { agent ->
            val latest = tasks.firstOrNull { it.agentId == agent.name }
            val status = JobStatus.safeValueOf(latest?.status)
            val (dest, stepIndex) = when (agent) {
                AgentId.SCRIPT -> StudioDestination.DASHBOARD to 2
                AgentId.CHARACTER -> StudioDestination.LIBRARY to 4
                AgentId.ANIMATION -> StudioDestination.ANIMATION_STUDIO to 6
                AgentId.VOICE -> StudioDestination.VOICE_STUDIO to 8
                AgentId.IMAGE -> StudioDestination.IMAGE_STUDIO to 5
                AgentId.VIDEO -> StudioDestination.VIDEO_STUDIO to 7
                AgentId.EDITING -> StudioDestination.EDITING_STUDIO to 10
                AgentId.THUMBNAIL -> StudioDestination.THUMBNAIL_STUDIO to 11
                AgentId.PRODUCTION_MANAGER -> StudioDestination.DASHBOARD to 12
                AgentId.CONTROLLER -> StudioDestination.CONTROLLER to 0
            }
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (lang == AppLanguage.BN) agent.bnName else agent.enName,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (lang == AppLanguage.BN) agent.roleBn else agent.roleEn,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(status, lang)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onNavigate(dest) }
                        ) {
                            Text(StudioStrings.label(lang, "Open Studio", "স্টুডিও খুলুন"))
                        }
                        if (hasActiveProject) {
                            OutlinedButton(
                                onClick = { onRunStep(stepIndex) },
                                enabled = !isBusy
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(StudioStrings.label(lang, "Execute Agent", "এজেন্ট চালান"))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun statusColor(status: JobStatus): Color = when (status) {
    JobStatus.COMPLETED -> EmeraldSuccess
    JobStatus.RUNNING -> CinemaAmber
    JobStatus.QUEUED -> NeuralCyan
    JobStatus.WAITING_CONNECTION -> CreativeViolet
    JobStatus.WAITING_APPROVAL -> WarningGold
    JobStatus.FAILED -> CrimsonError
    JobStatus.IDLE -> Color(0xFF64748B)
}
