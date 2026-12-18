package com.example.data.repository

import android.util.Log
import com.example.ai.TaskAgentTools
import com.example.ai.TaskToolExecutor
import com.example.data.local.ChatMessageEntity
import com.example.data.memory.FirestoreMemory
import com.example.data.memory.MemoryRelevanceSelector
import com.example.data.preferences.LanguageMode
import com.example.data.preferences.PersonalityStyle
import com.example.data.task.FirestoreTask
import com.example.data.task.TaskScheduleUtils
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.FunctionCallPart
import com.google.firebase.ai.type.FunctionResponsePart
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.Part
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "FirebaseAiRepository"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_TOOL_ROUNDS = 4

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

sealed interface AiStreamEvent {
    data object Loading : AiStreamEvent
    data class Delta(val accumulatedText: String) : AiStreamEvent
    data class Completed(val fullText: String) : AiStreamEvent
}

interface AiRepository {
    val isLiveAiEnabled: Boolean

    fun streamReply(
        userMessage: String,
        history: List<ChatMessageEntity>,
        memories: List<FirestoreMemory>,
        tasks: List<FirestoreTask>,
        userName: String,
        languageMode: LanguageMode,
        personalityStyle: PersonalityStyle,
        taskToolExecutor: TaskToolExecutor? = null
    ): Flow<AiStreamEvent>
}

class FirebaseAiRepository : AiRepository {
    override val isLiveAiEnabled: Boolean = true

