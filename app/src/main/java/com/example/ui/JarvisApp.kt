package com.example.ui

import android.Manifest
import android.app.Application
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionEntity
import com.example.data.memory.FirestoreMemory
import com.example.data.memory.MemoryUiState
import com.example.data.memory.PendingMemorySuggestion
import com.example.data.preferences.UserSettings
import com.example.data.preferences.VoiceLanguage
import com.example.data.task.FirestoreTask
import com.example.data.task.PendingTaskDeleteConfirmation
import com.example.data.task.TaskUiState
import com.example.firebase.authStateFlow
import com.example.ui.components.JarvisSidebarContent
import com.example.ui.components.JarvisStatusBadge
import com.example.ui.components.icon
import com.example.ui.components.jarvisHudBackground
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TasksScreen
import com.example.ui.theme.CyanGlow
import com.example.ui.theme.DeepCobaltContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MidnightSurface
import com.example.voice.VoiceAssistantState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

@Composable
fun JarvisApp(
    openTasksInitially: Boolean = false,
    onNotificationHandled: () -> Unit = {}
) {
    val auth = remember { Firebase.auth }
    val currentUser by authStateFlow(auth).collectAsStateWithLifecycle(initialValue = auth.currentUser)

    if (currentUser == null) {
        AuthScreen()
    } else {
        val user = currentUser!!
        key(user.uid) {
            val application = LocalContext.current.applicationContext as Application
            val viewModel: JarvisViewModel = viewModel(
                key = user.uid,
                factory = JarvisViewModel.factory(application, user.uid)
            )
            JarvisAuthenticatedApp(
                currentUser = user,
                viewModel = viewModel,
                openTasksInitially = openTasksInitially,
                onNotificationHandled = onNotificationHandled
            )
        }
    }
}

