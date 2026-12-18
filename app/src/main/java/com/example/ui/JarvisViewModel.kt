package com.example.ui

import android.app.Application
import android.content.Context
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.FirestoreTaskToolExecutor
import com.example.ai.TaskToolSideEffect
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.local.JarvisDatabase
import com.example.data.memory.FirestoreMemory
import com.example.data.memory.MemoryExtractor
import com.example.data.memory.MemoryUiState
import com.example.data.memory.PendingMemorySuggestion
import com.example.data.memory.SensitiveDataGuard
import com.example.data.preferences.LanguageMode
import com.example.data.preferences.PersonalityStyle
import com.example.data.preferences.SettingsRepository
import com.example.data.preferences.UserSettings
import com.example.data.preferences.VoiceLanguage
import com.example.data.repository.AiRepository
import com.example.data.repository.AiStreamEvent
import com.example.data.repository.FirebaseAiRepository
import com.example.data.repository.FirestoreMemoryRepository
import com.example.data.repository.FirestoreTaskRepository
import com.example.data.repository.JarvisDataRepository
import com.example.data.task.FirestoreTask
import com.example.data.task.PendingTaskDeleteConfirmation
import com.example.data.task.SmartTaskPriority
import com.example.data.task.TaskUiState
import com.example.firebase.GoogleAuthHelper
import com.example.notifications.ReminderScheduleOutcome
import com.example.notifications.TaskReminderScheduler
import com.example.voice.VoiceAssistantManager
import com.example.voice.VoiceAssistantState
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class JarvisSection(val label: String) {
    HOME("Home"),
    CHAT("Chat"),
    TASKS("Tasks"),
    MEMORY("Memory"),
    SETTINGS("Settings")
}

sealed interface ChatGenerationState {
    data object Idle : ChatGenerationState
    data object Loading : ChatGenerationState
    data class Streaming(val text: String) : ChatGenerationState
    data class Error(val message: String, val lastPrompt: String? = null) : ChatGenerationState
}

