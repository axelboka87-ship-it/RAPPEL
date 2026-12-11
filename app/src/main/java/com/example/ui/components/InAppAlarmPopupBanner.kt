package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.TaskAlarmSlot
import com.example.notifications.ActiveAlarmPopup
import com.example.ui.theme.rappelColors

@Composable
fun InAppAlarmPopupBanner(
    popup: ActiveAlarmPopup?,
    onStop: (ActiveAlarmPopup) -> Unit,
    onDone: (ActiveAlarmPopup) -> Unit,
    onSnooze15m: (ActiveAlarmPopup) -> Unit,
    onSnooze1h: (ActiveAlarmPopup) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rappelColors

    AnimatedVisibility(
        visible = popup != null,
        enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        if (popup != null) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                FrostedGlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .testTag("in_app_alarm_popup"),
                    shape = RoundedCornerShape(24.dp),
                    fillColor = colors.bgBase.copy(alpha = 0.94f),
                    borderColor = if (popup.isRelance) colors.overdueAmber else colors.accentPrimary,
                    borderWidth = 1.4.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (popup.isRelance) colors.overdueContainer else colors.accentContainer
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (popup.isRelance) {
                                        Icons.Outlined.NotificationsActive
                                    } else {
                                        Icons.Outlined.Alarm
                                    },
                                    contentDescription = null,
                                    tint = if (popup.isRelance) colors.overdueAmber else colors.accentPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                val slotLabel = TaskAlarmSlot.formatMinuteOfDay(popup.slotMinute)
                                val headerTag = if (popup.isRelance) {
                                    "RELANCE · $slotLabel"
                                } else {
                                    "RAPPEL · $slotLabel"
                                }
                                Text(
                                    text = headerTag,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.1.sp
                                    ),
                                    color = if (popup.isRelance) colors.overdueAmber else colors.accentPrimary
                                )
                                Text(
                                    text = popup.taskTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = colors.textPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("popup_task_title")
                                )
                            }

                            IconButton(
                                onClick = { onStop(popup) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("popup_close_stop")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Arrêter la sonnerie",
                                    tint = colors.textSecondary
                                )
                            }
                        }

                        Text(
                            text = popup.body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("popup_body_text")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PopupActionPill(
                                label = "Arrêter",
                                containerColor = colors.glassPillFill,
                                contentColor = colors.textPrimary,
                                borderColor = colors.glassBorder,
                                onClick = { onStop(popup) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("popup_action_stop")
                            )
                            PopupActionPill(
                                label = "+15 min",
                                containerColor = colors.glassPillFill,
                                contentColor = colors.textPrimary,
                                borderColor = colors.glassBorderSubtle,
                                onClick = { onSnooze15m(popup) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("popup_action_snooze_15m")
                            )
                            PopupActionPill(
                                label = "+1 h",
                                containerColor = colors.glassPillFill,
                                contentColor = colors.textPrimary,
                                borderColor = colors.glassBorderSubtle,
                                onClick = { onSnooze1h(popup) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("popup_action_snooze_1h")
                            )
                        }

                        Button(
                            onClick = { onDone(popup) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accentPrimary,
                                contentColor = colors.onAccent
                            ),
                            contentPadding = PaddingValues(vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("popup_action_done")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Fait (valider cette heure)",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PopupActionPill(
    label: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    borderColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1
            )
        }
    }
}
