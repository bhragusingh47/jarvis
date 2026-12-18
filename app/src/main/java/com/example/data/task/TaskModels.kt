package com.example.data.task

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SmartTaskPriority(
    val label: String,
    val hindiLabel: String,
    val sortRank: Int
) {
    HIGH("High", "उच्च", 0),
    MEDIUM("Medium", "मध्यम", 1),
    LOW("Low", "कम", 2);

    companion object {
        fun fromRaw(raw: String?): SmartTaskPriority {
            val cleaned = raw?.trim().orEmpty()
            return when {
                cleaned.equals("High", ignoreCase = true) || cleaned == "उच्च" -> HIGH
                cleaned.equals("Low", ignoreCase = true) || cleaned == "कम" -> LOW
                cleaned.equals("Medium", ignoreCase = true) ||
                    cleaned.equals("Normal", ignoreCase = true) ||
                    cleaned == "मध्यम" -> MEDIUM
                else -> MEDIUM
            }
        }
    }
}

@Keep
@IgnoreExtraProperties
data class FirestoreTask(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val priority: String = SmartTaskPriority.MEDIUM.label,
    val dueDate: String = "",
    val dueTime: String = "",
    val dueAtMillis: Long = 0L,
    val reminderEnabled: Boolean = false,
    val completed: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun priorityEnum(): SmartTaskPriority = SmartTaskPriority.fromRaw(priority)

    fun scheduleDisplayLabel(nowMillis: Long = System.currentTimeMillis()): String =
        TaskScheduleUtils.formatScheduleLabel(dueDate, dueTime, nowMillis)

    companion object {
        const val MAX_TITLE_LENGTH = 160
        const val MAX_DESCRIPTION_LENGTH = 1000
    }
}

sealed interface TaskUiState {
    data object Loading : TaskUiState
    data class Success(val items: List<FirestoreTask>) : TaskUiState
    data class Error(val message: String) : TaskUiState
}

data class PendingTaskDeleteConfirmation(
    val taskId: String,
    val title: String,
    val priority: String,
    val scheduleLabel: String
)
