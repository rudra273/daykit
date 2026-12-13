@file:OptIn(ExperimentalMaterial3Api::class)

package com.daykit.feature.reminder.ui

import com.daykit.core.util.TimeFormat
import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Remove
import com.daykit.core.designsystem.MinTouchTarget
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daykit.AppContainer
import com.daykit.navigation.QuickAction
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppAlertDialog
import com.daykit.core.designsystem.components.AppBottomSheet
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppFab
import com.daykit.core.designsystem.components.AppTextField
import com.daykit.core.designsystem.components.AppTopBar
import com.daykit.core.designsystem.components.DestructiveButton
import com.daykit.core.designsystem.components.EmptyState
import com.daykit.core.designsystem.components.LoadingIndicator
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.components.rememberErrorReporter
import com.daykit.core.designsystem.components.SecondaryButton
import com.daykit.core.designsystem.extendedColors
import com.daykit.feature.reminder.data.Reminder
import com.daykit.feature.reminder.data.ReminderOccurrence
import com.daykit.feature.reminder.data.ReminderRecurrence
import com.daykit.feature.reminder.data.ReminderFrequency
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.feature.focus.ui.FocusWeekdayPicker
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

@Composable
fun ReminderScreen(
    container: AppContainer,
    onBack: (() -> Unit)?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val errors = rememberErrorReporter(scope)
    val reminders by container.reminderRepository
        .observeReminders()
        .collectAsStateWithLifecycle(initialValue = null)
    var addOpen by rememberSaveable { mutableStateOf(false) }
    val quickAction by container.pendingQuickAction.collectAsStateWithLifecycle()
    LaunchedEffect(quickAction) {
        val request = quickAction
        if (request?.action == QuickAction.AddReminder) {
            addOpen = true
            container.pendingQuickAction.compareAndSet(request, null)
        }
    }
    var editReminder by remember { mutableStateOf<Reminder?>(null) }
    var actionReminder by remember { mutableStateOf<Reminder?>(null) }
    var deleteReminder by remember { mutableStateOf<Reminder?>(null) }
    var actionHistory by remember { mutableStateOf<List<ReminderOccurrence>>(emptyList()) }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    fun complete(reminder: Reminder) {
        errors.launchGuarded("Couldn't complete that reminder.") {
            container.reminderRepository.markComplete(reminder.reminderId)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { Column { AppTopBar(title = "Reminders", onBack = onBack); ReminderPermissionNotice() } },
        snackbarHost = { SnackbarHost(errors.host) },
        floatingActionButton = {
            if (reminders?.isNotEmpty() == true) {
                AppFab(icon = Icons.Rounded.Add, contentDescription = "Add reminder", onClick = { addOpen = true })
            }
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when (val current = reminders) {
                null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
                else -> ReminderContent(
                    reminders = current,
                    listState = listState,
                    onComplete = ::complete,
                    onAdd = { addOpen = true },
                    onLongPress = {
                        actionReminder = it
                        actionHistory = emptyList()
                        scope.launch {
                            val loaded = container.reminderRepository.getOccurrenceHistory(it.reminderId)
                            if (actionReminder?.reminderId == it.reminderId) actionHistory = loaded
                        }
                    },
                )
            }
        }
    }

    if (addOpen) {
        ReminderFormSheet(
            heading = "New reminder",
            confirmText = "Add reminder",
            initial = null,
            onDismiss = { addOpen = false },
            onSave = { title, scheduledAtMillis, recurrence ->
                errors.launchGuarded(
                    failureMessage = "Couldn't save that reminder.",
                ) {
                    container.reminderRepository.addReminder(title, scheduledAtMillis, recurrence)
                    requestNotificationPermissionIfNeeded(context as? Activity)
                    addOpen = false
                }
            },
        )
    }

    editReminder?.let { editing ->
        ReminderFormSheet(
            heading = "Edit reminder",
            confirmText = "Save changes",
            initial = editing,
            onDismiss = { editReminder = null },
            onSave = { title, scheduledAtMillis, recurrence ->
                errors.launchGuarded(
                    failureMessage = "Couldn't save your changes.",
                ) {
                    val updated = container.reminderRepository
                        .updateReminder(editing.reminderId, title, scheduledAtMillis, recurrence)
                    if (updated != null) {
                        requestNotificationPermissionIfNeeded(context as? Activity)
                    }
                    editReminder = null
                }
            },
        )
    }

    actionReminder?.let { reminder ->
        ReminderActionSheet(
            reminder = reminder,
            history = actionHistory,
            onDismiss = { actionReminder = null },
            onEdit = {
                actionReminder = null
                editReminder = reminder
            },
            onDelete = {
                actionReminder = null
                deleteReminder = reminder
            },
            onSkipNext = {
                actionReminder = null
                errors.launchGuarded("Couldn't skip that occurrence.") {
                    container.reminderRepository.skipNext(reminder.reminderId)
                }
            },
            onTogglePause = {
                actionReminder = null
                errors.launchGuarded("Couldn't update that reminder.") {
                    container.reminderRepository.setPaused(reminder.reminderId, !reminder.paused)
                }
            },
        )
    }

    deleteReminder?.let { reminder ->
        AppAlertDialog(
            onDismissRequest = { deleteReminder = null },
            title = "Delete reminder",
            text = "Remove \"${reminder.title}\"?",
            confirmText = "Delete",
            destructiveConfirm = true,
            onConfirm = {
                deleteReminder = null
                errors.launchGuarded("Couldn't delete that reminder.") {
                    container.reminderRepository.deleteReminder(reminder.reminderId)
                }
            },
        )
    }
}

@Composable
private fun ReminderContent(
    reminders: List<Reminder>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onComplete: (Reminder) -> Unit,
    onAdd: () -> Unit,
    onLongPress: (Reminder) -> Unit,
) {
    if (reminders.isEmpty()) {
        Column(Modifier.fillMaxSize()) {
            EmptyState(
                icon = Icons.Rounded.NotificationsActive,
                title = "No reminders yet",
                description = "Create a reminder that stays visible until you complete it.",
                actionText = "Add reminder",
                onAction = onAdd,
                modifier = Modifier.padding(top = Spacing.xxl),
            )
        }
        return
    }

    val now = System.currentTimeMillis()
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var statusFilter by rememberSaveable { mutableStateOf(ReminderStatusFilter.All) }

    val showFilterControls = reminders.size >= 5 || searchQuery.isNotBlank() || statusFilter != ReminderStatusFilter.All
    val filteredReminders = remember(reminders, searchQuery, statusFilter) {
        val q = searchQuery.trim()
        reminders.filter { r ->
            val matchesQuery = q.isEmpty() || r.title.contains(q, ignoreCase = true)
            val matchesStatus = when (statusFilter) {
                ReminderStatusFilter.All -> true
                ReminderStatusFilter.Active -> !r.completed
                ReminderStatusFilter.Completed -> r.completed
            }
            matchesQuery && matchesStatus
        }
    }

    val effectiveMillis: (Reminder) -> Long = {
        it.pendingOccurrenceMillis ?: it.snoozedUntilMillis ?: it.scheduledAtMillis
    }
    val active = filteredReminders.filter { !it.completed && !it.paused }.sortedBy(effectiveMillis)
    val paused = filteredReminders.filter { !it.completed && it.paused }.sortedBy(effectiveMillis)
    val completed = filteredReminders.filter { it.completed }.sortedByDescending { it.scheduledAtMillis }
    val startOfTomorrow = LocalDate.now().plusDays(1)
        .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    val overdue = active.filter { effectiveMillis(it) < now }
    val today = active.filter { effectiveMillis(it) in now until startOfTomorrow }
    val upcoming = active.filter { effectiveMillis(it) >= startOfTomorrow }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Spacing.lg, end = Spacing.lg,
            top = 10.dp, bottom = Spacing.xxl + 72.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (showFilterControls) {
            item(key = "reminder-search-filter") {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    AppTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = "Search reminders…",
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.extendedColors.textMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        trailingIcon = if (searchQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Clear search",
                                        tint = MaterialTheme.extendedColors.textMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        } else {
                            null
                        },
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        ReminderStatusFilter.entries.forEach { filter ->
                            FilterChipButton(
                                text = filter.label,
                                selected = statusFilter == filter,
                                onClick = { statusFilter = filter },
                            )
                        }
                    }
                }
            }
        }
        if (filteredReminders.isEmpty()) {
            item(key = "reminder-no-matches") {
                EmptyState(
                    icon = Icons.Rounded.Search,
                    title = "No matching reminders",
                    description = "Try a different search term or filter.",
                    modifier = Modifier.padding(top = Spacing.lg),
                )
            }
        }
        section("Overdue", overdue, accentDanger = true, first = true, onComplete, onLongPress)
        section("Today", today, accentDanger = false, first = overdue.isEmpty(), onComplete, onLongPress)
        section(
            "Upcoming",
            upcoming,
            accentDanger = false,
            first = overdue.isEmpty() && today.isEmpty(),
            onComplete,
            onLongPress,
        )
        section(
            "Paused",
            paused,
            accentDanger = false,
            first = overdue.isEmpty() && today.isEmpty() && upcoming.isEmpty(),
            onComplete,
            onLongPress,
        )
        if (completed.isNotEmpty()) {
            item {
                Text(
                    text = "Completed",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.extendedColors.textMuted,
                    modifier = Modifier.padding(
                        top = if (active.isEmpty() && paused.isEmpty()) 0.dp else Spacing.sm,
                        start = Spacing.xs,
                    ),
                )
            }
            items(completed, key = { it.reminderId }) { r ->
                ReminderRow(reminder = r, accentDanger = false, onComplete = { onComplete(r) }, onLongPress = { onLongPress(r) })
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(
    title: String,
    reminders: List<Reminder>,
    accentDanger: Boolean,
    first: Boolean,
    onComplete: (Reminder) -> Unit,
    onLongPress: (Reminder) -> Unit,
) {
    if (reminders.isEmpty()) return
    item(key = "header-$title") {
        SectionHeaderRow(
            title = title,
            count = reminders.size,
            danger = accentDanger,
            topPadding = if (first) 0.dp else Spacing.sm,
        )
    }
    items(reminders, key = { it.reminderId }) { r ->
        ReminderRow(reminder = r, accentDanger = accentDanger, onComplete = { onComplete(r) }, onLongPress = { onLongPress(r) })
    }
}

@Composable
private fun SectionHeaderRow(
    title: String,
    count: Int,
    danger: Boolean,
    topPadding: androidx.compose.ui.unit.Dp,
) {
    Row(
        modifier = Modifier.padding(top = topPadding, start = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.extendedColors.textMuted,
        )
        Spacer(Modifier.size(Spacing.sm))
        Text(
            text = "$count",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.extendedColors.textMuted,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReminderRow(
    reminder: Reminder,
    accentDanger: Boolean,
    onComplete: () -> Unit,
    onLongPress: () -> Unit,
) {
    AppCard(
        modifier = Modifier.combinedClickable(onClick = onLongPress, onLongClick = onLongPress),
        contentPadding = PaddingValues(Spacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Tap-to-complete circle
            if (reminder.completed || reminder.paused) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (reminder.paused) Icons.Rounded.Pause else Icons.Rounded.Check,
                        contentDescription = if (reminder.paused) "Paused" else null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .border(
                            2.dp,
                            if (accentDanger) MaterialTheme.colorScheme.error else MaterialTheme.extendedColors.textMuted,
                            CircleShape,
                        )
                        .clickable(onClick = onComplete),
                )
            }
            Spacer(Modifier.size(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    text = reminder.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (reminder.completed) MaterialTheme.extendedColors.textMuted else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (reminder.completed) TextDecoration.LineThrough else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val displayMillis = if (!reminder.completed && !reminder.paused) {
                    reminder.pendingOccurrenceMillis ?: reminder.snoozedUntilMillis ?: reminder.scheduledAtMillis
                } else {
                    reminder.scheduledAtMillis
                }
                val statePrefix = when {
                    reminder.paused -> "Paused · "
                    reminder.snoozedUntilMillis != null && reminder.pendingOccurrenceMillis == null -> "Snoozed · "
                    else -> ""
                }
                Text(
                    text = statePrefix +
                        "${relativeText(displayMillis)} · ${displayMillis.toAbsoluteText()}" +
                        (reminder.recurrence?.let { "\n${it.describe()}" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (accentDanger) MaterialTheme.colorScheme.error else MaterialTheme.extendedColors.textMuted,
                )
            }
        }
    }
}

@Composable
private fun ReminderActionSheet(
    reminder: Reminder,
    history: List<ReminderOccurrence>,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onSkipNext: () -> Unit,
    onTogglePause: () -> Unit,
) {
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                reminder.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                reminder.scheduledAtMillis.toAbsoluteText(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.extendedColors.textMuted,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), modifier = Modifier.fillMaxWidth()) {
                SecondaryButton(text = "Edit", modifier = Modifier.weight(1f), onClick = onEdit)
                DestructiveButton(text = "Delete", modifier = Modifier.weight(1f), onClick = onDelete)
            }
            if (!reminder.completed) {
                if (reminder.recurrence != null) {
                    SecondaryButton(
                        text = if (reminder.paused) "Resume series" else "Pause series",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onTogglePause,
                    )
                }
                if (!reminder.paused) {
                    SecondaryButton(text = "Skip next", modifier = Modifier.fillMaxWidth(), onClick = onSkipNext)
                }
            }
            if (history.isNotEmpty()) {
                Text("Recent activity", style = MaterialTheme.typography.titleSmall)
                history.take(5).forEach { occurrence ->
                    Text(
                        "${occurrence.action.name.lowercase().replaceFirstChar(Char::uppercase)} · ${occurrence.occurrenceMillis.toAbsoluteText()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.extendedColors.textMuted,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReminderFormSheet(
    heading: String,
    confirmText: String,
    initial: Reminder?,
    onDismiss: () -> Unit,
    onSave: (String, Long, ReminderRecurrence?) -> Unit,
) {
    val zone = remember(initial) { ZoneId.of(initial?.recurrence?.zoneId ?: ZoneId.systemDefault().id) }
    val default = remember(initial) {
        initial?.let {
            Instant.ofEpochMilli(it.scheduledAtMillis).atZone(zone).toLocalDateTime()
        } ?: LocalDateTime.now().plusMinutes(5).withSecond(0).withNano(0)
    }
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var date by remember { mutableStateOf(default.toLocalDate()) }
    var time by remember { mutableStateOf(default.toLocalTime()) }

    var dateOpen by remember { mutableStateOf(false) }
    var timeOpen by remember { mutableStateOf(false) }

    var frequency by remember { mutableStateOf(initial?.recurrence?.frequency) }
    var interval by remember { mutableStateOf(initial?.recurrence?.interval ?: 1) }
    var detailsOpen by remember { mutableStateOf(false) }
    var weekdays by remember { mutableStateOf(initial?.recurrence?.weekdays?.takeIf { it != 0 } ?: (1 shl (date.dayOfWeek.value - 1))) }
    var endDate by remember { mutableStateOf(initial?.recurrence?.untilEpochDay?.let(LocalDate::ofEpochDay)) }
    var endOpen by remember { mutableStateOf(false) }
    val startMillis = LocalDateTime.of(date, time).atZone(zone).toInstant().toEpochMilli()
    val recurrence = frequency?.let { selected ->
        runCatching {
            val old = initial?.recurrence
            val anchor = if (initial?.scheduledAtMillis == startMillis && old?.frequency == selected &&
                old.interval == interval && old.weekdays == weekdays) old.anchorMillis else startMillis
            ReminderRecurrence(selected, interval, weekdays, endDate?.toEpochDay(), zone.id, anchor)
        }.getOrNull()
    }
    val scheduledAtMillis = if (frequency == null) startMillis else recurrence?.nextAfter(startMillis - 1)
    val canSave = title.trim().isNotBlank() && scheduledAtMillis != null && scheduledAtMillis > System.currentTimeMillis()

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.padding(horizontal = Spacing.xl).padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                text = heading,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            AppTextField(
                value = title,
                onValueChange = { title = it.take(80) },
                label = "Reminder",
                placeholder = "What should we remind you about?",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            Text(
                text = "When",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.extendedColors.textMuted,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                QuickReminderPreset.entries.forEach { preset ->
                    FilterChipButton(
                        text = preset.label,
                        selected = false,
                        onClick = {
                            val target = computeQuickReminderTime(LocalDateTime.now(), preset)
                            date = target.toLocalDate()
                            time = target.toLocalTime()
                        },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                SecondaryButton(
                    text = date.format(DateTimeFormatter.ofPattern("dd MMM yyyy")),
                    modifier = Modifier.weight(1f),
                    leadingIcon = { Icon(Icons.Rounded.Event, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    onClick = { dateOpen = true },
                )
                SecondaryButton(
                    text = time.format(TimeFormat.formatter()),
                    modifier = Modifier.weight(1f),
                    leadingIcon = { Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    onClick = { timeOpen = true },
                )
            }
            Text(
                text = "Repeat",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.extendedColors.textMuted,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                FilterChipButton(text = "Once", selected = frequency == null, onClick = { frequency = null })
                ReminderFrequency.entries.forEach { option ->
                    FilterChipButton(text = option.displayName(),
                        selected = frequency == option, onClick = { frequency = option })
                }
            }
            frequency?.let { selected ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text("Every", color = MaterialTheme.colorScheme.onSurface)
                    IntervalButton(Icons.Rounded.Remove, "Fewer", enabled = interval > 1) { interval -= 1 }
                    Text(
                        interval.toString(),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(min = 32.dp),
                    )
                    IntervalButton(Icons.Rounded.Add, "More", enabled = interval < 999) { interval += 1 }
                    Text(
                        if (interval == 1) selected.intervalUnit().removeSuffix("s") else selected.intervalUnit(),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (selected == ReminderFrequency.WEEKLY) {
                    FocusWeekdayPicker(daysMask = weekdays, onDaysMaskChange = { weekdays = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text("Ends", color = MaterialTheme.colorScheme.onSurface)
                    FilterChipButton(text = "Never", selected = endDate == null, onClick = { endDate = null })
                    FilterChipButton(
                        text = endDate?.format(DateTimeFormatter.ofPattern("d MMM yyyy")) ?: "On a date",
                        selected = endDate != null,
                        onClick = { endOpen = true },
                    )
                }
                AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(Spacing.md)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                recurrence?.describe() ?: "Pick at least one day.",
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            scheduledAtMillis?.let {
                                Text(
                                    "Next: ${it.toAbsoluteText()}",
                                    color = MaterialTheme.extendedColors.textMuted,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        IconButton(onClick = { detailsOpen = !detailsOpen }, modifier = Modifier.size(32.dp)) {
                            Icon(
                                Icons.Outlined.Info,
                                contentDescription = if (detailsOpen) "Hide details" else "How repeating works",
                                tint = MaterialTheme.extendedColors.textMuted,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (detailsOpen) {
                        Spacer(Modifier.height(Spacing.sm))
                        Text(
                            buildString {
                                append("Completing a reminder ticks off one occurrence; delete it to stop the series.")
                                if (selected == ReminderFrequency.MONTHLY || selected == ReminderFrequency.YEARLY) {
                                    append(" If a month is too short, it uses the last day.")
                                }
                                append(" Time zone: ${zone.id}.")
                            },
                            color = MaterialTheme.extendedColors.textMuted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            val problem = when {
                title.trim().isBlank() -> null
                recurrence == null && frequency != null -> "Pick at least one day, and an end date after the start."
                scheduledAtMillis == null || scheduledAtMillis <= System.currentTimeMillis() -> "That time has already passed. Pick a later one."
                else -> null
            }
            Text(
                text = problem ?: "Alerts 10 minutes before and stays until you tap complete.",
                style = MaterialTheme.typography.bodySmall,
                color = if (problem != null) MaterialTheme.colorScheme.error else MaterialTheme.extendedColors.textMuted,
            )
            PrimaryButton(
                text = confirmText,
                modifier = Modifier.fillMaxWidth(),
                enabled = canSave,
                onClick = { if (canSave) onSave(title, scheduledAtMillis!!, recurrence) },
            )
        }
    }

    if (dateOpen) {
        val state = rememberDatePickerState(initialSelectedDateMillis = date.toMillis())
        DatePickerDialog(
            onDismissRequest = { dateOpen = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { date = it.toLocalDate() }
                    dateOpen = false
                }) { Text("Select") }
            },
            dismissButton = { TextButton(onClick = { dateOpen = false }) { Text("Cancel") } },
            colors = DatePickerDefaults.colors(containerColor = MaterialTheme.extendedColors.card),
        ) {
            DatePicker(state = state)
        }
    }

    if (endOpen) {
        val state = rememberDatePickerState(initialSelectedDateMillis = (endDate ?: date).toMillis())
        DatePickerDialog(onDismissRequest = { endOpen = false }, confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { endDate = it.toLocalDate() }
                endOpen = false
            }) { Text("Select") }
        }, dismissButton = { TextButton(onClick = { endOpen = false }) { Text("Cancel") } }) {
            DatePicker(state = state)
        }
    }

    if (timeOpen) {
        TimePickerDialog(
            onDismiss = { timeOpen = false },
            onConfirm = { h, m ->
                time = LocalTime.of(h, m)
                timeOpen = false
            },
            initialHour = time.hour,
            initialMinute = time.minute,
        )
    }
}

@Composable
private fun TimePickerDialog(
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit,
    initialHour: Int,
    initialMinute: Int,
) {
    val state = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = TimeFormat.is24Hour(),
    )
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.extendedColors.card,
        shape = MaterialTheme.shapes.large,
        title = { Text("Pick a time", style = MaterialTheme.typography.titleLarge) },
        text = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TimePicker(state = state)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour, state.minute) }) { Text("Set") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.extendedColors.textMuted)
            }
        },
    )
}

private fun relativeText(millis: Long): String {
    val now = System.currentTimeMillis()
    val diff = millis - now
    val abs = kotlin.math.abs(diff)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(abs)
    val hours = TimeUnit.MILLISECONDS.toHours(abs)
    val days = TimeUnit.MILLISECONDS.toDays(abs)
    val phrase = when {
        minutes < 1 -> "now"
        minutes < 60 -> "$minutes min"
        hours < 24 -> "$hours hr"
        else -> "$days day${if (days == 1L) "" else "s"}"
    }
    return if (diff < 0) "$phrase overdue" else "in $phrase"
}

private fun Long.toAbsoluteText(): String {
    return Instant.ofEpochMilli(this)
        .atZone(ZoneId.systemDefault())
        .toLocalDateTime()
        .format(DateTimeFormatter.ofPattern("dd MMM yyyy, ${TimeFormat.pattern()}"))
}

private fun LocalDate.toMillis(): Long =
    atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toLocalDate(): LocalDate =
    Instant.ofEpochMilli(this).atZone(java.time.ZoneOffset.UTC).toLocalDate()

private fun requestNotificationPermissionIfNeeded(activity: Activity?) {
    if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    if (ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
    ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 51)
}

@Composable
private fun IntervalButton(icon: ImageVector, contentDescription: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .size(MinTouchTarget)
            .clip(CircleShape)
            .background(MaterialTheme.extendedColors.inputField),
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.extendedColors.textMuted,
            modifier = Modifier.size(20.dp),
        )
    }
}

private fun ReminderFrequency.displayName(): String = when (this) {
    ReminderFrequency.MINUTELY -> "Minutes"
    ReminderFrequency.HOURLY -> "Hours"
    ReminderFrequency.DAILY -> "Daily"
    ReminderFrequency.WEEKLY -> "Weekly"
    ReminderFrequency.MONTHLY -> "Monthly"
    ReminderFrequency.YEARLY -> "Yearly"
}

private fun ReminderFrequency.intervalUnit(): String = when (this) {
    ReminderFrequency.MINUTELY -> "minutes"
    ReminderFrequency.HOURLY -> "hours"
    ReminderFrequency.DAILY -> "days"
    ReminderFrequency.WEEKLY -> "weeks"
    ReminderFrequency.MONTHLY -> "months"
    ReminderFrequency.YEARLY -> "years"
}

private enum class ReminderStatusFilter(val label: String) {
    All("All"),
    Active("Active"),
    Completed("Completed"),
}

internal enum class QuickReminderPreset(val label: String) {
    In15Min("+15m"),
    In1Hour("+1h"),
    Tonight8Pm("Tonight 8 PM"),
    Tomorrow9Am("Tomorrow 9 AM"),
}

internal fun computeQuickReminderTime(now: LocalDateTime, preset: QuickReminderPreset): LocalDateTime {
    val cleanNow = now.withSecond(0).withNano(0)
    return when (preset) {
        QuickReminderPreset.In15Min -> cleanNow.plusMinutes(15)
        QuickReminderPreset.In1Hour -> cleanNow.plusHours(1)
        QuickReminderPreset.Tonight8Pm -> {
            val tonight = LocalDateTime.of(cleanNow.toLocalDate(), LocalTime.of(20, 0))
            if (tonight.isAfter(cleanNow)) tonight else tonight.plusDays(1)
        }
        QuickReminderPreset.Tomorrow9Am -> {
            LocalDateTime.of(cleanNow.toLocalDate().plusDays(1), LocalTime.of(9, 0))
        }
    }
}
