@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.daykit.feature.habit.ui

import com.daykit.core.util.TimeFormat
import com.daykit.core.util.WeekDays
import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Numbers
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import com.daykit.core.designsystem.components.AppSlider
import com.daykit.core.designsystem.components.AppSwitch
import com.daykit.core.designsystem.tabularNums
import androidx.compose.material3.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daykit.AppContainer
import com.daykit.core.designsystem.MinTouchTarget
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.asAccentContainer
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppAlertDialog
import com.daykit.core.designsystem.components.AppBottomSheet
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppFab
import com.daykit.core.designsystem.components.AppTextField
import com.daykit.core.designsystem.components.AppTextButton
import com.daykit.core.designsystem.components.AppTopBar
import com.daykit.core.designsystem.components.EmptyState
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.core.designsystem.components.LoadingIndicator
import com.daykit.core.designsystem.components.rememberErrorReporter
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.components.SecondaryButton
import com.daykit.core.designsystem.components.SectionHeader
import com.daykit.core.designsystem.components.StatTile
import com.daykit.feature.habit.data.Habit
import com.daykit.feature.habit.data.HabitDashboard
import com.daykit.feature.habit.data.HabitGoalType
import com.daykit.feature.habit.data.HabitKind
import com.daykit.feature.habit.data.HabitLog
import com.daykit.feature.habit.reminder.HabitReminderScheduler
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val quotes = listOf(
    "What are you capable of?",
    "The problem is, you think you have time.",
    "You do not always need a logical reason to begin.",
    "Everything is a win when the goal is to experience.",
    "Everything may be against you, but you have the madness to continue.",
    "Remember who you are.",
    "It is never too late to rebuild yourself.",
    "Do the next honest minute.",
    "Your future is listening to what you repeat today.",
    "Discipline is just self-respect with a schedule.",
    "Become undeniable, quietly.",
    "Tiny proof beats perfect intention.",
)

@Composable
fun HabitScreen(
    container: AppContainer,
    onBack: (() -> Unit)?,
) {
    val errors = rememberErrorReporter()
    val context = LocalContext.current
    val scheduler = remember(context) { HabitReminderScheduler(context) }
    val dashboard by container.habitRepository
        .observeDashboard()
        .collectAsStateWithLifecycle(initialValue = null)
    var progressOpen by remember { mutableStateOf(false) }
    var quitDetailId by remember { mutableStateOf<String?>(null) }
    var addOpen by remember { mutableStateOf(false) }
    var addKind by remember { mutableStateOf(HabitKind.Build) }
    var editHabit by remember { mutableStateOf<Habit?>(null) }
    var deleteHabit by remember { mutableStateOf<Habit?>(null) }
    var logHabit by remember { mutableStateOf<Habit?>(null) }
    var relapseHabit by remember { mutableStateOf<Habit?>(null) }
    var progressPeriod by remember { mutableStateOf(ProgressPeriod.Month) }
    var progressAnchor by remember { mutableStateOf(LocalDate.now()) }
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    val nestedUiOpen = addOpen || editHabit != null || deleteHabit != null || logHabit != null ||
        relapseHabit != null || progressOpen || quitDetailId != null

    BackHandler(enabled = !nestedUiOpen && onBack != null) { onBack?.invoke() }

    when {
        addOpen -> HabitEditorPage(
            habit = null,
            initialKind = addKind,
            onDismiss = { addOpen = false },
            onSave = { draft ->
                errors.launchGuarded(
                    failureMessage = "Couldn't save that habit.",
                    onFailure = { addOpen = false },
                ) {
                    val habit = container.habitRepository.addHabit(
                        name = draft.name,
                        kind = draft.kind,
                        goalType = draft.goalType,
                        targetMinutes = draft.targetMinutes,
                        targetCount = draft.targetCount,
                        unitLabel = draft.unitLabel,
                        colorIndex = draft.colorIndex,
                        reminderEnabled = draft.reminderEnabled,
                        reminderHour = draft.reminderHour,
                        reminderMinute = draft.reminderMinute,
                    )
                    scheduler.schedule(habit)
                    requestNotificationPermissionIfNeeded(context as? Activity)
                    addOpen = false
                }
            },
        )

        editHabit != null -> {
            val habit = editHabit
            if (habit != null) {
                HabitEditorPage(
                    habit = habit,
                    initialKind = habit.kind,
                    onDismiss = { editHabit = null },
                    onDelete = {
                        editHabit = null
                        deleteHabit = habit
                    },
                    onSave = { draft ->
                        errors.launchGuarded(
                            failureMessage = "Couldn't save your changes.",
                            onFailure = { editHabit = null },
                        ) {
                            container.habitRepository.updateHabit(
                                habitId = habit.habitId,
                                name = draft.name,
                                goalType = draft.goalType,
                                targetMinutes = draft.targetMinutes,
                                targetCount = draft.targetCount,
                                unitLabel = draft.unitLabel,
                                colorIndex = draft.colorIndex,
                                reminderEnabled = draft.reminderEnabled,
                                reminderHour = draft.reminderHour,
                                reminderMinute = draft.reminderMinute,
                                active = draft.active,
                            )
                            scheduler.schedule(
                                habit.copy(
                                    name = draft.name,
                                    goalType = draft.goalType,
                                    targetMinutes = draft.targetMinutes,
                                    targetCount = draft.targetCount,
                                    unitLabel = draft.unitLabel,
                                    colorIndex = draft.colorIndex,
                                    reminderEnabled = draft.reminderEnabled,
                                    reminderHour = draft.reminderHour,
                                    reminderMinute = draft.reminderMinute,
                                    active = draft.active,
                                ),
                            )
                            requestNotificationPermissionIfNeeded(context as? Activity)
                            editHabit = null
                        }
                    },
                )
            }
        }

        progressOpen -> HabitProgressPage(
            dashboard = dashboard,
            period = progressPeriod,
            anchor = progressAnchor,
            onBack = { progressOpen = false },
            onPeriodChange = { period ->
                progressPeriod = period
                // Switching Week <-> Month can land the anchor outside the navigable range.
                val current = dashboard
                if (current != null) {
                    progressAnchor = clampAnchor(progressAnchor, earliestHistoryDate(current), current.today)
                }
            },
            onPrevious = {
                progressAnchor = when (progressPeriod) {
                    ProgressPeriod.Week -> progressAnchor.minusWeeks(1)
                    ProgressPeriod.Month -> progressAnchor.minusMonths(1)
                }
            },
            onNext = {
                progressAnchor = when (progressPeriod) {
                    ProgressPeriod.Week -> progressAnchor.plusWeeks(1)
                    ProgressPeriod.Month -> progressAnchor.plusMonths(1)
                }
            },
        )

        else -> HabitHome(
            snackbarHostState = errors.host,
            dashboard = dashboard,
            onBack = onBack,
            selectedDate = selectedDate,
            onSelectDate = { selectedDate = it },
            onOpenProgress = { progressOpen = true },
            onAdd = {
                addKind = HabitKind.Build
                addOpen = true
            },
            onOpenQuit = { quitDetailId = it.habitId },
            onLog = { habit ->
                if (habit.goalType == HabitGoalType.Check) {
                    val existing = dashboard?.logFor(habit.habitId, selectedDate)
                    val newChecked = !(existing?.completed ?: false)
                    val completed = isGoalComplete(habit, 0, 0, checked = newChecked)
                    errors.launchGuarded("Couldn't update that habit.") {
                        container.habitRepository.saveDailyProgress(
                            habitId = habit.habitId,
                            date = selectedDate,
                            minutes = 0,
                            progressCount = 0,
                            completed = completed,
                            note = existing?.note ?: "",
                        )
                    }
                } else {
                    logHabit = habit
                }
            },
            onEdit = { editHabit = it },
            onDelete = { deleteHabit = it },
        )
    }

    val current = dashboard
    val quitDetail = quitDetailId?.let { id -> current?.habits?.firstOrNull { it.habitId == id } }
    if (quitDetail != null && current != null) {
        QuitDetailSheet(
            habit = quitDetail,
            cleanDays = quitCleanDays(quitDetail, current.logs, current.today),
            best = bestQuitStreak(quitDetail, current.logs, current.today),
            relapses = current.relapsesFor(quitDetail.habitId).size,
            onDismiss = { quitDetailId = null },
            onRelapse = {
                quitDetailId = null
                relapseHabit = quitDetail
            },
            onEdit = {
                quitDetailId = null
                editHabit = quitDetail
            },
            onDelete = {
                quitDetailId = null
                deleteHabit = quitDetail
            },
        )
    }

    logHabit?.let { habit ->
        ProgressSheet(
            habit = habit,
            selectedDate = selectedDate,
            today = dashboard?.today ?: LocalDate.now(),
            existing = dashboard?.logFor(habit.habitId, selectedDate),
            onDismiss = { logHabit = null },
            onSave = { minutes, count, note ->
                val completed = isGoalComplete(habit, minutes, count, checked = true)
                errors.launchGuarded(
                    failureMessage = "Couldn't save your progress.",
                    onFailure = { logHabit = null },
                ) {
                    container.habitRepository.saveDailyProgress(
                        habitId = habit.habitId,
                        date = selectedDate,
                        minutes = minutes,
                        progressCount = count,
                        completed = completed,
                        note = note,
                    )
                    logHabit = null
                }
            },
        )
    }

    relapseHabit?.let { habit ->
        RelapseSheet(
            habit = habit,
            onDismiss = { relapseHabit = null },
            onSave = { note ->
                errors.launchGuarded(
                    failureMessage = "Couldn't record that.",
                    onFailure = { relapseHabit = null },
                ) {
                    container.habitRepository.addRelapse(habit.habitId, LocalDate.now(), note)
                    relapseHabit = null
                }
            },
        )
    }

    deleteHabit?.let { habit ->
        AppAlertDialog(
            onDismissRequest = { deleteHabit = null },
            title = "Delete ${habit.name}?",
            text = "This removes the habit and all of its check-in history.",
            confirmText = "Delete",
            destructiveConfirm = true,
            onConfirm = {
                deleteHabit = null
                errors.launchGuarded("Couldn't delete that habit.") {
                    scheduler.cancel(habit.habitId)
                    container.habitRepository.deleteHabit(habit.habitId)
                }
            },
        )
    }
}

