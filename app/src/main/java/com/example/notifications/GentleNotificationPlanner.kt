package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.data.local.RappelPreferences
import com.example.data.model.TaskAlarmSlot
import com.example.data.model.TaskEntity
import com.example.domain.FrenchDateFormatter
import com.example.domain.RecurrenceEngine
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Planifie et génère les notifications simples occasionnelles (style opérateur mobile) :
 * - Résumé doux du jour (max 1 fois/jour à l'heure matinale choisie)
 * - Pré-rappel discret ~30 min avant une échéance importante
 * Sans alarme sonore en boucle, sur un canal séparé avec garde-fous anti-spam.
 */
object GentleNotificationPlanner {

    private const val PRE_REMINDER_LEAD_MILLIS = 30 * 60_000L
    private const val MIN_WINDOW_BEFORE_ALARM_MILLIS = 35 * 60_000L
    private const val MAX_LOOKAHEAD_MILLIS = 36 * 60 * 60_000L
    private const val ALARM_CONFLICT_MARGIN_MILLIS = 20 * 60_000L
    private const val COOLDOWN_MILLIS = 90 * 60_000L

    fun dayKey(millis: Long = System.currentTimeMillis()): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(millis))
    }

    fun buildDailyDigestCopy(
        userName: String,
        activeTasks: List<TaskEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<String, String>? {
        val endOfToday = RecurrenceEngine.endOfTodayMillis(nowMillis)
        var overdueCount = 0
        var todayCount = 0
        var nextTodayTask: Pair<TaskEntity, Long>? = null

        for (task in activeTasks) {
            if (task.isCompleted) continue
            val nextSlot = RecurrenceEngine.nextActiveSlot(task) ?: continue
            val due = nextSlot.second
            when {
                due < nowMillis -> overdueCount++
                due <= endOfToday -> {
                    todayCount++
                    if (nextTodayTask == null || due < nextTodayTask.second) {
                        nextTodayTask = task to due
                    }
                }
            }
        }

        if (overdueCount == 0 && todayCount == 0) return null

        val cleanName = userName.trim().substringBefore(' ')
        val title = if (cleanName.isNotEmpty()) {
            "Rappel · Bonjour $cleanName"
        } else {
            "Rappel · Aperçu du jour"
        }

        val body = when {
            overdueCount > 0 && todayCount > 0 ->
                "$overdueCount en retard et $todayCount prévu${if (todayCount > 1) "s" else ""} aujourd'hui. Gardez le cap en douceur."
            overdueCount > 0 ->
                "$overdueCount rappel${if (overdueCount > 1) "s" else ""} en attente — prenez un instant pour faire le point."
            nextTodayTask != null -> {
                val time = FrenchDateFormatter.formatTime(nextTodayTask.second)
                if (todayCount == 1) {
                    "1 rappel prévu aujourd'hui : « ${nextTodayTask.first.title} » à $time."
                } else {
                    "$todayCount rappels aujourd'hui, à commencer par « ${nextTodayTask.first.title} » à $time."
                }
            }
            else -> "Votre journée est prête dans Rappel."
        }
        return title to body
    }

    fun buildPreReminderCopy(
        userName: String,
        task: TaskEntity,
        slotMinute: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): Pair<String, String> {
        val cleanName = userName.trim().substringBefore(' ')
        val timeLabel = TaskAlarmSlot.formatMinuteOfDay(slotMinute)
        val deadlineDays = task.deadlineAtMillis?.let {
            RecurrenceEngine.daysUntilDeadlineDay(it, nowMillis)
        }
        val deadlineNote = when (deadlineDays) {
            0L -> " (dernier jour aujourd'hui)"
            1L -> " (dernier jour demain)"
            else -> ""
        }
        val title = "Rappel doux · À $timeLabel"
        val body = if (cleanName.isNotEmpty()) {
            "$cleanName, « ${task.title} » approche dans 30 min$deadlineNote."
        } else {
            "« ${task.title} » est prévu à $timeLabel$deadlineNote."
        }
        return title to body
    }

    fun canSendGentleNotification(
        prefs: RappelPreferences,
        nowMillis: Long = System.currentTimeMillis(),
        isRingtoneActive: Boolean = false
    ): Boolean {
        if (!prefs.gentleNotificationsEnabled) return false
        if (isRingtoneActive) return false
        val lastSent = prefs.lastGentleSentAtMillis
        return lastSent <= 0L || (nowMillis - lastSent) >= COOLDOWN_MILLIS
    }

    fun syncGentleSchedule(
        context: Context,
        activeTasks: List<TaskEntity>,
        prefs: RappelPreferences = RappelPreferences(context),
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        cancelDailyDigest(context, alarmManager)
        cancelAllPreReminders(context, alarmManager, activeTasks)

        if (!prefs.gentleNotificationsEnabled || !NotificationHelper.hasNotificationPermission(context)) {
            NotificationHelper.dismissGentleNotifications(context)
            return
        }

        // 1. Résumé doux du jour
        val digestTarget = computeNextDigestTriggerMillis(prefs, nowMillis)
        val digestPi = buildDigestPendingIntent(context)
        runCatching {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, digestTarget, digestPi)
        }

        // 2. Au plus 1 pré-rappel doux sur la prochaine échéance éligible sans conflit
        val candidate = selectNextPreReminderCandidate(activeTasks, prefs, nowMillis)
        if (candidate != null) {
            val (task, slotIndex, slot, preTriggerMillis) = candidate
            val prePi = buildPreReminderPendingIntent(
                context = context,
                taskId = task.id,
                slotIndex = slotIndex,
                slotMinute = slot.normalizedMinute
            )
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, preTriggerMillis, prePi)
            }
        }
    }

    fun computeNextDigestTriggerMillis(
        prefs: RappelPreferences,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val today = dayKey(nowMillis)
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, prefs.morningReminderHour)
            set(Calendar.MINUTE, 10)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (cal.timeInMillis <= nowMillis + 5 * 60_000L || prefs.lastGentleDigestDayKey == today) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }

    internal data class PreReminderCandidate(
        val task: TaskEntity,
        val slotIndex: Int,
        val slot: TaskAlarmSlot,
        val preTriggerMillis: Long
    )

    internal fun selectNextPreReminderCandidate(
        activeTasks: List<TaskEntity>,
        prefs: RappelPreferences,
        nowMillis: Long = System.currentTimeMillis()
    ): PreReminderCandidate? {
        val allTriggers = activeTasks
            .filter { !it.isCompleted }
            .flatMap { task ->
                RecurrenceEngine.activeSlotsWithTrigger(task).map { it.second }
            }

        var best: PreReminderCandidate? = null
        val today = dayKey(nowMillis)

        for (task in activeTasks) {
            if (task.isCompleted) continue
            val slots = task.resolvedSlots()
            slots.forEachIndexed { idx, slot ->
                if (slot.isDoneForCycle) return@forEachIndexed
                val triggerAt = RecurrenceEngine.slotTriggerAtMillis(task, slot)
                val delta = triggerAt - nowMillis
                if (delta < MIN_WINDOW_BEFORE_ALARM_MILLIS || delta > MAX_LOOKAHEAD_MILLIS) {
                    return@forEachIndexed
                }

                // Priorité aux tâches avec date limite proche ou créneaux planifiés à distance
                val hasUpcomingDeadline = task.deadlineAtMillis != null &&
                    RecurrenceEngine.daysUntilDeadlineDay(task.deadlineAtMillis, nowMillis) <= 2L
                val isFarEnough = delta >= 90 * 60_000L
                if (!hasUpcomingDeadline && !isFarEnough) return@forEachIndexed

                val preTrigger = triggerAt - PRE_REMINDER_LEAD_MILLIS
                val key = "${task.id}_${slot.normalizedMinute}_$today"
                if (prefs.lastPreReminderKey == key) return@forEachIndexed

                // Éviter tout conflit proche d'une vraie alarme (hors celle qu'on pré-rappelle)
                val clashesWithOtherAlarm = allTriggers.any { other ->
                    other != triggerAt && abs(other - preTrigger) < ALARM_CONFLICT_MARGIN_MILLIS
                }
                if (clashesWithOtherAlarm) return@forEachIndexed

                if (best == null || preTrigger < best.preTriggerMillis) {
                    best = PreReminderCandidate(task, idx, slot, preTrigger)
                }
            }
        }
        return best
    }

    private fun cancelDailyDigest(context: Context, alarmManager: AlarmManager) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_GENTLE_DAILY_DIGEST
        }
        val pi = PendingIntent.getBroadcast(
            context,
            NotificationHelper.GENTLE_DIGEST_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    private fun cancelAllPreReminders(
        context: Context,
        alarmManager: AlarmManager,
        activeTasks: List<TaskEntity>
    ) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_GENTLE_PRE_REMINDER
        }
        for (task in activeTasks) {
            for (slotIndex in 0 until NotificationHelper.MAX_SLOTS) {
                val pi = PendingIntent.getBroadcast(
                    context,
                    ReminderScheduler.preReminderRequestCode(task.id, slotIndex),
                    intent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
                )
                if (pi != null) {
                    alarmManager.cancel(pi)
                    pi.cancel()
                }
            }
        }
    }

    private fun buildDigestPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_GENTLE_DAILY_DIGEST
        }
        return PendingIntent.getBroadcast(
            context,
            NotificationHelper.GENTLE_DIGEST_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildPreReminderPendingIntent(
        context: Context,
        taskId: Long,
        slotIndex: Int,
        slotMinute: Int
    ): PendingIntent {
        val safeSlotIndex = slotIndex.coerceIn(0, NotificationHelper.MAX_SLOTS - 1)
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_GENTLE_PRE_REMINDER
            putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
            putExtra(ReminderReceiver.EXTRA_SLOT_INDEX, safeSlotIndex)
            putExtra(ReminderReceiver.EXTRA_SLOT_MINUTE, slotMinute)
        }
        return PendingIntent.getBroadcast(
            context,
            ReminderScheduler.preReminderRequestCode(taskId, safeSlotIndex),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
