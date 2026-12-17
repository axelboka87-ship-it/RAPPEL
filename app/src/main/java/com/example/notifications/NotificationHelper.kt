package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.RappelPreferences
import com.example.data.model.TaskAlarmSlot
import com.example.data.model.TaskEntity
import com.example.data.model.TaskType
import com.example.domain.FrenchDateFormatter
import com.example.domain.RecurrenceEngine
import java.util.Locale

object NotificationHelper {

    private const val ALARM_CHANNEL_ID = "rappel_alarm_service_v1"
    const val GENTLE_CHANNEL_ID = "rappel_gentle_digest_v1"

    private const val EXTRA_META_TASK_ID = "rappel_meta_task_id"
    private const val EXTRA_META_SLOT_MINUTE = "rappel_meta_slot_minute"

    @Volatile
    private var cachedLargeIcon: Bitmap? = null

    private fun getLargeIconBitmap(context: Context): Bitmap? {
        val current = cachedLargeIcon
        if (current != null && !current.isRecycled) {
            return current
        }
        return runCatching {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = 2
            }
            BitmapFactory.decodeResource(context.resources, R.drawable.ic_launcher_user_art, opts)
        }.getOrNull()?.also { decoded ->
            cachedLargeIcon = decoded
        }
    }

    fun ensureChannelExists(
        context: Context,
        sound: NotificationSound = currentSelectedSound(context),
        gentleSound: GentleNotificationSound = currentSelectedGentleSound(context)
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            if (manager.getNotificationChannel(sound.channelId) == null) {
                val audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()

                val channelName = "${context.getString(R.string.notif_channel_name)} · ${sound.label}"
                val channel = NotificationChannel(
                    sound.channelId,
                    channelName,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.notif_channel_desc)
                    enableVibration(true)
                    setShowBadge(true)
                    setSound(sound.resolveUri(context), audioAttributes)
                }
                manager.createNotificationChannel(channel)
            }

            // Canal silencieux pour la notification de service premier plan (le son en boucle est joué par MediaPlayer en mode alarme)
            if (manager.getNotificationChannel(ALARM_CHANNEL_ID) == null) {
                val serviceChannel = NotificationChannel(
                    ALARM_CHANNEL_ID,
                    "Sonnerie d'alerte Rappel",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerte sonore continue jusqu'à arrêt, report ou validation"
                    enableVibration(true)
                    setShowBadge(true)
                    setSound(null, null)
                }
                manager.createNotificationChannel(serviceChannel)
            }

            // Canal distinct pour les pré-rappels et résumés avec le son court choisi par défaut
            if (manager.getNotificationChannel(gentleSound.channelId) == null) {
                val gentleAudioAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val gentleChannel = NotificationChannel(
                    gentleSound.channelId,
                    "Notifications Rappel · ${gentleSound.label}",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Résumés du matin et pré-rappels avec son court distinct des alarmes"
                    enableVibration(false)
                    setShowBadge(false)
                    setSound(gentleSound.resolveUri(context), gentleAudioAttrs)
                }
                manager.createNotificationChannel(gentleChannel)
            }

            // Canal discret pour les notifications de mise à jour applicative
            if (manager.getNotificationChannel(GENTLE_CHANNEL_ID) == null) {
                val updateChannel = NotificationChannel(
                    GENTLE_CHANNEL_ID,
                    "Mises à jour Rappel",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Informations de nouvelle version disponible"
                    enableVibration(false)
                    setShowBadge(false)
                }
                manager.createNotificationChannel(updateChannel)
            }
        }
    }

    fun currentSelectedSound(context: Context): NotificationSound {
        val prefs = RappelPreferences(context)
        return NotificationSound.fromId(prefs.selectedNotificationSoundId)
    }

    fun currentSelectedGentleSound(context: Context): GentleNotificationSound {
        val prefs = RappelPreferences(context)
        return GentleNotificationSound.fromId(prefs.selectedGentleNotificationSoundId)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.canUseFullScreenIntent()
        } else {
            true
        }
    }

    fun buildReminderNotification(
        context: Context,
        taskId: Long,
        slotIndex: Int = 0,
        slotMinute: Int = -1,
        title: String,
        subtitle: String,
        isOngoing: Boolean,
        silentChannelForService: Boolean,
        isRelance: Boolean = false,
        tagLabel: String? = null,
        deadlineAtMillis: Long? = null
    ): Notification {
        val sound = currentSelectedSound(context)
        ensureChannelExists(context, sound)

        val channelId = if (silentChannelForService) ALARM_CHANNEL_ID else sound.channelId
        val safeSlotIndex = slotIndex.coerceIn(0, MAX_SLOTS - 1)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
            putExtra(ReminderReceiver.EXTRA_SLOT_MINUTE, slotMinute)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            slotRequestCode(taskId, safeSlotIndex, OFFSET_CONTENT),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val deletePendingIntent = buildActionPendingIntent(
            context = context,
            taskId = taskId,
            slotIndex = safeSlotIndex,
            slotMinute = slotMinute,
            action = ReminderReceiver.ACTION_STOP_ALARM,
            offset = OFFSET_DELETE_STOP
        )

        val stopAction = NotificationCompat.Action.Builder(
            0,
            context.getString(R.string.notif_action_stop),
            buildActionPendingIntent(
                context, taskId, safeSlotIndex, slotMinute,
                ReminderReceiver.ACTION_STOP_ALARM, OFFSET_ACTION_STOP
            )
        ).build()

        val doneAction = NotificationCompat.Action.Builder(
            0,
            context.getString(R.string.notif_action_done),
            buildActionPendingIntent(
                context, taskId, safeSlotIndex, slotMinute,
                ReminderReceiver.ACTION_MARK_DONE, OFFSET_ACTION_DONE
            )
        ).build()

        val snooze15Action = NotificationCompat.Action.Builder(
            0,
            context.getString(R.string.notif_action_snooze_15m),
            buildActionPendingIntent(
                context, taskId, safeSlotIndex, slotMinute,
                ReminderReceiver.ACTION_SNOOZE_15M, OFFSET_ACTION_SNOOZE_15M
            )
        ).build()

        val snooze1hAction = NotificationCompat.Action.Builder(
            0,
            context.getString(R.string.notif_action_snooze_1h),
            buildActionPendingIntent(
                context, taskId, safeSlotIndex, slotMinute,
                ReminderReceiver.ACTION_SNOOZE_1H, OFFSET_ACTION_SNOOZE_1H
            )
        ).build()

        val fullScreenIntent = AlarmActivity.createIntent(
            context = context,
            taskId = taskId,
            slotIndex = safeSlotIndex,
            slotMinute = slotMinute,
            title = title,
            subtitle = subtitle,
            isRelance = isRelance,
            tagLabel = tagLabel,
            deadlineAtMillis = deadlineAtMillis
        )
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            slotRequestCode(taskId, safeSlotIndex, OFFSET_FULL_SCREEN),
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val largeIconBitmap = getLargeIconBitmap(context)

        val metaExtras = Bundle().apply {
            putLong(EXTRA_META_TASK_ID, taskId)
            putInt(EXTRA_META_SLOT_MINUTE, slotMinute)
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notif_leaf_bell)
            .addExtras(metaExtras)
            .apply {
                if (largeIconBitmap != null) {
                    setLargeIcon(largeIconBitmap)
                }
                if (!silentChannelForService) {
                    setSound(sound.resolveUri(context))
                } else {
                    setSilent(true)
                }
            }
            .setContentTitle(title)
            .setContentText(subtitle)
            .setStyle(NotificationCompat.BigTextStyle().bigText(subtitle))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(false)
            .setOngoing(isOngoing)
            .setContentIntent(contentPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setDeleteIntent(deletePendingIntent)
            .addAction(stopAction)
            .addAction(doneAction)
            .addAction(snooze15Action)
            .addAction(snooze1hAction)

        return builder.build().apply {
            if (!silentChannelForService) {
                flags = flags or Notification.FLAG_INSISTENT
            }
        }
    }

    data class PersonalizedMessage(
        val title: String,
        val body: String
    )

    fun buildPersonalizedMessage(
        context: Context,
        task: TaskEntity,
        slotMinute: Int,
        slotNagCount: Int,
        isRelance: Boolean,
        nowMillis: Long = System.currentTimeMillis()
    ): PersonalizedMessage {
        val userName = RappelPreferences(context).userName.trim()
        val hasName = userName.isNotEmpty()
        val firstName = userName.substringBefore(' ').ifEmpty { userName }
        val resolvedSlotMinute = if (slotMinute >= 0) {
            slotMinute
        } else {
            task.resolvedSlots().firstOrNull()?.normalizedMinute ?: 9 * 60
        }
        val timeLabel = TaskAlarmSlot.formatMinuteOfDay(resolvedSlotMinute)
        val hasMultipleTimes = task.hasMultipleSlots()

        val deadlineDays = task.deadlineAtMillis?.let {
            RecurrenceEngine.daysUntilDeadlineDay(it, nowMillis)
        }

        val title = when {
            deadlineDays != null && deadlineDays < 0L -> "Date limite dépassée · $timeLabel : ${task.title}"
            deadlineDays == 0L -> "Dernier jour · $timeLabel : ${task.title}"
            isRelance && slotNagCount > 0 -> "Relance ($timeLabel) : ${task.title}"
            else -> "Rappel ($timeLabel) : ${task.title}"
        }

        val body = when {
            deadlineDays != null && deadlineDays < 0L -> {
                if (hasName) {
                    "$firstName, créneau de $timeLabel (date limite passée). Touchez une action ci-dessous."
                } else {
                    "Créneau de $timeLabel · Date limite passée. Marquez Fait, reportez ou arrêtez."
                }
            }
            deadlineDays == 0L -> {
                if (hasName) {
                    "$firstName, il est $timeLabel — dernier jour aujourd'hui ! Touchez une action pour répondre."
                } else {
                    "Il est $timeLabel · Dernier jour aujourd'hui — touchez une action ci-dessous."
                }
            }
            deadlineDays == 1L -> {
                if (hasName) {
                    "$firstName, il est $timeLabel (dernier délai demain). Touchez une action pour répondre."
                } else {
                    "Il est $timeLabel · Dernier délai demain — touchez une action ci-dessous."
                }
            }
            isRelance && slotNagCount > 0 -> {
                if (hasName) {
                    "$firstName, relance du créneau de $timeLabel — marquez Fait, reportez ou arrêtez."
                } else {
                    "Relance pour $timeLabel — marquez Fait, reportez ou arrêtez la sonnerie."
                }
            }
            else -> {
                val baseBody = when (task.tagLabel?.trim()?.lowercase(Locale.FRENCH)) {
                    "études", "etudes" -> if (hasName) {
                        "$firstName, il est $timeLabel — place aux révisions ! Touchez une action pour répondre."
                    } else {
                        "Il est $timeLabel · C'est le moment prévu pour vos révisions."
                    }
                    "travail" -> if (hasName) {
                        "$firstName, il est $timeLabel — cap sur cette tâche pro. Touchez une action pour répondre."
                    } else {
                        "Il est $timeLabel · C'est le moment prévu. Touchez une action ci-dessous."
                    }
                    "santé", "sante" -> if (hasName) {
                        "$firstName, il est $timeLabel — un instant santé vous attend. Touchez une action."
                    } else {
                        "Il est $timeLabel · Un moment santé prévu. Touchez une action ci-dessous."
                    }
                    else -> if (hasName) {
                        "$firstName, il est $timeLabel — c'est le moment prévu. Touchez une action ci-dessous."
                    } else {
                        "Il est $timeLabel — c'est le moment prévu. Touchez une action ci-dessous."
                    }
                }
                when {
                    deadlineDays != null && deadlineDays >= 2L && task.deadlineAtMillis != null ->
                        "$baseBody (Dernier jour ${FrenchDateFormatter.formatShortDate(task.deadlineAtMillis)})"
                    hasMultipleTimes ->
                        "$baseBody Les autres heures du jour restent actives."
                    else -> baseBody
                }
            }
        }

        return PersonalizedMessage(title = title, body = body)
    }

    fun formatSubtitle(task: TaskEntity, isRelance: Boolean): String {
        return when {
            isRelance && task.nagCount > 0 ->
                "Relance n°${task.nagCount} · Prévu à ${FrenchDateFormatter.formatTime(task.dueAtMillis)}"
            task.taskType == TaskType.RECURRING -> {
                val rec = FrenchDateFormatter.formatRecurrenceLabel(task)
                if (rec != null) "Répétition · $rec" else "Rappel planifié"
            }
            else ->
                "Échéance · ${FrenchDateFormatter.formatTime(task.effectiveDueAtMillis)}"
        }
    }

    fun showTaskReminderNotification(
        context: Context,
        task: TaskEntity,
        slotIndex: Int,
        slotMinute: Int,
        slotNagCount: Int,
        isRelance: Boolean
    ) {
        if (!hasNotificationPermission(context)) return
        val personalized = buildPersonalizedMessage(
            context = context,
            task = task,
            slotMinute = slotMinute,
            slotNagCount = slotNagCount,
            isRelance = isRelance
        )
        val notification = buildReminderNotification(
            context = context,
            taskId = task.id,
            slotIndex = slotIndex,
            slotMinute = slotMinute,
            title = personalized.title,
            subtitle = personalized.body,
            isOngoing = task.taskType == TaskType.ONE_TIME && task.autoRelanceEnabled,
            silentChannelForService = false,
            isRelance = isRelance,
            tagLabel = task.tagLabel,
            deadlineAtMillis = task.deadlineAtMillis
        )
        try {
            NotificationManagerCompat.from(context)
                .notify(notificationId(task.id, slotMinute), notification)
        } catch (_: SecurityException) {
            // Permission refusée entre-temps
        }
    }

    fun showGentleOperatorNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        taskId: Long? = null,
        slotIndex: Int = 0,
        slotMinute: Int = -1
    ) {
        if (!hasNotificationPermission(context)) return
        val gentleSound = currentSelectedGentleSound(context)
        ensureChannelExists(context, gentleSound = gentleSound)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (taskId != null && taskId > 0L) {
                putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
                putExtra(ReminderReceiver.EXTRA_SLOT_MINUTE, slotMinute)
            }
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            if (taskId != null && taskId > 0L) {
                slotRequestCode(taskId, slotIndex.coerceIn(0, MAX_SLOTS - 1), OFFSET_CONTENT)
            } else {
                GENTLE_DIGEST_REQUEST_CODE
            },
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val largeIconBitmap = getLargeIconBitmap(context)

        val builder = NotificationCompat.Builder(context, gentleSound.channelId)
            .setSmallIcon(R.drawable.ic_notif_leaf_bell)
            .setSound(gentleSound.resolveUri(context))
            .apply {
                if (largeIconBitmap != null) {
                    setLargeIcon(largeIconBitmap)
                }
                if (taskId != null && taskId > 0L) {
                    addExtras(
                        Bundle().apply {
                            putLong(EXTRA_META_TASK_ID, taskId)
                            putInt(EXTRA_META_SLOT_MINUTE, slotMinute)
                        }
                    )
                }
            }
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setContentIntent(contentPendingIntent)

        if (taskId != null && taskId > 0L && slotMinute >= 0) {
            val safeSlotIndex = slotIndex.coerceIn(0, MAX_SLOTS - 1)
            builder.addAction(
                NotificationCompat.Action.Builder(
                    0,
                    context.getString(R.string.notif_action_done),
                    buildActionPendingIntent(
                        context = context,
                        taskId = taskId,
                        slotIndex = safeSlotIndex,
                        slotMinute = slotMinute,
                        action = ReminderReceiver.ACTION_MARK_DONE,
                        offset = OFFSET_ACTION_DONE
                    )
                ).build()
            )
        }

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Permission refusée entre-temps
        }
    }

    fun dismissNotification(context: Context, taskId: Long, slotMinute: Int = -1) {
        val compat = NotificationManagerCompat.from(context)
        if (slotMinute >= 0) {
            compat.cancel(notificationId(taskId, slotMinute))
            compat.cancel(preReminderNotificationId(taskId, slotMinute))
            return
        }
        compat.cancel(notificationId(taskId, -1))
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        runCatching {
            manager.activeNotifications.forEach { sbn ->
                val metaTaskId = sbn.notification.extras?.getLong(EXTRA_META_TASK_ID, -1L) ?: -1L
                if (metaTaskId == taskId) {
                    compat.cancel(sbn.id)
                }
            }
        }
    }

    fun dismissGentleNotifications(context: Context) {
        val compat = NotificationManagerCompat.from(context)
        compat.cancel(GENTLE_DIGEST_NOTIFICATION_ID)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        runCatching {
            manager.activeNotifications.forEach { sbn ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val chId = sbn.notification.channelId.orEmpty()
                    if ((chId == GENTLE_CHANNEL_ID || chId.startsWith("rappel_gentle_")) &&
                        sbn.id != UPDATE_AVAILABLE_NOTIFICATION_ID
                    ) {
                        compat.cancel(sbn.id)
                    }
                } else if (sbn.id != UPDATE_AVAILABLE_NOTIFICATION_ID &&
                    sbn.id >= PRE_REMINDER_NOTIF_BASE
                ) {
                    compat.cancel(sbn.id)
                }
            }
        }
    }

    fun showAppUpdateNotification(
        context: Context,
        versionName: String,
        downloadUrl: String
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannelExists(context)

        val openUpdateIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_UPDATE_SCREEN, true)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            UPDATE_AVAILABLE_REQUEST_CODE,
            openUpdateIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = "Nouvelle version de Rappel ($versionName)"
        val body = "Une mise à jour est prête. Touchez « Mettre à jour » pour l'installer sans effort et conserver vos tâches."

        val builder = NotificationCompat.Builder(context, GENTLE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_leaf_bell)
            .apply {
                val icon = getLargeIconBitmap(context)
                if (icon != null) setLargeIcon(icon)
            }
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPendingIntent)

        val trimmedUrl = downloadUrl.trim()
        if (trimmedUrl.startsWith("https://", ignoreCase = true) ||
            trimmedUrl.startsWith("http://", ignoreCase = true)
        ) {
            val downloadNowIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_OPEN_UPDATE_SCREEN, true)
                putExtra(EXTRA_START_UPDATE_NOW, true)
            }
            val downloadPendingIntent = PendingIntent.getActivity(
                context,
                UPDATE_DOWNLOAD_REQUEST_CODE,
                downloadNowIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                NotificationCompat.Action.Builder(
                    0,
                    "Mettre à jour",
                    downloadPendingIntent
                ).build()
            )
        }

        try {
            NotificationManagerCompat.from(context)
                .notify(UPDATE_AVAILABLE_NOTIFICATION_ID, builder.build())
        } catch (_: SecurityException) {
            // Permission refusée entre-temps
        }
    }

    fun dismissAppUpdateNotification(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(UPDATE_AVAILABLE_NOTIFICATION_ID)
        }
    }

    private fun buildActionPendingIntent(
        context: Context,
        taskId: Long,
        slotIndex: Int,
        slotMinute: Int,
        action: String,
        offset: Int
    ): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            this.action = action
            putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
            putExtra(ReminderReceiver.EXTRA_SLOT_INDEX, slotIndex)
            putExtra(ReminderReceiver.EXTRA_SLOT_MINUTE, slotMinute)
        }
        val requestCode = slotRequestCode(taskId, slotIndex, offset)
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    const val MAX_SLOTS = TaskAlarmSlot.MAX_SLOTS_PER_TASK
    const val GENTLE_DIGEST_NOTIFICATION_ID = 701
    const val GENTLE_DIGEST_REQUEST_CODE = 701
    const val UPDATE_AVAILABLE_NOTIFICATION_ID = 702
    const val UPDATE_AVAILABLE_REQUEST_CODE = 702
    const val UPDATE_DOWNLOAD_REQUEST_CODE = 703
    const val EXTRA_START_UPDATE_NOW = "extra_start_update_now"
    const val EXTRA_OPEN_UPDATE_SCREEN = "extra_open_update_screen"
    private const val PRE_REMINDER_NOTIF_BASE = 1_500_000_000

    private const val BASE_OFFSET = 1000
    private const val TASK_STRIDE = 100
    private const val SLOT_STRIDE = 10

    internal const val OFFSET_PRIMARY_ALARM = 0
    internal const val OFFSET_RELANCE_ALARM = 1
    internal const val OFFSET_CONTENT = 2
    internal const val OFFSET_DELETE_STOP = 3
    internal const val OFFSET_ACTION_STOP = 4
    internal const val OFFSET_ACTION_DONE = 5
    internal const val OFFSET_ACTION_SNOOZE_15M = 6
    internal const val OFFSET_ACTION_SNOOZE_1H = 7
    internal const val OFFSET_FULL_SCREEN = 8
    internal const val OFFSET_PRE_REMINDER = 9

    internal fun slotRequestCode(taskId: Long, slotIndex: Int, offset: Int): Int {
        val safeTask = (taskId and 0x00FFFFFFL).toInt()
        val safeSlot = slotIndex.coerceIn(0, MAX_SLOTS - 1)
        val safeOffset = offset.coerceIn(0, SLOT_STRIDE - 1)
        return BASE_OFFSET + (safeTask * TASK_STRIDE) + (safeSlot * SLOT_STRIDE) + safeOffset
    }

    internal fun contentRequestCode(taskId: Long, slotIndex: Int = 0): Int =
        slotRequestCode(taskId, slotIndex, OFFSET_CONTENT)

    internal fun actionRequestCode(taskId: Long, offset: Int, slotIndex: Int = 0): Int =
        slotRequestCode(taskId, slotIndex, offset)

    fun notificationId(taskId: Long, slotMinute: Int = -1): Int {
        val base = 1000 + ((taskId and 0x000FFFFFL).toInt() * 1441)
        return if (slotMinute < 0) base else base + slotMinute.coerceIn(0, 1439) + 1
    }

    fun preReminderNotificationId(taskId: Long, slotMinute: Int): Int {
        return PRE_REMINDER_NOTIF_BASE + ((taskId and 0x0003FFFFL).toInt() * 1441) + slotMinute.coerceIn(0, 1439)
    }
}
