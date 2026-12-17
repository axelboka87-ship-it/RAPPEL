package com.example.ui.sheets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AlarmOn
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import com.example.BuildConfig
import com.example.data.local.RappelPreferences
import com.example.notifications.GentleNotificationSound
import com.example.notifications.NotificationSound
import com.example.notifications.SoundPreviewPlayer
import com.example.ui.RappelUiState
import com.example.ui.SettingsTarget
import com.example.ui.components.AppBackground
import com.example.ui.components.BlurIntensity
import com.example.ui.components.FrostedGlassSurface
import com.example.ui.theme.rappelColors
import com.example.update.AppUpdateStatus
import com.example.update.UpdateDownloadState

private enum class SettingsSection(val title: String) {
    ROOT("Paramètres"),
    PROFILE("Votre prénom ou pseudo"),
    AMBIANCE_SOUND("Ambiance & Son"),
    RELANCES("Relances & Horaires"),
    SYSTEM("Système & Autorisations"),
    SHARE_CONTACT("Partager & Contacter"),
    UPDATE("Mises à jour")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    state: RappelUiState,
    initialTarget: SettingsTarget = SettingsTarget.ROOT,
    onDismiss: () -> Unit,
    onSelectBackground: (AppBackground) -> Unit,
    onSelectBlurIntensity: (BlurIntensity) -> Unit,
    onSelectNotificationSound: (NotificationSound) -> Unit,
    onSelectGentleSound: (GentleNotificationSound) -> Unit,
    onSetRelanceInterval: (Int) -> Unit,
    onSetMaxRelanceCount: (Int) -> Unit,
    onSetDefaultAutoRelance: (Boolean) -> Unit,
    onSetMorningHour: (Int) -> Unit,
    onSetGentleNotifications: (Boolean) -> Unit,
    onSetUpcomingWindowHours: (Int) -> Unit,
    onSetUpcomingIntervalMinutes: (Int) -> Unit,
    onSetUserName: (String) -> Unit,
    onReplayTutorial: () -> Unit,
    onShareApp: () -> Unit,
    onContactWhatsApp: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenFullScreenAlarmSettings: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onSaveCustomUpdateSource: (String) -> Unit,
    onStartUpdate: (AppUpdateStatus.UpdateAvailable) -> Unit,
    onOpenUnknownSourcesSettings: () -> Unit,
    onInstallReadyApk: (String, String) -> Unit,
    onOpenUpdateDownload: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val colors = rappelColors
    val previewPlayer = remember { SoundPreviewPlayer() }
    var playingSoundId by remember { mutableStateOf<String?>(null) }
    var showWhatsAppContactDialog by remember { mutableStateOf(false) }
    var section by remember(initialTarget) {
        mutableStateOf(
            when (initialTarget) {
                SettingsTarget.APPEARANCE -> SettingsSection.AMBIANCE_SOUND
                SettingsTarget.UPDATE -> SettingsSection.UPDATE
                SettingsTarget.ROOT -> SettingsSection.ROOT
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose { previewPlayer.stop() }
    }

    BackHandler(enabled = section != SettingsSection.ROOT) {
        previewPlayer.stop()
        playingSoundId = null
        section = SettingsSection.ROOT
    }

    ModalBottomSheet(
        onDismissRequest = {
            previewPlayer.stop()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = colors.glassSheetFill,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .size(width = 40.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(colors.glassBorder)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 10.dp)
        ) {
            // En-tête épuré avec retour si sous-menu
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (section != SettingsSection.ROOT) {
                    IconButton(
                        onClick = {
                            previewPlayer.stop()
                            playingSoundId = null
                            section = SettingsSection.ROOT
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Retour aux paramètres",
                            tint = colors.textPrimary
                        )
                    }
                }
                Text(
                    text = section.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
            }

            AnimatedContent(
                targetState = section,
                transitionSpec = {
                    androidx.compose.animation.core.tween<Float>(90).let { spec ->
                        fadeIn(spec) togetherWith fadeOut(spec)
                    }
                },
                label = "settings_section_transition"
            ) { currentSection ->
                when (currentSection) {
                    SettingsSection.ROOT -> {
                        SettingsRootContent(
                            state = state,
                            onNavigate = { section = it }
                        )
                    }

                    SettingsSection.PROFILE -> {
                        SettingsProfileContent(
                            currentUserName = state.userName,
                            onSaveUserName = { newName ->
                                onSetUserName(newName)
                                section = SettingsSection.ROOT
                            }
                        )
                    }

                    SettingsSection.AMBIANCE_SOUND -> {
                        SettingsAmbianceAndSoundContent(
                            state = state,
                            playingSoundId = playingSoundId,
                            onStopPreview = {
                                previewPlayer.stop()
                                playingSoundId = null
                            },
                            onSelectBackground = onSelectBackground,
                            onSelectBlurIntensity = onSelectBlurIntensity,
                            onSelectAndPreviewGentleSound = { sound ->
                                onSelectGentleSound(sound)
                                val key = "gentle_${sound.id}"
                                val willStop = playingSoundId == key
                                previewPlayer.playGentleNotification(context, sound) {
                                    playingSoundId = null
                                }
                                playingSoundId = if (willStop) null else key
                            },
                            onSelectAndPreviewAlarmSound = { sound ->
                                onSelectNotificationSound(sound)
                                val key = "alarm_${sound.id}"
                                val willStop = playingSoundId == key
                                previewPlayer.playAlarm(context, sound) {
                                    playingSoundId = null
                                }
                                playingSoundId = if (willStop) null else key
                            }
                        )
                    }

                    SettingsSection.RELANCES -> {
                        SettingsRelancesContent(
                            state = state,
                            onSetRelanceInterval = onSetRelanceInterval,
                            onSetMaxRelanceCount = onSetMaxRelanceCount,
                            onSetDefaultAutoRelance = onSetDefaultAutoRelance,
                            onSetMorningHour = onSetMorningHour,
                            onSetGentleNotifications = onSetGentleNotifications,
                            onSetUpcomingWindowHours = onSetUpcomingWindowHours,
                            onSetUpcomingIntervalMinutes = onSetUpcomingIntervalMinutes,
                            onSaved = { section = SettingsSection.ROOT }
                        )
                    }

                    SettingsSection.SYSTEM -> {
                        SettingsSystemContent(
                            state = state,
                            onOpenNotificationSettings = onOpenNotificationSettings,
                            onOpenExactAlarmSettings = onOpenExactAlarmSettings,
                            onOpenFullScreenAlarmSettings = onOpenFullScreenAlarmSettings
                        )
                    }

                    SettingsSection.SHARE_CONTACT -> {
                        SettingsShareAndContactContent(
                            onShareApp = onShareApp,
                            onContactWhatsApp = { showWhatsAppContactDialog = true },
                            onReplayTutorial = onReplayTutorial
                        )
                    }

                    SettingsSection.UPDATE -> {
                        SettingsUpdateContent(
                            state = state,
                            onCheckForUpdates = onCheckForUpdates,
                            onSaveCustomUpdateSource = onSaveCustomUpdateSource,
                            onStartUpdate = onStartUpdate,
                            onOpenUnknownSourcesSettings = onOpenUnknownSourcesSettings,
                            onInstallReadyApk = onInstallReadyApk,
                            onOpenUpdateDownload = onOpenUpdateDownload
                        )
                    }
                }
            }
        }
    }

    if (showWhatsAppContactDialog) {
        WhatsAppContactDialog(
            onDismiss = { showWhatsAppContactDialog = false },
            onConfirmOpenWhatsApp = {
                showWhatsAppContactDialog = false
                onContactWhatsApp()
            }
        )
    }
}

@Composable
private fun SettingsRootContent(
    state: RappelUiState,
    onNavigate: (SettingsSection) -> Unit
) {
    val colors = rappelColors
    val allSystemHealthy = state.hasNotificationPermission &&
        state.canScheduleExactAlarms &&
        state.canUseFullScreenIntent

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val greetingSubtitle = if (state.userName.isNotBlank()) {
            state.userName.trim()
        } else {
            "Personnaliser l'accueil"
        }

        SettingsCategoryRow(
            icon = Icons.Outlined.Person,
            title = "Votre prénom ou pseudo",
            subtitle = greetingSubtitle,
            onClick = { onNavigate(SettingsSection.PROFILE) },
            modifier = Modifier.testTag("settings_nav_profile")
        )

        SettingsCategoryRow(
            icon = Icons.Outlined.Palette,
            title = "Ambiance & Son",
            subtitle = "${state.selectedBackground.label} · Notif : ${state.selectedGentleSound.label} · Alarme : ${state.selectedNotificationSound.label}",
            onClick = { onNavigate(SettingsSection.AMBIANCE_SOUND) },
            modifier = Modifier.testTag("settings_nav_appearance")
        )

        SettingsCategoryRow(
            icon = Icons.Outlined.Repeat,
            title = "Relances & Horaires",
            subtitle = if (state.gentleNotificationsEnabled) {
                "Relances ${state.autoRelanceIntervalMinutes} min · Pré-rappels actifs"
            } else {
                "Relances ${state.autoRelanceIntervalMinutes} min · Matin ${String.format(Locale.FRENCH, "%02d:00", state.morningReminderHour)}"
            },
            onClick = { onNavigate(SettingsSection.RELANCES) },
            modifier = Modifier.testTag("settings_nav_relances")
        )

        SettingsCategoryRow(
            icon = Icons.Outlined.AlarmOn,
            title = "Système & Autorisations",
            subtitle = if (allSystemHealthy) {
                "Notifications, alarmes et plein écran autorisés"
            } else {
                "Réglage système requis pour des alertes fiables"
            },
            warningSubtitle = !allSystemHealthy,
            onClick = { onNavigate(SettingsSection.SYSTEM) },
            modifier = Modifier.testTag("settings_nav_system")
        )

        val availableUpdate = state.appUpdateStatus as? AppUpdateStatus.UpdateAvailable
        SettingsCategoryRow(
            icon = Icons.Outlined.SystemUpdate,
            title = "Mises à jour",
            subtitle = when {
                availableUpdate != null -> "Version ${availableUpdate.latestVersionName} disponible"
                !state.hasConfiguredUpdateSource -> "v${BuildConfig.VERSION_NAME} · Canal en ligne non relié"
                else -> "v${BuildConfig.VERSION_NAME} · Vérification auto"
            },
            highlightSubtitle = availableUpdate != null,
            onClick = { onNavigate(SettingsSection.UPDATE) },
            modifier = Modifier.testTag("settings_open_update")
        )

        SettingsCategoryRow(
            icon = Icons.Outlined.Share,
            title = "Partager & Contacter",
            subtitle = "Partage · WhatsApp · Tutoriel",
            onClick = { onNavigate(SettingsSection.SHARE_CONTACT) },
            modifier = Modifier.testTag("settings_nav_share_contact")
        )

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "BY PHOENIX · v${BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.labelSmall.copy(
                letterSpacing = 2.0.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = colors.textMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .testTag("by_phoenix_settings_footer")
        )
    }
}

