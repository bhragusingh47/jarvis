package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.task.FirestoreTask
import com.example.data.task.ScheduleValidationResult
import com.example.data.task.SmartTaskPriority
import com.example.data.task.TaskScheduleUtils
import com.example.data.task.TaskUiState
import com.example.ui.theme.AmberPreview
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
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private enum class TaskFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    COMPLETED("Completed")
}

@Composable
fun TasksScreen(
    taskUiState: TaskUiState,
    hasNotificationPermission: Boolean,
    onCreateTask: (
        title: String,
        description: String,
        priority: SmartTaskPriority,
        dueDate: String?,
        dueTime: String?,
        reminderEnabled: Boolean
    ) -> Unit,
    onUpdateTask: (
        existing: FirestoreTask,
        title: String,
        description: String,
        priority: SmartTaskPriority,
        dueDate: String?,
        dueTime: String?,
        reminderEnabled: Boolean
    ) -> Unit,
    onToggleTask: (String, Boolean) -> Unit,
    onDeleteTask: (FirestoreTask) -> Unit,
    onClearCompleted: () -> Unit,
    onAskJarvisPrioritize: () -> Unit,
    onNotificationPermissionResult: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var localHasPermission by remember(hasNotificationPermission) {
        mutableStateOf(hasNotificationPermission)
    }
    var selectedFilter by remember { mutableStateOf(TaskFilter.ALL) }
    var selectedPriority by remember { mutableStateOf<SmartTaskPriority?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var taskBeingEdited by remember { mutableStateOf<FirestoreTask?>(null) }
    var taskPendingDelete by remember { mutableStateOf<FirestoreTask?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        localHasPermission = granted
        onNotificationPermissionResult(granted)
    }

    val requestNotificationPermissionIfNeeded = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            localHasPermission = granted
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val allTasks = (taskUiState as? TaskUiState.Success)?.items.orEmpty()
    val filteredTasks = remember(allTasks, selectedFilter, selectedPriority) {
        allTasks.filter { task ->
            val matchesStatus = when (selectedFilter) {
                TaskFilter.ALL -> true
                TaskFilter.ACTIVE -> !task.completed
                TaskFilter.COMPLETED -> task.completed
            }
            val matchesPriority = selectedPriority == null || task.priorityEnum() == selectedPriority
            matchesStatus && matchesPriority
        }
    }

    val showPermissionBanner = !localHasPermission &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        allTasks.any { !it.completed && it.reminderEnabled }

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
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Smart Tasks",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "${allTasks.count { !it.completed }} active • ${allTasks.count { it.completed }} completed",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanGlow
                        )
                    }
                    OutlinedButton(
                        onClick = onAskJarvisPrioritize,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("tasks_ask_jarvis_button"),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ask Jarvis")
                    }
                }

                if (showPermissionBanner) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        color = DeepCobaltContainer.copy(alpha = 0.8f),
                        border = BorderStroke(1.dp, AmberPreview.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsNone,
                                contentDescription = null,
                                tint = AmberPreview,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(R.string.task_notification_permission_rationale),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { requestNotificationPermissionIfNeeded() },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Allow", color = ElectricCyan)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TaskFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DeepCobaltContainer,
                                selectedLabelColor = CyanGlow
                            )
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    if (allTasks.any { it.completed }) {
                        TextButton(
                            onClick = onClearCompleted,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Clear Done")
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = selectedPriority == null,
                        onClick = { selectedPriority = null },
                        label = { Text("All Priorities") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DeepCobaltContainer,
                            selectedLabelColor = CyanGlow
                        )
                    )
                    SmartTaskPriority.entries.forEach { priorityOption ->
                        FilterChip(
                            selected = selectedPriority == priorityOption,
                            onClick = {
                                selectedPriority = if (selectedPriority == priorityOption) null else priorityOption
                            },
                            label = { Text("${priorityOption.label} (${priorityOption.hindiLabel})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = DeepCobaltContainer,
                                selectedLabelColor = CyanGlow
                            )
                        )
                    }
                }
            }

            when (taskUiState) {
                TaskUiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(color = ElectricCyan)
                            Text(
                                text = "Syncing cloud tasks...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = CyanGlow
                            )
                        }
                    }
                }

                is TaskUiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            shape = MaterialTheme.shapes.large,
                            border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.6f)),
                            colors = CardDefaults.cardColors(containerColor = DeepSlateNavy)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = CrimsonAlert,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = "Couldn't load tasks",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = taskUiState.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                is TaskUiState.Success -> {
                    if (filteredTasks.isEmpty()) {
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
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Text(
                                        text = "No tasks in this view",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "Tap + to create a task with reminders, or ask Jarvis in Chat (e.g. \"Remind me tomorrow at 9 AM to review notes\" or \"कल सुबह 8 बजे मीटिंग याद दिलाना\").",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Button(
                                        onClick = { showCreateDialog = true },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("empty_add_task_button"),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ElectricCyan,
                                            contentColor = VoidBlack
                                        )
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Add First Task")
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredTasks, key = { it.id }) { task ->
                                TaskItemCard(
                                    task = task,
                                    onToggle = { onToggleTask(task.id, !task.completed) },
                                    onEdit = { taskBeingEdited = task },
                                    onRequestDelete = { taskPendingDelete = task }
                                )
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateDialog = true },
            containerColor = ElectricCyan,
            contentColor = VoidBlack,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_task_fab")
        ) {
            Icon(Icons.Default.Add, contentDescription = "Add new task")
        }
    }

    if (showCreateDialog) {
        TaskEditorDialog(
            dialogTitle = "New Smart Task",
            initialTask = null,
            hasNotificationPermission = localHasPermission,
            onRequestNotificationPermission = requestNotificationPermissionIfNeeded,
            onDismiss = { showCreateDialog = false },
            onConfirm = { title, description, priority, dueDate, dueTime, reminderEnabled ->
                onCreateTask(title, description, priority, dueDate, dueTime, reminderEnabled)
                showCreateDialog = false
            }
        )
    }

    taskBeingEdited?.let { existing ->
        TaskEditorDialog(
            dialogTitle = "Edit Task",
            initialTask = existing,
            hasNotificationPermission = localHasPermission,
            onRequestNotificationPermission = requestNotificationPermissionIfNeeded,
            onDismiss = { taskBeingEdited = null },
            onConfirm = { title, description, priority, dueDate, dueTime, reminderEnabled ->
                onUpdateTask(existing, title, description, priority, dueDate, dueTime, reminderEnabled)
                taskBeingEdited = null
            }
        )
    }

    taskPendingDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { taskPendingDelete = null },
            containerColor = MidnightSurface,
            title = { Text("Delete Task?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Are you sure you want to permanently delete \"${pending.title}\"?",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    val scheduleLabel = pending.scheduleDisplayLabel()
                    if (scheduleLabel.isNotBlank()) {
                        Text(
                            text = "Scheduled: $scheduleLabel (any active reminder will also be cancelled).",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberPreview
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTask(pending)
                        taskPendingDelete = null
                    },
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("confirm_delete_task_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonAlert,
                        contentColor = VoidBlack
                    )
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { taskPendingDelete = null },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun TaskItemCard(
    task: FirestoreTask,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val priorityEnum = task.priorityEnum()
    val priorityColor = when (priorityEnum) {
        SmartTaskPriority.HIGH -> CrimsonAlert
        SmartTaskPriority.MEDIUM -> ElectricCyan
        SmartTaskPriority.LOW -> EmeraldOnline
    }
    val scheduleText = remember(task.dueDate, task.dueTime) { task.scheduleDisplayLabel() }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("task_card_${task.id}"),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, if (task.completed) GlassBorderBlue.copy(alpha = 0.4f) else GlassBorderBlue),
        colors = CardDefaults.cardColors(containerColor = DeepSlateNavy)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggle,
                modifier = Modifier.testTag("toggle_task_${task.id}")
            ) {
                Icon(
                    imageVector = if (task.completed) Icons.Default.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = "Mark task ${task.title} as ${if (task.completed) "incomplete" else "complete"}",
                    tint = if (task.completed) EmeraldOnline else ElectricCyan
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleSmall,
                    textDecoration = if (task.completed) TextDecoration.LineThrough else null,
                    color = if (task.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                )
                if (task.description.isNotBlank()) {
                    Text(
                        text = task.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = priorityColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, priorityColor.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = priorityEnum.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = priorityColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    if (scheduleText.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (task.reminderEnabled && !task.completed) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = stringResource(R.string.cd_reminder_active),
                                    tint = AmberPreview,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = scheduleText,
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberPreview
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = onEdit,
                modifier = Modifier.testTag("edit_task_${task.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "${stringResource(R.string.cd_edit_task)} ${task.title}",
                    tint = CyanGlow
                )
            }

            IconButton(
                onClick = onRequestDelete,
                modifier = Modifier.testTag("delete_task_${task.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "${stringResource(R.string.cd_delete_task)} ${task.title}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TaskEditorDialog(
    dialogTitle: String,
    initialTask: FirestoreTask?,
    hasNotificationPermission: Boolean,
    onRequestNotificationPermission: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        description: String,
        priority: SmartTaskPriority,
        dueDate: String?,
        dueTime: String?,
        reminderEnabled: Boolean
    ) -> Unit
) {
    var title by remember { mutableStateOf(initialTask?.title.orEmpty()) }
    var description by remember { mutableStateOf(initialTask?.description.orEmpty()) }
    var dueDate by remember { mutableStateOf(initialTask?.dueDate.orEmpty()) }
    var dueTime by remember { mutableStateOf(initialTask?.dueTime.orEmpty()) }
    var priority by remember { mutableStateOf(initialTask?.priorityEnum() ?: SmartTaskPriority.MEDIUM) }
    var reminderEnabled by remember { mutableStateOf(initialTask?.reminderEnabled ?: false) }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val scheduleValidation = remember(dueDate, dueTime, reminderEnabled) {
        TaskScheduleUtils.validateAndResolveSchedule(
            rawDate = dueDate,
            rawTime = dueTime,
            wantsReminder = reminderEnabled
        )
    }
    val scheduleError = (scheduleValidation as? ScheduleValidationResult.Invalid)?.errorMessage
    val canSave = title.isNotBlank() && scheduleValidation is ScheduleValidationResult.Valid

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MidnightSurface,
        title = { Text(dialogTitle) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= FirestoreTask.MAX_TITLE_LENGTH) title = it },
                    label = { Text("Task title *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("task_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { if (it.length <= FirestoreTask.MAX_DESCRIPTION_LENGTH) description = it },
                    label = { Text("Description (optional)") },
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("task_description_input")
                )

                Text(
                    text = "Priority",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyanGlow
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmartTaskPriority.entries.forEach { option ->
                        FilterChip(
                            selected = priority == option,
                            onClick = { priority = option },
                            label = { Text(option.label) },
                            modifier = Modifier.testTag("priority_chip_${option.label.lowercase()}")
                        )
                    }
                }

                Text(
                    text = "Schedule Date & Time",
                    style = MaterialTheme.typography.labelMedium,
                    color = CyanGlow
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = dueDate,
                        onValueChange = { dueDate = it },
                        label = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = { showDatePicker = true }) {
                                Icon(
                                    imageVector = Icons.Default.CalendarToday,
                                    contentDescription = "Choose date",
                                    tint = ElectricCyan
                                )
                            }
                        },
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("task_date_input")
                    )
                    OutlinedTextField(
                        value = dueTime,
                        onValueChange = { dueTime = it },
                        label = { Text("HH:mm") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(onClick = { showTimePicker = true }) {
                                Icon(
                                    imageVector = Icons.Default.AccessTime,
                                    contentDescription = "Choose time",
                                    tint = ElectricCyan
                                )
                            }
                        },
                        modifier = Modifier
                            .weight(0.95f)
                            .testTag("task_time_input")
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = dueDate == TaskScheduleUtils.todayDateString(),
                        onClick = { dueDate = TaskScheduleUtils.todayDateString() },
                        label = { Text("Today") }
                    )
                    FilterChip(
                        selected = dueDate == TaskScheduleUtils.tomorrowDateString(),
                        onClick = { dueDate = TaskScheduleUtils.tomorrowDateString() },
                        label = { Text("Tomorrow") }
                    )
                    if (dueDate.isNotBlank() || dueTime.isNotBlank()) {
                        TextButton(
                            onClick = {
                                dueDate = ""
                                dueTime = ""
                                reminderEnabled = false
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Clear")
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Schedule Reminder Alert",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (hasNotificationPermission) {
                                "Triggers a notification via WorkManager"
                            } else {
                                "Notification permission will be requested"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = reminderEnabled,
                        onCheckedChange = { enabled ->
                            reminderEnabled = enabled
                            if (enabled && dueDate.isBlank()) {
                                dueDate = TaskScheduleUtils.todayDateString()
                            }
                            if (enabled && dueTime.isBlank()) {
                                dueTime = nextHourTimeString()
                            }
                            if (enabled && !hasNotificationPermission) {
                                onRequestNotificationPermission()
                            }
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = VoidBlack,
                            checkedTrackColor = ElectricCyan
                        ),
                        modifier = Modifier.testTag("task_reminder_switch")
                    )
                }

                if (scheduleError != null) {
                    Text(
                        text = scheduleError,
                        style = MaterialTheme.typography.bodySmall,
                        color = CrimsonAlert
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val valid = scheduleValidation as? ScheduleValidationResult.Valid ?: return@Button
                    onConfirm(
                        title.trim(),
                        description.trim(),
                        priority,
                        valid.dueDate.ifBlank { null },
                        valid.dueTime.ifBlank { null },
                        valid.reminderEnabled
                    )
                },
                enabled = canSave,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("save_task_button"),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = VoidBlack)
            ) {
                Text("Save Task")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Cancel")
            }
        }
    )

    if (showDatePicker) {
        val initialUtcMillis = remember(dueDate) {
            val parsed = TaskScheduleUtils.parseStrictDate(dueDate)
            if (parsed != null) {
                TaskScheduleUtils.toEpochMillis(parsed, 0 to 0, TimeZone.getTimeZone("UTC"))
            } else {
                System.currentTimeMillis()
            }
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                                timeZone = TimeZone.getTimeZone("UTC")
                            }
                            dueDate = fmt.format(Date(millis))
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("OK", color = ElectricCyan)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDatePicker = false },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val initialTime = remember(dueTime) {
            TaskScheduleUtils.parseStrictTime(dueTime) ?: (9 to 0)
        }
        val timePickerState = rememberTimePickerState(
            initialHour = initialTime.first,
            initialMinute = initialTime.second,
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            containerColor = MidnightSurface,
            title = { Text("Select Reminder Time") },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        dueTime = TaskScheduleUtils.formatTime24(timePickerState.hour, timePickerState.minute)
                        showTimePicker = false
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("OK", color = ElectricCyan)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showTimePicker = false },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

private fun nextHourTimeString(): String {
    val cal = Calendar.getInstance().apply {
        add(Calendar.HOUR_OF_DAY, 1)
        set(Calendar.MINUTE, 0)
    }
    return TaskScheduleUtils.formatTime24(
        cal.get(Calendar.HOUR_OF_DAY),
        cal.get(Calendar.MINUTE)
    )
}
