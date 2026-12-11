package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.local.RappelPreferences
import com.example.data.model.TaskEntity
import com.example.domain.RecurrenceEngine

class ReminderScheduler(private val context: Context) {

    private val alarmManager: AlarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canScheduleExactAlarms(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
    }

    fun schedulePrimaryReminder(task: TaskEntity) {
        cancelAllAlarmIntentsForTask(task.id)
        if (task.isCompleted) {
            NotificationHelper.dismissNotification(context, task.id)
            return
        }

        val now = System.currentTimeMillis()
        val slots = task.resolvedSlots()
        slots.forEachIndexed { slotIndex, slot ->
            if (!slot.isDoneForCycle) {
                val rawTrigger = RecurrenceEngine.slotTriggerAtMillis(task, slot)
                if (shouldSchedulePrimarySlot(rawTrigger, now)) {
                    val triggerAtMillis = maxOf(rawTrigger, now + 2_000L)
                    val pendingIntent = buildAlarmPendingIntent(
                        taskId = task.id,
                        slotIndex = slotIndex,
                        slotMinute = slot.normalizedMinute,
                        isRelance = false
                    )
                    scheduleExactOrFallback(triggerAtMillis, pendingIntent)
                }
            }
        }
    }

    fun scheduleAutoRelance(
        taskId: Long,
        slotIndex: Int = 0,
        slotMinute: Int = -1,
        delayMinutes: Int
    ) {
        val clampedMinutes = delayMinutes.coerceIn(
            RappelPreferences.MIN_RELANCE_MINUTES,
            RappelPreferences.MAX_RELANCE_MINUTES
        )
        val delayMillis = clampedMinutes * 60_000L
        val triggerAtMillis = System.currentTimeMillis() + delayMillis
        val pendingIntent = buildAlarmPendingIntent(
            taskId = taskId,
            slotIndex = slotIndex,
            slotMinute = slotMinute,
            isRelance = true
        )
        scheduleExactOrFallback(triggerAtMillis, pendingIntent)
    }

    fun cancelSlotRelance(taskId: Long, slotIndex: Int) {
        cancelIntentByRequestCode(
            relanceRequestCode(taskId, slotIndex),
            ReminderReceiver.ACTION_TRIGGER_REMINDER
        )
    }

    fun cancelAllForTask(taskId: Long) {
        cancelAllAlarmIntentsForTask(taskId)
        NotificationHelper.dismissNotification(context, taskId)
    }

    private fun cancelAllAlarmIntentsForTask(taskId: Long) {
        for (slotIndex in 0 until NotificationHelper.MAX_SLOTS) {
            cancelIntentByRequestCode(
                primaryRequestCode(taskId, slotIndex),
                ReminderReceiver.ACTION_TRIGGER_REMINDER
            )
            cancelIntentByRequestCode(
                relanceRequestCode(taskId, slotIndex),
                ReminderReceiver.ACTION_TRIGGER_REMINDER
            )
            cancelIntentByRequestCode(
                preReminderRequestCode(taskId, slotIndex),
                ReminderReceiver.ACTION_GENTLE_PRE_REMINDER
            )
        }
    }

    private fun cancelIntentByRequestCode(requestCode: Int, action: String) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            this.action = action
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            alarmManager.cancel(pi)
            pi.cancel()
        }
    }

    private fun buildAlarmPendingIntent(
        taskId: Long,
        slotIndex: Int,
        slotMinute: Int,
        isRelance: Boolean
    ): PendingIntent {
        val safeSlotIndex = slotIndex.coerceIn(0, NotificationHelper.MAX_SLOTS - 1)
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_TRIGGER_REMINDER
            putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
            putExtra(ReminderReceiver.EXTRA_SLOT_INDEX, safeSlotIndex)
            putExtra(ReminderReceiver.EXTRA_SLOT_MINUTE, slotMinute)
            putExtra(ReminderReceiver.EXTRA_IS_RELANCE, isRelance)
        }
        val requestCode = if (isRelance) {
            relanceRequestCode(taskId, safeSlotIndex)
        } else {
            primaryRequestCode(taskId, safeSlotIndex)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun scheduleExactOrFallback(triggerAtMillis: Long, pendingIntent: PendingIntent) {
        try {
            if (canScheduleExactAlarms()) {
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
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    companion object {
        private const val PAST_SLOT_GRACE_MILLIS = 60_000L

        internal fun shouldSchedulePrimarySlot(rawTriggerMillis: Long, nowMillis: Long): Boolean =
            rawTriggerMillis >= nowMillis - PAST_SLOT_GRACE_MILLIS

        internal fun primaryRequestCode(taskId: Long, slotIndex: Int = 0): Int =
            NotificationHelper.slotRequestCode(taskId, slotIndex, NotificationHelper.OFFSET_PRIMARY_ALARM)

        internal fun relanceRequestCode(taskId: Long, slotIndex: Int = 0): Int =
            NotificationHelper.slotRequestCode(taskId, slotIndex, NotificationHelper.OFFSET_RELANCE_ALARM)

        internal fun preReminderRequestCode(taskId: Long, slotIndex: Int = 0): Int =
            NotificationHelper.slotRequestCode(taskId, slotIndex, NotificationHelper.OFFSET_PRE_REMINDER)
    }
}