@Composable
private fun SettingsSystemContent(
    state: RappelUiState,
    onOpenNotificationSettings: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenFullScreenAlarmSettings: () -> Unit
) {
    val colors = rappelColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Ces autorisations garantissent que vos rappels sonnent et s'affichent à l'heure exacte, même écran verrouillé.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )

        SystemCompactPill(
            icon = Icons.Outlined.NotificationsActive,
            title = "Notifications",
            statusText = if (state.hasNotificationPermission) "Autorisées" else "À activer",
            isHealthy = state.hasNotificationPermission,
            onClick = onOpenNotificationSettings,
            modifier = Modifier.fillMaxWidth()
        )

        SystemCompactPill(
            icon = Icons.Outlined.AlarmOn,
            title = "Alarmes exactes",
            statusText = if (state.canScheduleExactAlarms) "Exactes" else "Approximatif",
            isHealthy = state.canScheduleExactAlarms,
            onClick = onOpenExactAlarmSettings,
            modifier = Modifier.fillMaxWidth()
        )

        SystemCompactPill(
            icon = Icons.Outlined.Fullscreen,
            title = "Plein écran sur verrouillage",
            statusText = if (state.canUseFullScreenIntent) "Autorisé" else "À activer",
            isHealthy = state.canUseFullScreenIntent,
            onClick = onOpenFullScreenAlarmSettings,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_fullscreen_alarm_pill")
        )

        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun SettingsProfileContent(
    currentUserName: String,
    onSaveUserName: (String) -> Unit
) {
    val colors = rappelColors
    var draftName by remember { mutableStateOf(currentUserName) }
    val focusManager = LocalFocusManager.current
    val previewGreeting = remember(draftName) {
        val trimmed = draftName.trim()
        if (trimmed.isNotEmpty()) {
            "BIENVENUE ${trimmed.uppercase(Locale.FRENCH)}"
        } else {
            "BIENVENUE À VOUS"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        FrostedGlassSurface(
            shape = RoundedCornerShape(18.dp),
            fillColor = colors.accentContainer,
            borderColor = colors.accentPrimary.copy(alpha = 0.55f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "APERÇU SUR L'ACCUEIL",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.accentPrimary
                )
                Text(
                    text = previewGreeting,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        OutlinedTextField(
            value = draftName,
            onValueChange = { raw ->
                if (raw.length <= 24) {
                    draftName = raw
                }
            },
            label = { Text("Votre prénom ou pseudo") },
            placeholder = { Text("Ex. Alex") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = ImeAction.Done
            ),
            keyboardActions = KeyboardActions(
                onDone = {
                    focusManager.clearFocus()
                    onSaveUserName(draftName.trim())
                }
            ),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.accentPrimary,
                unfocusedBorderColor = colors.glassBorder,
                focusedTextColor = colors.textPrimary,
                unfocusedTextColor = colors.textPrimary,
                focusedLabelColor = colors.accentPrimary,
                unfocusedLabelColor = colors.textSecondary,
                cursorColor = colors.accentPrimary,
                focusedContainerColor = colors.glassCardFill,
                unfocusedContainerColor = colors.glassCardFill
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_username_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (draftName.isNotBlank()) {
                TextButton(
                    onClick = { draftName = "" },
                    modifier = Modifier.testTag("clear_username_button")
                ) {
                    Text(
                        text = "Effacer",
                        color = colors.textSecondary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
            Button(
                onClick = {
                    focusManager.clearFocus()
                    onSaveUserName(draftName.trim())
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentPrimary,
                    contentColor = colors.onAccent
                ),
                contentPadding = PaddingValues(vertical = 15.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("save_username_button")
            ) {
                Text(
                    text = if (currentUserName.isNotBlank()) "Modifier" else "Enregistrer",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
    }
}

private enum class SoundCategoryTab {
    GENTLE,
    ALARM
}

@Composable
private fun SettingsAmbianceAndSoundContent(
    state: RappelUiState,
    playingSoundId: String?,
    onStopPreview: () -> Unit,
    onSelectBackground: (AppBackground) -> Unit,
    onSelectBlurIntensity: (BlurIntensity) -> Unit,
    onSelectAndPreviewGentleSound: (GentleNotificationSound) -> Unit,
    onSelectAndPreviewAlarmSound: (NotificationSound) -> Unit
) {
    val colors = rappelColors
    var soundTab by remember { mutableStateOf(SoundCategoryTab.GENTLE) }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 14.dp)
    ) {
        item(key = "bg_section") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Arrière-plan (${AppBackground.entries.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(end = 6.dp)
                ) {
                    items(
                        items = AppBackground.entries,
                        key = { it.id }
                    ) { bg ->
                        val selected = state.selectedBackground == bg
                        BackgroundPreviewCard(
                            background = bg,
                            selected = selected,
                            onClick = { onSelectBackground(bg) },
                            modifier = Modifier.testTag("bg_option_${bg.id.lowercase()}")
                        )
                    }
                }
            }
        }

        item(key = "blur_section") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Effet flou",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BlurIntensity.entries.forEach { level ->
                        val selected = state.blurIntensity == level
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(CircleShape)
                                .clickable { onSelectBlurIntensity(level) }
                                .testTag("blur_option_${level.id.lowercase()}"),
                            shape = CircleShape,
                            color = if (selected) colors.accentContainer else colors.glassPillFill,
                            border = BorderStroke(
                                1.dp,
                                if (selected) colors.accentPrimary else colors.glassBorderSubtle
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = level.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) colors.accentPrimary else colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "sound_tabs_header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Sons & Sonneries · Touchez pour écouter",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val gentleSelected = soundTab == SoundCategoryTab.GENTLE
                    val alarmSelected = soundTab == SoundCategoryTab.ALARM
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                if (!gentleSelected) {
                                    onStopPreview()
                                    soundTab = SoundCategoryTab.GENTLE
                                }
                            }
                            .testTag("sound_tab_gentle"),
                        shape = CircleShape,
                        color = if (gentleSelected) colors.accentPrimary else colors.glassPillFill,
                        border = BorderStroke(
                            1.dp,
                            if (gentleSelected) colors.accentPrimary else colors.glassBorderSubtle
                        )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Notifications (${GentleNotificationSound.entries.size})",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (gentleSelected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (gentleSelected) colors.onAccent else colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                if (!alarmSelected) {
                                    onStopPreview()
                                    soundTab = SoundCategoryTab.ALARM
                                }
                            }
                            .testTag("sound_tab_alarm"),
                        shape = CircleShape,
                        color = if (alarmSelected) colors.accentPrimary else colors.glassPillFill,
                        border = BorderStroke(
                            1.dp,
                            if (alarmSelected) colors.accentPrimary else colors.glassBorderSubtle
                        )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Alarmes (${NotificationSound.entries.size})",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (alarmSelected) FontWeight.SemiBold else FontWeight.Medium
                                ),
                                color = if (alarmSelected) colors.onAccent else colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Text(
                    text = if (soundTab == SoundCategoryTab.GENTLE) {
                        "Sons courts joués une seule fois pour vos pré-rappels et le résumé du matin."
                    } else {
                        "Sonneries jouées en boucle à l'heure exacte jusqu'à arrêt, report ou validation."
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    color = colors.textMuted
                )
            }
        }

        if (soundTab == SoundCategoryTab.GENTLE) {
            items(
                items = GentleNotificationSound.entries,
                key = { "gentle_${it.id}" },
                contentType = { "sound_row" }
            ) { sound ->
                val selected = state.selectedGentleSound == sound
                val isPlaying = playingSoundId == "gentle_${sound.id}"
                val defaultTag = if (sound == GentleNotificationSound.DEFAULT) " · Par défaut" else ""
                SoundOptionRow(
                    title = sound.label,
                    subtitle = "Durée ${sound.durationLabel}$defaultTag · Notification courte",
                    selected = selected,
                    isPlaying = isPlaying,
                    onClick = { onSelectAndPreviewGentleSound(sound) },
                    modifier = Modifier.testTag("gentle_sound_option_${sound.id.lowercase()}")
                )
            }
        } else {
            items(
                items = NotificationSound.entries,
                key = { "alarm_${it.id}" },
                contentType = { "sound_row" }
            ) { sound ->
                val selected = state.selectedNotificationSound == sound
                val isPlaying = playingSoundId == "alarm_${sound.id}"
                val defaultTag = if (sound == NotificationSound.DEFAULT) " · Par défaut" else ""
                SoundOptionRow(
                    title = sound.label,
                    subtitle = "Durée ${sound.durationLabel}$defaultTag · Alarme en boucle",
                    selected = selected,
                    isPlaying = isPlaying,
                    onClick = { onSelectAndPreviewAlarmSound(sound) },
                    modifier = Modifier.testTag("sound_option_${sound.id.lowercase()}")
                )
            }
        }
    }
}

@Composable
private fun SoundOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rappelColors
    FrostedGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        fillColor = if (selected) colors.accentContainer else colors.glassCardFill,
        borderColor = if (selected) colors.accentPrimary else colors.glassBorderSubtle
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (selected) colors.accentPrimary else colors.glassPillFill),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                    contentDescription = if (isPlaying) "Arrêter" else "Écouter",
                    tint = if (selected) colors.onAccent else colors.textPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                    color = if (selected) colors.accentPrimary else colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Son sélectionné",
                    tint = colors.accentPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun SettingsShareAndContactContent(
    onShareApp: () -> Unit,
    onContactWhatsApp: () -> Unit,
    onReplayTutorial: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SettingsCategoryRow(
            icon = Icons.Outlined.Share,
            title = "Partager l'application",
            subtitle = "Envoyez Rappel à un proche ou par Xender.",
            onClick = onShareApp,
            modifier = Modifier.testTag("settings_share_app")
        )

        SettingsCategoryRow(
            icon = Icons.Outlined.Forum,
            title = "Contacter sur WhatsApp",
            subtitle = "Écrire avec votre badge utilisateur Rappel.",
            onClick = onContactWhatsApp,
            modifier = Modifier.testTag("settings_whatsapp_contact")
        )

        SettingsCategoryRow(
            icon = Icons.AutoMirrored.Outlined.HelpOutline,
            title = "Tutoriel pas à pas",
            subtitle = "Revoir le guide de prise en main.",
            onClick = onReplayTutorial,
            modifier = Modifier.testTag("settings_replay_tutorial")
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SettingsUpdateContent(
    state: RappelUiState,
    onCheckForUpdates: () -> Unit,
    onSaveCustomUpdateSource: (String) -> Unit,
    onStartUpdate: (AppUpdateStatus.UpdateAvailable) -> Unit,
    onOpenUnknownSourcesSettings: () -> Unit,
    onInstallReadyApk: (String, String) -> Unit,
    onOpenUpdateDownload: (String) -> Unit
) {
    val colors = rappelColors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val status = state.appUpdateStatus
    val downloadState = state.updateDownloadState
    val isChecking = status is AppUpdateStatus.Checking
    val isUpdateAvailable = status is AppUpdateStatus.UpdateAvailable
    var draftSource by remember(state.customUpdateSource) {
        mutableStateOf(state.customUpdateSource)
    }

    val appBadgeBitmap = remember(context) {
        loadCachedAppBadgeBitmap(context.applicationContext)
    }

    val lastCheckedLabel = remember(
        state.lastUpdateCheckAtMillis,
        state.dayStartMillis,
        state.hasConfiguredUpdateSource
    ) {
        when {
            !state.hasConfiguredUpdateSource -> "Vérification automatique en attente d'un canal relié"
            state.lastUpdateCheckAtMillis > 0L -> "Dernière vérification · ${
                com.example.domain.FrenchDateFormatter.formatDueSummary(
                    state.lastUpdateCheckAtMillis,
                    state.lastUpdateCheckAtMillis
                )
            }"
            else -> "Vérification automatique toutes les 2 heures"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Carte d'état épurée : icône, version installée et statut lisible
        FrostedGlassSurface(
            shape = RoundedCornerShape(22.dp),
            fillColor = colors.glassCardFill,
            borderColor = colors.glassBorderSubtle
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (appBadgeBitmap != null) {
                        Image(
                            bitmap = appBadgeBitmap,
                            contentDescription = "Icône Rappel",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(1.dp, colors.glassBorder, RoundedCornerShape(14.dp))
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Rappel",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME} · BY PHOENIX",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                    val isUnlinked = !state.hasConfiguredUpdateSource && !isChecking && !isUpdateAvailable
                    val pillText = when {
                        isChecking -> "Recherche..."
                        isUpdateAvailable -> "Nouvelle"
                        isUnlinked -> "Non reliée"
                        else -> "À jour"
                    }
                    val pillFillColor = when {
                        isUpdateAvailable -> colors.accentPrimary
                        isUnlinked -> colors.overdueContainer
                        else -> colors.accentContainer
                    }
                    val pillBorderColor = if (isUnlinked) {
                        colors.overdueAmber.copy(alpha = 0.45f)
                    } else {
                        colors.accentPrimary.copy(alpha = 0.45f)
                    }
                    val pillTextColor = when {
                        isUpdateAvailable -> colors.onAccent
                        isUnlinked -> colors.overdueAmber
                        else -> colors.accentPrimary
                    }
                    Surface(
                        shape = CircleShape,
                        color = pillFillColor,
                        border = BorderStroke(1.dp, pillBorderColor)
                    ) {
                        Text(
                            text = pillText,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = pillTextColor,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                androidx.compose.material3.HorizontalDivider(
                    thickness = 1.dp,
                    color = colors.glassBorderSubtle
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = if (state.hasConfiguredUpdateSource) {
                            "Alertes automatiques activées"
                        } else {
                            "Canal de mise à jour non relié sur cette copie"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (state.hasConfiguredUpdateSource) {
                            "Dès qu'une nouvelle version est publiée, une notification avec un bouton « Mettre à jour » vous prévient automatiquement."
                        } else {
                            "Cette copie locale n'est pas encore reliée à votre dépôt GitHub. Utilisez l'APK publié sur GitHub Releases ou reliez votre dépôt ci-dessous."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = lastCheckedLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textMuted
                    )
                }
            }
        }

        when (status) {
            is AppUpdateStatus.UpdateAvailable -> {
                FrostedGlassSurface(
                    shape = RoundedCornerShape(22.dp),
                    fillColor = colors.accentContainer,
                    borderColor = colors.accentPrimary.copy(alpha = 0.75f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "NOUVELLE VERSION",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.accentPrimary
                            )
                            Text(
                                text = status.latestVersionName,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = colors.accentPrimary
                            )
                        }

                        Text(
                            text = status.releaseNotes.ifBlank {
                                "Améliorations de fluidité et de fiabilité. Vos tâches et réglages restent intacts."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary,
                            maxLines = 6,
                            overflow = TextOverflow.Ellipsis
                        )

                        when (downloadState) {
                            is UpdateDownloadState.Downloading -> {
                                val pct = downloadState.progressPercent
                                Text(
                                    text = if (pct != null) {
                                        "Téléchargement en cours… $pct %"
                                    } else {
                                        "Téléchargement de la mise à jour…"
                                    },
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = colors.textPrimary
                                )
                                if (pct != null) {
                                    LinearProgressIndicator(
                                        progress = { (pct / 100f).coerceIn(0f, 1f) },
                                        color = colors.accentPrimary,
                                        trackColor = colors.glassPillFill,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(CircleShape)
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        color = colors.accentPrimary,
                                        trackColor = colors.glassPillFill,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(7.dp)
                                            .clip(CircleShape)
                                    )
                                }
                            }

                            is UpdateDownloadState.NeedsInstallPermission -> {
                                Text(
                                    text = "Téléchargement terminé ! Autorisez Rappel une seule fois à installer cette mise à jour.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary
                                )
                                Button(
                                    onClick = onOpenUnknownSourcesSettings,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.accentPrimary,
                                        contentColor = colors.onAccent
                                    ),
                                    contentPadding = PaddingValues(vertical = 15.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_install_permission_button")
                                ) {
                                    Text(
                                        text = "Autoriser et installer",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }

                            is UpdateDownloadState.ReadyToInstall -> {
                                Button(
                                    onClick = {
                                        onInstallReadyApk(
                                            downloadState.apkFilePath,
                                            downloadState.versionName
                                        )
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.accentPrimary,
                                        contentColor = colors.onAccent
                                    ),
                                    contentPadding = PaddingValues(vertical = 15.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_install_ready_button")
                                ) {
                                    Text(
                                        text = "Installer maintenant",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }

                            is UpdateDownloadState.Error -> {
                                Text(
                                    text = downloadState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.overdueAmber
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { onStartUpdate(status) },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = colors.accentPrimary,
                                            contentColor = colors.onAccent
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = "Réessayer",
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                    TextButton(
                                        onClick = { onOpenUpdateDownload(downloadState.fallbackUrl) }
                                    ) {
                                        Text(
                                            text = "Navigateur",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                            }

                            UpdateDownloadState.Idle -> {
                                Button(
                                    onClick = { onStartUpdate(status) },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.accentPrimary,
                                        contentColor = colors.onAccent
                                    ),
                                    contentPadding = PaddingValues(vertical = 15.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("download_update_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Mettre à jour maintenant",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            is AppUpdateStatus.UpToDate -> {
                FrostedGlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    fillColor = colors.accentContainer,
                    borderColor = colors.accentPrimary.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = colors.accentPrimary
                        )
                        Text(
                            text = "Vous utilisez déjà la dernière version de Rappel (v${status.currentVersionName}).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                    }
                }
            }

            is AppUpdateStatus.Error -> {
                FrostedGlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    fillColor = colors.overdueContainer,
                    borderColor = colors.overdueAmber.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = status.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.overdueAmber,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            AppUpdateStatus.SourceNotConfigured -> {
                FrostedGlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    fillColor = colors.overdueContainer,
                    borderColor = colors.overdueAmber.copy(alpha = 0.45f),
                    modifier = Modifier.testTag("update_source_not_configured_card")
                ) {
                    Text(
                        text = "Aucun dépôt n'est encore relié à cette copie. Saisissez votre dépôt GitHub ci-dessous (ex. pseudo/Rappel) ou installez l'APK généré via GitHub Releases.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.overdueAmber,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            AppUpdateStatus.Idle,
            AppUpdateStatus.Checking -> Unit
        }

        if (isUpdateAvailable) {
            TextButton(
                onClick = onCheckForUpdates,
                enabled = !isChecking && downloadState !is UpdateDownloadState.Downloading,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .testTag("check_updates_button")
            ) {
                Text(
                    text = "Vérifier à nouveau",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
            }
        } else {
            Button(
                onClick = onCheckForUpdates,
                enabled = !isChecking && downloadState !is UpdateDownloadState.Downloading,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentPrimary,
                    contentColor = colors.onAccent
                ),
                contentPadding = PaddingValues(vertical = 15.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("check_updates_button")
            ) {
                if (isChecking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = colors.onAccent,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Recherche en cours…",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                } else {
                    Text(
                        text = "Rechercher une mise à jour",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        if (!state.hasBuiltInUpdateSource) {
            FrostedGlassSurface(
                shape = RoundedCornerShape(20.dp),
                fillColor = colors.glassCardFill,
                borderColor = colors.glassBorderSubtle
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Relier un canal de mise à jour",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Indiquez la source des mises à jour si vous utilisez une copie autonome.",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = colors.textSecondary
                    )
                    OutlinedTextField(
                        value = draftSource,
                        onValueChange = { raw ->
                            if (raw.length <= 200) {
                                draftSource = raw
                            }
                        },
                        label = { Text("Dépôt GitHub (ex. axelboka87-ship-it/Rappel)") },
                        placeholder = { Text("axelboka87-ship-it/Rappel") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                focusManager.clearFocus()
                                onSaveCustomUpdateSource(draftSource)
                            }
                        ),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accentPrimary,
                            unfocusedBorderColor = colors.glassBorder,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            focusedLabelColor = colors.accentPrimary,
                            unfocusedLabelColor = colors.textSecondary,
                            cursorColor = colors.accentPrimary,
                            focusedContainerColor = colors.glassCardFill,
                            unfocusedContainerColor = colors.glassCardFill
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("custom_update_source_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.customUpdateSource.isNotBlank() || draftSource.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    focusManager.clearFocus()
                                    draftSource = ""
                                    onSaveCustomUpdateSource("")
                                }
                            ) {
                                Text(
                                    text = "Effacer",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textSecondary
                                )
                            }
                        }
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                onSaveCustomUpdateSource(draftSource)
                            },
                            enabled = draftSource.isNotBlank() && !isChecking,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accentContainer,
                                contentColor = colors.accentPrimary
                            ),
                            contentPadding = PaddingValues(vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_update_source_button")
                        ) {
                            Text(
                                text = "Relier et vérifier",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun SettingsRelancesContent(
    state: RappelUiState,
    onSetRelanceInterval: (Int) -> Unit,
    onSetMaxRelanceCount: (Int) -> Unit,
    onSetDefaultAutoRelance: (Boolean) -> Unit,
    onSetMorningHour: (Int) -> Unit,
    onSetGentleNotifications: (Boolean) -> Unit,
    onSetUpcomingWindowHours: (Int) -> Unit,
    onSetUpcomingIntervalMinutes: (Int) -> Unit,
    onSaved: () -> Unit
) {
    val colors = rappelColors
    var intervalInput by remember(state.autoRelanceIntervalMinutes) {
        mutableStateOf(state.autoRelanceIntervalMinutes.toString())
    }
    var maxCountInput by remember(state.maxRelanceCount) {
        mutableStateOf(state.maxRelanceCount.toString())
    }
    var morningHourInput by remember(state.morningReminderHour) {
        mutableStateOf(state.morningReminderHour.toString())
    }
    var upcomingWindowInput by remember(state.upcomingReminderWindowHours) {
        mutableStateOf(state.upcomingReminderWindowHours.toString())
    }
    var upcomingIntervalInput by remember(state.upcomingReminderIntervalMinutes) {
        mutableStateOf(state.upcomingReminderIntervalMinutes.toString())
    }

    val parsedInterval = intervalInput.toIntOrNull()
    val intervalValid = parsedInterval != null &&
        parsedInterval in RappelPreferences.MIN_RELANCE_MINUTES..RappelPreferences.MAX_RELANCE_MINUTES

    val parsedMaxCount = maxCountInput.toIntOrNull()
    val maxCountValid = parsedMaxCount != null &&
        parsedMaxCount in RappelPreferences.MIN_RELANCE_COUNT..RappelPreferences.MAX_RELANCE_COUNT

    val parsedMorning = morningHourInput.toIntOrNull()
    val morningValid = parsedMorning != null && parsedMorning in 0..23

    val parsedUpcomingWindow = upcomingWindowInput.toIntOrNull()
    val upcomingWindowValid = !state.gentleNotificationsEnabled || (
        parsedUpcomingWindow != null &&
            parsedUpcomingWindow in RappelPreferences.MIN_UPCOMING_WINDOW_HOURS..RappelPreferences.MAX_UPCOMING_WINDOW_HOURS
        )

    val parsedUpcomingInterval = upcomingIntervalInput.toIntOrNull()
    val upcomingIntervalValid = !state.gentleNotificationsEnabled || (
        parsedUpcomingInterval != null &&
            parsedUpcomingInterval in RappelPreferences.MIN_UPCOMING_INTERVAL_MINUTES..RappelPreferences.MAX_UPCOMING_INTERVAL_MINUTES
        )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        FrostedGlassSurface(
            shape = RoundedCornerShape(18.dp),
            fillColor = colors.glassCardFill,
            borderColor = colors.glassBorderSubtle
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Relancer par défaut",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = state.defaultAutoRelanceEnabled,
                        onCheckedChange = onSetDefaultAutoRelance,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onAccent,
                            checkedTrackColor = colors.accentPrimary,
                            uncheckedThumbColor = colors.textSecondary,
                            uncheckedTrackColor = colors.glassPillFill
                        )
                    )
                }
                SettingExampleHint("Ex. Si une tâche prévue à 14h00 est manquée, Rappel sonne de nouveau automatiquement.")
            }
        }

        FrostedGlassSurface(
            shape = RoundedCornerShape(18.dp),
            fillColor = colors.glassCardFill,
            borderColor = colors.glassBorderSubtle
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Rappels préventifs & résumé du matin",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = state.gentleNotificationsEnabled,
                        onCheckedChange = onSetGentleNotifications,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.onAccent,
                            checkedTrackColor = colors.accentPrimary,
                            uncheckedThumbColor = colors.textSecondary,
                            uncheckedTrackColor = colors.glassPillFill
                        ),
                        modifier = Modifier.testTag("gentle_notifications_switch")
                    )
                }
                SettingExampleHint("Ex. À 09h10 : « 2 rappels aujourd'hui », puis un avis discret avant chaque heure prévue.")
            }
        }

        if (state.gentleNotificationsEnabled) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Fenêtre des pré-rappels",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                OutlinedTextField(
                    value = upcomingWindowInput,
                    onValueChange = { raw ->
                        upcomingWindowInput = raw.filter { it.isDigit() }.take(2)
                    },
                    label = { Text("Commencer avant l'échéance (2 à 48 h)") },
                    suffix = { Text("h avant", color = colors.textSecondary) },
                    isError = !upcomingWindowValid,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accentPrimary,
                        unfocusedBorderColor = colors.glassBorder,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedLabelColor = colors.accentPrimary,
                        unfocusedLabelColor = colors.textSecondary,
                        cursorColor = colors.accentPrimary,
                        focusedContainerColor = colors.glassCardFill,
                        unfocusedContainerColor = colors.glassCardFill
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upcoming_window_hours_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(2, 6, 12, 24, 48).forEach { hours ->
                        QuickValueChip(
                            label = "${hours}h",
                            selected = upcomingWindowInput == hours.toString(),
                            onClick = { upcomingWindowInput = hours.toString() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                SettingExampleHint("Ex. Réglé sur 6 h pour un rappel à 18h00 → les avis démarrent à 12h00.")
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Fréquence des pré-rappels",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                OutlinedTextField(
                    value = upcomingIntervalInput,
                    onValueChange = { raw ->
                        upcomingIntervalInput = raw.filter { it.isDigit() }.take(3)
                    },
                    label = { Text("Répéter toutes les (5 à 240 min)") },
                    suffix = { Text("min", color = colors.textSecondary) },
                    isError = !upcomingIntervalValid,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accentPrimary,
                        unfocusedBorderColor = colors.glassBorder,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedLabelColor = colors.accentPrimary,
                        unfocusedLabelColor = colors.textSecondary,
                        cursorColor = colors.accentPrimary,
                        focusedContainerColor = colors.glassCardFill,
                        unfocusedContainerColor = colors.glassCardFill
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upcoming_interval_minutes_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        15 to "15 min",
                        30 to "30 min",
                        60 to "1 h",
                        120 to "2 h"
                    ).forEach { (mins, label) ->
                        QuickValueChip(
                            label = label,
                            selected = upcomingIntervalInput == mins.toString(),
                            onClick = { upcomingIntervalInput = mins.toString() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                SettingExampleHint("Ex. Réglé sur 30 min avant 18h00 → avis à 17h00 puis 17h30.")
            }
        }

        // Intervalle personnalisé libre
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Intervalle entre relances",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
            OutlinedTextField(
                value = intervalInput,
                onValueChange = { raw ->
                    intervalInput = raw.filter { it.isDigit() }.take(4)
                },
                label = { Text("Saisir un délai (1 à 1440 min)") },
                suffix = { Text("min", color = colors.textSecondary) },
                isError = !intervalValid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentPrimary,
                    unfocusedBorderColor = colors.glassBorder,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedLabelColor = colors.accentPrimary,
                    unfocusedLabelColor = colors.textSecondary,
                    cursorColor = colors.accentPrimary,
                    focusedContainerColor = colors.glassCardFill,
                    unfocusedContainerColor = colors.glassCardFill
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("relance_interval_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(10, 15, 30, 60).forEach { preset ->
                    QuickValueChip(
                        label = "$preset min",
                        selected = intervalInput == preset.toString(),
                        onClick = { intervalInput = preset.toString() },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            SettingExampleHint("Ex. Réglé sur 30 min → une alarme manquée à 10h00 relance à 10h30.")
        }

        // Nombre maximal de relances personnalisé
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Nombre maximal de relances",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
            OutlinedTextField(
                value = maxCountInput,
                onValueChange = { raw ->
                    maxCountInput = raw.filter { it.isDigit() }.take(2)
                },
                label = { Text("Saisir un nombre (1 à 99)") },
                suffix = { Text("fois", color = colors.textSecondary) },
                isError = !maxCountValid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentPrimary,
                    unfocusedBorderColor = colors.glassBorder,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedLabelColor = colors.accentPrimary,
                    unfocusedLabelColor = colors.textSecondary,
                    cursorColor = colors.accentPrimary,
                    focusedContainerColor = colors.glassCardFill,
                    unfocusedContainerColor = colors.glassCardFill
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("relance_max_count_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(5, 12, 24, 50).forEach { preset ->
                    QuickValueChip(
                        label = "$preset×",
                        selected = maxCountInput == preset.toString(),
                        onClick = { maxCountInput = preset.toString() },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            SettingExampleHint("Ex. 12× toutes les 30 min = relances actives pendant 6 h au maximum.")
        }

        // Heure personnalisée pour "Demain"
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Heure par défaut pour « Demain »",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
            OutlinedTextField(
                value = morningHourInput,
                onValueChange = { raw ->
                    morningHourInput = raw.filter { it.isDigit() }.take(2)
                },
                label = { Text("Heure du matin (0 à 23 h)") },
                suffix = { Text("h 00", color = colors.textSecondary) },
                isError = !morningValid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accentPrimary,
                    unfocusedBorderColor = colors.glassBorder,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedLabelColor = colors.accentPrimary,
                    unfocusedLabelColor = colors.textSecondary,
                    cursorColor = colors.accentPrimary,
                    focusedContainerColor = colors.glassCardFill,
                    unfocusedContainerColor = colors.glassCardFill
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("morning_hour_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(7, 8, 9, 10).forEach { hour ->
                    QuickValueChip(
                        label = String.format(Locale.FRENCH, "%02d:00", hour),
                        selected = morningHourInput == hour.toString(),
                        onClick = { morningHourInput = hour.toString() },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            SettingExampleHint("Ex. Réglé sur 09:00 → « Demain » planifie à 09h00 et le résumé du jour arrive vers 09h10.")
        }

        Button(
            onClick = {
                if (parsedInterval != null && intervalValid) {
                    onSetRelanceInterval(parsedInterval)
                }
                if (parsedMaxCount != null && maxCountValid) {
                    onSetMaxRelanceCount(parsedMaxCount)
                }
                if (parsedMorning != null && morningValid) {
                    onSetMorningHour(parsedMorning)
                }
                if (state.gentleNotificationsEnabled) {
                    if (parsedUpcomingWindow != null && upcomingWindowValid) {
                        onSetUpcomingWindowHours(parsedUpcomingWindow)
                    }
                    if (parsedUpcomingInterval != null && upcomingIntervalValid) {
                        onSetUpcomingIntervalMinutes(parsedUpcomingInterval)
                    }
                }
                onSaved()
            },
            enabled = intervalValid && maxCountValid && morningValid && upcomingWindowValid && upcomingIntervalValid,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accentPrimary,
                contentColor = colors.onAccent
            ),
            contentPadding = PaddingValues(vertical = 15.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("save_relance_prefs_button")
        ) {
            Text(
                text = "Enregistrer mes préférences",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun SettingExampleHint(example: String) {
    val colors = rappelColors
    Text(
        text = example,
        style = MaterialTheme.typography.bodyMedium.copy(
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        ),
        color = colors.accentPrimary.copy(alpha = 0.90f),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun SettingsCategoryRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlightSubtitle: Boolean = false,
    warningSubtitle: Boolean = false
) {
    val colors = rappelColors
    val fill = when {
        highlightSubtitle -> colors.accentContainer
        warningSubtitle -> colors.overdueContainer
        else -> colors.glassCardFill
    }
    val border = when {
        highlightSubtitle -> colors.accentPrimary.copy(alpha = 0.55f)
        warningSubtitle -> colors.overdueAmber.copy(alpha = 0.45f)
        else -> colors.glassBorderSubtle
    }
    val iconContainer = when {
        highlightSubtitle -> colors.accentPrimary
        warningSubtitle -> colors.overdueAmber.copy(alpha = 0.18f)
        else -> colors.accentContainer
    }
    val iconTint = when {
        highlightSubtitle -> colors.onAccent
        warningSubtitle -> colors.overdueAmber
        else -> colors.accentPrimary
    }
    val subColor = when {
        highlightSubtitle -> colors.accentPrimary
        warningSubtitle -> colors.overdueAmber
        else -> colors.textSecondary
    }
    FrostedGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        fillColor = fill,
        borderColor = border
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(iconContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                    color = colors.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        fontWeight = if (highlightSubtitle || warningSubtitle) FontWeight.SemiBold else FontWeight.Normal
                    ),
                    color = subColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = if (highlightSubtitle) colors.accentPrimary else colors.textMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun SystemCompactPill(
    icon: ImageVector,
    title: String,
    statusText: String,
    isHealthy: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rappelColors
    FrostedGlassSurface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        fillColor = if (isHealthy) colors.glassCardFill else colors.overdueContainer,
        borderColor = if (isHealthy) colors.glassBorderSubtle else colors.overdueAmber.copy(alpha = 0.45f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isHealthy) colors.accentPrimary else colors.overdueAmber,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    color = if (isHealthy) colors.accentPrimary else colors.overdueAmber,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun QuickValueChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rappelColors
    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (selected) colors.accentContainer else colors.glassPillFill,
        border = BorderStroke(1.dp, if (selected) colors.accentPrimary else colors.glassBorderSubtle)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) colors.accentPrimary else colors.textSecondary
            )
        }
    }
}

private val backgroundThumbnailCache = LruCache<Int, ImageBitmap>(14)

@Volatile
private var cachedAppBadgeBitmap: ImageBitmap? = null

private fun loadCachedAppBadgeBitmap(context: Context): ImageBitmap? {
    cachedAppBadgeBitmap?.let { return it }
    val options = BitmapFactory.Options().apply {
        inSampleSize = 4
    }
    val bitmap = runCatching {
        BitmapFactory.decodeResource(context.resources, com.example.R.drawable.ic_launcher_user_art, options)
    }.getOrNull() ?: return null
    val image = bitmap.asImageBitmap()
    cachedAppBadgeBitmap = image
    return image
}

private fun loadDownsampledThumbnail(context: Context, resId: Int): ImageBitmap? {
    backgroundThumbnailCache.get(resId)?.let { return it }
    val options = BitmapFactory.Options().apply {
        inSampleSize = 8
        inPreferredConfig = Bitmap.Config.RGB_565
        inDither = true
    }
    val bitmap = runCatching {
        BitmapFactory.decodeResource(context.resources, resId, options)
    }.getOrNull() ?: return null
    val imageBitmap = bitmap.asImageBitmap()
    backgroundThumbnailCache.put(resId, imageBitmap)
    return imageBitmap
}

@Composable
private fun BackgroundPreviewCard(
    background: AppBackground,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rappelColors
    val context = LocalContext.current
    val thumbnail by produceState<ImageBitmap?>(
        initialValue = backgroundThumbnailCache.get(background.crispResId),
        key1 = background.crispResId
    ) {
        if (value == null) {
            value = withContext(Dispatchers.IO) {
                loadDownsampledThumbnail(context.applicationContext, background.crispResId)
            }
        }
    }
    val bottomScrim = remember(colors.bgDeep) {
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            1.0f to colors.bgDeep.copy(alpha = 0.78f)
        )
    }

    Column(
        modifier = modifier
            .width(84.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(width = 84.dp, height = 114.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.bgDeep)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) colors.accentPrimary else colors.glassBorder,
                    shape = RoundedCornerShape(18.dp)
                )
        ) {
            val loaded = thumbnail
            if (loaded != null) {
                Image(
                    bitmap = loaded,
                    contentDescription = background.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bottomScrim)
            )
            if (background.isNew) {
                Surface(
                    shape = CircleShape,
                    color = colors.accentPrimary,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = "NOUVEAU",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp
                        ),
                        color = colors.onAccent,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(colors.accentPrimary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Sélectionné",
                        tint = colors.onAccent,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            Text(
                text = background.label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 11.sp
                ),
                color = if (selected) colors.accentPrimary else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 6.dp, vertical = 8.dp)
            )
        }
    }
}
