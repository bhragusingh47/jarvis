package com.example.ai

import com.google.firebase.ai.type.FunctionCallingConfig
import com.google.firebase.ai.type.FunctionDeclaration
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.ToolConfig

object TaskAgentTools {

    const val FN_CREATE_TASK = "create_task"
    const val FN_LIST_TASKS = "list_tasks"
    const val FN_UPDATE_TASK = "update_task"
    const val FN_COMPLETE_TASK = "complete_task"
    const val FN_REQUEST_DELETE_TASK = "request_delete_task"

    private val createTaskDeclaration = FunctionDeclaration(
        name = FN_CREATE_TASK,
        description = "Create a new task for the user in Firestore and optionally schedule a WorkManager reminder notification. Supports English and Hindi inputs.",
        parameters = mapOf(
            "title" to Schema.string(
                description = "Concise, clear task title in the user's language (required). Do not invent a title if the user did not state what the task is."
            ),
            "description" to Schema.string(
                description = "Optional extra details, notes, or checklist context for the task.",
                nullable = true
            ),
            "dueDate" to Schema.string(
                description = "Optional scheduled date in strict YYYY-MM-DD format resolved from the current date in system instructions. Omit if not specified.",
                nullable = true
            ),
            "dueTime" to Schema.string(
                description = "Optional scheduled 24-hour time in HH:mm format (00:00 to 23:59). Omit if not specified.",
                nullable = true
            ),
            "priority" to Schema.enumeration(
                values = listOf("Low", "Medium", "High"),
                description = "Task priority level. Use Medium unless the user specifies Low or High.",
                nullable = true
            ),
            "reminderEnabled" to Schema.boolean(
                description = "Set true when the user asks to be reminded or gives a specific future date/time for a reminder.",
                nullable = true
            )
        ),
        optionalParameters = listOf("description", "dueDate", "dueTime", "priority", "reminderEnabled")
    )

    private val listTasksDeclaration = FunctionDeclaration(
        name = FN_LIST_TASKS,
        description = "Retrieve and inspect the user's real tasks stored in Firestore, optionally filtered by completion status or priority.",
        parameters = mapOf(
            "filter" to Schema.enumeration(
                values = listOf("all", "active", "completed"),
                description = "Filter tasks by completion state. Defaults to active.",
                nullable = true
            ),
            "priority" to Schema.enumeration(
                values = listOf("Low", "Medium", "High"),
                description = "Optional priority filter.",
                nullable = true
            )
        ),
        optionalParameters = listOf("filter", "priority")
    )

    private val updateTaskDeclaration = FunctionDeclaration(
        name = FN_UPDATE_TASK,
        description = "Edit an existing task's title, description, due date, due time, priority, or reminder setting in Firestore.",
        parameters = mapOf(
            "taskId" to Schema.string(
                description = "Exact ID of the task if known from context or list_tasks.",
                nullable = true
            ),
            "searchTitle" to Schema.string(
                description = "Title or keywords to locate the task when taskId is not known.",
                nullable = true
            ),
            "newTitle" to Schema.string(
                description = "Updated task title if changing it.",
                nullable = true
            ),
            "newDescription" to Schema.string(
                description = "Updated task description if changing it.",
                nullable = true
            ),
            "dueDate" to Schema.string(
                description = "Updated due date in YYYY-MM-DD format, or empty string to clear date.",
                nullable = true
            ),
            "dueTime" to Schema.string(
                description = "Updated 24-hour time in HH:mm format, or empty string to clear time.",
                nullable = true
            ),
            "priority" to Schema.enumeration(
                values = listOf("Low", "Medium", "High"),
                description = "Updated task priority.",
                nullable = true
            ),
            "reminderEnabled" to Schema.boolean(
                description = "Enable or disable the reminder notification for this task.",
                nullable = true
            )
        ),
        optionalParameters = listOf(
            "taskId", "searchTitle", "newTitle", "newDescription",
            "dueDate", "dueTime", "priority", "reminderEnabled"
        )
    )

    private val completeTaskDeclaration = FunctionDeclaration(
        name = FN_COMPLETE_TASK,
        description = "Mark an existing task as completed or reopen a completed task in Firestore.",
        parameters = mapOf(
            "taskId" to Schema.string(
                description = "Exact ID of the task if known.",
                nullable = true
            ),
            "searchTitle" to Schema.string(
                description = "Title or keywords of the task to mark complete or active.",
                nullable = true
            ),
            "completed" to Schema.boolean(
                description = "True to mark complete, false to reopen. Defaults to true.",
                nullable = true
            )
        ),
        optionalParameters = listOf("taskId", "searchTitle", "completed")
    )

    private val requestDeleteTaskDeclaration = FunctionDeclaration(
        name = FN_REQUEST_DELETE_TASK,
        description = "Request user confirmation before deleting a task. Always call this when the user asks to delete or remove a task so the confirmation dialog is shown on screen.",
        parameters = mapOf(
            "taskId" to Schema.string(
                description = "Exact ID of the task to delete if known.",
                nullable = true
            ),
            "searchTitle" to Schema.string(
                description = "Title or keywords of the task the user wants to delete.",
                nullable = true
            )
        ),
        optionalParameters = listOf("taskId", "searchTitle")
    )

    val taskManagementTool: Tool by lazy {
        Tool.functionDeclarations(
            listOf(
                createTaskDeclaration,
                listTasksDeclaration,
                updateTaskDeclaration,
                completeTaskDeclaration,
                requestDeleteTaskDeclaration
            )
        )
    }

    val toolConfig: ToolConfig by lazy {
        ToolConfig(functionCallingConfig = FunctionCallingConfig.auto())
    }
}
