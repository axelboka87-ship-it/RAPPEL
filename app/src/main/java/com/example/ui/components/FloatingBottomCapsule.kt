package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.RappelTab
import com.example.ui.theme.rappelColors

/**
 * Barre de navigation flottante en capsule inspirée du modèle fourni :
 * deux onglets simples ("Aujourd'hui", "Toutes") + bouton d'ajout vert sauge intégré.
 */
@Composable
fun FloatingBottomCapsule(
    selectedTab: RappelTab,
    onSelectTab: (RappelTab) -> Unit,
    onAddClick: () -> Unit,
    allTabModifier: Modifier = Modifier,
    addButtonModifier: Modifier = Modifier,
    modifier: Modifier = Modifier
) {
    val colors = rappelColors
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        FrostedGlassSurface(
            modifier = Modifier.widthIn(max = 440.dp),
            shape = CircleShape,
            fillColor = colors.glassNavFill,
            borderColor = colors.glassBorder,
            borderWidth = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CapsuleTabItem(
                    label = "Aujourd'hui",
                    selected = selectedTab == RappelTab.TODAY,
                    activeIcon = Icons.Filled.WbSunny,
                    inactiveIcon = Icons.Outlined.WbSunny,
                    onClick = { onSelectTab(RappelTab.TODAY) },
                    modifier = Modifier.testTag("tab_today")
                )

                CapsuleTabItem(
                    label = "Toutes",
                    selected = selectedTab == RappelTab.ALL,
                    activeIcon = Icons.Filled.Checklist,
                    inactiveIcon = Icons.Outlined.Checklist,
                    onClick = { onSelectTab(RappelTab.ALL) },
                    modifier = allTabModifier.testTag("tab_all")
                )

                Spacer(modifier = Modifier.width(2.dp))

                Box(
                    modifier = addButtonModifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(colors.accentPrimary)
                        .clickable(onClick = onAddClick)
                        .testTag("add_task_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Ajouter un rappel",
                        tint = colors.onAccent,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CapsuleTabItem(
    label: String,
    selected: Boolean,
    activeIcon: ImageVector,
    inactiveIcon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rappelColors
    val pillColor by animateColorAsState(
        targetValue = if (selected) colors.accentContainer else Color.Transparent,
        animationSpec = tween(durationMillis = 150),
        label = "tab_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.textPrimary else colors.textSecondary,
        animationSpec = tween(durationMillis = 150),
        label = "tab_fg"
    )

    Row(
        modifier = modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(pillColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) activeIcon else inactiveIcon,
            contentDescription = null,
            tint = if (selected) colors.accentPrimary else contentColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = contentColor,
            maxLines = 1
        )
    }
}
