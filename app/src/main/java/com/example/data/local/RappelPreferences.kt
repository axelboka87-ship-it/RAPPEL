package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import com.example.update.AppUpdateChecker
import com.example.update.AppUpdateStatus

class RappelPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var autoRelanceIntervalMinutes: Int
        get() = prefs.getInt(KEY_RELANCE_INTERVAL_MINUTES, DEFAULT_RELANCE_INTERVAL_MINUTES)
            .coerceIn(MIN_RELANCE_MINUTES, MAX_RELANCE_MINUTES)
        set(value) {
            prefs.edit().putInt(
                KEY_RELANCE_INTERVAL_MINUTES,
                value.coerceIn(MIN_RELANCE_MINUTES, MAX_RELANCE_MINUTES)
            ).apply()
        }

    var maxRelanceCount: Int
        get() = prefs.getInt(KEY_MAX_RELANCE_COUNT, DEFAULT_MAX_RELANCE_COUNT)
            .coerceIn(MIN_RELANCE_COUNT, MAX_RELANCE_COUNT)
        set(value) {
            prefs.edit().putInt(
                KEY_MAX_RELANCE_COUNT,
                value.coerceIn(MIN_RELANCE_COUNT, MAX_RELANCE_COUNT)
            ).apply()
        }

    var defaultAutoRelanceEnabled: Boolean
        get() = prefs.getBoolean(KEY_DEFAULT_AUTO_RELANCE, true)
        set(value) {
            prefs.edit().putBoolean(KEY_DEFAULT_AUTO_RELANCE, value).apply()
        }

    var morningReminderHour: Int
        get() = prefs.getInt(KEY_MORNING_HOUR, DEFAULT_MORNING_HOUR).coerceIn(0, 23)
        set(value) {
            prefs.edit().putInt(KEY_MORNING_HOUR, value.coerceIn(0, 23)).apply()
        }

    var selectedBackgroundId: String
        get() = prefs.getString(KEY_BACKGROUND_ID, DEFAULT_BACKGROUND_ID) ?: DEFAULT_BACKGROUND_ID
        set(value) {
            prefs.edit().putString(KEY_BACKGROUND_ID, value).apply()
        }

    var blurLevelId: String
        get() = prefs.getString(KEY_BLUR_LEVEL, DEFAULT_BLUR_LEVEL) ?: DEFAULT_BLUR_LEVEL
        set(value) {
            prefs.edit().putString(KEY_BLUR_LEVEL, value).apply()
        }

    var selectedNotificationSoundId: String
        get() = prefs.getString(KEY_NOTIFICATION_SOUND, DEFAULT_NOTIFICATION_SOUND)
            ?: DEFAULT_NOTIFICATION_SOUND
        set(value) {
            prefs.edit().putString(KEY_NOTIFICATION_SOUND, value).apply()
        }

    var selectedGentleNotificationSoundId: String
        get() = prefs.getString(KEY_GENTLE_NOTIFICATION_SOUND, DEFAULT_GENTLE_NOTIFICATION_SOUND)
            ?: DEFAULT_GENTLE_NOTIFICATION_SOUND
        set(value) {
            prefs.edit().putString(KEY_GENTLE_NOTIFICATION_SOUND, value).apply()
        }

    var hasCompletedTutorial: Boolean
        get() = prefs.getBoolean(KEY_TUTORIAL_COMPLETED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_TUTORIAL_COMPLETED, value).apply()
        }

    var userName: String
        get() = prefs.getString(KEY_USER_NAME, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_USER_NAME, value.trim().take(24)).apply()
        }

    var updateSourceUrl: String
        get() = prefs.getString(KEY_UPDATE_SOURCE_URL, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_UPDATE_SOURCE_URL, value.trim().take(300)).apply()
        }

    fun effectiveUpdateSourceUrl(defaultSource: String): String {
        val builtIn = defaultSource.trim()
        return builtIn.ifEmpty { updateSourceUrl }
    }

    var lastUpdateCheckAtMillis: Long
        get() = prefs.getLong(KEY_LAST_UPDATE_CHECK_AT, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_UPDATE_CHECK_AT, value).apply()
        }

    var dismissedUpdateVersion: String
        get() = prefs.getString(KEY_DISMISSED_UPDATE_VERSION, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_DISMISSED_UPDATE_VERSION, value.trim().take(64)).apply()
        }

    var lastNotifiedUpdateVersion: String
        get() = prefs.getString(KEY_LAST_NOTIFIED_UPDATE_VERSION, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_LAST_NOTIFIED_UPDATE_VERSION, value.trim().take(64)).apply()
        }

    var lastSeenAppVersionCode: Int
        get() = prefs.getInt(KEY_LAST_SEEN_VERSION_CODE, 0)
        set(value) {
            prefs.edit().putInt(KEY_LAST_SEEN_VERSION_CODE, value.coerceAtLeast(0)).apply()
        }

    fun savePendingUpdate(update: AppUpdateStatus.UpdateAvailable) {
        prefs.edit()
            .putString(KEY_CACHED_UPDATE_VERSION_NAME, update.latestVersionName.trim().take(64))
            .putInt(KEY_CACHED_UPDATE_VERSION_CODE, update.latestVersionCode ?: -1)
            .putString(KEY_CACHED_UPDATE_DOWNLOAD_URL, update.downloadUrl.trim().take(500))
            .putString(KEY_CACHED_UPDATE_NOTES, update.releaseNotes.trim().take(1500))
            .apply()
    }

    fun clearPendingUpdate() {
        prefs.edit()
            .remove(KEY_CACHED_UPDATE_VERSION_NAME)
            .remove(KEY_CACHED_UPDATE_VERSION_CODE)
            .remove(KEY_CACHED_UPDATE_DOWNLOAD_URL)
            .remove(KEY_CACHED_UPDATE_NOTES)
            .apply()
    }

    fun getPendingUpdateIfNewer(
        currentVersionCode: Int,
        currentVersionName: String
    ): AppUpdateStatus.UpdateAvailable? {
        val versionName = prefs.getString(KEY_CACHED_UPDATE_VERSION_NAME, "").orEmpty().trim()
        val downloadUrl = prefs.getString(KEY_CACHED_UPDATE_DOWNLOAD_URL, "").orEmpty().trim()
        if (versionName.isEmpty() || downloadUrl.isEmpty()) return null

        val rawCode = prefs.getInt(KEY_CACHED_UPDATE_VERSION_CODE, -1)
        val versionCode = rawCode.takeIf { it > 0 }
        val notes = prefs.getString(KEY_CACHED_UPDATE_NOTES, "").orEmpty()

        val stillNewer = AppUpdateChecker.isRemoteNewer(
            remoteVersionCode = versionCode,
            remoteVersionName = versionName,
            currentVersionCode = currentVersionCode,
            currentVersionName = currentVersionName
        )
        if (!stillNewer) {
            clearPendingUpdate()
            return null
        }
        return AppUpdateStatus.UpdateAvailable(
            latestVersionName = versionName,
            latestVersionCode = versionCode,
            downloadUrl = downloadUrl,
            releaseNotes = notes
        )
    }

    var gentleNotificationsEnabled: Boolean
        get() = prefs.getBoolean(KEY_GENTLE_NOTIFICATIONS_ENABLED, true)
        set(value) {
            prefs.edit().putBoolean(KEY_GENTLE_NOTIFICATIONS_ENABLED, value).apply()
        }

    var upcomingReminderWindowHours: Int
        get() = prefs.getInt(KEY_UPCOMING_WINDOW_HOURS, DEFAULT_UPCOMING_WINDOW_HOURS)
            .coerceIn(MIN_UPCOMING_WINDOW_HOURS, MAX_UPCOMING_WINDOW_HOURS)
        set(value) {
            prefs.edit().putInt(
                KEY_UPCOMING_WINDOW_HOURS,
                value.coerceIn(MIN_UPCOMING_WINDOW_HOURS, MAX_UPCOMING_WINDOW_HOURS)
            ).apply()
        }

    var upcomingReminderIntervalMinutes: Int
        get() = prefs.getInt(KEY_UPCOMING_INTERVAL_MINUTES, DEFAULT_UPCOMING_INTERVAL_MINUTES)
            .coerceIn(MIN_UPCOMING_INTERVAL_MINUTES, MAX_UPCOMING_INTERVAL_MINUTES)
        set(value) {
            prefs.edit().putInt(
                KEY_UPCOMING_INTERVAL_MINUTES,
                value.coerceIn(MIN_UPCOMING_INTERVAL_MINUTES, MAX_UPCOMING_INTERVAL_MINUTES)
            ).apply()
        }

    var lastGentleDigestDayKey: String
        get() = prefs.getString(KEY_LAST_GENTLE_DIGEST_DAY, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_LAST_GENTLE_DIGEST_DAY, value).apply()
        }

    var lastGentleSentAtMillis: Long
        get() = prefs.getLong(KEY_LAST_GENTLE_SENT_AT, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_GENTLE_SENT_AT, value).apply()
        }

    var lastDailyDigestSentAtMillis: Long
        get() = prefs.getLong(KEY_LAST_DAILY_DIGEST_SENT_AT, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_DAILY_DIGEST_SENT_AT, value).apply()
        }

    var lastPreReminderSentAtMillis: Long
        get() = prefs.getLong(KEY_LAST_PRE_REMINDER_SENT_AT, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LAST_PRE_REMINDER_SENT_AT, value).apply()
        }

    var lastPreReminderKey: String
        get() = prefs.getString(KEY_LAST_PRE_REMINDER_KEY, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_LAST_PRE_REMINDER_KEY, value).apply()
        }

    companion object {
        private const val PREFS_NAME = "rappel_prefs"
        private const val KEY_RELANCE_INTERVAL_MINUTES = "relance_interval_minutes"
        private const val KEY_MAX_RELANCE_COUNT = "max_relance_count"
        private const val KEY_DEFAULT_AUTO_RELANCE = "default_auto_relance"
        private const val KEY_MORNING_HOUR = "morning_hour"
        private const val KEY_BACKGROUND_ID = "selected_background_id"
        private const val KEY_BLUR_LEVEL = "blur_level"
        private const val KEY_NOTIFICATION_SOUND = "notification_sound"
        private const val KEY_GENTLE_NOTIFICATION_SOUND = "gentle_notification_sound"
        private const val KEY_TUTORIAL_COMPLETED = "tutorial_completed"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_UPDATE_SOURCE_URL = "update_source_url"
        private const val KEY_LAST_UPDATE_CHECK_AT = "last_update_check_at"
        private const val KEY_DISMISSED_UPDATE_VERSION = "dismissed_update_version"
        private const val KEY_LAST_NOTIFIED_UPDATE_VERSION = "last_notified_update_version"
        private const val KEY_LAST_SEEN_VERSION_CODE = "last_seen_app_version_code"
        private const val KEY_CACHED_UPDATE_VERSION_NAME = "cached_update_version_name"
        private const val KEY_CACHED_UPDATE_VERSION_CODE = "cached_update_version_code"
        private const val KEY_CACHED_UPDATE_DOWNLOAD_URL = "cached_update_download_url"
        private const val KEY_CACHED_UPDATE_NOTES = "cached_update_notes"
        private const val KEY_GENTLE_NOTIFICATIONS_ENABLED = "gentle_notifications_enabled"
        private const val KEY_UPCOMING_WINDOW_HOURS = "upcoming_window_hours"
        private const val KEY_UPCOMING_INTERVAL_MINUTES = "upcoming_interval_minutes"
        private const val KEY_LAST_GENTLE_DIGEST_DAY = "last_gentle_digest_day"
        private const val KEY_LAST_GENTLE_SENT_AT = "last_gentle_sent_at"
        private const val KEY_LAST_DAILY_DIGEST_SENT_AT = "last_daily_digest_sent_at"
        private const val KEY_LAST_PRE_REMINDER_SENT_AT = "last_pre_reminder_sent_at"
        private const val KEY_LAST_PRE_REMINDER_KEY = "last_pre_reminder_key"

        const val MIN_RELANCE_MINUTES = 1
        const val MAX_RELANCE_MINUTES = 1440
        const val DEFAULT_RELANCE_INTERVAL_MINUTES = 30

        const val MIN_RELANCE_COUNT = 1
        const val MAX_RELANCE_COUNT = 99
        const val DEFAULT_MAX_RELANCE_COUNT = 12

        const val MIN_UPCOMING_WINDOW_HOURS = 2
        const val MAX_UPCOMING_WINDOW_HOURS = 48
        const val DEFAULT_UPCOMING_WINDOW_HOURS = 6

        const val MIN_UPCOMING_INTERVAL_MINUTES = 5
        const val MAX_UPCOMING_INTERVAL_MINUTES = 240
        const val DEFAULT_UPCOMING_INTERVAL_MINUTES = 30

        const val DEFAULT_MORNING_HOUR = 9
        const val DEFAULT_BACKGROUND_ID = "FOREST"
        const val DEFAULT_BLUR_LEVEL = "MEDIUM"
        const val DEFAULT_NOTIFICATION_SOUND = "APPEL_MODERNE"
        const val DEFAULT_GENTLE_NOTIFICATION_SOUND = "ECLAT_051"
    }
}
