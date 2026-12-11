package com.example.domain

import com.example.data.model.RecurrenceKind
import com.example.data.model.TaskEntity
import com.example.data.model.TaskType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object FrenchDateFormatter {

    private val frenchLocale = Locale.FRENCH

    private val headerFormatLocal = ThreadLocal.withInitial {
        SimpleDateFormat("EEEE d MMMM", frenchLocale)
    }
    private val timeFormatLocal = ThreadLocal.withInitial {
        SimpleDateFormat("HH:mm", frenchLocale)
    }
    private val shortDateFormatLocal = ThreadLocal.withInitial {
        SimpleDateFormat("d MMM", frenchLocale)
    }
    private val fullDateFormatLocal = ThreadLocal.withInitial {
        SimpleDateFormat("EEE d MMM", frenchLocale)
    }
    private val calendarLocal = ThreadLocal.withInitial {
        Calendar.getInstance()
    }

    fun formatHeaderEyebrow(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val fmt = headerFormatLocal.get()!!.apply { this.timeZone = timeZone }
        return fmt.format(Date(nowMillis)).uppercase(frenchLocale)
    }

    fun formatTime(
        millis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val fmt = timeFormatLocal.get()!!.apply { this.timeZone = timeZone }
        return fmt.format(Date(millis))
    }

    fun formatSystemClockTime(
        context: android.content.Context,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        return android.text.format.DateFormat.getTimeFormat(context).format(Date(nowMillis))
    }

    fun formatShortDate(
        millis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val fmt = shortDateFormatLocal.get()!!.apply { this.timeZone = timeZone }
        return fmt.format(Date(millis))
    }

    fun formatFullDate(
        millis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val fmt = fullDateFormatLocal.get()!!.apply { this.timeZone = timeZone }
        return fmt.format(Date(millis)).replaceFirstChar { it.titlecase(frenchLocale) }
    }

    fun formatDueSummary(
        millis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val cal = calendarLocal.get()!!.apply {
            this.timeZone = timeZone
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStart = cal.timeInMillis
        cal.set(Calendar.HOUR_OF_DAY, 23)
        cal.set(Calendar.MINUTE, 59)
        cal.set(Calendar.SECOND, 59)
        cal.set(Calendar.MILLISECOND, 999)
        val todayEnd = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, 1)
        val tomorrowEnd = cal.timeInMillis

        val timePart = formatTime(millis, timeZone)
        return when {
            millis in todayStart..todayEnd -> "Aujourd'hui · $timePart"
            millis in (todayEnd + 1)..tomorrowEnd -> "Demain · $timePart"
            else -> "${formatShortDate(millis, timeZone)} · $timePart"
        }
    }

    fun formatRecurrenceLabel(task: TaskEntity): String? {
        if (task.taskType != TaskType.RECURRING) return null
        return formatRecurrenceLabel(
            kind = task.recurrenceKind ?: RecurrenceKind.EVERY_X_DAYS,
            intervalDays = task.recurrenceIntervalDays,
            weekdaysMask = task.recurrenceWeekdaysMask,
            monthDay = task.recurrenceMonthDay
        )
    }

    fun formatRecurrenceLabel(
        kind: RecurrenceKind,
        intervalDays: Int,
        weekdaysMask: Int,
        monthDay: Int
    ): String {
        return when (kind) {
            RecurrenceKind.EVERY_X_DAYS -> {
                when (intervalDays.coerceAtLeast(1)) {
                    1 -> "Chaque jour"
                    else -> "Tous les $intervalDays jours"
                }
            }

            RecurrenceKind.WEEKDAYS -> {
                if (weekdaysMask == RecurrenceEngine.ALL_WEEKDAYS_MASK || weekdaysMask == 0) {
                    "Chaque jour"
                } else if (weekdaysMask == 0b0011111) {
                    "Jours ouvrés"
                } else if (weekdaysMask == 0b1100000) {
                    "Week-end"
                } else {
                    val names = listOf("Lun", "Mar", "Mer", "Jeu", "Ven", "Sam", "Dim")
                    names.filterIndexed { index, _ ->
                        RecurrenceEngine.isDaySelected(weekdaysMask, index)
                    }.joinToString(", ")
                }
            }

            RecurrenceKind.MONTHLY -> {
                if (monthDay == 1) "Le 1er du mois" else "Le $monthDay du mois"
            }
        }
    }

    enum class DeadlineUrgency {
        EXPIRED,
        URGENT,
        UPCOMING
    }

    data class DeadlineBadge(
        val label: String,
        val urgency: DeadlineUrgency,
        val daysRemaining: Long
    )

    fun formatDeadlineBadge(
        deadlineAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): DeadlineBadge {
        val days = RecurrenceEngine.daysUntilDeadlineDay(deadlineAtMillis, nowMillis, timeZone)
        val shortDate = formatShortDate(deadlineAtMillis, timeZone)
        return when {
            days < 0L -> DeadlineBadge(
                label = "Dernier jour dépassé ($shortDate)",
                urgency = DeadlineUrgency.EXPIRED,
                daysRemaining = days
            )
            days == 0L -> DeadlineBadge(
                label = "Dernier jour aujourd'hui",
                urgency = DeadlineUrgency.URGENT,
                daysRemaining = 0L
            )
            days == 1L -> DeadlineBadge(
                label = "Dernier jour demain",
                urgency = DeadlineUrgency.URGENT,
                daysRemaining = 1L
            )
            days <= 7L -> DeadlineBadge(
                label = "Dernier jour dans $days j ($shortDate)",
                urgency = DeadlineUrgency.UPCOMING,
                daysRemaining = days
            )
            else -> DeadlineBadge(
                label = "Dernier jour · $shortDate",
                urgency = DeadlineUrgency.UPCOMING,
                daysRemaining = days
            )
        }
    }
}
