package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.memory.FirestoreMemory
import com.example.data.memory.MemoryCategory
import com.example.data.memory.MemoryUiState
import com.example.data.memory.SensitiveDataGuard
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.DeepCobaltContainer
import com.example.ui.theme.DeepSlateNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GlassBorderBlue
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.VoidBlack
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MemoryScreen(
    memoryUiState: MemoryUiState,
    onAddMemory: (category: String, content: String) -> Unit,
    onUpdateMemory: (memoryId: String, category: String, content: String) -> Unit,
    onDeleteMemory: (memoryId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingMemory by remember { mutableStateOf<FirestoreMemory?>(null) }
    var deletingMemory by remember { mutableStateOf<FirestoreMemory?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedCategoryFilter by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val memories = (memoryUiState as? MemoryUiState.Success)?.items.orEmpty()
    val filteredMemories = remember(memories, selectedCategoryFilter, searchQuery) {
        memories.filter { mem ->
            val matchesCat = selectedCategoryFilter == null ||
                mem.category.equals(selectedCategoryFilter, ignoreCase = true)
            val q = searchQuery.trim()
            val matchesQuery = q.isEmpty() ||
                mem.content.contains(q, ignoreCase = true) ||
                mem.category.contains(q, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp)
                .align(Alignment.TopCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Personal Memory Vault",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Surface(
                        shape = CircleShape,
                        color = EmeraldOnline.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, EmeraldOnline.copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = EmeraldOnline,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "PRIVATE CLOUD",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldOnline
                            )
                        }
                    }
                }

                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = DeepCobaltContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = CyanGlow,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Only user-approved facts are saved here to personalize Gemini replies. Sensitive details like passwords, OTPs, and cards are never auto-saved.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (memories.isNotEmpty()) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        placeholder = { Text("Search your memories...") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = null,
                                tint = CyanGlow
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear search"
                                    )
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = GlassBorderBlue,
                            focusedContainerColor = DeepSlateNavy,
                            unfocusedContainerColor = DeepSlateNavy
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("memory_search_input")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedCategoryFilter == null,
                            onClick = { selectedCategoryFilter = null },
                            label = { Text("All (${memories.size})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DeepCobaltContainer,
                                selectedLabelColor = CyanGlow
                            )
                        )
                        MemoryCategory.entries.forEach { cat ->
                            val count = memories.count { it.category.equals(cat.label, ignoreCase = true) }
                            if (count > 0) {
                                FilterChip(
                                    selected = selectedCategoryFilter == cat.label,
                                    onClick = {
                                        selectedCategoryFilter =
                                            if (selectedCategoryFilter == cat.label) null else cat.label
                                    },
                                    label = { Text("${cat.label} ($count)") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DeepCobaltContainer,
                                        selectedLabelColor = CyanGlow
                                    )
                                )
                            }
                        }
                    }
                }
            }

            when (memoryUiState) {
                MemoryUiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(color = ElectricCyan)
                            Text(
                                text = "Syncing your private Memory Vault...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                is MemoryUiState.Error -> {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.5f)),
                            colors = CardDefaults.cardColors(containerColor = DeepSlateNavy)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = CrimsonAlert,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "Unable to load Memory Vault",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = memoryUiState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                is MemoryUiState.Success -> {
                    if (memories.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Card(
                                shape = MaterialTheme.shapes.large,
                                border = BorderStroke(1.dp, GlassBorderBlue),
                                colors = CardDefaults.cardColors(containerColor = DeepSlateNavy)
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Memory,
                                        contentDescription = null,
                                        tint = CyanGlow,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Text(
                                        text = "Memory Vault is empty",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "Add your name, preferences, goals, or important information—or approve facts Jarvis detects while chatting.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = { showAddDialog = true },
                                        modifier = Modifier.height(48.dp).testTag("empty_add_memory_button"),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ElectricCyan,
                                            contentColor = VoidBlack
                                        )
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Add Memory")
                                    }
                                }
                            }
                        }
                    } else if (filteredMemories.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No memories match your current filter.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredMemories, key = { it.id }) { memory ->
                                MemoryCardItem(
                                    memory = memory,
                                    onEdit = { editingMemory = memory },
                                    onDelete = { deletingMemory = memory }
                                )
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = ElectricCyan,
            contentColor = VoidBlack,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_memory_fab")
        ) {
            Icon(Icons.Default.Add, contentDescription = "Add new memory")
        }
    }

    if (showAddDialog) {
        MemoryEditorDialog(
            title = "Add Memory",
            initialCategory = MemoryCategory.PREFERENCE.label,
            initialContent = "",
            onDismiss = { showAddDialog = false },
            onSave = { category, content ->
                onAddMemory(category, content)
                showAddDialog = false
            }
        )
    }

    editingMemory?.let { current ->
        MemoryEditorDialog(
            title = "Edit Memory",
            initialCategory = current.category,
            initialContent = current.content,
            onDismiss = { editingMemory = null },
            onSave = { category, content ->
                onUpdateMemory(current.id, category, content)
                editingMemory = null
            }
        )
    }

    deletingMemory?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingMemory = null },
            containerColor = MidnightSurface,
            title = { Text("Delete Memory?") },
            text = {
                Text(
                    text = "Jarvis will forget: \"${target.content}\"",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteMemory(target.id)
                        deletingMemory = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert, contentColor = VoidBlack)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingMemory = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun MemoryCardItem(
    memory: FirestoreMemory,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, GlassBorderBlue),
        colors = CardDefaults.cardColors(containerColor = DeepSlateNavy)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ElectricCyan.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = memory.category.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanGlow,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    if (memory.source == FirestoreMemory.MEMORY_SOURCE_CHAT_APPROVED) {
                        Text(
                            text = "Chat Approved",
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldOnline
                        )
                    }
                }
                Text(
                    text = memory.content,
                    style = MaterialTheme.typography.bodyMedium
                )
                memory.updatedAt?.let { ts ->
                    val formatted = SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault())
                        .format(Date(ts.toDate().time))
                    Text(
                        text = "Updated $formatted",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("edit_memory_${memory.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit memory",
                    tint = CyanGlow
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_memory_${memory.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete memory",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemoryEditorDialog(
    title: String,
    initialCategory: String,
    initialContent: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var category by remember { mutableStateOf(MemoryCategory.normalizeLabel(initialCategory)) }
    var content by remember { mutableStateOf(initialContent) }
    val sensitiveCheck = remember(content) { SensitiveDataGuard.check(content) }
    val canSave = content.isNotBlank() &&
        content.trim().length <= FirestoreMemory.MAX_CONTENT_LENGTH &&
        !sensitiveCheck.isSensitive

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MidnightSurface,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MemoryCategory.selectableLabels.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DeepCobaltContainer,
                                selectedLabelColor = CyanGlow
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = content,
                    onValueChange = { if (it.length <= FirestoreMemory.MAX_CONTENT_LENGTH) content = it },
                    label = { Text("What should Jarvis remember?") },
                    supportingText = {
                        if (sensitiveCheck.isSensitive) {
                            Text(
                                text = sensitiveCheck.reason ?: "Sensitive information cannot be saved.",
                                color = CrimsonAlert
                            )
                        } else {
                            Text("${content.trim().length}/${FirestoreMemory.MAX_CONTENT_LENGTH}")
                        }
                    },
                    isError = sensitiveCheck.isSensitive,
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("memory_content_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(category, content.trim()) },
                enabled = canSave,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = VoidBlack),
                modifier = Modifier.testTag("memory_dialog_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
