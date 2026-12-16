package com.example.domain

import com.example.data.model.RecurrenceKind
import com.example.data.model.TaskAlarmSlot
import com.example.data.model.TaskEntity
import com.example.data.model.TaskType
import com.example.notifications.GentleNotificationPlanner
import com.example.notifications.NotificationHelper
import com.example.notifications.ReminderScheduler
import com.example.ui.components.AppBackground
import com.example.ui.theme.paletteForBackgroundId
import com.example.update.AppUpdateChecker
import com.example.update.AppUpdateScheduler
import com.example.update.AppUpdateStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RecurrenceEngineTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    private fun millis(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(utc).apply {
            clear()
            set(year, monthZeroBased, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun everyXDays_advancesStrictlyPastNow() {
        val due = millis(2026, Calendar.DECEMBER, 1, 9, 0)
        val now = millis(2026, Calendar.DECEMBER, 5, 10, 0)
        val task = TaskEntity(
            id = 1L,
            title = "Arroser les plantes",
            taskType = TaskType.RECURRING,
            dueAtMillis = due,
            recurrenceKind = RecurrenceKind.EVERY_X_DAYS,
            recurrenceIntervalDays = 3,
            recurrenceHour = 9,
            recurrenceMinute = 0
        )

        val next = RecurrenceEngine.computeNextOccurrenceAfterCompletion(task, now, utc)
        // Dec 1 + 3 = Dec 4 (<= Dec 5), +3 = Dec 7 (> Dec 5)
        assertEquals(millis(2026, Calendar.DECEMBER, 7, 9, 0), next)
    }

    @Test
    fun weekdays_findsNextSelectedWeekday() {
        // Wednesday Dec 9, 2026
        val now = millis(2026, Calendar.DECEMBER, 9, 10, 0)
        // Friday (bit 4) and Monday (bit 0)
        val mask = (1 shl 0) or (1 shl 4)
        val initial = RecurrenceEngine.computeInitialRecurringDueAt(
            kind = RecurrenceKind.WEEKDAYS,
            intervalDays = 1,
            weekdaysMask = mask,
            monthDay = 1,
            hour = 18,
            minute = 30,
            nowMillis = now,
            timeZone = utc
        )
        // Friday Dec 11, 2026 at 18:30
        assertEquals(millis(2026, Calendar.DECEMBER, 11, 18, 30), initial)
    }

    @Test
    fun monthly_clampsDay31ToFebruaryEnd() {
        val due = millis(2026, Calendar.JANUARY, 31, 9, 0)
        val now = millis(2026, Calendar.JANUARY, 31, 9, 5)
        val task = TaskEntity(
            id = 2L,
            title = "Facture mensuelle",
            taskType = TaskType.RECURRING,
            dueAtMillis = due,
            recurrenceKind = RecurrenceKind.MONTHLY,
            recurrenceMonthDay = 31,
            recurrenceHour = 9,
            recurrenceMinute = 0
        )

        val next = RecurrenceEngine.computeNextOccurrenceAfterCompletion(task, now, utc)
        // 2026 is not leap year -> Feb 28
        assertEquals(millis(2026, Calendar.FEBRUARY, 28, 9, 0), next)
        assertTrue(next > now)
    }

    @Test
    fun multiSlotOneTime_doneOnFirstSlotKeepsSecondSlotActiveWithoutCompletingTask() {
        val slotMorning = TaskAlarmSlot(minuteOfDay = 7 * 60)
        val slotEvening = TaskAlarmSlot(minuteOfDay = 17 * 60)
        val task = TaskEntity(
            id = 10L,
            title = "Médicament",
            taskType = TaskType.ONE_TIME,
            dueAtMillis = millis(2026, Calendar.DECEMBER, 10, 7, 0),
            alarmSlotsData = TaskAlarmSlot.encode(listOf(slotMorning, slotEvening))
        )

        val firstCompletion = RecurrenceEngine.completeSlot(
            task = task,
            slotMinute = 7 * 60,
            nowMillis = millis(2026, Calendar.DECEMBER, 10, 7, 2),
            timeZone = utc
        )
        assertFalse(firstCompletion.isWholeTaskCompleted)
        assertFalse(firstCompletion.updatedTask.isCompleted)
        assertEquals(7 * 60, firstCompletion.validatedSlotMinute)
        assertEquals(
            millis(2026, Calendar.DECEMBER, 10, 17, 0),
            firstCompletion.updatedTask.effectiveDueAtMillis
        )
        val updatedSlots = firstCompletion.updatedTask.resolvedSlots(utc)
        assertTrue(updatedSlots[0].isDoneForCycle)
        assertFalse(updatedSlots[1].isDoneForCycle)

        val secondCompletion = RecurrenceEngine.completeSlot(
            task = firstCompletion.updatedTask,
            slotMinute = 17 * 60,
            nowMillis = millis(2026, Calendar.DECEMBER, 10, 17, 1),
            timeZone = utc
        )
        assertTrue(secondCompletion.isWholeTaskCompleted)
        assertTrue(secondCompletion.updatedTask.isCompleted)
    }

    @Test
    fun multiSlotRecurring_completingAllSlotsResetsBothForNextCycle() {
        val slot7 = TaskAlarmSlot(minuteOfDay = 7 * 60)
        val slot17 = TaskAlarmSlot(minuteOfDay = 17 * 60)
        val task = TaskEntity(
            id = 11L,
            title = "Hydratation",
            taskType = TaskType.RECURRING,
            dueAtMillis = millis(2026, Calendar.DECEMBER, 10, 7, 0),
            recurrenceKind = RecurrenceKind.EVERY_X_DAYS,
            recurrenceIntervalDays = 1,
            recurrenceHour = 7,
            recurrenceMinute = 0,
            alarmSlotsData = TaskAlarmSlot.encode(listOf(slot7, slot17))
        )

        val afterMorning = RecurrenceEngine.completeSlot(
            task = task,
            slotMinute = 7 * 60,
            nowMillis = millis(2026, Calendar.DECEMBER, 10, 7, 1),
            timeZone = utc
        )
        assertFalse(afterMorning.isWholeTaskCompleted)
        assertEquals(millis(2026, Calendar.DECEMBER, 10, 17, 0), afterMorning.nextScheduledDueAtMillis)

        val afterEvening = RecurrenceEngine.completeSlot(
            task = afterMorning.updatedTask,
            slotMinute = 17 * 60,
            nowMillis = millis(2026, Calendar.DECEMBER, 10, 17, 5),
            timeZone = utc
        )
        assertFalse(afterEvening.isWholeTaskCompleted)
        assertEquals(millis(2026, Calendar.DECEMBER, 11, 7, 0), afterEvening.nextScheduledDueAtMillis)
        val nextCycleSlots = afterEvening.updatedTask.resolvedSlots(utc)
        assertEquals(2, nextCycleSlots.size)
        assertTrue(nextCycleSlots.none { it.isDoneForCycle })
    }

    @Test
    fun multiSlotSnooze_updatesOnlyTargetedSlot() {
        val task = TaskEntity(
            id = 12L,
            title = "Pause",
            taskType = TaskType.ONE_TIME,
            dueAtMillis = millis(2026, Calendar.DECEMBER, 10, 9, 0),
            alarmSlotsData = TaskAlarmSlot.encode(
                listOf(TaskAlarmSlot(9 * 60), TaskAlarmSlot(18 * 60))
            )
        )
        val snoozeTarget = millis(2026, Calendar.DECEMBER, 10, 9, 15)
        val snoozed = RecurrenceEngine.snoozeSlot(task, 9 * 60, snoozeTarget, utc)
        val slots = snoozed.resolvedSlots(utc)
        assertEquals(snoozeTarget, slots[0].snoozedUntilMillis)
        assertNull(slots[1].snoozedUntilMillis)
        assertEquals(snoozeTarget, snoozed.effectiveDueAtMillis)
    }

    @Test
    fun snoozeSlot_onCompletedTask_clearsIsCompletedAndCompletedAtMillis() {
        val completedAt = millis(2026, Calendar.DECEMBER, 10, 9, 5)
        val task = TaskEntity(
            id = 13L,
            title = "Appeler le médecin",
            taskType = TaskType.ONE_TIME,
            dueAtMillis = millis(2026, Calendar.DECEMBER, 10, 9, 0),
            isCompleted = true,
            completedAtMillis = completedAt
        )
        val snoozeTarget = millis(2026, Calendar.DECEMBER, 10, 10, 0)
        val snoozed = RecurrenceEngine.snoozeSlot(task, 9 * 60, snoozeTarget, utc)

        assertFalse(snoozed.isCompleted)
        assertNull(snoozed.completedAtMillis)
        assertEquals(snoozeTarget, snoozed.effectiveDueAtMillis)
    }

    @Test
    fun initialRecurringSchedule_midDayMarksPastSlotDoneAndKeepsFutureSlot() {
        val now = millis(2026, Calendar.DECEMBER, 10, 12, 0)
        val (firstDue, slots) = RecurrenceEngine.computeInitialRecurringSchedule(
            kind = RecurrenceKind.EVERY_X_DAYS,
            intervalDays = 1,
            weekdaysMask = 0,
            monthDay = 1,
            timesMinutes = listOf(7 * 60, 17 * 60),
            nowMillis = now,
            timeZone = utc
        )
        assertEquals(millis(2026, Calendar.DECEMBER, 10, 17, 0), firstDue)
        assertTrue(slots[0].isDoneForCycle)
        assertFalse(slots[1].isDoneForCycle)
    }

    @Test
    fun deadlineDayDiff_and_badgeFormatting_workCorrectly() {
        val now = millis(2026, Calendar.DECEMBER, 10, 14, 0)
        val todayEnd = RecurrenceEngine.endOfDayMillis(now, utc)
        val tomorrowEnd = RecurrenceEngine.endOfDayMillis(millis(2026, Calendar.DECEMBER, 11, 8, 0), utc)
        val yesterdayEnd = RecurrenceEngine.endOfDayMillis(millis(2026, Calendar.DECEMBER, 9, 8, 0), utc)

        assertEquals(0L, RecurrenceEngine.daysUntilDeadlineDay(todayEnd, now, utc))
        assertEquals(1L, RecurrenceEngine.daysUntilDeadlineDay(tomorrowEnd, now, utc))
        assertEquals(-1L, RecurrenceEngine.daysUntilDeadlineDay(yesterdayEnd, now, utc))

        val todayBadge = FrenchDateFormatter.formatDeadlineBadge(todayEnd, now, utc)
        assertEquals("Dernier jour aujourd'hui", todayBadge.label)
        assertEquals(FrenchDateFormatter.DeadlineUrgency.URGENT, todayBadge.urgency)

        val expiredBadge = FrenchDateFormatter.formatDeadlineBadge(yesterdayEnd, now, utc)
        assertEquals(FrenchDateFormatter.DeadlineUrgency.EXPIRED, expiredBadge.urgency)
    }

    @Test
    fun pendingIntentRequestCodes_neverCollideAcrossTasksSlotsAndActions() {
        val codes = mutableSetOf<Int>()
        val notifIds = mutableSetOf<Int>()
        for (taskId in listOf(1L, 2L, 10L, 999L, 50_000L)) {
            for (slotIndex in 0 until NotificationHelper.MAX_SLOTS) {
                val slotCodes = listOf(
                    ReminderScheduler.primaryRequestCode(taskId, slotIndex),
                    ReminderScheduler.relanceRequestCode(taskId, slotIndex),
                    ReminderScheduler.preReminderRequestCode(taskId, slotIndex),
                    NotificationHelper.contentRequestCode(taskId, slotIndex),
                    NotificationHelper.actionRequestCode(taskId, NotificationHelper.OFFSET_DELETE_STOP, slotIndex),
                    NotificationHelper.actionRequestCode(taskId, NotificationHelper.OFFSET_ACTION_STOP, slotIndex),
                    NotificationHelper.actionRequestCode(taskId, NotificationHelper.OFFSET_ACTION_DONE, slotIndex),
                    NotificationHelper.actionRequestCode(taskId, NotificationHelper.OFFSET_ACTION_SNOOZE_15M, slotIndex),
                    NotificationHelper.actionRequestCode(taskId, NotificationHelper.OFFSET_ACTION_SNOOZE_1H, slotIndex),
                    NotificationHelper.actionRequestCode(taskId, NotificationHelper.OFFSET_FULL_SCREEN, slotIndex)
                )
                assertEquals(slotCodes.size, slotCodes.toSet().size)
                assertTrue(codes.addAll(slotCodes))
            }
            val n1 = NotificationHelper.notificationId(taskId, 7 * 60)
            val n2 = NotificationHelper.notificationId(taskId, 17 * 60)
            val p1 = NotificationHelper.preReminderNotificationId(taskId, 7 * 60)
            assertTrue(notifIds.add(n1))
            assertTrue(notifIds.add(n2))
            assertTrue(notifIds.add(p1))
        }
    }

    @Test
    fun gentleNotificationPlanner_buildsDigestAndPreReminderCopy() {
        val now = millis(2026, Calendar.DECEMBER, 10, 8, 10)
        val task = TaskEntity(
            id = 5L,
            title = "Prendre vitamines",
            dueAtMillis = millis(2026, Calendar.DECEMBER, 10, 14, 0),
            deadlineAtMillis = millis(2026, Calendar.DECEMBER, 10, 23, 59)
        )
        val digest = GentleNotificationPlanner.buildDailyDigestCopy("Alex", listOf(task), now)
        assertNotNull(digest)
        assertTrue(digest!!.first.contains("Alex"))
        assertTrue(digest.second.contains("Prendre vitamines"))

        val pre = GentleNotificationPlanner.buildPreReminderCopy("Alex", task, 14 * 60, now)
        assertTrue(pre.first.contains("14:00"))
        assertTrue(pre.second.contains("Alex"))
        assertTrue(pre.second.contains("dernier jour aujourd'hui"))
    }

    @Test
    fun wallpaperPalettes_areDistinctAcrossAllTenBackgrounds() {
        assertEquals(13, AppBackground.entries.size)
        val accents = AppBackground.entries.map { paletteForBackgroundId(it.id).accentPrimary }.toSet()
        assertEquals(AppBackground.entries.size, accents.size)
        assertEquals(AppBackground.AZURE_SAND, AppBackground.fromId("AZURE_SAND"))
        assertEquals(AppBackground.TURQUOISE_LAGOON, AppBackground.fromId("TURQUOISE_LAGOON"))
        assertEquals(AppBackground.GOLDEN_CROSSWALK, AppBackground.fromId("GOLDEN_CROSSWALK"))
        assertTrue(AppBackground.AZURE_SAND.isNew)
        assertTrue(AppBackground.TURQUOISE_LAGOON.isNew)
        assertTrue(AppBackground.GOLDEN_CROSSWALK.isNew)
    }

    @Test
    fun appUpdateChecker_normalizesUrlsAndParsesGithubAndCustomManifests() {
        assertEquals(
            "https://github.com/phoenix/rappel/releases/latest/download/update.json",
            AppUpdateChecker.normalizeUpdateSourceUrl("phoenix/rappel")
        )
        assertEquals(
            "https://github.com/phoenix/rappel/releases/latest/download/update.json",
            AppUpdateChecker.normalizeUpdateSourceUrl("https://github.com/phoenix/rappel")
        )
        assertEquals(
            "https://example.com/rappel-update.json",
            AppUpdateChecker.normalizeUpdateSourceUrl("https://example.com/rappel-update.json")
        )

        val githubJson = """
            {
              "tag_name": "v1.2.0",
              "html_url": "https://github.com/phoenix/rappel/releases/tag/v1.2.0",
              "body": "Alarme plein écran",
              "assets": [
                {
                  "name": "rappel-v1.2.0.apk",
                  "browser_download_url": "https://github.com/phoenix/rappel/releases/download/v1.2.0/rappel.apk"
                }
              ]
            }
        """.trimIndent()
        val parsedGithub = AppUpdateChecker.parseUpdateManifest(githubJson, 1, "1.0")
        assertTrue(parsedGithub is AppUpdateStatus.UpdateAvailable)
        val avail = parsedGithub as AppUpdateStatus.UpdateAvailable
        assertEquals("v1.2.0", avail.latestVersionName)
        assertEquals(
            "https://github.com/phoenix/rappel/releases/download/v1.2.0/rappel.apk",
            avail.downloadUrl
        )

        val upToDateJson = """
            {
              "versionCode": 1,
              "versionName": "1.0",
              "downloadUrl": "https://example.com/app.apk"
            }
        """.trimIndent()
        val parsedCurrent = AppUpdateChecker.parseUpdateManifest(upToDateJson, 1, "1.0")
        assertTrue(parsedCurrent is AppUpdateStatus.UpToDate)

        val draftGithubJson = """
            {
              "draft": true,
              "tag_name": "v2.0.0",
              "html_url": "https://github.com/phoenix/rappel/releases/tag/v2.0.0"
            }
        """.trimIndent()
        assertTrue(AppUpdateChecker.parseUpdateManifest(draftGithubJson, 1, "1.0") is AppUpdateStatus.UpToDate)

        val unsafeUrlJson = """
            {
              "versionCode": 3,
              "versionName": "1.3.0",
              "downloadUrl": "javascript:alert(1)"
            }
        """.trimIndent()
        assertTrue(AppUpdateChecker.parseUpdateManifest(unsafeUrlJson, 1, "1.0") is AppUpdateStatus.UpToDate)
    }

    @Test
    fun scheduler_skipsStalePastSlotsButAllowsCurrentMinuteAndFutureSlots() {
        val now = millis(2026, Calendar.DECEMBER, 10, 11, 0)
        assertFalse(ReminderScheduler.shouldSchedulePrimarySlot(now - 61_000L, now))
        assertFalse(ReminderScheduler.shouldSchedulePrimarySlot(millis(2026, Calendar.DECEMBER, 10, 7, 0), now))
        assertTrue(ReminderScheduler.shouldSchedulePrimarySlot(now - 30_000L, now))
        assertTrue(ReminderScheduler.shouldSchedulePrimarySlot(now + 60_000L, now))
    }

    @Test
    fun appUpdateChecker_isRemoteNewer_and_schedulerIntervalIsTwoHours() {
        assertEquals(2L, AppUpdateScheduler.UPDATE_CHECK_INTERVAL_HOURS)
        assertEquals(2 * 60 * 60_000L, AppUpdateScheduler.UPDATE_CHECK_INTERVAL_MILLIS)

        assertTrue(AppUpdateChecker.isRemoteNewer(remoteVersionCode = 2, remoteVersionName = "1.0", currentVersionCode = 1, currentVersionName = "1.0"))
        assertTrue(AppUpdateChecker.isRemoteNewer(remoteVersionCode = null, remoteVersionName = "v1.1.0", currentVersionCode = 1, currentVersionName = "1.0"))
        assertFalse(AppUpdateChecker.isRemoteNewer(remoteVersionCode = 1, remoteVersionName = "1.0", currentVersionCode = 1, currentVersionName = "1.0"))
        assertFalse(AppUpdateChecker.isRemoteNewer(remoteVersionCode = 1, remoteVersionName = "0.9.5", currentVersionCode = 2, currentVersionName = "1.0"))
    }

    @Test
    fun rescheduleTaskToDue_adoptsNewChosenHourInsteadOfOldExpiredSlot() {
        val oldDue = millis(2026, Calendar.DECEMBER, 10, 9, 0)
        val completedTask = TaskEntity(
            id = 20L,
            title = "Appeler la banque",
            taskType = TaskType.ONE_TIME,
            dueAtMillis = oldDue,
            isCompleted = true,
            completedAtMillis = millis(2026, Calendar.DECEMBER, 10, 9, 5),
            alarmSlotsData = TaskAlarmSlot.encode(
                listOf(TaskAlarmSlot(minuteOfDay = 9 * 60, isDoneForCycle = true))
            )
        )
        val newTarget = millis(2026, Calendar.DECEMBER, 10, 16, 30)
        val rescheduled = RecurrenceEngine.rescheduleTaskToDue(completedTask, newTarget, utc)

        assertFalse(rescheduled.isCompleted)
        assertNull(rescheduled.completedAtMillis)
        assertEquals(newTarget, rescheduled.effectiveDueAtMillis)
        val slots = rescheduled.resolvedSlots(utc)
        assertEquals(1, slots.size)
        assertEquals(16 * 60 + 30, slots[0].normalizedMinute)
        assertFalse(slots[0].isDoneForCycle)
    }

    @Test
    fun reactivateCompletedTask_updatesPastOneTimeTaskToNextHourAndAdvancesPastMultiSlotToTomorrow() {
        val now = millis(2026, Calendar.DECEMBER, 10, 15, 20)
        val pastSingle = TaskEntity(
            id = 21L,
            title = "Poster le courrier",
            taskType = TaskType.ONE_TIME,
            dueAtMillis = millis(2026, Calendar.DECEMBER, 10, 9, 0),
            isCompleted = true,
            completedAtMillis = millis(2026, Calendar.DECEMBER, 10, 9, 10)
        )
        val reactivatedSingle = RecurrenceEngine.reactivateCompletedTask(pastSingle, now, utc)
        assertFalse(reactivatedSingle.isCompleted)
        assertNull(reactivatedSingle.completedAtMillis)
        assertEquals(millis(2026, Calendar.DECEMBER, 10, 16, 20), reactivatedSingle.effectiveDueAtMillis)

        val pastMulti = TaskEntity(
            id = 22L,
            title = "Vitamines",
            taskType = TaskType.ONE_TIME,
            dueAtMillis = millis(2026, Calendar.DECEMBER, 10, 8, 0),
            isCompleted = true,
            completedAtMillis = millis(2026, Calendar.DECEMBER, 10, 12, 5),
            alarmSlotsData = TaskAlarmSlot.encode(
                listOf(
                    TaskAlarmSlot(minuteOfDay = 8 * 60, isDoneForCycle = true),
                    TaskAlarmSlot(minuteOfDay = 12 * 60, isDoneForCycle = true)
                )
            )
        )
        val reactivatedMulti = RecurrenceEngine.reactivateCompletedTask(pastMulti, now, utc)
        assertFalse(reactivatedMulti.isCompleted)
        assertEquals(millis(2026, Calendar.DECEMBER, 11, 8, 0), reactivatedMulti.effectiveDueAtMillis)
    }
}
