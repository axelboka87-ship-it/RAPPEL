package com.example.domain

import com.example.data.model.RecurrenceKind
import com.example.data.model.TaskAlarmSlot
import com.example.data.model.TaskEntity
import com.example.data.model.TaskType
import java.util.Calendar
import java.util.TimeZone

/**
 * Moteur déterministe de calcul d'échéances, créneaux horaires multiples et récurrences
 * basé sur Calendar (compatible API 24+).
 * Convention du masque de jours (recurrenceWeekdaysMask) :
 * bit 0 = Lundi .. bit 6 = Dimanche.
 */
object RecurrenceEngine {

    const val ALL_WEEKDAYS_MASK = 0b1111111

    fun calendarDayToBitIndex(calendarDayOfWeek: Int): Int = when (calendarDayOfWeek) {
        Calendar.MONDAY -> 0
        Calendar.TUESDAY -> 1
        Calendar.WEDNESDAY -> 2
        Calendar.THURSDAY -> 3
        Calendar.FRIDAY -> 4
        Calendar.SATURDAY -> 5
        Calendar.SUNDAY -> 6
        else -> 0
    }

    fun isDaySelected(mask: Int, bitIndex: Int): Boolean = (mask and (1 shl bitIndex)) != 0

    fun toggleDay(mask: Int, bitIndex: Int): Int = mask xor (1 shl bitIndex)

