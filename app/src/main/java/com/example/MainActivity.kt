package com.example

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.analytics.RappelAnalytics
import com.example.notifications.NotificationHelper
import com.example.ui.RappelTab
import com.example.ui.RappelViewModel
import com.example.ui.components.BotanicalBackground
import com.example.ui.components.FloatingBottomCapsule
import com.example.ui.components.InAppAlarmPopupBanner
import com.example.ui.components.OnboardingTutorialOverlay
import com.example.ui.components.TutorialTargetKey
import com.example.ui.screens.AllTasksScreen
import com.example.ui.screens.TodayScreen
import com.example.ui.sheets.RescheduleCompletedSheet
import com.example.ui.sheets.SettingsSheet
import com.example.ui.sheets.ShareAppSheet
import com.example.ui.sheets.SnoozeSheet
import com.example.ui.sheets.TaskEditorSheet
import com.example.ui.theme.RappelTheme
import com.example.ui.theme.rappelColors
import com.example.update.AppUpdateInstaller

class MainActivity : ComponentActivity() {

    private var updateTriggerCounter by mutableIntStateOf(0)
    private var pendingStartDownloadNow by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        handleIncomingUpdateIntent(intent)

        setContent {
            RappelApp(
                updateTriggerCount = updateTriggerCounter,
                onConsumeStartDownloadNow = {
                    val value = pendingStartDownloadNow
                    pendingStartDownloadNow = false
                    value
                },
                onOpenAppNotificationSettings = { openNotificationSettings() },
                onOpenExactAlarmSettings = { openExactAlarmSettings() },
                onOpenFullScreenAlarmSettings = { openFullScreenAlarmSettings() },
                onOpenUnknownSourcesSettings = { openUnknownSourcesSettings() },
                onOpenWhatsAppContact = { openWhatsAppContact() },
                onOpenUpdateDownload = { url -> openUpdateDownloadUrl(url) }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingUpdateIntent(intent)
    }

    private fun handleIncomingUpdateIntent(incoming: Intent?) {
        val openScreen = incoming?.getBooleanExtra(NotificationHelper.EXTRA_OPEN_UPDATE_SCREEN, false) == true
        val startDownload = incoming?.getBooleanExtra(NotificationHelper.EXTRA_START_UPDATE_NOW, false) == true
        if (openScreen || startDownload) {
            incoming?.removeExtra(NotificationHelper.EXTRA_OPEN_UPDATE_SCREEN)
            incoming?.removeExtra(NotificationHelper.EXTRA_START_UPDATE_NOW)
            pendingStartDownloadNow = pendingStartDownloadNow || startDownload
            updateTriggerCounter += 1
        }
    }

    private fun openNotificationSettings() {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
        }
        runCatching { startActivity(intent) }.onFailure {
            openAppDetailsFallback()
        }
    }

    private fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            runCatching { startActivity(intent) }.onFailure {
                openAppDetailsFallback()
            }
        }
    }

    private fun openFullScreenAlarmSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            runCatching { startActivity(intent) }.onFailure {
                openNotificationSettings()
            }
        } else {
            openNotificationSettings()
        }
    }

    private fun openAppDetailsFallback() {
        runCatching {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                }
            )
        }
    }

    private fun openWhatsAppContact(): Boolean {
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://wa.me/message/VRQG6HXK7WOTM1")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun openUnknownSourcesSettings() {
        val intent = AppUpdateInstaller.createManageUnknownSourcesIntent(this)
        runCatching { startActivity(intent) }.onFailure {
            openAppDetailsFallback()
        }
    }

    private fun openUpdateDownloadUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true) &&
            !trimmed.startsWith("http://", ignoreCase = true)
        ) {
            return false
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            startActivity(intent)
            true
        }.getOrDefault(false)
    }
}