@Composable
private fun HabitHome(
    snackbarHostState: SnackbarHostState,
    dashboard: HabitDashboard?,
    onBack: (() -> Unit)?,
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    onOpenProgress: () -> Unit,
    onAdd: () -> Unit,
    onOpenQuit: (Habit) -> Unit,
    onLog: (Habit) -> Unit,
    onEdit: (Habit) -> Unit,
    onDelete: (Habit) -> Unit,
) {
    val listState = rememberLazyListState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppTopBar(title = "Habits", onBack = onBack) {
                IconButton(onClick = onOpenProgress, modifier = Modifier.size(MinTouchTarget)) {
                    Icon(
                        Icons.Rounded.Insights,
                        contentDescription = "Progress",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        },
        floatingActionButton = {
            if (dashboard?.habits?.isNotEmpty() == true) {
                AppFab(
                    icon = Icons.Rounded.Add,
                    contentDescription = "Add habit",
                    onClick = onAdd,
                )
            }
        },
    ) { innerPadding ->
        when (val current = dashboard) {
            null -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                LoadingIndicator()
            }

            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + Spacing.md,
                    start = Spacing.lg,
                    end = Spacing.lg,
                    bottom = innerPadding.calculateBottomPadding() + 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                todayItems(
                    dashboard = current,
                    selectedDate = selectedDate,
                    onSelectDate = onSelectDate,
                    onLog = onLog,
                    onAdd = onAdd,
                            onOpenQuit = onOpenQuit,
                    onEdit = onEdit,
                    onDelete = onDelete,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// TODAY: check-in, breaking (quit) and paused habits on one page
// ---------------------------------------------------------------------------

private fun androidx.compose.foundation.lazy.LazyListScope.todayItems(
    dashboard: HabitDashboard,
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
    onLog: (Habit) -> Unit,
    onAdd: () -> Unit,
    onOpenQuit: (Habit) -> Unit,
    onEdit: (Habit) -> Unit,
    onDelete: (Habit) -> Unit,
) {
    if (dashboard.habits.isEmpty()) {
        item(key = "empty") {
            EmptyState(
                modifier = Modifier.padding(top = Spacing.xxl),
                icon = Icons.Rounded.Flag,
                title = "No habits yet",
                description = "Build one you want to repeat, like coding, gym or reading, or break one you want to stop.",
                actionText = "Add Habit",
                onAction = onAdd,
            )
        }
        return
    }

    item(key = "quote") { QuoteCard(dashboard = dashboard) }

    if (dashboard.buildHabits.isNotEmpty()) {
        item(key = "datestrip") {
            DateStrip(
                dashboard = dashboard,
                selectedDate = selectedDate,
                onSelectDate = onSelectDate,
            )
        }
        item(key = "daySummary") {
            DaySummaryHeader(
                dashboard = dashboard,
                selectedDate = selectedDate,
                onBackToToday = { onSelectDate(dashboard.today) },
            )
        }
        items(dashboard.buildHabits, key = { it.habitId }) { habit ->
            DailyHabitRow(
                habit = habit,
                log = dashboard.logFor(habit.habitId, selectedDate),
                streak = buildStreak(habit, dashboard.logs, selectedDate),
                onClick = { onLog(habit) },
                onEdit = { onEdit(habit) },
                onDelete = { onDelete(habit) },
            )
        }
    }

    if (dashboard.quitHabits.isNotEmpty()) {
        item(key = "breakingHeader") { SectionHeader(text = "Breaking") }
        items(dashboard.quitHabits.chunked(2), key = { row -> "quit-" + row.first().habitId }) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), modifier = Modifier.fillMaxWidth()) {
                row.forEach { habit ->
                    QuitHabitTile(
                        habit = habit,
                        cleanDays = quitCleanDays(habit, dashboard.logs, dashboard.today),
                        best = bestQuitStreak(habit, dashboard.logs, dashboard.today),
                        onClick = { onOpenQuit(habit) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (row.size == 1 && dashboard.quitHabits.size > 1) Spacer(Modifier.weight(1f))
            }
        }
    }

    val paused = dashboard.habits.filterNot { it.active }
    if (paused.isNotEmpty()) {
        item(key = "pausedHeader") { SectionHeader(text = "Paused") }
        items(paused, key = { "paused-" + it.habitId }) { habit ->
            PausedHabitRow(
                habit = habit,
                onEdit = { onEdit(habit) },
                onDelete = { onDelete(habit) },
            )
        }
    }
}

@Composable
private fun DaySummaryHeader(
    dashboard: HabitDashboard,
    selectedDate: LocalDate,
    onBackToToday: () -> Unit,
) {
    val habits = dashboard.buildHabits
    val done = habits.count { isLogComplete(it, dashboard.logFor(it.habitId, selectedDate)) }
    val isToday = selectedDate == dashboard.today
    val label = dayLabel(selectedDate, dashboard.today)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                label,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "  ·  $done of ${habits.size} done",
                color = MaterialTheme.extendedColors.textMuted,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            if (!isToday) {
                FilterChipButton(text = "Back to today", selected = false, onClick = onBackToToday)
            }
        }
        LinearProgressIndicator(
            progress = { dayProgress(dashboard, selectedDate) },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(99.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.extendedColors.inputField,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
    }
}

@Composable
private fun HabitOverflowMenu(onEdit: () -> Unit, onDelete: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.size(MinTouchTarget)) {
            Icon(
                Icons.Rounded.MoreVert,
                contentDescription = "More options",
                tint = MaterialTheme.extendedColors.textMuted,
                modifier = Modifier.size(20.dp),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = MaterialTheme.extendedColors.card,
        ) {
            DropdownMenuItem(
                text = { Text("Edit") },
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(20.dp)) },
                onClick = {
                    expanded = false
                    onEdit()
                },
            )
            DropdownMenuItem(
                text = { Text("Delete", color = MaterialTheme.extendedColors.danger) },
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = null,
                        tint = MaterialTheme.extendedColors.danger,
                        modifier = Modifier.size(20.dp),
                    )
                },
                onClick = {
                    expanded = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun PausedHabitRow(habit: Habit, onEdit: () -> Unit, onDelete: () -> Unit) {
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onEdit,
        contentPadding = PaddingValues(start = Spacing.md, top = Spacing.xs, bottom = Spacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(habitColor(habit.colorIndex).copy(alpha = 0.5f)),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    habit.name,
                    color = MaterialTheme.extendedColors.textMuted,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (habit.kind == HabitKind.Quit) "Breaking" else habitGoalText(habit),
                    color = MaterialTheme.extendedColors.textMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
                HabitReminderTime(habit)
            }
            HabitOverflowMenu(onEdit = onEdit, onDelete = onDelete)
        }
    }
}

@Composable
private fun QuoteCard(dashboard: HabitDashboard) {
    val quote = remember(dashboard.today) { quotes[dashboard.today.dayOfYear % quotes.size] }
    val accent = MaterialTheme.extendedColors.accents.teal
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            AccentIconTile(
                icon = Icons.Rounded.SelfImprovement,
                accent = accent,
                size = 34.dp,
                iconSize = 18.dp,
            )
            Text(
                text = quote,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DateStrip(
    dashboard: HabitDashboard,
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
) {
    val today = dashboard.today
    val days = remember(today) { (0..6).map { today.minusDays(it.toLong()) } }
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(days, key = { it.toString() }) { date ->
            DateStripCell(
                date = date,
                progress = dayProgress(dashboard, date),
                selected = date == selectedDate,
                isToday = date == today,
                onClick = { onSelectDate(date) },
            )
        }
    }
}

@Composable
private fun DateStripCell(
    date: LocalDate,
    progress: Float,
    selected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.extendedColors.textMuted
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .clip(MaterialTheme.shapes.large)
            .then(
                if (selected) Modifier.border(1.dp, accent, MaterialTheme.shapes.large) else Modifier
            )
            .selectable(selected = selected, onClick = onClick, role = Role.Tab)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            date.format(DateTimeFormatter.ofPattern("EEE")),
            color = if (selected) accent else muted,
            style = MaterialTheme.typography.labelSmall,
        )
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(38.dp)) {
            CircularProgressIndicator(
                progress = { 1f },
                modifier = Modifier.size(38.dp),
                strokeWidth = 3.dp,
                color = MaterialTheme.extendedColors.inputField,
            )
            CircularProgressIndicator(
                progress = { progress },
                modifier = Modifier.size(38.dp),
                strokeWidth = 3.dp,
                color = accent,
            )
            Text(
                date.dayOfMonth.toString(),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
}

@Composable
private fun DailyHabitRow(
    habit: Habit,
    log: HabitLog?,
    streak: Int,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val completed = isLogComplete(habit, log)
    val progress = habitProgress(habit, log)
    val color = habitColor(habit.colorIndex)
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = PaddingValues(start = Spacing.md, top = Spacing.md, bottom = Spacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(if (completed) color else color.asAccentContainer()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (completed) Icons.Rounded.Check else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (completed) Color.White else color,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        habit.name,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${(progress * 100).roundToInt()}%",
                        color = MaterialTheme.extendedColors.textMuted,
                        style = MaterialTheme.typography.labelMedium.tabularNums,
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(99.dp)),
                    color = color,
                    trackColor = MaterialTheme.extendedColors.inputField,
                    gapSize = 0.dp,
                    drawStopIndicator = {},
                )
                FlowRow(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        progressText(habit, log),
                        color = MaterialTheme.extendedColors.textMuted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    HabitReminderTime(habit)
                    if (streak > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                Icons.Rounded.LocalFireDepartment,
                                contentDescription = null,
                                tint = MaterialTheme.extendedColors.accents.orange,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                "$streak",
                                color = MaterialTheme.extendedColors.textMuted,
                                style = MaterialTheme.typography.bodySmall.tabularNums,
                            )
                        }
                    }
                }
            }
            HabitOverflowMenu(onEdit = onEdit, onDelete = onDelete)
        }
    }
}

