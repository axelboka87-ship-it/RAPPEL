package com.example.data.model

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.Calendar
import java.util.TimeZone

enum class TaskType {
    ONE_TIME,
    RECURRING
}

enum class RecurrenceKind {
    EVERY_X_DAYS,
    WEEKDAYS,
    MONTHLY
}

@Immutable
@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val tagLabel: String? = null,
    val taskType: TaskType = TaskType.ONE_TIME,
    val dueAtMillis: Long,
    val snoozedUntilMillis: Long? = null,
    val isCompleted: Boolean = false,
    val completedAtMillis: Long? = null,
    val recurrenceKind: RecurrenceKind? = null,
    val recurrenceIntervalDays: Int = 1,
    val recurrenceWeekdaysMask: Int = 0,
    val recurrenceMonthDay: Int = 1,
    val recurrenceHour: Int = 9,
    val recurrenceMinute: Int = 0,
    val autoRelanceEnabled: Boolean = true,
    val nagCount: Int = 0,
    val deadlineAtMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val alarmSlotsData: String = ""
) {
    val effectiveDueAtMillis: Long
        get() = snoozedUntilMillis ?: dueAtMillis

    fun resolvedSlots(timeZone: TimeZone = TimeZone.getDefault()): List<TaskAlarmSlot> {
        val decoded = TaskAlarmSlot.decode(alarmSlotsData)
        if (decoded.isNotEmpty()) return decoded

        val minuteOfDay = if (taskType == TaskType.RECURRING) {
            TaskAlarmSlot.fromHourMinute(recurrenceHour, recurrenceMinute)
        } else {
            val cal = Calendar.getInstance(timeZone).apply { timeInMillis = dueAtMillis }
            TaskAlarmSlot.fromHourMinute(
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE)
            )
        }
        return listOf(
            TaskAlarmSlot(
                minuteOfDay = minuteOfDay,
                isDoneForCycle = isCompleted,
                snoozedUntilMillis = snoozedUntilMillis,
                nagCount = nagCount
            )
        )
    }

    fun hasMultipleSlots(timeZone: TimeZone = TimeZone.getDefault()): Boolean =
        resolvedSlots(timeZone).size > 1
}
