package com.daykit.feature.dayflow.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daykit.AppContainer
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppTopBar
import com.daykit.core.designsystem.components.EmptyState
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.core.designsystem.components.SegmentedControl
import com.daykit.core.designsystem.components.rememberErrorReporter
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.tabularNums
import com.daykit.core.util.Money
import com.daykit.core.util.TimeFormat
import com.daykit.feature.dayflow.data.ActivityCatalog
import com.daykit.feature.dayflow.data.ActivityCategory
import com.daykit.feature.dayflow.data.ActivityInsights
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val historyTabs = listOf("Mood", "Journal", "Activities")
private val historyDateFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())
private fun historyTimeFormatter(): DateTimeFormatter = DateTimeFormatter.ofPattern(TimeFormat.pattern())

@Composable
fun DayflowHistoryScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onSelectDate: ((LocalDate) -> Unit)? = null,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val errors = rememberErrorReporter()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(errors.host) },
        topBar = { AppTopBar(title = "Dayflow History", onBack = onBack) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = innerPadding.calculateTopPadding()),
        ) {
            SegmentedControl(
                items = historyTabs,
                selectedIndex = selectedTab,
                onSelect = { selectedTab = it },
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            )
            when (selectedTab) {
                0 -> MoodHistoryScreen(container)
                1 -> JournalHistoryScreen(container = container, onOpenDate = onSelectDate)
                else -> ActivityHistoryContent(
                    container = container,
                    onDeleteLog = { id ->
                        errors.launchGuarded("Couldn't delete log.") {
                            container.dayflowRepository.deleteActivityLog(id)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ActivityHistoryContent(
    container: AppContainer,
    onDeleteLog: (String) -> Unit,
) {
    val activities by remember { container.dayflowRepository.observeAllActivitiesCatalog() }
        .collectAsStateWithLifecycle(initialValue = ActivityCatalog.BUILT_INS)
    val logs by remember { container.dayflowRepository.observeAllActivityLogs() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val activitiesById = remember(activities) { activities.associateBy { it.id } }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    val zone = remember { ZoneId.systemDefault() }
    val today = remember { LocalDate.now() }

    val filtered = remember(logs, selectedCategory, activitiesById) {
        if (selectedCategory == null) logs
        else logs.filter { activitiesById[it.activityId]?.category?.storageKey == selectedCategory }
    }
    val byDate = remember(filtered) { filtered.groupBy { it.date } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item(key = "hist-cat-chips") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                item(key = "all") {
                    FilterChipButton(
                        text = "All",
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                    )
                }
                items(ActivityCategory.entries, key = { it.storageKey }) { cat ->
                    FilterChipButton(
                        text = cat.label,
                        selected = selectedCategory == cat.storageKey,
                        onClick = {
                            selectedCategory = if (selectedCategory == cat.storageKey) null else cat.storageKey
                        },
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "hist-empty") {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    EmptyState(
                        icon = Icons.Rounded.AutoGraph,
                        title = "No activity history yet",
                        description = "Activities you record in Dayflow will appear here by date.",
                        accent = MaterialTheme.extendedColors.accents.teal,
                    )
                }
            }
        } else {
            byDate.entries.forEach { (dateKey, dayEntries) ->
                val dateObj = runCatching { LocalDate.parse(dateKey) }.getOrNull()
                val headerText = if (dateObj != null) {
                    "${dateObj.format(historyDateFormatter)} · ${ActivityInsights.formatRelativeDays(dateObj, today)}"
                } else {
                    dateKey
                }
                item(key = "date-hdr-$dateKey") {
                    DayflowSectionTitle(title = headerText)
                }
                item(key = "date-card-$dateKey") {
                    AppCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = Spacing.xs),
                    ) {
                        dayEntries.forEachIndexed { idx, entry ->
                            val act = activitiesById[entry.activityId]
                            val accent = act?.let { dayflowAccentColor(it.colorKey) }
                                ?: MaterialTheme.extendedColors.accents.blue
                            val headline = if (act != null) {
                                ActivityInsights.formatLogSummary(act, entry, Money::format)
                            } else {
                                entry.note.ifBlank { "Logged" }
                            }
                            val timeText = Instant.ofEpochMilli(entry.loggedAtMillis)
                                .atZone(zone)
                                .format(historyTimeFormatter())

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AccentIconTile(
                                    icon = activityIconFor(act?.iconKey ?: "star"),
                                    accent = accent,
                                    size = 34.dp,
                                    iconSize = 18.dp,
                                )
                                Spacer(Modifier.width(Spacing.md))
                                Column(Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                                    ) {
                                        Text(
                                            text = act?.name ?: entry.activityId,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = timeText,
                                            style = MaterialTheme.typography.labelSmall.tabularNums,
                                            color = MaterialTheme.extendedColors.textTertiary,
                                        )
                                    }
                                    Text(
                                        text = headline,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.extendedColors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (entry.note.isNotBlank()) {
                                        Text(
                                            text = entry.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                                IconButton(onClick = { onDeleteLog(entry.id) }) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete log",
                                        tint = MaterialTheme.extendedColors.textMuted,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                            if (idx < dayEntries.lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.extendedColors.divider,
                                    modifier = Modifier.padding(start = 60.dp, end = Spacing.md),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
