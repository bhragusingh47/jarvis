package com.example.data.repository

import com.example.data.local.ChatDao
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.local.MemoryDao
import com.example.data.local.MemoryEntity
import com.example.data.local.TaskDao
import com.example.data.local.TaskEntity
import com.example.data.local.TaskPriority
import kotlinx.coroutines.flow.Flow

class JarvisDataRepository(
    private val chatDao: ChatDao,
    private val taskDao: TaskDao,
    private val memoryDao: MemoryDao
) {
    val sessionsFlow: Flow<List<ChatSessionEntity>> = chatDao.observeSessions()
    val tasksFlow: Flow<List<TaskEntity>> = taskDao.observeTasks()
    val memoriesFlow: Flow<List<MemoryEntity>> = memoryDao.observeMemories()

    fun observeMessages(sessionId: Long): Flow<List<ChatMessageEntity>> =
        chatDao.observeMessages(sessionId)

    suspend fun removeSampleMessages() {
        chatDao.deleteSampleMessages()
    }

    suspend fun ensureInitialSession(): Long? {
        if (chatDao.getSessionCount() > 0) return null
        val now = System.currentTimeMillis()
        return chatDao.insertSession(
            ChatSessionEntity(
                title = "New Conversation",
                languageTag = "auto",
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun createNewSession(title: String = "New Conversation"): Long {
        val now = System.currentTimeMillis()
        return chatDao.insertSession(
            ChatSessionEntity(
                title = title,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun addMessage(
        sessionId: Long,
        role: String,
        content: String,
        languageTag: String,
        isPreviewSample: Boolean = false
    ): Long {
        val now = System.currentTimeMillis()
        chatDao.touchSession(sessionId, now)
        return chatDao.insertMessage(
            ChatMessageEntity(
                sessionId = sessionId,
                role = role,
                content = content,
                languageTag = languageTag,
                isPreviewSample = isPreviewSample,
                createdAt = now
            )
        )
    }

    suspend fun updateMessageContent(messageId: Long, content: String) {
        chatDao.updateMessageContent(messageId, content)
    }

    suspend fun renameSession(sessionId: Long, title: String) {
        chatDao.updateSessionMeta(sessionId, title, System.currentTimeMillis())
    }

    suspend fun deleteSession(sessionId: Long) {
        chatDao.deleteSession(sessionId)
    }

    suspend fun clearAllChats() {
        chatDao.deleteAllSessions()
    }

    suspend fun addTask(
        title: String,
        details: String = "",
        priority: TaskPriority = TaskPriority.NORMAL,
        dueLabel: String = ""
    ): Long {
        return taskDao.insertTask(
            TaskEntity(
                title = title.trim(),
                details = details.trim(),
                priority = priority.name,
                dueLabel = dueLabel.trim()
            )
        )
    }

    suspend fun toggleTask(taskId: Long, completed: Boolean) {
        taskDao.setTaskCompleted(taskId, completed)
    }

    suspend fun deleteTask(taskId: Long) {
        taskDao.deleteTask(taskId)
    }

    suspend fun clearCompletedTasks() {
        taskDao.deleteCompletedTasks()
    }

    suspend fun addMemory(category: String, content: String): Long {
        val now = System.currentTimeMillis()
        return memoryDao.insertMemory(
            MemoryEntity(
                category = category.trim().ifEmpty { "General" },
                content = content.trim(),
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun updateMemory(memory: MemoryEntity, newCategory: String, newContent: String) {
        memoryDao.updateMemory(
            memory.copy(
                category = newCategory.trim().ifEmpty { "General" },
                content = newContent.trim(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteMemory(memoryId: Long) {
        memoryDao.deleteMemory(memoryId)
    }

    suspend fun clearAllMemories() {
        memoryDao.clearAllMemories()
    }
}
