package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.memory.FirestoreMemory
import com.example.data.memory.MemoryCategory
import com.example.data.memory.MemoryUiState
import com.example.data.memory.SensitiveDataGuard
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

class FirestoreMemoryRepository(context: Context) {

    private val appContext = context.applicationContext
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )
    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("Please sign in with Google to access Memory Vault.")

    private fun memoriesCollection(uid: String) =
        firestore.collection("users").document(uid).collection("memories")

    fun observeMemories(uid: String): Flow<MemoryUiState> {
        val path = "users/$uid/memories"
        return memoriesCollection(uid)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .snapshots()
            .map<_, MemoryUiState> { snapshot ->
                val items = snapshot.documents.mapNotNull { doc ->
                    doc.toObject(
                        FirestoreMemory::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                MemoryUiState.Success(items)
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
                    MemoryUiState.Error(
                        firestoreError?.localizedMessage
                            ?: ex.localizedMessage
                            ?: "Unable to load memories right now."
                    )
                )
            }
    }

    suspend fun addMemory(
        category: String,
        content: String,
        source: String = FirestoreMemory.MEMORY_SOURCE_MANUAL
    ): Result<String> {
        val cleaned = content.trim().take(FirestoreMemory.MAX_CONTENT_LENGTH)
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("Memory cannot be empty."))
        }
        val sensitiveCheck = SensitiveDataGuard.check(cleaned)
        if (sensitiveCheck.isSensitive) {
            return Result.failure(
                IllegalArgumentException(
                    sensitiveCheck.reason ?: "Sensitive information cannot be saved to memory."
                )
            )
        }

        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/*/memories")
            return Result.failure(e)
        }

        val safeCategory = MemoryCategory.normalizeLabel(category)
        val safeSource = if (source == FirestoreMemory.MEMORY_SOURCE_CHAT_APPROVED) {
            FirestoreMemory.MEMORY_SOURCE_CHAT_APPROVED
        } else {
            FirestoreMemory.MEMORY_SOURCE_MANUAL
        }

        val docRef = memoriesCollection(uid).document()
        val path = "users/$uid/memories/${docRef.id}"
        val payload = mapOf(
            "userId" to uid,
            "category" to safeCategory,
            "content" to cleaned,
            "source" to safeSource,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        return try {
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMemory(
        memoryId: String,
        category: String,
        content: String
    ): Result<Unit> {
        val cleaned = content.trim().take(FirestoreMemory.MAX_CONTENT_LENGTH)
        if (memoryId.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid memory ID."))
        }
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("Memory cannot be empty."))
        }
        val sensitiveCheck = SensitiveDataGuard.check(cleaned)
        if (sensitiveCheck.isSensitive) {
            return Result.failure(
                IllegalArgumentException(
                    sensitiveCheck.reason ?: "Sensitive information cannot be saved to memory."
                )
            )
        }

        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/*/memories/$memoryId")
            return Result.failure(e)
        }

        val safeCategory = MemoryCategory.normalizeLabel(category)
        val path = "users/$uid/memories/$memoryId"
        val updates = mapOf(
            "category" to safeCategory,
            "content" to cleaned,
            "source" to FirestoreMemory.MEMORY_SOURCE_MANUAL,
            "updatedAt" to FieldValue.serverTimestamp()
        )

        return try {
            memoriesCollection(uid).document(memoryId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMemory(memoryId: String): Result<Unit> {
        if (memoryId.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid memory ID."))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/*/memories/$memoryId")
            return Result.failure(e)
        }
        val path = "users/$uid/memories/$memoryId"
        return try {
            memoriesCollection(uid).document(memoryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearAllMemories(): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/*/memories")
            return Result.failure(e)
        }
        val path = "users/$uid/memories"
        return try {
            val snapshot = memoriesCollection(uid).get().await()
            if (snapshot.isEmpty) return Result.success(Unit)
            snapshot.documents.chunked(400).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
