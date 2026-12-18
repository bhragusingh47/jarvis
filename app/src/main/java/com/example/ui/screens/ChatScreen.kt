package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.memory.PendingMemorySuggestion
import com.example.data.preferences.LanguageMode
import com.example.data.preferences.UserSettings
import com.example.data.preferences.VoiceLanguage
import com.example.data.task.PendingTaskDeleteConfirmation
import com.example.ui.ChatGenerationState
import com.example.ui.theme.CobaltBlue
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.DeepCobaltContainer
import com.example.ui.theme.DeepSlateNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedNavy
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GlassBorderBlue
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.VoidBlack
import com.example.voice.VoiceAssistantState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    sessions: List<ChatSessionEntity>,
    activeSessionId: Long?,
    messages: List<ChatMessageEntity>,
    chatInput: String,
    generationState: ChatGenerationState,
    voiceState: VoiceAssistantState,
    pendingMemorySuggestion: PendingMemorySuggestion?,
    pendingTaskDelete: PendingTaskDeleteConfirmation?,
    settings: UserSettings,
    onChatInputChange: (String) -> Unit,
    onSendMessage: () -> Unit,
    onRetryError: () -> Unit,
    onDismissError: () -> Unit,
    onNewChat: () -> Unit,
    onOpenSession: (Long) -> Unit,
    onDeleteSession: (Long) -> Unit,
    onChangeLanguageMode: (LanguageMode) -> Unit,
    onCycleVoiceLanguage: () -> Unit,
    onToggleAutoSpeak: (Boolean) -> Unit,
    onToggleVoiceListening: () -> Unit,
    onCancelVoiceListening: () -> Unit,
    onStopVoicePlayback: () -> Unit,
    onSpeakMessage: (String) -> Unit,
    onMicPermissionDenied: () -> Unit,
    onDismissVoiceError: () -> Unit,
    onRequestSaveToMemory: (String) -> Unit,
    onApproveMemorySuggestion: (category: String, content: String) -> Unit,
    onDismissMemorySuggestion: () -> Unit,
    onConfirmDeleteTask: () -> Unit,
    onDismissDeleteTask: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()
    var showHistorySheet by remember { mutableStateOf(false) }
    var editingSuggestion by remember { mutableStateOf<PendingMemorySuggestion?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onToggleVoiceListening()
        } else {
            onMicPermissionDenied()
        }
    }

    val startVoiceWithPermissionCheck = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            onToggleVoiceListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val activeSession = sessions.firstOrNull { it.id == activeSessionId }
    val isBusy = generationState is ChatGenerationState.Loading || generationState is ChatGenerationState.Streaming
    val isListening = voiceState is VoiceAssistantState.Listening
    val isSpeaking = voiceState is VoiceAssistantState.Speaking

    LaunchedEffect(
        messages.size,
        generationState is ChatGenerationState.Loading,
        (generationState as? ChatGenerationState.Streaming)?.text?.length
    ) {
        val extra = if (isBusy) 1 else 0
        val total = messages.size + extra
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp)
        ) {
            // Chat Sub-header with session controls, auto-speak toggle, & language chips
            Surface(
                color = MidnightSurface.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, GlassBorderBlue.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeSession?.title ?: "Jarvis Chat",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${messages.size} messages • ${settings.personalityStyle.displayName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onToggleAutoSpeak(!settings.autoSpeakReplies) },
                            modifier = Modifier.testTag("toggle_auto_speak_button")
                        ) {
                            Icon(
                                imageVector = if (settings.autoSpeakReplies) {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                },
                                contentDescription = if (settings.autoSpeakReplies) {
                                    "Mute spoken replies"
                                } else {
                                    "Enable spoken replies"
                                },
                                tint = if (settings.autoSpeakReplies) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { showHistorySheet = true },
                            modifier = Modifier.testTag("chat_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = stringResource(R.string.cd_chat_history),
                                tint = CyanGlow
                            )
                        }
                        IconButton(
                            onClick = onNewChat,
                            modifier = Modifier.testTag("chat_new_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.cd_new_chat),
                                tint = ElectricCyan
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LanguageMode.entries.forEach { mode ->
                            val selected = settings.languageMode == mode
                            FilterChip(
                                selected = selected,
                                onClick = { onChangeLanguageMode(mode) },
                                label = {
                                    Text(
                                        text = mode.badge,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = DeepCobaltContainer,
                                    selectedLabelColor = CyanGlow
                                )
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        FilterChip(
                            selected = true,
                            onClick = onCycleVoiceLanguage,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Mic,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = settings.voiceLanguage.localeTag.uppercase(),
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = ElevatedNavy,
                                selectedLabelColor = ElectricCyan,
                                selectedLeadingIconColor = ElectricCyan
                            ),
                            modifier = Modifier.testTag("voice_locale_chip")
                        )
                    }
                }
            }

            if (generationState is ChatGenerationState.Error) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = CrimsonAlert,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = generationState.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        if (generationState.lastPrompt != null) {
                            IconButton(onClick = onRetryError) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Retry message",
                                    tint = CyanGlow
                                )
                            }
                        }
                        IconButton(onClick = onDismissError) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss error",
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (messages.isEmpty() && !isBusy) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.img_jarvis_avatar),
                                    contentDescription = stringResource(R.string.cd_jarvis_avatar),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, ElectricCyan, CircleShape)
                                )
                                Text(
                                    text = "Ask JARVIS in English or हिंदी",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = CyanGlow
                                )
                                Text(
                                    text = "Type or tap the mic — manage tasks, set reminders, or chat.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                items(messages, key = { it.id }) { msg ->
                    ChatMessageBubble(
                        message = msg,
                        onCopy = {
                            clipboard.setText(AnnotatedString(msg.content))
                            onShowSnackbar("Copied message to clipboard")
                        },
                        onSpeak = { onSpeakMessage(msg.content) },
                        onSaveToMemory = {
                            onRequestSaveToMemory(msg.content)
                        }
                    )
                }

                when (generationState) {
                    ChatGenerationState.Loading -> {
                        item(key = "loading_bubble") {
                            LoadingBubble()
                        }
                    }
                    is ChatGenerationState.Streaming -> {
                        item(key = "streaming_message") {
                            StreamingBubble(text = generationState.text)
                        }
                    }
                    else -> Unit
                }
            }

            // Explicit task deletion confirmation requested by Jarvis AI tool
            AnimatedVisibility(visible = pendingTaskDelete != null) {
                pendingTaskDelete?.let { pending ->
                    TaskDeleteConfirmationCard(
                        confirmation = pending,
                        onConfirm = onConfirmDeleteTask,
                        onDismiss = onDismissDeleteTask,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Memory Permission Prompt (never auto-saves without explicit user consent)
            AnimatedVisibility(visible = pendingMemorySuggestion != null) {
                pendingMemorySuggestion?.let { suggestion ->
                    MemoryPermissionPromptCard(
                        suggestion = suggestion,
                        onApprove = {
                            onApproveMemorySuggestion(suggestion.category, suggestion.content)
                        },
                        onEdit = { editingSuggestion = suggestion },
                        onDismiss = onDismissMemorySuggestion,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            // Live Voice Assistant Status HUD (Listening / Processing / Speaking / Error)
            AnimatedVisibility(visible = voiceState !is VoiceAssistantState.Idle) {
                VoiceStatusHudBar(
                    voiceState = voiceState,
                    voiceLanguage = settings.voiceLanguage,
                    onStopListening = onCancelVoiceListening,
                    onStopSpeaking = onStopVoicePlayback,
                    onDismissError = onDismissVoiceError,
                    onOpenAppSettings = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(intent)
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            // Message Composer with Real SpeechRecognizer Mic Button & Send Button
            Surface(
                color = MidnightSurface,
                border = BorderStroke(1.dp, GlassBorderBlue.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val pulseTransition = rememberInfiniteTransition(label = "micPulse")
                    val micScale by pulseTransition.animateFloat(
                        initialValue = 1f,
                        targetValue = if (isListening) 1.12f else 1f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(600),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "micScale"
                    )

                    FilledIconButton(
                        onClick = {
                            if (isListening) {
                                onToggleVoiceListening()
                            } else {
                                startVoiceWithPermissionCheck()
                            }
                        },
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (isListening) ElectricCyan else ElevatedNavy,
                            contentColor = if (isListening) VoidBlack else ElectricCyan
                        ),
                        modifier = Modifier
                            .scale(if (isListening) micScale else 1f)
                            .testTag("voice_input_button")
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = stringResource(R.string.cd_voice_input)
                        )
                    }

                    OutlinedTextField(
                        value = chatInput,
                        onValueChange = onChatInputChange,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_message_input"),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.chat_input_hint),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        maxLines = 4,
                        shape = RoundedCornerShape(18.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = {
                            if (chatInput.isNotBlank() && !isBusy) {
                                onSendMessage()
                            }
                        }),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = GlassBorderBlue,
                            focusedContainerColor = DeepSlateNavy,
                            unfocusedContainerColor = DeepSlateNavy
                        )
                    )

                    if (isSpeaking) {
                        FilledIconButton(
                            onClick = onStopVoicePlayback,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = CrimsonAlert,
                                contentColor = VoidBlack
                            ),
                            modifier = Modifier.testTag("stop_voice_composer_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = stringResource(R.string.cd_stop_voice_playback)
                            )
                        }
                    } else {
                        FilledIconButton(
                            onClick = onSendMessage,
                            enabled = chatInput.isNotBlank() && !isBusy,
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = ElectricCyan,
                                contentColor = VoidBlack,
                                disabledContainerColor = ElevatedNavy,
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag("send_message_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.cd_send_message)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showHistorySheet) {
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            containerColor = MidnightSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Chat History",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = {
                        showHistorySheet = false
                        onNewChat()
                    }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New Chat")
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(sessions, key = { it.id }) { session ->
                        val isActive = session.id == activeSessionId
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable {
                                    showHistorySheet = false
                                    onOpenSession(session.id)
                                },
                            shape = MaterialTheme.shapes.small,
                            color = if (isActive) DeepCobaltContainer else DeepSlateNavy,
                            border = BorderStroke(1.dp, if (isActive) ElectricCyan else GlassBorderBlue)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = session.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatTimestamp(session.updatedAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onDeleteSession(session.id) }) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Delete ${session.title}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    editingSuggestion?.let { current ->
        MemoryEditorDialog(
            title = "Review & Save Memory",
            initialCategory = current.category,
            initialContent = current.content,
            onDismiss = { editingSuggestion = null },
            onSave = { category, content ->
                onApproveMemorySuggestion(category, content)
                editingSuggestion = null
            }
        )
    }
}

@Composable
private fun MemoryPermissionPromptCard(
    suggestion: PendingMemorySuggestion,
    onApprove: () -> Unit,
    onEdit: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("memory_permission_prompt"),
        shape = MaterialTheme.shapes.medium,
        color = DeepCobaltContainer.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.75f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Memory,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Save to Memory Vault?",
                    style = MaterialTheme.typography.titleSmall,
                    color = CyanGlow,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = CircleShape,
                    color = ElectricCyan.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = suggestion.category.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanGlow,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("dismiss_memory_suggestion_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss memory suggestion",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = suggestion.content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = suggestion.reason,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onApprove,
                    modifier = Modifier.height(48.dp).testTag("approve_memory_suggestion_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = VoidBlack
                    )
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Remember")
                }
                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier.height(48.dp).testTag("edit_memory_suggestion_button"),
                    border = BorderStroke(1.dp, GlassBorderBlue)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = CyanGlow)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Edit", color = CyanGlow)
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Skip")
                }
            }
        }
    }
}

@Composable
private fun TaskDeleteConfirmationCard(
    confirmation: PendingTaskDeleteConfirmation,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("task_delete_confirmation_card"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.8f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = null,
                    tint = CrimsonAlert,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Confirm Task Deletion?",
                    style = MaterialTheme.typography.titleSmall,
                    color = CrimsonAlert,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cancel delete confirmation",
                        tint = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
            Text(
                text = confirmation.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            val meta = buildString {
                append("Priority: ${confirmation.priority}")
                if (confirmation.scheduleLabel.isNotBlank()) {
                    append(" • ${confirmation.scheduleLabel}")
                }
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.85f)
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onConfirm,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("confirm_ai_delete_task_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonAlert,
                        contentColor = VoidBlack
                    )
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Delete Task")
                }
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("cancel_ai_delete_task_button"),
                    border = BorderStroke(1.dp, GlassBorderBlue)
                ) {
                    Text("Cancel", color = CyanGlow)
                }
            }
        }
    }
}

