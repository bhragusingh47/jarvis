package com.example.data.memory

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MemoryCategory(
    val label: String,
    val priorityBoost: Int
) {
    NAME("Name", 45),
    PREFERENCE("Preference", 30),
    GOAL("Goal", 30),
    IMPORTANT_INFO("Important Info", 30),
    PERSONAL("Personal", 20),
    WORK("Work", 20),
    LANGUAGE("Language", 25),
    GENERAL("General", 10);

    companion object {
        val selectableLabels: List<String> = entries.map { it.label }

        fun fromLabel(raw: String): MemoryCategory {
            val normalized = raw.trim()
            return entries.firstOrNull { it.label.equals(normalized, ignoreCase = true) }
                ?: GENERAL
        }

        fun normalizeLabel(raw: String): String = fromLabel(raw).label
    }
}

@Keep
@IgnoreExtraProperties
data class FirestoreMemory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = MemoryCategory.GENERAL.label,
    val content: String = "",
    val source: String = MEMORY_SOURCE_MANUAL,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val MAX_CONTENT_LENGTH = 500
        const val MEMORY_SOURCE_MANUAL = "manual"
        const val MEMORY_SOURCE_CHAT_APPROVED = "chat_approved"
    }
}

sealed interface MemoryUiState {
    data object Loading : MemoryUiState
    data class Success(val items: List<FirestoreMemory>) : MemoryUiState
    data class Error(val message: String) : MemoryUiState
}

data class PendingMemorySuggestion(
    val id: String,
    val category: String,
    val content: String,
    val reason: String,
    val fromUserMessage: String
)
