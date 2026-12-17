package com.example

import com.example.data.model.TaskAlarmSlot
import com.example.data.model.TaskEntity
import com.example.data.model.TaskType
import com.example.notifications.GentleNotificationSound
import com.example.notifications.GentleNotificationPlanner
import com.example.notifications.NotificationSound
import com.example.ui.sheets.buildWhatsAppBadgeTag
import com.example.ui.sheets.buildWhatsAppSupportMessage
import com.example.update.AppUpdateChecker
import com.example.update.AppUpdateInstaller
import com.example.update.AppUpdateStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class RappelLogicTest {

    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    private fun millis(year: Int, monthZeroBased: Int, day: Int, hour: Int, minute: Int): Long {
        return Calendar.getInstance(utc).apply {
            clear()
            set(year, monthZeroBased, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun regularPreReminderTicks_anchorBackwardAndRespectWindowAndInterval() {
        val trigger = millis(2026, Calendar.DECEMBER, 10, 18, 0)
        val now = millis(2026, Calendar.DECEMBER, 10, 11, 30)

        // Fenêtre 6 h avant 18:00 (= 12:00..18:00), toutes les 60 min -> 12:00, 13:00, 14:00, 15:00, 16:00, 17:00
        val ticks = GentleNotificationPlanner.computeRegularPreReminderTicks(
            triggerAtMillis = trigger,
            windowHours = 6,
            intervalMinutes = 60,
            nowMillis = now
        )
        assertEquals(
            listOf(
                millis(2026, Calendar.DECEMBER, 10, 12, 0),
                millis(2026, Calendar.DECEMBER, 10, 13, 0),
                millis(2026, Calendar.DECEMBER, 10, 14, 0),
                millis(2026, Calendar.DECEMBER, 10, 15, 0),
                millis(2026, Calendar.DECEMBER, 10, 16, 0),
                millis(2026, Calendar.DECEMBER, 10, 17, 0)
            ),
            ticks
        )
    }

    @Test
    fun regularPreReminderTicks_handlesMaxWindow48hAndShortInterval15m() {
        val trigger = millis(2026, Calendar.DECEMBER, 12, 18, 0)
        val now = millis(2026, Calendar.DECEMBER, 10, 18, 0)

        val ticks = GentleNotificationPlanner.computeRegularPreReminderTicks(
            triggerAtMillis = trigger,
            windowHours = 48,
            intervalMinutes = 15,
            nowMillis = now
        )
        // 48h = 192 quarts d'heure -> T-48h..T-15min = 192 paliers
        assertEquals(192, ticks.size)
        assertEquals(now, ticks.first())
        assertEquals(millis(2026, Calendar.DECEMBER, 12, 17, 45), ticks.last())
    }

    @Test
    fun regularPreReminderTicks_skipsTicksCloserThanFourMinutesBeforeAlarm() {
        val trigger = millis(2026, Calendar.DECEMBER, 10, 18, 0)
        val now = millis(2026, Calendar.DECEMBER, 10, 17, 50)

        // À 17:50 avec un intervalle de 5 min : les paliers 17:50 (dans la grâce de 30 s) et 17:55 passent,
        // tandis que 18:00 reste exclu par la marge de sécurité de 4 min avant l'alarme.
        val ticksAt1750 = GentleNotificationPlanner.computeRegularPreReminderTicks(
            triggerAtMillis = trigger,
            windowHours = 2,
            intervalMinutes = 5,
            nowMillis = now
        )
        assertEquals(
            listOf(
                millis(2026, Calendar.DECEMBER, 10, 17, 50),
                millis(2026, Calendar.DECEMBER, 10, 17, 55)
            ),
            ticksAt1750
        )

        // À 17:57, il reste 3 min avant l'alarme (< 4 min) -> aucun pré-rappel supplémentaire
        val ticksAt1757 = GentleNotificationPlanner.computeRegularPreReminderTicks(
            triggerAtMillis = trigger,
            windowHours = 2,
            intervalMinutes = 5,
            nowMillis = millis(2026, Calendar.DECEMBER, 10, 17, 57)
        )
        assertTrue(ticksAt1757.isEmpty())
    }

    @Test
    fun preReminderCountdownAndCopy_formatHumanReadableFrench() {
        assertEquals("dans 15 min", GentleNotificationPlanner.formatPreReminderCountdown(15 * 60_000L))
        assertEquals("dans 1 h", GentleNotificationPlanner.formatPreReminderCountdown(60 * 60_000L))
        assertEquals("dans 1 h 30", GentleNotificationPlanner.formatPreReminderCountdown(90 * 60_000L))
        assertEquals("dans 2 j", GentleNotificationPlanner.formatPreReminderCountdown(48 * 3_600_000L))

        val now = millis(2026, Calendar.DECEMBER, 10, 16, 30)
        val trigger = millis(2026, Calendar.DECEMBER, 10, 18, 0)
        val task = TaskEntity(
            id = 7L,
            title = "Dentiste",
            dueAtMillis = trigger
        )
        val (title, body) = GentleNotificationPlanner.buildPreReminderCopy(
            userName = "Claire",
            task = task,
            slotMinute = 18 * 60,
            nowMillis = now,
            triggerAtMillis = trigger
        )
        assertTrue(title.contains("18:00"))
        assertTrue(body.contains("Claire"))
        assertTrue(body.contains("Dentiste"))
        assertTrue(body.contains("dans 1 h 30"))
    }

    @Test
    fun selectNextPreReminderCandidate_chainsNextTickAndAvoidsOtherAlarmCollision() {
        val now = millis(2026, Calendar.DECEMBER, 10, 15, 59)
        val triggerMain = millis(2026, Calendar.DECEMBER, 10, 18, 0)
        val collidingAlarm = millis(2026, Calendar.DECEMBER, 10, 16, 0)

        val mainTask = TaskEntity(
            id = 1L,
            title = "Réunion",
            taskType = TaskType.ONE_TIME,
            dueAtMillis = triggerMain
        )
        val collidingTask = TaskEntity(
            id = 2L,
            title = "Appel court",
            taskType = TaskType.ONE_TIME,
            dueAtMillis = collidingAlarm
        )

        // Le palier de 16:00 de mainTask entre en collision avec collidingTask (16:00),
        // donc le planificateur saute 16:00 et choisit directement 17:00 !
        val candidate = GentleNotificationPlanner.selectNextPreReminderCandidate(
            activeTasks = listOf(mainTask, collidingTask),
            windowHours = 6,
            intervalMinutes = 60,
            lastPreReminderKey = "",
            nowMillis = now
        )
        assertNotNull(candidate)
        assertEquals(1L, candidate!!.task.id)
        assertEquals(millis(2026, Calendar.DECEMBER, 10, 17, 0), candidate.preTriggerMillis)

        // Si le palier 17:00 vient d'être envoyé, la clé empêche un doublon sur 17:00
        val alreadyFiredKey = GentleNotificationPlanner.preReminderKey(
            taskId = 1L,
            slotMinute = 18 * 60,
            tickMillis = millis(2026, Calendar.DECEMBER, 10, 17, 0)
        )
        val afterFired = GentleNotificationPlanner.selectNextPreReminderCandidate(
            activeTasks = listOf(mainTask, collidingTask),
            windowHours = 6,
            intervalMinutes = 60,
            lastPreReminderKey = alreadyFiredKey,
            nowMillis = millis(2026, Calendar.DECEMBER, 10, 17, 0)
        )
        assertNull(afterFired)
    }

    @Test
    fun selectNextPreReminderCandidate_picksEarliestAcrossMultipleTasksAndSlots() {
        val now = millis(2026, Calendar.DECEMBER, 10, 10, 0)
        val task = TaskEntity(
            id = 5L,
            title = "Traitement",
            taskType = TaskType.ONE_TIME,
            dueAtMillis = millis(2026, Calendar.DECEMBER, 10, 14, 0),
            alarmSlotsData = TaskAlarmSlot.encode(
                listOf(
                    TaskAlarmSlot(minuteOfDay = 12 * 60, isDoneForCycle = true),
                    TaskAlarmSlot(minuteOfDay = 14 * 60, isDoneForCycle = false)
                )
            )
        )

        val candidate = GentleNotificationPlanner.selectNextPreReminderCandidate(
            activeTasks = listOf(task),
            windowHours = 4,
            intervalMinutes = 60,
            lastPreReminderKey = "",
            nowMillis = now
        )
        assertNotNull(candidate)
        assertEquals(14 * 60, candidate!!.slot.normalizedMinute)
        assertEquals(millis(2026, Calendar.DECEMBER, 10, 10, 0), candidate.preTriggerMillis)
    }

    @Test
    fun appUpdateInstaller_detectsDirectApkUrlsSafely() {
        assertTrue(AppUpdateInstaller.isLikelyDirectApkUrl("https://github.com/phoenix/rappel/releases/download/v1.3/Rappel.apk"))
        assertTrue(AppUpdateInstaller.isLikelyDirectApkUrl("https://cdn.example.com/builds/rappel-release.APK?token=abc#frag"))
        assertFalse(AppUpdateInstaller.isLikelyDirectApkUrl("https://github.com/phoenix/rappel/releases/tag/v1.3"))
        assertFalse(AppUpdateInstaller.isLikelyDirectApkUrl("javascript:alert(1)//app.apk"))
        assertFalse(AppUpdateInstaller.isLikelyDirectApkUrl("file:///sdcard/Rappel.apk"))
        assertFalse(AppUpdateInstaller.isLikelyDirectApkUrl(""))
    }

    @Test
    fun resolveEndpointCandidates_prefersCdnManifestThenGithubApi() {
        assertEquals(
            listOf(
                "https://github.com/phoenix/rappel/releases/latest/download/update.json",
                "https://api.github.com/repos/phoenix/rappel/releases/latest"
            ),
            AppUpdateChecker.resolveEndpointCandidates("phoenix/rappel")
        )
        assertEquals(
            listOf(
                "https://github.com/phoenix/rappel/releases/latest/download/update.json",
                "https://api.github.com/repos/phoenix/rappel/releases/latest"
            ),
            AppUpdateChecker.resolveEndpointCandidates("https://github.com/phoenix/rappel/releases")
        )
        assertEquals(
            listOf("https://cdn.example.com/rappel/update.json"),
            AppUpdateChecker.resolveEndpointCandidates("https://cdn.example.com/rappel/update.json")
        )
        assertTrue(AppUpdateChecker.resolveEndpointCandidates("   ").isEmpty())
    }

    @Test
    fun sanitizeReleaseNotesForUser_removesTechnicalMetadataAndMarkdown() {
        val raw = """
            ### Nouveautés Rappel **v1.4**
            - Navigation **plus fluide**
            - Notifications régulières améliorées
            Téléchargez et installez le fichier APK ci-dessous pour profiter de la dernière version.
            versionCode: 14
            ---
            <!-- versionCode: 14 -->
        """.trimIndent()

        val cleaned = AppUpdateChecker.sanitizeReleaseNotesForUser(raw)
        assertFalse(cleaned.contains("versionCode", ignoreCase = true))
        assertFalse(cleaned.contains("###"))
        assertFalse(cleaned.contains("**"))
        assertFalse(cleaned.contains("Téléchargez et installez le fichier APK"))
        assertTrue(cleaned.contains("• Navigation plus fluide"))
        assertTrue(cleaned.contains("• Notifications régulières améliorées"))
    }

    @Test
    fun parseUpdateManifest_handlesDirectJsonAndGithubReleaseJsonCleanly() {
        val directJson = """
            {
              "versionCode": 12,
              "versionName": "1.2",
              "downloadUrl": "https://github.com/phoenix/rappel/releases/download/v1.2/Rappel-v1.2.apk",
              "releaseNotes": "- Interface plus fluide\nversionCode: 12"
            }
        """.trimIndent()

        val directStatus = AppUpdateChecker.parseUpdateManifest(
            jsonBody = directJson,
            currentVersionCode = 10,
            currentVersionName = "1.0"
        ) as AppUpdateStatus.UpdateAvailable
        assertEquals("1.2", directStatus.latestVersionName)
        assertEquals(12, directStatus.latestVersionCode)
        assertEquals("• Interface plus fluide", directStatus.releaseNotes)

        val githubApiJson = """
            {
              "tag_name": "v1.3",
              "draft": false,
              "html_url": "https://github.com/phoenix/rappel/releases/tag/v1.3",
              "body": "### Rappel v1.3\n- Mise à jour en un geste\n<!-- versionCode: 13 -->",
              "assets": [
                {
                  "name": "Rappel-v1.3.apk",
                  "browser_download_url": "https://github.com/phoenix/rappel/releases/download/v1.3/Rappel-v1.3.apk"
                }
              ]
            }
        """.trimIndent()

        val apiStatus = AppUpdateChecker.parseUpdateManifest(
            jsonBody = githubApiJson,
            currentVersionCode = 12,
            currentVersionName = "1.2"
        ) as AppUpdateStatus.UpdateAvailable
        assertEquals("v1.3", apiStatus.latestVersionName)
        assertEquals(13, apiStatus.latestVersionCode)
        assertEquals(
            "https://github.com/phoenix/rappel/releases/download/v1.3/Rappel-v1.3.apk",
            apiStatus.downloadUrl
        )
        assertFalse(apiStatus.releaseNotes.contains("versionCode"))

        val upToDate = AppUpdateChecker.parseUpdateManifest(
            jsonBody = githubApiJson,
            currentVersionCode = 13,
            currentVersionName = "1.3"
        )
        assertTrue(upToDate is AppUpdateStatus.UpToDate)
    }

    @Test
    fun checkForUpdate_returnsSourceNotConfiguredWhenBlank() = runBlocking {
        val blankStatus = AppUpdateChecker.checkForUpdate(
            rawSource = "",
            currentVersionCode = 2,
            currentVersionName = "1.1.0"
        )
        assertEquals(AppUpdateStatus.SourceNotConfigured, blankStatus)

        val whitespaceStatus = AppUpdateChecker.checkForUpdate(
            rawSource = "   ",
            currentVersionCode = 2,
            currentVersionName = "1.1.0"
        )
        assertEquals(AppUpdateStatus.SourceNotConfigured, whitespaceStatus)

        assertTrue(
            AppUpdateChecker.isRemoteNewer(
                remoteVersionCode = 3,
                remoteVersionName = "1.1.1",
                currentVersionCode = 2,
                currentVersionName = "1.1.0"
            )
        )
    }

    @Test
    fun gentleNotificationCooldowns_respectIndependentDigestAndPreReminderWindows() {
        val now = millis(2026, Calendar.DECEMBER, 10, 10, 0)

        // Aucun envoi précédent -> autorisé
        assertTrue(GentleNotificationPlanner.isDailyDigestCooldownElapsed(0L, now))
        assertTrue(GentleNotificationPlanner.isPreReminderCooldownElapsed(0L, now))

        // Digest : cooldown de 90 min
        assertFalse(GentleNotificationPlanner.isDailyDigestCooldownElapsed(now - 89 * 60_000L, now))
        assertTrue(GentleNotificationPlanner.isDailyDigestCooldownElapsed(now - 90 * 60_000L, now))

        // Pré-rappel : anti-rafale de 45 s (indépendant du cooldown digest de 90 min)
        assertFalse(GentleNotificationPlanner.isPreReminderCooldownElapsed(now - 30_000L, now))
        assertTrue(GentleNotificationPlanner.isPreReminderCooldownElapsed(now - 45_000L, now))
    }

    @Test
    fun normalizeDisplaySource_cleansGithubUrlsAndRejectsInvalidInputs() {
        assertEquals("phoenix/Rappel", AppUpdateChecker.normalizeDisplaySource("phoenix/Rappel"))
        assertEquals(
            "phoenix/Rappel",
            AppUpdateChecker.normalizeDisplaySource("https://github.com/phoenix/Rappel")
        )
        assertEquals(
            "phoenix/Rappel",
            AppUpdateChecker.normalizeDisplaySource("https://github.com/phoenix/Rappel/releases/latest")
        )
        assertEquals(
            "https://cdn.example.com/update.json",
            AppUpdateChecker.normalizeDisplaySource("https://cdn.example.com/update.json")
        )
        assertNull(AppUpdateChecker.normalizeDisplaySource(""))
        assertNull(AppUpdateChecker.normalizeDisplaySource("Rappel"))
        assertNull(AppUpdateChecker.normalizeDisplaySource("javascript:alert(1)"))
    }

    @Test
    fun selectNextPreReminderCandidate_respectsAntiBurstCooldownAcrossMultipleTasks() {
        val now = millis(2026, Calendar.DECEMBER, 10, 17, 0)
        val alarmAt = millis(2026, Calendar.DECEMBER, 10, 18, 0)

        val task1 = TaskEntity(id = 101L, title = "Tâche A", dueAtMillis = alarmAt)
        val task2 = TaskEntity(id = 102L, title = "Tâche B", dueAtMillis = alarmAt)
        val firedKey1 = GentleNotificationPlanner.preReminderKey(101L, 18 * 60, now)

        val candidate = GentleNotificationPlanner.selectNextPreReminderCandidate(
            activeTasks = listOf(task1, task2),
            windowHours = 2,
            intervalMinutes = 60,
            lastPreReminderKey = firedKey1,
            lastPreReminderSentAtMillis = now,
            nowMillis = now
        )
        assertNotNull(candidate)
        assertEquals(102L, candidate!!.task.id)
        // Décalé après la fenêtre anti-rafale de 45 s (soit +46 s), évitant la boucle toutes les 2 s
        assertEquals(now + 46_000L, candidate.scheduledFireAtMillis)

        // Si la fenêtre anti-rafale pousse le pré-rappel dans les 4 min avant l'alarme, aucun pré-rappel n'est planifié
        val tooCloseAlarm = millis(2026, Calendar.DECEMBER, 10, 17, 4) + 30_000L
        val taskNear = TaskEntity(id = 103L, title = "Imminente", dueAtMillis = tooCloseAlarm)
        val skipped = GentleNotificationPlanner.selectNextPreReminderCandidate(
            activeTasks = listOf(taskNear),
            windowHours = 2,
            intervalMinutes = 5,
            lastPreReminderKey = "",
            lastPreReminderSentAtMillis = now,
            nowMillis = now
        )
        assertNull(skipped)
    }

    @Test
    fun isRemoteNewer_rejectsLowerVersionCodeEvenIfVersionNameLooksHigher() {
        assertFalse(
            AppUpdateChecker.isRemoteNewer(
                remoteVersionCode = 1,
                remoteVersionName = "2.0.0",
                currentVersionCode = 2,
                currentVersionName = "1.1.0"
            )
        )
    }

    @Test
    fun notificationAndAlarmSoundCatalogs_areStrictlyDisjointWithDistinctDefaults() {
        val gentleIds = GentleNotificationSound.entries.map { it.id }.toSet()
        val alarmIds = NotificationSound.entries.map { it.id }.toSet()
        assertEquals(6, gentleIds.size)
        assertEquals(9, alarmIds.size)
        assertTrue(gentleIds.intersect(alarmIds).isEmpty())

        val gentleRawIds = GentleNotificationSound.entries.map { it.rawResId }.toSet()
        val alarmRawIds = NotificationSound.entries.map { it.rawResId }.toSet()
        assertTrue(gentleRawIds.intersect(alarmRawIds).isEmpty())

        val gentleChannels = GentleNotificationSound.entries.map { it.channelId }.toSet()
        val alarmChannels = NotificationSound.entries.map { it.channelId }.toSet()
        assertTrue(gentleChannels.intersect(alarmChannels).isEmpty())
        assertTrue(gentleChannels.all { it.startsWith("rappel_gentle_") })
        assertTrue(alarmChannels.all { it.startsWith("rappel_mp3_") })

        assertEquals(GentleNotificationSound.ECLAT_051, GentleNotificationSound.DEFAULT)
        assertEquals(NotificationSound.APPEL_MODERNE, NotificationSound.DEFAULT)
        assertFalse(GentleNotificationSound.DEFAULT.rawResId == NotificationSound.DEFAULT.rawResId)

        // Ancienne valeur CHIME_CLAIRE sur le canal alarme migre vers APPEL_MODERNE,
        // tandis que le catalogue de notifications courtes la conserve bien.
        assertEquals(NotificationSound.APPEL_MODERNE, NotificationSound.fromId("CHIME_CLAIRE"))
        assertEquals(GentleNotificationSound.CHIME_CLAIRE, GentleNotificationSound.fromId("CHIME_CLAIRE"))
    }

    @Test
    fun buildWhatsAppSupportMessage_includesRappelUserBadgeAndOptionalMessage() {
        assertEquals("📱 [Utilisateur Rappel · v1.1.0]", buildWhatsAppBadgeTag("1.1.0"))
        assertEquals(
            "📱 [Utilisateur Rappel · v1.1.0]\nBonjour, ",
            buildWhatsAppSupportMessage("1.1.0", "   ")
        )
        assertEquals(
            "📱 [Utilisateur Rappel · v1.1.0]\nSuper app !",
            buildWhatsAppSupportMessage("1.1.0", "  Super app ! ")
        )
    }
}
