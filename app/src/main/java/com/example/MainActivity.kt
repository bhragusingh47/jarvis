package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.firebase.configureAppCheck
import com.example.notifications.TaskReminderWorker
import com.example.ui.JarvisApp
import com.example.ui.theme.JarvisTheme

class MainActivity : ComponentActivity() {

    private var openTasksFromNotification by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before any UI or Firebase operations
        configureAppCheck(this, intent)
        openTasksFromNotification = intent?.getBooleanExtra(TaskReminderWorker.EXTRA_OPEN_TASKS, false) == true

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            JarvisTheme {
                JarvisApp(
                    openTasksInitially = openTasksFromNotification,
                    onNotificationHandled = { openTasksFromNotification = false }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(TaskReminderWorker.EXTRA_OPEN_TASKS, false)) {
            openTasksFromNotification = true
        }
    }
}
