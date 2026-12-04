package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppLanguage
import com.example.core.StudioStrings
import com.example.data.ai.AndroidVoiceEngine
import com.example.domain.ChatMessageRecord
import com.example.domain.ChatRole
import com.example.ui.components.EmptyStageCard
import com.example.ui.theme.CinemaAmber
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.NeuralCyan

@Composable
fun AiChatScreen(
    lang: AppLanguage,
    messages: List<ChatMessageRecord>,
    streamingReply: String,
    isBusy: Boolean,
    autoSpeak: Boolean,
    voiceEngine: AndroidVoiceEngine,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onSendMessage: (String) -> Unit,
    onClearHistory: () -> Unit
) {
    val context = LocalContext.current
    val isListening by voiceEngine.isListening.collectAsStateWithLifecycle()
    val isSpeaking by voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val availableVoices by voiceEngine.availableVoices.collectAsStateWithLifecycle()

    var draft by rememberSaveable { mutableStateOf("") }
    var micError by remember { mutableStateOf<String?>(null) }
    var showVoiceMenu by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val startVoiceCapture = {
        micError = null
        voiceEngine.startListening(
            languageCode = lang.code,
            onPartialResult = { partial -> draft = partial },
            onFinalResult = { finalText -> draft = finalText },
            onError = { err -> micError = err }
        )
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceCapture()
        } else {
            micError = StudioStrings.label(
                lang,
                "Microphone permission is required for voice input.",
                "ভয়েস ইনপুটের জন্য মাইক্রোফোন অনুমতি প্রয়োজন।"
            )
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text(StudioStrings.label(lang, "Clear Chat History?", "চ্যাট ইতিহাস মুছবেন?")) },
            text = {
                Text(
                    StudioStrings.label(
                        lang,
                        "This permanently deletes persisted AI conversation turns.",
                        "এটি সংরক্ষিত কথোপকথন স্থায়ীভাবে মুছে ফেলবে।"
                    )
                )
            },
            confirmButton = {
                Button(onClick = {
                    onClearHistory()
                    showClearConfirm = false
                }) { Text(StudioStrings.label(lang, "Delete", "মুছুন")) }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(StudioStrings.label(lang, "Cancel", "বাতিল"))
                }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Top Voice Controls Strip
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = StudioStrings.label(lang, "Voice & Chat", "ভয়েস ও চ্যাট"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onToggleAutoSpeak(!autoSpeak) }) {
                    Icon(
                        imageVector = if (autoSpeak) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                        contentDescription = "Toggle auto speak responses",
                        tint = if (autoSpeak) CinemaAmber else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isSpeaking) {
                    IconButton(onClick = { voiceEngine.stopSpeaking() }) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop speaking", tint = CrimsonError)
                    }
                }
                OutlinedButton(onClick = { showVoiceMenu = true }) {
                    Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(StudioStrings.label(lang, "Voices (${availableVoices.size})", "ভয়েস (${availableVoices.size})"))
                }
                DropdownMenu(
                    expanded = showVoiceMenu,
                    onDismissRequest = { showVoiceMenu = false }
                ) {
                    if (availableVoices.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Using system default voice") },
                            onClick = { showVoiceMenu = false }
                        )
                    } else {
                        availableVoices.take(15).forEach { v ->
                            DropdownMenuItem(
                                text = { Text("${v.localeTag} • ${v.name}") },
                                onClick = {
                                    voiceEngine.selectVoiceByName(v.name)
                                    showVoiceMenu = false
                                }
                            )
                        }
                    }
                }
                if (messages.isNotEmpty()) {
                    IconButton(onClick = { showClearConfirm = true }) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear chat history")
                    }
                }
            }
        }

        if (!micError.isNullOrBlank()) {
            Text(
                text = micError.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = CrimsonError,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (messages.isEmpty() && streamingReply.isBlank()) {
                item {
                    EmptyStageCard(
                        title = StudioStrings.label(
                            lang,
                            "Talk to Master AI Controller",
                            "মাস্টার এআই কন্ট্রোলারের সাথে কথা বলুন"
                        ),
                        subtitle = StudioStrings.label(
                            lang,
                            "Ask in Bengali or English by typing or tapping the microphone.",
                            "বাংলা বা ইংরেজিতে লিখে অথবা মাইক্রোফোন চেপে সরাসরি কথা বলুন।"
                        )
                    )
                }
            }
            items(messages, key = { it.id }) { msg ->
                val isUser = msg.role == ChatRole.USER.name
                ChatBubble(
                    sender = msg.senderLabel,
                    text = msg.text,
                    isUser = isUser,
                    onSpeak = { voiceEngine.speak(msg.text, msg.language) }
                )
            }
            if (streamingReply.isNotBlank()) {
                item {
                    ChatBubble(
                        sender = "Master AI Controller (Streaming...)",
                        text = streamingReply,
                        isUser = false,
                        onSpeak = {}
                    )
                }
            }
        }

        // Bottom Input Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledIconButton(
                    onClick = {
                        if (isListening) {
                            voiceEngine.stopListening()
                        } else {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) startVoiceCapture()
                            else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isListening) CrimsonError else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (isListening) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = if (isListening) "Stop listening" else "Speak in Bengali or English"
                    )
                }

                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = {
                        Text(
                            StudioStrings.label(
                                lang,
                                "Message Master Controller...",
                                "মাস্টার কন্ট্রোলারকে লিখুন..."
                            )
                        )
                    },
                    maxLines = 4,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input")
                )

                FilledIconButton(
                    onClick = {
                        val toSend = draft.trim()
                        if (toSend.isNotBlank()) {
                            draft = ""
                            onSendMessage(toSend)
                        }
                    },
                    enabled = !isBusy && draft.isNotBlank(),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("chat_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send message")
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    sender: String,
    text: String,
    isUser: Boolean,
    onSpeak: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(0.90f),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isUser) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            ),
            border = BorderStroke(
                1.dp,
                if (isUser) CinemaAmber.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
            )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = sender,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUser) CinemaAmber else NeuralCyan,
                        modifier = Modifier.weight(1f)
                    )
                    if (!isUser) {
                        IconButton(onClick = onSpeak, modifier = Modifier.size(32.dp)) {
                            Icon(
                                Icons.Default.VolumeUp,
                                contentDescription = "Read message aloud",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(text = text, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
