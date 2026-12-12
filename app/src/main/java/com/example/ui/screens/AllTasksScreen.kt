package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.TaskEntity
import com.example.ui.AllTasksFilter
import com.example.ui.RappelUiState
import com.example.ui.components.FrostedGlassSurface
import com.example.ui.components.TaskCard
import com.example.ui.components.UpdateAvailableBannerCard
import com.example.ui.components.rememberCachedSmallIconBitmap
import com.example.ui.theme.rappelColors

@Composable
fun AllTasksScreen(
    state: RappelUiState,
    onSelectFilter: (AllTasksFilter) -> Unit,
    onSelectCategoryTag: (String?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onToggleComplete: (TaskEntity) -> Unit,
    onTaskClick: (TaskEntity) -> Unit,
    onSnoozeClick: (TaskEntity) -> Unit,
    onRescheduleClick: (TaskEntity) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onClearCompleted: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartUpdate: () -> Unit = {},
    onOpenUnknownSourcesSettings: () -> Unit = {},
    onInstallReadyApk: (String, String) -> Unit = { _, _ -> },
    onOpenBrowserFallback: (String) -> Unit = {},
    onDismissUpdate: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = rappelColors
    var searchExpanded by rememberSaveable { mutableStateOf(false) }
    var localQuery by rememberSaveable { mutableStateOf(state.searchQuery) }
    val overdueIds = state.overdueIdSet

    BackHandler(enabled = searchExpanded || localQuery.isNotEmpty()) {
        localQuery = ""
        onSearchQueryChange("")
        searchExpanded = false
    }

    val baseList = remember(
        state.selectedAllFilter,
        state.allTodoTasks,
        state.overdueTasks,
        state.allCompletedTasks
    ) {
        when (state.selectedAllFilter) {
            AllTasksFilter.TODO -> state.allTodoTasks
            AllTasksFilter.OVERDUE -> state.overdueTasks
            AllTasksFilter.COMPLETED -> state.allCompletedTasks
        }
    }

    val usedCategoryCounts = remember(baseList) {
        val counts = LinkedHashMap<String, Pair<String, Int>>()
        for (task in baseList) {
            val tag = task.tagLabel?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            val key = tag.lowercase()
            val existing = counts[key]
            if (existing == null) {
                counts[key] = tag to 1
            } else {
                counts[key] = existing.first to (existing.second + 1)
            }
        }
        counts.values.toList()
    }

    val activeCategoryTag = remember(state.selectedCategoryTag, usedCategoryCounts) {
        state.selectedCategoryTag?.takeIf { selected ->
            usedCategoryCounts.any { (cat, _) -> cat.equals(selected, ignoreCase = true) }
        }
    }

    val categoryFiltered = remember(baseList, activeCategoryTag) {
        if (activeCategoryTag == null) {
            baseList
        } else {
            baseList.filter { it.tagLabel.equals(activeCategoryTag, ignoreCase = true) }
        }
    }

    val query = localQuery.trim()
    val displayedTasks = remember(categoryFiltered, query) {
        val normalizedQuery = normalizeForSearch(query)
        if (normalizedQuery.isEmpty()) {
            categoryFiltered
        } else {
            categoryFiltered.filter { task ->
                normalizeForSearch(task.title).contains(normalizedQuery) ||
                    normalizeForSearch(task.tagLabel.orEmpty()).contains(normalizedQuery)
            }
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
            item(key = "all_header") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.accentContainer)
                                    .border(1.dp, colors.glassBorder, RoundedCornerShape(10.dp))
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
                                    text = "MES TÂCHES",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textSecondary
                                )
                                if (state.currentClockTime.isNotEmpty()) {
                                    Text(
                                        text = state.currentClockTime,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.accentPrimary
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FrostedGlassSurface(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        if (searchExpanded) {
                                            localQuery = ""
                                            onSearchQueryChange("")
                                        }
                                        searchExpanded = !searchExpanded
                                    }
                                    .testTag("toggle_search_button"),
                                shape = CircleShape,
                                fillColor = colors.glassCardFill,
                                borderColor = if (searchExpanded) colors.accentPrimary else colors.glassBorder
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (searchExpanded) {
                                            Icons.Outlined.Close
                                        } else {
                                            Icons.Outlined.Search
                                        },
                                        contentDescription = "Rechercher",
                                        tint = if (searchExpanded) colors.accentPrimary else colors.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            FrostedGlassSurface(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onOpenSettings),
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
                                        contentDescription = "Paramètres",
                                        tint = colors.textSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Tout voir",
                        style = MaterialTheme.typography.displaySmall,
                        color = colors.textPrimary
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = colors.glassBorderSubtle
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // 3 filtres épurés : À faire, En retard, Faites
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterCapsule(
                            label = if (state.allTodoTasks.isNotEmpty()) {
                                "À faire (${state.allTodoTasks.size})"
                            } else {
                                "À faire"
                            },
                            selected = state.selectedAllFilter == AllTasksFilter.TODO,
                            isAmber = false,
                            onClick = { onSelectFilter(AllTasksFilter.TODO) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("filter_todo")
                        )
                        FilterCapsule(
                            label = if (state.overdueTasks.isNotEmpty()) {
                                "En retard (${state.overdueTasks.size})"
                            } else {
                                "En retard"
                            },
                            selected = state.selectedAllFilter == AllTasksFilter.OVERDUE,
                            isAmber = true,
                            onClick = { onSelectFilter(AllTasksFilter.OVERDUE) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("filter_overdue")
                        )
                        FilterCapsule(
                            label = if (state.allCompletedTasks.isNotEmpty()) {
                                "Faites (${state.allCompletedTasks.size})"
                            } else {
                                "Faites"
                            },
                            selected = state.selectedAllFilter == AllTasksFilter.COMPLETED,
                            isAmber = false,
                            onClick = { onSelectFilter(AllTasksFilter.COMPLETED) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("filter_completed")
                        )
                    }

                    if (usedCategoryCounts.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CategoryCountPill(
                                label = "Toutes",
                                count = baseList.size,
                                selected = activeCategoryTag == null,
                                onClick = { onSelectCategoryTag(null) }
                            )
                            usedCategoryCounts.forEach { (cat, count) ->
                                CategoryCountPill(
                                    label = cat,
                                    count = count,
                                    selected = activeCategoryTag.equals(cat, ignoreCase = true),
                                    onClick = {
                                        onSelectCategoryTag(
                                            if (activeCategoryTag.equals(cat, ignoreCase = true)) {
                                                null
                                            } else {
                                                cat
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = searchExpanded || localQuery.isNotEmpty()) {
                        Column {
                            Spacer(modifier = Modifier.height(12.dp))
                            FrostedGlassSurface(
                                shape = CircleShape,
                                fillColor = colors.glassCardFill,
                                borderColor = colors.glassBorderSubtle
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Search,
                                        contentDescription = null,
                                        tint = colors.textMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Box(modifier = Modifier.weight(1f)) {
                                        if (localQuery.isEmpty()) {
                                            Text(
                                                text = "Rechercher une tâche...",
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = colors.textMuted
                                            )
                                        }
                                        BasicTextField(
                                            value = localQuery,
                                            onValueChange = { newValue ->
                                                localQuery = newValue
                                                onSearchQueryChange(newValue)
                                            },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textPrimary),
                                            cursorBrush = SolidColor(colors.accentPrimary),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("search_input")
                                        )
                                    }
                                    if (localQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = {
                                                localQuery = ""
                                                onSearchQueryChange("")
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "Effacer la recherche",
                                                tint = colors.textSecondary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (state.selectedAllFilter == AllTasksFilter.COMPLETED &&
                        state.allCompletedTasks.isNotEmpty()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = onClearCompleted,
                                modifier = Modifier.testTag("clear_completed_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Vider les tâches terminées",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }
                }
            }

            state.bannerUpdateAvailable?.let { updateInfo ->
                item(key = "all_update_banner") {
                    UpdateAvailableBannerCard(
                        update = updateInfo,
                        downloadState = state.updateDownloadState,
                        onStartUpdate = onStartUpdate,
                        onOpenUnknownSourcesSettings = onOpenUnknownSourcesSettings,
                        onInstallReadyApk = onInstallReadyApk,
                        onOpenBrowserFallback = onOpenBrowserFallback,
                        onDismiss = { onDismissUpdate(updateInfo.latestVersionName) },
                        bannerTestTag = "all_update_banner"
                    )
                }
            }

            if (displayedTasks.isEmpty()) {
                item(key = "all_empty") {
                    Spacer(modifier = Modifier.height(10.dp))
                    FrostedGlassSurface(
                        shape = RoundedCornerShape(24.dp),
                        fillColor = colors.glassCardFill,
                        borderColor = colors.glassBorderSubtle
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = colors.accentPrimary.copy(alpha = 0.85f),
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            val emptyText = when {
                                query.isNotEmpty() -> "Aucun résultat pour « $query »."
                                activeCategoryTag != null -> "Rien dans cette catégorie."
                                state.selectedAllFilter == AllTasksFilter.OVERDUE -> "Aucun retard en cours."
                                state.selectedAllFilter == AllTasksFilter.COMPLETED -> "Aucune tâche terminée."
                                else -> "Votre liste est vide."
                            }
                            Text(
                                text = emptyText,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(
                    items = displayedTasks,
                    key = { "all_${it.id}" },
                    contentType = { "task" }
                ) { task ->
                    val onToggle = remember(task, onToggleComplete) { { onToggleComplete(task) } }
                    val onOpen = remember(task, onTaskClick) { { onTaskClick(task) } }
                    val onSnooze = remember(task, onSnoozeClick) { { onSnoozeClick(task) } }
                    val onReschedule = remember(task, onRescheduleClick) { { onRescheduleClick(task) } }
                    val onDelete = remember(task.id, onDeleteTask) { { onDeleteTask(task.id) } }
                    TaskCard(
                        task = task,
                        isOverdue = !task.isCompleted && overdueIds.contains(task.id),
                        onToggleComplete = onToggle,
                        onClick = onOpen,
                        onSnoozeClick = onSnooze,
                        onRescheduleClick = onReschedule,
                        onDeleteClick = onDelete,
                        nowMillis = state.dayStartMillis
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterCapsule(
    label: String,
    selected: Boolean,
    isAmber: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = rappelColors
    val bgColor = when {
        selected && isAmber -> colors.overdueContainer
        selected -> colors.accentPrimary
        else -> colors.glassPillFill
    }
    val borderColor = when {
        selected && isAmber -> colors.overdueAmber.copy(alpha = 0.7f)
        selected -> colors.accentPrimary
        else -> colors.glassBorderSubtle
    }
    val textColor = when {
        selected && isAmber -> colors.overdueAmber
        selected -> colors.onAccent
        else -> colors.textSecondary
    }

    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CategoryCountPill(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = rappelColors
    Surface(
        modifier = Modifier
            .height(40.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (selected) colors.accentPrimary else colors.glassPillFill,
        border = BorderStroke(1.dp, if (selected) colors.accentPrimary else colors.glassBorderSubtle)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) colors.onAccent else colors.textPrimary,
                maxLines = 1
            )
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) colors.onAccent.copy(alpha = 0.8f) else colors.textMuted,
                maxLines = 1
            )
        }
    }
}

private val DIACRITICS_REGEX = "\\p{InCombiningDiacriticalMarks}+".toRegex()

private fun normalizeForSearch(input: String): String {
    if (input.isEmpty()) return ""
    val decomposed = java.text.Normalizer.normalize(input, java.text.Normalizer.Form.NFD)
    return DIACRITICS_REGEX.replace(decomposed, "").lowercase(java.util.Locale.FRENCH)
}
