@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.daykit.feature.notifications.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daykit.AppContainer
import com.daykit.core.data.AppPreferences
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.asAccentContainer
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppAlertDialog
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppTextButton
import com.daykit.core.designsystem.components.AppTopBar
import com.daykit.core.designsystem.components.EmptyState
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.core.designsystem.components.RowDivider
import com.daykit.core.designsystem.components.SectionHeader
import com.daykit.core.designsystem.components.rememberErrorReporter
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.tabularNums
import com.daykit.core.util.TimeFormat
import com.daykit.feature.focus.data.ArmedSchedule
import com.daykit.feature.focus.ui.FocusModeActivity
import com.daykit.feature.habit.data.Habit
import com.daykit.feature.habit.data.HabitGoalType
import com.daykit.feature.notifications.data.DayKitNotificationEntity
import com.daykit.feature.notifications.data.NotificationSource
import com.daykit.feature.reminder.data.Reminder
import com.daykit.navigation.Routes
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class NotificationFilter(val label: String) {
    All("All"),
    Reminders("Reminders"),
    Focus("Focus"),
    Habits("Habits"),
    Security("Security"),
}

private fun NotificationSource.matches(filter: NotificationFilter): Boolean = when (filter) {
    NotificationFilter.All -> true
    NotificationFilter.Reminders -> this == NotificationSource.Reminder
    NotificationFilter.Focus -> this == NotificationSource.Focus
    NotificationFilter.Habits -> this == NotificationSource.Habit
    NotificationFilter.Security -> this == NotificationSource.Security ||
        this == NotificationSource.Backup ||
        this == NotificationSource.System
}

/**
 * Shared top-bar Bell icon with a crisp badge showing unread DayKit notifications
 * plus any overdue/due reminders that need attention right now.
 */
