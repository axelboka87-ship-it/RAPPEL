package com.example.ui.sheets

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.model.TaskEntity
import com.example.domain.FrenchDateFormatter
import com.example.domain.RecurrenceEngine
import com.example.ui.components.FrostedGlassSurface
import com.example.ui.theme.rappelColors
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnoozeSheet(
    task: TaskEntity,
    morningHour: Int,
    onDismiss: () -> Unit,
    onSnoozeMinutes: (Int) -> Unit,
    onSnoozeTomorrow: () -> Unit,
    onMarkDone: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = rappelColors

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "REPORTER LE RAPPEL",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
            Text(
                text = task.title,
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary
            )

            Spacer(modifier = Modifier.height(4.dp))

            SnoozeOptionRow(
                icon = Icons.Outlined.Schedule,
                title = "Dans 15 minutes",
                subtitle = "Rappel rapide un peu plus tard",
                onClick = { onSnoozeMinutes(15) },
                modifier = Modifier.testTag("snooze_15m_option")
            )
            SnoozeOptionRow(
                icon = Icons.Outlined.Schedule,
                title = "Dans 1 heure",
                subtitle = "Laisse le temps de terminer en cours",
                onClick = { onSnoozeMinutes(60) },
                modifier = Modifier.testTag("snooze_1h_option")
            )
            SnoozeOptionRow(
                icon = Icons.Outlined.WbTwilight,
                title = "Demain matin (${String.format(Locale.FRENCH, "%02d:00", morningHour)})",
                subtitle = "Planifié au réveil demain",
                onClick = onSnoozeTomorrow,
                modifier = Modifier.testTag("snooze_tomorrow_option")
            )

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = onMarkDone,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentPrimary,
                    contentColor = colors.onAccent
                ),
                contentPadding = PaddingValues(vertical = 15.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("snooze_mark_done_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Marquer comme faite",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RescheduleCompletedSheet(
    task: TaskEntity,
    morningHour: Int,
    onDismiss: () -> Unit,
    onConfirmReschedule: (Long) -> Unit,
    onDelete: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val colors = rappelColors
    val initialMillis = remember(task.id) {
        Calendar.getInstance().apply {
            add(Calendar.HOUR_OF_DAY, 1)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    var selectedDueAtMillis by remember(task.id) { mutableLongStateOf(initialMillis) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "TÂCHE ACCOMPLIE",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("completed_sheet_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Supprimer la tâche",
                        tint = colors.dangerCoral
                    )
                }
            }

            // Raccourcis rapides de reconduction
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RescheduleQuickChip(
                    label = "Dans 1 h",
                    onClick = {
                        selectedDueAtMillis = Calendar.getInstance().apply {
                            add(Calendar.HOUR_OF_DAY, 1)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }.timeInMillis
                    },
                    modifier = Modifier.weight(1f)
                )
                RescheduleQuickChip(
                    label = "Ce soir 19h",
                    onClick = {
                        val now = System.currentTimeMillis()
                        selectedDueAtMillis = Calendar.getInstance().apply {
                            timeInMillis = now
                            set(Calendar.HOUR_OF_DAY, 19)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                            if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
                        }.timeInMillis
                    },
                    modifier = Modifier.weight(1f)
                )
                RescheduleQuickChip(
                    label = "Demain ${morningHour}h",
                    onClick = {
                        selectedDueAtMillis = RecurrenceEngine.computeTomorrowMorningMillis(morningHour)
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // Sélecteurs Date et Heure ultérieures
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ReschedulePickerBox(
                    icon = Icons.Outlined.CalendarToday,
                    label = "Nouvelle date",
                    value = FrenchDateFormatter.formatFullDate(selectedDueAtMillis),
                    onClick = { showDatePicker = true },
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("reschedule_pick_date")
                )
                ReschedulePickerBox(
                    icon = Icons.Outlined.Schedule,
                    label = "Nouvelle heure",
                    value = FrenchDateFormatter.formatSystemClockTime(context, selectedDueAtMillis),
                    onClick = { showTimePicker = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reschedule_pick_time")
                )
            }

            Button(
                onClick = { onConfirmReschedule(selectedDueAtMillis) },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentPrimary,
                    contentColor = colors.onAccent
                ),
                contentPadding = PaddingValues(vertical = 15.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("confirm_reschedule_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.EventRepeat,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Reconduire à cette date",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    if (showDatePicker) {
        val localCal = Calendar.getInstance().apply { timeInMillis = selectedDueAtMillis }
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                localCal.get(Calendar.YEAR),
                localCal.get(Calendar.MONTH),
                localCal.get(Calendar.DAY_OF_MONTH)
            )
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = utcCal.timeInMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            colors = DatePickerDefaults.colors(containerColor = colors.bgElevated),
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { selectedUtc ->
                            val pickedUtc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = selectedUtc
                            }
                            selectedDueAtMillis = Calendar.getInstance().apply {
                                timeInMillis = selectedDueAtMillis
                                set(Calendar.DAY_OF_MONTH, 1)
                                set(Calendar.YEAR, pickedUtc.get(Calendar.YEAR))
                                set(Calendar.MONTH, pickedUtc.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, pickedUtc.get(Calendar.DAY_OF_MONTH))
                            }.timeInMillis
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Valider", color = colors.accentPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Annuler", color = colors.textSecondary)
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                colors = DatePickerDefaults.colors(
                    containerColor = colors.bgElevated,
                    titleContentColor = colors.textPrimary,
                    headlineContentColor = colors.textPrimary,
                    weekdayContentColor = colors.textSecondary,
                    subheadContentColor = colors.textSecondary,
                    dayContentColor = colors.textPrimary,
                    selectedDayContainerColor = colors.accentPrimary,
                    selectedDayContentColor = colors.onAccent,
                    todayDateBorderColor = colors.accentPrimary,
                    todayContentColor = colors.accentPrimary
                )
            )
        }
    }

    if (showTimePicker) {
        val cal = Calendar.getInstance().apply { timeInMillis = selectedDueAtMillis }
        val timePickerState = rememberTimePickerState(
            initialHour = cal.get(Calendar.HOUR_OF_DAY),
            initialMinute = cal.get(Calendar.MINUTE),
            is24Hour = DateFormat.is24HourFormat(context)
        )
        Dialog(onDismissRequest = { showTimePicker = false }) {
            FrostedGlassSurface(
                shape = RoundedCornerShape(26.dp),
                fillColor = colors.bgBase,
                borderColor = colors.glassBorder
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Choisir l'heure",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    TimePicker(
                        state = timePickerState,
                        colors = TimePickerDefaults.colors(
                            clockDialColor = colors.bgElevated,
                            selectorColor = colors.accentPrimary,
                            clockDialSelectedContentColor = colors.onAccent,
                            clockDialUnselectedContentColor = colors.textPrimary,
                            timeSelectorSelectedContainerColor = colors.accentContainer,
                            timeSelectorUnselectedContainerColor = colors.bgElevated,
                            timeSelectorSelectedContentColor = colors.accentPrimary,
                            timeSelectorUnselectedContentColor = colors.textPrimary
                        )
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showTimePicker = false }) {
                            Text("Annuler", color = colors.textSecondary)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(
                            onClick = {
                                selectedDueAtMillis = Calendar.getInstance().apply {
                                    timeInMillis = selectedDueAtMillis
                                    set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                                    set(Calendar.MINUTE, timePickerState.minute)
                                    set(Calendar.SECOND, 0)
                                    set(Calendar.MILLISECOND, 0)
                                }.timeInMillis
                                showTimePicker = false
                            }
                        ) {
                            Text("Valider", color = colors.accentPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SnoozeOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rappelColors
    FrostedGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        fillColor = colors.glassCardFill,
        borderColor = colors.glassBorderSubtle
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accentPrimary,
                modifier = Modifier.size(22.dp)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun RescheduleQuickChip(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rappelColors
    Surface(
        modifier = modifier
            .height(42.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = colors.glassPillFill,
        border = BorderStroke(1.dp, colors.glassBorderSubtle)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = colors.textPrimary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ReschedulePickerBox(
    icon: ImageVector,
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rappelColors
    FrostedGlassSurface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        fillColor = colors.glassCardFill,
        borderColor = colors.glassBorderSubtle
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accentPrimary,
                modifier = Modifier.size(18.dp)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary
                )
            }
        }
    }
}
