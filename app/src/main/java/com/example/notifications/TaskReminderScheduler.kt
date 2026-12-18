package com.example.notifications

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.data.task.FirestoreTask
import com.example.data.task.TaskScheduleUtils
import java.util.concurrent.TimeUnit

sealed interface ReminderScheduleOutcome {
    data class Scheduled(val triggerAtMillis: Long, val delayMillis: Long) : ReminderScheduleOutcome
    data class PermissionMissing(val triggerAtMillis: Long) : ReminderScheduleOutcome
    data object DisabledOrCompleted : ReminderScheduleOutcome
    data object PastDueTime : ReminderScheduleOutcome
}

interface ReminderScheduling {
    fun hasNotificationPermission(): Boolean
    fun scheduleReminder(task: FirestoreTask): ReminderScheduleOutcome
    fun cancelReminder(taskId: String)
}

class TaskReminderScheduler(context: Context) : ReminderScheduling {

    private val appContext = context.applicationContext
    private val workManager: WorkManager by lazy { WorkManager.getInstance(appContext) }

    override fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    override fun scheduleReminder(task: FirestoreTask): ReminderScheduleOutcome {
        if (task.id.isBlank() || !task.reminderEnabled || task.completed) {
            if (task.id.isNotBlank()) {
                cancelReminder(task.id)
            }
            return ReminderScheduleOutcome.DisabledOrCompleted
        }

        val delayMillis = TaskScheduleUtils.computeReminderDelayMs(task.dueAtMillis)
        if (delayMillis == null) {
            cancelReminder(task.id)
            return ReminderScheduleOutcome.PastDueTime
        }

        TaskReminderWorker.ensureNotificationChannel(appContext)

        val inputData = workDataOf(
            TaskReminderWorker.KEY_TASK_ID to task.id,
            TaskReminderWorker.KEY_TASK_TITLE to task.title,
            TaskReminderWorker.KEY_TASK_DESC to task.description,
            TaskReminderWorker.KEY_TASK_PRIORITY to task.priority,
            TaskReminderWorker.KEY_DUE_LABEL to task.scheduleDisplayLabel()
        )

        val workRequest = OneTimeWorkRequestBuilder<TaskReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(inputData)
            .addTag(TAG_TASK_REMINDERS)
            .build()

        workManager.enqueueUniqueWork(
            uniqueWorkName(task.id),
            ExistingWorkPolicy.REPLACE,
            workRequest
        )

        return if (hasNotificationPermission()) {
            ReminderScheduleOutcome.Scheduled(
                triggerAtMillis = task.dueAtMillis,
                delayMillis = delayMillis
            )
        } else {
            ReminderScheduleOutcome.PermissionMissing(triggerAtMillis = task.dueAtMillis)
        }
    }

    override fun cancelReminder(taskId: String) {
        if (taskId.isBlank()) return
        workManager.cancelUniqueWork(uniqueWorkName(taskId))
    }

    fun cancelAllReminders() {
        workManager.cancelAllWorkByTag(TAG_TASK_REMINDERS)
    }

    fun syncReminders(tasks: List<FirestoreTask>) {
        val now = System.currentTimeMillis()
        tasks.forEach { task ->
            if (task.id.isBlank()) return@forEach
            if (task.reminderEnabled && !task.completed && task.dueAtMillis > now) {
                val inputData = workDataOf(
                    TaskReminderWorker.KEY_TASK_ID to task.id,
                    TaskReminderWorker.KEY_TASK_TITLE to task.title,
                    TaskReminderWorker.KEY_TASK_DESC to task.description,
                    TaskReminderWorker.KEY_TASK_PRIORITY to task.priority,
                    TaskReminderWorker.KEY_DUE_LABEL to task.scheduleDisplayLabel(now)
                )
                val delay = task.dueAtMillis - now
                val request = OneTimeWorkRequestBuilder<TaskReminderWorker>()
                    .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                    .setInputData(inputData)
                    .addTag(TAG_TASK_REMINDERS)
                    .build()
                workManager.enqueueUniqueWork(
                    uniqueWorkName(task.id),
                    ExistingWorkPolicy.KEEP,
                    request
                )
            } else {
                workManager.cancelUniqueWork(uniqueWorkName(task.id))
            }
        }
    }

    companion object {
        const val TAG_TASK_REMINDERS = "jarvis_task_reminders"

        fun uniqueWorkName(taskId: String): String = "jarvis_task_$taskId"
    }
}
