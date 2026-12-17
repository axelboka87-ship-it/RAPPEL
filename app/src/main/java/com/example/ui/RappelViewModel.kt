package com.example.ui

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.TaskRepository
import com.example.data.local.RappelDatabase
import com.example.data.local.RappelPreferences
import com.example.data.model.RecurrenceKind
import com.example.data.model.TaskAlarmSlot
import com.example.data.model.TaskEntity
import com.example.data.model.TaskType
import com.example.domain.FrenchDateFormatter
import com.example.domain.RecurrenceEngine
import com.example.notifications.ActiveAlarmPopup
import com.example.notifications.AlarmActivity
import com.example.notifications.GentleNotificationSound
import com.example.notifications.InAppAlarmPopupBus
import com.example.notifications.NotificationHelper
import com.example.notifications.NotificationSound
import com.example.notifications.ReminderRingtoneService
import com.example.notifications.ReminderScheduler
import com.example.BuildConfig
import com.example.analytics.RappelAnalytics
import com.example.ui.components.AppBackground
import com.example.ui.components.BlurIntensity
import com.example.update.AppUpdateChecker
import com.example.update.AppUpdateInstaller
import com.example.update.AppUpdateScheduler
import com.example.update.AppUpdateStatus
import com.example.update.UpdateDownloadState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar
import java.util.concurrent.atomic.AtomicBoolean

enum class RappelTab {
    TODAY,
    ALL
}

enum class AllTasksFilter {
    TODO,
    OVERDUE,
    COMPLETED
}

enum class SettingsTarget {
    ROOT,
    APPEARANCE,
    UPDATE
}

@Immutable
data class TaskEditorState(
    val editingTaskId: Long? = null,
    val title: String = "",
    val titleError: String? = null,
    val tagLabel: String? = null,
    val taskType: TaskType = TaskType.ONE_TIME,
    val dueAtMillis: Long = System.currentTimeMillis() + 60 * 60_000L,
    val selectedTimesMinutes: List<Int> = listOf(9 * 60),
    val recurrenceKind: RecurrenceKind = RecurrenceKind.EVERY_X_DAYS,
    val recurrenceIntervalDays: Int = 1,
    val recurrenceWeekdaysMask: Int = 0b0011111,
    val recurrenceMonthDay: Int = 1,
    val recurrenceHour: Int = 9,
    val recurrenceMinute: Int = 0,
    val autoRelanceEnabled: Boolean = true,
    val deadlineAtMillis: Long? = null,
    val isCompleted: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val originalDueDayStartMillis: Long? = null,
    val originalSlots: List<TaskAlarmSlot> = emptyList()
)

@Immutable
data class RappelUiState(
    val userName: String = "",
    val nowMillis: Long = System.currentTimeMillis(),
    val dayStartMillis: Long = RecurrenceEngine.startOfTodayMillis(),
    val headerEyebrow: String = FrenchDateFormatter.formatHeaderEyebrow(),
    val currentClockTime: String = "",
    val selectedTab: RappelTab = RappelTab.TODAY,
    val selectedAllFilter: AllTasksFilter = AllTasksFilter.TODO,
    val selectedCategoryTag: String? = null,
    val searchQuery: String = "",
    val overdueTasks: List<TaskEntity> = emptyList(),
    val overdueIdSet: Set<Long> = emptySet(),
    val todayTasks: List<TaskEntity> = emptyList(),
    val upcomingTasks: List<TaskEntity> = emptyList(),
    val allTodoTasks: List<TaskEntity> = emptyList(),
    val allCompletedTasks: List<TaskEntity> = emptyList(),
    val editorState: TaskEditorState? = null,
    val snoozeTargetTask: TaskEntity? = null,
    val rescheduleTargetTask: TaskEntity? = null,
    val isSettingsOpen: Boolean = false,
    val settingsTarget: SettingsTarget = SettingsTarget.ROOT,
    val isShareSheetOpen: Boolean = false,
    val tutorialStep: Int? = null,
    val selectedBackground: AppBackground = AppBackground.FOREST,
    val blurIntensity: BlurIntensity = BlurIntensity.MEDIUM,
    val selectedNotificationSound: NotificationSound = NotificationSound.DEFAULT,
    val selectedGentleSound: GentleNotificationSound = GentleNotificationSound.DEFAULT,
    val autoRelanceIntervalMinutes: Int = RappelPreferences.DEFAULT_RELANCE_INTERVAL_MINUTES,
    val maxRelanceCount: Int = RappelPreferences.DEFAULT_MAX_RELANCE_COUNT,
    val defaultAutoRelanceEnabled: Boolean = true,
    val morningReminderHour: Int = RappelPreferences.DEFAULT_MORNING_HOUR,
    val gentleNotificationsEnabled: Boolean = true,
    val upcomingReminderWindowHours: Int = RappelPreferences.DEFAULT_UPCOMING_WINDOW_HOURS,
    val upcomingReminderIntervalMinutes: Int = RappelPreferences.DEFAULT_UPCOMING_INTERVAL_MINUTES,
    val canScheduleExactAlarms: Boolean = true,
    val hasNotificationPermission: Boolean = true,
    val canUseFullScreenIntent: Boolean = true,
    val lastUpdateCheckAtMillis: Long = 0L,
    val hasConfiguredUpdateSource: Boolean = true,
    val hasBuiltInUpdateSource: Boolean = false,
    val customUpdateSource: String = "",
    val appUpdateStatus: AppUpdateStatus = AppUpdateStatus.Idle,
    val bannerUpdateAvailable: AppUpdateStatus.UpdateAvailable? = null,
    val updateDownloadState: UpdateDownloadState = UpdateDownloadState.Idle,
    val activeAlarmPopup: ActiveAlarmPopup? = null,
    val snackbarMessage: String? = null
)

private data class SystemSnapshot(
    val userName: String = "",
    val selectedBackground: AppBackground = AppBackground.FOREST,
    val blurIntensity: BlurIntensity = BlurIntensity.MEDIUM,
    val selectedNotificationSound: NotificationSound = NotificationSound.DEFAULT,
    val selectedGentleSound: GentleNotificationSound = GentleNotificationSound.DEFAULT,
    val autoRelanceIntervalMinutes: Int = RappelPreferences.DEFAULT_RELANCE_INTERVAL_MINUTES,
    val maxRelanceCount: Int = RappelPreferences.DEFAULT_MAX_RELANCE_COUNT,
    val defaultAutoRelanceEnabled: Boolean = true,
    val morningReminderHour: Int = RappelPreferences.DEFAULT_MORNING_HOUR,
    val gentleNotificationsEnabled: Boolean = true,
    val upcomingReminderWindowHours: Int = RappelPreferences.DEFAULT_UPCOMING_WINDOW_HOURS,
    val upcomingReminderIntervalMinutes: Int = RappelPreferences.DEFAULT_UPCOMING_INTERVAL_MINUTES,
    val canScheduleExactAlarms: Boolean = true,
    val hasNotificationPermission: Boolean = true,
    val canUseFullScreenIntent: Boolean = true,
    val dismissedUpdateVersion: String = "",
    val lastUpdateCheckAtMillis: Long = 0L,
    val hasConfiguredUpdateSource: Boolean = true,
    val customUpdateSource: String = "",
    val lastSeenAppVersionCode: Int = 0
)

class RappelViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: TaskRepository
    private val prefs: RappelPreferences = RappelPreferences(application)
    private val nowMillisFlow = MutableStateFlow(System.currentTimeMillis())
    private val selectedTabFlow = MutableStateFlow(RappelTab.TODAY)
    private val selectedFilterFlow = MutableStateFlow(AllTasksFilter.TODO)
    private val selectedCategoryTagFlow = MutableStateFlow<String?>(null)
    private val searchQueryFlow = MutableStateFlow("")
    private val editorFlow = MutableStateFlow<TaskEditorState?>(null)
    private val snoozeTargetFlow = MutableStateFlow<TaskEntity?>(null)
    private val rescheduleTargetFlow = MutableStateFlow<TaskEntity?>(null)
    private val settingsOpenFlow = MutableStateFlow(false)
    private val settingsTargetFlow = MutableStateFlow(SettingsTarget.ROOT)
    private val shareSheetOpenFlow = MutableStateFlow(false)
    private val tutorialStepFlow = MutableStateFlow(
        if (!prefs.hasCompletedTutorial) 1 else null
    )
    private val systemSnapshotFlow = MutableStateFlow(
        SystemSnapshot(
            userName = prefs.userName,
            selectedBackground = AppBackground.fromId(prefs.selectedBackgroundId),
            blurIntensity = BlurIntensity.fromId(prefs.blurLevelId),
            selectedNotificationSound = NotificationSound.fromId(prefs.selectedNotificationSoundId),
            selectedGentleSound = GentleNotificationSound.fromId(prefs.selectedGentleNotificationSoundId),
            autoRelanceIntervalMinutes = prefs.autoRelanceIntervalMinutes,
            maxRelanceCount = prefs.maxRelanceCount,
            defaultAutoRelanceEnabled = prefs.defaultAutoRelanceEnabled,
            morningReminderHour = prefs.morningReminderHour,
            gentleNotificationsEnabled = prefs.gentleNotificationsEnabled,
            upcomingReminderWindowHours = prefs.upcomingReminderWindowHours,
            upcomingReminderIntervalMinutes = prefs.upcomingReminderIntervalMinutes,
            dismissedUpdateVersion = prefs.dismissedUpdateVersion,
            lastUpdateCheckAtMillis = prefs.lastUpdateCheckAtMillis,
            hasConfiguredUpdateSource = prefs.effectiveUpdateSourceUrl(BuildConfig.DEFAULT_UPDATE_SOURCE).isNotBlank(),
            customUpdateSource = prefs.updateSourceUrl,
            lastSeenAppVersionCode = prefs.lastSeenAppVersionCode
        )
    )
    private val snackbarFlow = MutableStateFlow<String?>(null)
    private val appUpdateStatusFlow = MutableStateFlow<AppUpdateStatus>(
        prefs.getPendingUpdateIfNewer(
            currentVersionCode = BuildConfig.VERSION_CODE,
            currentVersionName = BuildConfig.VERSION_NAME
        ) ?: AppUpdateStatus.Idle
    )
    private val updateDownloadStateFlow = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    private val isAutoUpdateCheckInFlight = AtomicBoolean(false)

    init {
        val db = RappelDatabase.getInstance(application)
        val scheduler = ReminderScheduler(application)
        repository = TaskRepository(db.taskDao(), scheduler, prefs, application)

        // Préparation des canaux système, permissions système et analytics hors thread principal
        viewModelScope.launch(Dispatchers.IO) {
            NotificationHelper.ensureChannelExists(application)
            AppUpdateScheduler.ensureScheduled(application)
            refreshPermissionSnapshot()
            RappelAnalytics.initAsync(application)
        }

        // Vérification silencieuse des mises à jour après le démarrage et toutes les 2 heures
        viewModelScope.launch {
            delay(1_800L)
            while (true) {
                autoCheckForAppUpdatesIfDue()
                delay(AppUpdateScheduler.UPDATE_CHECK_INTERVAL_MILLIS)
            }
        }

        // Secours discret aligné sur le changement de minute en plus du BroadcastReceiver système
        viewModelScope.launch {
            while (true) {
                val now = System.currentTimeMillis()
                val millisIntoMinute = now % 60_000L
                val waitMillis = (60_000L - millisIntoMinute).coerceAtLeast(1_000L)
                delay(waitMillis)
                nowMillisFlow.value = System.currentTimeMillis()
            }
        }
    }

    private data class NavMetaState(
        val nowMillis: Long,
        val tab: RappelTab,
        val filter: AllTasksFilter,
        val categoryTag: String?,
        val query: String,
        val system: SystemSnapshot
    )

    private data class OverlayState(
        val editor: TaskEditorState?,
        val snoozeTarget: TaskEntity?,
        val rescheduleTarget: TaskEntity?,
        val settingsOpen: Boolean,
        val settingsTarget: SettingsTarget,
        val shareOpen: Boolean,
        val tutorialStep: Int?,
        val snackbar: String?,
        val appUpdateStatus: AppUpdateStatus,
        val activeAlarmPopup: ActiveAlarmPopup?
    )

    private val navMetaFlow = combine(
        combine(nowMillisFlow, selectedTabFlow, selectedFilterFlow, ::Triple),
        combine(selectedCategoryTagFlow, searchQueryFlow, systemSnapshotFlow, ::Triple)
    ) { (nowMillis, tab, filter), (categoryTag, query, system) ->
        NavMetaState(nowMillis, tab, filter, categoryTag, query, system)
    }

    private val overlayFlow = combine(
        combine(editorFlow, snoozeTargetFlow, rescheduleTargetFlow, ::Triple),
        combine(settingsOpenFlow, settingsTargetFlow, shareSheetOpenFlow, ::Triple),
        combine(tutorialStepFlow, snackbarFlow, appUpdateStatusFlow, ::Triple),
        InAppAlarmPopupBus.activePopup
    ) { (editor, snooze, reschedule), (settingsOpen, settingsTarget, shareOpen), (tutorialStep, snackbar, updateStatus), activePopup ->
        OverlayState(
            editor = editor,
            snoozeTarget = snooze,
            rescheduleTarget = reschedule,
            settingsOpen = settingsOpen,
            settingsTarget = settingsTarget,
            shareOpen = shareOpen,
            tutorialStep = tutorialStep,
            snackbar = snackbar,
            appUpdateStatus = updateStatus,
            activeAlarmPopup = activePopup
        )
    }

    val uiState: StateFlow<RappelUiState> = combine(
        repository.allTasks,
        navMetaFlow,
        overlayFlow,
        updateDownloadStateFlow
    ) { tasks, meta, overlay, downloadState ->
        val now = meta.nowMillis
        val sys = meta.system
        val dayStart = RecurrenceEngine.startOfTodayMillis(now)
        val endOfToday = RecurrenceEngine.endOfTodayMillis(now)

        val activeTasks = ArrayList<TaskEntity>(tasks.size)
        val overdue = ArrayList<TaskEntity>()
        val overdueIds = HashSet<Long>()
        val today = ArrayList<TaskEntity>()
        val upcoming = ArrayList<TaskEntity>()
        val completedUnsorted = ArrayList<TaskEntity>()

        for (task in tasks) {
            if (task.isCompleted) {
                completedUnsorted.add(task)
            } else {
                activeTasks.add(task)
                val due = task.effectiveDueAtMillis
                when {
                    due < now -> {
                        overdue.add(task)
                        overdueIds.add(task.id)
                    }
                    due <= endOfToday -> today.add(task)
                    else -> upcoming.add(task)
                }
            }
        }
        val completedTasks = completedUnsorted.sortedByDescending { it.completedAtMillis ?: it.dueAtMillis }

        val app = getApplication<Application>()
        RappelUiState(
            userName = sys.userName,
            nowMillis = now,
            dayStartMillis = dayStart,
            headerEyebrow = FrenchDateFormatter.formatHeaderEyebrow(now),
            currentClockTime = FrenchDateFormatter.formatSystemClockTime(app, now),
            selectedTab = meta.tab,
            selectedAllFilter = meta.filter,
            selectedCategoryTag = meta.categoryTag,
            searchQuery = meta.query,
            overdueTasks = overdue,
            overdueIdSet = overdueIds,
            todayTasks = today,
            upcomingTasks = upcoming,
            allTodoTasks = activeTasks,
            allCompletedTasks = completedTasks,
            editorState = overlay.editor,
            snoozeTargetTask = overlay.snoozeTarget,
            rescheduleTargetTask = overlay.rescheduleTarget,
            isSettingsOpen = overlay.settingsOpen,
            settingsTarget = overlay.settingsTarget,
            isShareSheetOpen = overlay.shareOpen,
            tutorialStep = overlay.tutorialStep,
            selectedBackground = sys.selectedBackground,
            blurIntensity = sys.blurIntensity,
            selectedNotificationSound = sys.selectedNotificationSound,
            selectedGentleSound = sys.selectedGentleSound,
            autoRelanceIntervalMinutes = sys.autoRelanceIntervalMinutes,
            maxRelanceCount = sys.maxRelanceCount,
            defaultAutoRelanceEnabled = sys.defaultAutoRelanceEnabled,
            morningReminderHour = sys.morningReminderHour,
            gentleNotificationsEnabled = sys.gentleNotificationsEnabled,
            upcomingReminderWindowHours = sys.upcomingReminderWindowHours,
            upcomingReminderIntervalMinutes = sys.upcomingReminderIntervalMinutes,
            canScheduleExactAlarms = sys.canScheduleExactAlarms,
            hasNotificationPermission = sys.hasNotificationPermission,
            canUseFullScreenIntent = sys.canUseFullScreenIntent,
            lastUpdateCheckAtMillis = sys.lastUpdateCheckAtMillis,
            hasConfiguredUpdateSource = sys.hasConfiguredUpdateSource,
            hasBuiltInUpdateSource = BuildConfig.DEFAULT_UPDATE_SOURCE.isNotBlank(),
            customUpdateSource = sys.customUpdateSource,
            appUpdateStatus = overlay.appUpdateStatus,
            bannerUpdateAvailable = (overlay.appUpdateStatus as? AppUpdateStatus.UpdateAvailable)
                ?.takeIf { it.latestVersionName != sys.dismissedUpdateVersion },
            updateDownloadState = downloadState,
            activeAlarmPopup = overlay.activeAlarmPopup,
            snackbarMessage = overlay.snackbar
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RappelUiState(
            userName = systemSnapshotFlow.value.userName,
            selectedBackground = systemSnapshotFlow.value.selectedBackground,
            blurIntensity = systemSnapshotFlow.value.blurIntensity,
            selectedNotificationSound = systemSnapshotFlow.value.selectedNotificationSound,
            selectedGentleSound = systemSnapshotFlow.value.selectedGentleSound,
            hasConfiguredUpdateSource = systemSnapshotFlow.value.hasConfiguredUpdateSource,
            hasBuiltInUpdateSource = BuildConfig.DEFAULT_UPDATE_SOURCE.isNotBlank(),
            customUpdateSource = systemSnapshotFlow.value.customUpdateSource,
            currentClockTime = FrenchDateFormatter.formatSystemClockTime(application),
            tutorialStep = if (!prefs.hasCompletedTutorial) 1 else null
        )
    )

    private fun refreshPermissionSnapshot() {
        val app = getApplication<Application>()
        val exact = repository.canScheduleExactAlarms()
        val notif = NotificationHelper.hasNotificationPermission(app)
        val fullScreen = NotificationHelper.canUseFullScreenIntent(app)
        val lastCheck = prefs.lastUpdateCheckAtMillis
        val dismissed = prefs.dismissedUpdateVersion
        val hasSource = prefs.effectiveUpdateSourceUrl(BuildConfig.DEFAULT_UPDATE_SOURCE).isNotBlank()
        val customSource = prefs.updateSourceUrl
        systemSnapshotFlow.value = systemSnapshotFlow.value.copy(
            canScheduleExactAlarms = exact,
            hasNotificationPermission = notif,
            canUseFullScreenIntent = fullScreen,
            lastUpdateCheckAtMillis = lastCheck,
            dismissedUpdateVersion = dismissed,
            hasConfiguredUpdateSource = hasSource,
            customUpdateSource = customSource
        )
    }

    fun refreshSystemStatus() {
        nowMillisFlow.value = System.currentTimeMillis()
        viewModelScope.launch(Dispatchers.IO) {
            refreshPermissionSnapshot()
        }
    }

    fun selectTab(tab: RappelTab) {
        selectedTabFlow.value = tab
    }

    fun selectAllFilter(filter: AllTasksFilter) {
        selectedFilterFlow.value = filter
        selectedCategoryTagFlow.value = null
    }

    fun selectCategoryTag(tag: String?) {
        selectedCategoryTagFlow.value = tag
    }

    fun updateSearchQuery(query: String) {
        searchQueryFlow.value = query
    }

    fun openCreateEditor() {
        val now = System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.HOUR_OF_DAY, 1)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        editorFlow.value = TaskEditorState(
            dueAtMillis = cal.timeInMillis,
            selectedTimesMinutes = listOf(TaskAlarmSlot.fromHourMinute(hour, minute)),
            recurrenceHour = hour,
            recurrenceMinute = minute,
            recurrenceMonthDay = cal.get(Calendar.DAY_OF_MONTH),
            autoRelanceEnabled = repository.getDefaultAutoRelance()
        )
    }

    fun openEditEditor(task: TaskEntity) {
        val now = System.currentTimeMillis()
        val initialDue = if (task.isCompleted && task.effectiveDueAtMillis <= now) {
            Calendar.getInstance().apply {
                timeInMillis = now
                add(Calendar.HOUR_OF_DAY, 1)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        } else {
            task.effectiveDueAtMillis
        }
        val cal = Calendar.getInstance().apply { timeInMillis = initialDue }
        val baseMinutes = task.resolvedSlots()
            .map { it.normalizedMinute }
            .distinct()
            .sorted()
            .ifEmpty {
                listOf(
                    TaskAlarmSlot.fromHourMinute(
                        if (task.taskType == TaskType.RECURRING) task.recurrenceHour else cal.get(Calendar.HOUR_OF_DAY),
                        if (task.taskType == TaskType.RECURRING) task.recurrenceMinute else cal.get(Calendar.MINUTE)
                    )
                )
            }
        val resolvedMinutes = if (
            task.isCompleted &&
            task.taskType == TaskType.ONE_TIME &&
            task.effectiveDueAtMillis <= now &&
            baseMinutes.size <= 1
        ) {
            listOf(TaskAlarmSlot.fromHourMinute(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE)))
        } else {
            baseMinutes
        }
        val firstMinute = resolvedMinutes.first()
        editorFlow.value = TaskEditorState(
            editingTaskId = task.id,
            title = task.title,
            tagLabel = task.tagLabel,
            taskType = task.taskType,
            dueAtMillis = initialDue,
            selectedTimesMinutes = resolvedMinutes,
            recurrenceKind = task.recurrenceKind ?: RecurrenceKind.EVERY_X_DAYS,
            recurrenceIntervalDays = task.recurrenceIntervalDays.coerceAtLeast(1),
            recurrenceWeekdaysMask = if (task.recurrenceWeekdaysMask == 0) 0b0011111 else task.recurrenceWeekdaysMask,
            recurrenceMonthDay = task.recurrenceMonthDay.coerceIn(1, 31),
            recurrenceHour = firstMinute / 60,
            recurrenceMinute = firstMinute % 60,
            autoRelanceEnabled = task.autoRelanceEnabled,
            deadlineAtMillis = task.deadlineAtMillis,
            isCompleted = task.isCompleted,
            createdAtMillis = task.createdAtMillis,
            originalDueDayStartMillis = RecurrenceEngine.startOfTodayMillis(task.dueAtMillis),
            originalSlots = task.resolvedSlots()
        )
    }

    fun closeEditor() {
        editorFlow.value = null
    }

    fun updateEditor(transform: (TaskEditorState) -> TaskEditorState) {
        val current = editorFlow.value ?: return
        editorFlow.value = transform(current)
    }

    fun saveEditor(draftTitle: String? = null) {
        val editor = editorFlow.value ?: return
        val rawTitle = draftTitle ?: editor.title
        val trimmedTitle = rawTitle.trim()
        if (trimmedTitle.isEmpty()) {
            editorFlow.value = editor.copy(
                title = rawTitle,
                titleError = "Veuillez saisir un libellé pour la tâche."
            )
            return
        }
        if (editor.taskType == TaskType.RECURRING &&
            editor.recurrenceKind == RecurrenceKind.WEEKDAYS &&
            editor.recurrenceWeekdaysMask == 0
        ) {
            editorFlow.value = editor.copy(
                title = rawTitle,
                titleError = "Sélectionnez au moins un jour de la semaine."
            )
            return
        }

        val now = System.currentTimeMillis()
        val normalizedTimes = editor.selectedTimesMinutes
            .map { it.coerceIn(0, TaskAlarmSlot.MAX_MINUTE_OF_DAY) }
            .distinct()
            .sorted()
            .ifEmpty { listOf(TaskAlarmSlot.fromHourMinute(editor.recurrenceHour, editor.recurrenceMinute)) }
            .take(TaskAlarmSlot.MAX_SLOTS_PER_TASK)

        val (computedDueAt, slots) = when (editor.taskType) {
            TaskType.ONE_TIME -> {
                val sameOriginalDay = editor.editingTaskId != null &&
                    !editor.isCompleted &&
                    editor.originalDueDayStartMillis == RecurrenceEngine.startOfTodayMillis(editor.dueAtMillis)
                val existingByMinute = if (sameOriginalDay) {
                    editor.originalSlots.associateBy { it.normalizedMinute }
                } else {
                    emptyMap()
                }
                val preservedSlots = normalizedTimes.map { minute ->
                    existingByMinute[minute] ?: TaskAlarmSlot(minuteOfDay = minute)
                }
                val hasPending = preservedSlots.any { !it.isDoneForCycle }
                val finalSlots = if (hasPending) {
                    preservedSlots
                } else {
                    normalizedTimes.map { TaskAlarmSlot(minuteOfDay = it) }
                }
                val firstActive = finalSlots.firstOrNull { !it.isDoneForCycle } ?: finalSlots.first()
                val firstDue = RecurrenceEngine.combineDateWithMinuteOfDay(
                    dateMillis = editor.dueAtMillis,
                    minuteOfDay = firstActive.normalizedMinute
                )
                firstDue to finalSlots
            }

            TaskType.RECURRING -> {
                RecurrenceEngine.computeInitialRecurringSchedule(
                    kind = editor.recurrenceKind,
                    intervalDays = editor.recurrenceIntervalDays,
                    weekdaysMask = editor.recurrenceWeekdaysMask,
                    monthDay = editor.recurrenceMonthDay,
                    timesMinutes = normalizedTimes,
                    nowMillis = now
                )
            }
        }
        val firstActiveSlot = slots.firstOrNull { !it.isDoneForCycle } ?: slots.first()

        val entity = TaskEntity(
            id = editor.editingTaskId ?: 0L,
            title = trimmedTitle,
            tagLabel = editor.tagLabel,
            taskType = editor.taskType,
            dueAtMillis = computedDueAt,
            snoozedUntilMillis = firstActiveSlot.snoozedUntilMillis,
            isCompleted = false,
            completedAtMillis = null,
            recurrenceKind = if (editor.taskType == TaskType.RECURRING) editor.recurrenceKind else null,
            recurrenceIntervalDays = editor.recurrenceIntervalDays,
            recurrenceWeekdaysMask = editor.recurrenceWeekdaysMask,
            recurrenceMonthDay = editor.recurrenceMonthDay,
            recurrenceHour = firstActiveSlot.hour,
            recurrenceMinute = firstActiveSlot.minute,
            autoRelanceEnabled = editor.autoRelanceEnabled,
            nagCount = firstActiveSlot.nagCount,
            deadlineAtMillis = editor.deadlineAtMillis,
            createdAtMillis = editor.createdAtMillis,
            alarmSlotsData = TaskAlarmSlot.encode(slots)
        )

        viewModelScope.launch {
            repository.saveTask(entity)
            if (editor.editingTaskId == null) {
                RappelAnalytics.logTaskCreated(
                    isRecurring = editor.taskType == TaskType.RECURRING,
                    slotCount = normalizedTimes.size
                )
            }
            editorFlow.value = null
            val multiLabel = if (normalizedTimes.size > 1) " (${normalizedTimes.size} heures)" else ""
            snackbarFlow.value = when {
                editor.editingTaskId == null ->
                    "Rappel planifié$multiLabel · ${FrenchDateFormatter.formatDueSummary(computedDueAt, now)}"
                editor.isCompleted ->
                    "Tâche reconduite$multiLabel · ${FrenchDateFormatter.formatDueSummary(computedDueAt, now)}"
                else ->
                    "Rappel mis à jour$multiLabel"
            }
        }
    }

    fun snoozeFromEditor(minutes: Int?, draftTitle: String? = null) {
        val editor = editorFlow.value ?: return
        val taskId = editor.editingTaskId ?: return
        val existing = (uiState.value.allTodoTasks + uiState.value.allCompletedTasks)
            .firstOrNull { it.id == taskId } ?: return

        val trimmedTitle = (draftTitle ?: editor.title).trim().ifEmpty { existing.title }
        val targetMillis = if (minutes != null) {
            System.currentTimeMillis() + minutes * 60_000L
        } else {
            RecurrenceEngine.computeTomorrowMorningMillis(morningHour = repository.getMorningHour())
        }

        val updated = existing.copy(
            title = trimmedTitle,
            tagLabel = editor.tagLabel?.trim()?.takeIf { it.isNotEmpty() },
            autoRelanceEnabled = editor.autoRelanceEnabled,
            deadlineAtMillis = editor.deadlineAtMillis
        )
        viewModelScope.launch {
            repository.snoozeTask(updated, targetMillis)
            editorFlow.value = null
            snackbarFlow.value = when (minutes) {
                15 -> "Reporté de 15 minutes. Prochain rappel à ${FrenchDateFormatter.formatTime(targetMillis)}."
                60 -> "Reporté d'1 heure. Prochain rappel à ${FrenchDateFormatter.formatTime(targetMillis)}."
                else -> "Reporté à demain · ${FrenchDateFormatter.formatTime(targetMillis)}"
            }
        }
    }

    fun toggleTaskCompletion(task: TaskEntity) {
        viewModelScope.launch {
            val feedback = repository.toggleTaskCompletion(task)
            if (!task.isCompleted) {
                RappelAnalytics.logTaskCompleted()
            }
            snackbarFlow.value = feedback ?: "Bien joué — « ${task.title} » marqué comme fait."
        }
    }

    fun openSnoozeSheet(task: TaskEntity) {
        snoozeTargetFlow.value = task
    }

    fun closeSnoozeSheet() {
        snoozeTargetFlow.value = null
    }

    fun snoozeTaskByMinutes(task: TaskEntity, minutes: Int) {
        val targetMillis = System.currentTimeMillis() + minutes * 60_000L
        viewModelScope.launch {
            repository.snoozeTask(task, targetMillis)
            snoozeTargetFlow.value = null
            editorFlow.value = null
            snackbarFlow.value = when (minutes) {
                15 -> "Reporté de 15 minutes. Prochain rappel à ${FrenchDateFormatter.formatTime(targetMillis)}."
                60 -> "Reporté d'1 heure. Prochain rappel à ${FrenchDateFormatter.formatTime(targetMillis)}."
                else -> "Reporté à ${FrenchDateFormatter.formatTime(targetMillis)}"
            }
        }
    }

    fun snoozeTaskTomorrow(task: TaskEntity) {
        val targetMillis = RecurrenceEngine.computeTomorrowMorningMillis(
            morningHour = repository.getMorningHour()
        )
        viewModelScope.launch {
            repository.snoozeTask(task, targetMillis)
            snoozeTargetFlow.value = null
            editorFlow.value = null
            snackbarFlow.value = "Reporté à demain · ${FrenchDateFormatter.formatTime(targetMillis)}"
        }
    }

    fun openRescheduleSheet(task: TaskEntity) {
        rescheduleTargetFlow.value = task
    }

    fun closeRescheduleSheet() {
        rescheduleTargetFlow.value = null
    }

    fun rescheduleCompletedTask(task: TaskEntity, newDueAtMillis: Long) {
        viewModelScope.launch {
            repository.rescheduleTask(task, newDueAtMillis)
            rescheduleTargetFlow.value = null
            editorFlow.value = null
            snackbarFlow.value = "Tâche reconduite · ${FrenchDateFormatter.formatDueSummary(newDueAtMillis)}"
        }
    }

    fun deleteTask(taskId: Long) {
        viewModelScope.launch {
            repository.deleteTask(taskId)
            editorFlow.value = null
            snoozeTargetFlow.value = null
            rescheduleTargetFlow.value = null
            snackbarFlow.value = "Tâche supprimée"
        }
    }

    fun clearCompletedTasks() {
        viewModelScope.launch {
            repository.clearCompletedTasks()
            snackbarFlow.value = "Tâches terminées effacées"
        }
    }

    fun openSettings() {
        refreshSystemStatus()
        settingsTargetFlow.value = SettingsTarget.ROOT
        settingsOpenFlow.value = true
    }

    fun openSettingsAtUpdate() {
        refreshSystemStatus()
        settingsTargetFlow.value = SettingsTarget.UPDATE
        settingsOpenFlow.value = true
    }

    fun openSettingsAtAppearance() {
        refreshSystemStatus()
        markWhatsNewVersionSeen()
        settingsTargetFlow.value = SettingsTarget.APPEARANCE
        settingsOpenFlow.value = true
    }

    fun dismissWhatsNewBanner() {
        markWhatsNewVersionSeen()
    }

    private fun markWhatsNewVersionSeen() {
        if (prefs.lastSeenAppVersionCode < BuildConfig.VERSION_CODE) {
            prefs.lastSeenAppVersionCode = BuildConfig.VERSION_CODE
            systemSnapshotFlow.value = systemSnapshotFlow.value.copy(
                lastSeenAppVersionCode = BuildConfig.VERSION_CODE
            )
        }
    }

    fun closeSettings() {
        settingsOpenFlow.value = false
        settingsTargetFlow.value = SettingsTarget.ROOT
    }

    fun openShareSheet() {
        settingsOpenFlow.value = false
        settingsTargetFlow.value = SettingsTarget.ROOT
        shareSheetOpenFlow.value = true
    }

    fun closeShareSheet() {
        shareSheetOpenFlow.value = false
    }

    fun showSnackbarMessage(message: String) {
        snackbarFlow.value = message
    }

    fun setUserName(name: String) {
        prefs.userName = name
        systemSnapshotFlow.value = systemSnapshotFlow.value.copy(userName = prefs.userName)
    }

    fun setAutoRelanceInterval(minutes: Int) {
        repository.setAutoRelanceIntervalMinutes(minutes)
        systemSnapshotFlow.value = systemSnapshotFlow.value.copy(
            autoRelanceIntervalMinutes = repository.getAutoRelanceIntervalMinutes()
        )
    }

    fun setMaxRelanceCount(count: Int) {
        repository.setMaxRelanceCount(count)
        systemSnapshotFlow.value = systemSnapshotFlow.value.copy(
            maxRelanceCount = repository.getMaxRelanceCount()
        )
    }

    fun setDefaultAutoRelance(enabled: Boolean) {
        repository.setDefaultAutoRelance(enabled)
        systemSnapshotFlow.value = systemSnapshotFlow.value.copy(
            defaultAutoRelanceEnabled = enabled
        )
    }

    fun setMorningHour(hour: Int) {
        repository.setMorningHour(hour)
        systemSnapshotFlow.value = systemSnapshotFlow.value.copy(
            morningReminderHour = repository.getMorningHour()
        )
        viewModelScope.launch {
            repository.refreshGentleNotifications()
        }
    }

    fun setGentleNotificationsEnabled(enabled: Boolean) {
        repository.setGentleNotificationsEnabled(enabled)
        systemSnapshotFlow.value = systemSnapshotFlow.value.copy(
            gentleNotificationsEnabled = enabled
        )
        viewModelScope.launch {
            repository.refreshGentleNotifications()
        }
    }

    fun setUpcomingReminderWindowHours(hours: Int) {
        repository.setUpcomingReminderWindowHours(hours)
        systemSnapshotFlow.value = systemSnapshotFlow.value.copy(
            upcomingReminderWindowHours = repository.getUpcomingReminderWindowHours()
        )
        viewModelScope.launch {
            repository.refreshGentleNotifications()
        }
    }

    fun setUpcomingReminderIntervalMinutes(minutes: Int) {
        repository.setUpcomingReminderIntervalMinutes(minutes)
        systemSnapshotFlow.value = systemSnapshotFlow.value.copy(
            upcomingReminderIntervalMinutes = repository.getUpcomingReminderIntervalMinutes()
        )
        viewModelScope.launch {
            repository.refreshGentleNotifications()
        }
    }

    fun stopActivePopupAlarm(popup: ActiveAlarmPopup) {
        val app = getApplication<Application>()
        ReminderRingtoneService.stopIfMatches(app, popup.taskId, popup.slotMinute)
        NotificationHelper.dismissNotification(app, popup.taskId, popup.slotMinute)
        InAppAlarmPopupBus.dismissIfMatches(popup.taskId, popup.slotMinute)
        AlarmActivity.sendCloseBroadcast(app, popup.taskId, popup.slotMinute)
        snackbarFlow.value = "Sonnerie arrêtée."
    }

    fun doneActivePopupAlarm(popup: ActiveAlarmPopup) {
        val app = getApplication<Application>()
        ReminderRingtoneService.stopIfMatches(app, popup.taskId, popup.slotMinute)
        NotificationHelper.dismissNotification(app, popup.taskId, popup.slotMinute)
        InAppAlarmPopupBus.dismissIfMatches(popup.taskId, popup.slotMinute)
        AlarmActivity.sendCloseBroadcast(app, popup.taskId, popup.slotMinute)
        viewModelScope.launch {
            val feedback = repository.markDoneById(popup.taskId, popup.slotMinute)
            snackbarFlow.value = feedback ?: "Bien joué — « ${popup.taskTitle} » marqué comme fait."
        }
    }

    fun snoozeActivePopupAlarm(popup: ActiveAlarmPopup, minutes: Int) {
        val app = getApplication<Application>()
        ReminderRingtoneService.stopIfMatches(app, popup.taskId, popup.slotMinute)
        NotificationHelper.dismissNotification(app, popup.taskId, popup.slotMinute)
        InAppAlarmPopupBus.dismissIfMatches(popup.taskId, popup.slotMinute)
        AlarmActivity.sendCloseBroadcast(app, popup.taskId, popup.slotMinute)
        val until = System.currentTimeMillis() + minutes * 60_000L
        viewModelScope.launch {
            repository.snoozeById(popup.taskId, until, popup.slotMinute)
            snackbarFlow.value = when (minutes) {
                15 -> "Reporté de 15 minutes. Prochain rappel à ${FrenchDateFormatter.formatTime(until)}."
                60 -> "Reporté d'1 heure. Prochain rappel à ${FrenchDateFormatter.formatTime(until)}."
                else -> "Reporté à ${FrenchDateFormatter.formatTime(until)}"
            }
        }
    }

    fun setBackground(background: AppBackground) {
        prefs.selectedBackgroundId = background.id
        systemSnapshotFlow.value = systemSnapshotFlow.value.copy(selectedBackground = background)
    }

    fun setBlurIntensity(intensity: BlurIntensity) {
        prefs.blurLevelId = intensity.id
        systemSnapshotFlow.value = systemSnapshotFlow.value.copy(blurIntensity = intensity)
    }

    fun setNotificationSound(sound: NotificationSound) {
        prefs.selectedNotificationSoundId = sound.id
        NotificationHelper.ensureChannelExists(
            context = getApplication(),
            sound = sound
        )
        systemSnapshotFlow.value = systemSnapshotFlow.value.copy(selectedNotificationSound = sound)
    }

    fun setGentleNotificationSound(sound: GentleNotificationSound) {
        prefs.selectedGentleNotificationSoundId = sound.id
        NotificationHelper.ensureChannelExists(
            context = getApplication(),
            gentleSound = sound
        )
        systemSnapshotFlow.value = systemSnapshotFlow.value.copy(selectedGentleSound = sound)
    }

    fun nextTutorialStep() {
        val current = tutorialStepFlow.value ?: return
        if (current >= TUTORIAL_TOTAL_STEPS) {
            prefs.hasCompletedTutorial = true
            markWhatsNewVersionSeen()
            tutorialStepFlow.value = null
        } else {
            tutorialStepFlow.value = current + 1
        }
    }

    fun previousTutorialStep() {
        val current = tutorialStepFlow.value ?: return
        if (current > 1) {
            tutorialStepFlow.value = current - 1
        }
    }

    fun skipTutorial() {
        prefs.hasCompletedTutorial = true
        markWhatsNewVersionSeen()
        tutorialStepFlow.value = null
    }

    fun replayTutorial() {
        settingsOpenFlow.value = false
        selectedTabFlow.value = RappelTab.TODAY
        tutorialStepFlow.value = 1
    }

    fun checkUpdatesIfDueOnResume() {
        val cached = prefs.getPendingUpdateIfNewer(
            currentVersionCode = BuildConfig.VERSION_CODE,
            currentVersionName = BuildConfig.VERSION_NAME
        )
        if (cached != null) {
            appUpdateStatusFlow.value = cached
        } else if (appUpdateStatusFlow.value is AppUpdateStatus.UpdateAvailable) {
            appUpdateStatusFlow.value = AppUpdateStatus.Idle
        }

        val source = prefs.effectiveUpdateSourceUrl(BuildConfig.DEFAULT_UPDATE_SOURCE)
        if (source.isBlank()) return
        val now = System.currentTimeMillis()
        if (now - prefs.lastUpdateCheckAtMillis < AppUpdateScheduler.UPDATE_CHECK_INTERVAL_MILLIS) return
        viewModelScope.launch {
            autoCheckForAppUpdatesIfDue()
        }
    }

    private suspend fun autoCheckForAppUpdatesIfDue() {
        val source = prefs.effectiveUpdateSourceUrl(BuildConfig.DEFAULT_UPDATE_SOURCE)
        if (source.isBlank()) {
            prefs.clearPendingUpdate()
            return
        }

        val now = System.currentTimeMillis()
        if (now - prefs.lastUpdateCheckAtMillis < AppUpdateScheduler.UPDATE_CHECK_INTERVAL_MILLIS) return
        if (!isAutoUpdateCheckInFlight.compareAndSet(false, true)) return

        try {
            val result = AppUpdateChecker.checkForUpdate(
                rawSource = source,
                currentVersionCode = BuildConfig.VERSION_CODE,
                currentVersionName = BuildConfig.VERSION_NAME
            )
            when (result) {
                is AppUpdateStatus.UpdateAvailable -> {
                    prefs.lastUpdateCheckAtMillis = now
                    prefs.savePendingUpdate(result)
                    systemSnapshotFlow.value = systemSnapshotFlow.value.copy(lastUpdateCheckAtMillis = now)
                    appUpdateStatusFlow.value = result
                    if (prefs.lastNotifiedUpdateVersion != result.latestVersionName) {
                        prefs.lastNotifiedUpdateVersion = result.latestVersionName
                        NotificationHelper.showAppUpdateNotification(
                            context = getApplication(),
                            versionName = result.latestVersionName,
                            downloadUrl = result.downloadUrl
                        )
                    }
                }

                is AppUpdateStatus.UpToDate -> {
                    prefs.lastUpdateCheckAtMillis = now
                    prefs.clearPendingUpdate()
                    NotificationHelper.dismissAppUpdateNotification(getApplication())
                    systemSnapshotFlow.value = systemSnapshotFlow.value.copy(lastUpdateCheckAtMillis = now)
                    if (appUpdateStatusFlow.value is AppUpdateStatus.UpdateAvailable) {
                        appUpdateStatusFlow.value = AppUpdateStatus.UpToDate(BuildConfig.VERSION_NAME)
                    }
                }

                AppUpdateStatus.SourceNotConfigured -> {
                    prefs.clearPendingUpdate()
                    NotificationHelper.dismissAppUpdateNotification(getApplication())
                    if (appUpdateStatusFlow.value is AppUpdateStatus.UpdateAvailable) {
                        appUpdateStatusFlow.value = AppUpdateStatus.SourceNotConfigured
                    }
                }

                else -> Unit
            }
        } finally {
            isAutoUpdateCheckInFlight.set(false)
        }
    }

    fun dismissUpdateBanner(versionName: String) {
        prefs.dismissedUpdateVersion = versionName
        if (updateDownloadStateFlow.value !is UpdateDownloadState.Downloading) {
            updateDownloadStateFlow.value = UpdateDownloadState.Idle
        }
        systemSnapshotFlow.value = systemSnapshotFlow.value.copy(dismissedUpdateVersion = versionName)
    }

    fun startInAppUpdate(
        update: AppUpdateStatus.UpdateAvailable? = null,
        openBrowserFallback: (String) -> Boolean
    ) {
        if (updateDownloadStateFlow.value is UpdateDownloadState.Downloading) return

        val target = update
            ?: (appUpdateStatusFlow.value as? AppUpdateStatus.UpdateAvailable)
            ?: prefs.getPendingUpdateIfNewer(
                currentVersionCode = BuildConfig.VERSION_CODE,
                currentVersionName = BuildConfig.VERSION_NAME
            )
            ?: return

        val url = target.downloadUrl.trim()
        if (!AppUpdateInstaller.isLikelyDirectApkUrl(url)) {
            if (!openBrowserFallback(url)) {
                snackbarFlow.value = "Impossible d'ouvrir le lien de téléchargement."
            }
            return
        }

        val app = getApplication<Application>()
        updateDownloadStateFlow.value = UpdateDownloadState.Downloading(
            versionName = target.latestVersionName,
            progressPercent = 0
        )

        viewModelScope.launch {
            val downloadResult = AppUpdateInstaller.downloadApk(
                context = app,
                downloadUrl = url,
                userAgentVersion = BuildConfig.VERSION_NAME
            ) { percent ->
                updateDownloadStateFlow.value = UpdateDownloadState.Downloading(
                    versionName = target.latestVersionName,
                    progressPercent = percent
                )
            }

            downloadResult.fold(
                onSuccess = { apkFile ->
                    if (AppUpdateInstaller.canInstallPackages(app)) {
                        updateDownloadStateFlow.value = UpdateDownloadState.ReadyToInstall(
                            versionName = target.latestVersionName,
                            apkFilePath = apkFile.absolutePath
                        )
                        AppUpdateInstaller.launchApkInstall(app, apkFile).onFailure {
                            updateDownloadStateFlow.value = UpdateDownloadState.Error(
                                versionName = target.latestVersionName,
                                message = "Téléchargement prêt, mais impossible d'ouvrir l'installateur.",
                                fallbackUrl = url
                            )
                        }
                    } else {
                        updateDownloadStateFlow.value = UpdateDownloadState.NeedsInstallPermission(
                            versionName = target.latestVersionName,
                            apkFilePath = apkFile.absolutePath
                        )
                    }
                },
                onFailure = { err ->
                    updateDownloadStateFlow.value = UpdateDownloadState.Error(
                        versionName = target.latestVersionName,
                        message = err.message ?: "Échec du téléchargement de la mise à jour.",
                        fallbackUrl = url
                    )
                }
            )
        }
    }

    fun installDownloadedApk(apkFilePath: String, versionName: String) {
        val app = getApplication<Application>()
        if (!AppUpdateInstaller.canInstallPackages(app)) {
            updateDownloadStateFlow.value = UpdateDownloadState.NeedsInstallPermission(
                versionName = versionName,
                apkFilePath = apkFilePath
            )
            return
        }
        val file = File(apkFilePath)
        if (!file.exists()) {
            updateDownloadStateFlow.value = UpdateDownloadState.Idle
            snackbarFlow.value = "Fichier expiré, veuillez relancer le téléchargement."
            return
        }
        AppUpdateInstaller.launchApkInstall(app, file).onFailure {
            snackbarFlow.value = "Impossible d'ouvrir l'installateur Android."
        }
    }

    fun resumePendingApkInstallIfAuthorized() {
        val pending = updateDownloadStateFlow.value as? UpdateDownloadState.NeedsInstallPermission
            ?: return
        val app = getApplication<Application>()
        if (!AppUpdateInstaller.canInstallPackages(app)) return
        val file = File(pending.apkFilePath)
        if (!file.exists()) {
            updateDownloadStateFlow.value = UpdateDownloadState.Idle
            return
        }
        updateDownloadStateFlow.value = UpdateDownloadState.ReadyToInstall(
            versionName = pending.versionName,
            apkFilePath = pending.apkFilePath
        )
        AppUpdateInstaller.launchApkInstall(app, file).onFailure {
            snackbarFlow.value = "Touchez « Installer maintenant » pour terminer la mise à jour."
        }
    }

    fun handleNotificationUpdateAction(
        startDownloadNow: Boolean,
        openBrowserFallback: (String) -> Boolean
    ) {
        openSettingsAtUpdate()
        if (!startDownloadNow) return

        val cached = (appUpdateStatusFlow.value as? AppUpdateStatus.UpdateAvailable)
            ?: prefs.getPendingUpdateIfNewer(
                currentVersionCode = BuildConfig.VERSION_CODE,
                currentVersionName = BuildConfig.VERSION_NAME
            )
        if (cached != null) {
            prefs.dismissedUpdateVersion = ""
            systemSnapshotFlow.value = systemSnapshotFlow.value.copy(dismissedUpdateVersion = "")
            appUpdateStatusFlow.value = cached
            startInAppUpdate(cached, openBrowserFallback)
        } else {
            checkForAppUpdates()
        }
    }

    fun checkForAppUpdates() {
        prefs.dismissedUpdateVersion = ""
        systemSnapshotFlow.value = systemSnapshotFlow.value.copy(dismissedUpdateVersion = "")
        if (updateDownloadStateFlow.value !is UpdateDownloadState.Downloading) {
            updateDownloadStateFlow.value = UpdateDownloadState.Idle
        }
        val sourceToUse = prefs.effectiveUpdateSourceUrl(BuildConfig.DEFAULT_UPDATE_SOURCE)
        val hasSource = sourceToUse.isNotBlank()
        systemSnapshotFlow.value = systemSnapshotFlow.value.copy(hasConfiguredUpdateSource = hasSource)
        appUpdateStatusFlow.value = AppUpdateStatus.Checking
        viewModelScope.launch {
            if (!hasSource) {
                delay(240L)
                prefs.clearPendingUpdate()
                appUpdateStatusFlow.value = AppUpdateStatus.SourceNotConfigured
                return@launch
            }

            val result = AppUpdateChecker.checkForUpdate(
                rawSource = sourceToUse,
                currentVersionCode = BuildConfig.VERSION_CODE,
                currentVersionName = BuildConfig.VERSION_NAME
            )
            val now = System.currentTimeMillis()
            val cleanResult = when (result) {
                is AppUpdateStatus.UpdateAvailable -> {
                    prefs.lastUpdateCheckAtMillis = now
                    prefs.savePendingUpdate(result)
                    systemSnapshotFlow.value = systemSnapshotFlow.value.copy(lastUpdateCheckAtMillis = now)
                    result
                }

                is AppUpdateStatus.UpToDate -> {
                    prefs.lastUpdateCheckAtMillis = now
                    prefs.clearPendingUpdate()
                    NotificationHelper.dismissAppUpdateNotification(getApplication())
                    systemSnapshotFlow.value = systemSnapshotFlow.value.copy(lastUpdateCheckAtMillis = now)
                    result
                }

                AppUpdateStatus.SourceNotConfigured -> {
                    prefs.clearPendingUpdate()
                    NotificationHelper.dismissAppUpdateNotification(getApplication())
                    AppUpdateStatus.SourceNotConfigured
                }

                else -> result
            }
            appUpdateStatusFlow.value = cleanResult
        }
    }

    fun saveCustomUpdateSource(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            prefs.updateSourceUrl = ""
            prefs.clearPendingUpdate()
            prefs.dismissedUpdateVersion = ""
            prefs.lastNotifiedUpdateVersion = ""
            prefs.lastUpdateCheckAtMillis = 0L
            val hasBuiltIn = BuildConfig.DEFAULT_UPDATE_SOURCE.isNotBlank()
            systemSnapshotFlow.value = systemSnapshotFlow.value.copy(
                customUpdateSource = "",
                hasConfiguredUpdateSource = hasBuiltIn,
                dismissedUpdateVersion = "",
                lastUpdateCheckAtMillis = 0L
            )
            if (!hasBuiltIn) {
                NotificationHelper.dismissAppUpdateNotification(getApplication())
                appUpdateStatusFlow.value = AppUpdateStatus.SourceNotConfigured
                updateDownloadStateFlow.value = UpdateDownloadState.Idle
            } else {
                checkForAppUpdates()
            }
            viewModelScope.launch(Dispatchers.IO) {
                AppUpdateScheduler.ensureScheduled(getApplication(), forceUpdate = true)
            }
            snackbarFlow.value = "Liaison manuelle retirée."
            return
        }

        val canonical = AppUpdateChecker.normalizeDisplaySource(trimmed)
        if (canonical == null) {
            snackbarFlow.value = "Format invalide. Utilisez pseudo/Rappel ou un lien GitHub."
            return
        }

        prefs.updateSourceUrl = canonical
        prefs.clearPendingUpdate()
        prefs.dismissedUpdateVersion = ""
        prefs.lastNotifiedUpdateVersion = ""
        prefs.lastUpdateCheckAtMillis = 0L
        systemSnapshotFlow.value = systemSnapshotFlow.value.copy(
            customUpdateSource = canonical,
            hasConfiguredUpdateSource = true,
            dismissedUpdateVersion = "",
            lastUpdateCheckAtMillis = 0L
        )
        viewModelScope.launch(Dispatchers.IO) {
            AppUpdateScheduler.ensureScheduled(getApplication(), forceUpdate = true)
        }
        snackbarFlow.value = "Dépôt relié : $canonical"
        checkForAppUpdates()
    }

    fun consumeSnackbar() {
        snackbarFlow.value = null
    }

    companion object {
        const val TUTORIAL_TOTAL_STEPS = 5
    }
}
