package com.example

import com.example.ai.FirestoreTaskToolExecutor
import com.example.ai.TaskAgentTools
import com.example.ai.TaskLookupHelper
import com.example.ai.TaskToolSideEffect
import com.example.data.repository.TaskStore
import com.example.data.task.FirestoreTask
import com.example.data.task.ScheduleValidationResult
import com.example.data.task.SmartTaskPriority
import com.example.data.task.TaskScheduleUtils
import com.example.notifications.ReminderScheduleOutcome
import com.example.notifications.ReminderScheduling
import com.google.firebase.ai.type.FunctionCallPart
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class TaskManagerTests {

    private class FakeTaskStore : TaskStore {
        val tasks = linkedMapOf<String, FirestoreTask>()
        private var counter = 1

        override suspend fun createTask(
            title: String,
            description: String,
            priority: SmartTaskPriority,
            dueDate: String?,
            dueTime: String?,
            reminderEnabled: Boolean
        ): Result<FirestoreTask> {
            val cleanedTitle = title.trim().take(FirestoreTask.MAX_TITLE_LENGTH)
            if (cleanedTitle.isEmpty()) {
                return Result.failure(IllegalArgumentException("Task title cannot be empty."))
            }
            val validation = TaskScheduleUtils.validateAndResolveSchedule(dueDate, dueTime, reminderEnabled)
            if (validation is ScheduleValidationResult.Invalid) {
                return Result.failure(IllegalArgumentException(validation.errorMessage))
            }
            val valid = validation as ScheduleValidationResult.Valid
            val id = "task_${counter++}"
            val task = FirestoreTask(
                id = id,
                userId = "test_user",
                title = cleanedTitle,
                description = description.trim(),
                priority = priority.label,
                dueDate = valid.dueDate,
                dueTime = valid.dueTime,
                dueAtMillis = valid.dueAtMillis,
                reminderEnabled = valid.reminderEnabled,
                completed = false
            )
            tasks[id] = task
            return Result.success(task)
        }

        override suspend fun updateTask(
            existing: FirestoreTask,
            title: String,
            description: String,
            priority: SmartTaskPriority,
            dueDate: String?,
            dueTime: String?,
            reminderEnabled: Boolean,
            completed: Boolean
        ): Result<FirestoreTask> {
            val validation = TaskScheduleUtils.validateAndResolveSchedule(
                dueDate,
                dueTime,
                reminderEnabled && !completed
            )
            if (validation is ScheduleValidationResult.Invalid) {
                return Result.failure(IllegalArgumentException(validation.errorMessage))
            }
            val valid = validation as ScheduleValidationResult.Valid
            val updated = existing.copy(
                title = title.trim(),
                description = description.trim(),
                priority = priority.label,
                dueDate = valid.dueDate,
                dueTime = valid.dueTime,
                dueAtMillis = valid.dueAtMillis,
                reminderEnabled = reminderEnabled,
                completed = completed
            )
            tasks[existing.id] = updated
            return Result.success(updated)
        }

        override suspend fun setTaskCompleted(taskId: String, completed: Boolean): Result<Unit> {
            val current = tasks[taskId] ?: return Result.failure(IllegalArgumentException("Not found"))
            tasks[taskId] = current.copy(completed = completed)
            return Result.success(Unit)
        }

        override suspend fun deleteTask(taskId: String): Result<Unit> {
            tasks.remove(taskId) ?: return Result.failure(IllegalArgumentException("Not found"))
            return Result.success(Unit)
        }
    }

    private class FakeReminderScheduler(
        private val permissionGranted: Boolean = true
    ) : ReminderScheduling {
        val scheduledTaskIds = mutableListOf<String>()
        val cancelledTaskIds = mutableListOf<String>()

        override fun hasNotificationPermission(): Boolean = permissionGranted

        override fun scheduleReminder(task: FirestoreTask): ReminderScheduleOutcome {
            if (!task.reminderEnabled || task.completed) {
                cancelReminder(task.id)
                return ReminderScheduleOutcome.DisabledOrCompleted
            }
            val delay = TaskScheduleUtils.computeReminderDelayMs(task.dueAtMillis)
            if (delay == null) {
                cancelReminder(task.id)
                return ReminderScheduleOutcome.PastDueTime
            }
            scheduledTaskIds.add(task.id)
            return if (permissionGranted) {
                ReminderScheduleOutcome.Scheduled(task.dueAtMillis, delay)
            } else {
                ReminderScheduleOutcome.PermissionMissing(task.dueAtMillis)
            }
        }

        override fun cancelReminder(taskId: String) {
            cancelledTaskIds.add(taskId)
        }
    }

    @Test
    fun priorityParsingSupportsEnglishHindiAndFallback() {
        assertEquals(SmartTaskPriority.HIGH, SmartTaskPriority.fromRaw("High"))
        assertEquals(SmartTaskPriority.HIGH, SmartTaskPriority.fromRaw("उच्च"))
        assertEquals(SmartTaskPriority.LOW, SmartTaskPriority.fromRaw("low"))
        assertEquals(SmartTaskPriority.LOW, SmartTaskPriority.fromRaw("कम"))
        assertEquals(SmartTaskPriority.MEDIUM, SmartTaskPriority.fromRaw("Normal"))
        assertEquals(SmartTaskPriority.MEDIUM, SmartTaskPriority.fromRaw("मध्यम"))
        assertEquals(SmartTaskPriority.MEDIUM, SmartTaskPriority.fromRaw(null))
    }

    @Test
    fun strictDateAndTimeParsingRejectsInvalidCalendarInputs() {
        val tz = TimeZone.getTimeZone("UTC")
        assertNotNull(TaskScheduleUtils.parseStrictDate("2028-02-29", tz))
        assertNull(TaskScheduleUtils.parseStrictDate("2026-02-30", tz))
        assertNull(TaskScheduleUtils.parseStrictDate("2025-02-29", tz))
        assertNull(TaskScheduleUtils.parseStrictDate("2026-13-01", tz))
        assertNull(TaskScheduleUtils.parseStrictDate("tomorrow", tz))

        assertEquals(9 to 30, TaskScheduleUtils.parseStrictTime("09:30"))
        assertEquals(23 to 59, TaskScheduleUtils.parseStrictTime("23:59"))
        assertNull(TaskScheduleUtils.parseStrictTime("24:00"))
        assertNull(TaskScheduleUtils.parseStrictTime("12:75"))
        assertNull(TaskScheduleUtils.parseStrictTime("5 PM"))
    }

    @Test
    fun scheduleValidationHandlesMissingInfoPastTimesAndTimeOnlyInference() {
        val tz = TimeZone.getTimeZone("UTC")
        val cal = Calendar.getInstance(tz).apply {
            clear()
            set(2026, Calendar.JUNE, 15, 10, 0, 0)
        }
        val fixedNow = cal.timeInMillis

        // Reminder enabled with no date/time is invalid
        val missingSchedule = TaskScheduleUtils.validateAndResolveSchedule(
            rawDate = null,
            rawTime = null,
            wantsReminder = true,
            nowMillis = fixedNow,
            timeZone = tz
        )
        assertTrue(missingSchedule is ScheduleValidationResult.Invalid)

        // Past reminder is rejected
        val pastReminder = TaskScheduleUtils.validateAndResolveSchedule(
            rawDate = "2026-06-15",
            rawTime = "08:30",
            wantsReminder = true,
            nowMillis = fixedNow,
            timeZone = tz
        )
        assertTrue(pastReminder is ScheduleValidationResult.Invalid)

        // Future time without date resolves to today
        val laterToday = TaskScheduleUtils.validateAndResolveSchedule(
            rawDate = null,
            rawTime = "18:00",
            wantsReminder = true,
            nowMillis = fixedNow,
            timeZone = tz
        ) as ScheduleValidationResult.Valid
        assertEquals("2026-06-15", laterToday.dueDate)
        assertEquals("18:00", laterToday.dueTime)
        assertTrue(laterToday.dueAtMillis > fixedNow)

        // Earlier time without date rolls over to tomorrow
        val nextDay = TaskScheduleUtils.validateAndResolveSchedule(
            rawDate = null,
            rawTime = "07:30",
            wantsReminder = true,
            nowMillis = fixedNow,
            timeZone = tz
        ) as ScheduleValidationResult.Valid
        assertEquals("2026-06-16", nextDay.dueDate)
        assertEquals("07:30", nextDay.dueTime)

        // Reminder delay computation
        assertNull(TaskScheduleUtils.computeReminderDelayMs(fixedNow - 1000, fixedNow))
        assertEquals(60_000L, TaskScheduleUtils.computeReminderDelayMs(fixedNow + 60_000L, fixedNow))
    }

    @Test
    fun taskLookupDetectsExactPartialAndAmbiguousMatches() {
        val t1 = FirestoreTask(id = "1", title = "Call Mom")
        val t2 = FirestoreTask(id = "2", title = "Call Doctor")
        val t3 = FirestoreTask(id = "3", title = "Submit Tax Report")

        val exact = TaskLookupHelper.resolveTask(listOf(t1, t2, t3), null, "call mom")
        assertTrue(exact is TaskLookupHelper.LookupResult.Found)
        assertEquals("1", (exact as TaskLookupHelper.LookupResult.Found).task.id)

        val ambiguous = TaskLookupHelper.resolveTask(listOf(t1, t2, t3), null, "Call")
        assertTrue(ambiguous is TaskLookupHelper.LookupResult.Ambiguous)
        assertEquals(2, (ambiguous as TaskLookupHelper.LookupResult.Ambiguous).candidates.size)

        val byId = TaskLookupHelper.resolveTask(listOf(t1, t2, t3), "3", "ignored")
        assertEquals("3", (byId as TaskLookupHelper.LookupResult.Found).task.id)

        val missing = TaskLookupHelper.resolveTask(listOf(t1, t2, t3), null, "Buy groceries")
        assertTrue(missing is TaskLookupHelper.LookupResult.NotFound)
    }

    @Test
    fun agentToolExecutorRunsFullTaskLifecycleCreateEditCompleteReminderAndDeleteConfirmation() = runBlocking {
        val store = FakeTaskStore()
        val scheduler = FakeReminderScheduler(permissionGranted = true)
        val sideEffects = mutableListOf<TaskToolSideEffect>()
        val executor = FirestoreTaskToolExecutor(store, scheduler) { sideEffects.add(it) }

        val futureDate = TaskScheduleUtils.tomorrowDateString()

        // 1. Missing title returns missing_information without mutating store
        val missingTitleResp = executor.execute(
            call = FunctionCallPart(
                name = TaskAgentTools.FN_CREATE_TASK,
                args = mapOf("title" to JsonPrimitive("   "))
            ),
            currentTasks = store.tasks.values.toList()
        )
        assertEquals("missing_information", missingTitleResp.response["status"]?.jsonPrimitive?.content)
        assertTrue(store.tasks.isEmpty())

        // 2. Invalid date returns validation_error
        val badDateResp = executor.execute(
            call = FunctionCallPart(
                name = TaskAgentTools.FN_CREATE_TASK,
                args = mapOf(
                    "title" to JsonPrimitive("Doctor appointment"),
                    "dueDate" to JsonPrimitive("2026-02-30"),
                    "dueTime" to JsonPrimitive("10:00")
                )
            ),
            currentTasks = store.tasks.values.toList()
        )
        assertEquals("validation_error", badDateResp.response["status"]?.jsonPrimitive?.content)

        // 3. Create task with priority & reminder schedules WorkManager work
        val createResp = executor.execute(
            call = FunctionCallPart(
                name = TaskAgentTools.FN_CREATE_TASK,
                args = mapOf(
                    "title" to JsonPrimitive("Submit AI Project"),
                    "description" to JsonPrimitive("Upload APK and slides"),
                    "priority" to JsonPrimitive("High"),
                    "dueDate" to JsonPrimitive(futureDate),
                    "dueTime" to JsonPrimitive("16:30"),
                    "reminderEnabled" to JsonPrimitive(true)
                )
            ),
            currentTasks = store.tasks.values.toList()
        )
        assertEquals("success", createResp.response["status"]?.jsonPrimitive?.content)
        assertEquals("scheduled", createResp.response["reminderStatus"]?.jsonPrimitive?.content)
        val taskId = createResp.response["taskId"]?.jsonPrimitive?.content!!
        assertEquals(listOf(taskId), scheduler.scheduledTaskIds)

        // 4. List tasks returns created task
        val listResp = executor.execute(
            call = FunctionCallPart(
                name = TaskAgentTools.FN_LIST_TASKS,
                args = mapOf("filter" to JsonPrimitive("active"))
            ),
            currentTasks = store.tasks.values.toList()
        )
        assertEquals(1, listResp.response["count"]?.jsonPrimitive?.intOrNull)
        assertEquals(
            "Submit AI Project",
            listResp.response["tasks"]?.jsonArray?.first()?.jsonObject?.get("title")?.jsonPrimitive?.content
        )

        // 5. Update task changes title & priority and reschedules reminder
        val updateResp = executor.execute(
            call = FunctionCallPart(
                name = TaskAgentTools.FN_UPDATE_TASK,
                args = mapOf(
                    "searchTitle" to JsonPrimitive("AI Project"),
                    "newTitle" to JsonPrimitive("Submit Final AI Project"),
                    "priority" to JsonPrimitive("Medium"),
                    "dueTime" to JsonPrimitive("18:00")
                )
            ),
            currentTasks = store.tasks.values.toList()
        )
        assertEquals("success", updateResp.response["status"]?.jsonPrimitive?.content)
        assertEquals("Submit Final AI Project", store.tasks[taskId]?.title)
        assertEquals("Medium", store.tasks[taskId]?.priority)
        assertEquals(2, scheduler.scheduledTaskIds.size)

        // 6. Request delete triggers confirmation side-effect and DOES NOT delete immediately
        val deleteReqResp = executor.execute(
            call = FunctionCallPart(
                name = TaskAgentTools.FN_REQUEST_DELETE_TASK,
                args = mapOf("searchTitle" to JsonPrimitive("Final AI Project"))
            ),
            currentTasks = store.tasks.values.toList()
        )
        assertEquals("confirmation_required", deleteReqResp.response["status"]?.jsonPrimitive?.content)
        assertNotNull(store.tasks[taskId])
        val confirmPrompt = sideEffects.filterIsInstance<TaskToolSideEffect.DeleteConfirmationRequested>().single()
        assertEquals(taskId, confirmPrompt.confirmation.taskId)

        // 7. Complete task marks completed and cancels WorkManager reminder
        val completeResp = executor.execute(
            call = FunctionCallPart(
                name = TaskAgentTools.FN_COMPLETE_TASK,
                args = mapOf(
                    "taskId" to JsonPrimitive(taskId),
                    "completed" to JsonPrimitive(true)
                )
            ),
            currentTasks = store.tasks.values.toList()
        )
        assertEquals("success", completeResp.response["status"]?.jsonPrimitive?.content)
        assertEquals(true, completeResp.response["completed"]?.jsonPrimitive?.booleanOrNull)
        assertTrue(store.tasks[taskId]?.completed == true)
        assertTrue(scheduler.cancelledTaskIds.contains(taskId))
    }

    @Test
    fun missingNotificationPermissionEmitsSideEffectWhenReminderCreated() = runBlocking {
        val store = FakeTaskStore()
        val scheduler = FakeReminderScheduler(permissionGranted = false)
        val sideEffects = mutableListOf<TaskToolSideEffect>()
        val executor = FirestoreTaskToolExecutor(store, scheduler) { sideEffects.add(it) }

        val resp = executor.execute(
            call = FunctionCallPart(
                name = TaskAgentTools.FN_CREATE_TASK,
                args = mapOf(
                    "title" to JsonPrimitive("सुबह की सैर"),
                    "priority" to JsonPrimitive("Low"),
                    "dueDate" to JsonPrimitive(TaskScheduleUtils.tomorrowDateString()),
                    "dueTime" to JsonPrimitive("06:30"),
                    "reminderEnabled" to JsonPrimitive(true)
                )
            ),
            currentTasks = emptyList()
        )
        assertEquals("success", resp.response["status"]?.jsonPrimitive?.content)
        assertEquals("permission_needed", resp.response["reminderStatus"]?.jsonPrimitive?.content)
        assertFalse(store.tasks.isEmpty())
        assertTrue(sideEffects.contains(TaskToolSideEffect.NotificationPermissionRequired))
    }
}
