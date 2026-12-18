package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.ChatSessionEntity
import com.example.data.memory.FirestoreMemory
import com.example.data.preferences.UserSettings
import com.example.data.task.FirestoreTask
import com.example.ui.JarvisSection
import com.example.ui.components.JarvisStatusBadge
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.DeepSlateNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElevatedNavy
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GlassBorderBlue
import com.example.ui.theme.VoidBlack

private data class QuickPromptItem(
    val title: String,
    val subtitle: String,
    val prompt: String
)

private val QuickPrompts = listOf(
    QuickPromptItem(
        title = "Daily Task Briefing",
        subtitle = "Review pending priorities",
        prompt = "Summarize my current tasks and suggest what to tackle first."
    ),
    QuickPromptItem(
        title = "हिंदी योजना (Hindi Plan)",
        subtitle = "Bilingual task check-in",
        prompt = "मेरे आज के काम और लक्ष्यों की संक्षिप्त योजना बताओ।"
    ),
    QuickPromptItem(
        title = "Memory Check",
        subtitle = "Inspect saved context",
        prompt = "What do you currently remember about me from Memory?"
    ),
    QuickPromptItem(
        title = "Hinglish Assistant",
        subtitle = "Casual bilingual chat",
        prompt = "Namaste Jarvis! Aaj productivity badhane ke liye 3 quick tips batao."
    )
)

@Composable
fun HomeScreen(
    settings: UserSettings,
    tasks: List<FirestoreTask>,
    memories: List<FirestoreMemory>,
    sessions: List<ChatSessionEntity>,
    isLiveAiEnabled: Boolean,
    onNavigate: (JarvisSection) -> Unit,
    onQuickPrompt: (String) -> Unit,
    onNewChat: () -> Unit,
    onOpenSession: (Long) -> Unit,
    onToggleTask: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val pendingTasks = tasks.filter { !it.completed }
    val completedTasksCount = tasks.count { it.completed }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 720.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 1040.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                HeroCommandCard(
                    userName = settings.userName,
                    languageBadge = settings.languageMode.badge,
                    isLiveAiEnabled = isLiveAiEnabled,
                    onOpenChat = { onNavigate(JarvisSection.CHAT) },
                    onNewChat = onNewChat
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "QUICK COMMANDS • त्वरित कमांड",
                        style = MaterialTheme.typography.labelMedium,
                        color = CyanGlow
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(QuickPrompts) { item ->
                            Surface(
                                modifier = Modifier
                                    .width(216.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable { onQuickPrompt(item.prompt) }
                                    .testTag("quick_prompt_${item.title.lowercase().replace(" ", "_")}"),
                                shape = MaterialTheme.shapes.medium,
                                color = DeepSlateNavy,
                                border = BorderStroke(1.dp, GlassBorderBlue)
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AutoAwesome,
                                            contentDescription = null,
                                            tint = ElectricCyan,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = item.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isWide) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        TasksSummaryCard(
                            pendingTasks = pendingTasks,
                            completedCount = completedTasksCount,
                            onToggleTask = onToggleTask,
                            onOpenTasks = { onNavigate(JarvisSection.TASKS) },
                            modifier = Modifier.weight(1f)
                        )
                        MemorySummaryCard(
                            memories = memories,
                            onOpenMemory = { onNavigate(JarvisSection.MEMORY) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                item {
                    TasksSummaryCard(
                        pendingTasks = pendingTasks,
                        completedCount = completedTasksCount,
                        onToggleTask = onToggleTask,
                        onOpenTasks = { onNavigate(JarvisSection.TASKS) }
                    )
                }
                item {
                    MemorySummaryCard(
                        memories = memories,
                        onOpenMemory = { onNavigate(JarvisSection.MEMORY) }
                    )
                }
            }

            item {
                RecentSessionsCard(
                    sessions = sessions,
                    onOpenSession = onOpenSession,
                    onOpenChat = { onNavigate(JarvisSection.CHAT) }
                )
            }
        }
    }
}

@Composable
private fun HeroCommandCard(
    userName: String,
    languageBadge: String,
    isLiveAiEnabled: Boolean,
    onOpenChat: () -> Unit,
    onNewChat: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f)),
        colors = CardDefaults.cardColors(containerColor = DeepSlateNavy)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(R.drawable.img_jarvis_hero),
                contentDescription = stringResource(R.string.cd_hero_banner),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                VoidBlack.copy(alpha = 0.94f),
                                VoidBlack.copy(alpha = 0.80f),
                                VoidBlack.copy(alpha = 0.45f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    JarvisStatusBadge(isLiveAiEnabled = isLiveAiEnabled)
                    Surface(
                        shape = CircleShape,
                        color = ElevatedNavy.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, GlassBorderBlue)
                    ) {
                        Text(
                            text = "LANG: $languageBadge",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanGlow,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Welcome back, $userName",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "नमस्ते! JARVIS is ready for English & हिंदी conversations, tasks, and personal memory.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onOpenChat,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("home_open_chat_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = VoidBlack
                        )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Chat,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Chat")
                    }
                    OutlinedButton(
                        onClick = onNewChat,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("home_new_chat_button"),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.55f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CyanGlow)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("New Thread")
                    }
                }
            }
        }
    }
}