@Composable
fun NotificationBellButton(
    container: AppContainer,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeNotifications by remember(container) {
        container.notificationRepository.observeActive().catch { emit(emptyList()) }
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val reminders by remember(container) {
        container.reminderRepository.observeReminders().catch { emit(emptyList()) }
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(60_000L - nowMillis % 60_000L)
        }
    }
    val unreadNotifications = remember(activeNotifications) {
        activeNotifications.filter { it.readAtMillis == null }
    }
    val unreadReminderIds = remember(unreadNotifications) {
        unreadNotifications.mapNotNull { entity ->
            val key = entity.dedupeKey ?: return@mapNotNull null
            if (key.startsWith("reminder:")) key.removePrefix("reminder:").substringBefore(':') else null
        }.toSet()
    }
    val unrecordedDueReminders = remember(reminders, unreadReminderIds, nowMillis) {
        reminders.count {
            !it.completed && !it.paused &&
                it.dueAtMillis() <= nowMillis &&
                it.reminderId !in unreadReminderIds
        }
    }
    val totalBadge = unreadNotifications.size + unrecordedDueReminders

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        IconButton(
            onClick = onClick,
            modifier = Modifier.semantics {
                contentDescription = if (totalBadge > 0) {
                    "Notifications, $totalBadge unread"
                } else {
                    "Notifications"
                }
            },
        ) {
            Icon(
                imageVector = if (totalBadge > 0) Icons.Rounded.Notifications else Icons.Rounded.NotificationsNone,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (totalBadge > 0) {
            // Anchor relative to the 24dp icon outside IconButton so the 40dp circular
            // IconButton clip cannot slice the badge, and wider counts ("9+") grow outward.
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clearAndSetSemantics {},
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = 13.dp, y = (-3).dp)
                        .wrapContentSize(align = Alignment.TopStart, unbounded = true)
                        .defaultMinSize(minWidth = 15.dp, minHeight = 15.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.extendedColors.danger)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (totalBadge > 9) "9+" else totalBadge.toString(),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 11.sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                        ),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
fun NotificationsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onNavigate: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFocusMode: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val errors = rememberErrorReporter()
    val zone = remember { ZoneId.systemDefault() }

    val focusModeSnapshot by container.focusModeStore.state.collectAsStateWithLifecycle()

    var selectedFilter by rememberSaveable { mutableStateOf(NotificationFilter.All) }
    var menuExpanded by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    val notifications by remember(container) {
        container.notificationRepository.observeActive().catch { emit(emptyList()) }
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val reminders by remember(container) {
        container.reminderRepository.observeReminders().catch { emit(emptyList()) }
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val habitDashboard by remember(container) {
        container.habitRepository.observeDashboard().map<_, com.daykit.feature.habit.data.HabitDashboard?> { it }.catch { emit(null) }
    }.collectAsStateWithLifecycle(initialValue = null)
    val focusBlocks by remember(container) {
        container.focusRepository.observeFocusBlocks().catch { emit(emptyList()) }
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var armedSchedules by remember { mutableStateOf<List<ArmedSchedule>>(emptyList()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            armedSchedules = container.focusScheduleRepository.armedSchedules()
            delay(30_000L)
        }
    }

    val today = remember(nowMillis, zone) { Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate() }
    val currentTime = remember(nowMillis, zone) { Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalTime() }

    val dueReminders = remember(reminders, nowMillis) {
        reminders
            .filter { !it.completed && !it.paused && it.dueAtMillis() <= nowMillis }
            .sortedBy { it.dueAtMillis() }
    }
    val dueHabits = remember(habitDashboard, today, currentTime) {
        val dashboard = habitDashboard ?: return@remember emptyList()
        dashboard.buildHabits.filter { habit ->
            val done = dashboard.logFor(habit.habitId, today)?.completed == true
            val reminderPassed = habit.reminderEnabled &&
                !LocalTime.of(habit.reminderHour.coerceIn(0, 23), habit.reminderMinute.coerceIn(0, 59))
                    .isAfter(currentTime)
            !done && reminderPassed
        }
    }
    val activeSchedules = remember(armedSchedules, nowMillis) {
        armedSchedules.filter { nowMillis in it.startMillis until it.endMillis }
    }
    val minimalFocusRunning = focusModeSnapshot.isRunning(nowMillis)
    val activeFocusCount = focusBlocks.size + activeSchedules.size + if (minimalFocusRunning) 1 else 0

    val showRemindersLive = dueReminders.isNotEmpty() &&
        (selectedFilter == NotificationFilter.All || selectedFilter == NotificationFilter.Reminders)
    val showHabitsLive = dueHabits.isNotEmpty() &&
        (selectedFilter == NotificationFilter.All || selectedFilter == NotificationFilter.Habits)
    val showFocusLive = activeFocusCount > 0 &&
        (selectedFilter == NotificationFilter.All || selectedFilter == NotificationFilter.Focus)
    val hasLiveSection = showRemindersLive || showHabitsLive || showFocusLive

    val filteredHistory = remember(notifications, selectedFilter) {
        notifications.filter { NotificationSource.fromStorageKey(it.source).matches(selectedFilter) }
    }
    val unreadTotal = remember(notifications) { notifications.count { it.readAtMillis == null } }

    val groupedHistory = remember(filteredHistory, today, zone) {
        val yesterday = today.minusDays(1)
        val todayList = mutableListOf<DayKitNotificationEntity>()
        val yesterdayList = mutableListOf<DayKitNotificationEntity>()
        val earlierList = mutableListOf<DayKitNotificationEntity>()
        filteredHistory.forEach { item ->
            val date = Instant.ofEpochMilli(item.createdAtMillis).atZone(zone).toLocalDate()
            when (date) {
                today -> todayList.add(item)
                yesterday -> yesterdayList.add(item)
                else -> earlierList.add(item)
            }
        }
        buildList {
            if (todayList.isNotEmpty()) add("Today" to todayList)
            if (yesterdayList.isNotEmpty()) add("Yesterday" to yesterdayList)
            if (earlierList.isNotEmpty()) add("Earlier" to earlierList)
        }
    }

    BackHandler(onBack = onBack)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(errors.host) },
        topBar = {
            AppTopBar(
                title = "Notifications",
                onBack = onBack,
                actions = {
                    if (unreadTotal > 0) {
                        AppTextButton(
                            text = "Read all",
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                errors.launchGuarded("Couldn't mark notifications read.") {
                                    container.notificationRepository.markAllRead()
                                }
                            },
                        )
                    }
                    Box {
                        IconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Notification options",
                                tint = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            containerColor = MaterialTheme.extendedColors.card,
                        ) {
                            DropdownMenuItem(
                                text = { Text("Alert settings") },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(20.dp))
                                },
                                onClick = {
                                    menuExpanded = false
                                    onOpenSettings()
                                },
                            )
                            if (unreadTotal > 0) {
                                DropdownMenuItem(
                                    text = { Text("Mark all as read") },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(20.dp))
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        errors.launchGuarded("Couldn't update notifications.") {
                                            container.notificationRepository.markAllRead()
                                        }
                                    },
                                )
                            }
                            if (notifications.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("Clear history", color = MaterialTheme.extendedColors.danger) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.DeleteSweep,
                                            contentDescription = null,
                                            tint = MaterialTheme.extendedColors.danger,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        confirmClear = true
                                    },
                                )
                            }
                        }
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
            item(key = "filters") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    items(NotificationFilter.entries, key = { it.name }) { filter ->
                        FilterChipButton(
                            text = filter.label,
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                        )
                    }
                }
            }

            if (hasLiveSection) {
                item(key = "needs-attention-hdr") {
                    SectionHeader(text = "Needs attention", topPadding = Spacing.xs)
                }

                if (showFocusLive) {
                    item(key = "live-focus") {
                        LiveFocusAlertCard(
                            minimalFocusActive = minimalFocusRunning,
                            minimalLabel = focusModeSnapshot.label,
                            blockedAppsCount = focusBlocks.size,
                            activeRoutines = activeSchedules,
                            onOpenFocus = {
                                if (minimalFocusRunning) {
                                    context.startActivity(FocusModeActivity.intent(context))
                                } else if (onOpenFocusMode != null) {
                                    onOpenFocusMode()
                                } else {
                                    onNavigate(Routes.TOOL_FOCUS)
                                }
                            },
                        )
                    }
                }

                if (showRemindersLive) {
                    item(key = "live-reminders") {
                        LiveRemindersCard(
                            reminders = dueReminders,
                            nowMillis = nowMillis,
                            zone = zone,
                            onOpenReminders = { onNavigate(Routes.TOOL_REMINDERS) },
                            onComplete = { reminder ->
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                errors.launchGuarded("Couldn't complete reminder.") {
                                    container.reminderRepository.markComplete(reminder.reminderId)
                                }
                            },
                            onSnooze = { reminder ->
                                val occ = reminder.pendingOccurrenceMillis ?: return@LiveRemindersCard
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                val snoozeMin = AppPreferences.snoozeMinutes
                                errors.launchGuarded("Couldn't snooze reminder.") {
                                    container.reminderRepository.snooze(
                                        reminderId = reminder.reminderId,
                                        occurrenceMillis = occ,
                                        durationMillis = snoozeMin * 60_000L,
                                    )
                                    errors.show("Snoozed for $snoozeMin min")
                                }
                            },
                        )
                    }
                }

                if (showHabitsLive) {
                    item(key = "live-habits") {
                        LiveHabitsCard(
                            habits = dueHabits,
                            onOpenHabits = { onNavigate(Routes.TOOL_HABITS) },
                            onCheckIn = { habit ->
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                errors.launchGuarded("Couldn't log habit.") {
                                    container.habitRepository.saveDailyProgress(
                                        habitId = habit.habitId,
                                        date = today,
                                        minutes = if (habit.goalType == HabitGoalType.Time) habit.targetMinutes.coerceAtLeast(1) else 0,
                                        progressCount = if (habit.goalType == HabitGoalType.Count) habit.targetCount.coerceAtLeast(1) else 0,
                                        completed = true,
                                        note = null,
                                    )
                                    errors.show("${habit.name} checked in")
                                }
                            },
                        )
                    }
                }
            }

            if (groupedHistory.isEmpty() && !hasLiveSection) {
                item(key = "empty") {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        EmptyState(
                            icon = Icons.Rounded.NotificationsNone,
                            title = "All caught up",
                            description = if (selectedFilter == NotificationFilter.All) {
                                "Reminders, Focus sessions, habit nudges, and security alerts from the last 30 days show up here."
                            } else {
                                "No ${selectedFilter.label.lowercase(Locale.getDefault())} notifications right now."
                            },
                            actionText = "Alert settings",
                            onAction = onOpenSettings,
                            accent = MaterialTheme.extendedColors.accents.blue,
                        )
                    }
                }
            } else if (groupedHistory.isNotEmpty()) {
                groupedHistory.forEach { (bucketLabel, rows) ->
                    item(key = "hdr-$bucketLabel") {
                        SectionHeader(text = bucketLabel, topPadding = Spacing.xs)
                    }
                    item(key = "group-$bucketLabel") {
                        AppCard(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(0.dp),
                        ) {
                            rows.forEachIndexed { index, entity ->
                                NotificationHistoryRow(
                                    entity = entity,
                                    nowMillis = nowMillis,
                                    zone = zone,
                                    onClick = {
                                        errors.launchGuarded("Couldn't open notification.") {
                                            container.notificationRepository.markRead(entity.id)
                                        }
                                        if (entity.targetRoute.isNotBlank()) {
                                            onNavigate(entity.targetRoute)
                                        }
                                    },
                                    onDismiss = {
                                        errors.launchGuarded("Couldn't dismiss notification.") {
                                            container.notificationRepository.dismiss(entity.id)
                                        }
                                    },
                                )
                                if (index < rows.lastIndex) {
                                    RowDivider(startIndent = 64.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmClear) {
        AppAlertDialog(
            onDismissRequest = { confirmClear = false },
            title = "Clear notification history?",
            text = "This removes logged alerts from your DayKit inbox. Pending reminders and active habits aren't affected.",
            confirmText = "Clear",
            destructiveConfirm = true,
            onConfirm = {
                confirmClear = false
                errors.launchGuarded("Couldn't clear notifications.") {
                    container.notificationRepository.clearAll()
                }
            },
        )
    }
}

@Composable
private fun LiveFocusAlertCard(
    minimalFocusActive: Boolean,
    minimalLabel: String,
    blockedAppsCount: Int,
    activeRoutines: List<ArmedSchedule>,
    onOpenFocus: () -> Unit,
) {
    val accent = if (minimalFocusActive) {
        MaterialTheme.extendedColors.accents.indigo
    } else {
        MaterialTheme.extendedColors.accents.red
    }
    val summary = buildList {
        if (minimalFocusActive) {
            add(minimalLabel.ifBlank { "Minimal Focus Screen" })
        }
        if (activeRoutines.isNotEmpty()) {
            val names = activeRoutines.joinToString(", ") { it.label.ifBlank { "Routine" } }
            add(names)
        }
        if (blockedAppsCount > 0) {
            add("$blockedAppsCount ${if (blockedAppsCount == 1) "app" else "apps"} locked")
        }
    }.joinToString(" · ")

    AppCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpenFocus,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            AccentIconTile(
                icon = Icons.Rounded.HourglassTop,
                accent = accent,
                size = 38.dp,
                iconSize = 20.dp,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Focus active now",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extendedColors.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AppTextButton(text = "Open", onClick = onOpenFocus)
        }
    }
}

@Composable
private fun LiveRemindersCard(
    reminders: List<Reminder>,
    nowMillis: Long,
    zone: ZoneId,
    onOpenReminders: () -> Unit,
    onComplete: (Reminder) -> Unit,
    onSnooze: (Reminder) -> Unit,
) {
    val accent = MaterialTheme.extendedColors.accents.orange
    val snoozeMinutes = AppPreferences.snoozeMinutes
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(0.dp),
    ) {
        reminders.forEachIndexed { index, reminder ->
            val dueText = formatRelativeTime(reminder.dueAtMillis(), nowMillis, zone)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenReminders)
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AccentIconTile(
                    icon = Icons.Rounded.NotificationsActive,
                    accent = accent,
                    size = 36.dp,
                    iconSize = 19.dp,
                )
                Spacer(Modifier.width(Spacing.md))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = reminder.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Due $dueText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.extendedColors.danger,
                    )
                }
                if (reminder.pendingOccurrenceMillis != null) {
                    IconButton(onClick = { onSnooze(reminder) }) {
                        Icon(
                            Icons.Rounded.Snooze,
                            contentDescription = "Snooze $snoozeMinutes min",
                            tint = MaterialTheme.extendedColors.textMuted,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                IconButton(onClick = { onComplete(reminder) }) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = "Mark complete",
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (index < reminders.lastIndex) RowDivider(startIndent = 64.dp)
        }
    }
}

@Composable
private fun LiveHabitsCard(
    habits: List<Habit>,
    onOpenHabits: () -> Unit,
    onCheckIn: (Habit) -> Unit,
) {
    val accent = MaterialTheme.extendedColors.accents.green
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(0.dp),
    ) {
        habits.forEachIndexed { index, habit ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenHabits)
                    .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AccentIconTile(
                    icon = Icons.Rounded.TaskAlt,
                    accent = accent,
                    size = 36.dp,
                    iconSize = 19.dp,
                )
                Spacer(Modifier.width(Spacing.md))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = habit.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Habit reminder · ${TimeFormat.format(habit.reminderHour, habit.reminderMinute)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.extendedColors.textMuted,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accent.asAccentContainer())
                        .clickable { onCheckIn(habit) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "Done",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                    )
                }
            }
            if (index < habits.lastIndex) RowDivider(startIndent = 64.dp)
        }
    }
}