// ---------------------------------------------------------------------------
// PROGRESS PAGE
// ---------------------------------------------------------------------------

@Composable
private fun HabitProgressPage(
    dashboard: HabitDashboard?,
    period: ProgressPeriod,
    anchor: LocalDate,
    onBack: () -> Unit,
    onPeriodChange: (ProgressPeriod) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    BackHandler(onBack = onBack)
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar(title = "Progress", onBack = onBack) },
    ) { innerPadding ->
        when (dashboard) {
            null -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                LoadingIndicator()
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + Spacing.md,
                    start = Spacing.lg,
                    end = Spacing.lg,
                    bottom = innerPadding.calculateBottomPadding() + Spacing.xl,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                progressItems(
                    dashboard = dashboard,
                    period = period,
                    anchor = anchor,
                    onPeriodChange = onPeriodChange,
                    onPrevious = onPrevious,
                    onNext = onNext,
                )
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.progressItems(
    dashboard: HabitDashboard,
    period: ProgressPeriod,
    anchor: LocalDate,
    onPeriodChange: (ProgressPeriod) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    // One item, not several: the log index and the aggregates below have to share a
    // single composable scope or they would be recomputed per item and lost on recycle.
    item(key = "progressBody") {
        val window = remember(period, anchor) { progressWindow(period, anchor) }
        val earliest = remember(dashboard.habits, dashboard.logs) { earliestHistoryDate(dashboard) }
        val index = remember(dashboard.logs, window) { buildLogIndex(dashboard.logs, window) }
        val relapses = remember(dashboard.logs, window) { relapseDates(dashboard.logs, window) }
        val timeHabits = remember(dashboard.habits) { timeGoalHabits(dashboard) }
        val countHabits = remember(dashboard.habits) { countGoalHabits(dashboard) }

        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            if (dashboard.buildHabits.isEmpty()) {
                EmptyState(
                    modifier = Modifier.padding(top = Spacing.xxl),
                    icon = Icons.Rounded.Flag,
                    title = "No progress yet",
                    description = "Add a habit and check in — your stats, charts, and streaks show up here.",
                )
            } else {
                ProgressStatsRow(dashboard = dashboard, window = window, index = index)
                PeriodControlCard(
                    period = period,
                    label = window.label,
                    canGoBack = canNavigateBack(window, earliest),
                    canGoForward = canNavigateForward(window, dashboard.today),
                    onPeriodChange = onPeriodChange,
                    onPrevious = onPrevious,
                    onNext = onNext,
                )
                if (timeHabits.isNotEmpty()) {
                    val rows = remember(timeHabits, index, window) {
                        periodMinutesByHabit(timeHabits, index, window)
                    }
                    val bars = remember(timeHabits, index, window) {
                        dailyMinutesBars(timeHabits, index, window, dashboard.today)
                    }
                    TimeSpentCard(rows = rows, bars = bars, period = period)
                }
                if (countHabits.isNotEmpty()) {
                    val completions = remember(countHabits, index, window) {
                        periodCompletions(countHabits, index, window, dashboard.today)
                    }
                    CompletionsCard(rows = completions)
                }
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    when (period) {
                        ProgressPeriod.Month -> MonthHeatmap(
                            dashboard = dashboard,
                            month = window.month,
                            index = index,
                            relapseDates = relapses,
                        )
                        ProgressPeriod.Week -> WeeklyConsistencyCard(
                            dashboard = dashboard,
                            weekStart = window.start,
                            index = index,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressStatsRow(
    dashboard: HabitDashboard,
    window: ProgressWindow,
    index: HabitLogIndex,
) {
    val activeHabits = dashboard.buildHabits.size
    val windowPct = windowCompletionPercent(dashboard, index, window)
    // Best streak stays all-time — a window-scoped "best streak" would be misleading.
    val bestStreak = dashboard.buildHabits.maxOfOrNull { habit ->
        bestBuildStreak(habit, dashboard.logs, dashboard.today)
    } ?: 0
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), modifier = Modifier.fillMaxWidth()) {
        StatTile(
            label = "Active",
            value = activeHabits.toString(),
            accent = MaterialTheme.extendedColors.accents.blue,
            icon = Icons.Rounded.Flag,
            modifier = Modifier.weight(1f),
        )
        StatTile(
            label = window.period.statLabel,
            value = "$windowPct%",
            accent = MaterialTheme.extendedColors.accents.green,
            icon = Icons.Rounded.CheckCircle,
            modifier = Modifier.weight(1f),
        )
        StatTile(
            label = "Best streak",
            value = bestStreak.toString(),
            accent = MaterialTheme.extendedColors.accents.orange,
            icon = Icons.Rounded.LocalFireDepartment,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun PeriodControlCard(
    period: ProgressPeriod,
    label: String,
    canGoBack: Boolean,
    canGoForward: Boolean,
    onPeriodChange: (ProgressPeriod) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        SegmentedRow {
            ProgressPeriod.values().forEach { option ->
                SegmentOption(
                    text = option.title,
                    selected = period == option,
                    modifier = Modifier.weight(1f),
                    onClick = { onPeriodChange(option) },
                )
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        PeriodNavigatorRow(
            label = label,
            canGoBack = canGoBack,
            canGoForward = canGoForward,
            onPrevious = onPrevious,
            onNext = onNext,
        )
    }
}

@Composable
private fun PeriodNavigatorRow(
    label: String,
    canGoBack: Boolean,
    canGoForward: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val disabledTint = MaterialTheme.extendedColors.textMuted.copy(alpha = 0.4f)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        // Disabled rather than hidden, so the row never reflows at the ends of history.
        IconButton(onClick = onPrevious, enabled = canGoBack) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Previous",
                tint = if (canGoBack) MaterialTheme.colorScheme.onSurface else disabledTint,
            )
        }
        Text(
            label,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onNext, enabled = canGoForward) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "Next",
                tint = if (canGoForward) MaterialTheme.colorScheme.primary else disabledTint,
            )
        }
    }
}

@Composable
private fun TimeSpentCard(
    rows: List<HabitMinutesRow>,
    bars: List<DayMinutesBar>,
    period: ProgressPeriod,
) {
    val totalMinutes = rows.sumOf { it.minutes }
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                "Time spent",
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            Text(
                formatMinutes(totalMinutes),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        if (rows.isEmpty()) {
            Spacer(Modifier.height(Spacing.sm))
            Text(
                "No time logged this ${period.title.lowercase()}",
                color = MaterialTheme.extendedColors.textMuted,
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            Spacer(Modifier.height(Spacing.md))
            HabitMinutesBarList(rows = rows)
            Spacer(Modifier.height(Spacing.lg))
            DailyMinutesChart(bars = bars, period = period)
        }
    }
}

@Composable
private fun HabitMinutesBarList(rows: List<HabitMinutesRow>) {
    val maxMinutes = rows.firstOrNull()?.minutes?.coerceAtLeast(1) ?: 1
    val trackColor = MaterialTheme.extendedColors.inputField
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        rows.forEach { row ->
            val ratio = (row.minutes.toFloat() / maxMinutes).coerceIn(0.04f, 1f)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        row.name,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        formatMinutes(row.minutes),
                        color = MaterialTheme.extendedColors.textMuted,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(trackColor),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(ratio)
                            .height(8.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(row.color),
                    )
                }
            }
        }
    }
}

@Composable
private fun DailyMinutesChart(bars: List<DayMinutesBar>, period: ProgressPeriod) {
    // Reset the selection whenever the period changes out from under it.
    var selectedBar by remember(bars) { mutableStateOf<DayMinutesBar?>(null) }
    val maxMinutes = bars.maxOfOrNull { it.totalMinutes }?.coerceAtLeast(1) ?: 1
    val emptyColor = MaterialTheme.extendedColors.inputField
    val mutedColor = MaterialTheme.extendedColors.textMuted
    val barGap = if (period == ProgressPeriod.Week) 6.dp else 2.dp
    val plotHeight = 104.dp

    Text(
        text = selectedBar?.let { "${it.date.format(dayLabelFormatter)}: ${formatMinutes(it.totalMinutes)}" }
            ?: "Tap a bar for the day total",
        color = mutedColor,
        style = MaterialTheme.typography.bodySmall,
    )
    Spacer(Modifier.height(Spacing.sm))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(150.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(
            modifier = Modifier
                .width(42.dp)
                .height(126.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
        ) {
            Text(formatMinutes(maxMinutes), color = mutedColor, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            Text(formatMinutes(maxMinutes / 2), color = mutedColor, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            Text("0m", color = mutedColor, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        Spacer(Modifier.width(Spacing.sm))
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(barGap),
            verticalAlignment = Alignment.Bottom,
        ) {
            bars.forEach { bar ->
                val totalRatio = (bar.totalMinutes.toFloat() / maxMinutes).coerceIn(0.04f, 1f)
                val isSelected = selectedBar?.date == bar.date
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { selectedBar = if (isSelected) null else bar },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth().height(plotHeight),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        if (bar.totalMinutes <= 0) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(plotHeight * 0.04f)
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                    .background(emptyColor),
                            )
                        } else {
                            // Clip the whole stack, not each slice, so it reads as one rounded bar.
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(plotHeight * totalRatio)
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)),
                                verticalArrangement = Arrangement.Bottom,
                            ) {
                                bar.segments.forEach { segment ->
                                    val share = segment.minutes.toFloat() / bar.totalMinutes
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(share.coerceAtLeast(0.001f))
                                            .background(
                                                if (isSelected) segment.color else segment.color.copy(alpha = 0.85f),
                                            ),
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    // With 28-31 bars the day labels collide, so month mode thins them out.
                    val showLabel = period == ProgressPeriod.Week || bar.date.dayOfMonth % 5 == 1
                    Text(
                        text = if (showLabel) bar.label else "",
                        color = if (isSelected) MaterialTheme.colorScheme.primary else mutedColor,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun CompletionsCard(rows: List<CompletionRow>) {
    val totalDone = rows.sumOf { it.completed }
    val totalPossible = rows.sumOf { it.possible }
    val trackColor = MaterialTheme.extendedColors.inputField
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Completions",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    if (totalPossible == 0) "Nothing scheduled yet" else "$totalDone of $totalPossible days",
                    color = MaterialTheme.extendedColors.textMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (totalPossible > 0) {
            Spacer(Modifier.height(Spacing.md))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                rows.forEach { row ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(row.color),
                            )
                            Text(
                                row.name,
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "${row.completed}/${row.possible}",
                                color = MaterialTheme.extendedColors.textMuted,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(trackColor),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(row.ratio.coerceAtLeast(0.02f))
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(row.color),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthHeatmap(
    dashboard: HabitDashboard,
    month: YearMonth,
    index: HabitLogIndex,
    relapseDates: Set<String>,
) {
    val firstDay = month.atDay(1)
    val weekStartsOn = WeekDays.firstDay()
    val offset = WeekDays.leadingBlanks(firstDay, weekStartsOn)
    val days = month.lengthOfMonth()
    val cells = offset + days
    val rows = (cells + 6) / 7
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            WeekDays.narrowLabels(weekStartsOn).forEach {
                Text(it, color = MaterialTheme.extendedColors.textMuted, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        repeat(rows) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                repeat(7) { column ->
                    val dayNumber = row * 7 + column - offset + 1
                    val date = if (dayNumber in 1..days) month.atDay(dayNumber) else null
                    val segments = if (date == null) emptyList() else daySegments(dashboard, index, date)
                    val progress = if (date == null) 0f else dayProgress(dashboard, index, date)
                    val relapse = date != null && date.toString() in relapseDates
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                when {
                                    date == null -> Color.Transparent
                                    relapse -> MaterialTheme.extendedColors.dangerContainer
                                    progress > 0f -> MaterialTheme.extendedColors.elevated
                                    else -> MaterialTheme.extendedColors.inputField
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (date != null) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(dayNumber.toString(), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelSmall)
                                if (segments.isNotEmpty()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        segments.take(3).forEach { segment ->
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 8.dp, height = 3.dp)
                                                    .clip(RoundedCornerShape(99.dp))
                                                    .background(segment.color.copy(alpha = 0.45f + segment.progress * 0.55f)),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (dashboard.buildHabits.isNotEmpty()) {
            HabitLegend(dashboard.buildHabits)
        }
    }
}

@Composable
private fun WeeklyConsistencyCard(
    dashboard: HabitDashboard,
    weekStart: LocalDate,
    index: HabitLogIndex,
) {
    val weekDays = remember(weekStart) {
        (0..6).map { weekStart.plusDays(it.toLong()) }
    }
    val keptCount = dashboard.buildHabits.sumOf { habit ->
        weekDays.count { date -> isLogComplete(habit, index.logFor(habit.habitId, date)) }
    }
    val pastSlots = dashboard.buildHabits.size * weekDays.count { !it.isAfter(dashboard.today) }
    val missedCount = dashboard.buildHabits.sumOf { habit ->
        weekDays.count { date ->
            !date.isAfter(dashboard.today) && index.logFor(habit.habitId, date) == null
        }
    }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Weekly Consistency", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "$keptCount kept • $missedCount skipped",
                    color = MaterialTheme.extendedColors.textMuted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(
                if (pastSlots == 0) "—" else "${((keptCount.toFloat() / pastSlots) * 100).roundToInt()}%",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(Spacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight(1.8f))
            weekDays.forEach { date ->
                Text(
                    date.dayOfWeek.name.take(1),
                    color = if (date == dashboard.today) MaterialTheme.colorScheme.primary else MaterialTheme.extendedColors.textMuted,
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        dashboard.buildHabits.forEach { habit ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1.8f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(habitColor(habit.colorIndex)),
                    )
                    Text(
                        habit.name,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                weekDays.forEach { date ->
                    WeeklyStatusCell(
                        habit = habit,
                        log = index.logFor(habit.habitId, date),
                        date = date,
                        today = dashboard.today,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), modifier = Modifier.fillMaxWidth()) {
            StatusLegendItem(status = HabitWeekStatus.Kept, text = "Kept")
            StatusLegendItem(status = HabitWeekStatus.Partial, text = "Partial")
            StatusLegendItem(status = HabitWeekStatus.Skipped, text = "Skipped")
        }
    }
}

private enum class HabitWeekStatus {
    Kept,
    Partial,
    Skipped,
}

@Composable
private fun WeeklyStatusCell(
    habit: Habit,
    log: HabitLog?,
    date: LocalDate,
    today: LocalDate,
    modifier: Modifier = Modifier,
) {
    val progress = habitProgress(habit, log)
    val kept = isLogComplete(habit, log)
    val future = date.isAfter(today)
    val color = habitColor(habit.colorIndex)
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(
                    when {
                        future -> MaterialTheme.extendedColors.inputField
                        kept -> color
                        progress > 0f -> color.copy(alpha = 0.30f)
                        else -> MaterialTheme.extendedColors.inputField
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            when {
                kept -> Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                progress > 0f -> Box(
                    modifier = Modifier
                        .size(width = 10.dp, height = 3.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(color),
                )
                !future -> Icon(Icons.Rounded.Close, contentDescription = null, tint = MaterialTheme.extendedColors.textMuted, modifier = Modifier.size(12.dp))
            }
        }
    }
}

@Composable
private fun StatusLegendItem(status: HabitWeekStatus, text: String) {
    val muted = MaterialTheme.extendedColors.textMuted
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(MaterialTheme.extendedColors.inputField),
            contentAlignment = Alignment.Center,
        ) {
            when (status) {
                HabitWeekStatus.Kept -> Icon(Icons.Rounded.Check, contentDescription = null, tint = muted, modifier = Modifier.size(8.dp))
                HabitWeekStatus.Partial -> Box(
                    modifier = Modifier
                        .size(width = 7.dp, height = 2.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(muted),
                )
                HabitWeekStatus.Skipped -> Icon(Icons.Rounded.Close, contentDescription = null, tint = muted, modifier = Modifier.size(7.dp))
            }
        }
        Text(text, color = muted, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun HabitLegend(habits: List<Habit>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        habits.chunked(2).forEach { rowHabits ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), modifier = Modifier.fillMaxWidth()) {
                rowHabits.forEach { habit ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(habitColor(habit.colorIndex)),
                        )
                        Text(
                            habit.name,
                            color = MaterialTheme.extendedColors.textMuted,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (rowHabits.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

// ---------------------------------------------------------------------------
// QUIT TAB
// ---------------------------------------------------------------------------

@Composable
private fun QuitHabitTile(
    habit: Habit,
    cleanDays: Int,
    best: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = habitColor(habit.colorIndex)
    AppCard(modifier = modifier, onClick = onClick, contentPadding = PaddingValues(Spacing.md)) {
        Text(
            habit.name,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        HabitReminderTime(habit)
        Spacer(Modifier.height(Spacing.xs))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                cleanDays.toString(),
                color = color,
                style = MaterialTheme.typography.headlineMedium.tabularNums,
                fontWeight = FontWeight.Bold,
            )
            Text(
                if (cleanDays == 1) "day clean" else "days clean",
                color = MaterialTheme.extendedColors.textMuted,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        Text(
            "Best $best",
            color = MaterialTheme.extendedColors.textMuted,
            style = MaterialTheme.typography.labelSmall.tabularNums,
        )
    }
}

@Composable
private fun QuitDetailSheet(
    habit: Habit,
    cleanDays: Int,
    best: Int,
    relapses: Int,
    onDismiss: () -> Unit,
    onRelapse: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val color = habitColor(habit.colorIndex)
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg)
                .padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                AccentIconTile(icon = Icons.Rounded.LocalFireDepartment, accent = color)
                Text(
                    habit.name,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                HabitOverflowMenu(onEdit = onEdit, onDelete = onDelete)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(
                    cleanDays.toString(),
                    color = color,
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "days clean",
                    color = MaterialTheme.extendedColors.textMuted,
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), modifier = Modifier.fillMaxWidth()) {
                StatTile(label = "Best streak", value = best.toString(), accent = color, modifier = Modifier.weight(1f))
                StatTile(label = "Relapses", value = relapses.toString(), accent = MaterialTheme.extendedColors.accents.red, modifier = Modifier.weight(1f))
            }
            SecondaryButton(text = "Log relapse", modifier = Modifier.fillMaxWidth(), onClick = onRelapse)
        }
    }
}

// ---------------------------------------------------------------------------
// EDITOR
// ---------------------------------------------------------------------------

private data class HabitDraft(
    val name: String,
    val kind: HabitKind,
    val goalType: HabitGoalType,
    val targetMinutes: Int,
    val targetCount: Int,
    val unitLabel: String,
    val colorIndex: Int,
    val reminderEnabled: Boolean,
    val reminderHour: Int,
    val reminderMinute: Int,
    val active: Boolean,
)

private val buildNameSuggestions = listOf("Gym", "Read", "Meditate", "Water", "Walk", "Code", "Journal", "Stretch")
private val quitNameSuggestions = listOf("Smoking", "Junk food", "Doomscrolling", "Alcohol", "Sugar", "Late nights")
private val minutePresets = listOf(15, 30, 45, 60)

// Display order only; the enum order is left alone.
private val goalTypeOrder = listOf(HabitGoalType.Check, HabitGoalType.Count, HabitGoalType.Time)

@Composable
private fun SegmentedRow(
    modifier: Modifier = Modifier,
    items: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.extendedColors.inputField)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        content = items,
    )
}

@Composable
private fun SegmentOption(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: () -> Unit,
) {
    val content = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.extendedColors.textMuted
    Row(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
        }
        Text(
            text = text,
            color = content,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun KindOption(
    title: String,
    subtitle: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .background(if (selected) accent.asAccentContainer() else MaterialTheme.extendedColors.card)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) accent else MaterialTheme.extendedColors.divider,
                shape = MaterialTheme.shapes.large,
            )
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (selected) accent else MaterialTheme.extendedColors.textMuted,
            modifier = Modifier.size(22.dp),
        )
        Text(title, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = MaterialTheme.extendedColors.textMuted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(
        text,
        color = MaterialTheme.extendedColors.textMuted,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun HabitEditorPage(
    habit: Habit?,
    initialKind: HabitKind,
    onDismiss: () -> Unit,
    onSave: (HabitDraft) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var name by remember { mutableStateOf(habit?.name ?: "") }
    var kind by remember { mutableStateOf(habit?.kind ?: initialKind) }
    var goalType by remember { mutableStateOf(habit?.goalType ?: HabitGoalType.Check) }
    var targetMinutes by remember { mutableStateOf(habit?.targetMinutes?.takeIf { it > 0 } ?: 30) }
    var targetCount by remember { mutableStateOf(habit?.targetCount?.takeIf { it > 0 } ?: 1) }
    var unitLabel by remember { mutableStateOf(habit?.unitLabel ?: "times") }
    var colorIndex by remember { mutableStateOf(habit?.colorIndex ?: 0) }
    var reminderEnabled by remember { mutableStateOf(habit?.reminderEnabled ?: false) }
    var reminderHour by remember { mutableStateOf(habit?.reminderHour ?: 20) }
    var reminderMinute by remember { mutableStateOf(habit?.reminderMinute ?: 0) }
    var active by remember { mutableStateOf(habit?.active ?: true) }
    var timePickerOpen by remember { mutableStateOf(false) }
    var inputFocused by remember { mutableStateOf(false) }
    val inputModifier = Modifier.onFocusChanged { inputFocused = it.isFocused }
    val canSave = name.trim().isNotBlank()
    val draft = HabitDraft(
        name = name,
        kind = kind,
        goalType = if (kind == HabitKind.Quit) HabitGoalType.Check else goalType,
        targetMinutes = targetMinutes,
        targetCount = targetCount,
        unitLabel = unitLabel,
        colorIndex = colorIndex,
        reminderEnabled = reminderEnabled,
        reminderHour = reminderHour,
        reminderMinute = reminderMinute,
        active = active,
    )
    fun saveDraft() {
        if (canSave) onSave(draft)
    }

    BackHandler {
        if (inputFocused) {
            keyboardController?.hide()
            focusManager.clearFocus()
        } else {
            onDismiss()
        }
    }

    val editorListState = rememberLazyListState()

    @Suppress("UnusedMaterial3ScaffoldPaddingParameter") // AppTopBar handles statusBars; Column handles navBars + IME
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
        ) {
            AppTopBar(
                title = if (habit == null) "New habit" else "Edit habit",
                onBack = onDismiss,
            )
            LazyColumn(
                state = editorListState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    start = Spacing.lg,
                    end = Spacing.lg,
                    top = Spacing.sm,
                    bottom = Spacing.lg,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg),
            ) {
                if (habit == null) {
                    item("kind") {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            FieldLabel("I want to")
                            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                                KindOption(
                                    title = "Start doing",
                                    subtitle = "Build a daily habit",
                                    icon = Icons.Rounded.AddCircleOutline,
                                    selected = kind == HabitKind.Build,
                                    modifier = Modifier.weight(1f),
                                    onClick = { kind = HabitKind.Build },
                                )
                                KindOption(
                                    title = "Stop doing",
                                    subtitle = "Count clean days",
                                    icon = Icons.Rounded.Block,
                                    selected = kind == HabitKind.Quit,
                                    modifier = Modifier.weight(1f),
                                    onClick = { kind = HabitKind.Quit },
                                )
                            }
                        }
                    }
                }

                item("name") {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        AppTextField(
                            value = name,
                            onValueChange = { name = it.take(40) },
                            label = "Name",
                            modifier = inputModifier,
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Words,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                        )
                        if (habit == null) {
                            val suggestions = if (kind == HabitKind.Quit) quitNameSuggestions else buildNameSuggestions
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                items(suggestions, key = { it }) { suggestion ->
                                    FilterChipButton(
                                        text = suggestion,
                                        selected = name == suggestion,
                                        onClick = {
                                            name = suggestion
                                            focusManager.clearFocus()
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                if (kind == HabitKind.Build) {
                    item("goal") {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            FieldLabel("Daily goal")
                            SegmentedRow {
                                goalTypeOrder.forEach { type ->
                                    SegmentOption(
                                        text = type.label,
                                        icon = type.icon,
                                        selected = goalType == type,
                                        modifier = Modifier.weight(1f),
                                        onClick = { goalType = type },
                                    )
                                }
                            }
                            Text(
                                goalType.hint,
                                color = MaterialTheme.extendedColors.textMuted,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            when (goalType) {
                                HabitGoalType.Time -> {
                                    Stepper(
                                        label = "minutes a day",
                                        value = targetMinutes,
                                        step = 5,
                                        onValueChange = { targetMinutes = it.coerceIn(1, 1440) },
                                        onGoal = null,
                                        goalLabel = null,
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        minutePresets.forEach { preset ->
                                            FilterChipButton(
                                                text = formatMinutes(preset),
                                                selected = targetMinutes == preset,
                                                modifier = Modifier.weight(1f),
                                                onClick = { targetMinutes = preset },
                                            )
                                        }
                                    }
                                }
                                HabitGoalType.Count -> {
                                    Stepper(
                                        label = "${unitLabel.ifBlank { "times" }} a day",
                                        value = targetCount,
                                        step = 1,
                                        onValueChange = { targetCount = it.coerceIn(1, 9999) },
                                        onGoal = null,
                                        goalLabel = null,
                                    )
                                    AppTextField(
                                        value = unitLabel,
                                        onValueChange = { unitLabel = it.take(16) },
                                        label = "Unit",
                                        placeholder = "glasses, pages, pushups…",
                                        modifier = inputModifier,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                                    )
                                }
                                HabitGoalType.Check -> Unit
                            }
                        }
                    }
                }

                item("color") {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        FieldLabel("Color")
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            items(habitPalette.indices.toList(), key = { it }) { index ->
                                // 36dp swatch centred in a 48dp touch target.
                                Box(
                                    modifier = Modifier
                                        .size(MinTouchTarget)
                                        .selectable(
                                            selected = colorIndex == index,
                                            onClick = { colorIndex = index },
                                            role = Role.RadioButton,
                                        )
                                        .semantics { contentDescription = "Color ${index + 1}" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .then(
                                                if (colorIndex == index) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier
                                            )
                                            .background(habitColor(index)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (colorIndex == index) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item("reminder") {
                    AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                            Icon(
                                Icons.Rounded.Notifications,
                                contentDescription = null,
                                tint = MaterialTheme.extendedColors.textMuted,
                                modifier = Modifier.size(20.dp),
                            )
                            Text("Remind me", color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                            if (reminderEnabled) {
                                FilterChipButton(
                                    text = timeText(reminderHour, reminderMinute),
                                    selected = true,
                                    onClick = { timePickerOpen = true },
                                )
                            }
                            AppSwitch(
                                checked = reminderEnabled,
                                onCheckedChange = { enabled ->
                                    reminderEnabled = enabled
                                    if (enabled) timePickerOpen = true
                                },
                            )
                        }
                    }
                }

                if (habit != null) {
                    item("status") {
                        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Pause this habit", color = MaterialTheme.colorScheme.onSurface)
                                        Text(
                                            "Moves it to Paused. History is kept.",
                                            color = MaterialTheme.extendedColors.textMuted,
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                    AppSwitch(checked = !active, onCheckedChange = { active = !it })
                                }
                            }
                            if (onDelete != null) {
                                AppTextButton(
                                    text = "Delete habit",
                                    color = MaterialTheme.extendedColors.danger,
                                    onClick = onDelete,
                                )
                            }
                        }
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg)
                    .padding(bottom = Spacing.md, top = Spacing.sm),
            ) {
                if (canSave) {
                    Text(
                        habitSummary(draft),
                        color = MaterialTheme.extendedColors.textMuted,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                PrimaryButton(
                    text = if (habit == null) "Create habit" else "Save",
                    modifier = Modifier.fillMaxWidth(),
                    enabled = canSave,
                    onClick = ::saveDraft,
                )
            }
        }
    }

    if (timePickerOpen) {
        HabitTimePickerDialog(
            initialHour = reminderHour,
            initialMinute = reminderMinute,
            onDismiss = { timePickerOpen = false },
            onConfirm = { hour, minute ->
                reminderHour = hour
                reminderMinute = minute
                timePickerOpen = false
            },
        )
    }
}

private val HabitGoalType.label: String
    get() = when (this) {
        HabitGoalType.Check -> "Tick"
        HabitGoalType.Time -> "Minutes"
        HabitGoalType.Count -> "Count"
    }

private val HabitGoalType.icon: ImageVector
    get() = when (this) {
        HabitGoalType.Check -> Icons.Rounded.Check
        HabitGoalType.Time -> Icons.Rounded.Timer
        HabitGoalType.Count -> Icons.Rounded.Numbers
    }

private val HabitGoalType.hint: String
    get() = when (this) {
        HabitGoalType.Check -> "Tick it off once a day."
        HabitGoalType.Time -> "Spend a set time on it, like 30 min of reading."
        HabitGoalType.Count -> "Reach a number, like 8 glasses of water."
    }

private fun habitSummary(draft: HabitDraft): String {
    val name = draft.name.trim()
    val goal = when {
        draft.kind == HabitKind.Quit -> "Stay away from $name and count clean days"
        draft.goalType == HabitGoalType.Time -> "$name for ${formatMinutes(draft.targetMinutes)} every day"
        draft.goalType == HabitGoalType.Count -> "$name ${draft.targetCount} ${draft.unitLabel.ifBlank { "times" }} every day"
        else -> "$name every day"
    }
    val reminder = if (draft.reminderEnabled) ", reminder at ${timeText(draft.reminderHour, draft.reminderMinute)}" else ""
    return goal + reminder
}

@Composable
private fun HabitTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit,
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
        title = { Text("Reminder time", style = MaterialTheme.typography.titleLarge) },
        text = {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TimePicker(state = state)
            }
        },
        confirmButton = {
            AppTextButton(text = "Set", onClick = { onConfirm(state.hour, state.minute) })
        },
        dismissButton = {
            AppTextButton(text = "Cancel", color = MaterialTheme.extendedColors.textMuted, onClick = onDismiss)
        },
    )
}

// ---------------------------------------------------------------------------
// SHEETS
// ---------------------------------------------------------------------------

// Only Minutes and Count habits open this sheet; Tick habits toggle straight from the row.
@Composable
private fun ProgressSheet(
    habit: Habit,
    selectedDate: LocalDate,
    today: LocalDate,
    existing: HabitLog?,
    onDismiss: () -> Unit,
    onSave: (Int, Int, String) -> Unit,
) {
    val isTime = habit.goalType == HabitGoalType.Time
    var value by remember {
        mutableStateOf(if (isTime) existing?.minutes ?: 0 else existing?.progressCount ?: 0)
    }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var noteOpen by remember { mutableStateOf(note.isNotBlank()) }
    val minutes = if (isTime) value else 0
    val count = if (isTime) 0 else value
    val target = if (isTime) habit.targetMinutes else habit.targetCount
    val completed = isGoalComplete(habit, minutes, count, checked = true)
    val color = habitColor(habit.colorIndex)
    val unit = if (isTime) "min" else habit.unitLabel.ifBlank { "times" }
    val quickAdds = if (isTime) listOf(5, 15, 30) else listOf(1, 5)
    fun format(amount: Int) = if (isTime) formatMinutes(amount) else "$amount"
    // Room past the goal so overshooting is possible by drag; values beyond it pin the thumb to the end.
    val sliderMax = remember {
        val base = if (target > 0) target * 2 else if (isTime) 120 else 20
        maxOf(base, existing?.let { if (isTime) it.minutes else it.progressCount } ?: 0)
    }
    val sliderSnap = if (isTime && sliderMax > 60) 5 else 1
    fun formatWithUnit(amount: Int) = if (isTime) formatMinutes(amount) else "$amount $unit"

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg)
                .padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(color),
                )
                Text(
                    habit.name,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    dayLabel(selectedDate, today),
                    color = MaterialTheme.extendedColors.textMuted,
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            Stepper(
                label = if (target > 0) "of ${formatWithUnit(target)}" else unit,
                value = value,
                step = if (isTime) 5 else 1,
                onValueChange = { value = it.coerceAtLeast(0) },
                onGoal = null,
                goalLabel = null,
            )

            Column {
                AppSlider(
                    value = value.coerceAtMost(sliderMax).toFloat(),
                    onValueChange = { raw ->
                        value = when {
                            // Snap onto the goal so dragging can always land on it exactly.
                            target > 0 && kotlin.math.abs(raw - target) < sliderSnap / 2f -> target
                            else -> (raw / sliderSnap).roundToInt() * sliderSnap
                        }
                    },
                    valueRange = 0f..sliderMax.toFloat(),
                    color = color,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    when {
                        completed -> "Goal reached"
                        target > 0 -> "${formatWithUnit(target - value)} to go"
                        else -> "Any amount completes it"
                    },
                    color = if (completed) color else MaterialTheme.extendedColors.textMuted,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (completed) FontWeight.SemiBold else FontWeight.Normal,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), modifier = Modifier.fillMaxWidth()) {
                quickAdds.forEach { amount ->
                    FilterChipButton(
                        text = "+${format(amount)}",
                        selected = false,
                        modifier = Modifier.weight(1f),
                        onClick = { value += amount },
                    )
                }
                if (target > 0) {
                    FilterChipButton(
                        text = "Goal",
                        selected = value == target,
                        modifier = Modifier.weight(1f),
                        onClick = { value = target },
                    )
                }
            }

            if (noteOpen) {
                AppTextField(
                    value = note,
                    onValueChange = { note = it.take(160) },
                    label = "Note",
                    singleLine = false,
                )
            } else {
                AppTextButton(text = "Add a note", onClick = { noteOpen = true })
            }

            PrimaryButton(
                text = "Save",
                modifier = Modifier.fillMaxWidth(),
                onClick = { onSave(minutes, count, note) },
            )
        }
    }
}

@Composable
private fun Stepper(
    label: String,
    value: Int,
    step: Int,
    onValueChange: (Int) -> Unit,
    onGoal: (() -> Unit)?,
    goalLabel: String?,
) {
    val focusManager = LocalFocusManager.current
    var editing by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf(value.toString()) }
    // While not editing the field mirrors the +/- buttons and the Goal shortcut.
    if (!editing && text != value.toString()) text = value.toString()

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            modifier = Modifier.fillMaxWidth(),
        ) {
            StepperButton(
                icon = Icons.Rounded.Remove,
                contentDescription = "Decrease",
                onClick = { onValueChange(value - step) },
            )
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                BasicTextField(
                    value = text,
                    onValueChange = { input ->
                        val digits = input.filter(Char::isDigit).take(5)
                        text = digits
                        onValueChange(digits.toIntOrNull() ?: 0)
                    },
                    textStyle = MaterialTheme.typography.headlineMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    modifier = Modifier
                        .widthIn(min = 56.dp)
                        .onFocusChanged { state ->
                            editing = state.isFocused
                            if (!state.isFocused) text = value.toString()
                        },
                )
                Text(label, color = MaterialTheme.extendedColors.textMuted, style = MaterialTheme.typography.labelSmall)
            }
            StepperButton(
                icon = Icons.Rounded.Add,
                contentDescription = "Increase",
                onClick = { onValueChange(value + step) },
            )
        }
        if (onGoal != null && goalLabel != null) {
            SecondaryButton(text = goalLabel, modifier = Modifier.fillMaxWidth(), onClick = onGoal)
        }
    }
}

@Composable
private fun StepperButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(MinTouchTarget)
            .clip(CircleShape)
            .background(MaterialTheme.extendedColors.inputField)
            .clickable(onClick = onClick, role = Role.Button)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun RelapseSheet(
    habit: Habit,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var note by remember { mutableStateOf("") }
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg)
                .padding(bottom = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text("Reset ${habit.name}?", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "The counter resets, but the history stays. Add a reason if it helps you notice the pattern.",
                color = MaterialTheme.extendedColors.textMuted,
                style = MaterialTheme.typography.bodyMedium,
            )
            AppTextField(
                value = note,
                onValueChange = { note = it.take(160) },
                label = "Reason (optional)",
                singleLine = false,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), modifier = Modifier.fillMaxWidth()) {
                SecondaryButton(text = "Cancel", modifier = Modifier.weight(1f), onClick = onDismiss)
                PrimaryButton(text = "Save", modifier = Modifier.weight(1f), onClick = { onSave(note) })
            }
        }
    }
}

// ---------------------------------------------------------------------------
// DOMAIN / HELPERS (preserved verbatim)
// ---------------------------------------------------------------------------

private fun habitProgress(habit: Habit, log: HabitLog?): Float {
    if (log == null) return 0f
    return when (habit.goalType) {
        HabitGoalType.Time -> if (habit.targetMinutes <= 0) {
            if (log.completed) 1f else 0f
        } else {
            log.minutes.toFloat() / habit.targetMinutes
        }
        HabitGoalType.Count -> if (habit.targetCount <= 0) {
            if (log.completed) 1f else 0f
        } else {
            log.progressCount.toFloat() / habit.targetCount
        }
        HabitGoalType.Check -> if (log.completed) 1f else 0f
    }.coerceIn(0f, 1f)
}

private fun isGoalComplete(habit: Habit, minutes: Int, count: Int, checked: Boolean): Boolean {
    return when (habit.goalType) {
        HabitGoalType.Time -> if (habit.targetMinutes <= 0) minutes > 0 else minutes >= habit.targetMinutes
        HabitGoalType.Count -> if (habit.targetCount <= 0) count > 0 else count >= habit.targetCount
        HabitGoalType.Check -> checked
    }
}

private fun isLogComplete(habit: Habit, log: HabitLog?): Boolean {
    if (log == null) return false
    return isGoalComplete(
        habit = habit,
        minutes = log.minutes,
        count = log.progressCount,
        checked = log.completed,
    )
}

private fun progressText(habit: Habit, log: HabitLog?): String {
    return when (habit.goalType) {
        HabitGoalType.Time -> "${formatMinutes(log?.minutes ?: 0)} / ${formatMinutes(habit.targetMinutes)}"
        HabitGoalType.Count -> "${log?.progressCount ?: 0} / ${habit.targetCount} ${habit.unitLabel}"
        HabitGoalType.Check -> if (log?.completed == true) "Done today" else "Not checked"
    }
}

private fun habitGoalText(habit: Habit): String {
    return when (habit.goalType) {
        HabitGoalType.Time -> "${formatMinutes(habit.targetMinutes)} daily"
        HabitGoalType.Count -> "${habit.targetCount} ${habit.unitLabel} daily"
        HabitGoalType.Check -> "Daily check"
    }
}

private fun buildStreak(habit: Habit, logs: List<HabitLog>, today: LocalDate): Int {
    var streak = 0
    var date = today
    while (true) {
        val log = logs.lastOrNull { it.habitId == habit.habitId && it.date == date.toString() && !it.relapse }
        if (isLogComplete(habit, log)) {
            streak += 1
            date = date.minusDays(1)
        } else {
            return streak
        }
    }
}

private fun bestBuildStreak(habit: Habit, logs: List<HabitLog>, today: LocalDate): Int {
    val completedDates = logs
        .filter { it.habitId == habit.habitId && !it.relapse }
        .filter { isLogComplete(habit, it) }
        .mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }
        .filter { !it.isAfter(today) }
        .distinct()
        .sorted()
    if (completedDates.isEmpty()) return 0
    var best = 1
    var run = 1
    for (i in 1 until completedDates.size) {
        if (completedDates[i] == completedDates[i - 1].plusDays(1)) {
            run += 1
            best = maxOf(best, run)
        } else {
            run = 1
        }
    }
    return best
}

private fun quitCleanDays(habit: Habit, logs: List<HabitLog>, today: LocalDate): Int {
    val lastRelapse = logs
        .filter { it.habitId == habit.habitId && it.relapse }
        .maxByOrNull { it.date }
        ?.date
        ?.let(LocalDate::parse)
    val startDate = lastRelapse ?: dateFromMillis(habit.createdAtMillis)
    return java.time.temporal.ChronoUnit.DAYS.between(startDate, today).toInt().coerceAtLeast(0)
}

private fun bestQuitStreak(habit: Habit, logs: List<HabitLog>, today: LocalDate): Int {
    val relapses = logs
        .filter { it.habitId == habit.habitId && it.relapse }
        .map { LocalDate.parse(it.date) }
        .sorted()
    var best = 0
    var start = dateFromMillis(habit.createdAtMillis)
    relapses.forEach { relapse ->
        best = maxOf(best, java.time.temporal.ChronoUnit.DAYS.between(start, relapse).toInt().coerceAtLeast(0))
        start = relapse
    }
    return maxOf(best, java.time.temporal.ChronoUnit.DAYS.between(start, today).toInt().coerceAtLeast(0))
}

private fun dayProgress(dashboard: HabitDashboard, date: LocalDate): Float {
    val buildHabits = dashboard.buildHabits
    if (buildHabits.isEmpty()) return 0f
    val total = buildHabits.sumOf { habit ->
        (habitProgress(habit, dashboard.logFor(habit.habitId, date)) * 100).roundToInt()
    }
    return (total.toFloat() / (buildHabits.size * 100)).coerceIn(0f, 1f)
}

private data class HabitDaySegment(
    val color: Color,
    val progress: Float,
)

/** One habit's slice of a stacked day bar in [DailyMinutesChart]. */
private data class HabitBarSegment(
    val habitId: String,
    val color: Color,
    val minutes: Int,
)

// ---------------------------------------------------------------------------
// PROGRESS PERIOD MODEL
// ---------------------------------------------------------------------------

private enum class ProgressPeriod {
    Week,
    Month,
}

private val ProgressPeriod.title: String
    get() = when (this) {
        ProgressPeriod.Week -> "Week"
        ProgressPeriod.Month -> "Month"
    }

/** Label for the stat tile, e.g. "This week". */
private val ProgressPeriod.statLabel: String
    get() = when (this) {
        ProgressPeriod.Week -> "This week"
        ProgressPeriod.Month -> "This month"
    }

/** A resolved, inclusive date window plus the label shown in the navigator. */
private data class ProgressWindow(
    val period: ProgressPeriod,
    val start: LocalDate,
    val endInclusive: LocalDate,
    val label: String,
) {
    val days: List<LocalDate>
        get() = generateSequence(start) { day ->
            day.plusDays(1).takeIf { !it.isAfter(endInclusive) }
        }.toList()

    /** Days that have actually happened — the future is never counted as missed. */
    fun elapsedDays(today: LocalDate): List<LocalDate> = days.filter { !it.isAfter(today) }

    val month: YearMonth get() = YearMonth.from(start)
}

private val monthLabelFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy")
private val dayLabelFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")

private fun weekStartOf(date: LocalDate): LocalDate = WeekDays.startOf(date)

/** "Mar 3 – 9" within one month, "Dec 29 – Jan 4" when the week straddles two. */
private fun weekRangeLabel(start: LocalDate, end: LocalDate): String {
    return if (start.month == end.month) {
        "${start.format(dayLabelFormatter)} – ${end.dayOfMonth}"
    } else {
        "${start.format(dayLabelFormatter)} – ${end.format(dayLabelFormatter)}"
    }
}

private fun progressWindow(period: ProgressPeriod, anchor: LocalDate): ProgressWindow {
    return when (period) {
        ProgressPeriod.Week -> {
            val start = weekStartOf(anchor)
            val end = start.plusDays(6)
            ProgressWindow(period, start, end, weekRangeLabel(start, end))
        }
        ProgressPeriod.Month -> {
            val month = YearMonth.from(anchor)
            ProgressWindow(period, month.atDay(1), month.atEndOfMonth(), month.format(monthLabelFormatter))
        }
    }
}

/**
 * Earliest period the user may navigate back to: the first habit created or the
 * first day logged, whichever came first. Falls back to today with no history.
 */
private fun earliestHistoryDate(dashboard: HabitDashboard): LocalDate {
    val fromHabits = dashboard.habits.minOfOrNull { dateFromMillis(it.createdAtMillis) }
    val fromLogs = dashboard.logs
        .mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }
        .minOrNull()
    return listOfNotNull(fromHabits, fromLogs).minOrNull() ?: dashboard.today
}

private fun canNavigateBack(window: ProgressWindow, earliest: LocalDate): Boolean {
    return when (window.period) {
        ProgressPeriod.Week -> weekStartOf(earliest) < window.start
        ProgressPeriod.Month -> YearMonth.from(earliest) < window.month
    }
}

private fun canNavigateForward(window: ProgressWindow, today: LocalDate): Boolean {
    return when (window.period) {
        ProgressPeriod.Week -> window.start < weekStartOf(today)
        ProgressPeriod.Month -> window.month < YearMonth.from(today)
    }
}

/** Keeps the anchor inside [earliest, today] when the user flips Week <-> Month. */
private fun clampAnchor(anchor: LocalDate, earliest: LocalDate, today: LocalDate): LocalDate {
    val lower = minOf(earliest, today)
    return anchor.coerceIn(lower, today)
}

// ---------------------------------------------------------------------------
// PROGRESS AGGREGATION
// ---------------------------------------------------------------------------

/**
 * `habitId + ISO date` -> the single non-relapse log for that day.
 *
 * [HabitDashboard.logFor] scans every log ever recorded, and the month grid needs
 * one lookup per habit per day (plus more from `dayProgress`/`daySegments`), so the
 * window's logs are indexed once per period instead.
 */
private typealias HabitLogIndex = Map<Pair<String, String>, HabitLog>

private fun buildLogIndex(logs: List<HabitLog>, window: ProgressWindow): HabitLogIndex {
    val from = window.start.toString()
    val to = window.endInclusive.toString()
    val index = HashMap<Pair<String, String>, HabitLog>()
    logs.forEach { log ->
        // Relapses are dropped here so no minutes or completion path can ever see one.
        if (log.relapse) return@forEach
        // Dates are strict ISO, so range checks sort lexicographically without parsing.
        if (log.date < from || log.date > to) return@forEach
        index[log.habitId to log.date] = log
    }
    return index
}

private fun HabitLogIndex.logFor(habitId: String, date: LocalDate): HabitLog? =
    this[habitId to date.toString()]

private fun relapseDates(logs: List<HabitLog>, window: ProgressWindow): Set<String> {
    val from = window.start.toString()
    val to = window.endInclusive.toString()
    return logs.asSequence()
        .filter { it.relapse && it.date >= from && it.date <= to }
        .map { it.date }
        .toSet()
}

private fun dayProgress(dashboard: HabitDashboard, index: HabitLogIndex, date: LocalDate): Float {
    val buildHabits = dashboard.buildHabits
    if (buildHabits.isEmpty()) return 0f
    val total = buildHabits.sumOf { habit ->
        (habitProgress(habit, index.logFor(habit.habitId, date)) * 100).roundToInt()
    }
    return (total.toFloat() / (buildHabits.size * 100)).coerceIn(0f, 1f)
}

private fun daySegments(dashboard: HabitDashboard, index: HabitLogIndex, date: LocalDate): List<HabitDaySegment> {
    return dashboard.buildHabits.mapNotNull { habit ->
        val progress = habitProgress(habit, index.logFor(habit.habitId, date))
        if (progress > 0f) HabitDaySegment(habitColor(habit.colorIndex), progress) else null
    }
}

private fun timeGoalHabits(dashboard: HabitDashboard): List<Habit> =
    dashboard.buildHabits.filter { it.goalType == HabitGoalType.Time }

private fun countGoalHabits(dashboard: HabitDashboard): List<Habit> =
    dashboard.buildHabits.filter { it.goalType != HabitGoalType.Time }

private data class HabitMinutesRow(
    val habitId: String,
    val name: String,
    val color: Color,
    val minutes: Int,
)

private data class DayMinutesBar(
    val date: LocalDate,
    val label: String,
    val totalMinutes: Int,
    val segments: List<HabitBarSegment>,
    val isFuture: Boolean,
)

private data class CompletionRow(
    val habitId: String,
    val name: String,
    val color: Color,
    val completed: Int,
    val possible: Int,
) {
    val ratio: Float get() = if (possible <= 0) 0f else (completed.toFloat() / possible).coerceIn(0f, 1f)
}

/** Total minutes per time-goal habit across the window, ranked, zero-minute habits dropped. */
private fun periodMinutesByHabit(
    habits: List<Habit>,
    index: HabitLogIndex,
    window: ProgressWindow,
): List<HabitMinutesRow> {
    val days = window.days
    return habits
        .map { habit ->
            HabitMinutesRow(
                habitId = habit.habitId,
                name = habit.name,
                color = habitColor(habit.colorIndex),
                minutes = days.sumOf { date -> index.logFor(habit.habitId, date)?.minutes ?: 0 },
            )
        }
        .filter { it.minutes > 0 }
        .sortedByDescending { it.minutes }
}

/** Per-day stacked totals in calendar order; empty days are kept so the axis stays even. */
private fun dailyMinutesBars(
    habits: List<Habit>,
    index: HabitLogIndex,
    window: ProgressWindow,
    today: LocalDate,
): List<DayMinutesBar> {
    return window.days.map { date ->
        val segments = habits.mapNotNull { habit ->
            val minutes = index.logFor(habit.habitId, date)?.minutes ?: 0
            if (minutes > 0) HabitBarSegment(habit.habitId, habitColor(habit.colorIndex), minutes) else null
        }
        DayMinutesBar(
            date = date,
            label = when (window.period) {
                ProgressPeriod.Week -> date.dayOfWeek.name.take(1)
                ProgressPeriod.Month -> date.dayOfMonth.toString()
            },
            totalMinutes = segments.sumOf { it.minutes },
            segments = segments,
            isFuture = date.isAfter(today),
        )
    }
}

/** Completions vs. days the habit could actually have been kept. */
private fun periodCompletions(
    habits: List<Habit>,
    index: HabitLogIndex,
    window: ProgressWindow,
    today: LocalDate,
): List<CompletionRow> {
    val elapsed = window.elapsedDays(today)
    return habits
        .map { habit ->
            val createdOn = dateFromMillis(habit.createdAtMillis)
            // A habit added mid-period reads "3/4", not "3/7".
            val eligible = elapsed.filter { !it.isBefore(createdOn) }
            CompletionRow(
                habitId = habit.habitId,
                name = habit.name,
                color = habitColor(habit.colorIndex),
                completed = eligible.count { isLogComplete(habit, index.logFor(habit.habitId, it)) },
                possible = eligible.size,
            )
        }
        .sortedByDescending { it.ratio }
}

private fun windowCompletionPercent(
    dashboard: HabitDashboard,
    index: HabitLogIndex,
    window: ProgressWindow,
): Int {
    val habits = dashboard.buildHabits
    val elapsed = window.elapsedDays(dashboard.today)
    if (habits.isEmpty() || elapsed.isEmpty()) return 0
    val total = elapsed.sumOf { date ->
        habits.sumOf { habit ->
            (habitProgress(habit, index.logFor(habit.habitId, date)) * 100).roundToInt()
        }
    }
    return (total.toFloat() / (elapsed.size * habits.size)).roundToInt().coerceIn(0, 100)
}

private fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> date.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
}

private fun formatMinutes(minutes: Int): String {
    if (minutes <= 0) return "0m"
    val hours = minutes / 60
    val mins = minutes % 60
    return when {
        hours > 0 && mins > 0 -> "${hours}h ${mins}m"
        hours > 0 -> "${hours}h"
        else -> "${mins}m"
    }
}

private fun timeText(hour: Int, minute: Int): String = TimeFormat.format(hour, minute)


private fun dateFromMillis(millis: Long): LocalDate {
    return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
}

private fun requestNotificationPermissionIfNeeded(activity: Activity?) {
    if (activity == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    if (ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
    ActivityCompat.requestPermissions(activity, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 49)
}
