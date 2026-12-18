package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R

private const val TAG = "TaskReminderWorker"

class TaskReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val taskId = inputData.getString(KEY_TASK_ID).orEmpty()
        val title = inputData.getString(KEY_TASK_TITLE).orEmpty().ifBlank { "Scheduled Task" }
        val description = inputData.getString(KEY_TASK_DESC).orEmpty()
        val priority = inputData.getString(KEY_TASK_PRIORITY).orEmpty().ifBlank { "Medium" }
        val scheduleLabel = inputData.getString(KEY_DUE_LABEL).orEmpty()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                Log.w(TAG, "POST_NOTIFICATIONS permission not granted; skipping notification for task=$taskId")
                return Result.success()
            }
        }

        ensureNotificationChannel(applicationContext)

        val tapIntent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_TASKS, true)
            putExtra(EXTRA_TASK_ID, taskId)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            taskId.hashCode(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bodyText = buildString {
            if (scheduleLabel.isNotBlank()) {
                append(scheduleLabel)
            }
            if (description.isNotBlank()) {
                if (isNotEmpty()) append(" — ")
                append(description)
            }
            if (isEmpty()) {
                append("Tap to view or complete your task in JARVIS.")
            }
        }

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("JARVIS [$priority]: $title")
            .setContentText(bodyText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bodyText))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(applicationContext)
                .notify(taskId.hashCode().takeIf { it != 0 } ?: 1001, notification)
            Result.success()
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException posting task reminder notification", se)
            Result.failure()
        }
    }

    companion object {
        const val CHANNEL_ID = "jarvis_task_reminders"
        const val KEY_TASK_ID = "task_id"
        const val KEY_TASK_TITLE = "task_title"
        const val KEY_TASK_DESC = "task_desc"
        const val KEY_TASK_PRIORITY = "task_priority"
        const val KEY_DUE_LABEL = "due_label"
        const val EXTRA_OPEN_TASKS = "extra_open_tasks"
        const val EXTRA_TASK_ID = "extra_task_id"

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                val existing = manager.getNotificationChannel(CHANNEL_ID)
                if (existing == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "Task Reminders",
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        this.description = "Scheduled task reminder alerts from JARVIS"
                    }
                    manager.createNotificationChannel(channel)
                }
            }
        }
    }
}