@Composable
private fun NotificationHistoryRow(
    entity: DayKitNotificationEntity,
    nowMillis: Long,
    zone: ZoneId,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    val source = NotificationSource.fromStorageKey(entity.source)
    val (icon, accent) = sourceVisuals(source)
    val unread = entity.readAtMillis == null
    val timestamp = formatRelativeTime(entity.createdAtMillis, nowMillis, zone)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = Spacing.lg, end = Spacing.xs, top = Spacing.md, bottom = Spacing.md),
        verticalAlignment = Alignment.Top,
    ) {
        Box(modifier = Modifier.padding(top = 2.dp)) {
            AccentIconTile(
                icon = icon,
                accent = accent,
                size = 36.dp,
                iconSize = 19.dp,
            )
            if (unread) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-2).dp)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        }
        Spacer(Modifier.width(Spacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                Text(
                    text = entity.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = timestamp,
                    style = MaterialTheme.typography.labelSmall.tabularNums,
                    color = MaterialTheme.extendedColors.textMuted,
                    maxLines = 1,
                )
            }
            if (entity.body.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = entity.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extendedColors.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(36.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Dismiss notification",
                tint = MaterialTheme.extendedColors.textMuted.copy(alpha = 0.7f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun sourceVisuals(source: NotificationSource): Pair<ImageVector, Color> {
    val accents = MaterialTheme.extendedColors.accents
    return when (source) {
        NotificationSource.Reminder -> Icons.Rounded.NotificationsActive to accents.orange
        NotificationSource.Focus -> Icons.Rounded.HourglassTop to accents.indigo
        NotificationSource.Habit -> Icons.Rounded.TaskAlt to accents.green
        NotificationSource.Security -> Icons.Rounded.Shield to accents.blue
        NotificationSource.Backup -> Icons.Rounded.CloudDone to accents.teal
        NotificationSource.System -> Icons.Rounded.Info to accents.purple
    }
}

private fun Reminder.dueAtMillis(): Long =
    snoozedUntilMillis ?: pendingOccurrenceMillis ?: scheduledAtMillis

internal fun formatRelativeTime(timestampMillis: Long, nowMillis: Long, zone: ZoneId): String {
    val diff = nowMillis - timestampMillis
    return when {
        diff < 60_000L -> "Just now"
        diff < 60 * 60_000L -> "${diff / 60_000L}m ago"
        diff < 24 * 60 * 60_000L -> "${diff / (60 * 60_000L)}h ago"
        else -> {
            val date = Instant.ofEpochMilli(timestampMillis).atZone(zone)
            val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
            if (date.toLocalDate() == today.minusDays(1)) {
                "Yesterday · ${TimeFormat.format(date.hour, date.minute)}"
            } else {
                date.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))
            }
        }
    }
}
