package com.example

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.AppLanguage
import com.example.presentation.VoiceEasyViewModel
import com.example.presentation.apps.AppsScreen
import com.example.presentation.assistant.AssistantChatScreen
import com.example.presentation.assistant.HomeDashboardScreen
import com.example.presentation.commands.CommandCenterScreen
import com.example.presentation.editor.EditorScreen
import com.example.presentation.floating.FloatingLensScreen
import com.example.presentation.history.CommandHistoryTab
import com.example.presentation.history.HistoryScreen
import com.example.presentation.home.RecordScreen
import com.example.presentation.models.ModelsScreen
import com.example.presentation.settings.SettingsScreen
import com.example.service.AssistantAccessibilityService
import com.example.service.FloatingAssistantService
import com.example.ui.components.stringsFor
import com.example.ui.theme.VoiceEasyTheme

private enum class AppTab(
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val labelAr: String,
    val labelEn: String,
    val testTag: String,
) {
    HOME(Icons.Filled.Home, Icons.Outlined.Home, "الرئيسية", "Home", "nav_home"),
    ASSISTANT(Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "المساعد", "Assistant", "nav_assistant"),
    DICTATE(Icons.Filled.Mic, Icons.Outlined.Mic, "الإملاء", "Dictate", "nav_record"),
    COMMANDS(Icons.Filled.Terminal, Icons.Outlined.Terminal, "الأوامر", "Commands", "nav_commands"),
    APPS(Icons.Filled.Apps, Icons.Outlined.Apps, "التطبيقات", "Apps", "nav_apps"),
    HISTORY(Icons.Filled.History, Icons.Outlined.History, "السجل", "History", "nav_history"),
}

private enum class SecondaryScreen {
    NONE,
    FLOATING_LENS,
    MODELS,
    SETTINGS,
}

class MainActivity : ComponentActivity() {

    private val viewModel: VoiceEasyViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val prefs by viewModel.prefs.collectAsStateWithLifecycle()
            VoiceEasyTheme(
                themeMode = prefs.themeMode,
                appLanguage = prefs.appLanguage,
                fontScaleLevel = prefs.fontScaleLevel,
            ) {
                AlawniVoiceRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun AlawniVoiceRoot(viewModel: VoiceEasyViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val models by viewModel.models.collectAsStateWithLifecycle()
    val history by viewModel.historyItems.collectAsStateWithLifecycle()
    val commandLogs by viewModel.commandLogs.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmationText.collectAsStateWithLifecycle()
    val isCommandListening by viewModel.isCommandListening.collectAsStateWithLifecycle()
    val commandPartialText by viewModel.commandPartialText.collectAsStateWithLifecycle()
    val isServiceRunning by viewModel.isServiceRunning.collectAsStateWithLifecycle()
    val isBubbleVisible by viewModel.isBubbleVisible.collectAsStateWithLifecycle()
    val waveformBars by viewModel.waveformBars.collectAsStateWithLifecycle()
    val elapsedMs by viewModel.elapsedMs.collectAsStateWithLifecycle()

    val ar = prefs.appLanguage == AppLanguage.ARABIC
    val strings = remember(prefs.appLanguage) { stringsFor(prefs.appLanguage) }
    var currentTab by remember { mutableStateOf(AppTab.HOME) }
    var secondaryScreen by remember { mutableStateOf(SecondaryScreen.NONE) }
    var historySubTab by remember { mutableIntStateOf(0) } // 0 = Transcripts, 1 = Commands
    var showMicRationale by remember { mutableStateOf(false) }
    var permissionTick by remember { mutableIntStateOf(0) }
    var didAutoStart by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Refresh permission statuses & recover any stale recording state whenever resuming
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionTick++
                viewModel.ensureRecordingStateConsistent()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val hasMicPermission = remember(permissionTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }
    val hasOverlayPermission = remember(permissionTick) {
        Settings.canDrawOverlays(context)
    }
    val hasNotificationPermission = remember(permissionTick) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
    val isAccessibilityEnabled = remember(permissionTick) {
        AssistantAccessibilityService.isEnabled
    }

    LaunchedEffect(prefs.overlayAutoStart, hasOverlayPermission) {
        if (!didAutoStart && prefs.overlayAutoStart && hasOverlayPermission && !FloatingAssistantService.isRunning) {
            didAutoStart = true
            FloatingAssistantService.startService(context, FloatingAssistantService.ACTION_START)
        }
    }

    fun copyText(text: String) {
        if (text.isBlank()) return
        val cb = context.getSystemService(ClipboardManager::class.java)
        cb?.setPrimaryClip(ClipData.newPlainText("ALAWNI VOICE", text))
        viewModel.notifyMessage(strings.copiedToast)
    }

    fun shareText(text: String) {
        if (text.isBlank()) return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, strings.share))
    }

