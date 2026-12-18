package com.example.ai

import com.example.data.repository.TaskStore
import com.example.data.task.FirestoreTask
import com.example.data.task.PendingTaskDeleteConfirmation
import com.example.data.task.ScheduleValidationResult
import com.example.data.task.SmartTaskPriority
import com.example.data.task.TaskScheduleUtils
import com.example.notifications.ReminderScheduleOutcome
import com.example.notifications.ReminderScheduling
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionResponsePart
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

sealed interface TaskToolSideEffect {
    data class TaskChanged(val message: String) : TaskToolSideEffect
    data class DeleteConfirmationRequested(val confirmation: PendingTaskDeleteConfirmation) : TaskToolSideEffect
    data object NotificationPermissionRequired : TaskToolSideEffect
}

interface TaskToolExecutor {
    suspend fun execute(
        call: FunctionCallPart,
        currentTasks: List<FirestoreTask>
    ): FunctionResponsePart
}

object TaskLookupHelper {
    sealed interface LookupResult {
        data class Found(val task: FirestoreTask) : LookupResult
        data object NotFound : LookupResult
        data class Ambiguous(val candidates: List<FirestoreTask>) : LookupResult
    }

    fun resolveTask(
        tasks: List<FirestoreTask>,
        taskId: String?,
        searchTitle: String?
    ): LookupResult {
        val cleanId = taskId?.trim().orEmpty()
        if (cleanId.isNotEmpty()) {
            val byId = tasks.firstOrNull { it.id == cleanId }
            if (byId != null) return LookupResult.Found(byId)
        }

        val query = searchTitle?.trim().orEmpty()
        if (query.isEmpty()) return LookupResult.NotFound

        val exactMatches = tasks.filter { it.title.equals(query, ignoreCase = true) }
        if (exactMatches.size == 1) return LookupResult.Found(exactMatches.first())

        val partialMatches = tasks.filter {
            it.title.contains(query, ignoreCase = true) ||
                query.contains(it.title, ignoreCase = true)
        }
        return when {
            partialMatches.size == 1 -> LookupResult.Found(partialMatches.first())
            partialMatches.size > 1 -> LookupResult.Ambiguous(partialMatches.take(5))
            else -> LookupResult.NotFound
        }
    }
}