@OptIn(ExperimentalCoroutinesApi::class)
class JarvisViewModel(
    application: Application,
    val userId: String,
    private val aiRepository: AiRepository = FirebaseAiRepository()
) : AndroidViewModel(application) {

    private val database = JarvisDatabase.getInstance(application)
    private val dataRepository = JarvisDataRepository(
        chatDao = database.chatDao(),
        taskDao = database.taskDao(),
        memoryDao = database.memoryDao()
    )
    private val firestoreMemoryRepository = FirestoreMemoryRepository(application)
    private val firestoreTaskRepository = FirestoreTaskRepository(application)
    private val reminderScheduler = TaskReminderScheduler(application)
    private val memoryExtractor = MemoryExtractor()
    private val settingsRepository = SettingsRepository(application)

    private val voiceManager = VoiceAssistantManager(
        context = application,
        onTranscriptReady = ::handleRecognizedSpeech
    )

    val isLiveAiEnabled: Boolean = aiRepository.isLiveAiEnabled
    val voiceState: StateFlow<VoiceAssistantState> = voiceManager.state

    private val _currentSection = MutableStateFlow(JarvisSection.HOME)
    val currentSection: StateFlow<JarvisSection> = _currentSection.asStateFlow()

    private val _activeSessionId = MutableStateFlow<Long?>(null)
    val activeSessionId: StateFlow<Long?> = _activeSessionId.asStateFlow()

    private val _chatInput = MutableStateFlow("")
    val chatInput: StateFlow<String> = _chatInput.asStateFlow()

    private val _generationState = MutableStateFlow<ChatGenerationState>(ChatGenerationState.Idle)
    val generationState: StateFlow<ChatGenerationState> = _generationState.asStateFlow()

    private val _pendingMemorySuggestion = MutableStateFlow<PendingMemorySuggestion?>(null)
    val pendingMemorySuggestion: StateFlow<PendingMemorySuggestion?> = _pendingMemorySuggestion.asStateFlow()

    private val _pendingTaskDeleteConfirmation = MutableStateFlow<PendingTaskDeleteConfirmation?>(null)
    val pendingTaskDeleteConfirmation: StateFlow<PendingTaskDeleteConfirmation?> = _pendingTaskDeleteConfirmation.asStateFlow()

    private val _uiMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val uiMessages: SharedFlow<String> = _uiMessages.asSharedFlow()

    private val _requestNotificationPermission = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val requestNotificationPermission: SharedFlow<Unit> = _requestNotificationPermission.asSharedFlow()

    val sessions: StateFlow<List<ChatSessionEntity>> = dataRepository.sessionsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val messages: StateFlow<List<ChatMessageEntity>> = _activeSessionId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else dataRepository.observeMessages(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val taskUiState: StateFlow<TaskUiState> = firestoreTaskRepository.observeTasks(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TaskUiState.Loading)

    val tasks: StateFlow<List<FirestoreTask>> = taskUiState
        .map { state -> (state as? TaskUiState.Success)?.items.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val memoryUiState: StateFlow<MemoryUiState> = firestoreMemoryRepository.observeMemories(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MemoryUiState.Loading)

    val memories: StateFlow<List<FirestoreMemory>> = memoryUiState
        .map { state -> (state as? MemoryUiState.Success)?.items.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val settings: StateFlow<UserSettings> = settingsRepository.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserSettings())

    private var activeGenerationJob: Job? = null
    private var memoryExtractionJob: Job? = null

    init {
        viewModelScope.launch {
            dataRepository.removeSampleMessages()
            val googleName = Firebase.auth.currentUser?.displayName?.trim().orEmpty()
            if (googleName.isNotBlank()) {
                val currentSettings = settingsRepository.settingsFlow.first()
                if (currentSettings.userName == "Commander") {
                    settingsRepository.updateUserName(googleName)
                }
            }
            val createdId = dataRepository.ensureInitialSession()
            if (createdId != null) {
                _activeSessionId.value = createdId
            }
            sessions.collect { list ->
                if (_activeSessionId.value == null && list.isNotEmpty()) {
                    _activeSessionId.value = list.first().id
                }
            }
        }
        viewModelScope.launch {
            tasks.collect { taskList ->
                withContext(Dispatchers.IO) {
                    reminderScheduler.syncReminders(taskList)
                }
            }
        }
    }

    fun hasNotificationPermission(): Boolean = reminderScheduler.hasNotificationPermission()

    fun onNotificationPermissionResult(granted: Boolean) {
        if (granted) {
            viewModelScope.launch(Dispatchers.IO) {
                reminderScheduler.syncReminders(tasks.value)
            }
            _uiMessages.tryEmit("Notification reminders enabled.")
        } else {
            _uiMessages.tryEmit("Notification permission denied. Tasks are saved, but reminders need notification permission.")
        }
    }

    fun navigateTo(section: JarvisSection) {
        _currentSection.value = section
    }

    fun openSession(sessionId: Long) {
        _activeSessionId.value = sessionId
        _currentSection.value = JarvisSection.CHAT
    }

    fun updateChatInput(text: String) {
        _chatInput.value = text
    }

    fun startOrToggleVoiceListening() {
        when (voiceState.value) {
            is VoiceAssistantState.Listening -> voiceManager.stopListening()
            is VoiceAssistantState.Processing -> Unit
            else -> voiceManager.startListening(settings.value.voiceLanguage)
        }
    }

    fun cancelVoiceListening() {
        voiceManager.cancelListening()
    }

    fun stopVoicePlayback() {
        voiceManager.stopSpeaking()
    }

    fun speakMessage(text: String) {
        val currentSettings = settings.value
        voiceManager.speakResponse(
            rawText = text,
            languageMode = currentSettings.languageMode,
            voiceLanguage = currentSettings.voiceLanguage
        )
    }

    fun onMicrophonePermissionDenied() {
        voiceManager.onPermissionDenied()
    }

    fun dismissVoiceError() {
        voiceManager.dismissError()
    }

    private fun handleRecognizedSpeech(transcript: String) {
        val cleaned = transcript.trim()
        if (cleaned.isEmpty()) {
            voiceManager.markIdleIfProcessing()
            return
        }
        _chatInput.value = cleaned
        _currentSection.value = JarvisSection.CHAT
        viewModelScope.launch {
            val sessionId = _activeSessionId.value ?: dataRepository.createNewSession("New Conversation").also {
                _activeSessionId.value = it
            }
            _chatInput.value = ""
            sendMessageInternal(
                sessionId = sessionId,
                textToSend = cleaned,
                appendUserMessage = true,
                fromVoice = true
            )
        }
    }

    fun startNewChat() {
        viewModelScope.launch {
            activeGenerationJob?.cancel()
            voiceManager.stopSpeaking()
            _generationState.value = ChatGenerationState.Idle
            val newId = dataRepository.createNewSession("New Conversation")
            _activeSessionId.value = newId
            _currentSection.value = JarvisSection.CHAT
        }
    }

    fun sendQuickPrompt(prompt: String) {
        viewModelScope.launch {
            _currentSection.value = JarvisSection.CHAT
            val currentId = _activeSessionId.value ?: dataRepository.createNewSession("New Conversation").also {
                _activeSessionId.value = it
            }
            sendMessageInternal(
                sessionId = currentId,
                textToSend = prompt,
                appendUserMessage = true,
                fromVoice = false
            )
        }
    }

    fun sendMessage(overrideText: String? = null) {
        val textToSend = (overrideText ?: _chatInput.value).trim()
        if (textToSend.isEmpty()) return
        if (overrideText == null) {
            _chatInput.value = ""
        }
        viewModelScope.launch {
            val sessionId = _activeSessionId.value ?: dataRepository.createNewSession("New Conversation").also {
                _activeSessionId.value = it
            }
            sendMessageInternal(
                sessionId = sessionId,
                textToSend = textToSend,
                appendUserMessage = true,
                fromVoice = false
            )
        }
    }

    fun retryLastPrompt() {
        val errorState = _generationState.value as? ChatGenerationState.Error ?: return
        val prompt = errorState.lastPrompt ?: return
        val sessionId = _activeSessionId.value ?: return
        sendMessageInternal(
            sessionId = sessionId,
            textToSend = prompt,
            appendUserMessage = false,
            fromVoice = false
        )
    }

    private fun sendMessageInternal(
        sessionId: Long,
        textToSend: String,
        appendUserMessage: Boolean,
        fromVoice: Boolean
    ) {
        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            try {
                val currentSettings = settings.value
                val priorMessages = messages.value
                val currentSession = sessions.value.firstOrNull { it.id == sessionId }

                if (appendUserMessage) {
                    if (currentSession != null &&
                        currentSession.title == "New Conversation" &&
                        priorMessages.none { it.role == "user" }
                    ) {
                        val derivedTitle = textToSend.take(36).let { if (textToSend.length > 36) "$it..." else it }
                        dataRepository.renameSession(sessionId, derivedTitle)
                    }

                    dataRepository.addMessage(
                        sessionId = sessionId,
                        role = "user",
                        content = textToSend,
                        languageTag = currentSettings.languageMode.badge,
                        isPreviewSample = false
                    )

                    scheduleMemorySuggestionCheck(textToSend)
                }

                val historyForModel = if (appendUserMessage) {
                    priorMessages
                } else {
                    priorMessages.dropLastWhile { it.role == "user" && it.content == textToSend }
                }

                var finalText = ""
                _generationState.value = ChatGenerationState.Loading
                if (fromVoice) {
                    voiceManager.markProcessing(textToSend)
                }

                val taskExecutor = FirestoreTaskToolExecutor(
                    taskRepository = firestoreTaskRepository,
                    reminderScheduler = reminderScheduler,
                    onSideEffect = { effect ->
                        when (effect) {
                            is TaskToolSideEffect.TaskChanged -> _uiMessages.tryEmit(effect.message)
                            is TaskToolSideEffect.DeleteConfirmationRequested -> {
                                _pendingTaskDeleteConfirmation.value = effect.confirmation
                            }
                            TaskToolSideEffect.NotificationPermissionRequired -> {
                                _requestNotificationPermission.tryEmit(Unit)
                            }
                        }
                    }
                )

                aiRepository.streamReply(
                    userMessage = textToSend,
                    history = historyForModel,
                    memories = memories.value,
                    tasks = tasks.value,
                    userName = currentSettings.userName,
                    languageMode = currentSettings.languageMode,
                    personalityStyle = currentSettings.personalityStyle,
                    taskToolExecutor = taskExecutor
                ).collect { event ->
                    when (event) {
                        AiStreamEvent.Loading -> {
                            _generationState.value = ChatGenerationState.Loading
                        }
                        is AiStreamEvent.Delta -> {
                            finalText = event.accumulatedText
                            _generationState.value = ChatGenerationState.Streaming(event.accumulatedText)
                        }
                        is AiStreamEvent.Completed -> {
                            finalText = event.fullText
                        }
                    }
                }

                if (finalText.isNotBlank()) {
                    dataRepository.addMessage(
                        sessionId = sessionId,
                        role = "assistant",
                        content = finalText,
                        languageTag = currentSettings.languageMode.badge,
                        isPreviewSample = false
                    )
                    _generationState.value = ChatGenerationState.Idle
                    if (fromVoice || currentSettings.autoSpeakReplies) {
                        voiceManager.speakResponse(
                            rawText = finalText,
                            languageMode = currentSettings.languageMode,
                            voiceLanguage = currentSettings.voiceLanguage
                        )
                    } else {
                        voiceManager.markIdleIfProcessing()
                    }
                } else {
                    voiceManager.markIdleIfProcessing()
                    _generationState.value = ChatGenerationState.Error(
                        message = "Gemini returned an empty response. Please try again.",
                        lastPrompt = textToSend
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("JarvisViewModel", "Gemini request timed out", e)
                voiceManager.markIdleIfProcessing()
                _generationState.value = ChatGenerationState.Error(
                    message = "Request timed out. Please check your connection and try again.",
                    lastPrompt = textToSend
                )
            } catch (e: CancellationException) {
                voiceManager.markIdleIfProcessing()
                throw e
            } catch (e: Exception) {
                Log.e("JarvisViewModel", "Gemini generation failed", e)
                voiceManager.markIdleIfProcessing()
                val raw = e.localizedMessage.orEmpty()
                val userMessage = when {
                    "app check" in raw.lowercase() || "403" in raw ->
                        "App Check attestation failed (403). Ensure debug token / Firebase App Check is configured."
                    "quota" in raw.lowercase() || "429" in raw ->
                        "Gemini rate limit reached. Please wait a moment and try again."
                    raw.isNotBlank() -> raw
                    else -> "Unable to reach Gemini right now. Please try again."
                }
                _generationState.value = ChatGenerationState.Error(
                    message = userMessage,
                    lastPrompt = textToSend
                )
            }
        }
    }

    private fun scheduleMemorySuggestionCheck(userMessage: String) {
        memoryExtractionJob?.cancel()
        memoryExtractionJob = viewModelScope.launch {
            val suggestion = memoryExtractor.extractCandidateMemory(
                userMessage = userMessage,
                existingMemories = memories.value
            )
            if (suggestion != null) {
                _pendingMemorySuggestion.value = suggestion
            }
        }
    }

    fun requestSaveMessageToMemory(content: String) {
        val cleaned = content.trim().take(FirestoreMemory.MAX_CONTENT_LENGTH)
        if (cleaned.isBlank()) return
        val sensitiveCheck = SensitiveDataGuard.check(cleaned)
        if (sensitiveCheck.isSensitive) {
            _uiMessages.tryEmit(
                sensitiveCheck.reason ?: "Sensitive information cannot be saved to Memory Vault."
            )
            return
        }
        _pendingMemorySuggestion.value = PendingMemorySuggestion(
            id = UUID.randomUUID().toString(),
            category = "Important Info",
            content = cleaned,
            reason = "Review and approve before saving to your private Memory Vault.",
            fromUserMessage = cleaned
        )
    }

    fun approveMemorySuggestion(category: String, content: String) {
        val cleaned = content.trim().take(FirestoreMemory.MAX_CONTENT_LENGTH)
        if (cleaned.isBlank()) return
        viewModelScope.launch {
            val result = firestoreMemoryRepository.addMemory(
                category = category,
                content = cleaned,
                source = FirestoreMemory.MEMORY_SOURCE_CHAT_APPROVED
            )
            result.onSuccess {
                _pendingMemorySuggestion.value = null
                _uiMessages.tryEmit("Saved to private Memory Vault")
            }.onFailure { err ->
                _uiMessages.tryEmit(err.localizedMessage ?: "Failed to save memory.")
            }
        }
    }

    fun dismissMemorySuggestion() {
        _pendingMemorySuggestion.value = null
    }

    fun dismissChatError() {
        _generationState.value = ChatGenerationState.Idle
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch {
            dataRepository.deleteSession(sessionId)
            if (_activeSessionId.value == sessionId) {
                val remaining = sessions.value.filterNot { it.id == sessionId }
                _activeSessionId.value = remaining.firstOrNull()?.id ?: dataRepository.createNewSession("New Conversation")
            }
        }
    }

    fun renameSession(sessionId: Long, newTitle: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch {
            dataRepository.renameSession(sessionId, newTitle.trim())
        }
    }

    fun clearAllChats() {
        viewModelScope.launch {
            activeGenerationJob?.cancel()
            voiceManager.stopSpeaking()
            _generationState.value = ChatGenerationState.Idle
            dataRepository.clearAllChats()
            _activeSessionId.value = dataRepository.ensureInitialSession()
        }
    }

    fun createTask(
        title: String,
        description: String,
        priority: SmartTaskPriority,
        dueDate: String?,
        dueTime: String?,
        reminderEnabled: Boolean
    ) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val result = firestoreTaskRepository.createTask(
                title = title,
                description = description,
                priority = priority,
                dueDate = dueDate,
                dueTime = dueTime,
                reminderEnabled = reminderEnabled
            )
            result.onSuccess { created ->
                when (reminderScheduler.scheduleReminder(created)) {
                    is ReminderScheduleOutcome.Scheduled ->
                        _uiMessages.tryEmit("Task added & reminder scheduled")
                    is ReminderScheduleOutcome.PermissionMissing -> {
                        _requestNotificationPermission.tryEmit(Unit)
                        _uiMessages.tryEmit("Task saved. Allow notifications to receive the reminder.")
                    }
                    else -> _uiMessages.tryEmit("Task added")
                }
            }.onFailure { err ->
                _uiMessages.tryEmit(err.localizedMessage ?: "Failed to create task.")
            }
        }
    }

    fun updateTask(
        existing: FirestoreTask,
        title: String,
        description: String,
        priority: SmartTaskPriority,
        dueDate: String?,
        dueTime: String?,
        reminderEnabled: Boolean
    ) {
        if (title.isBlank()) return
        viewModelScope.launch {
            val result = firestoreTaskRepository.updateTask(
                existing = existing,
                title = title,
                description = description,
                priority = priority,
                dueDate = dueDate,
                dueTime = dueTime,
                reminderEnabled = reminderEnabled,
                completed = existing.completed
            )
            result.onSuccess { updated ->
                when (reminderScheduler.scheduleReminder(updated)) {
                    is ReminderScheduleOutcome.Scheduled ->
                        _uiMessages.tryEmit("Task updated & reminder scheduled")
                    is ReminderScheduleOutcome.PermissionMissing -> {
                        _requestNotificationPermission.tryEmit(Unit)
                        _uiMessages.tryEmit("Task updated. Allow notifications to receive the reminder.")
                    }
                    else -> _uiMessages.tryEmit("Task updated")
                }
            }.onFailure { err ->
                _uiMessages.tryEmit(err.localizedMessage ?: "Failed to update task.")
            }
        }
    }

    fun toggleTask(taskId: String, completed: Boolean) {
        if (taskId.isBlank()) return
        viewModelScope.launch {
            val result = firestoreTaskRepository.setTaskCompleted(taskId, completed)
            result.onSuccess {
                if (completed) {
                    reminderScheduler.cancelReminder(taskId)
                    _uiMessages.tryEmit("Task completed")
                } else {
                    val target = tasks.value.firstOrNull { it.id == taskId }
                    if (target != null) {
                        val outcome = reminderScheduler.scheduleReminder(target.copy(completed = false))
                        if (outcome is ReminderScheduleOutcome.PermissionMissing) {
                            _requestNotificationPermission.tryEmit(Unit)
                        }
                    }
                    _uiMessages.tryEmit("Task reopened")
                }
            }.onFailure { err ->
                _uiMessages.tryEmit(err.localizedMessage ?: "Failed to update task.")
            }
        }
    }

    fun requestDeleteTask(task: FirestoreTask) {
        _pendingTaskDeleteConfirmation.value = PendingTaskDeleteConfirmation(
            taskId = task.id,
            title = task.title,
            priority = task.priority,
            scheduleLabel = task.scheduleDisplayLabel()
        )
    }

    fun confirmDeleteTask() {
        val pending = _pendingTaskDeleteConfirmation.value ?: return
        _pendingTaskDeleteConfirmation.value = null
        viewModelScope.launch {
            val result = firestoreTaskRepository.deleteTask(pending.taskId)
            result.onSuccess {
                reminderScheduler.cancelReminder(pending.taskId)
                _uiMessages.tryEmit("Deleted '${pending.title}'")
            }.onFailure { err ->
                _uiMessages.tryEmit(err.localizedMessage ?: "Failed to delete task.")
            }
        }
    }

    fun dismissDeleteTask() {
        _pendingTaskDeleteConfirmation.value = null
    }

    fun clearCompletedTasks() {
        viewModelScope.launch {
            val result = firestoreTaskRepository.clearCompletedTasks()
            result.onSuccess { deletedIds ->
                deletedIds.forEach { reminderScheduler.cancelReminder(it) }
                if (deletedIds.isNotEmpty()) {
                    _uiMessages.tryEmit("Cleared ${deletedIds.size} completed task(s)")
                }
            }.onFailure { err ->
                _uiMessages.tryEmit(err.localizedMessage ?: "Failed to clear completed tasks.")
            }
        }
    }

    fun addMemory(category: String, content: String) {
        if (content.isBlank()) return
        viewModelScope.launch {
            val result = firestoreMemoryRepository.addMemory(
                category = category,
                content = content,
                source = FirestoreMemory.MEMORY_SOURCE_MANUAL
            )
            result.onSuccess {
                _uiMessages.tryEmit("Memory saved securely")
            }.onFailure { err ->
                _uiMessages.tryEmit(err.localizedMessage ?: "Failed to save memory.")
            }
        }
    }

    fun updateMemory(memoryId: String, category: String, content: String) {
        if (content.isBlank()) return
        viewModelScope.launch {
            val result = firestoreMemoryRepository.updateMemory(memoryId, category, content)
            result.onSuccess {
                _uiMessages.tryEmit("Memory updated")
            }.onFailure { err ->
                _uiMessages.tryEmit(err.localizedMessage ?: "Failed to update memory.")
            }
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            val result = firestoreMemoryRepository.deleteMemory(memoryId)
            result.onSuccess {
                _uiMessages.tryEmit("Memory deleted")
            }.onFailure { err ->
                _uiMessages.tryEmit(err.localizedMessage ?: "Failed to delete memory.")
            }
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            val result = firestoreMemoryRepository.clearAllMemories()
            result.onSuccess {
                _pendingMemorySuggestion.value = null
                _uiMessages.tryEmit("Memory Vault cleared")
            }.onFailure { err ->
                _uiMessages.tryEmit(err.localizedMessage ?: "Failed to clear Memory Vault.")
            }
        }
    }

    fun updateUserName(name: String) {
        viewModelScope.launch { settingsRepository.updateUserName(name) }
    }

    fun updateLanguageMode(mode: LanguageMode) {
        viewModelScope.launch {
            settingsRepository.updateLanguageMode(mode)
            if (mode == LanguageMode.HINDI) {
                settingsRepository.updateVoiceLanguage(VoiceLanguage.HI_IN)
            } else if (mode == LanguageMode.ENGLISH && settings.value.voiceLanguage == VoiceLanguage.HI_IN) {
                settingsRepository.updateVoiceLanguage(VoiceLanguage.EN_IN)
            }
        }
    }

    fun updateVoiceLanguage(voiceLanguage: VoiceLanguage) {
        viewModelScope.launch { settingsRepository.updateVoiceLanguage(voiceLanguage) }
    }

    fun updatePersonalityStyle(style: PersonalityStyle) {
        viewModelScope.launch { settingsRepository.updatePersonalityStyle(style) }
    }

    fun updateAutoSpeakReplies(enabled: Boolean) {
        if (!enabled) {
            voiceManager.stopSpeaking()
        }
        viewModelScope.launch { settingsRepository.updateAutoSpeakReplies(enabled) }
    }

    fun signOut(context: Context) {
        viewModelScope.launch {
            activeGenerationJob?.cancel()
            memoryExtractionJob?.cancel()
            voiceManager.stopSpeaking()
            reminderScheduler.cancelAllReminders()
            GoogleAuthHelper.signOut(context, Firebase.auth)
        }
    }

    override fun onCleared() {
        super.onCleared()
        voiceManager.destroy()
    }

    companion object {
        fun factory(
            application: Application,
            userId: String
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                JarvisViewModel(
                    application = application,
                    userId = userId
                )
            }
        }
    }
}