@Composable
fun RappelApp(
    updateTriggerCount: Int,
    onConsumeStartDownloadNow: () -> Boolean,
    onOpenAppNotificationSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenFullScreenAlarmSettings: () -> Unit,
    onOpenUnknownSourcesSettings: () -> Unit,
    onOpenWhatsAppContact: () -> Boolean,
    onOpenUpdateDownload: (String) -> Boolean,
    viewModel: RappelViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val saveableStateHolder = rememberSaveableStateHolder()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val tutorialTargets = remember { mutableStateMapOf<TutorialTargetKey, Rect>() }
    val isTutorialActive = state.tutorialStep != null

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshSystemStatus()
    }

    var hasAutoRequestedNotif by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.selectedTab) {
        RappelAnalytics.logScreenView(
            if (state.selectedTab == RappelTab.TODAY) "today" else "all_tasks"
        )
    }

    LaunchedEffect(isTutorialActive, state.hasNotificationPermission) {
        if (!isTutorialActive &&
            !hasAutoRequestedNotif &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !state.hasNotificationPermission
        ) {
            hasAutoRequestedNotif = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(updateTriggerCount) {
        if (updateTriggerCount > 0) {
            val startDownloadNow = onConsumeStartDownloadNow()
            viewModel.handleNotificationUpdateAction(
                startDownloadNow = startDownloadNow,
                openBrowserFallback = onOpenUpdateDownload
            )
        }
    }

    // Synchronisation temps réel avec l'horloge système du téléphone
    DisposableEffect(context, lifecycleOwner) {
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemStatus()
                viewModel.checkUpdatesIfDueOnResume()
                viewModel.resumePendingApkInstallIfAuthorized()
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        val timeReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                viewModel.refreshSystemStatus()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(
            context,
            timeReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            runCatching { context.unregisterReceiver(timeReceiver) }
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        val message = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(
            message = message,
            duration = SnackbarDuration.Short
        )
        viewModel.consumeSnackbar()
    }

    // Gestion du bouton Retour système pour les modales, le tutoriel et l'onglet secondaire
    BackHandler(enabled = state.tutorialStep != null) {
        viewModel.skipTutorial()
    }
    BackHandler(enabled = state.editorState != null) {
        viewModel.closeEditor()
    }
    BackHandler(enabled = state.snoozeTargetTask != null) {
        viewModel.closeSnoozeSheet()
    }
    BackHandler(enabled = state.rescheduleTargetTask != null) {
        viewModel.closeRescheduleSheet()
    }
    BackHandler(enabled = state.isSettingsOpen) {
        viewModel.closeSettings()
    }
    BackHandler(enabled = state.isShareSheetOpen) {
        viewModel.closeShareSheet()
    }
    BackHandler(
        enabled = state.tutorialStep == null &&
            state.editorState == null &&
            state.snoozeTargetTask == null &&
            state.rescheduleTargetTask == null &&
            !state.isSettingsOpen &&
            !state.isShareSheetOpen &&
            state.selectedTab == RappelTab.ALL
    ) {
        viewModel.selectTab(RappelTab.TODAY)
    }

    RappelTheme(selectedBackground = state.selectedBackground) {
        val colors = rappelColors

        Box(modifier = Modifier.fillMaxSize()) {
        BotanicalBackground(
            selectedBackground = state.selectedBackground,
            blurIntensity = state.blurIntensity
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding(),
                contentAlignment = Alignment.TopCenter
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 680.dp)
                ) {
                    Crossfade(
                        targetState = state.selectedTab,
                        animationSpec = tween(durationMillis = 80),
                        label = "tab_crossfade"
                    ) { tab ->
                        saveableStateHolder.SaveableStateProvider(key = tab.name) {
                            when (tab) {
                                RappelTab.TODAY -> TodayScreen(
                                    state = state,
                                    onToggleComplete = viewModel::toggleTaskCompletion,
                                    onTaskClick = viewModel::openEditEditor,
                                    onSnoozeClick = viewModel::openSnoozeSheet,
                                    onOpenSettings = viewModel::openSettings,
                                    onRequestNotificationPermission = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notificationPermissionLauncher.launch(
                                                Manifest.permission.POST_NOTIFICATIONS
                                            )
                                        } else {
                                            onOpenAppNotificationSettings()
                                        }
                                    },
                                    onCreateFirstTask = viewModel::openCreateEditor,
                                    onStartUpdate = {
                                        viewModel.startInAppUpdate(openBrowserFallback = onOpenUpdateDownload)
                                    },
                                    onOpenUnknownSourcesSettings = onOpenUnknownSourcesSettings,
                                    onInstallReadyApk = viewModel::installDownloadedApk,
                                    onOpenBrowserFallback = { url ->
                                        if (!onOpenUpdateDownload(url)) {
                                            viewModel.showSnackbarMessage("Impossible d'ouvrir le lien de téléchargement.")
                                        }
                                    },
                                    onDismissUpdate = viewModel::dismissUpdateBanner,
                                    headerSpotlightModifier = if (isTutorialActive) {
                                        Modifier.onGloballyPositioned { coords ->
                                            tutorialTargets[TutorialTargetKey.HEADER_CLOCK] = coords.boundsInRoot()
                                        }
                                    } else {
                                        Modifier
                                    },
                                    settingsButtonModifier = if (isTutorialActive) {
                                        Modifier.onGloballyPositioned { coords ->
                                            tutorialTargets[TutorialTargetKey.SETTINGS_BUTTON] = coords.boundsInRoot()
                                        }
                                    } else {
                                        Modifier
                                    },
                                    firstCheckSpotlightModifier = if (isTutorialActive) {
                                        Modifier.onGloballyPositioned { coords ->
                                            tutorialTargets[TutorialTargetKey.FIRST_CHECKMARK] = coords.boundsInRoot()
                                        }
                                    } else {
                                        Modifier
                                    }
                                )

                                RappelTab.ALL -> AllTasksScreen(
                                    state = state,
                                    onSelectFilter = viewModel::selectAllFilter,
                                    onSelectCategoryTag = viewModel::selectCategoryTag,
                                    onSearchQueryChange = viewModel::updateSearchQuery,
                                    onToggleComplete = viewModel::toggleTaskCompletion,
                                    onTaskClick = viewModel::openEditEditor,
                                    onSnoozeClick = viewModel::openSnoozeSheet,
                                    onRescheduleClick = viewModel::openRescheduleSheet,
                                    onDeleteTask = viewModel::deleteTask,
                                    onClearCompleted = viewModel::clearCompletedTasks,
                                    onOpenSettings = viewModel::openSettings,
                                    onStartUpdate = {
                                        viewModel.startInAppUpdate(openBrowserFallback = onOpenUpdateDownload)
                                    },
                                    onOpenUnknownSourcesSettings = onOpenUnknownSourcesSettings,
                                    onInstallReadyApk = viewModel::installDownloadedApk,
                                    onOpenBrowserFallback = { url ->
                                        if (!onOpenUpdateDownload(url)) {
                                            viewModel.showSnackbarMessage("Impossible d'ouvrir le lien de téléchargement.")
                                        }
                                    },
                                    onDismissUpdate = viewModel::dismissUpdateBanner
                                )
                            }
                        }
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 24.dp, vertical = 96.dp)
                    ) { data ->
                        Snackbar(
                            snackbarData = data,
                            shape = RoundedCornerShape(18.dp),
                            containerColor = colors.bgElevated,
                            contentColor = colors.textPrimary,
                            actionColor = colors.accentPrimary
                        )
                    }

                    FloatingBottomCapsule(
                        selectedTab = state.selectedTab,
                        onSelectTab = viewModel::selectTab,
                        onAddClick = viewModel::openCreateEditor,
                        allTabModifier = if (isTutorialActive) {
                            Modifier.onGloballyPositioned { coords ->
                                tutorialTargets[TutorialTargetKey.TAB_ALL] = coords.boundsInRoot()
                            }
                        } else {
                            Modifier
                        },
                        addButtonModifier = if (isTutorialActive) {
                            Modifier.onGloballyPositioned { coords ->
                                tutorialTargets[TutorialTargetKey.ADD_BUTTON] = coords.boundsInRoot()
                            }
                        } else {
                            Modifier
                        },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }

        // Surcouche interactive du tutoriel guidé façon jeu vidéo
        state.tutorialStep?.let { step ->
            val noOpenModal = state.editorState == null &&
                state.snoozeTargetTask == null &&
                state.rescheduleTargetTask == null &&
                !state.isSettingsOpen &&
                !state.isShareSheetOpen
            if (noOpenModal) {
                OnboardingTutorialOverlay(
                    currentStep = step,
                    initialUserName = state.userName,
                    targetRects = tutorialTargets,
                    onSaveUserName = viewModel::setUserName,
                    onNext = viewModel::nextTutorialStep,
                    onPrevious = viewModel::previousTutorialStep,
                    onSkip = viewModel::skipTutorial
                )
            }
        }

        InAppAlarmPopupBanner(
            popup = state.activeAlarmPopup,
            onStop = viewModel::stopActivePopupAlarm,
            onDone = viewModel::doneActivePopupAlarm,
            onSnooze15m = { popup -> viewModel.snoozeActivePopupAlarm(popup, 15) },
            onSnooze1h = { popup -> viewModel.snoozeActivePopupAlarm(popup, 60) },
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    state.editorState?.let { editor ->
        TaskEditorSheet(
            editor = editor,
            morningHour = state.morningReminderHour,
            onDismiss = viewModel::closeEditor,
            onUpdate = viewModel::updateEditor,
            onSave = { title -> viewModel.saveEditor(title) },
            onDelete = viewModel::deleteTask,
            onQuickSnoozeMinutes = { mins, title -> viewModel.snoozeFromEditor(mins, title) },
            onQuickSnoozeTomorrow = { title -> viewModel.snoozeFromEditor(null, title) }
        )
    }

    state.snoozeTargetTask?.let { target ->
        SnoozeSheet(
            task = target,
            morningHour = state.morningReminderHour,
            onDismiss = viewModel::closeSnoozeSheet,
            onSnoozeMinutes = { mins -> viewModel.snoozeTaskByMinutes(target, mins) },
            onSnoozeTomorrow = { viewModel.snoozeTaskTomorrow(target) },
            onMarkDone = {
                viewModel.toggleTaskCompletion(target)
                viewModel.closeSnoozeSheet()
            }
        )
    }

    state.rescheduleTargetTask?.let { completedTask ->
        RescheduleCompletedSheet(
            task = completedTask,
            morningHour = state.morningReminderHour,
            onDismiss = viewModel::closeRescheduleSheet,
            onConfirmReschedule = { newDueMillis ->
                viewModel.rescheduleCompletedTask(completedTask, newDueMillis)
            },
            onDelete = {
                viewModel.deleteTask(completedTask.id)
            }
        )
    }

        if (state.isSettingsOpen) {
            SettingsSheet(
                state = state,
                initialTarget = state.settingsTarget,
                onDismiss = viewModel::closeSettings,
                onSelectBackground = viewModel::setBackground,
                onSelectBlurIntensity = viewModel::setBlurIntensity,
                onSelectNotificationSound = viewModel::setNotificationSound,
                onSelectGentleSound = viewModel::setGentleNotificationSound,
                onSetRelanceInterval = viewModel::setAutoRelanceInterval,
                onSetMaxRelanceCount = viewModel::setMaxRelanceCount,
                onSetDefaultAutoRelance = viewModel::setDefaultAutoRelance,
                onSetMorningHour = viewModel::setMorningHour,
                onSetGentleNotifications = viewModel::setGentleNotificationsEnabled,
                onSetUpcomingWindowHours = viewModel::setUpcomingReminderWindowHours,
                onSetUpcomingIntervalMinutes = viewModel::setUpcomingReminderIntervalMinutes,
                onSetUserName = viewModel::setUserName,
                onReplayTutorial = viewModel::replayTutorial,
                onShareApp = viewModel::openShareSheet,
                onContactWhatsApp = {
                    val opened = onOpenWhatsAppContact()
                    if (!opened) {
                        viewModel.showSnackbarMessage(
                            "Impossible d'ouvrir WhatsApp pour le moment. Vérifiez votre connexion ou l'application installée."
                        )
                    }
                },
                onOpenNotificationSettings = {
                    viewModel.closeSettings()
                    onOpenAppNotificationSettings()
                },
                onOpenExactAlarmSettings = {
                    viewModel.closeSettings()
                    onOpenExactAlarmSettings()
                },
                onOpenFullScreenAlarmSettings = {
                    viewModel.closeSettings()
                    onOpenFullScreenAlarmSettings()
                },
                onCheckForUpdates = viewModel::checkForAppUpdates,
                onSaveCustomUpdateSource = viewModel::saveCustomUpdateSource,
                onStartUpdate = { updateInfo ->
                    viewModel.startInAppUpdate(
                        update = updateInfo,
                        openBrowserFallback = onOpenUpdateDownload
                    )
                },
                onOpenUnknownSourcesSettings = onOpenUnknownSourcesSettings,
                onInstallReadyApk = viewModel::installDownloadedApk,
                onOpenUpdateDownload = { url ->
                    val opened = onOpenUpdateDownload(url)
                    if (!opened) {
                        viewModel.showSnackbarMessage("Impossible d'ouvrir le lien de téléchargement.")
                    }
                }
            )
        }

        if (state.isShareSheetOpen) {
            ShareAppSheet(
                onDismiss = viewModel::closeShareSheet,
                onShareError = viewModel::showSnackbarMessage
            )
        }
    }
}
