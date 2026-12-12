package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EventRepeat
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.TaskEntity
import com.example.domain.FrenchDateFormatter
import com.example.ui.theme.rappelColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskCard(
    task: TaskEntity,
    isOverdue: Boolean,
    onToggleComplete: () -> Unit,
    onClick: () -> Unit,
    onSnoozeClick: () -> Unit,
    onRescheduleClick: () -> Unit = {},
    onDeleteClick: () -> Unit = {},
    nowMillis: Long = System.currentTimeMillis(),
    checkModifier: Modifier = Modifier,
    modifier: Modifier = Modifier
) {
    val colors = rappelColors
    val borderColor = when {
        task.isCompleted -> colors.glassBorderSubtle
        isOverdue -> colors.overdueAmber.copy(alpha = 0.45f)
        else -> colors.glassBorder
    }

    val fillColor = if (task.isCompleted) {
        colors.glassCardFill.copy(alpha = 0.42f)
    } else {
        colors.glassCardFill
    }

    val circleFill by animateColorAsState(
        targetValue = if (task.isCompleted) colors.accentPrimary else Color.Transparent,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "check_fill"
    )
    val circleBorder by animateColorAsState(
        targetValue = when {
            task.isCompleted -> colors.accentPrimary
            isOverdue -> colors.overdueAmber.copy(alpha = 0.9f)
            else -> colors.accentPrimary.copy(alpha = 0.72f)
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "check_border"
    )

    FrostedGlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("task_card_${task.id}"),
        shape = RoundedCornerShape(22.dp),
        fillColor = fillColor,
        borderColor = borderColor,
        borderWidth = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Petite encoche circulaire toujours visible pour valider la tâche en un geste
            Box(
                modifier = checkModifier
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleComplete)
                    .testTag("task_check_${task.id}"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(circleFill)
                        .border(1.7.dp, circleBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = if (task.isCompleted) {
                            "Tâche terminée"
                        } else {
                            "Valider cette tâche"
                        },
                        tint = when {
                            task.isCompleted -> colors.onAccent
                            isOverdue -> colors.overdueAmber.copy(alpha = 0.72f)
                            else -> colors.textSecondary.copy(alpha = 0.58f)
                        },
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Contenu principal : titre + métadonnées souples
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = if (task.isCompleted) colors.textMuted else colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(5.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val dueText = remember(
                        task.isCompleted,
                        task.completedAtMillis,
                        task.effectiveDueAtMillis,
                        isOverdue,
                        nowMillis
                    ) {
                        if (task.isCompleted && task.completedAtMillis != null) {
                            "Terminée · ${FrenchDateFormatter.formatShortDate(task.completedAtMillis)}"
                        } else if (isOverdue) {
                            "En retard · ${FrenchDateFormatter.formatDueSummary(task.effectiveDueAtMillis, nowMillis)}"
                        } else {
                            FrenchDateFormatter.formatDueSummary(task.effectiveDueAtMillis, nowMillis)
                        }
                    }

                    val metaColor = when {
                        task.isCompleted -> colors.textMuted
                        isOverdue -> colors.overdueAmber
                        else -> colors.textSecondary
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (task.snoozedUntilMillis != null && !task.isCompleted) {
                                Icons.Outlined.Snooze
                            } else {
                                Icons.Outlined.Schedule
                            },
                            contentDescription = null,
                            tint = metaColor,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = dueText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = metaColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val recLabel = remember(
                        task.isCompleted,
                        task.taskType,
                        task.recurrenceKind,
                        task.recurrenceIntervalDays,
                        task.recurrenceWeekdaysMask,
                        task.recurrenceMonthDay
                    ) {
                        if (task.isCompleted) null else FrenchDateFormatter.formatRecurrenceLabel(task)
                    }
                    if (recLabel != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Repeat,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = recLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                val resolvedSlots = remember(
                    task.isCompleted,
                    task.alarmSlotsData,
                    task.dueAtMillis,
                    task.snoozedUntilMillis,
                    task.nagCount
                ) {
                    if (task.isCompleted) emptyList() else task.resolvedSlots()
                }
                if (resolvedSlots.size > 1) {
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        resolvedSlots.forEach { slot ->
                            val snoozeTime = slot.snoozedUntilMillis?.takeIf { it > 0L }?.let {
                                FrenchDateFormatter.formatTime(it)
                            }
                            val slotLabel = when {
                                slot.isDoneForCycle -> "✓ ${slot.formattedTime()}"
                                snoozeTime != null -> "${slot.formattedTime()} → $snoozeTime"
                                else -> slot.formattedTime()
                            }
                            Surface(
                                shape = CircleShape,
                                color = when {
                                    slot.isDoneForCycle -> colors.accentContainer.copy(alpha = 0.72f)
                                    snoozeTime != null -> colors.overdueContainer
                                    else -> colors.glassPillFill
                                },
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = when {
                                        slot.isDoneForCycle -> colors.accentPrimary.copy(alpha = 0.55f)
                                        snoozeTime != null -> colors.overdueAmber.copy(alpha = 0.45f)
                                        else -> colors.glassBorderSubtle
                                    }
                                )
                            ) {
                                Text(
                                    text = slotLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 11.sp,
                                        fontWeight = if (slot.isDoneForCycle) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = when {
                                        slot.isDoneForCycle -> colors.accentPrimary
                                        snoozeTime != null -> colors.overdueAmber
                                        else -> colors.textPrimary
                                    },
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                if (!task.isCompleted && task.deadlineAtMillis != null) {
                    val deadlineBadge = remember(task.deadlineAtMillis, nowMillis) {
                        FrenchDateFormatter.formatDeadlineBadge(
                            deadlineAtMillis = task.deadlineAtMillis,
                            nowMillis = nowMillis
                        )
                    }
                    val badgeColor = when (deadlineBadge.urgency) {
                        FrenchDateFormatter.DeadlineUrgency.EXPIRED -> colors.dangerCoral
                        FrenchDateFormatter.DeadlineUrgency.URGENT -> colors.overdueAmber
                        FrenchDateFormatter.DeadlineUrgency.UPCOMING -> colors.accentPrimary
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Flag,
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = deadlineBadge.label,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = badgeColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!task.isCompleted && task.nagCount > 0) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = colors.overdueAmber,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "Relance active (${task.nagCount})",
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp),
                            color = colors.overdueAmber
                        )
                    }
                }
            }

            // Badge étiquette + actions contextuelles (Reporter pour active, Reconduire / Supprimer pour accomplie)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (!task.tagLabel.isNullOrBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = if (isOverdue && !task.isCompleted) colors.overdueContainer else colors.glassPillFill,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isOverdue && !task.isCompleted) {
                                colors.overdueAmber.copy(alpha = 0.35f)
                            } else {
                                colors.glassBorderSubtle
                            }
                        )
                    ) {
                        Text(
                            text = task.tagLabel.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.sp,
                                letterSpacing = 0.8.sp
                            ),
                            color = if (isOverdue && !task.isCompleted) colors.overdueAmber else colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            maxLines = 1
                        )
                    }
                }

                if (!task.isCompleted) {
                    IconButton(
                        onClick = onSnoozeClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("task_snooze_${task.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Snooze,
                            contentDescription = "Reporter le rappel",
                            tint = if (isOverdue) colors.overdueAmber else colors.textSecondary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onRescheduleClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("task_reschedule_${task.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.EventRepeat,
                            contentDescription = "Reconduire la tâche",
                            tint = colors.accentPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("task_delete_${task.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Supprimer la tâche",
                            tint = colors.dangerCoral.copy(alpha = 0.88f),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }
}
