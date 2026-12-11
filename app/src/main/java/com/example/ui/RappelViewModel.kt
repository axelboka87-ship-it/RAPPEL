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
import com.example.notifications.InAppAlarmPopupBus
import com.example.notifications.NotificationHelper
import com.example.notifications.NotificationSound
import com.example.notifications.ReminderRingtoneService
import com.example.notifications.ReminderScheduler
import com.example.BuildConfig
import com.example.ui.components.AppBackground
import com.example.ui.components.BlurIntensity
import com.example.update.AppUpdateChecker
import com.example.update.AppUpdateScheduler
import com.example.update.AppUpdateStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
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
    val isShareSheetOpen: Boolean = false,
    val tutorialStep: Int? = null,
    val selectedBackground: AppBackground = AppBackground.FOREST,
    val blurIntensity: BlurIntensity = BlurIntensity.MEDIUM,
    val selectedNotificationSound: NotificationSound = NotificationSound.CHIME_CLAIRE,
    val autoRelanceIntervalMinutes: Int = RappelPreferences.DEFAULT_RELANCE_INTERVAL_MINUTES,
    val maxRelanceCount: Int = RappelPreferences.DEFAULT_MAX_RELANCE_COUNT,
    val defaultAutoRelanceEnabled: Boolean = true,
    val morningReminderHour: Int = RappelPreferences.DEFAULT_MORNING_HOUR,
    val gentleNotificationsEnabled: Boolean = true,
    val canScheduleExactAlarms: Boolean = true,
    val hasNotificationPermission: Boolean = true,
    val canUseFullScreenIntent: Boolean = true,
    val updateSourceUrl: String = "",
    val isUpdateSourceFromDefault: Boolean = false,
    val appUpdateStatus: AppUpdateStatus = AppUpdateStatus.Idle,
    val bannerUpdateAvailable: AppUpdateStatus.UpdateAvailable? = null,
    val activeAlarmPopup: ActiveAlarmPopup? = null,
    val snackbarMessage: String? = null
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
    private val shareSheetOpenFlow = MutableStateFlow(false)
    private val tutorialStepFlow = MutableStateFlow(
        if (!prefs.hasCompletedTutorial) 1 else null
    )
    private val settingsVersionFlow = MutableStateFlow(0)
    private val snackbarFlow = MutableStateFlow<String?>(null)
    private val appUpdateStatusFlow = MutableStateFlow<AppUpdateStatus>(
        prefs.getPendingUpdateIfNewer(
            currentVersionCode = BuildConfig.VERSION_CODE,
            currentVersionName = BuildConfig.VERSION_NAME
        ) ?: AppUpdateStatus.Idle
    )
    private val isAutoUpdateCheckInFlight = AtomicBoolean(false)

    init {
        val db = RappelDatabase.getInstance(application)
        val scheduler = ReminderScheduler(application)
        repository = TaskRepository(db.taskDao(), scheduler, prefs, application)

        // Préparation des canaux système et planification du worker 2h hors thread principal
        viewModelScope.launch(Dispatchers.IO) {
            NotificationHelper.ensureChannelExists(application)
            AppUpdateScheduler.ensureScheduled(application)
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
        val settingsVersion: Int
    )

    private data class OverlayState(
        val editor: TaskEditorState?,
        val snoozeTarget: TaskEntity?,
        val rescheduleTarget: TaskEntity?,
        val settingsOpen: Boolean,
        val shareOpen: Boolean,
        val tutorialStep: Int?,
        val snackbar: String?,
        val appUpdateStatus: AppUpdateStatus,
        val activeAlarmPopup: ActiveAlarmPopup?
    )

    private val navMetaFlow = combine(
        combine(nowMillisFlow, selectedTabFlow, selectedFilterFlow, ::Triple),
        combine(selectedCategoryTagFlow, searchQueryFlow, settingsVersionFlow, ::Triple)
    ) { (nowMillis, tab, filter), (categoryTag, query, version) ->
        NavMetaState(nowMillis, tab, filter, categoryTag, query, version)
    }

    private val overlayFlow = combine(
        combine(editorFlow, snoozeTargetFlow, rescheduleTargetFlow, ::Triple),
        combine(settingsOpenFlow, shareSheetOpenFlow, tutorialStepFlow, ::Triple),
        combine(snackbarFlow, appUpdateStatusFlow, InAppAlarmPopupBus.activePopup, ::Triple)
    ) { (editor, snooze, reschedule), (settingsOpen, shareOpen, tutorialStep), (snackbar, updateStatus, activePopup) ->
        OverlayState(
            editor = editor,
            snoozeTarget = snooze,
            rescheduleTarget = reschedule,
            settingsOpen = settingsOpen,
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
        overlayFlow
    ) { tasks, meta, overlay ->
        val now = meta.nowMillis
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
            userName = prefs.userName,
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
            isShareSheetOpen = overlay.shareOpen,
            tutorialStep = overlay.tutorialStep,
            selectedBackground = AppBackground.fromId(prefs.selectedBackgroundId),
            blurIntensity = BlurIntensity.fromId(prefs.blurLevelId),
            selectedNotificationSound = NotificationSound.fromId(prefs.selectedNotificationSoundId),
            autoRelanceIntervalMinutes = repository.getAutoRelanceIntervalMinutes(),
            maxRelanceCount = repository.getMaxRelanceCount(),
            defaultAutoRelanceEnabled = repository.getDefaultAutoRelance(),
            morningReminderHour = repository.getMorningHour(),
            gentleNotificationsEnabled = repository.getGentleNotificationsEnabled(),
            canScheduleExactAlarms = repository.canScheduleExactAlarms(),
            hasNotificationPermission = NotificationHelper.hasNotificationPermission(app),
            canUseFullScreenIntent = NotificationHelper.canUseFullScreenIntent(app),
            updateSourceUrl = prefs.effectiveUpdateSourceUrl(BuildConfig.DEFAULT_UPDATE_SOURCE),
            isUpdateSourceFromDefault = prefs.updateSourceUrl.isBlank() &&
                BuildConfig.DEFAULT_UPDATE_SOURCE.isNotBlank(),
            appUpdateStatus = overlay.appUpdateStatus,
            bannerUpdateAvailable = (overlay.appUpdateStatus as? AppUpdateStatus.UpdateAvailable)
                ?.takeIf { it.latestVersionName != prefs.dismissedUpdateVersion },
            activeAlarmPopup = overlay.activeAlarmPopup,
            snackbarMessage = overlay.snackbar
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RappelUiState(
            userName = prefs.userName,
            currentClockTime = FrenchDateFormatter.formatSystemClockTime(application),
            tutorialStep = if (!prefs.hasCompletedTutorial) 1 else null
        )
    )

    fun refreshSystemStatus() {
        nowMillisFlow.value = System.currentTimeMillis()
        settingsVersionFlow.value += 1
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
        val resolvedMinutes = task.resolvedSlots()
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
        settingsOpenFlow.value = true
    }

    fun closeSettings() {
        settingsOpenFlow.value = false
    }

    fun openShareSheet() {
        settingsOpenFlow.value = false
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
        settingsVersionFlow.value += 1
    }

    fun setAutoRelanceInterval(minutes: Int) {
        repository.setAutoRelanceIntervalMinutes(minutes)
        settingsVersionFlow.value += 1
    }

    fun setMaxRelanceCount(count: Int) {
        repository.setMaxRelanceCount(count)
        settingsVersionFlow.value += 1
    }

    fun setDefaultAutoRelance(enabled: Boolean) {
        repository.setDefaultAutoRelance(enabled)
        settingsVersionFlow.value += 1
    }

    fun setMorningHour(hour: Int) {
        repository.setMorningHour(hour)
        settingsVersionFlow.value += 1
        viewModelScope.launch {
            repository.refreshGentleNotifications()
        }
    }

    fun setGentleNotificationsEnabled(enabled: Boolean) {
        repository.setGentleNotificationsEnabled(enabled)
        settingsVersionFlow.value += 1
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
        settingsVersionFlow.value += 1
    }

    fun setBlurIntensity(intensity: BlurIntensity) {
        prefs.blurLevelId = intensity.id
        settingsVersionFlow.value += 1
    }

    fun setNotificationSound(sound: NotificationSound) {
        prefs.selectedNotificationSoundId = sound.id
        NotificationHelper.ensureChannelExists(getApplication(), sound)
        settingsVersionFlow.value += 1
    }

    fun nextTutorialStep() {
        val current = tutorialStepFlow.value ?: return
        if (current >= TUTORIAL_TOTAL_STEPS) {
            prefs.hasCompletedTutorial = true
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

                is AppUpdateStatus.UpToDate, AppUpdateStatus.SourceNotConfigured -> {
                    prefs.lastUpdateCheckAtMillis = now
                    prefs.clearPendingUpdate()
                    if (appUpdateStatusFlow.value is AppUpdateStatus.UpdateAvailable) {
                        appUpdateStatusFlow.value = result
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
        settingsVersionFlow.value += 1
    }

    fun checkForAppUpdates(rawSourceOverride: String? = null) {
        if (rawSourceOverride != null) {
            val trimmed = rawSourceOverride.trim()
            val builtIn = BuildConfig.DEFAULT_UPDATE_SOURCE.trim()
            prefs.updateSourceUrl = if (builtIn.isNotEmpty() && trimmed == builtIn) "" else trimmed
            settingsVersionFlow.value += 1
            viewModelScope.launch(Dispatchers.IO) {
                AppUpdateScheduler.ensureScheduled(getApplication(), forceUpdate = true)
            }
        }
        prefs.dismissedUpdateVersion = ""
        val sourceToUse = prefs.effectiveUpdateSourceUrl(BuildConfig.DEFAULT_UPDATE_SOURCE)
        appUpdateStatusFlow.value = AppUpdateStatus.Checking
        viewModelScope.launch {
            val result = AppUpdateChecker.checkForUpdate(
                rawSource = sourceToUse,
                currentVersionCode = BuildConfig.VERSION_CODE,
                currentVersionName = BuildConfig.VERSION_NAME
            )
            when (result) {
                is AppUpdateStatus.UpdateAvailable -> {
                    prefs.lastUpdateCheckAtMillis = System.currentTimeMillis()
                    prefs.savePendingUpdate(result)
                }

                is AppUpdateStatus.UpToDate, AppUpdateStatus.SourceNotConfigured -> {
                    prefs.lastUpdateCheckAtMillis = System.currentTimeMillis()
                    prefs.clearPendingUpdate()
                }

                else -> Unit
            }
            appUpdateStatusFlow.value = result
        }
    }

    fun consumeSnackbar() {
        snackbarFlow.value = null
    }

    companion object {
        const val TUTORIAL_TOTAL_STEPS = 5
    }
}
