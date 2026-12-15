package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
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
 * Planifie et génère les notifications simples et préventives (sans alarme en boucle) :
 * - Résumé doux du jour (max 1 fois/jour à l'heure matinale choisie)
 * - Pré-rappels réguliers avant chaque échéance selon la fenêtre (2..48 h) et l'intervalle (5..240 min) choisis
 */
object GentleNotificationPlanner {

    private const val MIN_GAP_BEFORE_ALARM_MILLIS = 4 * 60_000L
    private const val MAX_LOOKAHEAD_MILLIS = 54 * 60 * 60_000L
    private const val ALARM_CONFLICT_MARGIN_MILLIS = 3 * 60_000L
    private const val DIGEST_COOLDOWN_MILLIS = 90 * 60_000L
    private const val PRE_REMINDER_ANTI_BURST_MILLIS = 45_000L
    private const val TICK_PAST_GRACE_MILLIS = 30_000L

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

    fun formatPreReminderCountdown(remainingMillis: Long): String {
        val safeMinutes = ((remainingMillis.coerceAtLeast(60_000L)) + 29_999L) / 60_000L
        val hours = safeMinutes / 60L
        val mins = safeMinutes % 60L
        return when {
            hours >= 24L -> {
                val days = hours / 24L
                val remHours = hours % 24L
                if (remHours == 0L) "dans $days j" else "dans $days j ${remHours} h"
            }
            hours > 0L && mins == 0L -> "dans $hours h"
            hours > 0L -> String.format(Locale.FRENCH, "dans %d h %02d", hours, mins)
            else -> "dans $safeMinutes min"
        }
    }

    fun buildPreReminderCopy(
        userName: String,
        task: TaskEntity,
        slotMinute: Int,
        nowMillis: Long = System.currentTimeMillis(),
        triggerAtMillis: Long? = null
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
        val countdownText = triggerAtMillis?.let { trigger ->
            val diff = trigger - nowMillis
            if (diff > 60_000L) formatPreReminderCountdown(diff) else "bientôt"
        } ?: "bientôt"

        val title = "Rappel à venir · $timeLabel"
        val body = if (cleanName.isNotEmpty()) {
            "$cleanName, « ${task.title} » est prévu $countdownText (à $timeLabel)$deadlineNote."
        } else {
            "« ${task.title} » est prévu $countdownText (à $timeLabel)$deadlineNote."
        }
        return title to body
    }

    fun computeRegularPreReminderTicks(
        triggerAtMillis: Long,
        windowHours: Int,
        intervalMinutes: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): List<Long> {
        val safeWindowHours = windowHours.coerceIn(
            RappelPreferences.MIN_UPCOMING_WINDOW_HOURS,
            RappelPreferences.MAX_UPCOMING_WINDOW_HOURS
        )
        val safeIntervalMinutes = intervalMinutes.coerceIn(
            RappelPreferences.MIN_UPCOMING_INTERVAL_MINUTES,
            RappelPreferences.MAX_UPCOMING_INTERVAL_MINUTES
        )
        val windowMillis = safeWindowHours * 60 * 60_000L
        val intervalMillis = safeIntervalMinutes * 60_000L
        if (triggerAtMillis <= nowMillis) return emptyList()

        val minTick = nowMillis - TICK_PAST_GRACE_MILLIS
        val maxTick = triggerAtMillis - MIN_GAP_BEFORE_ALARM_MILLIS
        val windowStart = triggerAtMillis - windowMillis
        if (maxTick < minTick) return emptyList()

        val ticks = ArrayList<Long>()
        var k = 1L
        while (true) {
            val offset = k * intervalMillis
            if (offset > windowMillis) break
            val tick = triggerAtMillis - offset
            if (tick in minTick..maxTick && tick >= windowStart) {
                ticks.add(tick)
            }
            k++
        }
        ticks.sort()
        return ticks
    }

    fun isDailyDigestCooldownElapsed(
        lastDigestSentAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean = lastDigestSentAtMillis <= 0L || (nowMillis - lastDigestSentAtMillis) >= DIGEST_COOLDOWN_MILLIS

    fun isPreReminderCooldownElapsed(
        lastPreReminderSentAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean = lastPreReminderSentAtMillis <= 0L || (nowMillis - lastPreReminderSentAtMillis) >= PRE_REMINDER_ANTI_BURST_MILLIS

    fun canSendGentleNotification(
        prefs: RappelPreferences,
        nowMillis: Long = System.currentTimeMillis(),
        isRingtoneActive: Boolean = false
    ): Boolean {
        if (!prefs.gentleNotificationsEnabled) return false
        if (isRingtoneActive) return false
        return isDailyDigestCooldownElapsed(prefs.lastDailyDigestSentAtMillis, nowMillis)
    }

    fun canSendPreReminder(
        prefs: RappelPreferences,
        nowMillis: Long = System.currentTimeMillis(),
        isRingtoneActive: Boolean = false
    ): Boolean {
        if (!prefs.gentleNotificationsEnabled) return false
        if (isRingtoneActive) return false
        return isPreReminderCooldownElapsed(prefs.lastPreReminderSentAtMillis, nowMillis)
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

        // 2. Prochain pré-rappel régulier parmi toutes les échéances à venir
        val candidate = selectNextPreReminderCandidate(
            activeTasks = activeTasks,
            windowHours = prefs.upcomingReminderWindowHours,
            intervalMinutes = prefs.upcomingReminderIntervalMinutes,
            lastPreReminderKey = prefs.lastPreReminderKey,
            lastPreReminderSentAtMillis = prefs.lastPreReminderSentAtMillis,
            nowMillis = nowMillis
        )
        if (candidate != null) {
            val prePi = buildPreReminderPendingIntent(
                context = context,
                taskId = candidate.task.id,
                slotIndex = candidate.slotIndex,
                slotMinute = candidate.slot.normalizedMinute,
                tickMillis = candidate.preTriggerMillis
            )
            scheduleExactOrIdle(alarmManager, candidate.scheduledFireAtMillis, prePi)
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
        val preTriggerMillis: Long,
        val triggerAtMillis: Long,
        val scheduledFireAtMillis: Long = preTriggerMillis
    )

    internal fun selectNextPreReminderCandidate(
        activeTasks: List<TaskEntity>,
        windowHours: Int,
        intervalMinutes: Int,
        lastPreReminderKey: String,
        lastPreReminderSentAtMillis: Long = 0L,
        nowMillis: Long = System.currentTimeMillis()
    ): PreReminderCandidate? {
        val allTriggers = activeTasks
            .filter { !it.isCompleted }
            .flatMap { task ->
                RecurrenceEngine.activeSlotsWithTrigger(task).map { it.second }
            }

        val earliestAllowedByCooldown = if (lastPreReminderSentAtMillis > 0L) {
            lastPreReminderSentAtMillis + PRE_REMINDER_ANTI_BURST_MILLIS + 1_000L
        } else {
            0L
        }

        var best: PreReminderCandidate? = null

        for (task in activeTasks) {
            if (task.isCompleted) continue
            val slots = task.resolvedSlots()
            slots.forEachIndexed { idx, slot ->
                if (slot.isDoneForCycle) return@forEachIndexed
                val triggerAt = RecurrenceEngine.slotTriggerAtMillis(task, slot)
                val delta = triggerAt - nowMillis
                if (delta <= MIN_GAP_BEFORE_ALARM_MILLIS || delta > MAX_LOOKAHEAD_MILLIS) {
                    return@forEachIndexed
                }

                val ticks = computeRegularPreReminderTicks(
                    triggerAtMillis = triggerAt,
                    windowHours = windowHours,
                    intervalMinutes = intervalMinutes,
                    nowMillis = nowMillis
                )
                for (tickAt in ticks) {
                    val key = preReminderKey(task.id, slot.normalizedMinute, tickAt)
                    if (lastPreReminderKey == key) continue

                    val effectiveFireAt = maxOf(tickAt, nowMillis + 2_000L, earliestAllowedByCooldown)
                    if (effectiveFireAt >= triggerAt - MIN_GAP_BEFORE_ALARM_MILLIS) {
                        continue
                    }

                    // Éviter toute superposition immédiate avec une autre alarme sonore principale
                    val clashesWithOtherAlarm = allTriggers.any { other ->
                        other != triggerAt &&
                            (abs(other - tickAt) < ALARM_CONFLICT_MARGIN_MILLIS ||
                                abs(other - effectiveFireAt) < ALARM_CONFLICT_MARGIN_MILLIS)
                    }
                    if (clashesWithOtherAlarm) continue

                    if (best == null || effectiveFireAt < best.scheduledFireAtMillis) {
                        best = PreReminderCandidate(
                            task = task,
                            slotIndex = idx,
                            slot = slot,
                            preTriggerMillis = tickAt,
                            triggerAtMillis = triggerAt,
                            scheduledFireAtMillis = effectiveFireAt
                        )
                    }
                    break
                }
            }
        }
        return best
    }

    fun preReminderKey(taskId: Long, slotMinute: Int, tickMillis: Long): String {
        return "${taskId}_${slotMinute}_$tickMillis"
    }

    private fun scheduleExactOrIdle(
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        pendingIntent: PendingIntent
    ) {
        try {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else {
                true
            }
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        } catch (_: SecurityException) {
            runCatching {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
                )
            }
        }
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
        slotMinute: Int,
        tickMillis: Long
    ): PendingIntent {
        val safeSlotIndex = slotIndex.coerceIn(0, NotificationHelper.MAX_SLOTS - 1)
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_GENTLE_PRE_REMINDER
            putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
            putExtra(ReminderReceiver.EXTRA_SLOT_INDEX, safeSlotIndex)
            putExtra(ReminderReceiver.EXTRA_SLOT_MINUTE, slotMinute)
            putExtra(ReminderReceiver.EXTRA_TICK_MILLIS, tickMillis)
        }
        return PendingIntent.getBroadcast(
            context,
            ReminderScheduler.preReminderRequestCode(taskId, safeSlotIndex),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
