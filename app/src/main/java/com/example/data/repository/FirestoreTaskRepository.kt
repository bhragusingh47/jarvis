package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.task.FirestoreTask
import com.example.data.task.ScheduleValidationResult
import com.example.data.task.SmartTaskPriority
import com.example.data.task.TaskScheduleUtils
import com.example.data.task.TaskUiState
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

interface TaskStore {
    suspend fun createTask(
        title: String,
        description: String = "",
        priority: SmartTaskPriority = SmartTaskPriority.MEDIUM,
        dueDate: String? = null,
        dueTime: String? = null,
        reminderEnabled: Boolean = false
    ): Result<FirestoreTask>

    suspend fun updateTask(
        existing: FirestoreTask,
        title: String,
        description: String,
        priority: SmartTaskPriority,
        dueDate: String?,
        dueTime: String?,
        reminderEnabled: Boolean,
        completed: Boolean = existing.completed
    ): Result<FirestoreTask>

    suspend fun setTaskCompleted(taskId: String, completed: Boolean): Result<Unit>
    suspend fun deleteTask(taskId: String): Result<Unit>
}

class FirestoreTaskRepository(context: Context) : TaskStore {

    private val appContext = context.applicationContext
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )
    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Please sign in with Google to access tasks.")

    private fun tasksCollection(uid: String) =
        firestore.collection("users").document(uid).collection("tasks")

    fun observeTasks(uid: String): Flow<TaskUiState> {
        val path = "users/$uid/tasks"
        return tasksCollection(uid)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .snapshots()
            .map<_, TaskUiState> { snapshot ->
                val items = snapshot.documents.mapNotNull { doc ->
                    doc.toObject(
                        FirestoreTask::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }.sortedWith(
                    compareBy<FirestoreTask> { it.completed }
                        .thenBy { it.priorityEnum().sortRank }
                        .thenBy { if (it.dueAtMillis > 0L) it.dueAtMillis else Long.MAX_VALUE }
                        .thenByDescending { it.updatedAt?.seconds ?: 0L }
                )
                TaskUiState.Success(items)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (error is CancellationException && firestoreError == null) {
                    throw error
                }
                val ex = (error as? Exception) ?: RuntimeException(error)
                handleFirestoreError(ex, OperationType.LIST, path)
                emit(
                    TaskUiState.Error(
                        firestoreError?.localizedMessage
                            ?: ex.localizedMessage
                            ?: "Unable to load tasks right now."
                    )
                )
            }
    }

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
        val cleanedDesc = description.trim().take(FirestoreTask.MAX_DESCRIPTION_LENGTH)

        val schedule = when (
            val validated = TaskScheduleUtils.validateAndResolveSchedule(
                rawDate = dueDate,
                rawTime = dueTime,
                wantsReminder = reminderEnabled
            )
        ) {
            is ScheduleValidationResult.Invalid -> {
                return Result.failure(IllegalArgumentException(validated.errorMessage))
            }
            is ScheduleValidationResult.Valid -> validated
        }

        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/*/tasks")
            return Result.failure(e)
        }

        val docRef = tasksCollection(uid).document()
        val path = "users/$uid/tasks/${docRef.id}"
        val payload = mapOf(
            "userId" to uid,
            "title" to cleanedTitle,
            "description" to cleanedDesc,
            "priority" to priority.label,
            "dueDate" to schedule.dueDate,
            "dueTime" to schedule.dueTime,
            "dueAtMillis" to schedule.dueAtMillis,
            "reminderEnabled" to schedule.reminderEnabled,
            "completed" to false,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        return try {
            docRef.set(payload).await()
            Result.success(
                FirestoreTask(
                    id = docRef.id,
                    userId = uid,
                    title = cleanedTitle,
                    description = cleanedDesc,
                    priority = priority.label,
                    dueDate = schedule.dueDate,
                    dueTime = schedule.dueTime,
                    dueAtMillis = schedule.dueAtMillis,
                    reminderEnabled = schedule.reminderEnabled,
                    completed = false
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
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
        if (existing.id.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid task ID."))
        }
        val cleanedTitle = title.trim().take(FirestoreTask.MAX_TITLE_LENGTH)
        if (cleanedTitle.isEmpty()) {
            return Result.failure(IllegalArgumentException("Task title cannot be empty."))
        }
        val cleanedDesc = description.trim().take(FirestoreTask.MAX_DESCRIPTION_LENGTH)

        val effectiveReminder = reminderEnabled && !completed
        val schedule = when (
            val validated = TaskScheduleUtils.validateAndResolveSchedule(
                rawDate = dueDate,
                rawTime = dueTime,
                wantsReminder = effectiveReminder
            )
        ) {
            is ScheduleValidationResult.Invalid -> {
                return Result.failure(IllegalArgumentException(validated.errorMessage))
            }
            is ScheduleValidationResult.Valid -> validated
        }

        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/*/tasks/${existing.id}")
            return Result.failure(e)
        }

        val path = "users/$uid/tasks/${existing.id}"
        val updates = mapOf(
            "title" to cleanedTitle,
            "description" to cleanedDesc,
            "priority" to priority.label,
            "dueDate" to schedule.dueDate,
            "dueTime" to schedule.dueTime,
            "dueAtMillis" to schedule.dueAtMillis,
            "reminderEnabled" to reminderEnabled,
            "completed" to completed,
            "updatedAt" to FieldValue.serverTimestamp()
        )

        return try {
            tasksCollection(uid).document(existing.id).update(updates).await()
            Result.success(
                existing.copy(
                    title = cleanedTitle,
                    description = cleanedDesc,
                    priority = priority.label,
                    dueDate = schedule.dueDate,
                    dueTime = schedule.dueTime,
                    dueAtMillis = schedule.dueAtMillis,
                    reminderEnabled = reminderEnabled,
                    completed = completed
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun setTaskCompleted(taskId: String, completed: Boolean): Result<Unit> {
        if (taskId.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid task ID."))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/*/tasks/$taskId")
            return Result.failure(e)
        }
        val path = "users/$uid/tasks/$taskId"
        return try {
            tasksCollection(uid).document(taskId).update(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    override suspend fun deleteTask(taskId: String): Result<Unit> {
        if (taskId.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid task ID."))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/*/tasks/$taskId")
            return Result.failure(e)
        }
        val path = "users/$uid/tasks/$taskId"
        return try {
            tasksCollection(uid).document(taskId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearCompletedTasks(): Result<List<String>> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/*/tasks")
            return Result.failure(e)
        }
        val path = "users/$uid/tasks"
        return try {
            val snapshot = tasksCollection(uid).whereEqualTo("completed", true).get().await()
            if (snapshot.isEmpty) return Result.success(emptyList())
            val deletedIds = snapshot.documents.map { it.id }
            snapshot.documents.chunked(400).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
            }
            Result.success(deletedIds)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
