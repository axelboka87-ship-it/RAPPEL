package com.example.data.model

import androidx.compose.runtime.Immutable
import java.util.Locale

/**
 * Représente une heure d'alarme distincte rattachée à une même tâche pour une journée donnée.
 */
@Immutable
data class TaskAlarmSlot(
    val minuteOfDay: Int,
    val isDoneForCycle: Boolean = false,
    val snoozedUntilMillis: Long? = null,
    val nagCount: Int = 0
) {
    val normalizedMinute: Int
        get() = minuteOfDay.coerceIn(0, MAX_MINUTE_OF_DAY)

    val hour: Int
        get() = normalizedMinute / 60

    val minute: Int
        get() = normalizedMinute % 60

    fun formattedTime(): String = String.format(Locale.FRENCH, "%02d:%02d", hour, minute)

    companion object {
        const val MAX_SLOTS_PER_TASK = 8
        const val MAX_MINUTE_OF_DAY = 23 * 60 + 59

        fun fromHourMinute(hour: Int, minute: Int): Int =
            (hour.coerceIn(0, 23) * 60) + minute.coerceIn(0, 59)

        fun formatMinuteOfDay(minuteOfDay: Int): String {
            val clamped = minuteOfDay.coerceIn(0, MAX_MINUTE_OF_DAY)
            return String.format(Locale.FRENCH, "%02d:%02d", clamped / 60, clamped % 60)
        }

        fun encode(slots: List<TaskAlarmSlot>): String {
            if (slots.isEmpty()) return ""
            return slots
                .distinctBy { it.normalizedMinute }
                .sortedBy { it.normalizedMinute }
                .take(MAX_SLOTS_PER_TASK)
                .joinToString(separator = ";") { slot ->
                    val doneFlag = if (slot.isDoneForCycle) 1 else 0
                    val snooze = slot.snoozedUntilMillis?.takeIf { it > 0L } ?: 0L
                    val nags = slot.nagCount.coerceAtLeast(0)
                    "${slot.normalizedMinute}|$doneFlag|$snooze|$nags"
                }
        }

        fun decode(raw: String): List<TaskAlarmSlot> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return emptyList()
            return trimmed.split(";")
                .mapNotNull { entry ->
                    val parts = entry.split("|")
                    if (parts.isEmpty()) return@mapNotNull null
                    val minuteOfDay = parts[0].toIntOrNull()?.takeIf { it in 0..MAX_MINUTE_OF_DAY }
                        ?: return@mapNotNull null
                    val done = parts.getOrNull(1)?.toIntOrNull() == 1
                    val snooze = parts.getOrNull(2)?.toLongOrNull()?.takeIf { it > 0L }
                    val nags = parts.getOrNull(3)?.toIntOrNull()?.coerceAtLeast(0) ?: 0
                    TaskAlarmSlot(
                        minuteOfDay = minuteOfDay,
                        isDoneForCycle = done,
                        snoozedUntilMillis = snooze,
                        nagCount = nags
                    )
                }
                .distinctBy { it.normalizedMinute }
                .sortedBy { it.normalizedMinute }
                .take(MAX_SLOTS_PER_TASK)
        }
    }
}
