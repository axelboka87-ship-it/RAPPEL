package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.data.model.TaskEntity
import com.example.ui.RappelUiState
import com.example.ui.components.FrostedGlassSurface
import com.example.ui.components.TaskCard
import com.example.ui.components.UpdateAvailableBannerCard
import com.example.ui.components.rememberCachedSmallIconBitmap
import com.example.ui.theme.rappelColors
import java.util.Locale

@Composable
fun TodayScreen(
    state: RappelUiState,
    onToggleComplete: (TaskEntity) -> Unit,
    onTaskClick: (TaskEntity) -> Unit,
    onSnoozeClick: (TaskEntity) -> Unit,
    onOpenSettings: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onCreateFirstTask: () -> Unit,
    onStartUpdate: () -> Unit = {},
    onOpenUnknownSourcesSettings: () -> Unit = {},
    onInstallReadyApk: (String, String) -> Unit = { _, _ -> },
    onOpenBrowserFallback: (String) -> Unit = {},
    onDismissUpdate: (String) -> Unit = {},
    onOpenNewThemes: () -> Unit = {},
    onDismissWhatsNew: () -> Unit = {},
    headerSpotlightModifier: Modifier = Modifier,
    settingsButtonModifier: Modifier = Modifier,
    firstCheckSpotlightModifier: Modifier = Modifier,
    modifier: Modifier = Modifier
) {
    val colors = rappelColors
    val todayAndOverdueCount = state.overdueTasks.size + state.todayTasks.size
    val statusSummary = remember(todayAndOverdueCount) {
        when (todayAndOverdueCount) {
            0 -> "Aucune tâche pour aujourd'hui"
            1 -> "1 tâche à faire"
            else -> "$todayAndOverdueCount tâches à faire"
        }
    }

    val isCompletelyEmpty = remember(state.overdueTasks, state.todayTasks, state.upcomingTasks) {
        state.overdueTasks.isEmpty() && state.todayTasks.isEmpty() && state.upcomingTasks.isEmpty()
    }

    val firstTaskId = remember(state.overdueTasks, state.todayTasks, state.upcomingTasks) {
        state.overdueTasks.firstOrNull()?.id
            ?: state.todayTasks.firstOrNull()?.id
            ?: state.upcomingTasks.firstOrNull()?.id
    }

    val welcomeBannerText = remember(state.userName) {
        val cleanName = state.userName.trim()
        if (cleanName.isNotEmpty()) {
            "BIENVENUE ${cleanName.uppercase(Locale.FRENCH)}"
        } else {
            "BIENVENUE À VOUS"
        }
    }

    val hourBucket = state.nowMillis / 3_600_000L
    val dayMoodSubtitle = remember(hourBucket) {
        val hour = java.util.Calendar.getInstance().apply {
            timeInMillis = state.nowMillis
        }.get(java.util.Calendar.HOUR_OF_DAY)
        when {
            hour < 12 -> "Prêt pour une journée fluide et sereine ?"
            hour < 18 -> "On garde le cap en douceur."
            else -> "On fait le point avant de souffler."
        }
    }

    val listState = rememberLazyListState()
    val headerBadgeBitmap = rememberCachedSmallIconBitmap(resId = R.drawable.ic_launcher_user_art)

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val horizontalPad = when {
            maxWidth < 360.dp -> 16.dp
            maxWidth > 600.dp -> 32.dp
            else -> 22.dp
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = horizontalPad,
                end = horizontalPad,
                top = 18.dp,
                bottom = 124.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = headerSpotlightModifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.accentContainer)
                                    .border(1.dp, colors.glassBorder, RoundedCornerShape(12.dp))
                                    .testTag("app_header_icon")
                            ) {
                                headerBadgeBitmap?.let { badge ->
                                    Image(
                                        bitmap = badge,
                                        contentDescription = "Icône Rappel",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }

                            Column {
                                Text(
                                    text = state.headerEyebrow,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (state.currentClockTime.isNotEmpty()) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Schedule,
                                            contentDescription = null,
                                            tint = colors.accentPrimary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = state.currentClockTime,
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                                letterSpacing = 0.5.sp
                                            ),
                                            color = colors.textPrimary,
                                            modifier = Modifier.testTag("synced_phone_clock")
                                        )
                                    }
                                }
                            }
                        }

                        FrostedGlassSurface(
                            modifier = settingsButtonModifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onOpenSettings)
                                .testTag("settings_button"),
                            shape = CircleShape,
                            fillColor = colors.glassCardFill,
                            borderColor = colors.glassBorder
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = "Paramètres des rappels",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = welcomeBannerText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp
                        ),
                        color = colors.accentPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("welcome_user_greeting")
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = "Aujourd'hui",
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.textPrimary
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = dayMoodSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            thickness = 1.dp,
                            color = colors.glassBorderSubtle
                        )
                        Text(
                            text = statusSummary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (state.overdueTasks.isNotEmpty()) colors.overdueAmber else colors.textSecondary
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                }
            }

            if (!state.hasNotificationPermission) {
                item(key = "notif_banner") {
                    FrostedGlassSurface(
                        shape = RoundedCornerShape(22.dp),
                        fillColor = colors.overdueContainer,
                        borderColor = colors.overdueAmber.copy(alpha = 0.42f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsOff,
                                contentDescription = null,
                                tint = colors.overdueAmber,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Notifications désactivées",
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                                    color = colors.textPrimary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Autorisez les notifications pour recevoir vos rappels même app fermée.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = onRequestNotificationPermission,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.accentPrimary,
                                        contentColor = colors.onAccent
                                    ),
                                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                    modifier = Modifier.testTag("enable_notifications_button")
                                ) {
                                    Text(
                                        text = "Activer les rappels",
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }
            }

            state.bannerUpdateAvailable?.let { updateInfo ->
                item(key = "home_update_banner") {
                    UpdateAvailableBannerCard(
                        update = updateInfo,
                        downloadState = state.updateDownloadState,
                        onStartUpdate = onStartUpdate,
                        onOpenUnknownSourcesSettings = onOpenUnknownSourcesSettings,
                        onInstallReadyApk = onInstallReadyApk,
                        onOpenBrowserFallback = onOpenBrowserFallback,
                        onDismiss = { onDismissUpdate(updateInfo.latestVersionName) },
                        bannerTestTag = "home_update_banner"
                    )
                }
            }

            if (state.showWhatsNewThemesBanner) {
                item(key = "whats_new_themes_banner") {
                    FrostedGlassSurface(
                        shape = RoundedCornerShape(22.dp),
                        fillColor = colors.accentContainer,
                        borderColor = colors.accentPrimary.copy(alpha = 0.55f),
                        modifier = Modifier.testTag("whats_new_themes_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(colors.accentPrimary.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Palette,
                                    contentDescription = null,
                                    tint = colors.accentPrimary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "NOUVEAUTÉS · VERSION ${BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.accentPrimary
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "2 nouveaux thèmes disponibles",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textPrimary
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = "Essayez Lagon Bleu et Soleil Urbain, avec une interface encore plus fluide.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = onOpenNewThemes,
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = colors.accentPrimary,
                                            contentColor = colors.onAccent
                                        ),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                                        modifier = Modifier.testTag("whats_new_open_themes_button")
                                    ) {
                                        Text(
                                            text = "Découvrir les thèmes",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                    TextButton(
                                        onClick = onDismissWhatsNew,
                                        modifier = Modifier.testTag("whats_new_dismiss_button")
                                    ) {
                                        Text(
                                            text = "Plus tard",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (state.overdueTasks.isNotEmpty()) {
                item(key = "section_overdue") {
                    SectionLabel(
                        title = "EN RETARD",
                        count = state.overdueTasks.size,
                        accentAmber = true
                    )
                }
                itemsIndexed(
                    items = state.overdueTasks,
                    key = { _, it -> "overdue_${it.id}" },
                    contentType = { _, _ -> "task" }
                ) { _, task ->
                    val onToggle = remember(task, onToggleComplete) { { onToggleComplete(task) } }
                    val onOpen = remember(task, onTaskClick) { { onTaskClick(task) } }
                    val onSnooze = remember(task, onSnoozeClick) { { onSnoozeClick(task) } }
                    TaskCard(
                        task = task,
                        isOverdue = true,
                        onToggleComplete = onToggle,
                        onClick = onOpen,
                        onSnoozeClick = onSnooze,
                        nowMillis = state.dayStartMillis,
                        checkModifier = if (task.id == firstTaskId) firstCheckSpotlightModifier else Modifier
                    )
                }
            }

            if (state.todayTasks.isNotEmpty()) {
                item(key = "section_today") {
                    SectionLabel(
                        title = "AUJOURD'HUI",
                        count = state.todayTasks.size,
                        accentAmber = false
                    )
                }
                itemsIndexed(
                    items = state.todayTasks,
                    key = { _, it -> "today_${it.id}" },
                    contentType = { _, _ -> "task" }
                ) { _, task ->
                    val onToggle = remember(task, onToggleComplete) { { onToggleComplete(task) } }
                    val onOpen = remember(task, onTaskClick) { { onTaskClick(task) } }
                    val onSnooze = remember(task, onSnoozeClick) { { onSnoozeClick(task) } }
                    TaskCard(
                        task = task,
                        isOverdue = false,
                        onToggleComplete = onToggle,
                        onClick = onOpen,
                        onSnoozeClick = onSnooze,
                        nowMillis = state.dayStartMillis,
                        checkModifier = if (task.id == firstTaskId) firstCheckSpotlightModifier else Modifier
                    )
                }
            }

            if (state.upcomingTasks.isNotEmpty()) {
                item(key = "section_upcoming") {
                    SectionLabel(
                        title = "À VENIR",
                        count = state.upcomingTasks.size,
                        accentAmber = false
                    )
                }
                itemsIndexed(
                    items = state.upcomingTasks,
                    key = { _, it -> "upcoming_${it.id}" },
                    contentType = { _, _ -> "task" }
                ) { _, task ->
                    val onToggle = remember(task, onToggleComplete) { { onToggleComplete(task) } }
                    val onOpen = remember(task, onTaskClick) { { onTaskClick(task) } }
                    val onSnooze = remember(task, onSnoozeClick) { { onSnoozeClick(task) } }
                    TaskCard(
                        task = task,
                        isOverdue = false,
                        onToggleComplete = onToggle,
                        onClick = onOpen,
                        onSnoozeClick = onSnooze,
                        nowMillis = state.dayStartMillis,
                        checkModifier = if (task.id == firstTaskId) firstCheckSpotlightModifier else Modifier
                    )
                }
            }

            if (isCompletelyEmpty) {
                item(key = "empty_today") {
                    Spacer(modifier = Modifier.height(16.dp))
                    FrostedGlassSurface(
                        shape = RoundedCornerShape(26.dp),
                        fillColor = colors.glassCardFill,
                        borderColor = colors.glassBorder
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 30.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(colors.accentContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Spa,
                                    contentDescription = null,
                                    tint = colors.accentPrimary,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Esprit tranquille",
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Aucun rappel en attente pour le moment. Ajoutez une tâche ponctuelle ou répétitive quand vous le souhaitez.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            Button(
                                onClick = onCreateFirstTask,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accentPrimary,
                                    contentColor = colors.onAccent
                                ),
                                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                                modifier = Modifier.testTag("empty_add_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Nouveau rappel",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }

            item(key = "by_phoenix_footer") {
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "BY PHOENIX",
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 2.4.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = colors.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .testTag("by_phoenix_home_footer")
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(
    title: String,
    count: Int,
    accentAmber: Boolean
) {
    val colors = rappelColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = if (accentAmber) colors.overdueAmber else colors.textSecondary
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (accentAmber) colors.overdueAmber else colors.textMuted
        )
    }
}
