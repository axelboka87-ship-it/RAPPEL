package com.example.notifications

import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.widget.Toast
import com.example.data.TaskRepository
import com.example.data.local.RappelDatabase
import com.example.data.local.RappelPreferences
import com.example.data.model.TaskType
import com.example.domain.FrenchDateFormatter
import com.example.domain.RecurrenceEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (action == ACTION_GENTLE_DAILY_DIGEST) {
                    handleDailyDigest(appContext)
                    return@launch
                }
                if (action == ACTION_GENTLE_PRE_REMINDER) {
                    val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
                    val slotIndex = intent.getIntExtra(EXTRA_SLOT_INDEX, 0).coerceIn(0, NotificationHelper.MAX_SLOTS - 1)
                    val slotMinute = intent.getIntExtra(EXTRA_SLOT_MINUTE, -1)
                    val tickMillis = intent.getLongExtra(EXTRA_TICK_MILLIS, -1L)
                    if (taskId > 0L && slotMinute >= 0) {
                        handlePreReminder(appContext, taskId, slotIndex, slotMinute, tickMillis)
                    }
                    return@launch
                }

                val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
                if (taskId <= 0L) return@launch
                val slotIndex = intent.getIntExtra(EXTRA_SLOT_INDEX, 0).coerceIn(0, NotificationHelper.MAX_SLOTS - 1)
                val slotMinute = intent.getIntExtra(EXTRA_SLOT_MINUTE, -1)

                if (action == ACTION_STOP_ALARM) {
                    ReminderRingtoneService.stopIfMatches(appContext, taskId, slotMinute)
                    NotificationHelper.dismissNotification(appContext, taskId, slotMinute)
                    InAppAlarmPopupBus.dismissIfMatches(taskId, slotMinute)
                    AlarmActivity.sendCloseBroadcast(appContext, taskId, slotMinute)
                    showToast(appContext, "Sonnerie arrêtée.")
                    return@launch
                }

                val db = RappelDatabase.getInstance(appContext)
                val dao = db.taskDao()
                val prefs = RappelPreferences(appContext)
                val scheduler = ReminderScheduler(appContext)
                val repo = TaskRepository(dao, scheduler, prefs, appContext)
                val task = dao.getTaskByIdSync(taskId) ?: run {
                    ReminderRingtoneService.stopIfMatches(appContext, taskId, slotMinute)
                    NotificationHelper.dismissNotification(appContext, taskId, slotMinute)
                    InAppAlarmPopupBus.dismissIfMatches(taskId, slotMinute)
                    AlarmActivity.sendCloseBroadcast(appContext, taskId, slotMinute)
                    return@launch
                }

                val slots = task.resolvedSlots()
                val resolvedSlotIndex = if (slotMinute >= 0) {
                    slots.indexOfFirst { it.normalizedMinute == slotMinute }.takeIf { it >= 0 } ?: slotIndex
                } else {
                    slotIndex.coerceIn(0, (slots.size - 1).coerceAtLeast(0))
                }
                val targetSlot = slots.getOrNull(resolvedSlotIndex)
                val resolvedSlotMinute = targetSlot?.normalizedMinute
                    ?: slotMinute.takeIf { it >= 0 }
                    ?: 9 * 60

                when (action) {
                    ACTION_TRIGGER_REMINDER -> {
                        if (task.isCompleted || targetSlot?.isDoneForCycle == true) {
                            NotificationHelper.dismissNotification(appContext, taskId, resolvedSlotMinute)
                            return@launch
                        }

                        val isRelance = intent.getBooleanExtra(EXTRA_IS_RELANCE, false)
                        val (updatedTask, slotNagCount) = if (isRelance) {
                            RecurrenceEngine.incrementSlotNagCount(task, resolvedSlotMinute).also { (updated, _) ->
                                dao.updateTask(updated)
                            }
                        } else {
                            task to (targetSlot?.nagCount ?: 0)
                        }

                        if (NotificationHelper.hasNotificationPermission(appContext)) {
                            val personalized = NotificationHelper.buildPersonalizedMessage(
                                context = appContext,
                                task = updatedTask,
                                slotMinute = resolvedSlotMinute,
                                slotNagCount = slotNagCount,
                                isRelance = isRelance
                            )
                            val isOngoing =
                                updatedTask.taskType == TaskType.ONE_TIME && updatedTask.autoRelanceEnabled
                            val startedService = ReminderRingtoneService.start(
                                context = appContext,
                                taskId = updatedTask.id,
                                slotIndex = resolvedSlotIndex,
                                slotMinute = resolvedSlotMinute,
                                title = personalized.title,
                                subtitle = personalized.body,
                                isOngoing = isOngoing,
                                isRelance = isRelance,
                                tagLabel = updatedTask.tagLabel,
                                deadlineAtMillis = updatedTask.deadlineAtMillis
                            )
                            if (!startedService) {
                                NotificationHelper.showTaskReminderNotification(
                                    context = appContext,
                                    task = updatedTask,
                                    slotIndex = resolvedSlotIndex,
                                    slotMinute = resolvedSlotMinute,
                                    slotNagCount = slotNagCount,
                                    isRelance = isRelance
                                )
                            }

                            // Verrouillé / écran éteint -> setFullScreenIntent gère l'écran plein écran.
                            // Déverrouillé et app au premier plan -> bannière pop-up non bloquante dans l'app.
                            val lockedOrScreenOff = isDeviceLockedOrScreenOff(appContext)
                            if (!lockedOrScreenOff && isAppInForeground(appContext)) {
                                InAppAlarmPopupBus.show(
                                    ActiveAlarmPopup(
                                        taskId = updatedTask.id,
                                        slotIndex = resolvedSlotIndex,
                                        slotMinute = resolvedSlotMinute,
                                        taskTitle = updatedTask.title,
                                        body = personalized.body,
                                        isRelance = isRelance,
                                        tagLabel = updatedTask.tagLabel
                                    )
                                )
                            }
                        }

                        if (updatedTask.taskType == TaskType.ONE_TIME &&
                            updatedTask.autoRelanceEnabled &&
                            slotNagCount < prefs.maxRelanceCount
                        ) {
                            scheduler.scheduleAutoRelance(
                                taskId = updatedTask.id,
                                slotIndex = resolvedSlotIndex,
                                slotMinute = resolvedSlotMinute,
                                delayMinutes = prefs.autoRelanceIntervalMinutes
                            )
                        }
                    }

                    ACTION_MARK_DONE -> {
                        ReminderRingtoneService.stopIfMatches(appContext, taskId, resolvedSlotMinute)
                        InAppAlarmPopupBus.dismissIfMatches(taskId, resolvedSlotMinute)
                        AlarmActivity.sendCloseBroadcast(appContext, taskId, resolvedSlotMinute)
                        val feedback = repo.markDoneFromNotification(task, resolvedSlotMinute)
                        showToast(
                            appContext,
                            feedback ?: "Bien joué — « ${task.title} » marqué comme fait."
                        )
                    }

                    ACTION_SNOOZE_15M -> {
                        ReminderRingtoneService.stopIfMatches(appContext, taskId, resolvedSlotMinute)
                        InAppAlarmPopupBus.dismissIfMatches(taskId, resolvedSlotMinute)
                        AlarmActivity.sendCloseBroadcast(appContext, taskId, resolvedSlotMinute)
                        val until = System.currentTimeMillis() + 15 * 60_000L
                        repo.snoozeTask(task, until, resolvedSlotMinute)
                        showToast(
                            appContext,
                            "Reporté de 15 minutes. Prochain rappel à ${FrenchDateFormatter.formatTime(until)}."
                        )
                    }

                    ACTION_SNOOZE_1H -> {
                        ReminderRingtoneService.stopIfMatches(appContext, taskId, resolvedSlotMinute)
                        InAppAlarmPopupBus.dismissIfMatches(taskId, resolvedSlotMinute)
                        AlarmActivity.sendCloseBroadcast(appContext, taskId, resolvedSlotMinute)
                        val until = System.currentTimeMillis() + 60 * 60_000L
                        repo.snoozeTask(task, until, resolvedSlotMinute)
                        showToast(
                            appContext,
                            "Reporté d'1 heure. Prochain rappel à ${FrenchDateFormatter.formatTime(until)}."
                        )
                    }

                    ACTION_SNOOZE_TOMORROW -> {
                        ReminderRingtoneService.stopIfMatches(appContext, taskId, resolvedSlotMinute)
                        InAppAlarmPopupBus.dismissIfMatches(taskId, resolvedSlotMinute)
                        AlarmActivity.sendCloseBroadcast(appContext, taskId, resolvedSlotMinute)
                        val until = RecurrenceEngine.computeTomorrowMorningMillis(
                            morningHour = prefs.morningReminderHour
                        )
                        repo.snoozeTask(task, until, resolvedSlotMinute)
                        showToast(
                            appContext,
                            "Reporté à demain. Prochain rappel à ${FrenchDateFormatter.formatTime(until)}."
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun handleDailyDigest(appContext: Context) {
        val prefs = RappelPreferences(appContext)
        val now = System.currentTimeMillis()
        val today = GentleNotificationPlanner.dayKey(now)
        val db = RappelDatabase.getInstance(appContext)
        val activeTasks = db.taskDao().getActiveTasksSync()

        if (NotificationHelper.hasNotificationPermission(appContext) &&
            prefs.lastGentleDigestDayKey != today &&
            GentleNotificationPlanner.canSendGentleNotification(
                prefs = prefs,
                nowMillis = now,
                isRingtoneActive = ReminderRingtoneService.isRinging
            )
        ) {
            val copy = GentleNotificationPlanner.buildDailyDigestCopy(
                userName = prefs.userName,
                activeTasks = activeTasks,
                nowMillis = now
            )
            if (copy != null) {
                NotificationHelper.showGentleOperatorNotification(
                    context = appContext,
                    notificationId = NotificationHelper.GENTLE_DIGEST_NOTIFICATION_ID,
                    title = copy.first,
                    body = copy.second
                )
                prefs.lastGentleDigestDayKey = today
                prefs.lastDailyDigestSentAtMillis = now
                prefs.lastGentleSentAtMillis = now
            }
        }
        GentleNotificationPlanner.syncGentleSchedule(appContext, activeTasks, prefs, now)
    }

    private suspend fun handlePreReminder(
        appContext: Context,
        taskId: Long,
        slotIndex: Int,
        slotMinute: Int,
        tickMillis: Long
    ) {
        val prefs = RappelPreferences(appContext)
        val now = System.currentTimeMillis()
        val resolvedTick = if (tickMillis > 0L) tickMillis else (now / 60_000L) * 60_000L
        val preKey = GentleNotificationPlanner.preReminderKey(taskId, slotMinute, resolvedTick)
        val db = RappelDatabase.getInstance(appContext)
        val dao = db.taskDao()
        val task = dao.getTaskByIdSync(taskId)

        if (task != null &&
            !task.isCompleted &&
            NotificationHelper.hasNotificationPermission(appContext) &&
            prefs.lastPreReminderKey != preKey &&
            GentleNotificationPlanner.canSendPreReminder(
                prefs = prefs,
                nowMillis = now,
                isRingtoneActive = ReminderRingtoneService.isRinging
            )
        ) {
            val slots = task.resolvedSlots()
            val resolvedSlotIdx = slots.indexOfFirst { it.normalizedMinute == slotMinute }
                .takeIf { it >= 0 } ?: slotIndex.coerceIn(0, (slots.size - 1).coerceAtLeast(0))
            val slot = slots.getOrNull(resolvedSlotIdx)
            if (slot != null && !slot.isDoneForCycle) {
                val triggerAt = RecurrenceEngine.slotTriggerAtMillis(task, slot)
                if (triggerAt > now + 60_000L) {
                    val (title, body) = GentleNotificationPlanner.buildPreReminderCopy(
                        userName = prefs.userName,
                        task = task,
                        slotMinute = slotMinute,
                        nowMillis = now,
                        triggerAtMillis = triggerAt
                    )
                    NotificationHelper.showGentleOperatorNotification(
                        context = appContext,
                        notificationId = NotificationHelper.preReminderNotificationId(taskId, slotMinute),
                        title = title,
                        body = body,
                        taskId = taskId,
                        slotIndex = resolvedSlotIdx,
                        slotMinute = slotMinute
                    )
                    prefs.lastPreReminderKey = preKey
                    prefs.lastPreReminderSentAtMillis = now
                    prefs.lastGentleSentAtMillis = now
                }
            }
        }

        val activeTasks = dao.getActiveTasksSync()
        GentleNotificationPlanner.syncGentleSchedule(appContext, activeTasks, prefs, now)
    }

    private fun isDeviceLockedOrScreenOff(context: Context): Boolean {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isLocked = km?.isKeyguardLocked == true
        val isScreenOff = pm?.isInteractive == false
        return isLocked || isScreenOff
    }

    private fun isAppInForeground(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            ?: return false
        val appProcesses = am.runningAppProcesses ?: return false
        val pkg = context.packageName
        return appProcesses.any { process ->
            process.processName == pkg &&
                process.importance == ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
        }
    }

    private fun showToast(context: Context, message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        const val ACTION_TRIGGER_REMINDER = "com.example.rappel.ACTION_TRIGGER_REMINDER"
        const val ACTION_STOP_ALARM = "com.example.rappel.ACTION_STOP_ALARM"
        const val ACTION_MARK_DONE = "com.example.rappel.ACTION_MARK_DONE"
        const val ACTION_SNOOZE_15M = "com.example.rappel.ACTION_SNOOZE_15M"
        const val ACTION_SNOOZE_1H = "com.example.rappel.ACTION_SNOOZE_1H"
        const val ACTION_SNOOZE_TOMORROW = "com.example.rappel.ACTION_SNOOZE_TOMORROW"
        const val ACTION_GENTLE_DAILY_DIGEST = "com.example.rappel.ACTION_GENTLE_DAILY_DIGEST"
        const val ACTION_GENTLE_PRE_REMINDER = "com.example.rappel.ACTION_GENTLE_PRE_REMINDER"

        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_SLOT_INDEX = "extra_slot_index"
        const val EXTRA_SLOT_MINUTE = "extra_slot_minute"
        const val EXTRA_IS_RELANCE = "extra_is_relance"
        const val EXTRA_TICK_MILLIS = "extra_tick_millis"
    }
}