@Composable
private fun VoiceStatusHudBar(
    voiceState: VoiceAssistantState,
    voiceLanguage: VoiceLanguage,
    onStopListening: () -> Unit,
    onStopSpeaking: () -> Unit,
    onDismissError: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (voiceState) {
        is VoiceAssistantState.Listening -> {
            Surface(
                modifier = modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                color = DeepCobaltContainer.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, ElectricCyan)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${stringResource(R.string.voice_listening_label)} (${voiceLanguage.displayName})",
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanGlow
                        )
                        if (voiceState.partialText.isNotBlank()) {
                            Text(
                                text = voiceState.partialText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    FilledTonalButton(
                        onClick = onStopListening,
                        modifier = Modifier.height(48.dp).testTag("voice_cancel_listening_button"),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = ElevatedNavy,
                            contentColor = CyanGlow
                        )
                    ) {
                        Text("Cancel")
                    }
                }
            }
        }

        is VoiceAssistantState.Processing -> {
            Surface(
                modifier = modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                color = DeepSlateNavy,
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = ElectricCyan
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.voice_processing_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = CyanGlow
                        )
                        if (voiceState.transcript.isNotBlank()) {
                            Text(
                                text = "\"${voiceState.transcript}\"",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        is VoiceAssistantState.Speaking -> {
            Surface(
                modifier = modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                color = EmeraldOnline.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.7f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        tint = EmeraldOnline,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.voice_speaking_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldOnline,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = onStopSpeaking,
                        modifier = Modifier.height(48.dp).testTag("stop_voice_playback_button"),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = CrimsonAlert,
                            contentColor = VoidBlack
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = stringResource(R.string.cd_stop_voice_playback),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Stop")
                    }
                }
            }
        }

        is VoiceAssistantState.Error -> {
            Surface(
                modifier = modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = CrimsonAlert,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = voiceState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    if (voiceState.isPermissionError) {
                        TextButton(onClick = onOpenAppSettings) {
                            Text("Settings", color = CyanGlow)
                        }
                    }
                    IconButton(onClick = onDismissError) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss voice error",
                            tint = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        VoiceAssistantState.Idle -> Unit
    }
}

@Composable
private fun ChatMessageBubble(
    message: ChatMessageEntity,
    onCopy: () -> Unit,
    onSpeak: () -> Unit,
    onSaveToMemory: () -> Unit
) {
    val isUser = message.role == "user"

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        if (!isUser) {
            Image(
                painter = painterResource(R.drawable.img_jarvis_avatar),
                contentDescription = stringResource(R.string.cd_jarvis_avatar),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .padding(top = 4.dp, end = 8.dp)
                    .size(32.dp)
                    .clip(CircleShape)
                    .border(1.dp, ElectricCyan.copy(alpha = 0.7f), CircleShape)
            )
        }

        Surface(
            modifier = Modifier.widthIn(max = 560.dp),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = if (isUser) Color.Transparent else DeepSlateNavy,
            border = BorderStroke(
                width = 1.dp,
                color = if (isUser) ElectricCyan.copy(alpha = 0.5f) else GlassBorderBlue
            )
        ) {
            Column(
                modifier = Modifier
                    .then(
                        if (isUser) {
                            Modifier.background(
                                Brush.linearGradient(listOf(DeepCobaltContainer, CobaltBlue.copy(alpha = 0.65f)))
                            )
                        } else {
                            Modifier
                        }
                    )
                    .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatTimestamp(message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row {
                        if (!isUser) {
                            IconButton(onClick = onSpeak) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = stringResource(R.string.cd_speak_message),
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        IconButton(onClick = onCopy) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy message",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (!isUser) {
                            IconButton(onClick = onSaveToMemory) {
                                Icon(
                                    imageVector = Icons.Default.BookmarkAdd,
                                    contentDescription = "Save message to memory",
                                    tint = CyanGlow,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LoadingBubble() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        Image(
            painter = painterResource(R.drawable.img_jarvis_avatar),
            contentDescription = stringResource(R.string.cd_jarvis_avatar),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .padding(top = 4.dp, end = 8.dp)
                .size(32.dp)
                .clip(CircleShape)
                .border(1.dp, ElectricCyan, CircleShape)
        )
        Surface(
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 4.dp),
            color = DeepSlateNavy,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = ElectricCyan
                )
                Text(
                    text = "JARVIS is thinking...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = CyanGlow
                )
            }
        }
    }
}

@Composable
private fun StreamingBubble(
    text: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        Image(
            painter = painterResource(R.drawable.img_jarvis_avatar),
            contentDescription = stringResource(R.string.cd_jarvis_avatar),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .padding(top = 4.dp, end = 8.dp)
                .size(32.dp)
                .clip(CircleShape)
                .border(1.dp, ElectricCyan, CircleShape)
        )
        Surface(
            modifier = Modifier.widthIn(max = 560.dp),
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 4.dp),
            color = DeepSlateNavy,
            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f))
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(14.dp)
            )
        }
    }
}

private fun formatTimestamp(epochMs: Long): String {
    val fmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
    return fmt.format(Date(epochMs))
}