    private val aiBackend by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI())
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String,
        includeTaskTools: Boolean
    ): GenerativeModel = aiBackend.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        tools = if (includeTaskTools) listOf(TaskAgentTools.taskManagementTool) else null,
        toolConfig = if (includeTaskTools) TaskAgentTools.toolConfig else null,
        systemInstruction = content { text(systemPrompt) }
    )

    override fun streamReply(
        userMessage: String,
        history: List<ChatMessageEntity>,
        memories: List<FirestoreMemory>,
        tasks: List<FirestoreTask>,
        userName: String,
        languageMode: LanguageMode,
        personalityStyle: PersonalityStyle,
        taskToolExecutor: TaskToolExecutor?
    ): Flow<AiStreamEvent> = flow {
        emit(AiStreamEvent.Loading)

        val relevantMemories = MemoryRelevanceSelector.selectRelevantMemories(
            allMemories = memories,
            userMessage = userMessage,
            recentHistory = history,
            maxItems = 15
        )
        val systemPrompt = buildSystemInstruction(
            userName = userName,
            languageMode = languageMode,
            personalityStyle = personalityStyle,
            memories = relevantMemories,
            tasks = tasks
        )
        val conversationContents = buildSanitizedHistory(history).toMutableList()
        conversationContents.add(content("user") { text(userMessage) })

        val useTools = taskToolExecutor != null
        val primary = createModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemPrompt, useTools)
        val fallback = createModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemPrompt, useTools)

        val finalReply = StringBuilder()
        var lockedModel: GenerativeModel? = null

        for (round in 0 until MAX_TOOL_ROUNDS) {
            val turnResult = executeModelTurn(
                primary = lockedModel ?: primary,
                fallback = fallback,
                allowFallback = lockedModel == null,
                contents = conversationContents.toList(),
                onTextDelta = { chunkText ->
                    val prefix = if (finalReply.isNotEmpty()) "${finalReply}\n\n" else ""
                    emit(AiStreamEvent.Delta(prefix + chunkText))
                }
            )
            lockedModel = turnResult.modelUsed

            if (turnResult.functionCalls.isEmpty() || taskToolExecutor == null) {
                if (turnResult.text.isNotBlank()) {
                    if (finalReply.isNotEmpty()) finalReply.append("\n\n")
                    finalReply.append(turnResult.text)
                }
                break
            }

            // Preserve full model turn (including thoughtSignature / FunctionCallPart) for next turn
            conversationContents.add(
                content("model") {
                    turnResult.modelParts.forEach { part(it) }
                }
            )

            val responses = mutableListOf<FunctionResponsePart>()
            for (call in turnResult.functionCalls) {
                val fnResponse = taskToolExecutor.execute(call, tasks)
                responses.add(fnResponse)
            }

            conversationContents.add(
                content("function") {
                    responses.forEach { part(it) }
                }
            )
        }

        val finalText = finalReply.toString().trim()
        if (finalText.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response. Please try again.")
        }
        emit(AiStreamEvent.Completed(finalText))
    }

    private data class TurnStreamResult(
        val text: String,
        val functionCalls: List<FunctionCallPart>,
        val modelParts: List<Part>,
        val modelUsed: GenerativeModel
    )

    private suspend fun executeModelTurn(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        allowFallback: Boolean,
        contents: List<Content>,
        onTextDelta: suspend (String) -> Unit
    ): TurnStreamResult {
        suspend fun collectStream(model: GenerativeModel, timeoutMs: Long): TurnStreamResult {
            return withTimeout(timeoutMs) {
                val textBuffer = StringBuilder()
                val collectedCalls = mutableListOf<FunctionCallPart>()
                val collectedParts = mutableListOf<Part>()

                model.generateContentStream(contents).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        textBuffer.append(delta)
                        onTextDelta(textBuffer.toString())
                    }
                    chunk.candidates.firstOrNull()?.content?.parts?.forEach { part ->
                        collectedParts.add(part)
                        if (part is FunctionCallPart) {
                            collectedCalls.add(part)
                        }
                    }
                }

                TurnStreamResult(
                    text = textBuffer.toString(),
                    functionCalls = collectedCalls,
                    modelParts = collectedParts,
                    modelUsed = model
                )
            }
        }

        if (!allowFallback) {
            return collectStream(primary, FALLBACK_TIMEOUT_MS)
        }

        try {
            return collectStream(primary, PRIMARY_TIMEOUT_MS)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) hit transient failure; falling back to $FALLBACK_MODEL", e)
        }
        return collectStream(fallback, FALLBACK_TIMEOUT_MS)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun buildSanitizedHistory(history: List<ChatMessageEntity>): List<Content> {
        val validMessages = history.filter { !it.isPreviewSample && it.content.isNotBlank() }
        val result = mutableListOf<Content>()
        var expectedRole = "user"

        for (msg in validMessages) {
            val mappedRole = if (msg.role == "user") "user" else "model"
            if (result.isEmpty() && mappedRole != "user") {
                continue
            }
            if (mappedRole == expectedRole) {
                result.add(content(mappedRole) { text(msg.content) })
                expectedRole = if (expectedRole == "user") "model" else "user"
            }
        }

        // Ensure prior history ends on a model turn before appending the new user turn
        if (result.isNotEmpty() && expectedRole == "model") {
            result.removeAt(result.lastIndex)
        }
        return result
    }

    private fun buildSystemInstruction(
        userName: String,
        languageMode: LanguageMode,
        personalityStyle: PersonalityStyle,
        memories: List<FirestoreMemory>,
        tasks: List<FirestoreTask>
    ): String {
        val languageDirective = when (languageMode) {
            LanguageMode.AUTO ->
                "Respond naturally in the same language the user writes in (English, Hindi in Devanagari, or Hinglish)."
            LanguageMode.ENGLISH ->
                "Respond clearly in English unless the user explicitly asks for Hindi."
            LanguageMode.HINDI ->
                "Respond in natural, clear Hindi (Devanagari script) while keeping technical terms understandable."
            LanguageMode.HINGLISH ->
                "Respond in natural conversational Hinglish (blend of Hindi and English in Latin script)."
        }

        val toneDirective = when (personalityStyle) {
            PersonalityStyle.FRIENDLY_WITTY ->
                "Your personality is friendly, intelligent, warm, and subtly witty—like a trusted personal AI companion."
            PersonalityStyle.CONCISE_DIRECT ->
                "Your personality is concise, crisp, and tactical—give direct answers with minimal fluff."
            PersonalityStyle.FORMAL_DETAILED ->
                "Your personality is thoughtful, structured, and thorough—provide clear explanations and helpful context."
        }

        val memoriesSection = if (memories.isEmpty()) {
            "No saved personal memories yet."
        } else {
            memories.joinToString("\n") { "- [${it.category}] ${it.content}" }
        }

        val pendingTasks = tasks.filter { !it.completed }
        val tasksSection = if (pendingTasks.isEmpty()) {
            "No active tasks."
        } else {
            pendingTasks.take(15).joinToString("\n") { task ->
                val sched = task.scheduleDisplayLabel().let { if (it.isNotBlank()) " | $it" else "" }
                "- [id=${task.id}] [${task.priority}] ${task.title}$sched"
            }
        }

        return """
            You are JARVIS, a personal AI assistant and Smart Task Manager built for $userName.
            Current local date & time: ${TaskScheduleUtils.currentDateTimePromptContext()}.
            $toneDirective
            $languageDirective

            Smart Task Agent Instructions:
            - When the user asks (in English, Hindi, or Hinglish) to create, add, remind, view/list, edit, complete, or delete tasks, ALWAYS invoke the matching function tool instead of pretending to do it.
            - Resolve relative English & Hindi dates (e.g., today/आज, tomorrow/कल, evening/शाम, morning/सुबह) into YYYY-MM-DD and 24-hour HH:mm based on the current local date & time above.
            - If the user asks to create a task without telling you the task title/action, ask them politely what the task is instead of guessing.
            - If a tool reports a validation error (such as an invalid date or past reminder time), explain the issue clearly and ask for a valid date/time.
            - Never claim a task was deleted directly; use request_delete_task so the user confirms on screen.
            - Use relevant facts in User Memory Vault naturally to personalize your replies without awkwardly listing them unless asked.
            - Never fabricate saved memories or claim to store sensitive credentials (passwords, OTPs, card numbers, PINs, IDs).

            Relevant User Memory Vault Facts:
            $memoriesSection

            User Active Tasks:
            $tasksSection
        """.trimIndent()
    }
}
