package com.example.notifications

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Service média en premier plan jouant la sonnerie de rappel en boucle infinie
 * sur le flux alarme jusqu'à action de l'utilisateur (Arrêter, Reporter ou Fait).
 */
class ReminderRingtoneService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var vibrator: Vibrator? = null
    private var activeTaskId: Long? = null
    private var activeSlotIndex: Int = 0
    private var activeSlotMinute: Int = -1
    private var activeTaskTitle: String? = null
    private var activeTaskSubtitle: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopAlarmPlayback()
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_STOP_IF_MATCHES) {
            val targetTaskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
            val targetSlotMinute = intent.getIntExtra(EXTRA_SLOT_MINUTE, -1)
            val matchesTask = targetTaskId <= 0L || activeTaskId == null || activeTaskId == targetTaskId
            val matchesSlot = targetSlotMinute < 0 || activeSlotMinute < 0 || activeSlotMinute == targetSlotMinute
            if (matchesTask && matchesSlot) {
                stopAlarmPlayback()
                stopSelf()
            }
            return START_NOT_STICKY
        }

        val taskId = intent?.getLongExtra(EXTRA_TASK_ID, 1L) ?: 1L
        val slotIndex = intent?.getIntExtra(EXTRA_SLOT_INDEX, 0) ?: 0
        val slotMinute = intent?.getIntExtra(EXTRA_SLOT_MINUTE, -1) ?: -1
        val title = intent?.getStringExtra(EXTRA_TASK_TITLE) ?: "Rappel"
        val subtitle = intent?.getStringExtra(EXTRA_TASK_SUBTITLE) ?: "Rappel planifié"
        val isOngoing = intent?.getBooleanExtra(EXTRA_IS_ONGOING, true) ?: true
        val isRelance = intent?.getBooleanExtra(EXTRA_IS_RELANCE, false) ?: false
        val tagLabel = intent?.getStringExtra(EXTRA_TAG_LABEL)
        val deadlineAtMillis = intent?.getLongExtra(EXTRA_DEADLINE_MILLIS, -1L)?.takeIf { it > 0L }

        val prevTaskId = activeTaskId
        val prevSlotIndex = activeSlotIndex
        val prevSlotMinute = activeSlotMinute
        val prevTitle = activeTaskTitle
        val prevSubtitle = activeTaskSubtitle
        if (prevTaskId != null &&
            (prevTaskId != taskId || prevSlotMinute != slotMinute) &&
            prevTitle != null &&
            prevSubtitle != null &&
            NotificationHelper.hasNotificationPermission(this)
        ) {
            // Garde le rappel précédent visible mais balayable si une autre alarme prend le relais
            val replacedNotification = NotificationHelper.buildReminderNotification(
                context = this,
                taskId = prevTaskId,
                slotIndex = prevSlotIndex,
                slotMinute = prevSlotMinute,
                title = prevTitle,
                subtitle = prevSubtitle,
                isOngoing = false,
                silentChannelForService = true
            )
            try {
                androidx.core.app.NotificationManagerCompat.from(this)
                    .notify(NotificationHelper.notificationId(prevTaskId, prevSlotMinute), replacedNotification)
            } catch (_: SecurityException) {
                // Permission refusée entre-temps
            }
        }

        activeTaskId = taskId
        activeSlotIndex = slotIndex
        activeSlotMinute = slotMinute
        activeTaskTitle = title
        activeTaskSubtitle = subtitle
        currentTaskId = taskId
        currentSlotMinute = slotMinute
        isRinging = true

        val notification = NotificationHelper.buildReminderNotification(
            context = this,
            taskId = taskId,
            slotIndex = slotIndex,
            slotMinute = slotMinute,
            title = title,
            subtitle = subtitle,
            isOngoing = isOngoing,
            silentChannelForService = true,
            isRelance = isRelance,
            tagLabel = tagLabel,
            deadlineAtMillis = deadlineAtMillis
        )

        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        val foregroundStarted = runCatching {
            ServiceCompat.startForeground(
                this,
                NotificationHelper.notificationId(taskId, slotMinute),
                notification,
                serviceType
            )
            true
        }.getOrDefault(false)

        if (!foregroundStarted) {
            if (NotificationHelper.hasNotificationPermission(this)) {
                val fallbackNotification = NotificationHelper.buildReminderNotification(
                    context = this,
                    taskId = taskId,
                    slotIndex = slotIndex,
                    slotMinute = slotMinute,
                    title = title,
                    subtitle = subtitle,
                    isOngoing = false,
                    silentChannelForService = false,
                    isRelance = isRelance,
                    tagLabel = tagLabel,
                    deadlineAtMillis = deadlineAtMillis
                )
                try {
                    androidx.core.app.NotificationManagerCompat.from(this)
                        .notify(NotificationHelper.notificationId(taskId, slotMinute), fallbackNotification)
                } catch (_: SecurityException) {
                    // Permission refusée entre-temps
                }
            }
            stopAlarmPlayback()
            stopSelf()
            return START_NOT_STICKY
        }

        startLoopingAlarmSound()
        startGentleLoopingVibration()
        return START_NOT_STICKY
    }

    private fun startLoopingAlarmSound() {
        stopMediaPlayerOnly()
        abandonAlarmAudioFocus()
        requestAlarmAudioFocus()

        val sound = NotificationHelper.currentSelectedSound(this)
        val primaryUri = sound.resolveUri(this)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val started = runCatching {
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(this@ReminderRingtoneService, primaryUri)
                isLooping = true
                setOnErrorListener { mp, _, _ ->
                    runCatching { mp.release() }
                    if (mediaPlayer === mp) mediaPlayer = null
                    playFallbackAlarmSound(attrs)
                    true
                }
                setOnPreparedListener { mp ->
                    mp.isLooping = true
                    mp.start()
                }
                prepareAsync()
            }
            true
        }.getOrDefault(false)

        if (!started) {
            playFallbackAlarmSound(attrs)
        }
    }

    private fun playFallbackAlarmSound(attrs: AudioAttributes) {
        runCatching {
            val fallbackUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                ?: return
            mediaPlayer = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setDataSource(this@ReminderRingtoneService, fallbackUri)
                isLooping = true
                setOnErrorListener { mp, _, _ ->
                    runCatching { mp.release() }
                    if (mediaPlayer === mp) mediaPlayer = null
                    true
                }
                setOnPreparedListener { mp ->
                    mp.isLooping = true
                    mp.start()
                }
                prepareAsync()
            }
        }
    }

    private fun startGentleLoopingVibration() {
        runCatching { vibrator?.cancel() }
        runCatching {
            val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            vibrator = vib
            val pattern = longArrayOf(0L, 450L, 650L, 450L, 1200L)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(pattern, 0)
            }
        }
    }

    private fun requestAlarmAudioFocus() {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .build()
            audioFocusRequest = req
            am.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(null, AudioManager.STREAM_ALARM, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        }
    }

    private fun abandonAlarmAudioFocus() {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            audioFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(null)
        }
    }

    private fun stopMediaPlayerOnly() {
        mediaPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
            }
            runCatching { mp.release() }
        }
        mediaPlayer = null
    }

    private fun stopAlarmPlayback() {
        isRinging = false
        currentTaskId = null
        currentSlotMinute = -1
        activeTaskId = null
        activeSlotMinute = -1
        stopMediaPlayerOnly()
        runCatching { vibrator?.cancel() }
        vibrator = null
        abandonAlarmAudioFocus()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        stopAlarmPlayback()
        super.onDestroy()
    }

    companion object {
        @Volatile
        var isRinging: Boolean = false
            private set

        @Volatile
        private var currentTaskId: Long? = null

        @Volatile
        private var currentSlotMinute: Int = -1

        private const val ACTION_START = "com.example.rappel.RING_START"
        private const val ACTION_STOP = "com.example.rappel.RING_STOP"
        private const val ACTION_STOP_IF_MATCHES = "com.example.rappel.RING_STOP_IF_MATCHES"
        private const val EXTRA_TASK_ID = "ring_task_id"
        private const val EXTRA_SLOT_INDEX = "ring_slot_index"
        private const val EXTRA_SLOT_MINUTE = "ring_slot_minute"
        private const val EXTRA_TASK_TITLE = "ring_task_title"
        private const val EXTRA_TASK_SUBTITLE = "ring_task_subtitle"
        private const val EXTRA_IS_ONGOING = "ring_is_ongoing"
        private const val EXTRA_IS_RELANCE = "ring_is_relance"
        private const val EXTRA_TAG_LABEL = "ring_tag_label"
        private const val EXTRA_DEADLINE_MILLIS = "ring_deadline_millis"

        fun start(
            context: Context,
            taskId: Long,
            slotIndex: Int = 0,
            slotMinute: Int = -1,
            title: String,
            subtitle: String,
            isOngoing: Boolean,
            isRelance: Boolean = false,
            tagLabel: String? = null,
            deadlineAtMillis: Long? = null
        ): Boolean {
            return runCatching {
                val intent = Intent(context, ReminderRingtoneService::class.java).apply {
                    action = ACTION_START
                    putExtra(EXTRA_TASK_ID, taskId)
                    putExtra(EXTRA_SLOT_INDEX, slotIndex)
                    putExtra(EXTRA_SLOT_MINUTE, slotMinute)
                    putExtra(EXTRA_TASK_TITLE, title)
                    putExtra(EXTRA_TASK_SUBTITLE, subtitle)
                    putExtra(EXTRA_IS_ONGOING, isOngoing)
                    putExtra(EXTRA_IS_RELANCE, isRelance)
                    if (!tagLabel.isNullOrBlank()) {
                        putExtra(EXTRA_TAG_LABEL, tagLabel)
                    }
                    if (deadlineAtMillis != null && deadlineAtMillis > 0L) {
                        putExtra(EXTRA_DEADLINE_MILLIS, deadlineAtMillis)
                    }
                }
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrDefault(false)
        }

        fun stopIfMatches(context: Context, taskId: Long, slotMinute: Int = -1) {
            val activeId = currentTaskId
            val activeMinute = currentSlotMinute
            val matchesTask = taskId <= 0L || activeId == null || activeId == taskId
            val matchesSlot = slotMinute < 0 || activeMinute < 0 || activeMinute == slotMinute
            if ((isRinging || activeId == null) && matchesTask && matchesSlot) {
                stop(context)
            }
        }

        fun stop(context: Context) {
            isRinging = false
            currentTaskId = null
            currentSlotMinute = -1
            runCatching {
                context.stopService(Intent(context, ReminderRingtoneService::class.java))
            }
        }
    }
}
