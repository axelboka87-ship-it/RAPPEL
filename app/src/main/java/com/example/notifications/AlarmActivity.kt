package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.R
import com.example.data.TaskRepository
import com.example.data.local.RappelDatabase
import com.example.data.local.RappelPreferences
import com.example.data.model.TaskAlarmSlot
import com.example.domain.FrenchDateFormatter
import com.example.ui.components.AppBackground
import com.example.ui.theme.RappelTheme
import com.example.ui.theme.rappelColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AlarmActivity : ComponentActivity() {

    private data class AlarmPayload(
        val taskId: Long,
        val slotIndex: Int,
        val slotMinute: Int,
        val taskTitle: String,
        val subtitle: String,
        val isRelance: Boolean,
        val tagLabel: String?,
        val deadlineAtMillis: Long?
    )

    private var payloadState by mutableStateOf(
        AlarmPayload(
            taskId = -1L,
            slotIndex = 0,
            slotMinute = -1,
            taskTitle = "Rappel",
            subtitle = "",
            isRelance = false,
            tagLabel = null,
            deadlineAtMillis = null
        )
    )
    private var selectedBackgroundState by mutableStateOf(AppBackground.FOREST)
    private var isProcessingAction = false

    private val closeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val targetId = intent?.getLongExtra(EXTRA_TASK_ID, -1L) ?: -1L
            val targetSlotMinute = intent?.getIntExtra(EXTRA_SLOT_MINUTE, -1) ?: -1
            val matchesTask = targetId == -1L || targetId == payloadState.taskId
            val matchesSlot = targetSlotMinute < 0 || payloadState.slotMinute < 0 || targetSlotMinute == payloadState.slotMinute
            if (matchesTask && matchesSlot) {
                finishAlarmScreen()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockScreenFlags()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        selectedBackgroundState = AppBackground.fromId(RappelPreferences(this).selectedBackgroundId)
        payloadState = extractPayload(intent)

        ContextCompat.registerReceiver(
            this,
            closeReceiver,
            IntentFilter(ACTION_CLOSE_ALARM),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        setContent {
            RappelTheme(selectedBackground = selectedBackgroundState) {
                AlarmLockScreenContent(
                    payload = payloadState,
                    onStopAlarm = { handleStopAlarm() },
                    onSnoozeMinutes = { minutes -> handleSnoozeMinutes(minutes) },
                    onMarkDone = { handleMarkDone() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        isProcessingAction = false
        selectedBackgroundState = AppBackground.fromId(RappelPreferences(this).selectedBackgroundId)
        payloadState = extractPayload(intent)
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(closeReceiver) }
        super.onDestroy()
    }

    private fun configureLockScreenFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun extractPayload(source: Intent?): AlarmPayload {
        val taskId = source?.getLongExtra(EXTRA_TASK_ID, -1L) ?: -1L
        val slotIndex = source?.getIntExtra(EXTRA_SLOT_INDEX, 0) ?: 0
        val slotMinute = source?.getIntExtra(EXTRA_SLOT_MINUTE, -1) ?: -1
        val rawTitle = source?.getStringExtra(EXTRA_TASK_TITLE).orEmpty()
        val displayTitle = rawTitle
            .replace(Regex("^(?:Rappel|Relance|Dernier jour|Date limite dépassée)[^:]*:\\s*"), "")
            .ifBlank { "Rappel planifié" }
        val subtitle = source?.getStringExtra(EXTRA_TASK_SUBTITLE).orEmpty()
        val isRelance = source?.getBooleanExtra(EXTRA_IS_RELANCE, false) ?: false
        val tagLabel = source?.getStringExtra(EXTRA_TAG_LABEL)?.takeIf { it.isNotBlank() }
        val rawDeadline = source?.getLongExtra(EXTRA_DEADLINE_MILLIS, -1L) ?: -1L
        return AlarmPayload(
            taskId = taskId,
            slotIndex = slotIndex,
            slotMinute = slotMinute,
            taskTitle = displayTitle,
            subtitle = subtitle,
            isRelance = isRelance,
            tagLabel = tagLabel,
            deadlineAtMillis = rawDeadline.takeIf { it > 0L }
        )
    }

    private fun handleStopAlarm() {
        if (isProcessingAction) return
        isProcessingAction = true
        val appContext = applicationContext
        val taskId = payloadState.taskId
        val slotMinute = payloadState.slotMinute
        ReminderRingtoneService.stopIfMatches(appContext, taskId, slotMinute)
        InAppAlarmPopupBus.dismissIfMatches(taskId, slotMinute)
        if (taskId > 0L) {
            NotificationHelper.dismissNotification(appContext, taskId, slotMinute)
        }
        Toast.makeText(appContext, "Sonnerie arrêtée.", Toast.LENGTH_SHORT).show()
        finishAlarmScreen()
    }

    private fun handleSnoozeMinutes(minutes: Int) {
        if (isProcessingAction) return
        isProcessingAction = true
        val appContext = applicationContext
        val taskId = payloadState.taskId
        val slotMinute = payloadState.slotMinute
        ReminderRingtoneService.stopIfMatches(appContext, taskId, slotMinute)
        InAppAlarmPopupBus.dismissIfMatches(taskId, slotMinute)
        if (taskId <= 0L) {
            finishAlarmScreen()
            return
        }

        val until = System.currentTimeMillis() + minutes * 60_000L
        lifecycleScope.launch(Dispatchers.IO) {
            val db = RappelDatabase.getInstance(appContext)
            val prefs = RappelPreferences(appContext)
            val repo = TaskRepository(db.taskDao(), ReminderScheduler(appContext), prefs, appContext)
            val task = db.taskDao().getTaskByIdSync(taskId)
            if (task != null) {
                repo.snoozeTask(task, until, slotMinute.takeIf { it >= 0 })
            } else {
                NotificationHelper.dismissNotification(appContext, taskId, slotMinute)
            }
            withContext(Dispatchers.Main) {
                val msg = when (minutes) {
                    60 -> "Reporté d'1 heure. Prochain rappel à ${FrenchDateFormatter.formatTime(until)}."
                    else -> "Reporté de $minutes minutes. Prochain rappel à ${FrenchDateFormatter.formatTime(until)}."
                }
                Toast.makeText(appContext, msg, Toast.LENGTH_SHORT).show()
                finishAlarmScreen()
            }
        }
    }

    private fun handleMarkDone() {
        if (isProcessingAction) return
        isProcessingAction = true
        val appContext = applicationContext
        val taskId = payloadState.taskId
        val slotMinute = payloadState.slotMinute
        val fallbackTitle = payloadState.taskTitle
        ReminderRingtoneService.stopIfMatches(appContext, taskId, slotMinute)
        InAppAlarmPopupBus.dismissIfMatches(taskId, slotMinute)
        if (taskId <= 0L) {
            finishAlarmScreen()
            return
        }

        lifecycleScope.launch(Dispatchers.IO) {
            val db = RappelDatabase.getInstance(appContext)
            val prefs = RappelPreferences(appContext)
            val repo = TaskRepository(db.taskDao(), ReminderScheduler(appContext), prefs, appContext)
            val task = db.taskDao().getTaskByIdSync(taskId)
            val feedbackText = if (task != null) {
                repo.markDoneFromNotification(task, slotMinute)
                    ?: "Bien joué — « ${task.title} » marqué comme fait."
            } else {
                NotificationHelper.dismissNotification(appContext, taskId, slotMinute)
                "Bien joué — « $fallbackTitle » marqué comme fait."
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(appContext, feedbackText, Toast.LENGTH_SHORT).show()
                finishAlarmScreen()
            }
        }
    }

    private fun finishAlarmScreen() {
        if (!isFinishing) {
            finishAndRemoveTask()
        }
    }

    @Composable
    private fun AlarmLockScreenContent(
        payload: AlarmPayload,
        onStopAlarm: () -> Unit,
        onSnoozeMinutes: (Int) -> Unit,
        onMarkDone: () -> Unit
    ) {
        val colors = rappelColors
        val context = LocalContext.current
        var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

        val snoozeSteps = remember { listOf(5, 10, 15, 30, 60) }
        var snoozeIndex by remember { mutableIntStateOf(0) } // 5 min par défaut
        val currentSnoozeMinutes = snoozeSteps[snoozeIndex]

        DisposableEffect(context) {
            val tickReceiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context?, intent: Intent?) {
                    nowMillis = System.currentTimeMillis()
                }
            }
            ContextCompat.registerReceiver(
                context,
                tickReceiver,
                IntentFilter(Intent.ACTION_TIME_TICK),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            onDispose {
                runCatching { context.unregisterReceiver(tickReceiver) }
            }
        }

        LaunchedEffect(Unit) {
            while (true) {
                nowMillis = System.currentTimeMillis()
                delay(15_000L)
            }
        }

        val clockText = remember(nowMillis) {
            FrenchDateFormatter.formatSystemClockTime(context, nowMillis)
        }
        val dateText = remember(nowMillis) {
            FrenchDateFormatter.formatHeaderEyebrow(nowMillis)
        }

        val pulseTransition = rememberInfiniteTransition(label = "alarm_pulse")
        val pulseScale by pulseTransition.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_scale"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF030504))
        ) {
            // Lueur radiale colorée en haut harmonisée avec l'arrière-plan choisi
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                colors.alarmGlow.copy(alpha = 0.92f),
                                colors.alarmGlow.copy(alpha = 0.48f),
                                Color(0xFF030504)
                            ),
                            center = Offset(540f, 360f),
                            radius = 1250f
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // En-tête discret : icône Rappel + signature BY PHOENIX
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_launcher_user_art),
                            contentDescription = "Rappel",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .border(1.dp, colors.glassBorder, RoundedCornerShape(7.dp))
                        )
                        Text(
                            text = "Rappel",
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                            color = colors.textPrimary.copy(alpha = 0.9f)
                        )
                    }
                    Text(
                        text = "BY PHOENIX",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.8.sp),
                        color = colors.textMuted
                    )
                }

                // Bloc horloge + nom de la tâche
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val eyebrowBase = if (payload.isRelance) "Relance" else "Alarme"
                    val eyebrowText = if (payload.slotMinute >= 0) {
                        "$eyebrowBase · ${TaskAlarmSlot.formatMinuteOfDay(payload.slotMinute)}"
                    } else {
                        eyebrowBase
                    }
                    Text(
                        text = eyebrowText,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = colors.accentPrimary,
                        modifier = Modifier.testTag("alarm_eyebrow")
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = clockText,
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 68.sp,
                            fontWeight = FontWeight.Light,
                            letterSpacing = (-1.5).sp
                        ),
                        color = colors.textPrimary,
                        modifier = Modifier.testTag("alarm_clock_text")
                    )

                    Text(
                        text = dateText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textSecondary
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = colors.glassCardFill.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, colors.glassBorderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            payload.tagLabel?.let { tag ->
                                Text(
                                    text = tag.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.3.sp),
                                    color = colors.accentPrimary
                                )
                            }
                            Text(
                                text = payload.taskTitle,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("alarm_task_title")
                            )
                            payload.deadlineAtMillis?.let { deadline ->
                                val badge = FrenchDateFormatter.formatDeadlineBadge(deadline, nowMillis)
                                Text(
                                    text = badge.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (badge.urgency != FrenchDateFormatter.DeadlineUrgency.UPCOMING) {
                                        colors.overdueAmber
                                    } else {
                                        colors.textSecondary
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(28.dp))

                    // Sélecteur - [ Reporter X min ] + inspiré de la maquette
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(enabled = snoozeIndex > 0) {
                                    if (snoozeIndex > 0) snoozeIndex--
                                }
                                .testTag("alarm_snooze_minus"),
                            shape = CircleShape,
                            color = colors.accentContainer.copy(alpha = if (snoozeIndex > 0) 0.55f else 0.25f),
                            border = BorderStroke(1.dp, colors.glassBorderSubtle)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Remove,
                                    contentDescription = "Réduire le report",
                                    tint = colors.textPrimary.copy(alpha = if (snoozeIndex > 0) 1f else 0.4f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Button(
                            onClick = { onSnoozeMinutes(currentSnoozeMinutes) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accentContainer.copy(alpha = 0.72f),
                                contentColor = colors.textPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("alarm_snooze_button")
                        ) {
                            val label = if (currentSnoozeMinutes == 60) {
                                "Reporter · 1 h"
                            } else {
                                "Reporter · $currentSnoozeMinutes min"
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            )
                        }

                        Surface(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(enabled = snoozeIndex < snoozeSteps.lastIndex) {
                                    if (snoozeIndex < snoozeSteps.lastIndex) snoozeIndex++
                                }
                                .testTag("alarm_snooze_plus"),
                            shape = CircleShape,
                            color = colors.accentContainer.copy(alpha = if (snoozeIndex < snoozeSteps.lastIndex) 0.55f else 0.25f),
                            border = BorderStroke(1.dp, colors.glassBorderSubtle)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "Augmenter le report",
                                    tint = colors.textPrimary.copy(alpha = if (snoozeIndex < snoozeSteps.lastIndex) 1f else 0.4f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Surface(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onMarkDone)
                            .testTag("alarm_mark_done_button"),
                        shape = CircleShape,
                        color = colors.accentPrimary,
                        border = BorderStroke(1.dp, colors.accentPrimary)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 22.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = colors.onAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Marquer comme fait",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = colors.onAccent
                            )
                        }
                    }
                }

                // Grand bouton circulaire concentrique « Arrêter » en bas
                Box(
                    modifier = Modifier
                        .padding(bottom = 18.dp)
                        .size(132.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(124.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(colors.alarmGlow.copy(alpha = 0.46f))
                    )
                    Surface(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onStopAlarm)
                            .testTag("alarm_stop_button"),
                        shape = CircleShape,
                        color = Color(0xFF0A0D0C),
                        border = BorderStroke(1.5.dp, colors.accentPrimary.copy(alpha = 0.55f))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Arrêter",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_CLOSE_ALARM = "com.example.rappel.ACTION_CLOSE_ALARM"
        private const val EXTRA_TASK_ID = "alarm_task_id"
        private const val EXTRA_SLOT_INDEX = "alarm_slot_index"
        private const val EXTRA_SLOT_MINUTE = "alarm_slot_minute"
        private const val EXTRA_TASK_TITLE = "alarm_task_title"
        private const val EXTRA_TASK_SUBTITLE = "alarm_task_subtitle"
        private const val EXTRA_IS_RELANCE = "alarm_is_relance"
        private const val EXTRA_TAG_LABEL = "alarm_tag_label"
        private const val EXTRA_DEADLINE_MILLIS = "alarm_deadline_millis"

        fun createIntent(
            context: Context,
            taskId: Long,
            slotIndex: Int = 0,
            slotMinute: Int = -1,
            title: String,
            subtitle: String,
            isRelance: Boolean,
            tagLabel: String? = null,
            deadlineAtMillis: Long? = null
        ): Intent {
            return Intent(context, AlarmActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(EXTRA_TASK_ID, taskId)
                putExtra(EXTRA_SLOT_INDEX, slotIndex)
                putExtra(EXTRA_SLOT_MINUTE, slotMinute)
                putExtra(EXTRA_TASK_TITLE, title)
                putExtra(EXTRA_TASK_SUBTITLE, subtitle)
                putExtra(EXTRA_IS_RELANCE, isRelance)
                if (!tagLabel.isNullOrBlank()) {
                    putExtra(EXTRA_TAG_LABEL, tagLabel)
                }
                if (deadlineAtMillis != null && deadlineAtMillis > 0L) {
                    putExtra(EXTRA_DEADLINE_MILLIS, deadlineAtMillis)
                }
            }
        }

        fun sendCloseBroadcast(context: Context, taskId: Long = -1L, slotMinute: Int = -1) {
            val intent = Intent(ACTION_CLOSE_ALARM).apply {
                setPackage(context.packageName)
                putExtra(EXTRA_TASK_ID, taskId)
                putExtra(EXTRA_SLOT_MINUTE, slotMinute)
            }
            context.sendBroadcast(intent)
        }
    }
}
