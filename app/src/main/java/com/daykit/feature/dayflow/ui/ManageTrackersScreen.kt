package com.daykit.feature.dayflow.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daykit.AppContainer
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppSearchBar
import com.daykit.core.designsystem.components.AppSwitch
import com.daykit.core.designsystem.components.AppTopBar
import com.daykit.core.designsystem.components.EmptyState
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.core.designsystem.components.rememberErrorReporter
import com.daykit.core.designsystem.extendedColors
import com.daykit.feature.dayflow.data.ActivityCatalog
import com.daykit.feature.dayflow.data.ActivityCategory
import com.daykit.feature.dayflow.data.ActivityDefinition
import java.util.Locale

private const val FILTER_ENABLED_ONLY = "__enabled__"

@Composable
fun ManageTrackersScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onCreateCustom: () -> Unit,
    onEditCustom: (ActivityDefinition) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val errors = rememberErrorReporter()
    val allActivities by remember { container.dayflowRepository.observeAllActivitiesCatalog() }
        .collectAsStateWithLifecycle(initialValue = ActivityCatalog.mergeAllWithStored(emptyList()))

    var search by rememberSaveable { mutableStateOf("") }
    var filterKey by rememberSaveable { mutableStateOf<String?>(null) }

    val enabledCount = remember(allActivities) { allActivities.count { it.enabled } }
    val q = search.trim().lowercase(Locale.getDefault())
    val filtered = remember(allActivities, filterKey, q) {
        allActivities.filter { act ->
            val matchesFilter = when (filterKey) {
                null -> true
                FILTER_ENABLED_ONLY -> act.enabled
                else -> act.category.storageKey == filterKey
            }
            val matchesQuery = q.isEmpty() ||
                act.name.lowercase(Locale.getDefault()).contains(q) ||
                act.category.label.lowercase(Locale.getDefault()).contains(q) ||
                act.quickTags.any { it.lowercase(Locale.getDefault()).contains(q) }
            matchesFilter && matchesQuery
        }
    }
    val grouped = remember(filtered) {
        ActivityCategory.entries.mapNotNull { cat ->
            val list = filtered.filter { it.category == cat }
            if (list.isEmpty()) null else cat to list
        }
    }

    fun toggleEnabled(act: ActivityDefinition, enabled: Boolean) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        errors.launchGuarded("Couldn't update ${act.name}.") {
            container.dayflowRepository.setActivityEnabled(act, enabled)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(errors.host) },
        topBar = {
            AppTopBar(
                title = "Manage trackers",
                subtitle = "$enabledCount of ${allActivities.size} enabled",
                onBack = onBack,
                actions = {
                    IconButton(onClick = onCreateCustom) {
                        Icon(Icons.Rounded.Add, contentDescription = "Create custom activity")
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
            contentPadding = PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = Spacing.sm,
                bottom = innerPadding.calculateBottomPadding() + Spacing.xxl,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "manage-search") {
                AppSearchBar(
                    query = search,
                    onQueryChange = { search = it },
                    placeholder = "Find period, blood pressure, shaving, travel...",
                )
            }

            item(key = "manage-filters") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    item(key = "f-all") {
                        FilterChipButton(
                            text = "All (${allActivities.size})",
                            selected = filterKey == null,
                            onClick = { filterKey = null },
                        )
                    }
                    item(key = "f-enabled") {
                        FilterChipButton(
                            text = "Enabled ($enabledCount)",
                            selected = filterKey == FILTER_ENABLED_ONLY,
                            onClick = {
                                filterKey = if (filterKey == FILTER_ENABLED_ONLY) null else FILTER_ENABLED_ONLY
                            },
                        )
                    }
                    items(ActivityCategory.entries, key = { it.storageKey }) { cat ->
                        FilterChipButton(
                            text = cat.label,
                            selected = filterKey == cat.storageKey,
                            onClick = {
                                filterKey = if (filterKey == cat.storageKey) null else cat.storageKey
                            },
                        )
                    }
                }
            }

            if (grouped.isEmpty()) {
                item(key = "manage-empty") {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        EmptyState(
                            icon = Icons.Rounded.Tune,
                            title = "No matching trackers",
                            description = "Try a different keyword or create your own custom tracker.",
                            actionText = "Create custom activity",
                            onAction = onCreateCustom,
                        )
                    }
                }
            } else {
                grouped.forEach { (cat, list) ->
                    item(key = "manage-cat-hdr-${cat.storageKey}") {
                        DayflowSectionTitle(title = cat.label)
                    }
                    item(key = "manage-cat-card-${cat.storageKey}") {
                        AppCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(vertical = Spacing.xs),
                        ) {
                            list.forEachIndexed { idx, act ->
                                val accent = dayflowAccentColor(act.colorKey)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (!act.isBuiltIn) {
                                                onEditCustom(act)
                                            } else {
                                                toggleEnabled(act, !act.enabled)
                                            }
                                        }
                                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AccentIconTile(
                                        icon = activityIconFor(act.iconKey),
                                        accent = accent,
                                        size = 36.dp,
                                        iconSize = 19.dp,
                                        vibrant = act.enabled,
                                    )
                                    Spacer(Modifier.width(Spacing.md))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = act.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = if (act.isBuiltIn) act.inputType.subtitle else "Custom · Tap to edit",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.extendedColors.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.width(Spacing.sm))
                                    AppSwitch(
                                        checked = act.enabled,
                                        onCheckedChange = { toggleEnabled(act, it) },
                                    )
                                }
                                if (idx < list.lastIndex) {
                                    HorizontalDivider(
                                        color = MaterialTheme.extendedColors.divider,
                                        modifier = Modifier.padding(start = 62.dp, end = Spacing.md),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "manage-create-custom") {
                AppCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onCreateCustom,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AccentIconTile(
                            icon = Icons.Rounded.AddCircleOutline,
                            accent = MaterialTheme.extendedColors.accents.blue,
                            size = 38.dp,
                            iconSize = 20.dp,
                        )
                        Spacer(Modifier.width(Spacing.md))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Create custom activity",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Track hobbies, chores, pets, or anything else",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.extendedColors.textMuted,
                            )
                        }
                        Icon(
                            Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.extendedColors.textMuted,
                        )
                    }
                }
            }
        }
    }
}
