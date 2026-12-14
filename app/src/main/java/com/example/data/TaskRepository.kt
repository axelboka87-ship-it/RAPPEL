package com.example.data

import android.content.Context
import com.example.data.local.RappelPreferences
import com.example.data.local.TaskDao
import com.example.data.model.TaskAlarmSlot
import com.example.data.model.TaskEntity
import com.example.data.model.TaskType
import com.example.domain.FrenchDateFormatter
import com.example.domain.RecurrenceEngine
import com.example.notifications.GentleNotificationPlanner
import com.example.notifications.InAppAlarmPopupBus
import com.example.notifications.NotificationHelper
import com.example.notifications.ReminderRingtoneService
import com.example.notifications.ReminderScheduler
import kotlinx.coroutines.flow.Flow

class TaskRepository(
    private val taskDao: TaskDao,
    private val scheduler: ReminderScheduler,
    private val prefs: RappelPreferences,
    private val appContext: Context
) {
    val allTasks: Flow<List<TaskEntity>> = taskDao.observeAllTasks()

    suspend fun saveTask(task: TaskEntity): Long {
        val normalized = RecurrenceEngine.syncTaskSummaryFromSlots(
            task = task.copy(
                title = task.title.trim(),
                tagLabel = task.tagLabel?.trim()?.takeIf { it.isNotEmpty() }
            ),
            slots = task.resolvedSlots(),
            baseDateMillis = task.dueAtMillis
        )
        val savedId = if (normalized.id == 0L) {
            taskDao.insertTask(normalized)
        } else {
            taskDao.updateTask(normalized)
            normalized.id
        }
        val persisted = normalized.copy(id = savedId)
        ReminderRingtoneService.stopIfMatches(appContext, savedId)
        InAppAlarmPopupBus.dismissIfMatches(savedId)
        NotificationHelper.dismissNotification(appContext, savedId)
        scheduler.schedulePrimaryReminder(persisted)
        refreshGentleNotifications()
        return savedId
    }

    /**
     * Coche ou décoche une tâche / un créneau horaire :
     * - Si la tâche a plusieurs heures ce jour-là (ex. 07:00 et 17:00), valide l'heure active
     *   sans clôturer ni dupliquer la tâche, et garde les heures suivantes actives.
     * - Tâche ponctuelle (dernière heure) : bascule isCompleted et annule/reprogramme.
     * - Tâche répétitive (dernière heure du cycle) : replanifie le prochain jour de récurrence.
     */
    suspend fun toggleTaskCompletion(
        task: TaskEntity,
        slotMinute: Int? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): String? {
        if (!task.isCompleted) {
            val hadMultipleSlots = task.hasMultipleSlots()
            val result = RecurrenceEngine.completeSlot(
                task = task,
                slotMinute = slotMinute,
                nowMillis = nowMillis
            )
            taskDao.updateTask(result.updatedTask)
            ReminderRingtoneService.stopIfMatches(appContext, task.id, result.validatedSlotMinute)
            InAppAlarmPopupBus.dismissIfMatches(task.id, result.validatedSlotMinute)
            NotificationHelper.dismissNotification(appContext, task.id, result.validatedSlotMinute)

            val feedback = if (result.isWholeTaskCompleted) {
                scheduler.cancelAllForTask(task.id)
                if (task.taskType == TaskType.RECURRING && task.deadlineAtMillis != null) {
                    "Dernier jour atteint · Tâche terminée"
                } else {
                    null
                }
            } else {
                scheduler.schedulePrimaryReminder(result.updatedTask)
                val remainingTodaySameCycle = result.updatedTask.resolvedSlots().any { it.isDoneForCycle }
                val nextDue = result.nextScheduledDueAtMillis
                when {
                    hadMultipleSlots && remainingTodaySameCycle && nextDue != null ->
                        "${TaskAlarmSlot.formatMinuteOfDay(result.validatedSlotMinute)} validé · Prochain : ${
                            FrenchDateFormatter.formatDueSummary(nextDue, nowMillis)
                        }"
                    task.taskType == TaskType.RECURRING && nextDue != null ->
                        "Prochaine échéance : ${FrenchDateFormatter.formatDueSummary(nextDue, nowMillis)}"
                    nextDue != null ->
                        "Prochain rappel : ${FrenchDateFormatter.formatDueSummary(nextDue, nowMillis)}"
                    else -> null
                }
            }
            refreshGentleNotifications(nowMillis)
            return feedback
        } else {
            val resetSlots = task.resolvedSlots().map {
                it.copy(isDoneForCycle = false, snoozedUntilMillis = null, nagCount = 0)
            }
            val restoredDue = if (task.effectiveDueAtMillis <= nowMillis) {
                ((nowMillis + 60 * 60_000L) / 60_000L) * 60_000L
            } else {
                task.dueAtMillis
            }
            val reactivated = RecurrenceEngine.syncTaskSummaryFromSlots(
                task = task.copy(
                    isCompleted = false,
                    completedAtMillis = null,
                    snoozedUntilMillis = null,
                    nagCount = 0
                ),
                slots = resetSlots,
                baseDateMillis = restoredDue
            )
            taskDao.updateTask(reactivated)
            scheduler.schedulePrimaryReminder(reactivated)
            refreshGentleNotifications(nowMillis)
            return "Tâche réactivée"
        }
    }

    suspend fun markDoneFromNotification(task: TaskEntity, slotMinute: Int = -1): String? {
        return toggleTaskCompletion(
            task = task,
            slotMinute = slotMinute.takeIf { it >= 0 }
        )
    }

    suspend fun markDoneById(taskId: Long, slotMinute: Int = -1): String? {
        val task = taskDao.getTaskByIdSync(taskId) ?: return null
        return markDoneFromNotification(task, slotMinute)
    }

    suspend fun snoozeTask(
        task: TaskEntity,
        snoozeUntilMillis: Long,
        slotMinute: Int? = null
    ) {
        val targetMinute = slotMinute?.takeIf { it >= 0 }
        val updated = RecurrenceEngine.snoozeSlot(
            task = task,
            slotMinute = targetMinute,
            snoozeUntilMillis = snoozeUntilMillis
        )
        taskDao.updateTask(updated)
        ReminderRingtoneService.stopIfMatches(appContext, task.id, targetMinute ?: -1)
        InAppAlarmPopupBus.dismissIfMatches(task.id, targetMinute ?: -1)
        NotificationHelper.dismissNotification(appContext, task.id, targetMinute ?: -1)
        scheduler.schedulePrimaryReminder(updated)
        refreshGentleNotifications()
    }

    suspend fun snoozeById(
        taskId: Long,
        snoozeUntilMillis: Long,
        slotMinute: Int = -1
    ): Boolean {
        val task = taskDao.getTaskByIdSync(taskId) ?: return false
        snoozeTask(task, snoozeUntilMillis, slotMinute.takeIf { it >= 0 })
        return true
    }

    suspend fun rescheduleTask(task: TaskEntity, newDueAtMillis: Long) {
        val updatedDeadline = if (task.deadlineAtMillis != null && newDueAtMillis > task.deadlineAtMillis) {
            null
        } else {
            task.deadlineAtMillis
        }
        val resetSlots = task.resolvedSlots().map {
            it.copy(isDoneForCycle = false, snoozedUntilMillis = null, nagCount = 0)
        }
        val reactivated = RecurrenceEngine.syncTaskSummaryFromSlots(
            task = task.copy(
                dueAtMillis = newDueAtMillis,
                snoozedUntilMillis = null,
                deadlineAtMillis = updatedDeadline,
                isCompleted = false,
                completedAtMillis = null,
                nagCount = 0
            ),
            slots = resetSlots,
            baseDateMillis = newDueAtMillis
        )
        taskDao.updateTask(reactivated)
        ReminderRingtoneService.stopIfMatches(appContext, task.id)
        InAppAlarmPopupBus.dismissIfMatches(task.id)
        NotificationHelper.dismissNotification(appContext, task.id)
        scheduler.schedulePrimaryReminder(reactivated)
        refreshGentleNotifications()
    }

    suspend fun deleteTask(taskId: Long) {
        ReminderRingtoneService.stopIfMatches(appContext, taskId)
        InAppAlarmPopupBus.dismissIfMatches(taskId)
        scheduler.cancelAllForTask(taskId)
        taskDao.deleteTaskById(taskId)
        refreshGentleNotifications()
    }

    suspend fun clearCompletedTasks() {
        taskDao.deleteCompletedTasks()
        refreshGentleNotifications()
    }

    suspend fun rescheduleAllActiveTasks(nowMillis: Long = System.currentTimeMillis()) {
        val active = taskDao.getActiveTasksSync()
        active.forEach { task ->
            val slots = task.resolvedSlots()
            val hasFutureOrCurrentSlot = slots.any { slot ->
                !slot.isDoneForCycle &&
                    RecurrenceEngine.slotTriggerAtMillis(task, slot) >= nowMillis - 60_000L
            }
            if (hasFutureOrCurrentSlot) {
                scheduler.schedulePrimaryReminder(task)
            }
            if (task.taskType == TaskType.ONE_TIME && task.autoRelanceEnabled) {
                slots.forEachIndexed { slotIndex, slot ->
                    if (!slot.isDoneForCycle &&
                        RecurrenceEngine.slotTriggerAtMillis(task, slot) < nowMillis - 60_000L &&
                        slot.nagCount < prefs.maxRelanceCount
                    ) {
                        scheduler.scheduleAutoRelance(
                            taskId = task.id,
                            slotIndex = slotIndex,
                            slotMinute = slot.normalizedMinute,
                            delayMinutes = prefs.autoRelanceIntervalMinutes
                        )
                    }
                }
            }
        }
        GentleNotificationPlanner.syncGentleSchedule(appContext, active, prefs, nowMillis)
    }

    suspend fun refreshGentleNotifications(nowMillis: Long = System.currentTimeMillis()) {
        val active = taskDao.getActiveTasksSync()
        GentleNotificationPlanner.syncGentleSchedule(appContext, active, prefs, nowMillis)
    }

    fun getAutoRelanceIntervalMinutes(): Int = prefs.autoRelanceIntervalMinutes

    fun setAutoRelanceIntervalMinutes(minutes: Int) {
        prefs.autoRelanceIntervalMinutes = minutes
    }

    fun getMaxRelanceCount(): Int = prefs.maxRelanceCount

    fun setMaxRelanceCount(count: Int) {
        prefs.maxRelanceCount = count
    }

    fun getDefaultAutoRelance(): Boolean = prefs.defaultAutoRelanceEnabled

    fun setDefaultAutoRelance(enabled: Boolean) {
        prefs.defaultAutoRelanceEnabled = enabled
    }

    fun getMorningHour(): Int = prefs.morningReminderHour

    fun setMorningHour(hour: Int) {
        prefs.morningReminderHour = hour
    }

    fun getGentleNotificationsEnabled(): Boolean = prefs.gentleNotificationsEnabled

    fun setGentleNotificationsEnabled(enabled: Boolean) {
        prefs.gentleNotificationsEnabled = enabled
    }

    fun getUpcomingReminderWindowHours(): Int = prefs.upcomingReminderWindowHours

    fun setUpcomingReminderWindowHours(hours: Int) {
        prefs.upcomingReminderWindowHours = hours
    }

    fun getUpcomingReminderIntervalMinutes(): Int = prefs.upcomingReminderIntervalMinutes

    fun setUpcomingReminderIntervalMinutes(minutes: Int) {
        prefs.upcomingReminderIntervalMinutes = minutes
    }

    fun canScheduleExactAlarms(): Boolean = scheduler.canScheduleExactAlarms()
}