@Composable
private fun TasksSummaryCard(
    pendingTasks: List<FirestoreTask>,
    completedCount: Int,
    onToggleTask: (String, Boolean) -> Unit,
    onOpenTasks: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, GlassBorderBlue),
        colors = CardDefaults.cardColors(containerColor = DeepSlateNavy)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Active Tasks (${pendingTasks.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$completedCount done",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldOnline
                )
            }

            if (pendingTasks.isEmpty()) {
                Text(
                    text = "No pending tasks. Add objectives in the Tasks tab.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                pendingTasks.take(3).forEach { task ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(ElevatedNavy.copy(alpha = 0.7f))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { onToggleTask(task.id, !task.completed) }) {
                            Icon(
                                imageVector = if (task.completed) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                contentDescription = "Toggle task ${task.title}",
                                tint = if (task.completed) EmeraldOnline else ElectricCyan
                            )
                        }
                        Text(
                            text = task.title,
                            style = MaterialTheme.typography.bodyMedium,
                            textDecoration = if (task.completed) TextDecoration.LineThrough else null,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenTasks,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                border = BorderStroke(1.dp, GlassBorderBlue)
            ) {
                Text("Manage Tasks")
                Spacer(modifier = Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun MemorySummaryCard(
    memories: List<FirestoreMemory>,
    onOpenMemory: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, GlassBorderBlue),
        colors = CardDefaults.cardColors(containerColor = DeepSlateNavy)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Memory,
                    contentDescription = null,
                    tint = CyanGlow,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Memory Vault (${memories.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
            }

            if (memories.isEmpty()) {
                Text(
                    text = "Save personal preferences, language habits, or facts here so Jarvis remembers your context.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                memories.take(3).forEach { memory ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .background(ElevatedNavy.copy(alpha = 0.7f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = memory.category.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                        Text(
                            text = memory.content,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenMemory,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                border = BorderStroke(1.dp, GlassBorderBlue)
            ) {
                Text("Open Memory Vault")
                Spacer(modifier = Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun RecentSessionsCard(
    sessions: List<ChatSessionEntity>,
    onOpenSession: (Long) -> Unit,
    onOpenChat: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, GlassBorderBlue),
        colors = CardDefaults.cardColors(containerColor = DeepSlateNavy)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Recent Conversations",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${sessions.size} threads",
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanGlow
                )
            }
            if (sessions.isEmpty()) {
                Text(
                    text = "Start a conversation to build your chat history.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                sessions.take(3).forEach { session ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onOpenSession(session.id) },
                        shape = MaterialTheme.shapes.small,
                        color = ElevatedNavy.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, GlassBorderBlue.copy(alpha = 0.6f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Chat,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = session.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = onOpenChat,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                border = BorderStroke(1.dp, GlassBorderBlue)
            ) {
                Text("Go to Chat Workspace")
            }
        }
    }
}