    LaunchedEffect(Unit) {
        viewModel.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }
    LaunchedEffect(Unit) {
        viewModel.copyEvents.collect { txt -> copyText(txt) }
    }
    LaunchedEffect(Unit) {
        viewModel.navigateDictateEvents.collect {
            secondaryScreen = SecondaryScreen.NONE
            currentTab = AppTab.DICTATE
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionTick++
        if (granted) {
            if (currentTab == AppTab.ASSISTANT) {
                viewModel.startAssistantVoiceListening()
            } else {
                viewModel.startRecording()
            }
        } else {
            viewModel.notifyMessage(strings.micPermissionDenied)
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        permissionTick++
        if (!granted) {
            viewModel.notifyMessage(
                if (ar) "تم رفض إذن الإشعارات — قد لا يظهر الإشعار الدائم."
                else "Notification permission denied — persistent bar may be hidden.",
            )
        }
    }

    fun requestStartRecording() {
        if (hasMicPermission) {
            viewModel.startRecording()
        } else {
            showMicRationale = true
        }
    }

    fun openOverlayPermissionSettings() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        )
        context.startActivity(intent)
    }

    fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.notifyMessage(if (ar) "إذن الإشعارات مفعّل" else "Notifications enabled")
        }
    }

    fun openAccessibilitySettings() {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun startFloatingService() {
        if (!hasOverlayPermission) {
            viewModel.notifyMessage(
                if (ar) "امنح إذن الظهور فوق التطبيقات أولاً." else "Grant overlay permission first.",
            )
            openOverlayPermissionSettings()
            return
        }
        FloatingAssistantService.startService(context, FloatingAssistantService.ACTION_START)
    }

    fun toggleFloatingService() {
        if (isServiceRunning) {
            FloatingAssistantService.stopService(context)
        } else {
            startFloatingService()
        }
    }

    if (showMicRationale) {
        AlertDialog(
            onDismissRequest = { showMicRationale = false },
            title = { Text(strings.micRationaleTitle) },
            text = { Text(strings.micRationaleBody) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showMicRationale = false
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier.testTag("grant_mic_permission_button"),
                ) {
                    Text(strings.grantPermission)
                }
            },
            dismissButton = {
                TextButton(onClick = { showMicRationale = false }) {
                    Text(strings.dismiss)
                }
            },
        )
    }

    // Secondary full-screen views (Editor / Floating Lens / Models / Settings)
    val editing = uiState.editingItem
    if (editing != null) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
        ) { innerPadding ->
            EditorScreen(
                item = editing,
                strings = strings,
                onBack = viewModel::closeItemEditor,
                onSave = viewModel::saveEditedItem,
                onCopy = ::copyText,
                onShare = ::shareText,
                onDelete = viewModel::deleteItem,
                modifier = Modifier.padding(innerPadding),
            )
        }
        return
    }

    if (secondaryScreen != SecondaryScreen.NONE) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
        ) { innerPadding ->
            when (secondaryScreen) {
                SecondaryScreen.FLOATING_LENS -> FloatingLensScreen(
                    prefs = prefs,
                    isServiceRunning = isServiceRunning,
                    isBubbleVisible = isBubbleVisible,
                    hasOverlayPermission = hasOverlayPermission,
                    hasNotificationPermission = hasNotificationPermission,
                    isAccessibilityEnabled = isAccessibilityEnabled,
                    onBack = { secondaryScreen = SecondaryScreen.NONE },
                    onStartService = ::startFloatingService,
                    onStopService = { FloatingAssistantService.stopService(context) },
                    onToggleBubbleVisibility = {
                        FloatingAssistantService.startService(
                            context,
                            FloatingAssistantService.ACTION_TOGGLE_BUBBLE,
                        )
                    },
                    onRequestOverlayPermission = ::openOverlayPermissionSettings,
                    onRequestNotificationPermission = ::requestNotificationPermission,
                    onOpenAccessibilitySettings = ::openAccessibilitySettings,
                    onSetOverlayAutoStart = viewModel::setOverlayAutoStart,
                    onSetOverlaySizeDp = viewModel::setOverlaySizeDp,
                    onSetOverlayOpacity = viewModel::setOverlayOpacity,
                    onSetListenTimeoutSeconds = viewModel::setListenTimeoutSeconds,
                    modifier = Modifier.padding(innerPadding),
                )

                SecondaryScreen.MODELS -> {
                    androidx.activity.compose.BackHandler {
                        secondaryScreen = SecondaryScreen.NONE
                    }
                    ModelsScreen(
                        modelStatuses = models,
                        availableStorageBytes = uiState.availableStorageBytes,
                        appLanguage = prefs.appLanguage,
                        strings = strings,
                        onDownload = viewModel::downloadModel,
                        onPause = viewModel::pauseModelDownload,
                        onCancel = viewModel::cancelModelDownload,
                        onDelete = viewModel::deleteModel,
                        modifier = Modifier.padding(innerPadding),
                    )
                }

                SecondaryScreen.SETTINGS -> SettingsScreen(
                    prefs = prefs,
                    strings = strings,
                    onSetAppLanguage = viewModel::setAppLanguage,
                    onSetRecognitionLanguage = viewModel::setRecognitionLanguage,
                    onSetThemeMode = viewModel::setThemeMode,
                    onSetPerformanceMode = viewModel::setPerformanceMode,
                    onSetSaveAudio = viewModel::setSaveOriginalAudio,
                    onSetAutoSave = viewModel::setAutoSaveTranscriptions,
                    onSetHapticFeedback = viewModel::setHapticFeedback,
                    onSetVoiceFeedbackTts = viewModel::setVoiceFeedbackTts,
                    onSetFontScaleLevel = viewModel::setFontScaleLevel,
                    onOpenFloatingLens = { secondaryScreen = SecondaryScreen.FLOATING_LENS },
                    onOpenModels = {
                        viewModel.refreshStorageAndModels()
                        secondaryScreen = SecondaryScreen.MODELS
                    },
                    onClearAllData = viewModel::clearAllAppData,
                    onBack = { secondaryScreen = SecondaryScreen.NONE },
                    modifier = Modifier.padding(innerPadding),
                )

                SecondaryScreen.NONE -> Unit
            }
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            val label = if (ar) tab.labelAr else tab.labelEn
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = label,
                                    )
                                },
                                label = {
                                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            val label = if (ar) tab.labelAr else tab.labelEn
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = label,
                                    )
                                },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                when (currentTab) {
                    AppTab.HOME -> HomeDashboardScreen(
                        appLanguage = prefs.appLanguage,
                        engineAvailability = uiState.engineAvailability,
                        isServiceRunning = isServiceRunning,
                        isBubbleVisible = isBubbleVisible,
                        hasMicPermission = hasMicPermission,
                        hasOverlayPermission = hasOverlayPermission,
                        hasNotificationPermission = hasNotificationPermission,
                        isAccessibilityEnabled = isAccessibilityEnabled,
                        isModelReady = viewModel.isModelReadyForCurrentLanguage(),
                        lastCommand = commandLogs.firstOrNull(),
                        recentTranscripts = history,
                        onToggleService = ::toggleFloatingService,
                        onRequestMicPermission = { showMicRationale = true },
                        onRequestOverlayPermission = ::openOverlayPermissionSettings,
                        onRequestNotificationPermission = ::requestNotificationPermission,
                        onOpenAccessibilitySettings = ::openAccessibilitySettings,
                        onOpenAssistant = { currentTab = AppTab.ASSISTANT },
                        onOpenDictation = { currentTab = AppTab.DICTATE },
                        onOpenCommands = { currentTab = AppTab.COMMANDS },
                        onOpenFloatingLens = { secondaryScreen = SecondaryScreen.FLOATING_LENS },
                        onOpenModels = {
                            viewModel.refreshStorageAndModels()
                            secondaryScreen = SecondaryScreen.MODELS
                        },
                        onOpenSettings = { secondaryScreen = SecondaryScreen.SETTINGS },
                        onOpenTranscript = viewModel::openItemForEditing,
                    )

                    AppTab.ASSISTANT -> AssistantChatScreen(
                        appLanguage = prefs.appLanguage,
                        logs = commandLogs,
                        pendingConfirmationText = pendingConfirmation,
                        voiceFeedbackEnabled = prefs.voiceFeedbackTts,
                        isListening = isCommandListening,
                        partialText = commandPartialText,
                        onExecuteCommand = { viewModel.executeCommand(it) },
                        onConfirmPendingCommand = viewModel::confirmPendingCommand,
                        onDismissPendingCommand = viewModel::dismissPendingCommand,
                        onStartVoiceDictation = {
                            if (hasMicPermission) {
                                viewModel.toggleAssistantVoiceListening()
                            } else {
                                showMicRationale = true
                            }
                        },
                    )

                    AppTab.DICTATE -> RecordScreen(
                        uiState = uiState,
                        strings = strings,
                        appLanguage = prefs.appLanguage,
                        selectedLangCode = prefs.recognitionLanguage,
                        isModelReady = viewModel.isModelReadyForCurrentLanguage(),
                        waveformBars = waveformBars,
                        elapsedMs = elapsedMs,
                        recentHistory = history,
                        onSelectLanguage = viewModel::setRecognitionLanguage,
                        onStartRecording = ::requestStartRecording,
                        onPauseRecording = viewModel::pauseRecording,
                        onResumeRecording = viewModel::resumeRecording,
                        onStopRecording = viewModel::stopRecording,
                        onCancelRecording = viewModel::cancelRecording,
                        onTextChange = viewModel::updateCommittedText,
                        onUndo = viewModel::undoTextEdit,
                        onCopy = ::copyText,
                        onShare = ::shareText,
                        onSave = { viewModel.saveCurrentTranscript() },
                        onClear = viewModel::clearTranscript,
                        onDismissError = viewModel::dismissError,
                        onNavigateToModels = {
                            viewModel.refreshStorageAndModels()
                            secondaryScreen = SecondaryScreen.MODELS
                        },
                        onNavigateToHistory = {
                            historySubTab = 0
                            currentTab = AppTab.HISTORY
                        },
                        onNavigateToSettings = { secondaryScreen = SecondaryScreen.SETTINGS },
                        onOpenHistoryItem = viewModel::openItemForEditing,
                    )

                    AppTab.COMMANDS -> CommandCenterScreen(
                        appLanguage = prefs.appLanguage,
                        onExecuteCommand = { cmd ->
                            viewModel.executeCommand(cmd)
                            currentTab = AppTab.ASSISTANT
                        },
                    )

                    AppTab.APPS -> AppsScreen(
                        appLanguage = prefs.appLanguage,
                        onMessage = viewModel::notifyMessage,
                    )

                    AppTab.HISTORY -> {
                        val tabsHeader: @Composable () -> Unit = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = historySubTab == 0,
                                    onClick = { historySubTab = 0 },
                                    label = { Text(if (ar) "التفريغات الصوتية" else "Transcripts") },
                                    modifier = Modifier.testTag("history_tab_transcripts"),
                                )
                                FilterChip(
                                    selected = historySubTab == 1,
                                    onClick = { historySubTab = 1 },
                                    label = { Text(if (ar) "سجل الأوامر" else "Commands") },
                                    modifier = Modifier.testTag("history_tab_commands"),
                                )
                            }
                        }
                        if (historySubTab == 0) {
                            HistoryScreen(
                                items = history,
                                searchQuery = uiState.searchQuery,
                                sortOrder = uiState.sortOrder,
                                strings = strings,
                                onSearchChange = viewModel::setSearchQuery,
                                onSortChange = viewModel::setSortOrder,
                                onOpenItem = viewModel::openItemForEditing,
                                onCopy = ::copyText,
                                onShare = ::shareText,
                                onRename = viewModel::renameItem,
                                onDelete = viewModel::deleteItem,
                                headerContent = tabsHeader,
                            )
                        } else {
                            CommandHistoryTab(
                                logs = commandLogs,
                                appLanguage = prefs.appLanguage,
                                onReplayCommand = { cmd ->
                                    viewModel.executeCommand(cmd)
                                    currentTab = AppTab.ASSISTANT
                                },
                                onDeleteLog = viewModel::deleteCommandLog,
                                onClearAllLogs = viewModel::clearAllCommandLogs,
                                headerContent = tabsHeader,
                            )
                        }
                    }
                }
            }
        }
    }
}