class FirestoreTaskToolExecutor(
    private val taskRepository: TaskStore,
    private val reminderScheduler: ReminderScheduling,
    private val onSideEffect: (TaskToolSideEffect) -> Unit
) : TaskToolExecutor {

    // Tracks tasks mutated during this chat session so chained tool calls see fresh data immediately
    private val sessionTasksOverlay = mutableMapOf<String, FirestoreTask>()

    override suspend fun execute(
        call: FunctionCallPart,
        currentTasks: List<FirestoreTask>
    ): FunctionResponsePart {
        val mergedTasks = mergeTasks(currentTasks)
        val resultJson: JsonObject = when (call.name) {
            TaskAgentTools.FN_CREATE_TASK -> handleCreateTask(call.args)
            TaskAgentTools.FN_LIST_TASKS -> handleListTasks(call.args, mergedTasks)
            TaskAgentTools.FN_UPDATE_TASK -> handleUpdateTask(call.args, mergedTasks)
            TaskAgentTools.FN_COMPLETE_TASK -> handleCompleteTask(call.args, mergedTasks)
            TaskAgentTools.FN_REQUEST_DELETE_TASK -> handleRequestDeleteTask(call.args, mergedTasks)
            else -> buildJsonObject {
                put("status", "error")
                put("message", "Unknown task tool '${call.name}'.")
            }
        }
        return FunctionResponsePart(
            name = call.name,
            response = resultJson,
            id = call.id
        )
    }

    private fun mergeTasks(currentTasks: List<FirestoreTask>): List<FirestoreTask> {
        val map = currentTasks.associateBy { it.id }.toMutableMap()
        sessionTasksOverlay.forEach { (id, task) -> map[id] = task }
        return map.values.toList()
    }

    private suspend fun handleCreateTask(args: Map<String, JsonElement>): JsonObject {
        val title = args.stringArg("title")?.trim().orEmpty()
        if (title.isEmpty()) {
            return buildJsonObject {
                put("status", "missing_information")
                put("missingField", "title")
                put("message", "Task title is required. Ask the user what task they want to create.")
            }
        }

        val description = args.stringArg("description").orEmpty()
        val dueDate = args.stringArg("dueDate")
        val dueTime = args.stringArg("dueTime")
        val priority = SmartTaskPriority.fromRaw(args.stringArg("priority"))
        val hasScheduleInput = !dueDate.isNullOrBlank() || !dueTime.isNullOrBlank()
        val reminderRequested = args.boolArg("reminderEnabled") ?: hasScheduleInput

        // Validate schedule first to catch invalid dates or past reminder times cleanly
        val validation = TaskScheduleUtils.validateAndResolveSchedule(
            rawDate = dueDate,
            rawTime = dueTime,
            wantsReminder = reminderRequested
        )
        if (validation is ScheduleValidationResult.Invalid) {
            return buildJsonObject {
                put("status", "validation_error")
                put("message", validation.errorMessage)
            }
        }

        val createResult = taskRepository.createTask(
            title = title,
            description = description,
            priority = priority,
            dueDate = dueDate,
            dueTime = dueTime,
            reminderEnabled = reminderRequested
        )

        return createResult.fold(
            onSuccess = { created ->
                sessionTasksOverlay[created.id] = created
                val reminderStatus = when (val outcome = reminderScheduler.scheduleReminder(created)) {
                    is ReminderScheduleOutcome.Scheduled -> "scheduled"
                    is ReminderScheduleOutcome.PermissionMissing -> {
                        onSideEffect(TaskToolSideEffect.NotificationPermissionRequired)
                        "permission_needed"
                    }
                    ReminderScheduleOutcome.DisabledOrCompleted -> "not_scheduled"
                    ReminderScheduleOutcome.PastDueTime -> "past_due_time"
                }
                onSideEffect(TaskToolSideEffect.TaskChanged("Task added: ${created.title}"))
                buildJsonObject {
                    put("status", "success")
                    put("taskId", created.id)
                    put("title", created.title)
                    put("description", created.description)
                    put("priority", created.priority)
                    put("dueDate", created.dueDate)
                    put("dueTime", created.dueTime)
                    put("scheduleLabel", created.scheduleDisplayLabel())
                    put("reminderEnabled", created.reminderEnabled)
                    put("reminderStatus", reminderStatus)
                }
            },
            onFailure = { error ->
                buildJsonObject {
                    put("status", "error")
                    put("message", error.localizedMessage ?: "Failed to create task in Firestore.")
                }
            }
        )
    }

    private fun handleListTasks(
        args: Map<String, JsonElement>,
        tasks: List<FirestoreTask>
    ): JsonObject {
        val filter = args.stringArg("filter")?.lowercase() ?: "active"
        val priorityFilter = args.stringArg("priority")?.takeIf { it.isNotBlank() }
            ?.let { SmartTaskPriority.fromRaw(it) }

        val filtered = tasks.filter { task ->
            val matchesCompletion = when (filter) {
                "all" -> true
                "completed" -> task.completed
                else -> !task.completed
            }
            val matchesPriority = priorityFilter == null || task.priorityEnum() == priorityFilter
            matchesCompletion && matchesPriority
        }

        return buildJsonObject {
            put("status", "success")
            put("count", filtered.size)
            put(
                "tasks",
                buildJsonArray {
                    filtered.take(25).forEach { task ->
                        add(
                            buildJsonObject {
                                put("id", task.id)
                                put("title", task.title)
                                put("description", task.description)
                                put("priority", task.priority)
                                put("dueDate", task.dueDate)
                                put("dueTime", task.dueTime)
                                put("scheduleLabel", task.scheduleDisplayLabel())
                                put("reminderEnabled", task.reminderEnabled)
                                put("completed", task.completed)
                            }
                        )
                    }
                }
            )
        }
    }

    private suspend fun handleUpdateTask(
        args: Map<String, JsonElement>,
        tasks: List<FirestoreTask>
    ): JsonObject {
        val taskId = args.stringArg("taskId")
        val searchTitle = args.stringArg("searchTitle")
        if (taskId.isNullOrBlank() && searchTitle.isNullOrBlank()) {
            return buildJsonObject {
                put("status", "missing_information")
                put("missingField", "taskIdentifier")
                put("message", "Specify which task to edit by title or ID.")
            }
        }

        return when (val lookup = TaskLookupHelper.resolveTask(tasks, taskId, searchTitle)) {
            TaskLookupHelper.LookupResult.NotFound -> buildJsonObject {
                put("status", "not_found")
                put("message", "Could not find a matching task.")
            }
            is TaskLookupHelper.LookupResult.Ambiguous -> buildJsonObject {
                put("status", "ambiguous_match")
                put("message", "Multiple tasks matched. Ask the user to clarify which one.")
                put(
                    "candidates",
                    buildJsonArray {
                        lookup.candidates.forEach {
                            add(buildJsonObject {
                                put("id", it.id)
                                put("title", it.title)
                                put("priority", it.priority)
                                put("scheduleLabel", it.scheduleDisplayLabel())
                            })
                        }
                    }
                )
            }
            is TaskLookupHelper.LookupResult.Found -> {
                val existing = lookup.task
                val updatedTitle = args.stringArg("newTitle")?.trim().takeUnless { it.isNullOrEmpty() }
                    ?: existing.title
                val updatedDesc = args.stringArg("newDescription") ?: existing.description
                val updatedDate = if (args.containsKey("dueDate")) args.stringArg("dueDate").orEmpty() else existing.dueDate
                val updatedTime = if (args.containsKey("dueTime")) args.stringArg("dueTime").orEmpty() else existing.dueTime
                val updatedPriority = args.stringArg("priority")
                    ?.takeIf { it.isNotBlank() }
                    ?.let { SmartTaskPriority.fromRaw(it) }
                    ?: existing.priorityEnum()
                val updatedReminder = args.boolArg("reminderEnabled")
                    ?: if ((args.containsKey("dueDate") || args.containsKey("dueTime")) &&
                        (updatedDate.isNotBlank() || updatedTime.isNotBlank())
                    ) {
                        true
                    } else {
                        existing.reminderEnabled
                    }

                val updateResult = taskRepository.updateTask(
                    existing = existing,
                    title = updatedTitle,
                    description = updatedDesc,
                    priority = updatedPriority,
                    dueDate = updatedDate,
                    dueTime = updatedTime,
                    reminderEnabled = updatedReminder,
                    completed = existing.completed
                )
                updateResult.fold(
                    onSuccess = { updated ->
                        sessionTasksOverlay[updated.id] = updated
                        val outcome = reminderScheduler.scheduleReminder(updated)
                        if (outcome is ReminderScheduleOutcome.PermissionMissing) {
                            onSideEffect(TaskToolSideEffect.NotificationPermissionRequired)
                        }
                        onSideEffect(TaskToolSideEffect.TaskChanged("Task updated: ${updated.title}"))
                        buildJsonObject {
                            put("status", "success")
                            put("taskId", updated.id)
                            put("title", updated.title)
                            put("priority", updated.priority)
                            put("scheduleLabel", updated.scheduleDisplayLabel())
                            put("reminderEnabled", updated.reminderEnabled)
                        }
                    },
                    onFailure = { error ->
                        buildJsonObject {
                            put("status", "validation_error")
                            put("message", error.localizedMessage ?: "Failed to update task.")
                        }
                    }
                )
            }
        }
    }

    private suspend fun handleCompleteTask(
        args: Map<String, JsonElement>,
        tasks: List<FirestoreTask>
    ): JsonObject {
        val taskId = args.stringArg("taskId")
        val searchTitle = args.stringArg("searchTitle")
        if (taskId.isNullOrBlank() && searchTitle.isNullOrBlank()) {
            return buildJsonObject {
                put("status", "missing_information")
                put("missingField", "taskIdentifier")
                put("message", "Ask which task to mark as complete.")
            }
        }

        val completed = args.boolArg("completed") ?: true
        return when (val lookup = TaskLookupHelper.resolveTask(tasks, taskId, searchTitle)) {
            TaskLookupHelper.LookupResult.NotFound -> buildJsonObject {
                put("status", "not_found")
                put("message", "No matching task found.")
            }
            is TaskLookupHelper.LookupResult.Ambiguous -> buildJsonObject {
                put("status", "ambiguous_match")
                put("message", "Multiple tasks matched. Ask the user to clarify.")
                put(
                    "candidates",
                    buildJsonArray {
                        lookup.candidates.forEach {
                            add(buildJsonObject {
                                put("id", it.id)
                                put("title", it.title)
                            })
                        }
                    }
                )
            }
            is TaskLookupHelper.LookupResult.Found -> {
                val target = lookup.task
                val result = taskRepository.setTaskCompleted(target.id, completed)
                result.fold(
                    onSuccess = {
                        val updated = target.copy(completed = completed)
                        sessionTasksOverlay[updated.id] = updated
                        if (completed) {
                            reminderScheduler.cancelReminder(updated.id)
                        } else {
                            reminderScheduler.scheduleReminder(updated)
                        }
                        onSideEffect(
                            TaskToolSideEffect.TaskChanged(
                                if (completed) "Completed: ${updated.title}" else "Reopened: ${updated.title}"
                            )
                        )
                        buildJsonObject {
                            put("status", "success")
                            put("taskId", updated.id)
                            put("title", updated.title)
                            put("completed", completed)
                        }
                    },
                    onFailure = { err ->
                        buildJsonObject {
                            put("status", "error")
                            put("message", err.localizedMessage ?: "Failed to update completion state.")
                        }
                    }
                )
            }
        }
    }

    private fun handleRequestDeleteTask(
        args: Map<String, JsonElement>,
        tasks: List<FirestoreTask>
    ): JsonObject {
        val taskId = args.stringArg("taskId")
        val searchTitle = args.stringArg("searchTitle")
        if (taskId.isNullOrBlank() && searchTitle.isNullOrBlank()) {
            return buildJsonObject {
                put("status", "missing_information")
                put("missingField", "taskIdentifier")
                put("message", "Ask which task the user wants to delete.")
            }
        }

        return when (val lookup = TaskLookupHelper.resolveTask(tasks, taskId, searchTitle)) {
            TaskLookupHelper.LookupResult.NotFound -> buildJsonObject {
                put("status", "not_found")
                put("message", "No matching task found to delete.")
            }
            is TaskLookupHelper.LookupResult.Ambiguous -> buildJsonObject {
                put("status", "ambiguous_match")
                put("message", "Multiple tasks matched. Ask the user which exact task they want to delete.")
                put(
                    "candidates",
                    buildJsonArray {
                        lookup.candidates.forEach {
                            add(buildJsonObject {
                                put("id", it.id)
                                put("title", it.title)
                                put("scheduleLabel", it.scheduleDisplayLabel())
                            })
                        }
                    }
                )
            }
            is TaskLookupHelper.LookupResult.Found -> {
                val target = lookup.task
                val confirmation = PendingTaskDeleteConfirmation(
                    taskId = target.id,
                    title = target.title,
                    priority = target.priority,
                    scheduleLabel = target.scheduleDisplayLabel()
                )
                onSideEffect(TaskToolSideEffect.DeleteConfirmationRequested(confirmation))
                buildJsonObject {
                    put("status", "confirmation_required")
                    put("taskId", target.id)
                    put("title", target.title)
                    put("message", "A delete confirmation prompt for '${target.title}' is now shown on screen. Tell the user to confirm deletion before the task is removed.")
                }
            }
        }
    }

    private fun Map<String, JsonElement>.stringArg(key: String): String? {
        val el = this[key] ?: return null
        if (el is JsonNull) return null
        return (el as? JsonPrimitive)?.content
    }

    private fun Map<String, JsonElement>.boolArg(key: String): Boolean? {
        val el = this[key] ?: return null
        if (el is JsonNull) return null
        return (el as? JsonPrimitive)?.booleanOrNull
    }
}
