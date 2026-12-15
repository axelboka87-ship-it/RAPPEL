package com.example.ui.sheets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.RecurrenceKind
import com.example.data.model.TaskAlarmSlot
import com.example.data.model.TaskType
import com.example.domain.FrenchDateFormatter
import com.example.domain.RecurrenceEngine
import com.example.ui.TaskEditorState
import com.example.ui.components.FrostedGlassSurface
import com.example.ui.theme.rappelColors
import java.util.Calendar
import java.util.TimeZone

private val SUGGESTED_TAGS = listOf("Personnel", "Travail", "Études", "Santé", "Maison")
private val DAY_LETTERS = listOf("L", "M", "M", "J", "V", "S", "D")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TaskEditorSheet(
    editor: TaskEditorState,
    morningHour: Int,
    onDismiss: () -> Unit,
    onUpdate: ((TaskEditorState) -> TaskEditorState) -> Unit,
    onSave: (String) -> Unit,
    onDelete: (Long) -> Unit,
    onQuickSnoozeMinutes: (Int, String) -> Unit,
    onQuickSnoozeTomorrow: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = rappelColors
    var titleDraft by remember(editor.editingTaskId, editor.createdAtMillis) {
        mutableStateOf(editor.title)
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDeadlinePicker by remember { mutableStateOf(false) }
    val hasOptionalFields = editor.tagLabel != null || editor.deadlineAtMillis != null
    var showOptionalFields by remember(editor.editingTaskId, editor.createdAtMillis) {
        mutableStateOf(hasOptionalFields)
    }
    LaunchedEffect(hasOptionalFields) {
        if (hasOptionalFields) showOptionalFields = true
    }
    // null = fermé, -1 = ajout d'une nouvelle heure, >= 0 = modification du créneau à cet index
    var editingTimeIndex by remember { mutableStateOf<Int?>(null) }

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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Titre de la feuille + bouton suppression en édition
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        editor.editingTaskId == null -> "Nouveau rappel"
                        editor.isCompleted -> "Reconduire ou modifier"
                        else -> "Modifier le rappel"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
                if (editor.editingTaskId != null) {
                    IconButton(
                        onClick = { onDelete(editor.editingTaskId) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("delete_task_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Supprimer la tâche",
                            tint = colors.dangerCoral
                        )
                    }
                }
            }

            // Saisie du libellé (état local synchrone pour éviter toute désynchronisation clavier)
            OutlinedTextField(
                value = titleDraft,
                onValueChange = { value ->
                    titleDraft = value
                    if (editor.titleError != null) {
                        onUpdate { it.copy(titleError = null) }
                    }
                },
                label = { Text("Qu'avez-vous à faire ?") },
                placeholder = { Text("Ex. Appeler le dentiste, Arroser les plantes...") },
                isError = editor.titleError != null,
                supportingText = editor.titleError?.let { err -> { Text(err, color = colors.dangerCoral) } },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences
                ),
                singleLine = false,
                maxLines = 3,
                shape = RoundedCornerShape(18.dp),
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
                    .testTag("task_title_input")
            )

            // Choix du type : Ponctuelle vs Répétitive
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Type",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TypeChoiceChip(
                        label = "Ponctuelle",
                        icon = Icons.Outlined.Schedule,
                        selected = editor.taskType == TaskType.ONE_TIME,
                        onClick = {
                            onUpdate { current ->
                                val firstMinute = current.selectedTimesMinutes.firstOrNull()
                                    ?: TaskAlarmSlot.fromHourMinute(current.recurrenceHour, current.recurrenceMinute)
                                val syncedDue = RecurrenceEngine.combineDateWithMinuteOfDay(
                                    dateMillis = current.dueAtMillis,
                                    minuteOfDay = firstMinute
                                )
                                current.copy(
                                    taskType = TaskType.ONE_TIME,
                                    dueAtMillis = syncedDue,
                                    recurrenceHour = firstMinute / 60,
                                    recurrenceMinute = firstMinute % 60
                                )
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("type_one_time")
                    )
                    TypeChoiceChip(
                        label = "Répétitive",
                        icon = Icons.Outlined.Repeat,
                        selected = editor.taskType == TaskType.RECURRING,
                        onClick = {
                            onUpdate { current ->
                                val cal = Calendar.getInstance().apply {
                                    timeInMillis = current.dueAtMillis
                                }
                                val firstMinute = current.selectedTimesMinutes.firstOrNull()
                                    ?: TaskAlarmSlot.fromHourMinute(
                                        cal.get(Calendar.HOUR_OF_DAY),
                                        cal.get(Calendar.MINUTE)
                                    )
                                current.copy(
                                    taskType = TaskType.RECURRING,
                                    recurrenceHour = firstMinute / 60,
                                    recurrenceMinute = firstMinute % 60,
                                    recurrenceMonthDay = cal.get(Calendar.DAY_OF_MONTH)
                                )
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("type_recurring")
                    )
                }
            }

            if (editor.taskType == TaskType.ONE_TIME) {
                // Raccourcis rapides d'échéance
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickPresetChip(
                        label = "Dans 1 h",
                        onClick = {
                            val cal = Calendar.getInstance().apply {
                                timeInMillis = System.currentTimeMillis()
                                add(Calendar.HOUR_OF_DAY, 1)
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                            }
                            val target = cal.timeInMillis
                            val presetMin = TaskAlarmSlot.fromHourMinute(
                                cal.get(Calendar.HOUR_OF_DAY),
                                cal.get(Calendar.MINUTE)
                            )
                            onUpdate { current ->
                                val mergedTimes = (listOf(presetMin) + current.selectedTimesMinutes.drop(1))
                                    .distinct()
                                    .sorted()
                                val first = mergedTimes.firstOrNull() ?: presetMin
                                current.copy(
                                    dueAtMillis = RecurrenceEngine.combineDateWithMinuteOfDay(target, first),
                                    selectedTimesMinutes = mergedTimes,
                                    recurrenceHour = first / 60,
                                    recurrenceMinute = first % 60
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    QuickPresetChip(
                        label = "Ce soir 19h",
                        onClick = {
                            val now = System.currentTimeMillis()
                            val cal = Calendar.getInstance().apply {
                                timeInMillis = now
                                set(Calendar.HOUR_OF_DAY, 19)
                                set(Calendar.MINUTE, 0)
                                set(Calendar.SECOND, 0)
                                set(Calendar.MILLISECOND, 0)
                                if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
                            }
                            val target = cal.timeInMillis
                            val presetMin = TaskAlarmSlot.fromHourMinute(19, 0)
                            onUpdate { current ->
                                val mergedTimes = (listOf(presetMin) + current.selectedTimesMinutes.drop(1))
                                    .distinct()
                                    .sorted()
                                val first = mergedTimes.firstOrNull() ?: presetMin
                                current.copy(
                                    dueAtMillis = RecurrenceEngine.combineDateWithMinuteOfDay(target, first),
                                    selectedTimesMinutes = mergedTimes,
                                    recurrenceHour = first / 60,
                                    recurrenceMinute = first % 60
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    QuickPresetChip(
                        label = "Demain ${morningHour}h",
                        onClick = {
                            val target = RecurrenceEngine.computeTomorrowMorningMillis(morningHour)
                            val presetMin = TaskAlarmSlot.fromHourMinute(morningHour, 0)
                            onUpdate { current ->
                                val mergedTimes = (listOf(presetMin) + current.selectedTimesMinutes.drop(1))
                                    .distinct()
                                    .sorted()
                                val first = mergedTimes.firstOrNull() ?: presetMin
                                current.copy(
                                    dueAtMillis = RecurrenceEngine.combineDateWithMinuteOfDay(target, first),
                                    selectedTimesMinutes = mergedTimes,
                                    recurrenceHour = first / 60,
                                    recurrenceMinute = first % 60
                                )
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                // Sélecteur de date
                PickerGlassButton(
                    icon = Icons.Outlined.CalendarToday,
                    label = "Date",
                    value = FrenchDateFormatter.formatFullDate(editor.dueAtMillis),
                    onClick = { showDatePicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pick_date_button")
                )

                // Relance automatique si ignorée
                FrostedGlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    fillColor = colors.glassCardFill,
                    borderColor = colors.glassBorderSubtle
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsActive,
                                contentDescription = null,
                                tint = colors.accentPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Relancer si ignorée",
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "Renvoie le rappel jusqu'à validation",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary
                                )
                            }
                        }
                        Switch(
                            checked = editor.autoRelanceEnabled,
                            onCheckedChange = { checked ->
                                onUpdate { it.copy(autoRelanceEnabled = checked) }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.onAccent,
                                checkedTrackColor = colors.accentPrimary,
                                uncheckedThumbColor = colors.textSecondary,
                                uncheckedTrackColor = colors.glassPillFill
                            ),
                            modifier = Modifier.testTag("auto_relance_switch")
                        )
                    }
                }

                // Options rapides de snooze lors de l'édition d'une tâche existante
                if (editor.editingTaskId != null && !editor.isCompleted) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Reporter",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textSecondary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            QuickPresetChip(
                                label = "+15 min",
                                onClick = { onQuickSnoozeMinutes(15, titleDraft) },
                                modifier = Modifier.weight(1f)
                            )
                            QuickPresetChip(
                                label = "+1 h",
                                onClick = { onQuickSnoozeMinutes(60, titleDraft) },
                                modifier = Modifier.weight(1f)
                            )
                            QuickPresetChip(
                                label = "Demain",
                                onClick = { onQuickSnoozeTomorrow(titleDraft) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            } else {
                // Mode Répétitive
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RecurrenceKindChip(
                            label = "Tous les X j",
                            selected = editor.recurrenceKind == RecurrenceKind.EVERY_X_DAYS,
                            onClick = {
                                onUpdate { it.copy(recurrenceKind = RecurrenceKind.EVERY_X_DAYS) }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("rec_every_x_days")
                        )
                        RecurrenceKindChip(
                            label = "Jours",
                            selected = editor.recurrenceKind == RecurrenceKind.WEEKDAYS,
                            onClick = {
                                onUpdate { it.copy(recurrenceKind = RecurrenceKind.WEEKDAYS) }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("rec_weekdays")
                        )
                        RecurrenceKindChip(
                            label = "Chaque mois",
                            selected = editor.recurrenceKind == RecurrenceKind.MONTHLY,
                            onClick = {
                                onUpdate { it.copy(recurrenceKind = RecurrenceKind.MONTHLY) }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("rec_monthly")
                        )
                    }

                    when (editor.recurrenceKind) {
                        RecurrenceKind.EVERY_X_DAYS -> {
                            FrostedGlassSurface(
                                shape = RoundedCornerShape(18.dp),
                                fillColor = colors.glassCardFill,
                                borderColor = colors.glassBorderSubtle
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (editor.recurrenceIntervalDays == 1) {
                                            "Tous les jours"
                                        } else {
                                            "Tous les ${editor.recurrenceIntervalDays} jours"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        StepperCircleButton(
                                            icon = Icons.Rounded.Remove,
                                            description = "Réduire l'intervalle",
                                            onClick = {
                                                onUpdate {
                                                    it.copy(
                                                        recurrenceIntervalDays =
                                                            (it.recurrenceIntervalDays - 1).coerceAtLeast(1)
                                                    )
                                                }
                                            }
                                        )
                                        StepperCircleButton(
                                            icon = Icons.Rounded.Add,
                                            description = "Augmenter l'intervalle",
                                            onClick = {
                                                onUpdate {
                                                    it.copy(
                                                        recurrenceIntervalDays =
                                                            (it.recurrenceIntervalDays + 1).coerceAtMost(365)
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        RecurrenceKind.WEEKDAYS -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                DAY_LETTERS.forEachIndexed { index, letter ->
                                    val selected = RecurrenceEngine.isDaySelected(
                                        editor.recurrenceWeekdaysMask,
                                        index
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) colors.accentPrimary else colors.glassPillFill)
                                            .clickable {
                                                onUpdate {
                                                    it.copy(
                                                        recurrenceWeekdaysMask = RecurrenceEngine.toggleDay(
                                                            it.recurrenceWeekdaysMask,
                                                            index
                                                        ),
                                                        titleError = null
                                                    )
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = letter,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) colors.onAccent else colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }

                        RecurrenceKind.MONTHLY -> {
                            FrostedGlassSurface(
                                shape = RoundedCornerShape(18.dp),
                                fillColor = colors.glassCardFill,
                                borderColor = colors.glassBorderSubtle
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (editor.recurrenceMonthDay == 1) {
                                            "Le 1er de chaque mois"
                                        } else {
                                            "Le ${editor.recurrenceMonthDay} de chaque mois"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        StepperCircleButton(
                                            icon = Icons.Rounded.Remove,
                                            description = "Jour précédent",
                                            onClick = {
                                                onUpdate {
                                                    it.copy(
                                                        recurrenceMonthDay =
                                                            (it.recurrenceMonthDay - 1).coerceAtLeast(1)
                                                    )
                                                }
                                            }
                                        )
                                        StepperCircleButton(
                                            icon = Icons.Rounded.Add,
                                            description = "Jour suivant",
                                            onClick = {
                                                onUpdate {
                                                    it.copy(
                                                        recurrenceMonthDay =
                                                            (it.recurrenceMonthDay + 1).coerceAtMost(31)
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                }
            }

            // Heures d'alarme multiples (Ponctuelle ou Répétitive)
            MultiAlarmTimesSection(
                timesMinutes = editor.selectedTimesMinutes,
                onEditTimeAt = { index -> editingTimeIndex = index },
                onRemoveTimeAt = { index ->
                    onUpdate { current ->
                        if (current.selectedTimesMinutes.size <= 1) return@onUpdate current
                        val remaining = current.selectedTimesMinutes.filterIndexed { i, _ -> i != index }
                        val first = remaining.first()
                        val updatedDue = RecurrenceEngine.combineDateWithMinuteOfDay(
                            current.dueAtMillis,
                            first
                        )
                        current.copy(
                            selectedTimesMinutes = remaining,
                            dueAtMillis = updatedDue,
                            recurrenceHour = first / 60,
                            recurrenceMinute = first % 60
                        )
                    }
                },
                onAddTime = { editingTimeIndex = -1 }
            )

            // Options secondaires pliables : catégorie et date limite
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { showOptionalFields = !showOptionalFields }
                    .testTag("toggle_optional_fields_button"),
                shape = RoundedCornerShape(16.dp),
                color = colors.glassPillFill,
                border = BorderStroke(1.dp, colors.glassBorderSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val summaryParts = buildList {
                        editor.tagLabel?.let { add(it) }
                        editor.deadlineAtMillis?.let { add("Limite : ${FrenchDateFormatter.formatShortDate(it)}") }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Options (catégorie, date limite)",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textPrimary
                        )
                        if (summaryParts.isNotEmpty() && !showOptionalFields) {
                            Text(
                                text = summaryParts.joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.accentPrimary
                            )
                        }
                    }
                    Icon(
                        imageVector = if (showOptionalFields) {
                            Icons.Outlined.KeyboardArrowUp
                        } else {
                            Icons.Outlined.KeyboardArrowDown
                        },
                        contentDescription = if (showOptionalFields) "Masquer les options" else "Afficher les options",
                        tint = colors.textSecondary
                    )
                }
            }

            AnimatedVisibility(visible = showOptionalFields) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Catégorie",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textSecondary
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SUGGESTED_TAGS.forEach { tag ->
                                val selected = editor.tagLabel.equals(tag, ignoreCase = true)
                                Surface(
                                    modifier = Modifier
                                        .height(40.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            onUpdate {
                                                it.copy(tagLabel = if (selected) null else tag)
                                            }
                                        }
                                        .testTag("tag_chip_${tag.lowercase()}"),
                                    shape = CircleShape,
                                    color = if (selected) colors.accentContainer else colors.glassPillFill,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) colors.accentPrimary else colors.glassBorderSubtle
                                    )
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = tag,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) colors.accentPrimary else colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    FrostedGlassSurface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { showDeadlinePicker = true }
                            .testTag("pick_deadline_button"),
                        shape = RoundedCornerShape(18.dp),
                        fillColor = if (editor.deadlineAtMillis != null) colors.accentContainer else colors.glassCardFill,
                        borderColor = if (editor.deadlineAtMillis != null) {
                            colors.accentPrimary.copy(alpha = 0.55f)
                        } else {
                            colors.glassBorderSubtle
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Flag,
                                contentDescription = null,
                                tint = if (editor.deadlineAtMillis != null) colors.accentPrimary else colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Date limite",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                                Text(
                                    text = editor.deadlineAtMillis?.let {
                                        FrenchDateFormatter.formatFullDate(it)
                                    } ?: "Aucune — toucher pour définir",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (editor.deadlineAtMillis != null) colors.accentPrimary else colors.textPrimary
                                )
                            }
                            if (editor.deadlineAtMillis != null) {
                                IconButton(
                                    onClick = { onUpdate { it.copy(deadlineAtMillis = null) } },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("clear_deadline_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Retirer le dernier jour",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Bouton capsule principal de sauvegarde
            Button(
                onClick = { onSave(titleDraft) },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accentPrimary,
                    contentColor = colors.onAccent
                ),
                contentPadding = PaddingValues(vertical = 16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("save_task_button")
            ) {
                Text(
                    text = when {
                        editor.editingTaskId == null -> "Planifier le rappel"
                        editor.isCompleted -> "Reconduire le rappel"
                        else -> "Enregistrer"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }

    if (showDatePicker) {
        val localCal = Calendar.getInstance().apply { timeInMillis = editor.dueAtMillis }
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                localCal.get(Calendar.YEAR),
                localCal.get(Calendar.MONTH),
                localCal.get(Calendar.DAY_OF_MONTH)
            )
        }
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = utcCal.timeInMillis
        )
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
                            val merged = Calendar.getInstance().apply {
                                timeInMillis = editor.dueAtMillis
                                set(Calendar.DAY_OF_MONTH, 1)
                                set(Calendar.YEAR, pickedUtc.get(Calendar.YEAR))
                                set(Calendar.MONTH, pickedUtc.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, pickedUtc.get(Calendar.DAY_OF_MONTH))
                            }
                            onUpdate { it.copy(dueAtMillis = merged.timeInMillis) }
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

    if (showDeadlinePicker) {
        val anchorMillis = editor.deadlineAtMillis ?: editor.dueAtMillis
        val localCal = Calendar.getInstance().apply { timeInMillis = anchorMillis }
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                localCal.get(Calendar.YEAR),
                localCal.get(Calendar.MONTH),
                localCal.get(Calendar.DAY_OF_MONTH)
            )
        }
        val deadlinePickerState = rememberDatePickerState(
            initialSelectedDateMillis = utcCal.timeInMillis
        )
        DatePickerDialog(
            onDismissRequest = { showDeadlinePicker = false },
            colors = DatePickerDefaults.colors(containerColor = colors.bgElevated),
            confirmButton = {
                TextButton(
                    onClick = {
                        deadlinePickerState.selectedDateMillis?.let { selectedUtc ->
                            val pickedUtc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = selectedUtc
                            }
                            val localDay = Calendar.getInstance().apply {
                                timeInMillis = System.currentTimeMillis()
                                set(Calendar.DAY_OF_MONTH, 1)
                                set(Calendar.YEAR, pickedUtc.get(Calendar.YEAR))
                                set(Calendar.MONTH, pickedUtc.get(Calendar.MONTH))
                                set(Calendar.DAY_OF_MONTH, pickedUtc.get(Calendar.DAY_OF_MONTH))
                            }
                            val endOfSelectedDay = RecurrenceEngine.endOfDayMillis(localDay.timeInMillis)
                            onUpdate { it.copy(deadlineAtMillis = endOfSelectedDay) }
                        }
                        showDeadlinePicker = false
                    }
                ) {
                    Text("Valider", color = colors.accentPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeadlinePicker = false }) {
                    Text("Annuler", color = colors.textSecondary)
                }
            }
        ) {
            DatePicker(
                state = deadlinePickerState,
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

    editingTimeIndex?.let { targetIndex ->
        val times = editor.selectedTimesMinutes
        val seedMinute = if (targetIndex in times.indices) {
            times[targetIndex]
        } else {
            // Propose +2 h après la dernière heure sélectionnée lors d'un ajout
            val last = times.lastOrNull() ?: (9 * 60)
            (last + 120).coerceAtMost(TaskAlarmSlot.MAX_MINUTE_OF_DAY)
        }
        val context = LocalContext.current
        val timePickerState = rememberTimePickerState(
            initialHour = seedMinute / 60,
            initialMinute = seedMinute % 60,
            is24Hour = android.text.format.DateFormat.is24HourFormat(context)
        )

        Dialog(onDismissRequest = { editingTimeIndex = null }) {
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
                        text = if (targetIndex < 0) "Ajouter une heure" else "Modifier l'heure",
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
                        TextButton(onClick = { editingTimeIndex = null }) {
                            Text("Annuler", color = colors.textSecondary)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        TextButton(
                            onClick = {
                                val pickedMinute = TaskAlarmSlot.fromHourMinute(
                                    timePickerState.hour,
                                    timePickerState.minute
                                )
                                onUpdate { current ->
                                    val updatedList = if (targetIndex in current.selectedTimesMinutes.indices) {
                                        current.selectedTimesMinutes.mapIndexed { idx, old ->
                                            if (idx == targetIndex) pickedMinute else old
                                        }
                                    } else {
                                        current.selectedTimesMinutes + pickedMinute
                                    }
                                        .distinct()
                                        .sorted()
                                        .take(TaskAlarmSlot.MAX_SLOTS_PER_TASK)
                                    val first = updatedList.firstOrNull() ?: pickedMinute
                                    val updatedDue = RecurrenceEngine.combineDateWithMinuteOfDay(
                                        current.dueAtMillis,
                                        first
                                    )
                                    current.copy(
                                        selectedTimesMinutes = updatedList,
                                        dueAtMillis = updatedDue,
                                        recurrenceHour = first / 60,
                                        recurrenceMinute = first % 60
                                    )
                                }
                                editingTimeIndex = null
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiAlarmTimesSection(
    timesMinutes: List<Int>,
    onEditTimeAt: (Int) -> Unit,
    onRemoveTimeAt: (Int) -> Unit,
    onAddTime: () -> Unit
) {
    val colors = rappelColors
    val canAddMore = timesMinutes.size < TaskAlarmSlot.MAX_SLOTS_PER_TASK

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Heures (${timesMinutes.size}/${TaskAlarmSlot.MAX_SLOTS_PER_TASK})",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textSecondary
            )
            if (timesMinutes.size > 1) {
                Text(
                    text = "Indépendantes le même jour",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.accentPrimary
                )
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            timesMinutes.forEachIndexed { index, minuteOfDay ->
                Surface(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(CircleShape)
                        .clickable { onEditTimeAt(index) }
                        .testTag(if (index == 0) "pick_time_button" else "time_slot_pill_$index"),
                    shape = CircleShape,
                    color = colors.accentContainer,
                    border = BorderStroke(1.dp, colors.accentPrimary.copy(alpha = 0.65f))
                ) {
                    Row(
                        modifier = Modifier.padding(
                            start = 14.dp,
                            end = if (timesMinutes.size > 1) 6.dp else 14.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = colors.accentPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = TaskAlarmSlot.formatMinuteOfDay(minuteOfDay),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = colors.textPrimary
                        )
                        if (timesMinutes.size > 1) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { onRemoveTimeAt(index) }
                                    .testTag("remove_time_slot_$index"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Retirer ${TaskAlarmSlot.formatMinuteOfDay(minuteOfDay)}",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (canAddMore) {
                Surface(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onAddTime)
                        .testTag("add_time_slot_button"),
                    shape = CircleShape,
                    color = colors.glassPillFill,
                    border = BorderStroke(1.dp, colors.glassBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = colors.accentPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Ajouter une heure",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TypeChoiceChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) colors.accentPrimary else colors.textSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) colors.accentPrimary else colors.textSecondary
            )
        }
    }
}

@Composable
private fun RecurrenceKindChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rappelColors
    Surface(
        modifier = modifier
            .height(44.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (selected) colors.accentContainer else colors.glassPillFill,
        border = BorderStroke(1.dp, if (selected) colors.accentPrimary else colors.glassBorderSubtle)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) colors.accentPrimary else colors.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun QuickPresetChip(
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
private fun PickerGlassButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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

@Composable
private fun StepperCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit
) {
    val colors = rappelColors
    Surface(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = colors.glassPillFill,
        border = BorderStroke(1.dp, colors.glassBorder)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = colors.textPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