@Composable
private fun JarvisAuthenticatedApp(
    currentUser: FirebaseUser,
    viewModel: JarvisViewModel,
    openTasksInitially: Boolean,
    onNotificationHandled: () -> Unit
) {
    val context = LocalContext.current
    val currentSection by viewModel.currentSection.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val activeSessionId by viewModel.activeSessionId.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val taskUiState by viewModel.taskUiState.collectAsStateWithLifecycle()
    val tasks by viewModel.tasks.collectAsStateWithLifecycle()
    val memoryUiState by viewModel.memoryUiState.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val pendingMemorySuggestion by viewModel.pendingMemorySuggestion.collectAsStateWithLifecycle()
    val pendingTaskDelete by viewModel.pendingTaskDeleteConfirmation.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val chatInput by viewModel.chatInput.collectAsStateWithLifecycle()
    val generationState by viewModel.generationState.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val pendingTaskCount = tasks.count { !it.completed }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onNotificationPermissionResult(granted)
    }

    LaunchedEffect(openTasksInitially) {
        if (openTasksInitially) {
            viewModel.navigateTo(JarvisSection.TASKS)
            onNotificationHandled()
        }
    }

    LaunchedEffect(viewModel) {
        launch {
            viewModel.uiMessages.collect { message ->
                snackbarHostState.showSnackbar(message)
            }
        }
        launch {
            viewModel.requestNotificationPermission.collect {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !viewModel.hasNotificationPermission()
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
        }
    }

    BackHandler(enabled = currentSection != JarvisSection.HOME) {
        viewModel.navigateTo(JarvisSection.HOME)
    }

    val showSnackbar: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.showSnackbar(msg)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .jarvisHudBackground()
    ) {
        val usePermanentSidebar = maxWidth >= 840.dp
        val useNavigationRail = maxWidth in 600.dp..839.dp

        if (usePermanentSidebar) {
            PermanentNavigationDrawer(
                drawerContent = {
                    PermanentDrawerSheet(
                        drawerContainerColor = Color.Transparent,
                        modifier = Modifier.width(292.dp)
                    ) {
                        JarvisSidebarContent(
                            currentSection = currentSection,
                            sessions = sessions,
                            activeSessionId = activeSessionId,
                            pendingTaskCount = pendingTaskCount,
                            memoryCount = memories.size,
                            isLiveAiEnabled = viewModel.isLiveAiEnabled,
                            onSelectSection = viewModel::navigateTo,
                            onNewChat = viewModel::startNewChat,
                            onOpenSession = viewModel::openSession,
                            onDeleteSession = viewModel::deleteSession
                        )
                    }
                }
            ) {
                JarvisScaffoldShell(
                    currentSection = currentSection,
                    showMenuButton = false,
                    showBottomBar = false,
                    showRail = false,
                    isLiveAiEnabled = viewModel.isLiveAiEnabled,
                    snackbarHostState = snackbarHostState,
                    onMenuClick = {},
                    onSelectSection = viewModel::navigateTo
                ) { contentModifier ->
                    JarvisActiveScreen(
                        currentSection = currentSection,
                        currentUser = currentUser,
                        viewModel = viewModel,
                        sessions = sessions,
                        activeSessionId = activeSessionId,
                        messages = messages,
                        taskUiState = taskUiState,
                        tasks = tasks,
                        memoryUiState = memoryUiState,
                        memories = memories,
                        pendingMemorySuggestion = pendingMemorySuggestion,
                        pendingTaskDelete = pendingTaskDelete,
                        settings = settings,
                        chatInput = chatInput,
                        generationState = generationState,
                        voiceState = voiceState,
                        onSignOut = { viewModel.signOut(context) },
                        onShowSnackbar = showSnackbar,
                        modifier = contentModifier
                    )
                }
            }
        } else {
            val drawerState = rememberDrawerState(DrawerValue.Closed)
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        drawerContainerColor = Color.Transparent,
                        modifier = Modifier.width(292.dp)
                    ) {
                        JarvisSidebarContent(
                            currentSection = currentSection,
                            sessions = sessions,
                            activeSessionId = activeSessionId,
                            pendingTaskCount = pendingTaskCount,
                            memoryCount = memories.size,
                            isLiveAiEnabled = viewModel.isLiveAiEnabled,
                            onSelectSection = { section ->
                                viewModel.navigateTo(section)
                                scope.launch { drawerState.close() }
                            },
                            onNewChat = {
                                viewModel.startNewChat()
                                scope.launch { drawerState.close() }
                            },
                            onOpenSession = { id ->
                                viewModel.openSession(id)
                                scope.launch { drawerState.close() }
                            },
                            onDeleteSession = viewModel::deleteSession
                        )
                    }
                }
            ) {
                JarvisScaffoldShell(
                    currentSection = currentSection,
                    showMenuButton = true,
                    showBottomBar = !useNavigationRail,
                    showRail = useNavigationRail,
                    isLiveAiEnabled = viewModel.isLiveAiEnabled,
                    snackbarHostState = snackbarHostState,
                    onMenuClick = { scope.launch { drawerState.open() } },
                    onSelectSection = viewModel::navigateTo
                ) { contentModifier ->
                    JarvisActiveScreen(
                        currentSection = currentSection,
                        currentUser = currentUser,
                        viewModel = viewModel,
                        sessions = sessions,
                        activeSessionId = activeSessionId,
                        messages = messages,
                        taskUiState = taskUiState,
                        tasks = tasks,
                        memoryUiState = memoryUiState,
                        memories = memories,
                        pendingMemorySuggestion = pendingMemorySuggestion,
                        pendingTaskDelete = pendingTaskDelete,
                        settings = settings,
                        chatInput = chatInput,
                        generationState = generationState,
                        voiceState = voiceState,
                        onSignOut = { viewModel.signOut(context) },
                        onShowSnackbar = showSnackbar,
                        modifier = contentModifier
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JarvisScaffoldShell(
    currentSection: JarvisSection,
    showMenuButton: Boolean,
    showBottomBar: Boolean,
    showRail: Boolean,
    isLiveAiEnabled: Boolean,
    snackbarHostState: SnackbarHostState,
    onMenuClick: () -> Unit,
    onSelectSection: (JarvisSection) -> Unit,
    content: @Composable (Modifier) -> Unit
) {
    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MidnightSurface.copy(alpha = 0.88f),
                    titleContentColor = CyanGlow
                ),
                navigationIcon = {
                    if (showMenuButton) {
                        IconButton(
                            onClick = onMenuClick,
                            modifier = Modifier.testTag("open_sidebar_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = stringResource(R.string.cd_open_menu),
                                tint = ElectricCyan
                            )
                        }
                    }
                },
                title = {
                    Text(
                        text = if (currentSection == JarvisSection.HOME) "JARVIS" else "JARVIS • ${currentSection.label}",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    JarvisStatusBadge(isLiveAiEnabled = isLiveAiEnabled)
                    Spacer(modifier = Modifier.width(12.dp))
                }
            )
        },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(
                    containerColor = MidnightSurface
                ) {
                    JarvisSection.entries.forEach { section ->
                        val selected = currentSection == section
                        NavigationBarItem(
                            selected = selected,
                            onClick = { onSelectSection(section) },
                            icon = {
                                Icon(
                                    imageVector = section.icon(selected),
                                    contentDescription = section.label
                                )
                            },
                            label = {
                                Text(
                                    text = section.label,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ElectricCyan,
                                selectedTextColor = CyanGlow,
                                indicatorColor = DeepCobaltContainer
                            ),
                            modifier = Modifier.testTag("bottom_nav_${section.name.lowercase()}")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (showRail) {
                NavigationRail(
                    containerColor = MidnightSurface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    JarvisSection.entries.forEach { section ->
                        val selected = currentSection == section
                        NavigationRailItem(
                            selected = selected,
                            onClick = { onSelectSection(section) },
                            icon = {
                                Icon(
                                    imageVector = section.icon(selected),
                                    contentDescription = section.label
                                )
                            },
                            label = { Text(section.label) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = ElectricCyan,
                                selectedTextColor = CyanGlow,
                                indicatorColor = DeepCobaltContainer
                            )
                        )
                    }
                }
            }
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                content(Modifier.fillMaxSize())
            }
        }
    }
}

@Composable
private fun JarvisActiveScreen(
    currentSection: JarvisSection,
    currentUser: FirebaseUser,
    viewModel: JarvisViewModel,
    sessions: List<ChatSessionEntity>,
    activeSessionId: Long?,
    messages: List<ChatMessageEntity>,
    taskUiState: TaskUiState,
    tasks: List<FirestoreTask>,
    memoryUiState: MemoryUiState,
    memories: List<FirestoreMemory>,
    pendingMemorySuggestion: PendingMemorySuggestion?,
    pendingTaskDelete: PendingTaskDeleteConfirmation?,
    settings: UserSettings,
    chatInput: String,
    generationState: ChatGenerationState,
    voiceState: VoiceAssistantState,
    onSignOut: () -> Unit,
    onShowSnackbar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    when (currentSection) {
        JarvisSection.HOME -> HomeScreen(
            settings = settings,
            tasks = tasks,
            memories = memories,
            sessions = sessions,
            isLiveAiEnabled = viewModel.isLiveAiEnabled,
            onNavigate = viewModel::navigateTo,
            onQuickPrompt = viewModel::sendQuickPrompt,
            onNewChat = viewModel::startNewChat,
            onOpenSession = viewModel::openSession,
            onToggleTask = viewModel::toggleTask,
            modifier = modifier
        )

        JarvisSection.CHAT -> ChatScreen(
            sessions = sessions,
            activeSessionId = activeSessionId,
            messages = messages,
            chatInput = chatInput,
            generationState = generationState,
            voiceState = voiceState,
            pendingMemorySuggestion = pendingMemorySuggestion,
            pendingTaskDelete = pendingTaskDelete,
            settings = settings,
            onChatInputChange = viewModel::updateChatInput,
            onSendMessage = { viewModel.sendMessage() },
            onRetryError = viewModel::retryLastPrompt,
            onDismissError = viewModel::dismissChatError,
            onNewChat = viewModel::startNewChat,
            onOpenSession = viewModel::openSession,
            onDeleteSession = viewModel::deleteSession,
            onChangeLanguageMode = viewModel::updateLanguageMode,
            onCycleVoiceLanguage = {
                val entries = VoiceLanguage.entries
                val next = entries[(entries.indexOf(settings.voiceLanguage) + 1) % entries.size]
                viewModel.updateVoiceLanguage(next)
            },
            onToggleAutoSpeak = viewModel::updateAutoSpeakReplies,
            onToggleVoiceListening = viewModel::startOrToggleVoiceListening,
            onCancelVoiceListening = viewModel::cancelVoiceListening,
            onStopVoicePlayback = viewModel::stopVoicePlayback,
            onSpeakMessage = viewModel::speakMessage,
            onMicPermissionDenied = viewModel::onMicrophonePermissionDenied,
            onDismissVoiceError = viewModel::dismissVoiceError,
            onRequestSaveToMemory = viewModel::requestSaveMessageToMemory,
            onApproveMemorySuggestion = viewModel::approveMemorySuggestion,
            onDismissMemorySuggestion = viewModel::dismissMemorySuggestion,
            onConfirmDeleteTask = viewModel::confirmDeleteTask,
            onDismissDeleteTask = viewModel::dismissDeleteTask,
            onShowSnackbar = onShowSnackbar,
            modifier = modifier
        )

        JarvisSection.TASKS -> TasksScreen(
            taskUiState = taskUiState,
            hasNotificationPermission = viewModel.hasNotificationPermission(),
            onCreateTask = viewModel::createTask,
            onUpdateTask = viewModel::updateTask,
            onToggleTask = viewModel::toggleTask,
            onDeleteTask = { task ->
                viewModel.requestDeleteTask(task)
                viewModel.confirmDeleteTask()
            },
            onClearCompleted = viewModel::clearCompletedTasks,
            onAskJarvisPrioritize = {
                viewModel.sendQuickPrompt("Summarize my current tasks and recommend which one I should focus on first.")
            },
            onNotificationPermissionResult = viewModel::onNotificationPermissionResult,
            modifier = modifier
        )

        JarvisSection.MEMORY -> MemoryScreen(
            memoryUiState = memoryUiState,
            onAddMemory = viewModel::addMemory,
            onUpdateMemory = viewModel::updateMemory,
            onDeleteMemory = viewModel::deleteMemory,
            modifier = modifier
        )

        JarvisSection.SETTINGS -> SettingsScreen(
            settings = settings,
            userEmail = currentUser.email,
            userDisplayName = currentUser.displayName,
            isLiveAiEnabled = viewModel.isLiveAiEnabled,
            onUpdateUserName = viewModel::updateUserName,
            onUpdateLanguageMode = viewModel::updateLanguageMode,
            onUpdateVoiceLanguage = viewModel::updateVoiceLanguage,
            onUpdatePersonalityStyle = viewModel::updatePersonalityStyle,
            onUpdateAutoSpeakReplies = viewModel::updateAutoSpeakReplies,
            onClearAllChats = viewModel::clearAllChats,
            onClearAllMemories = viewModel::clearAllMemories,
            onSignOut = onSignOut,
            onShowSnackbar = onShowSnackbar,
            modifier = modifier
        )
    }
}