    fun combineDateWithMinuteOfDay(
        dateMillis: Long,
        minuteOfDay: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val clamped = minuteOfDay.coerceIn(0, TaskAlarmSlot.MAX_MINUTE_OF_DAY)
        return Calendar.getInstance(timeZone).apply {
            timeInMillis = dateMillis
            set(Calendar.HOUR_OF_DAY, clamped / 60)
            set(Calendar.MINUTE, clamped % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun slotTriggerAtMillis(
        task: TaskEntity,
        slot: TaskAlarmSlot,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        slot.snoozedUntilMillis?.takeIf { it > 0L }?.let { return it }
        return combineDateWithMinuteOfDay(task.dueAtMillis, slot.normalizedMinute, timeZone)
    }

    fun activeSlotsWithTrigger(
        task: TaskEntity,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<Pair<TaskAlarmSlot, Long>> {
        if (task.isCompleted) return emptyList()
        val slots = task.resolvedSlots(timeZone)
        return slots
            .filter { !it.isDoneForCycle }
            .map { slot -> slot to slotTriggerAtMillis(task, slot, timeZone) }
            .sortedBy { it.second }
    }

    fun nextActiveSlot(
        task: TaskEntity,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<TaskAlarmSlot, Long>? = activeSlotsWithTrigger(task, timeZone).firstOrNull()

    fun syncTaskSummaryFromSlots(
        task: TaskEntity,
        slots: List<TaskAlarmSlot>,
        baseDateMillis: Long = task.dueAtMillis,
        timeZone: TimeZone = TimeZone.getDefault()
    ): TaskEntity {
        val normalized = slots
            .distinctBy { it.normalizedMinute }
            .sortedBy { it.normalizedMinute }
            .take(TaskAlarmSlot.MAX_SLOTS_PER_TASK)

        val encoded = TaskAlarmSlot.encode(normalized)
        val tempTask = task.copy(dueAtMillis = baseDateMillis, alarmSlotsData = encoded)
        val earliest = activeSlotsWithTrigger(tempTask, timeZone).firstOrNull()

        if (earliest == null) {
            val firstSlot = normalized.firstOrNull()
            return tempTask.copy(
                snoozedUntilMillis = null,
                nagCount = 0,
                recurrenceHour = if (task.taskType == TaskType.RECURRING && firstSlot != null) {
                    firstSlot.hour
                } else {
                    task.recurrenceHour
                },
                recurrenceMinute = if (task.taskType == TaskType.RECURRING && firstSlot != null) {
                    firstSlot.minute
                } else {
                    task.recurrenceMinute
                }
            )
        }

        val (slot, _) = earliest
        val scheduledSlotTime = combineDateWithMinuteOfDay(baseDateMillis, slot.normalizedMinute, timeZone)
        return tempTask.copy(
            dueAtMillis = scheduledSlotTime,
            snoozedUntilMillis = slot.snoozedUntilMillis,
            nagCount = slot.nagCount,
            recurrenceHour = if (task.taskType == TaskType.RECURRING) slot.hour else task.recurrenceHour,
            recurrenceMinute = if (task.taskType == TaskType.RECURRING) slot.minute else task.recurrenceMinute
        )
    }

    data class SlotCompletionResult(
        val updatedTask: TaskEntity,
        val validatedSlotMinute: Int,
        val isWholeTaskCompleted: Boolean,
        val nextScheduledDueAtMillis: Long?
    )

    fun completeSlot(
        task: TaskEntity,
        slotMinute: Int? = null,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): SlotCompletionResult {
        val currentSlots = task.resolvedSlots(timeZone)
        val targetMinute = slotMinute?.takeIf { minute ->
            currentSlots.any { it.normalizedMinute == minute && !it.isDoneForCycle }
        } ?: nextActiveSlot(task, timeZone)?.first?.normalizedMinute
            ?: currentSlots.firstOrNull()?.normalizedMinute
            ?: 9 * 60

        val markedSlots = currentSlots.map { slot ->
            if (slot.normalizedMinute == targetMinute) {
                slot.copy(isDoneForCycle = true, snoozedUntilMillis = null, nagCount = 0)
            } else {
                slot
            }
        }
        val remainingActive = markedSlots.filter { !it.isDoneForCycle }

        if (remainingActive.isNotEmpty()) {
            val synced = syncTaskSummaryFromSlots(
                task = task.copy(isCompleted = false, completedAtMillis = null),
                slots = markedSlots,
                baseDateMillis = task.dueAtMillis,
                timeZone = timeZone
            )
            return SlotCompletionResult(
                updatedTask = synced,
                validatedSlotMinute = targetMinute,
                isWholeTaskCompleted = false,
                nextScheduledDueAtMillis = synced.effectiveDueAtMillis
            )
        }

        if (task.taskType == TaskType.RECURRING) {
            val nextDayFirstDue = computeNextOccurrenceAfterCompletion(task, nowMillis, timeZone)
            if (task.deadlineAtMillis != null && nextDayFirstDue > task.deadlineAtMillis) {
                val finished = task.copy(
                    isCompleted = true,
                    completedAtMillis = nowMillis,
                    snoozedUntilMillis = null,
                    nagCount = 0,
                    alarmSlotsData = TaskAlarmSlot.encode(markedSlots)
                )
                return SlotCompletionResult(
                    updatedTask = finished,
                    validatedSlotMinute = targetMinute,
                    isWholeTaskCompleted = true,
                    nextScheduledDueAtMillis = null
                )
            }

            val resetSlots = markedSlots.map { slot ->
                slot.copy(isDoneForCycle = false, snoozedUntilMillis = null, nagCount = 0)
            }
            val syncedNext = syncTaskSummaryFromSlots(
                task = task.copy(
                    dueAtMillis = nextDayFirstDue,
                    snoozedUntilMillis = null,
                    nagCount = 0,
                    isCompleted = false,
                    completedAtMillis = nowMillis
                ),
                slots = resetSlots,
                baseDateMillis = nextDayFirstDue,
                timeZone = timeZone
            )
            return SlotCompletionResult(
                updatedTask = syncedNext,
                validatedSlotMinute = targetMinute,
                isWholeTaskCompleted = false,
                nextScheduledDueAtMillis = syncedNext.effectiveDueAtMillis
            )
        }

        val completedOneTime = task.copy(
            isCompleted = true,
            completedAtMillis = nowMillis,
            snoozedUntilMillis = null,
            nagCount = 0,
            alarmSlotsData = TaskAlarmSlot.encode(markedSlots)
        )
        return SlotCompletionResult(
            updatedTask = completedOneTime,
            validatedSlotMinute = targetMinute,
            isWholeTaskCompleted = true,
            nextScheduledDueAtMillis = null
        )
    }

    fun snoozeSlot(
        task: TaskEntity,
        slotMinute: Int? = null,
        snoozeUntilMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): TaskEntity {
        val currentSlots = task.resolvedSlots(timeZone)
        val targetMinute = slotMinute?.takeIf { minute ->
            currentSlots.any { it.normalizedMinute == minute }
        } ?: nextActiveSlot(task, timeZone)?.first?.normalizedMinute
            ?: currentSlots.firstOrNull()?.normalizedMinute
            ?: 9 * 60

        val updatedSlots = currentSlots.map { slot ->
            if (slot.normalizedMinute == targetMinute) {
                slot.copy(
                    isDoneForCycle = false,
                    snoozedUntilMillis = snoozeUntilMillis,
                    nagCount = 0
                )
            } else {
                slot
            }
        }
        return syncTaskSummaryFromSlots(
            task = task.copy(isCompleted = false, completedAtMillis = null),
            slots = updatedSlots,
            baseDateMillis = task.dueAtMillis,
            timeZone = timeZone
        )
    }

    fun minuteOfDayFromMillis(
        millis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Int {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = millis }
        return TaskAlarmSlot.fromHourMinute(
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE)
        )
    }

    fun reactivateCompletedTask(
        task: TaskEntity,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): TaskEntity {
        val resetSlots = task.resolvedSlots(timeZone).map {
            it.copy(isDoneForCycle = false, snoozedUntilMillis = null, nagCount = 0)
        }
        val baseUncompleted = task.copy(
            isCompleted = false,
            completedAtMillis = null,
            snoozedUntilMillis = null,
            nagCount = 0
        )
        if (task.effectiveDueAtMillis > nowMillis) {
            return syncTaskSummaryFromSlots(
                task = baseUncompleted,
                slots = resetSlots,
                baseDateMillis = task.dueAtMillis,
                timeZone = timeZone
            )
        }

        if (task.taskType == TaskType.RECURRING) {
            val (nextDue, initialSlots) = computeInitialRecurringSchedule(
                kind = task.recurrenceKind ?: RecurrenceKind.EVERY_X_DAYS,
                intervalDays = task.recurrenceIntervalDays,
                weekdaysMask = task.recurrenceWeekdaysMask,
                monthDay = task.recurrenceMonthDay,
                timesMinutes = resetSlots.map { it.normalizedMinute },
                nowMillis = nowMillis,
                timeZone = timeZone
            )
            return syncTaskSummaryFromSlots(
                task = baseUncompleted.copy(dueAtMillis = nextDue),
                slots = initialSlots,
                baseDateMillis = nextDue,
                timeZone = timeZone
            )
        }

        val restoredDue = ((nowMillis + 60 * 60_000L) / 60_000L) * 60_000L
        val restoredMinute = minuteOfDayFromMillis(restoredDue, timeZone)
        if (resetSlots.size <= 1) {
            return syncTaskSummaryFromSlots(
                task = baseUncompleted.copy(dueAtMillis = restoredDue),
                slots = listOf(TaskAlarmSlot(minuteOfDay = restoredMinute)),
                baseDateMillis = restoredDue,
                timeZone = timeZone
            )
        }

        val markedToday = resetSlots.map { slot ->
            val slotTime = combineDateWithMinuteOfDay(restoredDue, slot.normalizedMinute, timeZone)
            slot.copy(isDoneForCycle = slotTime <= nowMillis)
        }
        return if (markedToday.any { !it.isDoneForCycle }) {
            syncTaskSummaryFromSlots(
                task = baseUncompleted,
                slots = markedToday,
                baseDateMillis = restoredDue,
                timeZone = timeZone
            )
        } else {
            val tomorrowBase = Calendar.getInstance(timeZone).apply {
                timeInMillis = restoredDue
                add(Calendar.DAY_OF_YEAR, 1)
            }.timeInMillis
            syncTaskSummaryFromSlots(
                task = baseUncompleted,
                slots = resetSlots,
                baseDateMillis = tomorrowBase,
                timeZone = timeZone
            )
        }
    }

    fun rescheduleTaskToDue(
        task: TaskEntity,
        newDueAtMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): TaskEntity {
        val updatedDeadline = if (task.deadlineAtMillis != null && newDueAtMillis > task.deadlineAtMillis) {
            null
        } else {
            task.deadlineAtMillis
        }
        val newMinute = minuteOfDayFromMillis(newDueAtMillis, timeZone)
        val existingSlots = task.resolvedSlots(timeZone)
        val targetSlots = if (existingSlots.size > 1 && existingSlots.any { it.normalizedMinute == newMinute }) {
            existingSlots.map { slot ->
                slot.copy(
                    isDoneForCycle = slot.normalizedMinute < newMinute,
                    snoozedUntilMillis = null,
                    nagCount = 0
                )
            }
        } else {
            listOf(TaskAlarmSlot(minuteOfDay = newMinute))
        }
        return syncTaskSummaryFromSlots(
            task = task.copy(
                dueAtMillis = newDueAtMillis,
                snoozedUntilMillis = null,
                deadlineAtMillis = updatedDeadline,
                isCompleted = false,
                completedAtMillis = null,
                nagCount = 0
            ),
            slots = targetSlots,
            baseDateMillis = newDueAtMillis,
            timeZone = timeZone
        )
    }

    fun incrementSlotNagCount(
        task: TaskEntity,
        slotMinute: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<TaskEntity, Int> {
        val currentSlots = task.resolvedSlots(timeZone)
        var newNag = task.nagCount + 1
        val updatedSlots = currentSlots.map { slot ->
            if (slot.normalizedMinute == slotMinute) {
                newNag = slot.nagCount + 1
                slot.copy(nagCount = newNag)
            } else {
                slot
            }
        }
        val synced = syncTaskSummaryFromSlots(
            task = task,
            slots = updatedSlots,
            baseDateMillis = task.dueAtMillis,
            timeZone = timeZone
        )
        return synced to newNag
    }

    /**
     * Calcule la date initiale et l'état des créneaux pour une tâche répétitive à plusieurs horaires.
     * Si aujourd'hui est un jour valide et qu'il reste au moins une heure future, démarre aujourd'hui
     * en marquant les heures déjà écoulées du jour comme accomplies pour ce cycle.
     */
    fun computeInitialRecurringSchedule(
        kind: RecurrenceKind,
        intervalDays: Int,
        weekdaysMask: Int,
        monthDay: Int,
        timesMinutes: List<Int>,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<Long, List<TaskAlarmSlot>> {
        val sortedTimes = timesMinutes
            .map { it.coerceIn(0, TaskAlarmSlot.MAX_MINUTE_OF_DAY) }
            .distinct()
            .sorted()
            .ifEmpty { listOf(TaskAlarmSlot.fromHourMinute(9, 0)) }
            .take(TaskAlarmSlot.MAX_SLOTS_PER_TASK)

        val firstMinute = sortedTimes.first()
        val lastMinute = sortedTimes.last()

        val firstDayLastMillis = computeInitialRecurringDueAt(
            kind = kind,
            intervalDays = intervalDays,
            weekdaysMask = weekdaysMask,
            monthDay = monthDay,
            hour = lastMinute / 60,
            minute = lastMinute % 60,
            nowMillis = nowMillis,
            timeZone = timeZone
        )

        val slots = sortedTimes.map { m ->
            val candidateMillis = combineDateWithMinuteOfDay(firstDayLastMillis, m, timeZone)
            TaskAlarmSlot(
                minuteOfDay = m,
                isDoneForCycle = candidateMillis <= nowMillis
            )
        }
        val activeFirst = slots.firstOrNull { !it.isDoneForCycle } ?: TaskAlarmSlot(minuteOfDay = firstMinute)
        val effectiveDue = combineDateWithMinuteOfDay(firstDayLastMillis, activeFirst.normalizedMinute, timeZone)
        return effectiveDue to slots
    }

    fun computeInitialRecurringDueAt(
        kind: RecurrenceKind,
        intervalDays: Int,
        weekdaysMask: Int,
        monthDay: Int,
        hour: Int,
        minute: Int,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        return when (kind) {
            RecurrenceKind.EVERY_X_DAYS -> {
                val step = intervalDays.coerceAtLeast(1)
                if (cal.timeInMillis <= nowMillis) {
                    cal.add(Calendar.DAY_OF_YEAR, step)
                }
                cal.timeInMillis
            }

            RecurrenceKind.WEEKDAYS -> {
                val effectiveMask = if (weekdaysMask == 0) ALL_WEEKDAYS_MASK else weekdaysMask
                for (offset in 0..14) {
                    val candidate = (cal.clone() as Calendar).apply {
                        add(Calendar.DAY_OF_YEAR, offset)
                    }
                    val bit = calendarDayToBitIndex(candidate.get(Calendar.DAY_OF_WEEK))
                    if (isDaySelected(effectiveMask, bit) && candidate.timeInMillis > nowMillis) {
                        return candidate.timeInMillis
                    }
                }
                cal.add(Calendar.DAY_OF_YEAR, 1)
                cal.timeInMillis
            }

            RecurrenceKind.MONTHLY -> {
                val targetDay = monthDay.coerceIn(1, 31)
                setClampedMonthDay(cal, targetDay)
                if (cal.timeInMillis <= nowMillis) {
                    cal.set(Calendar.DAY_OF_MONTH, 1)
                    cal.add(Calendar.MONTH, 1)
                    setClampedMonthDay(cal, targetDay)
                }
                cal.timeInMillis
            }
        }
    }

    fun computeNextOccurrenceAfterCompletion(
        task: TaskEntity,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        if (task.taskType != TaskType.RECURRING) return task.dueAtMillis

        val slots = task.resolvedSlots(timeZone)
        val firstSlot = slots.firstOrNull()
        val targetHour = firstSlot?.hour ?: task.recurrenceHour
        val targetMinute = firstSlot?.minute ?: task.recurrenceMinute

        val kind = task.recurrenceKind ?: RecurrenceKind.EVERY_X_DAYS
        val anchorMillis = maxOf(task.dueAtMillis, nowMillis)
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = task.dueAtMillis
            set(Calendar.HOUR_OF_DAY, targetHour)
            set(Calendar.MINUTE, targetMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        return when (kind) {
            RecurrenceKind.EVERY_X_DAYS -> {
                val step = task.recurrenceIntervalDays.coerceAtLeast(1)
                while (cal.timeInMillis <= anchorMillis) {
                    cal.add(Calendar.DAY_OF_YEAR, step)
                }
                cal.timeInMillis
            }

            RecurrenceKind.WEEKDAYS -> {
                val effectiveMask = if (task.recurrenceWeekdaysMask == 0) {
                    ALL_WEEKDAYS_MASK
                } else {
                    task.recurrenceWeekdaysMask
                }
                val startCal = Calendar.getInstance(timeZone).apply {
                    timeInMillis = anchorMillis
                    set(Calendar.HOUR_OF_DAY, targetHour)
                    set(Calendar.MINUTE, targetMinute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                for (offset in 0..14) {
                    val candidate = (startCal.clone() as Calendar).apply {
                        add(Calendar.DAY_OF_YEAR, offset)
                    }
                    val bit = calendarDayToBitIndex(candidate.get(Calendar.DAY_OF_WEEK))
                    if (isDaySelected(effectiveMask, bit) && candidate.timeInMillis > anchorMillis) {
                        return candidate.timeInMillis
                    }
                }
                startCal.add(Calendar.DAY_OF_YEAR, 1)
                startCal.timeInMillis
            }

            RecurrenceKind.MONTHLY -> {
                val targetDay = task.recurrenceMonthDay.coerceIn(1, 31)
                val monthCal = Calendar.getInstance(timeZone).apply {
                    timeInMillis = anchorMillis
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, targetHour)
                    set(Calendar.MINUTE, targetMinute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                setClampedMonthDay(monthCal, targetDay)
                while (monthCal.timeInMillis <= anchorMillis) {
                    monthCal.set(Calendar.DAY_OF_MONTH, 1)
                    monthCal.add(Calendar.MONTH, 1)
                    setClampedMonthDay(monthCal, targetDay)
                }
                monthCal.timeInMillis
            }
        }
    }

    fun computeTomorrowMorningMillis(
        morningHour: Int = 9,
        morningMinute: Int = 0,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        return Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, morningHour)
            set(Calendar.MINUTE, morningMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun startOfTodayMillis(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long = Calendar.getInstance(timeZone).apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun endOfTodayMillis(
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long = endOfDayMillis(nowMillis, timeZone)

    fun endOfDayMillis(
        dayMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long = Calendar.getInstance(timeZone).apply {
        timeInMillis = dayMillis
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis

    fun daysUntilDeadlineDay(
        deadlineAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val todayCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = startOfTodayMillis(nowMillis, timeZone)
        }
        val targetCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = startOfTodayMillis(deadlineAtMillis, timeZone)
        }
        var days = 0L
        if (targetCal.timeInMillis >= todayCal.timeInMillis) {
            while (todayCal.get(Calendar.YEAR) != targetCal.get(Calendar.YEAR) ||
                todayCal.get(Calendar.DAY_OF_YEAR) != targetCal.get(Calendar.DAY_OF_YEAR)
            ) {
                todayCal.add(Calendar.DAY_OF_YEAR, 1)
                days++
                if (days > 3650L) break
            }
        } else {
            while (todayCal.get(Calendar.YEAR) != targetCal.get(Calendar.YEAR) ||
                todayCal.get(Calendar.DAY_OF_YEAR) != targetCal.get(Calendar.DAY_OF_YEAR)
            ) {
                todayCal.add(Calendar.DAY_OF_YEAR, -1)
                days--
                if (days < -3650L) break
            }
        }
        return days
    }

    private fun setClampedMonthDay(cal: Calendar, targetDay: Int) {
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        cal.set(Calendar.DAY_OF_MONTH, targetDay.coerceAtMost(maxDay))
    }
}
